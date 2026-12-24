package com.c3team21.weave

import java.time.Instant
import kotlin.math.ln1p
import org.json.JSONObject

private class Suggestion(row:JSONObject,now:Instant) {
    val id=row.field("candidate_id")
    private val mutual=row.optInt("mutual_follow_count")
    private val communities=row.optInt("shared_community_count")
    private val events=row.optInt("shared_event_count")
    private val reverse=row.optBoolean("is_reverse_follower")
    private val similar=row.optBoolean("is_profile_match")
    private val recency=row.field("last_login").instant()?.let {
        (10.0-(now.epochSecond-it.epochSecond)/172800.0).coerceAtLeast(0.0)
    } ?: 0.0
    val score=(if(reverse) 40 else 0)+8*ln1p(mutual.toDouble())+5*communities+4*events+(if(similar) 6 else 0)+recency
    val outsideNetwork=similar && !reverse && mutual+communities+events==0
    val reason=when {
        reverse -> "Follows you"
        mutual==1 -> "1 mutual connection"
        mutual>1 -> "$mutual mutual connections"
        communities>0 -> "In $communities of your communities"
        events>0 -> "Attended events with you"
        similar -> "Similar interests"
        else -> "Suggested for you"
    }
}

internal fun rankSuggestions(rows:List<JSONObject>,now:Instant,limit:Int=20):Map<String,String> {
    val pool=rows.map { Suggestion(it,now) }.distinctBy { it.id }
    val ranked=pool.sortedByDescending { it.score }
    // Swift reserves a fifth of the list for people outside the viewer's network.
    val first=ranked.take((limit-maxOf(1,limit/5)).coerceAtLeast(0))
    return (first+pool.filter { it.outsideNetwork }+ranked).distinctBy { it.id }.take(limit).associate { it.id to it.reason }
}
