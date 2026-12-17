package com.example.orderflow.utils

import java.time.Instant
import java.time.LocalDate
import java.time.OffsetDateTime
import java.time.ZoneId
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter
import java.util.Locale

/** UI-only formatting. API timestamps and report filter boundaries remain unchanged. */
internal object DisplayDateTime {
    private const val MISSING = "Not recorded"
    private val dateTimeFormat = DateTimeFormatter.ofPattern("uuuu-MM-dd HH:mm", Locale.ROOT)
    private val dateFormat = DateTimeFormatter.ISO_LOCAL_DATE
    private val timeFormat = DateTimeFormatter.ofPattern("HH:mm", Locale.ROOT)

    private fun zoned(value: Long?, zone: ZoneId): ZonedDateTime? =
        value?.let { Instant.ofEpochMilli(it).atZone(zone) }

    private fun zoned(raw: String?, zone: ZoneId): ZonedDateTime? {
        val text = raw?.trim()?.takeIf { it.isNotEmpty() } ?: return null
        // PostgreSQL JDBC getString uses a space separator and may omit offset minutes.
        val iso = text.replaceFirst(' ', 'T')
        return runCatching { OffsetDateTime.parse(iso).atZoneSameInstant(zone) }.getOrNull()
    }

    private fun plainDate(raw: String?): String? =
        raw?.trim()?.let { runCatching { LocalDate.parse(it).format(dateFormat) }.getOrNull() }

    fun dateTime(value: Long?, zone: ZoneId = ZoneId.systemDefault()): String =
        zoned(value, zone)?.format(dateTimeFormat) ?: MISSING

    fun dateTimeText(raw: String?, zone: ZoneId = ZoneId.systemDefault(), missing: String = MISSING): String =
        zoned(raw, zone)?.format(dateTimeFormat) ?: plainDate(raw) ?: missing

    fun day(value: Long?, zone: ZoneId = ZoneId.systemDefault()): String =
        zoned(value, zone)?.format(dateFormat) ?: MISSING

    fun dayText(raw: String?, zone: ZoneId = ZoneId.systemDefault()): String =
        zoned(raw, zone)?.format(dateFormat) ?: plainDate(raw) ?: MISSING

    fun time(value: Long?, zone: ZoneId = ZoneId.systemDefault()): String =
        zoned(value, zone)?.format(timeFormat) ?: MISSING

    fun timeText(raw: String?, zone: ZoneId = ZoneId.systemDefault()): String =
        zoned(raw, zone)?.format(timeFormat) ?: MISSING
}
