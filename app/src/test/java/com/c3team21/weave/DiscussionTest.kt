package com.c3team21.weave

import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Test

class DiscussionTest {
    private fun comment(id:String,parent:String?=null)=JSONObject().put("id",id).put("parent_comment_id",parent)
    private val tree=DiscussionTree(listOf(
        comment("a"),comment("b"),comment("a1","a"),comment("a2","a"),
        comment("a11","a1"),comment("a111","a11"),comment("a1111","a111")
    ))

    @Test fun keepsRepliesWithTheirParent() {
        val rows=tree.visible(null,emptySet())
        assertEquals(listOf("a","a1","a11","a111","a2","b"),rows.map { it.row.id })
        assertEquals(listOf(0,1,2,3,1,0),rows.map { it.depth })
        assertEquals(1,rows[3].replies)
    }

    @Test fun elbowsStopAtLastSibling() {
        val rows=tree.visible(null,emptySet())
        assertEquals(setOf(0),rows.first { it.row.id=="a11" }.continuing)
        assertTrue(rows.first { it.row.id=="a2" }.continuing.isEmpty())
    }

    @Test fun collapsedSubtreeKeepsSiblings() {
        val rows=tree.visible(null,setOf("a1"))
        assertEquals(listOf("a","a1","a2","b"),rows.map { it.row.id })
    }

    @Test fun focusedThreadResetsDepth() {
        val rows=tree.visible("a111",emptySet())
        assertEquals(listOf("a111","a1111"),rows.map { it.row.id })
        assertEquals(listOf(0,1),rows.map { it.depth })
    }

    @Test fun missingParentDoesNotTurnReplyIntoRoot() {
        val rows=DiscussionTree(listOf(comment("a","missing"))).visible(null,emptySet())
        assertTrue(rows.isEmpty())
    }
}
