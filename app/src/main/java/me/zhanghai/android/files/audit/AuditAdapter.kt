/*
 * Copyright (c) 2026 Bored Programmer
 * All Rights Reserved.
 */

package me.zhanghai.android.files.audit

import android.text.format.DateFormat
import android.view.ViewGroup
import androidx.recyclerview.widget.DiffUtil
import androidx.recyclerview.widget.RecyclerView
import me.zhanghai.android.files.databinding.AuditItemBinding
import me.zhanghai.android.files.ui.ListAdapter
import me.zhanghai.android.files.util.layoutInflater
import java.util.Date

class AuditAdapter : ListAdapter<AuditEntry, AuditAdapter.ViewHolder>(CALLBACK) {
    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): ViewHolder =
        ViewHolder(
            AuditItemBinding.inflate(parent.context.layoutInflater, parent, false)
        )

    override fun onBindViewHolder(holder: ViewHolder, position: Int) {
        holder.bind(getItem(position))
    }

    fun replace(list: List<AuditEntry>) {
        replace(list, clear = false)
    }

    class ViewHolder(
        private val binding: AuditItemBinding
    ) : RecyclerView.ViewHolder(binding.root) {
        fun bind(entry: AuditEntry) {
            val context = binding.root.context
            val date = Date(entry.timestampMillis)
            val dateText = DateFormat.getMediumDateFormat(context).format(date)
            val timeText = DateFormat.getTimeFormat(context).format(date)
            binding.dateText.text = "$dateText $timeText"
            binding.operationText.text = entry.operation
            binding.buildText.text = entry.build
            binding.root.contentDescription = listOf(
                entry.operation,
                binding.dateText.text,
                entry.build,
                entry.details
            ).filter { it.isNotBlank() }.joinToString(" · ")
        }
    }

    companion object {
        private val CALLBACK = object : DiffUtil.ItemCallback<AuditEntry>() {
            override fun areItemsTheSame(oldItem: AuditEntry, newItem: AuditEntry): Boolean =
                oldItem.id == newItem.id

            override fun areContentsTheSame(oldItem: AuditEntry, newItem: AuditEntry): Boolean =
                oldItem == newItem
        }
    }
}
