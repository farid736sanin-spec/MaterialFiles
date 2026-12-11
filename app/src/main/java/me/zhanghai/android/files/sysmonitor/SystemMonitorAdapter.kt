/*
 * Copyright (c) 2026 Bored Programmer
 * All Rights Reserved.
 */

package me.zhanghai.android.files.sysmonitor

import android.view.ViewGroup
import androidx.annotation.StringRes
import androidx.recyclerview.widget.RecyclerView
import me.zhanghai.android.files.databinding.SystemMonitorMetricItemBinding
import me.zhanghai.android.files.databinding.SystemMonitorProcessItemBinding
import me.zhanghai.android.files.databinding.SystemMonitorSectionItemBinding
import me.zhanghai.android.files.ui.SimpleAdapter
import me.zhanghai.android.files.util.layoutInflater

sealed class SystemMonitorListItem {
    data class Section(@StringRes val titleRes: Int) : SystemMonitorListItem()

    data class Metric(
        val id: String,
        val title: String,
        val subtitle: String,
        val percent: Int
    ) : SystemMonitorListItem()

    data class Process(val info: ProcessInfo, val memoryLabel: String) : SystemMonitorListItem()
}

class SystemMonitorAdapter : SimpleAdapter<SystemMonitorListItem, RecyclerView.ViewHolder>() {
    override val hasStableIds: Boolean
        get() = true

    override fun getItemId(position: Int): Long =
        when (val item = getItem(position)) {
            is SystemMonitorListItem.Section -> item.titleRes.toLong()
            is SystemMonitorListItem.Metric -> item.id.hashCode().toLong()
            is SystemMonitorListItem.Process -> item.info.pid.toLong() shl 16
        }

    override fun getItemViewType(position: Int): Int =
        when (getItem(position)) {
            is SystemMonitorListItem.Section -> VIEW_TYPE_SECTION
            is SystemMonitorListItem.Metric -> VIEW_TYPE_METRIC
            is SystemMonitorListItem.Process -> VIEW_TYPE_PROCESS
        }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): RecyclerView.ViewHolder =
        when (viewType) {
            VIEW_TYPE_SECTION ->
                SectionHolder(
                    SystemMonitorSectionItemBinding.inflate(parent.context.layoutInflater, parent, false)
                )
            VIEW_TYPE_METRIC ->
                MetricHolder(
                    SystemMonitorMetricItemBinding.inflate(parent.context.layoutInflater, parent, false)
                )
            VIEW_TYPE_PROCESS ->
                ProcessHolder(
                    SystemMonitorProcessItemBinding.inflate(parent.context.layoutInflater, parent, false)
                )
            else -> throw IllegalArgumentException(viewType.toString())
        }

    override fun onBindViewHolder(holder: RecyclerView.ViewHolder, position: Int) {
        when (val item = getItem(position)) {
            is SystemMonitorListItem.Section -> (holder as SectionHolder).bind(item)
            is SystemMonitorListItem.Metric -> (holder as MetricHolder).bind(item)
            is SystemMonitorListItem.Process -> (holder as ProcessHolder).bind(item)
        }
    }

    private class SectionHolder(
        private val binding: SystemMonitorSectionItemBinding
    ) : RecyclerView.ViewHolder(binding.root) {
        fun bind(item: SystemMonitorListItem.Section) {
            binding.titleText.setText(item.titleRes)
        }
    }

    private class MetricHolder(
        private val binding: SystemMonitorMetricItemBinding
    ) : RecyclerView.ViewHolder(binding.root) {
        fun bind(item: SystemMonitorListItem.Metric) {
            binding.titleText.text = item.title
            binding.subtitleText.text = item.subtitle
            binding.percentText.text = "${item.percent}%"
            binding.progress.setProgressCompat(item.percent, true)
        }
    }

    private class ProcessHolder(
        private val binding: SystemMonitorProcessItemBinding
    ) : RecyclerView.ViewHolder(binding.root) {
        fun bind(item: SystemMonitorListItem.Process) {
            binding.nameText.text = item.info.name
            val packageName = item.info.packageName
            binding.detailText.text =
                if (!packageName.isNullOrEmpty() && packageName != item.info.name) {
                    "PID ${item.info.pid} · $packageName"
                } else {
                    "PID ${item.info.pid}"
                }
            binding.memoryText.text = item.memoryLabel
        }
    }

    companion object {
        private const val VIEW_TYPE_SECTION = 0
        private const val VIEW_TYPE_METRIC = 1
        private const val VIEW_TYPE_PROCESS = 2
    }
}
