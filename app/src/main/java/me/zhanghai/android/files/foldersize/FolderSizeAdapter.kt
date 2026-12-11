/*
 * Copyright (c) 2026 Bored Programmer
 * All Rights Reserved.
 */

package me.zhanghai.android.files.foldersize

import android.view.ViewGroup
import androidx.annotation.StringRes
import androidx.core.view.isVisible
import androidx.recyclerview.widget.RecyclerView
import me.zhanghai.android.files.R
import me.zhanghai.android.files.databinding.FolderSizeDriveItemBinding
import me.zhanghai.android.files.databinding.FolderSizeEntryItemBinding
import me.zhanghai.android.files.databinding.FolderSizeSectionItemBinding
import me.zhanghai.android.files.ui.SimpleAdapter
import me.zhanghai.android.files.util.layoutInflater

sealed class FolderSizeListItem {
    data class Section(@StringRes val titleRes: Int) : FolderSizeListItem()

    data class Drive(
        val volume: DriveVolume,
        val subtitle: String,
        val percent: Int
    ) : FolderSizeListItem()

    data class Entry(
        val entry: FolderSizeEntry,
        val sizeLabel: String,
        val subtitle: String,
        val percent: Int
    ) : FolderSizeListItem()
}

class FolderSizeAdapter(
    private val listener: Listener
) : SimpleAdapter<FolderSizeListItem, RecyclerView.ViewHolder>() {
    override val hasStableIds: Boolean
        get() = true

    override fun getItemId(position: Int): Long =
        when (val item = getItem(position)) {
            is FolderSizeListItem.Section -> item.titleRes.toLong()
            is FolderSizeListItem.Drive ->
                item.volume.displayPath.hashCode().toLong()
            is FolderSizeListItem.Entry ->
                item.entry.path.toString().hashCode().toLong()
        }

    override fun getItemViewType(position: Int): Int =
        when (getItem(position)) {
            is FolderSizeListItem.Section -> VIEW_TYPE_SECTION
            is FolderSizeListItem.Drive -> VIEW_TYPE_DRIVE
            is FolderSizeListItem.Entry -> VIEW_TYPE_ENTRY
        }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): RecyclerView.ViewHolder =
        when (viewType) {
            VIEW_TYPE_SECTION ->
                SectionHolder(
                    FolderSizeSectionItemBinding.inflate(parent.context.layoutInflater, parent, false)
                )
            VIEW_TYPE_DRIVE ->
                DriveHolder(
                    FolderSizeDriveItemBinding.inflate(parent.context.layoutInflater, parent, false)
                )
            VIEW_TYPE_ENTRY ->
                EntryHolder(
                    FolderSizeEntryItemBinding.inflate(parent.context.layoutInflater, parent, false)
                )
            else -> throw IllegalArgumentException(viewType.toString())
        }

    override fun onBindViewHolder(holder: RecyclerView.ViewHolder, position: Int) {
        when (val item = getItem(position)) {
            is FolderSizeListItem.Section -> (holder as SectionHolder).bind(item)
            is FolderSizeListItem.Drive -> (holder as DriveHolder).bind(item)
            is FolderSizeListItem.Entry -> (holder as EntryHolder).bind(item)
        }
    }

    private class SectionHolder(
        private val binding: FolderSizeSectionItemBinding
    ) : RecyclerView.ViewHolder(binding.root) {
        fun bind(item: FolderSizeListItem.Section) {
            binding.titleText.setText(item.titleRes)
        }
    }

    private inner class DriveHolder(
        private val binding: FolderSizeDriveItemBinding
    ) : RecyclerView.ViewHolder(binding.root) {
        fun bind(item: FolderSizeListItem.Drive) {
            binding.titleText.text = item.volume.name
            binding.subtitleText.text = item.subtitle
            binding.percentText.text = "${item.percent}%"
            binding.progress.setProgressCompat(item.percent, true)
            binding.root.setOnClickListener { listener.onDriveClick(item.volume) }
            binding.unmountButton.isVisible = item.volume.canUnmount
            if (item.volume.canUnmount) {
                binding.unmountButton.setOnClickListener {
                    listener.onDriveUnmountClick(item.volume)
                }
            } else {
                binding.unmountButton.setOnClickListener(null)
            }
        }
    }

    private inner class EntryHolder(
        private val binding: FolderSizeEntryItemBinding
    ) : RecyclerView.ViewHolder(binding.root) {
        fun bind(item: FolderSizeListItem.Entry) {
            binding.titleText.text = item.entry.name
            binding.subtitleText.text = item.subtitle
            binding.sizeText.text = item.sizeLabel
            binding.progress.setProgressCompat(item.percent, true)
            binding.iconImage.setImageResource(
                if (item.entry.isDirectory) {
                    R.drawable.directory_icon_white_24dp
                } else {
                    R.drawable.file_icon_white_24dp
                }
            )
            binding.root.isClickable = item.entry.isDirectory
            binding.root.isFocusable = item.entry.isDirectory
            if (item.entry.isDirectory) {
                binding.root.setOnClickListener { listener.onEntryClick(item.entry) }
            } else {
                binding.root.setOnClickListener(null)
            }
        }
    }

    interface Listener {
        fun onDriveClick(drive: DriveVolume)
        fun onDriveUnmountClick(drive: DriveVolume)
        fun onEntryClick(entry: FolderSizeEntry)
    }

    companion object {
        private const val VIEW_TYPE_SECTION = 0
        private const val VIEW_TYPE_DRIVE = 1
        private const val VIEW_TYPE_ENTRY = 2
    }
}
