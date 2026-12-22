package com.c3team21.weave

import org.junit.Assert.*
import org.junit.Test

class SlidingTabsTest {
    @Test fun centersAndEdges() {
        for(i in 0..4) assertEquals(i.toFloat(),tabPosition((i+.5f)/5,5,false),.001f)
        assertEquals(0f,tabPosition(-1f,5,false),0f)
        assertEquals(4f,tabPosition(2f,5,false),0f)
    }
    @Test fun tracksBetweenTabsAndMirrors() {
        assertEquals(1.5f,tabPosition(.4f,5,false),.001f)
        assertEquals(3f,tabPosition(.3f,5,true),.001f)
    }
}
