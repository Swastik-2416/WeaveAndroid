package com.c3team21.weave

import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Test

class ProfileEditTest {
    private val original=JSONObject("""{"id":"abc","name":"Dev","bio":"Writer","username":"dev","language":"Hindi","interests":["Art","Music"]}""")
    private val edit=ProfileEdit.from(original)

    @Test fun unchangedDataIsNeverSent() {
        assertEquals("Hindi",edit.languages)
        assertEquals(0,edit.changes(original).length())
        val patch=edit.copy(name="  Asha ",bio="").changes(original)
        assertEquals(2,patch.length())
        assertEquals("Asha",patch.getString("name"))
        assertEquals("",patch.getString("bio"))
    }
    @Test fun languageAndInterestListsAreTrimmedAndDeduplicated() {
        val patch=edit.copy(languages="Hindi, English, hindi, ",interests="").changes(original)
        assertEquals(listOf("Hindi","English"),patch.strings("languages"))
        assertEquals(0,patch.getJSONArray("interests").length())
        assertFalse(patch.has("language"))
    }
    @Test fun culturalLabelsRoundTripWithoutChangingCustomInterests() {
        val row=JSONObject("""{"interests":["art_music","Pottery"]}""")
        val form=ProfileEdit.from(row)
        assertEquals("Art & Music, Pottery",form.interests)
        val patch=form.copy(interests=form.interests+", Food & Cuisine").changes(row)
        assertEquals(listOf("art_music","Pottery","food_cuisine"),patch.strings("interests"))
    }

    @Test fun validateLimitsAndRequiredName() {
        assertFalse(edit.copy(name="  ").valid)
        assertFalse(edit.copy(name="a".repeat(101)).valid)
        assertTrue(edit.copy(bio="🎨".repeat(150)).valid)
        assertFalse(edit.copy(bio="🎨".repeat(151)).valid)
    }
}
