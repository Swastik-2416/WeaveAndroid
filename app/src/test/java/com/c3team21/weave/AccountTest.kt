package com.c3team21.weave

import org.junit.Assert.*
import org.junit.Test
import java.time.Instant

class AccountTest {
    @Test fun usernamesRespectEverySeparatorRule() {
        listOf("me","a._b","ab..c","_abc","abc.","foo_.bar","x__z","x y","a".repeat(31)).forEach {
            assertFalse(it,validHandle(it))
        }
        assertTrue(validHandle("a_2.b"))
    }
    @Test fun changesExpireAfterThirtyDays() {
        val now=Instant.parse("2026-01-31T00:00:00Z")
        val recent=listOf("2026-01-02T00:00:00Z","2026-01-25T00:00:00Z")
        assertEquals(0,handleChangesLeft(recent,now))
        assertEquals(1,handleChangesLeft(recent,now.plusSeconds(2*86400)))
        assertEquals(2,handleChangesLeft(emptyList(),now))
    }
    @Test fun passwordsRequireAllSixChecks() {
        val good="Abcdef1!"
        assertTrue(passwordRules("old",good,good).all {it})
        listOf("abcdef1!","Abcdefg!","Abcdef12","Ab1!").forEach {
            assertFalse(passwordRules("old",it,it).all {it})
        }
        assertFalse(passwordRules(good,good,good).all {it})
        assertFalse(passwordRules("old",good,"different").all {it})
    }
}
