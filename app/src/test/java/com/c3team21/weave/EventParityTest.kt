package com.c3team21.weave

import org.junit.Assert.*
import org.junit.Test
import java.time.Instant

class EventParityTest {
    private val now = Instant.parse("2026-12-23T10:00:00Z")
    private val draft = EventDraft("id","Meetup","",null,"",now.minusSeconds(60),0,"",null,"group",false)

    @Test fun nameOnlyAndPastDatesAreAllowed() {
        assertTrue(draft.valid(now,false))
        val row = draft.payload("user",false)
        assertFalse(row.getBoolean("is_public"))
        listOf("category","event_tags","location","venue","description","latitude","longitude","event_duration")
            .forEach { assertTrue(row.has(it) && row.isNull(it)) }
    }

    @Test fun firstTypeIsStoredVerbatim() {
        val typed = draft.copy(tags="Open mic, #Jazz, dance")
        assertEquals("Open mic",typed.payload("user",false).getString("category"))
        assertEquals("Open mic,#Jazz,dance",typed.payload("user",false).getString("event_tags"))
        assertEquals("Open mic, #Jazz, dance",typed.payload("user",true).getString("event_tags"))
    }

    @Test fun editPreservesTypeOrderAndDuration() {
        assertEquals(listOf("Custom","A","B"),initialEventTypes("Custom"," A, , B"))
        assertEquals(listOf("A","Custom"),initialEventTypes("Custom"," A, Custom"))
        val cleared = draft.payload("user",true)
        assertFalse(cleared.has("event_duration"))
        assertTrue(cleared.has("category") && cleared.isNull("category"))
    }

    @Test fun databaseCharacterAndStepperLimits() {
        assertTrue(draft.copy(tags="🎤".repeat(100),minutes=1499).valid(now,false))
        assertFalse(draft.copy(tags="🎤".repeat(101)).valid(now,false))
        assertFalse(draft.copy(location="a".repeat(301)).valid(now,false))
        assertFalse(draft.copy(minutes=1500).valid(now,false))
        val boundary = draft.copy(tags="a,"+"b".repeat(1998))
        assertTrue(boundary.valid(now,false))
        assertFalse(boundary.valid(now,true))
    }
}
