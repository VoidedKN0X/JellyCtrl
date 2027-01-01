package com.vknxworks.jellyctrl.data.api

import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test

/** Jellyfin replaces whole objects with what it is sent: only what was changed here may differ from what it has now. */
class ChangesTest {
    private fun j(text: String) = Json.parseToJsonElement(text) as JsonObject
    private val before = j("""{"IsAdministrator":true,"MaxActiveSessions":0,"EnabledFolders":["a","b"]}""")
    private fun with(text: String) = JsonObject(before + j(text))

    @Test fun `what was changed elsewhere stays`() {
        val now = j("""{"IsAdministrator":true,"MaxActiveSessions":3,"EnabledFolders":["a","b"],"New":1}""")
        assertEquals(JsonObject(now + j("""{"IsAdministrator":false}""")), changedOnto(before, with("""{"IsAdministrator":false}"""), now))
        assertEquals(now, changedOnto(before, before, now))
    }

    @Test fun `a list keeps what others added or took off`() {
        val now = j("""{"EnabledFolders":["b","c"]}""")
        assertEquals(j("""{"EnabledFolders":["b","c","d"]}"""), changedOnto(before, with("""{"EnabledFolders":["a","b","d"]}"""), now))
        assertEquals(j("""{"EnabledFolders":["c"]}"""), changedOnto(before, with("""{"EnabledFolders":["a"]}"""), now))
    }

    @Test fun `a list nobody else changed is taken as typed, also in another order`() =
        assertEquals(with("""{"EnabledFolders":["b","a"]}"""), changedOnto(before, with("""{"EnabledFolders":["b","a"]}"""), before))

    @Test fun `studios are told apart by name`() {
        val was = j("""{"Studios":[{"Name":"One","Id":"1"}]}""")
        val now = j("""{"Studios":[{"Name":"One","Id":"1"},{"Name":"Two","Id":"2"}]}""")
        assertEquals(j("""{"Studios":[{"Name":"One","Id":"1"},{"Name":"Two","Id":"2"},{"Name":"Three"}]}"""), changedOnto(was, j("""{"Studios":[{"Name":"One"},{"Name":"Three"}]}"""), now))
    }

    @Test fun `rights or settings that aren't named are never written as empty`() {
        assertThrows(LeftOutException::class.java) { j("""{"Name":"alice"}""").policy() }
        assertThrows(LeftOutException::class.java) { j("""{"Policy":null}""").policy() }
        assertThrows(LeftOutException::class.java) { j("""{"Policy":{}}""").policy() }
        assertThrows(LeftOutException::class.java) { j("""{"Policy":{"IsAdministrator":true}}""").configuration() }
        assertThrows(LeftOutException::class.java) { changedOnto(before, with("""{"IsAdministrator":false}"""), j("{}")) }
    }

    /** Another General setting changed: the log's days stay as they are, with and without a limit. */
    @Test fun theLogsDaysAreAlwaysSent() {
        fun saved(server: String): JsonElement? {
            val before = withoutDefaults(Json.parseToJsonElement(server).jsonObject)
            val edited = JsonObject(before + ("ServerName" to JsonPrimitive("New")))
            return changedOnto(before, edited, withoutDefaults(Json.parseToJsonElement(server).jsonObject))["ActivityLogRetentionDays"]
        }
        assertEquals(JsonNull, saved("""{"ServerName":"Old"}"""))
        assertEquals(JsonPrimitive(30), saved("""{"ServerName":"Old","ActivityLogRetentionDays":30}"""))
        assertEquals(JsonObject(emptyMap()), withoutDefaults(JsonObject(emptyMap())))
    }
}
