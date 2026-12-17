package com.example.orderflow.ui.notifications

import com.example.orderflow.data.repository.InAppNotification
import org.junit.Assert.*
import org.junit.Test

class NotificationReadStateTest {
    private fun notification(id: String, read: Boolean = false) =
        InAppNotification(id, "NEW_ORDER", "Title $id", "Message $id", null, read, 123L)

    @Test fun readingOneKeepsPageOrderAndOtherRows() {
        val rows = listOf(notification("a"), notification("b"), notification("c", true))
        val updated = markReadOnPage(rows, "b", false)
        assertEquals(rows.map { it.id }, updated.map { it.id })
        assertEquals(listOf(rows[0], rows[1].copy(read = true), rows[2]), updated)
        assertFalse(rows[1].read)
    }

    @Test fun readAllKeepsAllRowsInAllMode() {
        val rows = listOf(notification("a"), notification("b", true))
        assertEquals(rows.map { it.copy(read = true) }, markReadOnPage(rows, null, false))
    }

    @Test fun unreadModeRemovesOnlyReadRows() {
        val rows = listOf(notification("a"), notification("b"), notification("c"))
        assertEquals(listOf(rows[0], rows[2]), markReadOnPage(rows, "b", true))
        assertTrue(markReadOnPage(rows, null, true).isEmpty())
    }

    @Test fun unknownIdDoesNotChangeAllPage() {
        val rows = listOf(notification("a"), notification("b", true))
        assertEquals(rows, markReadOnPage(rows, "unknown", false))
    }
}
