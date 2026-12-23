package com.c3team21.weave

import org.junit.Assert.*
import org.junit.Test
import java.time.Instant

class EventDraftTest {
    private val now = Instant.parse("2026-12-23T10:00:00Z")
    private fun draft(group: String? = null) = EventDraft(
        "id", "  Gathering  ", " Description ", Culture.Arts, "music,art",
        now.plusSeconds(3600), 90, "Place", Place(30.0, 76.0), group, false
    )

    @Test fun creationContainsOwnershipAndFields() {
        val draft = draft()
        assertTrue(draft.valid(now, false))
        val row = draft.payload("user", false)
        assertEquals("id", row.getString("id"))
        assertEquals("user", row.getString("created_by"))
        assertEquals("user", row.getString("organizer_id"))
        assertTrue(row.getBoolean("is_public"))
        assertEquals("Gathering", row.getString("name"))
        assertEquals("Place", row.getString("location"))
        assertEquals(now.plusSeconds(3600).toString(), row.getString("date"))
        assertEquals("1h 30m", row.getString("event_duration"))
    }

    @Test fun editOmitsOwnershipAndScope() {
        val row = draft("community").payload("user", true)
        listOf("id", "created_by", "organizer_id", "community_id", "is_public")
            .forEach { assertFalse(row.has(it)) }
        assertEquals("Gathering", row.getString("name"))
    }

    @Test fun blankNamesAreRejected() {
        assertFalse(draft().copy(name = "   ").valid(now, false))
    }
}
