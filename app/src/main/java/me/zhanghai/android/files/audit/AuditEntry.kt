/*
 * Copyright (c) 2026 Bored Programmer
 * All Rights Reserved.
 */

package me.zhanghai.android.files.audit

data class AuditEntry(
    val id: Long,
    val timestampMillis: Long,
    val operation: String,
    val build: String,
    val details: String = ""
)
