package com.magma.player.ui.atmosphere

import java.time.Instant
import java.time.ZoneId
import org.junit.Assert.assertEquals
import org.junit.Test

class FujiSeasonTest {
    @Test
    fun previewsFollowTheMonthAndHemisphere() {
        val utc = ZoneId.of("UTC")
        val april = Instant.parse("2026-04-04T12:00:00Z").epochSecond
        val december = Instant.parse("2026-12-04T12:00:00Z").epochSecond
        assertEquals(GroveSeason.SPRING, groveSeason(april, utc, null))
        assertEquals(GroveSeason.AUTUMN, groveSeason(april, utc, -34.6))
        assertEquals(GroveSeason.WINTER, groveSeason(december, utc, 41.9))
        assertEquals(GroveSeason.SUMMER, groveSeason(december, utc, -34.6))
    }

    @Test
    fun seasonsChangeAtLocalMidnight() {
        val rollover = Instant.parse("2026-02-28T15:15:00Z").epochSecond
        assertEquals(GroveSeason.SPRING, groveSeason(rollover, ZoneId.of("Asia/Tokyo"), 35.4))
        assertEquals(GroveSeason.WINTER, groveSeason(rollover, ZoneId.of("Europe/Rome"), 41.9))
    }
}

