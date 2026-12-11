/*
 * Copyright (c) 2026 Bored Programmer
 * All Rights Reserved.
 */

package me.zhanghai.android.files.storage

import android.os.Bundle
import android.view.View
import androidx.fragment.app.commit
import me.zhanghai.android.files.app.AppActivity
import me.zhanghai.android.files.util.args
import me.zhanghai.android.files.util.putArgs

class UnmountStorageVolumeDialogActivity : AppActivity() {
    private val args by args<UnmountStorageVolumeDialogFragment.Args>()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        findViewById<View>(android.R.id.content)
        if (savedInstanceState == null) {
            val fragment = UnmountStorageVolumeDialogFragment().putArgs(args)
            supportFragmentManager.commit {
                add(fragment, UnmountStorageVolumeDialogFragment::class.java.name)
            }
        }
    }
}
