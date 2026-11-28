package com.jonfu.plurmeet.util

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class StaleAgeFormatterTest {
    @Test
    fun liveUnderOneMinute() {
        val now = 1_700_000_000_000L
        val recent = now - 30_000L
        assertTrue(StaleAgeFormatter.isLive(recent, now))
        assertEquals("Live", StaleAgeFormatter.label(recent, now))
    }

    @Test
    fun oneMinuteAgoSingular() {
        val now = 1_700_000_000_000L
        val stale = now - 60_000L
        assertFalse(StaleAgeFormatter.isLive(stale, now))
        assertEquals("(1 minute ago)", StaleAgeFormatter.label(stale, now))
    }

    @Test
    fun minutesAgoPlural() {
        val now = 1_700_000_000_000L
        val stale = now - 12 * 60_000L
        assertEquals("(12 minutes ago)", StaleAgeFormatter.label(stale, now))
        assertEquals(
            "Alex (12 minutes ago)",
            StaleAgeFormatter.annotatedName("Alex", stale, now),
        )
        assertEquals(
            "Last known (12 minutes ago)",
            StaleAgeFormatter.memberListAgeLine(stale, now),
        )
    }

    @Test
    fun unknownNeverLooksLive() {
        assertEquals(
            "Sam (unknown)",
            StaleAgeFormatter.annotatedName("Sam", null),
        )
    }
}
