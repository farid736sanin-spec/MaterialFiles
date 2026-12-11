/*
 * Copyright (c) 2026 Bored Programmer
 * All Rights Reserved.
 */

package me.zhanghai.android.files.sysmonitor

data class StorageVolumeInfo(
    val name: String,
    val path: String,
    val totalBytes: Long,
    val freeBytes: Long
) {
    val usedBytes: Long
        get() = (totalBytes - freeBytes).coerceAtLeast(0)

    val usedPercent: Int
        get() =
            if (totalBytes <= 0L) {
                0
            } else {
                ((usedBytes * 100L) / totalBytes).toInt().coerceIn(0, 100)
            }
}

data class MemoryInfo(
    val totalBytes: Long,
    val availableBytes: Long,
    val thresholdBytes: Long
) {
    val usedBytes: Long
        get() = (totalBytes - availableBytes).coerceAtLeast(0)

    val usedPercent: Int
        get() =
            if (totalBytes <= 0L) {
                0
            } else {
                ((usedBytes * 100L) / totalBytes).toInt().coerceIn(0, 100)
            }
}

data class CpuInfo(
    val usagePercent: Float,
    val coreCount: Int
)

data class ProcessInfo(
    val pid: Int,
    val name: String,
    val packageName: String?,
    val memoryBytes: Long,
    val importance: Int
)

data class SystemMonitorSnapshot(
    val storages: List<StorageVolumeInfo>,
    val memory: MemoryInfo,
    val cpu: CpuInfo,
    val processes: List<ProcessInfo>
)
