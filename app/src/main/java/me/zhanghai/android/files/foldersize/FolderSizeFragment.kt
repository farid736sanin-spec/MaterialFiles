/*
 * Copyright (c) 2026 Bored Programmer
 * All Rights Reserved.
 */

package me.zhanghai.android.files.foldersize

import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.Parcelable
import android.view.LayoutInflater
import android.view.Menu
import android.view.MenuInflater
import android.view.MenuItem
import android.view.View
import android.view.ViewGroup
import androidx.activity.OnBackPressedCallback
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.MenuProvider
import androidx.core.view.isVisible
import androidx.fragment.app.Fragment
import androidx.lifecycle.Lifecycle
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import java8.nio.file.Path
import java.util.concurrent.Executors
import java.util.concurrent.Future
import java.util.concurrent.atomic.AtomicBoolean
import me.zhanghai.android.files.R
import me.zhanghai.android.files.databinding.FolderSizeFragmentBinding
import me.zhanghai.android.files.file.asFileSize
import me.zhanghai.android.files.filelist.toUserFriendlyString
import me.zhanghai.android.files.storage.StorageVolumeUnmounter
import me.zhanghai.android.files.ui.ScrollingViewOnApplyWindowInsetsListener
import me.zhanghai.android.files.util.addOnBackPressedCallback
import me.zhanghai.android.files.util.fadeToVisibilityUnsafe
import me.zhanghai.android.files.util.getParcelableSafe
import me.zhanghai.android.files.util.showToast

class FolderSizeFragment : Fragment(), FolderSizeAdapter.Listener {
    private lateinit var binding: FolderSizeFragmentBinding
    private lateinit var adapter: FolderSizeAdapter

    private val mainHandler = Handler(Looper.getMainLooper())
    private val executor = Executors.newSingleThreadExecutor()
    private var scanFuture: Future<*>? = null
    private var cancelled = AtomicBoolean(false)

    private var drives: List<DriveVolume> = emptyList()
    private var grants: List<DriveVolume> = emptyList()
    private var currentDrive: DriveVolume? = null
    private var currentPath: Path? = null
    private var showingDriveList = true

