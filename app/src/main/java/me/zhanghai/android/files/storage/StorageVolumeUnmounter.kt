/*
 * Copyright (c) 2026 Bored Programmer
 * All Rights Reserved.
 */

package me.zhanghai.android.files.storage

import android.os.storage.StorageManager
import android.os.storage.StorageVolume
import me.zhanghai.android.files.app.storageManager
import me.zhanghai.android.files.compat.isPrimaryCompat
import me.zhanghai.android.files.compat.isRemovableCompat
import me.zhanghai.android.files.compat.pathCompat
import me.zhanghai.android.files.compat.uuidCompat
import me.zhanghai.android.files.provider.root.LibSuFileServiceLauncher
import me.zhanghai.android.files.util.isMounted
import me.zhanghai.android.files.util.lazyReflectedMethod
import java.io.IOException
import java.util.concurrent.TimeUnit

object StorageVolumeUnmounter {
    private val unmountMethod by lazyReflectedMethod(
        StorageManager::class.java, "unmount", String::class.java
    )

    fun canUnmount(volume: StorageVolume): Boolean =
        volume.isMounted && !volume.isPrimaryCompat && volume.isRemovableCompat

    fun unmount(volume: StorageVolume): Result<Unit> {
        if (!canUnmount(volume)) {
            return Result.failure(IllegalArgumentException("Volume cannot be unmounted"))
        }
        val uuid = volume.uuidCompat
        val path = try {
            volume.pathCompat
        } catch (_: Exception) {
            null
        }

        if (!uuid.isNullOrEmpty()) {
            try {
                unmountMethod.invoke(storageManager, uuid)
                return Result.success(Unit)
            } catch (e: ReflectiveOperationException) {
                val cause = e.cause
                if (cause is SecurityException) {
                    // Fall through to root.
                } else if (cause is IOException) {
                    return Result.failure(cause)
                }
            } catch (e: SecurityException) {
                // Fall through to root.
            }
        }

        return unmountWithRoot(uuid, path)
    }

    fun unmountByUuidOrPath(uuid: String?, path: String?): Result<Unit> {
        if (!uuid.isNullOrEmpty()) {
            try {
                unmountMethod.invoke(storageManager, uuid)
                return Result.success(Unit)
            } catch (e: ReflectiveOperationException) {
                val cause = e.cause
                if (cause is SecurityException) {
                    // Fall through.
                } else if (cause is IOException) {
                    return Result.failure(cause)
                }
            } catch (_: SecurityException) {
                // Fall through.
            }
        }
        return unmountWithRoot(uuid, path)
    }

    private fun unmountWithRoot(uuid: String?, path: String?): Result<Unit> {
        if (!LibSuFileServiceLauncher.isSuAvailable()) {
            return Result.failure(
                SecurityException("Unmount requires system permission or root")
            )
        }
        val commands = mutableListOf<String>()
        if (!uuid.isNullOrEmpty()) {
            commands += "sm unmount $uuid"
        }
        if (!path.isNullOrEmpty()) {
            commands += "umount -l ${shellSingleQuote(path)}"
        }
        if (commands.isEmpty()) {
            return Result.failure(IllegalArgumentException("No volume id available to unmount"))
        }
        var lastError: String? = null
        for (command in commands) {
            try {
                val process = Runtime.getRuntime().exec(arrayOf("su", "-c", command))
                val finished = process.waitFor(20, TimeUnit.SECONDS)
                if (!finished) {
                    process.destroy()
                    lastError = "Timed out: $command"
                    continue
                }
                if (process.exitValue() == 0) {
                    return Result.success(Unit)
                }
                lastError = process.errorStream.bufferedReader().readText().ifBlank {
                    "Command failed: $command"
                }
            } catch (e: Exception) {
                lastError = e.message ?: e.toString()
            }
        }
        return Result.failure(IOException(lastError ?: "Unable to unmount volume"))
    }

    private fun shellSingleQuote(value: String): String =
        "'" + value.replace("'", "'\\''") + "'"
}
