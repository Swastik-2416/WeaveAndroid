package com.c3team21.weave

import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Test
import java.time.Instant

class ProfileTest {
    @Test fun draftTargetsRespectPrivateEventsAndMembership() {
        val group=JSONObject().put("id","group")
        val event=TownEvent(JSONObject().put("id","event").put("community_id","group").put("is_public",false))
        val drafts=draftTargets(listOf(group),listOf(event),setOf("event-event-group","event-event-","other",null))
        assertEquals(setOf(null,"event-event-group"),drafts.keys)
        assertEquals(group,drafts["event-event-group"]!!.row)
        assertEquals(event,drafts["event-event-group"]!!.shared)
    }

    @Test fun suggestionsRankFollowersAndReserveRoomForSharedInterests() {
        val now=Instant.parse("2026-01-31T00:00:00Z")
        val reverse=JSONObject().put("candidate_id","a").put("is_reverse_follower",true)
        val recent=JSONObject().put("candidate_id","b").put("last_login",now.toString())
        val similar=JSONObject().put("candidate_id","c").put("is_profile_match",true)
        val ranked=rankSuggestions(listOf(recent,similar,reverse),now,2)
        assertEquals(listOf("a","c"),ranked.keys.toList())
        assertEquals("Follows you",ranked["a"])
        assertEquals(listOf("a","b"),rankSuggestions(listOf(recent,reverse),now).keys.toList())
    }

    @Test fun connectionListsRespectDirectionAndBlocks() {
        fun edge(a:String,b:String)=JSONObject().put("follower_id",a).put("following_id",b)
        val edges=listOf(edge("a","me"),edge("me","b"),edge("x","me"),edge("me","b"),edge("b","z"))
        assertEquals(listOf("a"),connectionIds(edges,"me",false,setOf("x")))
        assertEquals(listOf("b"),connectionIds(edges,"me",true,setOf("x")))
    }

    @Test fun pastEventsSeparateAttendanceFromHosting() {
        val now=Instant.parse("2026-01-01T00:00:00Z")
        fun event(id:String,offset:Long,owner:String)=TownEvent(JSONObject().put("id",id)
            .put("organizer_id",owner).put("date",now.plusSeconds(offset).toString()))
        val events=listOf(event("old",-60,"me"),event("future",60,"me"),event("other",-20,"a"),event("new",-1,"me"))
        val joined=setOf("future","other")
        assertEquals(listOf("other"),pastEvents(events,"me",joined,false,now).map {it.id})
        assertEquals(listOf("new","old"),pastEvents(events,"me",joined,true,now).map {it.id})
    }
}
