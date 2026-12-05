package com.streamplus.tv.profiles

/** One person's setup on this TV: their own playlists, favourites, library and history. */
data class Profile(val id: String, val name: String)

/** The list of profiles and the rules for changing it, stored one per line as "id, name" separated by a tab. Pure logic. */
object Profiles {
    const val MAX = 6
    const val MAX_NAME = 20
    const val DEFAULT_ID = "p1"

    fun parse(lines: List<String>): List<Profile> =
        lines.mapNotNull { line ->
            val parts = line.split('\t')
            if (parts.size != 2 || parts[0].isBlank() || parts[1].isBlank()) null else Profile(parts[0], parts[1])
        }.distinctBy { it.id }

    fun encode(list: List<Profile>): List<String> = list.map { "${it.id}\t${it.name}" }

    /** A single "Main" profile when none have been made yet. */
    fun ensure(list: List<Profile>): List<Profile> = list.ifEmpty { listOf(Profile(DEFAULT_ID, "Main")) }

    fun cleanName(raw: String): String = raw.replace('\t', ' ').replace('\n', ' ').trim().take(MAX_NAME).trim()

    private fun taken(list: List<Profile>, name: String, exceptId: String? = null) =
        list.any { it.id != exceptId && it.name.equals(name, ignoreCase = true) }

    fun nextId(list: List<Profile>): String =
        "p" + ((list.mapNotNull { it.id.removePrefix("p").toIntOrNull() }.maxOrNull() ?: 0) + 1)

    /** The new list, or null when the name is empty or used, or there are already [MAX] profiles. */
    fun add(list: List<Profile>, rawName: String): List<Profile>? {
        val name = cleanName(rawName)
        if (name.isEmpty() || list.size >= MAX || taken(list, name)) return null
        return list + Profile(nextId(list), name)
    }

    fun rename(list: List<Profile>, id: String, rawName: String): List<Profile>? {
        val name = cleanName(rawName)
        if (name.isEmpty() || list.none { it.id == id } || taken(list, name, id)) return null
        return list.map { if (it.id == id) it.copy(name = name) else it }
    }

    /** The new list, or null when it is the profile in use or the only one left. */
    fun remove(list: List<Profile>, id: String, active: String): List<Profile>? {
        if (id == active || list.size <= 1 || list.none { it.id == id }) return null
        return list.filterNot { it.id == id }
    }
}
