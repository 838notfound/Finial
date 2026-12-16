package com.finial.clock.domain

import java.time.ZoneId
import java.time.ZonedDateTime
import org.junit.Assert.assertEquals
import org.junit.Test

class NextAlarmCalculatorTest {

    @Test
    fun `one shot triggers today if in future and tomorrow if passed`() {
        val zone = ZoneId.of("Asia/Kolkata")
        val now = ZonedDateTime.of(2026, 12, 13, 7, 15, 0, 0, zone).toInstant().toEpochMilli()

        val laterToday = NextAlarmCalculator.computeNextBaseOccurrenceMillis(
            hour = 7,
            minute = 30,
            daysMask = DaysMask.ONCE,
            nowMillis = now,
            zoneId = zone
        )
        val expectedToday = ZonedDateTime.of(2026, 12, 13, 7, 30, 0, 0, zone).toInstant().toEpochMilli()
        assertEquals(expectedToday, laterToday)

        val tomorrow = NextAlarmCalculator.computeNextBaseOccurrenceMillis(
            hour = 7,
            minute = 0,
            daysMask = DaysMask.ONCE,
            nowMillis = now,
            zoneId = zone
        )
        val expectedTomorrow = ZonedDateTime.of(2026, 12, 14, 7, 0, 0, 0, zone).toInstant().toEpochMilli()
        assertEquals(expectedTomorrow, tomorrow)
    }

    @Test
    fun `recurring alarm skips to matching weekday across week wrap`() {
        val zone = ZoneId.of("UTC")
        val sundayNight = ZonedDateTime.of(2026, 12, 13, 22, 0, 0, 0, zone).toInstant().toEpochMilli()
        val mask = Weekday.MON.bit or Weekday.FRI.bit

        val next = NextAlarmCalculator.computeNextBaseOccurrenceMillis(6, 45, mask, sundayNight, zone)
        val expected = ZonedDateTime.of(2026, 12, 14, 6, 45, 0, 0, zone).toInstant().toEpochMilli()
        assertEquals(expected, next)
    }

    @Test
    fun `dst spring forward advances nonexistent wall clock time cleanly`() {
        val ny = ZoneId.of("America/New_York")
        val beforeJump = ZonedDateTime.of(2026, 3, 8, 1, 30, 0, 0, ny).toInstant().toEpochMilli()
        val next = NextAlarmCalculator.computeNextBaseOccurrenceMillis(2, 30, DaysMask.EVERY_DAY, beforeJump, ny)
        val expected = ZonedDateTime.of(2026, 3, 8, 3, 30, 0, 0, ny).toInstant().toEpochMilli()
        assertEquals(expected, next)
    }

    @Test
    fun `dst fall back does not double fire during repeated hour`() {
        val ny = ZoneId.of("America/New_York")
        val first0130 = ZonedDateTime.of(2026, 11, 1, 1, 30, 0, 0, ny).toInstant().toEpochMilli()
        val afterFirst0130BeforeSecond = first0130 + 35 * 60_000L

        val nextAfterFiring = NextAlarmCalculator.computeNextBaseOccurrenceMillis(
            hour = 1,
            minute = 30,
            daysMask = DaysMask.EVERY_DAY,
            nowMillis = afterFirst0130BeforeSecond,
            zoneId = ny
        )
        val expectedNextDay = ZonedDateTime.of(2026, 11, 2, 1, 30, 0, 0, ny).toInstant().toEpochMilli()
        assertEquals(expectedNextDay, nextAfterFiring)
    }

    @Test
    fun `countdown formatting covers seconds minutes hours and days`() {
        val now = 1_000_000L
        assertEquals("Ringing now", NextAlarmCalculator.formatCountdown(now, now))
        assertEquals("in 30s", NextAlarmCalculator.formatCountdown(now + 30_000L, now))
        assertEquals("in 12 min", NextAlarmCalculator.formatCountdown(now + 12 * 60_000L, now))
        assertEquals("in 3 hr 15 min", NextAlarmCalculator.formatCountdown(now + (3 * 60 + 15) * 60_000L, now))
        assertEquals("in 2 days 4 hr", NextAlarmCalculator.formatCountdown(now + (52 * 60) * 60_000L, now))
    }

    @Test
    fun `plinth status estimates server now with monotonic delta`() {
        val status = PlinthStatus(
            app = "Plinth",
            apiVersion = 1,
            serverPort = 8420,
            deviceTimeMillis = 1_765_560_000_000L,
            syncedAtElapsedRealtimeMillis = 50_000L,
            timezone = "Asia/Kolkata",
            use24Hour = false,
            defaultSnoozeMinutes = 9,
            defaultVolumeRamp = true,
            authRequired = false,
            nextAlarm = null
        )
        assertEquals(1_765_560_015_000L, status.estimatedServerNowMillis(65_000L))
    }

    @Test
    fun `plinth media estimatedPositionMillis advances cleanly when playing and clamps at duration`() {
        val playing = PlinthMediaState(
            active = true,
            isPlaying = true,
            state = "playing",
            title = "Track",
            artist = "Artist",
            album = "Album",
            sourceApp = "Player",
            durationMillis = 120_000L,
            positionMillis = 100_000L,
            reportedPositionMillis = 100_000L,
            playbackSpeed = 1.5f,
            hasArtwork = false,
            artworkUrl = null,
            artworkRevision = 1,
            syncedAtElapsedRealtimeMillis = 50_000L
        )
        // +10s * 1.5x = +15s -> 115_000ms
        assertEquals(115_000L, playing.estimatedPositionMillis(60_000L))
        // Clamps to durationMillis (120_000ms)
        assertEquals(120_000L, playing.estimatedPositionMillis(80_000L))

        val paused = playing.copy(isPlaying = false, state = "paused")
        assertEquals(100_000L, paused.estimatedPositionMillis(90_000L))

        val inactive = playing.copy(active = false)
        assertEquals(0L, inactive.estimatedPositionMillis(90_000L))
    }
}
