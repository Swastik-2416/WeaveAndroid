package com.c3team21.weave

import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Test
import java.time.ZoneOffset

class ChatGroupingTest {
    private fun row(user:String,at:String)=JSONObject().put("sender_id",user).put("created_at",at)
    @Test fun runsStopAtSenderTimeAndDayBoundaries() {
        val a=row("a","2026-12-23T23:57:00Z")
        assertTrue(sameRun(a,row("a","2026-12-23T23:55:00Z"),ZoneOffset.UTC))
        assertFalse(sameRun(a,row("b","2026-12-23T23:55:00Z"),ZoneOffset.UTC))
        assertFalse(sameRun(a,row("a","2026-12-23T23:45:00Z"),ZoneOffset.UTC))
        assertFalse(sameRun(a,row("a","2026-12-24T00:01:00Z"),ZoneOffset.UTC))
        assertFalse(sameRun(a,null,ZoneOffset.UTC))
    }
}
