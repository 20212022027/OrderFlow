package com.example.orderflow.utils

import java.time.Instant
import java.time.ZoneId
import java.time.ZoneOffset
import org.junit.Assert.assertEquals
import org.junit.Test

class DisplayDateTimeTest {
    private val utc = ZoneOffset.UTC
    private val plusThree = ZoneOffset.ofHours(3)

    @Test fun epochHidesSecondsAndOffset() {
        val value = Instant.parse("2026-12-16T18:35:57.987Z").toEpochMilli()
        assertEquals("2026-12-16 21:35", DisplayDateTime.dateTime(value, plusThree))
        assertEquals("21:35", DisplayDateTime.time(value, plusThree))
    }

    @Test fun postgresTimestampSupportsShortOffsetAndMicroseconds() {
        val raw = "2026-12-16 18:35:57.987654+00"
        assertEquals("2026-12-16 21:35", DisplayDateTime.dateTimeText(raw, plusThree))
        assertEquals("21:35", DisplayDateTime.timeText(raw, plusThree))
    }

    @Test fun isoOffsetsRepresentTheSameInstant() {
        assertEquals("2026-12-16 18:35", DisplayDateTime.dateTimeText("2026-12-16T21:35:59+03:00", utc))
        assertEquals("18:35", DisplayDateTime.timeText("2026-12-16T18:35Z", utc))
    }

    @Test fun groupedDateMatchesDisplayedLocalTimeAcrossMidnight() {
        val raw = "2026-12-16 23:59:59.999999+00"
        val value = Instant.parse("2026-12-16T23:59:59.999999Z").toEpochMilli()
        assertEquals("2026-12-17", DisplayDateTime.dayText(raw, plusThree))
        assertEquals("2026-12-17", DisplayDateTime.day(value, plusThree))
        assertEquals("02:59", DisplayDateTime.timeText(raw, plusThree))
        assertEquals("02:59", DisplayDateTime.time(value, plusThree))
    }

    @Test fun dateOnlyAndMissingValuesDoNotInventTimes() {
        assertEquals("2026-12-16", DisplayDateTime.dateTimeText("2026-12-16", utc))
        assertEquals("2026-12-16", DisplayDateTime.dayText("2026-12-16", utc))
        assertEquals("Not recorded", DisplayDateTime.timeText("2026-12-16", utc))
        assertEquals("Not recorded", DisplayDateTime.dateTime(null, utc))
        assertEquals("Not yet signed in", DisplayDateTime.dateTimeText(null, utc, "Not yet signed in"))
        assertEquals("Not recorded", DisplayDateTime.dateTimeText("invalid", utc))
    }

    @Test fun zoneRulesHandleSummerAndWinter() {
        val zone = ZoneId.of("Europe/Bucharest")
        assertEquals("14:00", DisplayDateTime.timeText("2026-12-16T12:00:00Z", zone))
        assertEquals("15:00", DisplayDateTime.timeText("2026-07-16T12:00:00Z", zone))
    }
}
