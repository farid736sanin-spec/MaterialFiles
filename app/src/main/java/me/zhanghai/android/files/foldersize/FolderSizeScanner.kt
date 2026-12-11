/*
 * Copyright (c) 2026 Bored Programmer
 * All Rights Reserved.
 */

package me.zhanghai.android.files.foldersize

import android.content.Context
import android.os.Environment
import java8.nio.file.DirectoryStream
import java8.nio.file.Path
import java8.nio.file.Paths
import java.io.IOException
import java.util.concurrent.atomic.AtomicBoolean
import me.zhanghai.android.files.R
import me.zhanghai.android.files.app.storageManager
import me.zhanghai.android.files.compat.getDescriptionCompat
import me.zhanghai.android.files.compat.pathCompat
import me.zhanghai.android.files.compat.storageVolumesCompat
import me.zhanghai.android.files.compat.uuidCompat
import me.zhanghai.android.files.file.DocumentTreeUri
import me.zhanghai.android.files.file.JavaFile
import me.zhanghai.android.files.file.displayName
import me.zhanghai.android.files.file.storageVolume
import me.zhanghai.android.files.filelist.name
import me.zhanghai.android.files.provider.common.isDirectory
import me.zhanghai.android.files.provider.common.newDirectoryStream
import me.zhanghai.android.files.provider.common.size
import me.zhanghai.android.files.provider.document.createDocumentTreeRootPath
import me.zhanghai.android.files.settings.Settings
import me.zhanghai.android.files.storage.DocumentTree
import me.zhanghai.android.files.storage.StorageVolumeUnmounter
import me.zhanghai.android.files.util.isMounted
import me.zhanghai.android.files.util.valueCompat

object FolderSizeScanner {
    fun listDrives(context: Context): List<DriveVolume> {
        val volumes = LinkedHashMap<String, DriveVolume>()

        fun addLinuxPath(
            name: String,
            linuxPath: String,
            canUnmount: Boolean = false,
            volumeUuid: String? = null
        ) {
            val total = JavaFile.getTotalSpace(linuxPath)
            if (total <= 0L) {
                return
            }
            val existing = volumes[linuxPath]
            if (existing != null) {
                if (canUnmount && !existing.canUnmount) {
                    volumes[linuxPath] = existing.copy(
                        canUnmount = true,
                        volumeUuid = volumeUuid ?: existing.volumeUuid
                    )
                }
                return
            }
            volumes[linuxPath] = DriveVolume(
                name = name,
                path = Paths.get(linuxPath),
                displayPath = linuxPath,
                totalBytes = total,
                freeBytes = JavaFile.getFreeSpace(linuxPath),
                isDocumentTree = false,
                canUnmount = canUnmount,
                volumeUuid = volumeUuid
            )
        }

        for (volume in storageManager.storageVolumesCompat) {
            if (!volume.isMounted) {
                continue
            }
            val path = try {
                volume.pathCompat
            } catch (_: Exception) {
                continue
            }
            addLinuxPath(
                name = volume.getDescriptionCompat(context),
                linuxPath = path,
                canUnmount = StorageVolumeUnmounter.canUnmount(volume),
                volumeUuid = volume.uuidCompat
            )
        }

        val external = Environment.getExternalStorageDirectory()
        if (external != null) {
            addLinuxPath(
                context.getString(R.string.folder_size_drive_shared),
                external.absolutePath
            )
        }

        addLinuxPath(
            context.getString(R.string.folder_size_drive_internal),
            Environment.getDataDirectory().absolutePath
        )

        return volumes.values.toList()
    }

    fun listDocumentTrees(context: Context): List<DriveVolume> {
        val namedTrees = Settings.STORAGES.valueCompat
            .filterIsInstance<DocumentTree>()
            .associateBy { it.uri.value }
        val grants = LinkedHashMap<String, DriveVolume>()

        fun addGrant(treeUri: DocumentTreeUri) {
            val key = treeUri.value.toString()
            if (grants.containsKey(key)) {
                return
            }
            val storage = namedTrees[treeUri.value]
            val name = storage?.getName(context)
                ?: treeUri.displayName
                ?: context.getString(R.string.folder_size_grant_unnamed)
            val linuxPath = treeUri.storageVolume?.pathCompat
            val total = linuxPath?.let { JavaFile.getTotalSpace(it) }?.takeIf { it > 0L } ?: 0L
            val free = if (total > 0L && linuxPath != null) {
                JavaFile.getFreeSpace(linuxPath)
            } else {
                0L
            }
            grants[key] = DriveVolume(
                name = name,
                path = treeUri.value.createDocumentTreeRootPath(),
                displayPath = key,
                totalBytes = total,
                freeBytes = free,
                isDocumentTree = true
            )
        }

        for (treeUri in DocumentTreeUri.persistedUris) {
            addGrant(treeUri)
        }
        for (tree in namedTrees.values) {
            addGrant(tree.uri)
        }
        return grants.values.toList()
    }

