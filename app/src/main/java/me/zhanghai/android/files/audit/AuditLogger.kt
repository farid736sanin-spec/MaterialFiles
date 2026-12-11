/*
 * Copyright (c) 2026 Bored Programmer
 * All Rights Reserved.
 */

package me.zhanghai.android.files.audit

import me.zhanghai.android.files.filejob.ArchiveFileJob
import me.zhanghai.android.files.filejob.CopyFileJob
import me.zhanghai.android.files.filejob.CreateFileJob
import me.zhanghai.android.files.filejob.DeleteFileJob
import me.zhanghai.android.files.filejob.FileJob
import me.zhanghai.android.files.filejob.InstallApkJob
import me.zhanghai.android.files.filejob.MoveFileJob
import me.zhanghai.android.files.filejob.OpenFileJob
import me.zhanghai.android.files.filejob.RenameFileJob
import me.zhanghai.android.files.filejob.RestoreFileSeLinuxContextJob
import me.zhanghai.android.files.filejob.SaveFileJob
import me.zhanghai.android.files.filejob.SetFileGroupJob
import me.zhanghai.android.files.filejob.SetFileModeJob
import me.zhanghai.android.files.filejob.SetFileOwnerJob
import me.zhanghai.android.files.filejob.SetFileSeLinuxContextJob
import me.zhanghai.android.files.filejob.WriteFileJob

object AuditLogger {
    fun logJob(job: FileJob) {
        val operation = when (job) {
            is ArchiveFileJob -> "Archive"
            is CopyFileJob -> "Copy"
            is CreateFileJob -> "Create"
            is DeleteFileJob -> "Delete"
            is MoveFileJob -> "Move"
            is InstallApkJob -> "Install APK"
            is OpenFileJob -> "Open"
            is RenameFileJob -> "Rename"
            is RestoreFileSeLinuxContextJob -> "Restore SELinux"
            is SaveFileJob -> "Save"
            is SetFileGroupJob -> "Set group"
            is SetFileModeJob -> "Set mode"
            is SetFileOwnerJob -> "Set owner"
            is SetFileSeLinuxContextJob -> "Set SELinux"
            is WriteFileJob -> "Write"
            else -> job.javaClass.simpleName.removeSuffix("FileJob").removeSuffix("Job")
        }
        AuditStore.log(operation, details = "jobId=${job.id}")
    }
}
