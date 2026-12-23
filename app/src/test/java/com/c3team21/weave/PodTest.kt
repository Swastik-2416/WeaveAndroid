package com.c3team21.weave

import java.time.Instant
import org.junit.Assert.*
import org.junit.Test

class PodTest {
    private val now=Instant.parse("2026-12-23T00:00:00Z")
    private val meetup=PodDraft("  Explore  ","","physical","Art","Park",8,3,Place(28.0,77.0))
    @Test fun physicalPlanExpiresOnTime() {
        val pod=meetup.row("user","community",now)
        assertEquals("Explore",pod.getString("title"))
        assertEquals("community",pod.getString("community_id"))
        assertEquals("user",pod.getString("created_by"))
        assertEquals(28.0,pod.getDouble("latitude"),0.01)
        assertEquals("2026-12-23T03:00:00Z",pod.getString("expires_at"))
        assertFalse(pod.has("member_count"))
        assertFalse(pod.has("audio_room_id"))
    }
    @Test fun switchingTypeDoesNotExposeMeetupLocation() {
        val pod=meetup.copy(type="audioRoom").row("u","g",now)
        assertFalse(pod.has("location"))
        assertFalse(pod.has("latitude"))
        assertTrue(pod.has("audio_room_id"))
    }
    @Test fun validateLifespanCapacityAndText() {
        assertTrue(meetup.copy(cap=50,hours=48).valid)
        assertFalse(meetup.copy(cap=1).valid)
        assertFalse(meetup.copy(title="  ").valid)
        assertFalse(meetup.copy(hours=49).valid)
        assertFalse(meetup.copy(description="🎤".repeat(1001)).valid)
    }

    @Test fun capacityCountsHostExactlyOnce() {
        val pod=meetup.row("host","g",now)
        fun membership(id:String,user:String)=org.json.JSONObject().put("pod_id",id).put("user_id",user)
        assertEquals(listOf("host"),podRoster(pod,emptyList()))
        assertEquals(listOf("host","me"),podRoster(pod,listOf(membership(pod.id,"host"),
            membership(pod.id,"me"),membership("other","else"))))
    }
}
