package com.pandakind.steptrail.data.local.converters

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.util.Date

/**
 * Тесты для Room TypeConverter Date <-> Long.
 */
class DateConvertersTest {

    private val converters = DateConverters()

    @Test
    fun `fromTimestamp_validLong_returnsCorrectDate`() {
        val timestamp = 1700000000000L
        val date = converters.fromTimestamp(timestamp)

        assert(date != null)
        assertEquals(timestamp, date!!.time)
    }

    @Test
    fun `fromTimestamp_zero_returnsEpochDate`() {
        val date = converters.fromTimestamp(0L)

        assert(date != null)
        assertEquals(0L, date!!.time)
    }

    @Test
    fun `fromTimestamp_null_returnsNull`() {
        val date = converters.fromTimestamp(null)
        assertNull(date)
    }

    @Test
    fun `dateToTimestamp_validDate_returnsCorrectLong`() {
        val date = Date(1700000000000L)
        val timestamp = converters.dateToTimestamp(date)

        assertEquals(1700000000000L, timestamp)
    }

    @Test
    fun `dateToTimestamp_epoch_returnsZero`() {
        val date = Date(0L)
        val timestamp = converters.dateToTimestamp(date)

        assertEquals(0L, timestamp)
    }

    @Test
    fun `dateToTimestamp_null_returnsNull`() {
        val timestamp = converters.dateToTimestamp(null)
        assertNull(timestamp)
    }

    @Test
    fun `roundTrip_fromTimestamp_toTimestamp`() {
        val original = 1700000000000L
        val date = converters.fromTimestamp(original)
        val restored = converters.dateToTimestamp(date)

        assertEquals(original, restored)
    }

    @Test
    fun `roundTrip_toTimestamp_fromTimestamp`() {
        val original = Date(1700000000000L)
        val timestamp = converters.dateToTimestamp(original)
        val restored = converters.fromTimestamp(timestamp)

        assertEquals(original!!.time, restored!!.time)
    }

    @Test
    fun `multipleTimestamps_preservePrecision`() {
        val timestamps = listOf(0L, 1L, 1000L, 1700000000000L, Long.MAX_VALUE)

        for (ts in timestamps) {
            val date = converters.fromTimestamp(ts)
            val restored = converters.dateToTimestamp(date)
            assertEquals("Failed for timestamp $ts", ts, restored)
        }
    }
}
