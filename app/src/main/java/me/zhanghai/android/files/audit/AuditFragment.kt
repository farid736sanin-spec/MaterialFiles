/*
 * Copyright (c) 2026 Bored Programmer
 * All Rights Reserved.
 */

package me.zhanghai.android.files.audit

import android.os.Bundle
import android.text.Editable
import android.text.TextWatcher
import android.view.LayoutInflater
import android.view.Menu
import android.view.MenuInflater
import android.view.MenuItem
import android.view.View
import android.view.ViewGroup
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.MenuProvider
import androidx.fragment.app.Fragment
import androidx.lifecycle.Lifecycle
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import me.zhanghai.android.files.R
import me.zhanghai.android.files.databinding.AuditFragmentBinding
import me.zhanghai.android.files.ui.ScrollingViewOnApplyWindowInsetsListener
import me.zhanghai.android.files.util.fadeToVisibilityUnsafe

class AuditFragment : Fragment() {
    private lateinit var binding: AuditFragmentBinding
    private lateinit var adapter: AuditAdapter

    private var allEntries: List<AuditEntry> = emptyList()
    private var filterQuery: String = ""
    private var sortColumn: SortColumn = SortColumn.DATE
    private var sortAscending: Boolean = false

    private enum class SortColumn { DATE, OPERATION, BUILD }

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View =
        AuditFragmentBinding.inflate(inflater, container, false)
            .also { binding = it }
            .root

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)

        val activity = requireActivity() as AppCompatActivity
        activity.setSupportActionBar(binding.toolbar)
        activity.supportActionBar!!.setDisplayHomeAsUpEnabled(true)

        activity.addMenuProvider(object : MenuProvider {
            override fun onCreateMenu(menu: Menu, menuInflater: MenuInflater) {
                menuInflater.inflate(R.menu.audit, menu)
            }

            override fun onMenuItemSelected(menuItem: MenuItem): Boolean =
                when (menuItem.itemId) {
                    R.id.action_refresh -> {
                        reload()
                        true
                    }
                    R.id.action_clear -> {
                        confirmClear()
                        true
                    }
                    else -> false
                }
        }, viewLifecycleOwner, Lifecycle.State.RESUMED)

        adapter = AuditAdapter()
        binding.recyclerView.layoutManager =
            LinearLayoutManager(activity, RecyclerView.VERTICAL, false)
        binding.recyclerView.adapter = adapter
        binding.recyclerView.setOnApplyWindowInsetsListener(
            ScrollingViewOnApplyWindowInsetsListener(binding.recyclerView)
        )

        binding.filterEdit.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {}
            override fun afterTextChanged(s: Editable?) {
                filterQuery = s?.toString().orEmpty()
                applyFilterAndSort()
            }
        })

        binding.headerDate.setOnClickListener { toggleSort(SortColumn.DATE) }
        binding.headerOperation.setOnClickListener { toggleSort(SortColumn.OPERATION) }
        binding.headerBuild.setOnClickListener { toggleSort(SortColumn.BUILD) }

        updateSortHeaders()
        reload()
    }

    override fun onResume() {
        super.onResume()
        reload()
    }

    private fun reload() {
        allEntries = AuditStore.list()
        applyFilterAndSort()
    }

    private fun toggleSort(column: SortColumn) {
        if (sortColumn == column) {
            sortAscending = !sortAscending
        } else {
            sortColumn = column
            sortAscending = column != SortColumn.DATE
        }
        updateSortHeaders()
        applyFilterAndSort()
    }

    private fun updateSortHeaders() {
        val arrow = if (sortAscending) " ↑" else " ↓"
        binding.headerDate.text = getString(R.string.audit_column_date) +
            if (sortColumn == SortColumn.DATE) arrow else ""
        binding.headerOperation.text = getString(R.string.audit_column_operation) +
            if (sortColumn == SortColumn.OPERATION) arrow else ""
        binding.headerBuild.text = getString(R.string.audit_column_build) +
            if (sortColumn == SortColumn.BUILD) arrow else ""
    }

    private fun applyFilterAndSort() {
        val query = filterQuery.trim().lowercase()
        var rows = if (query.isEmpty()) {
            allEntries
        } else {
            allEntries.filter { entry ->
                entry.operation.lowercase().contains(query) ||
                    entry.build.lowercase().contains(query) ||
                    entry.details.lowercase().contains(query) ||
                    entry.timestampMillis.toString().contains(query)
            }
        }
        rows = when (sortColumn) {
            SortColumn.DATE ->
                if (sortAscending) rows.sortedBy { it.timestampMillis }
                else rows.sortedByDescending { it.timestampMillis }
            SortColumn.OPERATION ->
                if (sortAscending) rows.sortedBy { it.operation.lowercase() }
                else rows.sortedByDescending { it.operation.lowercase() }
            SortColumn.BUILD ->
                if (sortAscending) rows.sortedBy { it.build.lowercase() }
                else rows.sortedByDescending { it.build.lowercase() }
        }
        binding.emptyView.fadeToVisibilityUnsafe(rows.isEmpty())
        adapter.replace(rows)
        requireActivity().title = getString(R.string.audit_title_with_count, rows.size)
    }

    private fun confirmClear() {
        AlertDialog.Builder(requireContext())
            .setTitle(R.string.audit_clear_title)
            .setMessage(R.string.audit_clear_message)
            .setPositiveButton(android.R.string.ok) { _, _ ->
                AuditStore.clear()
                reload()
            }
            .setNegativeButton(android.R.string.cancel, null)
            .show()
    }
}
