package com.vknxworks.jellyctrl.data.api

import kotlinx.serialization.json.JsonNull
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import java.io.IOException

/*
 * Jellyfin replaces a user's rights, a user's settings, a title's details and its own settings as a whole with what it is
 * sent. Somebody else may have changed them since they were opened here. So they are read again right before saving, and
 * only what was changed here is put on top of that.
 */

/** Jellyfin left out what would be written back: nothing is saved then, as what is missing would be reset. */
class LeftOutException : IOException("left out of the answer")

/** What changed from [before] to [after], put on top of [now]. A list keeps what others added to it or took off. */
fun changedOnto(before: JsonObject, after: JsonObject, now: JsonObject): JsonObject {
    if (now.isEmpty() && before.isNotEmpty()) throw LeftOutException()
    return JsonObject(now + (after.filter { (k, v) -> before[k] != v }.mapValues { (k, v) -> onto(before[k], v, now[k]) }))
}

private fun onto(before: JsonElement?, after: JsonElement, now: JsonElement?): JsonElement {
    if (before !is JsonArray || after !is JsonArray || now !is JsonArray || now == before) return after
    val was = before.map(::name).toSet()
    val wanted = after.map(::name).toSet()
    val there = now.map(::name).toSet()
    return JsonArray(now.filterNot { name(it) in was && name(it) !in wanted } + after.filter { name(it) !in was && name(it) !in there })
}

/** Studios are objects with a name, the other lists are texts. */
private fun name(e: JsonElement): Any = ((e as? JsonObject)?.get("Name") as? JsonPrimitive)?.content ?: e

private fun JsonObject.part(key: String): JsonObject = (this[key] as? JsonObject)?.takeIf { it.isNotEmpty() } ?: throw LeftOutException()

/** What this user may do. */
fun JsonObject.policy(): JsonObject = part("Policy")

/** This user's own settings (languages, subtitles). */
fun JsonObject.configuration(): JsonObject = part("Configuration")

/** Saves a new [name] (null: unchanged) and the rights changed from [before] to [after]; gives back the rights as saved. */
suspend fun JellyfinClient.saveUser(id: String, name: String?, before: JsonObject, after: JsonObject): JsonObject {
    val now = userRaw(id)
    val policy = changedOnto(before, after, now.policy())
    if (name != null) {
        // Sent along with the name, and reset by Jellyfin when it is missing.
        now.configuration()
        updateUser(id, now.withValues(mapOf("Name" to name)))
    }
    if (after != before) updateUserPolicy(id, policy)
    return policy
}

private val oneAtATime = Mutex()

/** Changes these of the signed-in user's own settings. */
suspend fun JellyfinClient.changeUserConfiguration(changes: Map<String, Any?>) = oneAtATime.withLock {
    updateUserConfiguration(currentUserRaw().configuration().withValues(changes))
}

/** The server's settings, all ("") or one section. */
suspend fun JellyfinClient.config(section: String): JsonObject = if (section.isEmpty()) withoutDefaults(serverConfig()) else namedConfig(section)

/** Jellyfin leaves out what has no value, and takes 30 days when the log's days are missing in what it gets. So they are always sent. */
internal fun withoutDefaults(general: JsonObject): JsonObject =
    if (general.isEmpty()) general else JsonObject(mapOf("ActivityLogRetentionDays" to JsonNull) + general)

/** Gives back what was saved. */
suspend fun JellyfinClient.saveConfig(section: String, before: JsonObject, after: JsonObject): JsonObject {
    val config = changedOnto(before, after, config(section))
    if (section.isEmpty()) saveServerConfig(config) else saveNamedConfig(section, config)
    return config
}

/** A title's details. */
suspend fun JellyfinClient.saveItem(id: String, before: JsonObject, after: JsonObject) {
    if (after == before) return
    val now = itemRaw(id)
    if (now["Id"] !is JsonPrimitive) throw LeftOutException()
    updateItem(id, changedOnto(before, after, now))
}
