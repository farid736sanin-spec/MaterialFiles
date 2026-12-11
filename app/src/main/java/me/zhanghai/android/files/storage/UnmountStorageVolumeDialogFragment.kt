/*
 * Copyright (c) 2026 Bored Programmer
 * All Rights Reserved.
 */

package me.zhanghai.android.files.storage

import android.app.Dialog
import android.content.DialogInterface
import android.os.Bundle
import androidx.appcompat.app.AppCompatDialogFragment
import androidx.lifecycle.lifecycleScope
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.parcelize.Parcelize
import me.zhanghai.android.files.R
import me.zhanghai.android.files.util.ParcelableArgs
import me.zhanghai.android.files.util.args
import me.zhanghai.android.files.util.finish
import me.zhanghai.android.files.util.showToast

class UnmountStorageVolumeDialogFragment : AppCompatDialogFragment() {
    private val args by args<Args>()

    override fun onCreateDialog(savedInstanceState: Bundle?): Dialog =
        MaterialAlertDialogBuilder(requireContext(), theme)
            .setTitle(R.string.navigation_storage_unmount_confirm_title)
            .setMessage(
                getString(R.string.navigation_storage_unmount_confirm_message, args.name)
            )
            .setPositiveButton(R.string.navigation_storage_unmount) { _, _ -> unmount() }
            .setNegativeButton(android.R.string.cancel) { dialog, _ -> dialog.cancel() }
            .create()

    private fun unmount() {
        isCancelable = false
        lifecycleScope.launch {
            val result = withContext(Dispatchers.IO) {
                StorageVolumeUnmounter.unmountByUuidOrPath(args.uuid, args.path)
            }
            if (!isAdded) {
                return@launch
            }
            if (result.isSuccess) {
                showToast(getString(R.string.navigation_storage_unmount_success_format, args.name))
            } else {
                val error = result.exceptionOrNull()?.message
                    ?: result.exceptionOrNull()?.toString().orEmpty()
                showToast(
                    getString(
                        R.string.navigation_storage_unmount_error_format,
                        args.name,
                        error
                    )
                )
            }
            finish()
        }
    }

    override fun onCancel(dialog: DialogInterface) {
        super.onCancel(dialog)
        finish()
    }

    @Parcelize
    class Args(
        val name: String,
        val uuid: String?,
        val path: String
    ) : ParcelableArgs
}
