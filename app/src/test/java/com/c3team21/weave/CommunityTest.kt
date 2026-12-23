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

    @Test fun filterUsesGroupStatusTagAndTextTogether() {
        fun item(id:String,group:String,status:String)=JSONObject().put("id",id).put("title","Kite making")
            .put("tags",JSONArray(listOf("craft"))).put("status",status).put("community_id",group)
        val data=listOf(item("a","art","open"),item("b","art","resolved"),item("c","food","open"))
        assertEquals(listOf("a"),questions(data,"art","open","craft","KITE",true).map { it.id })
        assertTrue(questions(data,"art","open","music","",false).isEmpty())
        assertEquals("b",questions(data,"art","resolved","","",false).single().id)
    }

    @Test fun bestAnswersPreserveNestedReplies() {
        fun item(id:String,votes:Int,parent:String?=null)=JSONObject().put("id",id)
            .put("parent_answer_id",parent).put("upvote_count",votes)
        val data=listOf(item("a",1),item("b",4),item("child",10,"b"))
        assertEquals(listOf("b","child","a"),answerRows(data,true).map { it.first.id })
        assertEquals(listOf("a","b","child"),answerRows(data,false).map { it.first.id })
    }

    @Test fun creationRequiresDescriptionAndNormalizesOptionalFields() {
        val form=GroupForm("id","  Studio ","About","Art, art, music","",false,"Respect\n\nPrivacy",null)
        assertTrue(form.valid)
        assertFalse(form.copy(about=" ").valid)
        val row=form.payload("owner")
        assertEquals("Studio",row.field("name"))
        assertEquals("Private",row.field("type"))
        assertEquals(listOf("Art","music"),row.strings("categories"))
        assertEquals(listOf("Respect","Privacy"),row.strings("rules"))
        assertFalse(row.has("state"))
    }

    @Test fun adminEditsPreserveIdentityAndClearRegion() {
        val form=GroupForm("id","Studio","About","Art","",true,"Respect",null)
        val patch=form.editFields()
        assertFalse(patch.has("created_by"))
        assertFalse(patch.has("id"))
        assertTrue(patch.has("state") && patch.isNull("state"))
        assertFalse(form.copy(tags="a".repeat(101)).valid)
        assertFalse(form.copy(rules=List(51) {"Rule"}.joinToString("\n")).valid)
    }
}
