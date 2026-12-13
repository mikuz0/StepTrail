package com.pandakind.steptrail.ui.main

import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * Тесты для конвертера длительности formatDuration.
 */
class FormatDurationTest {

    @Test
    fun `zeroSeconds_returns0000`() {
        assertEquals("00:00", formatDuration(0))
    }

    @Test
    fun `59Seconds_returns0059`() {
        assertEquals("00:59", formatDuration(59))
    }

    @Test
    fun `60Seconds_returns0100`() {
        assertEquals("01:00", formatDuration(60))
    }

    @Test
    fun `90Seconds_returns0130`() {
        assertEquals("01:30", formatDuration(90))
    }

    @Test
    fun `3599Seconds_returns5959`() {
        assertEquals("59:59", formatDuration(3599))
    }

    @Test
    fun `3600Seconds_returns010000`() {
        assertEquals("01:00:00", formatDuration(3600))
    }

    @Test
    fun `3661Seconds_returns010101`() {
        assertEquals("01:01:01", formatDuration(3661))
    }

    @Test
    fun `3723Seconds_returns010203`() {
        assertEquals("01:02:03", formatDuration(3723))
    }

    @Test
    fun `86400Seconds_returns240000`() {
        assertEquals("24:00:00", formatDuration(86400))
    }

    @Test
    fun `90061Seconds_returns250101`() {
        assertEquals("25:01:01", formatDuration(90061))
    }

    @Test
    fun `120Seconds_returns0200`() {
        assertEquals("02:00", formatDuration(120))
    }

    @Test
    fun `1Second_returns0001`() {
        assertEquals("00:01", formatDuration(1))
    }
}
