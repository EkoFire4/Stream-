package com.streamplus.tv.backup

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.longOrNull
import kotlinx.serialization.json.put

/**
 * A backup is one JSON file holding the app's saved preferences, so a new TV or a reinstall can pick up
 * where the old one left off. Pure logic: the Android side hands in the preference maps and gets maps back.
 * The file contains playlist logins and the PIN hash, so it should be kept private.
 */
object Backup {
    const val VERSION = 1
    const val MAX_BYTES = 4 * 1024 * 1024

    /** The preference files that make up "my setup". Anything else in a file is ignored on restore. */
    val PROFILE_SECTIONS = listOf("stream_plus", "library", "watch_history")
    val SECTIONS = PROFILE_SECTIONS + "profiles"

    private val json = Json { ignoreUnknownKeys = true }

    fun encode(sections: Map<String, Map<String, Any?>>, exportedAt: Long): String {
        val root = buildJsonObject {
            put("app", "Sportiva")
            put("version", VERSION)
            put("exportedAt", exportedAt)
            put("sections", buildJsonObject {
                for ((name, prefs) in sections) {
                    if (name !in SECTIONS) continue
                    put(name, buildJsonObject {
                        for ((key, value) in prefs) typed(value)?.let { put(key, it) }
                    })
                }
            })
        }
        return json.encodeToString(JsonObject.serializer(), root)
    }

    private fun typed(value: Any?): JsonElement? = when (value) {
        is String -> buildJsonObject { put("t", "s"); put("v", value) }
        is Boolean -> buildJsonObject { put("t", "b"); put("v", value) }
        is Int -> buildJsonObject { put("t", "i"); put("v", value) }
        is Long -> buildJsonObject { put("t", "l"); put("v", value) }
        is Float -> buildJsonObject { put("t", "f"); put("v", value.toDouble()) }
        is Set<*> -> buildJsonObject {
            put("t", "ss")
            put("v", buildJsonArray { value.filterIsInstance<String>().forEach { add(JsonPrimitive(it)) } })
        }
        else -> null
    }

    class Restored(val sections: Map<String, Map<String, Any>>, val exportedAt: Long)

    /** Reads a backup file. Returns an error message instead when the file can't be used. */
    fun decode(text: String): Pair<Restored?, String?> {
        if (text.length > MAX_BYTES) return null to "That file is too big to be a backup."
        val root = runCatching { json.parseToJsonElement(text).jsonObject }.getOrNull()
            ?: return null to "That isn't a backup file."
        if (root["app"]?.jsonPrimitive?.contentOrNull != "Sportiva") return null to "That isn't a Sportiva backup."
        val version = root["version"]?.jsonPrimitive?.intOrNull ?: return null to "That backup has no version."
        if (version > VERSION) return null to "That backup is from a newer Sportiva. Update the app first."
        val sections = root["sections"] as? JsonObject ?: return null to "That backup is empty."
        val out = LinkedHashMap<String, Map<String, Any>>()
        for (name in SECTIONS) {
            val prefs = sections[name] as? JsonObject ?: continue
            val values = LinkedHashMap<String, Any>()
            for ((key, element) in prefs) {
                val o = element as? JsonObject ?: continue
                val v = o["v"]
                when (o["t"]?.jsonPrimitive?.contentOrNull) {
                    "s" -> (v as? JsonPrimitive)?.takeIf { it.isString }?.content?.let { values[key] = it }
                    "b" -> (v as? JsonPrimitive)?.booleanOrNull?.let { values[key] = it }
                    "i" -> (v as? JsonPrimitive)?.intOrNull?.let { values[key] = it }
                    "l" -> (v as? JsonPrimitive)?.longOrNull?.let { values[key] = it }
                    "f" -> (v as? JsonPrimitive)?.doubleOrNull?.let { values[key] = it.toFloat() }
                    "ss" -> (v as? JsonArray)?.let { arr ->
                        values[key] = arr.mapNotNull { (it as? JsonPrimitive)?.takeIf { p -> p.isString }?.content }.toSet()
                    }
                }
            }
            out[name] = values
        }
        if (out.isEmpty()) return null to "That backup has nothing in it."
        return Restored(out, root["exportedAt"]?.jsonPrimitive?.longOrNull ?: 0L) to null
    }
}
