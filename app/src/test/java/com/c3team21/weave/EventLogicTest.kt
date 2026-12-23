package com.c3team21.weave

import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Test
import java.time.*

class EventLogicTest {
    private val now=Instant.parse("2026-12-22T10:00:00Z")
    private fun row(id:String,hours:Int)=JSONObject().put("id",id).put("date",now.plusSeconds(hours*3600L).toString())
        .put("location","Patiala, Punjab").put("latitude",30.34).put("longitude",76.38).put("category","Dance")
    @Test fun endBoundaryAndFallback() {
        assertTrue(TownEvent(row("a",-3)).ended(now))
        assertFalse(TownEvent(row("a",-2)).ended(now))
        assertTrue(TownEvent(row("a",-2).put("event_duration","1h 30m")).ended(now))
        assertEquals(150,durationMinutes("2 hours 30 minutes"))
    }
    @Test fun filtersPublicEventsAndKeepsHistoryInDateSort() {
        val index=TownIndex(mapOf("InTown" to listOf(row("a",2),row("p",3).put("is_public",false),row("past",-5))),now)
        assertEquals(listOf("a","past"),index.feed(TownFilter()).map { it.id })
        assertEquals(listOf("a"),index.feed(TownFilter(EventSort.Relevance)).map { it.id })
        assertEquals(listOf("past","a"),index.feed(TownFilter(EventSort.Date,true)).map { it.id })
        assertEquals(setOf("a"),index.trending(null))
    }
    @Test fun locationAndCategory() {
        val e=TownEvent(row("a",1))
        assertTrue(e.matches(TownFilter(location="Patiala 147001, India",category=Culture.Arts)))
        assertFalse(e.matches(TownFilter(location="Delhi, India")))
        assertFalse(e.matches(TownFilter(origin=Place(0.0,0.0),nearby=true)))
    }
    @Test fun filtersUseRawTypesAndVenue() {
        val event=TownEvent(row("a",1).put("event_tags","Classical Music,Food").put("venue","Old Hall"))
        assertTrue(event.matches(TownFilter(type="Dance",location="hall")))
        assertTrue(event.matches(TownFilter(type="Music")))
        assertFalse(event.matches(TownFilter(type="Art")))
        assertNull(event.image)
    }
    @Test fun distanceFallsBackToStoredValue() {
        val index=TownIndex(mapOf("InTown" to listOf(row("far",2).put("distance",23),row("near",1).put("distance",3))),now)
        assertEquals(listOf("near","far"),index.feed(TownFilter(EventSort.Distance)).map {it.id})
    }
    @Test fun dateDefaultsToWholeHourAtLeastOneHourAway() {
        val t=now.atZone(ZoneOffset.UTC)
        assertEquals(t.plusHours(1),defaultEventTime(t))
        assertEquals(t.plusHours(2),defaultEventTime(t.plusMinutes(1)))
    }
    @Test fun nearbyDuplicatesAndTrendingWindow() {
        val index=TownIndex(mapOf("InTown" to listOf(row("near",3),row("far",340).put("latitude",31.0))),now)
        assertEquals(listOf("near"),index.duplicates("Kite festival",Place(30.34,76.38)).map { it.id })
        assertEquals(setOf("near"),index.trending(null))
    }
}
