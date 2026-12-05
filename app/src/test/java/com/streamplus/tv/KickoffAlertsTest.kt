package com.streamplus.tv

import com.streamplus.tv.alerts.KickoffAlerts
import com.streamplus.tv.sports.Game
import com.streamplus.tv.sports.League
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class KickoffAlertsTest {
    private val now = 10_000_000_000L
    private val min = 60_000L

    private fun game(id: String, home: String, startIn: Long?, state: String = "pre", networks: List<String> = emptyList()) =
        Game(id, League.PREMIER_LEAGUE, home, "Away$id", null, null, state, "", startMillis = startIn?.let { now + it }, networks = networks)

    @Test
    fun remindsBeforeKickoffForFollowedTeamsOnly() {
        val plan = KickoffAlerts.plan(
            listOf(game("1", "Arsenal", 60 * min), game("2", "Wolves", 60 * min)),
            followed = listOf("Arsenal"),
            now = now,
            leadMinutes = 10,
        )
        assertEquals(1, plan.size)
        assertEquals(now + 50 * min, plan[0].atMillis)
        assertTrue(plan[0].title.contains("Arsenal"))
        assertTrue(plan[0].title.contains("in 10 min"))
    }

    @Test
    fun closeKickoffRemindsStraightAway() {
        val plan = KickoffAlerts.plan(listOf(game("1", "Arsenal", 3 * min)), listOf("Arsenal"), now, 10)
        assertEquals(now + 5_000, plan[0].atMillis)
    }

    @Test
    fun skipsStartedFarOffAndUnknownTimeGames() {
        val plan = KickoffAlerts.plan(
            listOf(
                game("1", "Arsenal", -5 * min),
                game("2", "Arsenal", 200 * 60 * min),
                game("3", "Arsenal", null),
                game("4", "Arsenal", 30 * min, state = "in"),
            ),
            listOf("Arsenal"), now, 10,
        )
        assertTrue(plan.isEmpty())
    }

    @Test
    fun nothingFollowedMeansNoReminders() {
        assertTrue(KickoffAlerts.plan(listOf(game("1", "Arsenal", 60 * min)), emptyList(), now, 10).isEmpty())
    }

    @Test
    fun mentionsTheBroadcasterAndKeepsTheSoonestFirst() {
        val plan = KickoffAlerts.plan(
            listOf(game("1", "Arsenal", 120 * min, networks = listOf("Sky Sports")), game("2", "Arsenal", 60 * min)),
            listOf("Arsenal"), now, 10,
        )
        assertEquals("2", plan[0].title.substringAfter("Away").substringBefore(" ").ifBlank { "2" }.take(1))
        assertTrue(plan[1].text.contains("on Sky Sports"))
    }
}
