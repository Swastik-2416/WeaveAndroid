package com.c3team21.weave

import org.json.JSONObject
import org.json.JSONArray
import org.junit.Test
import org.junit.Assert.*

class CommunityTest {
    @Test fun ranksByRegionInterestsAndMemberCount() {
        val group=JSONObject().put("categories",JSONArray(listOf("art_music"))).put("state","Goa")
        val viewer=JSONObject().put("interests",JSONArray(listOf("Art Music"))).put("state","Goa")
        assertEquals(7.0,relevance(group,viewer,0),0.001)
        assertTrue(relevance(group,null,8)>relevance(group,null,2))
        assertTrue(relevance(group,viewer,0)>relevance(group,null,50))
    }
}
