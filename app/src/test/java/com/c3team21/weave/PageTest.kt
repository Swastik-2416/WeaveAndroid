package com.c3team21.weave

import org.junit.Assert.*
import org.junit.Test

class PageTest {
    @Test fun linesStayWholeAndNoTextIsLost() {
        val ends=listOf(22,48,70,95,125,144)
        val pages=pageLines(ends.size,50) {ends[it]}
        assertEquals(listOf(0..1,2..3,4..5),pages)
        assertEquals(ends.indices.toList(),pageLines(ends.size,10) {ends[it]}.flatten())
    }
    @Test fun turnOrCancel() {
        assertEquals(0,turnDirection(.12f,2,4))
        assertEquals(-1,turnDirection(-.56f,2,4))
        assertEquals(1,turnDirection(.7f,0,4))
        assertEquals(0,turnDirection(.7f,4,4))
        assertEquals(0,turnDirection(-.8f,0,4))
    }
}
