package com.vknxworks.jellyctrl.ui.admin

import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class TypedNumbersTest {
    @Test fun aNumberIsWorthWhatIsTyped() {
        assertEquals(JsonPrimitive(8097L), TypedNumbers.one("8097"))
        assertEquals(JsonPrimitive(1.5), TypedNumbers.one("1,5"))
        assertEquals(JsonPrimitive(-1L), TypedNumbers.one(" -1\n"))
        assertTrue(TypedNumbers.mayBeOne(" 1,5\n"))
        for (t in listOf("", "-", ",")) { assertTrue(t, TypedNumbers.mayBeOne(t)); assertNull(t, TypedNumbers.one(t)) }
        for (t in listOf("8x", "1.2.3", "1-", "1e5")) assertFalse(t, TypedNumbers.mayBeOne(t))
    }

    @Test fun aLimitCanBeTakenAwayAgain() {
        assertEquals(JsonNull, TypedNumbers.optional(""))
        assertEquals(JsonNull, TypedNumbers.optional("  "))
        assertEquals(JsonPrimitive(13), TypedNumbers.optional("13"))
        assertEquals(JsonPrimitive(0), TypedNumbers.optional(" 0 "))
        for (t in listOf("-", "sixteen", "1a", "7.5", "7,5", "99999999999")) assertNull(t, TypedNumbers.optional(t))
    }

    @Test fun aCommaBeginsTheNextWord() {
        assertEquals(listOf("10.0.0.9"), TypedNumbers.words("10.0.0.9,"))
        assertEquals(listOf("10.0.0.9", "10.0.0.8"), TypedNumbers.words("10.0.0.9, 10.0.0.8"))
        assertEquals(listOf("a b", "c"), TypedNumbers.words("a b\nc,"))
    }

    /** What a server leaves out is shown as not set, and what it sent stays as it is. */
    @Test fun whatJellyfinLeavesOutIsShown() {
        val sent = JsonObject(mapOf("LoginDisclaimer" to JsonPrimitive("Hello"), "SplashscreenEnabled" to JsonPrimitive(false)))
        assertEquals(JsonObject(sent + ("CustomCss" to JsonNull)), LeftOut.shown("branding", sent))
        assertEquals(sent, LeftOut.shown("network", sent))
        assertEquals(JsonObject(emptyMap()), LeftOut.shown("branding", JsonObject(emptyMap())))
    }
}
