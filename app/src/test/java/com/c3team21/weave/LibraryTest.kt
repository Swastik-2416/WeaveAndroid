package com.c3team21.weave

import java.io.File
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Test

class LibraryTest {
    private val assets=File("src/main/assets")
    private val books=JSONObject(File(assets,"library.json").readText()).getJSONArray("collections").rows()

    @Test fun completeOfflineLibrary() {
        assertEquals(8,books.size)
        assertEquals(92,books.sumOf {it.getJSONArray("stories").length()})
        for(book in books) {
            val cover=book.getString("coverImage")
            assertTrue(cover,File(assets,"images/$cover.jpg").isFile)
            for(story in book.getJSONArray("stories").rows()) {
                val image=story.getString("image")
                assertTrue(image,File(assets,"images/$image.jpg").isFile)
                assertTrue(story.getString("story").isNotBlank())
            }
        }
    }
}
