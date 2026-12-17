package com.example.orderflow.ui.manager.business

internal object CsvCodec {
    const val MAX_BYTES = 2 * 1024 * 1024
    const val MAX_IMPORT_ROWS = 500
    fun encode(rows: List<List<String>>): String = "\uFEFF" + rows.joinToString("\r\n", postfix = "\r\n") { row ->
        row.joinToString(",") { raw ->
            val safe = if (raw.trimStart().firstOrNull() in listOf('=', '+', '-', '@') || raw.firstOrNull() in listOf('\t','\r','\n')) "'" + raw else raw
            "\"" + safe.replace("\"", "\"\"") + "\""
        }
    }
    fun decode(text: String): List<List<String>> {
        val s = text.removePrefix("\uFEFF")
        require(s.length <= MAX_BYTES) { "File is too large" }
        val rows = mutableListOf<List<String>>()
        val row = mutableListOf<String>()
        val field = StringBuilder()
        var quoted = false; var closed = false; var i = 0
        fun finishField() { row.add(field.toString()); field.setLength(0); closed = false; require(row.size <= 30) { "Too many columns" } }
        fun finishRow() { finishField(); if (row.any { it.isNotBlank() }) { rows.add(row.toList()); require(rows.size <= MAX_IMPORT_ROWS + 1) { "Maximum 500 data rows" } }; row.clear() }
        while (i < s.length) {
            val c = s[i++]
            if (quoted) {
                if (c == '"') { if (i < s.length && s[i] == '"') { field.append('"'); i++ } else { quoted = false; closed = true } }
                else field.append(c)
            } else when (c) {
                ',' -> finishField()
                '\r','\n' -> { if (c == '\r' && i < s.length && s[i] == '\n') i++; finishRow() }
                '"' -> { require(!closed && field.isEmpty()) { "Unexpected quote" }; quoted = true }
                else -> { require(!closed) { "Unexpected text after quote" }; field.append(c) }
            }
        }
        require(!quoted) { "Unclosed quoted field" }
        if (field.isNotEmpty() || row.isNotEmpty() || closed) finishRow()
        require(rows.isNotEmpty()) { "Empty CSV" }
        return rows
    }
    fun money(cents: Long): String = java.math.BigDecimal.valueOf(cents, 2).toPlainString()
}
