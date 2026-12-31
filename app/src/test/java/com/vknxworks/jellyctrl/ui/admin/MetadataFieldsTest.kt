package com.vknxworks.jellyctrl.ui.admin

import com.vknxworks.jellyctrl.data.api.withValues
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.jsonObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class MetadataFieldsTest {
    private fun worth(k: String, t: String) = Json.parseToJsonElement("{}").jsonObject.withValues(mapOf(k to MetadataFields.worth(k, t)))[k]

    @Test fun aRatingTypedWithACommaIsThatRating() {
        assertEquals(JsonPrimitive(7.5), worth("CommunityRating", "7,5"))
        assertEquals(JsonPrimitive(88L), worth("CriticRating", "88"))
        assertEquals(JsonNull, worth("CommunityRating", ""))
    }

    @Test fun whatIsNoNumberOrDateYetIsNotSaved() {
        for (t in listOf("7.5x", "-", ",")) assertFalse(t, MetadataFields.fits("CommunityRating", t))
        for (t in listOf("19x", "1999.5")) assertFalse(t, MetadataFields.fits("ProductionYear", t))
        for (t in listOf("1.5.2020", "2020")) assertFalse(t, MetadataFields.fits("PremiereDate", t))
        for (t in listOf("", "2020-05-01", "2020-05-01T00:00:00.0000000Z")) assertTrue(t, MetadataFields.fits("PremiereDate", t))
        assertTrue(MetadataFields.fits("ProductionYear", ""))
    }

    @Test fun studiosAreObjectsWithAName() =
        assertEquals("""[{"Name":"One"},{"Name":"Two"}]""", worth("Studios", "One, Two,").toString())

    @Test fun theSortNameIsTheOneJellyfinTakes() {
        val own = Json.parseToJsonElement("""{"SortName":"film","ForcedSortName":null}""").jsonObject
        assertEquals("film", MetadataFields.shown(own, "ForcedSortName"))
        assertEquals("a", MetadataFields.shown(own.withValues(mapOf("ForcedSortName" to "a")), "ForcedSortName"))
        assertNull(MetadataFields.worth("ForcedSortName", " "))
    }
}
