/*
 * Copyright (c) 2026 Bored Programmer
 * All Rights Reserved.
 */

package me.zhanghai.android.files.sysmonitor

import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.view.LayoutInflater
import android.view.Menu
import android.view.MenuInflater
import android.view.MenuItem
import android.view.View
import android.view.ViewGroup
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.MenuProvider
import androidx.fragment.app.Fragment
import androidx.lifecycle.Lifecycle
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import me.zhanghai.android.files.R
import me.zhanghai.android.files.databinding.SystemMonitorFragmentBinding
import me.zhanghai.android.files.file.asFileSize
import me.zhanghai.android.files.ui.ScrollingViewOnApplyWindowInsetsListener
import kotlin.math.roundToInt

class SystemMonitorFragment : Fragment() {
    private lateinit var binding: SystemMonitorFragmentBinding
    private lateinit var adapter: SystemMonitorAdapter

    private val handler = Handler(Looper.getMainLooper())
    private val refreshRunnable = object : Runnable {
        override fun run() {
            reload()
            handler.postDelayed(this, REFRESH_INTERVAL_MS)
        }
    }

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View =
        SystemMonitorFragmentBinding.inflate(inflater, container, false)
            .also { binding = it }
            .root

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)

        val activity = requireActivity() as AppCompatActivity
        activity.setSupportActionBar(binding.toolbar)
        activity.supportActionBar!!.setDisplayHomeAsUpEnabled(true)
        activity.title = getString(R.string.system_monitor_title)

        activity.addMenuProvider(object : MenuProvider {
            override fun onCreateMenu(menu: Menu, menuInflater: MenuInflater) {
                menuInflater.inflate(R.menu.system_monitor, menu)
            }

            override fun onMenuItemSelected(menuItem: MenuItem): Boolean =
                when (menuItem.itemId) {
                    R.id.action_refresh -> {
                        reload()
                        true
                    }
                    else -> false
                }
        }, viewLifecycleOwner, Lifecycle.State.RESUMED)

        adapter = SystemMonitorAdapter()
        binding.recyclerView.layoutManager =
            LinearLayoutManager(activity, RecyclerView.VERTICAL, false)
        binding.recyclerView.adapter = adapter
        binding.recyclerView.setOnApplyWindowInsetsListener(
            ScrollingViewOnApplyWindowInsetsListener(binding.recyclerView)
        )
    }

    override fun onResume() {
        super.onResume()
        reload()
        // Second sample soon so CPU usage has a meaningful delta.
        handler.postDelayed(refreshRunnable, CPU_SAMPLE_INTERVAL_MS)
    }

    override fun onPause() {
        handler.removeCallbacks(refreshRunnable)
        super.onPause()
    }

    private fun reload() {
        val context = requireContext()
        val snapshot = SystemMonitorCollector.collect(context)
        val items = mutableListOf<SystemMonitorListItem>()

        items += SystemMonitorListItem.Section(R.string.system_monitor_section_storage)
        if (snapshot.storages.isEmpty()) {
            items += SystemMonitorListItem.Metric(
                id = "storage_empty",
                title = getString(R.string.system_monitor_storage_unavailable),
                subtitle = "",
                percent = 0
            )
        } else {
            for (storage in snapshot.storages) {
                val used = storage.usedBytes.asFileSize().formatHumanReadable(context)
                val total = storage.totalBytes.asFileSize().formatHumanReadable(context)
                val free = storage.freeBytes.asFileSize().formatHumanReadable(context)
                items += SystemMonitorListItem.Metric(
                    id = "storage:${storage.path}",
                    title = storage.name,
                    subtitle = getString(
                        R.string.system_monitor_storage_subtitle_format,
                        used,
                        total,
                        free
                    ),
                    percent = storage.usedPercent
                )
            }
        }

        items += SystemMonitorListItem.Section(R.string.system_monitor_section_memory)
        val memory = snapshot.memory
        val usedMem = memory.usedBytes.asFileSize().formatHumanReadable(context)
        val totalMem = memory.totalBytes.asFileSize().formatHumanReadable(context)
        val availMem = memory.availableBytes.asFileSize().formatHumanReadable(context)
        items += SystemMonitorListItem.Metric(
            id = "memory",
            title = getString(R.string.system_monitor_memory_title),
            subtitle = getString(
                R.string.system_monitor_memory_subtitle_format,
                usedMem,
                totalMem,
                availMem
            ),
            percent = memory.usedPercent
        )

        items += SystemMonitorListItem.Section(R.string.system_monitor_section_cpu)
        val cpu = snapshot.cpu
        val cpuPercent = cpu.usagePercent.roundToInt().coerceIn(0, 100)
        items += SystemMonitorListItem.Metric(
            id = "cpu",
            title = getString(R.string.system_monitor_cpu_title),
            subtitle = getString(
                R.string.system_monitor_cpu_subtitle_format,
                cpu.coreCount
            ),
            percent = cpuPercent
        )

        items += SystemMonitorListItem.Section(R.string.system_monitor_section_processes)
        if (snapshot.processes.isEmpty()) {
            items += SystemMonitorListItem.Metric(
                id = "processes_empty",
                title = getString(R.string.system_monitor_processes_empty),
                subtitle = getString(R.string.system_monitor_processes_empty_hint),
                percent = 0
            )
        } else {
            for (process in snapshot.processes) {
                items += SystemMonitorListItem.Process(
                    info = process,
                    memoryLabel = process.memoryBytes.asFileSize().formatHumanReadable(context)
                )
            }
        }

        adapter.replace(items)
    }

    companion object {
        private const val REFRESH_INTERVAL_MS = 2000L
        private const val CPU_SAMPLE_INTERVAL_MS = 400L
    }
}
