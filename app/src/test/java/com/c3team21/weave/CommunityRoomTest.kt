package com.c3team21.weave

import org.json.*
import org.junit.Assert.*
import org.junit.Test
import java.time.Instant

class CommunityRoomTest {
    private val group=JSONObject().put("id","g").put("name","Arts & Crafts")
    @Test fun chatStartsWithOnlySelfAndPreservesExistingParticipants() {
        val chat=newGroupChat(group,"first")
        assertEquals("Arts & Crafts Chat",chat.getString("group_name"))
        assertTrue(chat.getBoolean("is_group"))
        assertEquals(listOf("first"),chat.strings("participant_ids"))
        assertEquals(listOf("first","me"),participantsWith(chat,"me"))
        assertEquals(listOf("first"),participantsWith(chat,"first"))
    }
    @Test fun groupMessagesHaveRequiredReceiverAndDirectMessagesKeepRecipient() {
        val chat=newGroupChat(group,"me")
        val msg=chatMessage(chat,"me"," hi ")
        assertEquals(chat.id,msg.getString("conversation_id"))
        assertEquals("me",msg.getString("receiver_id"))
        assertEquals("hi",msg.getString("content"))
        chat.put("is_group",false).put("participant_ids",JSONArray(listOf("me","you")))
        assertEquals("you",chatMessage(chat,"me","Hi").getString("receiver_id"))
    }
    @Test fun communityEventsIncludeHistoryAndRespectVisibility() {
        fun event(id:String,g:String,public:Boolean)=TownEvent(JSONObject().put("id",id).put("community_id",g)
            .put("date",Instant.EPOCH.toString()).put("is_public",public))
        val all=listOf(event("old","g",true),event("private","g",false),event("other","h",true))
        assertEquals(listOf("old"),communityEvents(all,"g",false).map {it.id})
        assertEquals(listOf("old","private"),communityEvents(all,"g",true).map {it.id})
    }

    @Test fun attachmentPathsMatchSwiftStorage() {
        val message=chatMessage(newGroupChat(group,"me"),"me","")
        val folder="conversations/"+message.field("conversation_id")+"/"+message.id+"/"
        attachChatMedia(message,"audio/mp4")
        assertEquals(folder+"voice.m4a",message.field("audio_url"))
        assertFalse(message.has("image_urls"))
        attachChatMedia(message,"application/pdf")
        assertEquals(listOf(folder+"document.pdf"),message.strings("image_urls"))
        attachChatMedia(message,"video/mp4")
        assertEquals(listOf(folder+"video.mp4"),message.strings("image_urls"))
    }
}