    private val backCallback = object : OnBackPressedCallback(false) {
        override fun handleOnBackPressed() {
            navigateUp()
        }
    }

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View =
        FolderSizeFragmentBinding.inflate(inflater, container, false)
            .also { binding = it }
            .root

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)

        val activity = requireActivity() as AppCompatActivity
        activity.setSupportActionBar(binding.toolbar)
        activity.supportActionBar!!.setDisplayHomeAsUpEnabled(true)
        activity.title = getString(R.string.folder_size_title)

        activity.addMenuProvider(object : MenuProvider {
            override fun onCreateMenu(menu: Menu, menuInflater: MenuInflater) {
                menuInflater.inflate(R.menu.folder_size, menu)
            }

            override fun onMenuItemSelected(menuItem: MenuItem): Boolean =
                when (menuItem.itemId) {
                    R.id.action_drives -> {
                        showDriveList()
                        true
                    }
                    R.id.action_refresh -> {
                        if (showingDriveList) {
                            showDriveList()
                        } else {
                            currentPath?.let { scanPath(it) }
                        }
                        true
                    }
                    else -> false
                }
        }, viewLifecycleOwner, Lifecycle.State.RESUMED)

        adapter = FolderSizeAdapter(this)
        binding.recyclerView.layoutManager =
            LinearLayoutManager(activity, RecyclerView.VERTICAL, false)
        binding.recyclerView.adapter = adapter
        binding.recyclerView.setOnApplyWindowInsetsListener(
            ScrollingViewOnApplyWindowInsetsListener(binding.recyclerView)
        )

        addOnBackPressedCallback(backCallback)

        if (savedInstanceState != null) {
            showingDriveList = savedInstanceState.getBoolean(STATE_SHOWING_DRIVES, true)
            currentPath =
                savedInstanceState.getParcelableSafe<Parcelable>(STATE_CURRENT_PATH) as Path?
            val drivePath =
                savedInstanceState.getParcelableSafe<Parcelable>(STATE_DRIVE_PATH) as Path?
            reloadVolumeLists()
            currentDrive = (drives + grants).firstOrNull { it.path == drivePath }
            if (!showingDriveList && currentPath != null && currentDrive != null) {
                scanPath(currentPath!!)
            } else {
                showDriveList()
            }
        } else {
            showDriveList()
        }
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putBoolean(STATE_SHOWING_DRIVES, showingDriveList)
        outState.putParcelable(STATE_CURRENT_PATH, currentPath as? Parcelable)
        outState.putParcelable(STATE_DRIVE_PATH, currentDrive?.path as? Parcelable)
    }

    override fun onDestroyView() {
        cancelScan()
        super.onDestroyView()
    }

    override fun onDestroy() {
        executor.shutdownNow()
        super.onDestroy()
    }

    override fun onDriveClick(drive: DriveVolume) {
        currentDrive = drive
        scanPath(drive.path)
    }

    override fun onDriveUnmountClick(drive: DriveVolume) {
        if (!drive.canUnmount) {
            return
        }
        MaterialAlertDialogBuilder(requireContext())
            .setTitle(R.string.folder_size_unmount_confirm_title)
            .setMessage(getString(R.string.folder_size_unmount_confirm_message, drive.name))
            .setPositiveButton(R.string.folder_size_action_unmount) { _, _ -> unmountDrive(drive) }
            .setNegativeButton(android.R.string.cancel, null)
            .show()
    }

    override fun onEntryClick(entry: FolderSizeEntry) {
        if (entry.isDirectory) {
            scanPath(entry.path)
        }
    }

    private fun unmountDrive(drive: DriveVolume) {
        binding.scanProgress.isVisible = true
        executor.execute {
            val result = StorageVolumeUnmounter.unmountByUuidOrPath(
                drive.volumeUuid,
                drive.displayPath
            )
            mainHandler.post {
                if (!isAdded) {
                    return@post
                }
                binding.scanProgress.isVisible = false
                if (result.isSuccess) {
                    showToast(getString(R.string.folder_size_unmount_success_format, drive.name))
                    showDriveList()
                } else {
                    val error = result.exceptionOrNull()?.message ?: result.exceptionOrNull().toString()
                    showToast(
                        getString(R.string.folder_size_unmount_error_format, drive.name, error)
                    )
                }
            }
        }
    }

    private fun reloadVolumeLists() {
        drives = FolderSizeScanner.listDrives(requireContext())
        grants = FolderSizeScanner.listDocumentTrees(requireContext())
    }

    private fun showDriveList() {
        cancelScan()
        showingDriveList = true
        currentPath = null
        currentDrive = null
        updateBackCallback()
        binding.scanProgress.isVisible = false
        binding.pathText.setText(R.string.folder_size_select_drive)

        reloadVolumeLists()
        val context = requireContext()
        val items = mutableListOf<FolderSizeListItem>()
        if (drives.isEmpty() && grants.isEmpty()) {
            binding.emptyText.setText(R.string.folder_size_no_drives)
            binding.emptyText.fadeToVisibilityUnsafe(true)
            adapter.replace(emptyList())
            return
        }
        binding.emptyText.fadeToVisibilityUnsafe(false)
        if (drives.isNotEmpty()) {
            items += FolderSizeListItem.Section(R.string.folder_size_section_drives)
            for (drive in drives) {
                items += driveItem(drive, context)
            }
        }
        if (grants.isNotEmpty()) {
            items += FolderSizeListItem.Section(R.string.folder_size_section_grants)
            for (grant in grants) {
                items += driveItem(grant, context)
            }
        }
        adapter.replace(items)
    }

    private fun driveItem(drive: DriveVolume, context: android.content.Context): FolderSizeListItem.Drive {
        val subtitle =
            if (drive.totalBytes > 0L) {
                val used = drive.usedBytes.asFileSize().formatHumanReadable(context)
                val total = drive.totalBytes.asFileSize().formatHumanReadable(context)
                val free = drive.freeBytes.asFileSize().formatHumanReadable(context)
                getString(
                    R.string.folder_size_drive_subtitle_format,
                    used,
                    total,
                    free,
                    drive.displayPath
                )
            } else {
                getString(R.string.folder_size_grant_subtitle_format, drive.displayPath)
            }
        val percent =
            if (drive.totalBytes > 0L) {
                ((drive.usedBytes * 100L) / drive.totalBytes).toInt().coerceIn(0, 100)
            } else {
                0
            }
        return FolderSizeListItem.Drive(
            volume = drive,
            subtitle = subtitle,
            percent = percent
        )
    }

    private fun scanPath(path: Path) {
        cancelScan()
        showingDriveList = false
        currentPath = path
        if (currentDrive == null) {
            reloadVolumeLists()
            currentDrive = (drives + grants).firstOrNull {
                path == it.path || path.startsWith(it.path)
            }
        }
        updateBackCallback()
        binding.pathText.text = path.toUserFriendlyString()
        binding.scanProgress.isVisible = true
        binding.emptyText.fadeToVisibilityUnsafe(false)

        cancelled = AtomicBoolean(false)
        val token = cancelled
        scanFuture = executor.submit {
            FolderSizeScanner.scanDirectory(path, token) { result ->
                if (token.get()) {
                    return@scanDirectory
                }
                mainHandler.post {
                    if (!isAdded || token.get() || currentPath != path) {
                        return@post
                    }
                    publishScanResult(result)
                }
            }
        }
    }

    private fun publishScanResult(result: FolderSizeScanResult) {
        binding.scanProgress.isVisible = !result.scannedFully
        val context = requireContext()
        val total = result.totalBytes.coerceAtLeast(1L)
        val items = mutableListOf<FolderSizeListItem>()
        items += FolderSizeListItem.Section(R.string.folder_size_section_contents)
        if (result.entries.isEmpty() && result.scannedFully) {
            binding.emptyText.setText(R.string.folder_size_empty)
            binding.emptyText.fadeToVisibilityUnsafe(true)
            adapter.replace(items)
            return
        }
        binding.emptyText.fadeToVisibilityUnsafe(false)
        for (entry in result.entries) {
            val percent = ((entry.sizeBytes * 100L) / total).toInt().coerceIn(0, 100)
            val subtitle =
                when {
                    entry.error -> getString(R.string.folder_size_entry_partial)
                    entry.isDirectory ->
                        resources.getQuantityString(
                            R.plurals.folder_size_entry_children_format,
                            entry.childCount,
                            entry.childCount
                        )
                    else -> getString(R.string.folder_size_entry_file)
                }
            items += FolderSizeListItem.Entry(
                entry = entry,
                sizeLabel = entry.sizeBytes.asFileSize().formatHumanReadable(context),
                subtitle = subtitle,
                percent = percent
            )
        }
        adapter.replace(items)
    }

    private fun navigateUp(): Boolean {
        val path = currentPath ?: return false
        val drivePath = currentDrive?.path
        if (drivePath != null && path == drivePath) {
            showDriveList()
            return true
        }
        val parent = path.parent
        if (parent == null) {
            showDriveList()
            return true
        }
        if (drivePath != null && !parent.startsWith(drivePath)) {
            showDriveList()
            return true
        }
        scanPath(parent)
        return true
    }

    private fun updateBackCallback() {
        backCallback.isEnabled = !showingDriveList
    }

    private fun cancelScan() {
        cancelled.set(true)
        scanFuture?.cancel(true)
        scanFuture = null
        binding.scanProgress.isVisible = false
    }

    companion object {
        private const val STATE_SHOWING_DRIVES = "showing_drives"
        private const val STATE_CURRENT_PATH = "current_path"
        private const val STATE_DRIVE_PATH = "drive_path"
    }
}