    fun scanDirectory(
        directory: Path,
        cancelled: AtomicBoolean,
        onProgress: (FolderSizeScanResult) -> Unit
    ): FolderSizeScanResult {
        if (!directory.isDirectory()) {
            val empty = FolderSizeScanResult(
                path = directory,
                entries = emptyList(),
                totalBytes = 0L,
                scannedFully = true
            )
            onProgress(empty)
            return empty
        }

        val children = try {
            directory.newDirectoryStream().use { stream ->
                stream.toSortedChildren()
            }
        } catch (_: IOException) {
            val empty = FolderSizeScanResult(
                path = directory,
                entries = emptyList(),
                totalBytes = 0L,
                scannedFully = true
            )
            onProgress(empty)
            return empty
        }

        val entries = mutableListOf<FolderSizeEntry>()
        var totalBytes = 0L

        fun publish(fully: Boolean) {
            val sorted = entries.sortedByDescending { it.sizeBytes }
            onProgress(
                FolderSizeScanResult(
                    path = directory,
                    entries = sorted.toList(),
                    totalBytes = totalBytes,
                    scannedFully = fully
                )
            )
        }

        publish(children.isEmpty())

        for (child in children) {
            if (cancelled.get()) {
                publish(false)
                return FolderSizeScanResult(
                    path = directory,
                    entries = entries.sortedByDescending { it.sizeBytes },
                    totalBytes = totalBytes,
                    scannedFully = false
                )
            }
            val entry =
                if (child.isDirectory()) {
                    val measure = measureDirectory(child, cancelled)
                    FolderSizeEntry(
                        name = child.name,
                        path = child,
                        sizeBytes = measure.bytes,
                        isDirectory = true,
                        childCount = measure.childCount,
                        error = measure.error
                    )
                } else {
                    val size = try {
                        child.size()
                    } catch (_: IOException) {
                        0L
                    }.coerceAtLeast(0L)
                    FolderSizeEntry(
                        name = child.name,
                        path = child,
                        sizeBytes = size,
                        isDirectory = false
                    )
                }
            entries += entry
            totalBytes += entry.sizeBytes
            publish(false)
        }

        val result = FolderSizeScanResult(
            path = directory,
            entries = entries.sortedByDescending { it.sizeBytes },
            totalBytes = totalBytes,
            scannedFully = !cancelled.get()
        )
        onProgress(result)
        return result
    }

    private data class MeasureResult(
        val bytes: Long,
        val childCount: Int,
        val error: Boolean
    )

    private fun measureDirectory(directory: Path, cancelled: AtomicBoolean): MeasureResult {
        var bytes = 0L
        var childCount = 0
        var error = false
        val stack = ArrayDeque<Path>()
        stack.add(directory)
        while (stack.isNotEmpty()) {
            if (cancelled.get()) {
                break
            }
            val current = stack.removeLast()
            val children = try {
                current.newDirectoryStream().use { it.toList() }
            } catch (_: IOException) {
                error = true
                continue
            }
            for (child in children) {
                if (cancelled.get()) {
                    break
                }
                childCount++
                when {
                    child.isDirectory() -> stack.add(child)
                    else -> {
                        bytes += try {
                            child.size()
                        } catch (_: IOException) {
                            error = true
                            0L
                        }.coerceAtLeast(0L)
                    }
                }
            }
        }
        return MeasureResult(bytes = bytes, childCount = childCount, error = error)
    }

    private fun DirectoryStream<Path>.toSortedChildren(): List<Path> =
        toList().sortedWith(
            compareByDescending<Path> { it.isDirectory() }.thenBy { it.name.lowercase() }
        )
}
