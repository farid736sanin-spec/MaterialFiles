/*
 * Copyright (c) 2026 Bored Programmer
 * All Rights Reserved.
 */

package me.zhanghai.android.files.sysmonitor

import android.app.ActivityManager
import android.content.Context
import android.os.Environment
import java.io.File
import java.io.RandomAccessFile
import me.zhanghai.android.files.app.storageManager
import me.zhanghai.android.files.compat.getDescriptionCompat
import me.zhanghai.android.files.compat.pathCompat
import me.zhanghai.android.files.compat.storageVolumesCompat
import me.zhanghai.android.files.file.JavaFile
import me.zhanghai.android.files.util.isMounted
import me.zhanghai.android.files.R

object SystemMonitorCollector {
    private var previousCpuTimes: CpuTimes? = null

    fun collect(context: Context): SystemMonitorSnapshot {
        return SystemMonitorSnapshot(
            storages = collectStorages(context),
            memory = collectMemory(context),
            cpu = collectCpu(),
            processes = collectProcesses(context)
        )
    }

    private fun collectStorages(context: Context): List<StorageVolumeInfo> {
        val volumes = LinkedHashMap<String, StorageVolumeInfo>()

        fun addPath(name: String, path: String) {
            val total = JavaFile.getTotalSpace(path)
            if (total <= 0L || volumes.containsKey(path)) {
                return
            }
            volumes[path] = StorageVolumeInfo(
                name = name,
                path = path,
                totalBytes = total,
                freeBytes = JavaFile.getFreeSpace(path)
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
            addPath(volume.getDescriptionCompat(context), path)
        }

        addPath(
            context.getString(R.string.system_monitor_storage_internal),
            Environment.getDataDirectory().absolutePath
        )

        val external = Environment.getExternalStorageDirectory()
        if (external != null) {
            addPath(
                context.getString(R.string.system_monitor_storage_shared),
                external.absolutePath
            )
        }

        return volumes.values.toList()
    }

    private fun collectMemory(context: Context): MemoryInfo {
        val activityManager =
            context.getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager
        val info = ActivityManager.MemoryInfo()
        activityManager.getMemoryInfo(info)
        return MemoryInfo(
            totalBytes = info.totalMem,
            availableBytes = info.availMem,
            thresholdBytes = info.threshold
        )
    }

    private fun collectCpu(): CpuInfo {
        val coreCount = Runtime.getRuntime().availableProcessors().coerceAtLeast(1)
        val current = readCpuTimes()
        val previous = previousCpuTimes
        previousCpuTimes = current
        val usage =
            if (current == null || previous == null) {
                0f
            } else {
                val totalDelta = (current.total - previous.total).toFloat()
                val idleDelta = (current.idle - previous.idle).toFloat()
                if (totalDelta <= 0f) {
                    0f
                } else {
                    (((totalDelta - idleDelta) / totalDelta) * 100f).coerceIn(0f, 100f)
                }
            }
        return CpuInfo(usagePercent = usage, coreCount = coreCount)
    }

    private fun collectProcesses(context: Context): List<ProcessInfo> {
        val activityManager =
            context.getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager
        val packageManager = context.packageManager
        val running = activityManager.runningAppProcesses ?: emptyList()
        if (running.isEmpty()) {
            return collectProcessesFromProc()
        }

        val pids = running.map { it.pid }.toIntArray()
        val memoryInfos =
            try {
                activityManager.getProcessMemoryInfo(pids)
            } catch (_: Exception) {
                null
            }

        return running.mapIndexed { index, process ->
            val packageName = process.pkgList?.firstOrNull()
            val label =
                packageName?.let {
                    try {
                        packageManager.getApplicationLabel(
                            packageManager.getApplicationInfo(it, 0)
                        ).toString()
                    } catch (_: Exception) {
                        null
                    }
                } ?: process.processName
            val memoryKb = memoryInfos?.getOrNull(index)?.totalPss ?: 0
            ProcessInfo(
                pid = process.pid,
                name = label,
                packageName = packageName ?: process.processName,
                memoryBytes = memoryKb * 1024L,
                importance = process.importance
            )
        }.sortedByDescending { it.memoryBytes }
    }

    private fun collectProcessesFromProc(): List<ProcessInfo> {
        val proc = File("/proc")
        val dirs = proc.listFiles() ?: return emptyList()
        val processes = mutableListOf<ProcessInfo>()
        for (dir in dirs) {
            val pid = dir.name.toIntOrNull() ?: continue
            if (!dir.isDirectory) {
                continue
            }
            val cmdline = readFirstLine(File(dir, "cmdline"))
                ?.replace('\u0000', ' ')
                ?.trim()
                .orEmpty()
            val name =
                if (cmdline.isNotEmpty()) {
                    cmdline.substringAfterLast('/').take(64)
                } else {
                    readFirstLine(File(dir, "comm"))?.trim().orEmpty()
                }
            if (name.isEmpty()) {
                continue
            }
            val memoryBytes = readVmRssBytes(File(dir, "status"))
            processes += ProcessInfo(
                pid = pid,
                name = name,
                packageName = null,
                memoryBytes = memoryBytes,
                importance = ActivityManager.RunningAppProcessInfo.IMPORTANCE_SERVICE
            )
        }
        return processes.sortedByDescending { it.memoryBytes }.take(50)
    }

    private fun readVmRssBytes(statusFile: File): Long {
        try {
            statusFile.bufferedReader().useLines { lines ->
                for (line in lines) {
                    if (line.startsWith("VmRSS:")) {
                        val kb = line.substringAfter(':').trim().substringBefore(' ').toLongOrNull()
                        return (kb ?: 0L) * 1024L
                    }
                }
            }
        } catch (_: Exception) {
        }
        return 0L
    }

    private fun readCpuTimes(): CpuTimes? {
        return try {
            RandomAccessFile("/proc/stat", "r").use { reader ->
                val line = reader.readLine() ?: return null
                // cpu  user nice system idle iowait irq softirq steal ...
                val parts = line.trim().split(Regex("\\s+"))
                if (parts.size < 5 || parts[0] != "cpu") {
                    return null
                }
                val values = parts.drop(1).mapNotNull { it.toLongOrNull() }
                if (values.size < 4) {
                    return null
                }
                val idle = values[3] + values.getOrElse(4) { 0L }
                val total = values.sum()
                CpuTimes(idle = idle, total = total)
            }
        } catch (_: Exception) {
            null
        }
    }

    private fun readFirstLine(file: File): String? {
        return try {
            file.bufferedReader().use { it.readLine() }
        } catch (_: Exception) {
            null
        }
    }

    private data class CpuTimes(
        val idle: Long,
        val total: Long
    )
}
