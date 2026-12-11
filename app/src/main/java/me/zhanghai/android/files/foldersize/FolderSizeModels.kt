/*
 * Copyright (c) 2026 Bored Programmer
 * All Rights Reserved.
 */

package me.zhanghai.android.files.foldersize

import java8.nio.file.Path

data class DriveVolume(
    val name: String,
    val path: Path,
    val displayPath: String,
    val totalBytes: Long,
    val freeBytes: Long,
    val isDocumentTree: Boolean = false,
    val canUnmount: Boolean = false,
    val volumeUuid: String? = null
) {
    val usedBytes: Long
        get() = (totalBytes - freeBytes).coerceAtLeast(0L)
}

data class FolderSizeEntry(
    val name: String,
    val path: Path,
    val sizeBytes: Long,
    val isDirectory: Boolean,
    val childCount: Int = 0,
    val error: Boolean = false
)

data class FolderSizeScanResult(
    val path: Path,
    val entries: List<FolderSizeEntry>,
    val totalBytes: Long,
    val scannedFully: Boolean
)
