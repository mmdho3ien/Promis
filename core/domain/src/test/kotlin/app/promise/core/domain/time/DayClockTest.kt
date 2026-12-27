package app.promise.core.domain.time

import com.google.common.truth.Truth.assertThat
import org.junit.Test
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZonedDateTime

class DayClockTest {
    private val utc = ZoneId.of("UTC")

    private fun clockAt(isoLocal: String, zone: ZoneId = utc): DayClock {
        val instant = ZonedDateTime.parse("$isoLocal[${zone.id}]").toInstant()
        return object : DayClock {
            override fun nowInstant(): Instant = instant
            override fun zoneId(): ZoneId = zone
        }
    }

    @Test
    fun `late night study at 03_59_59 counts toward previous logical day`() {
        val clock = clockAt("2026-12-27T03:59:59+00:00")
        assertThat(clock.logicalDateAt()).isEqualTo(LocalDate.of(2026, 12, 26))
    }

    @Test
    fun `midnight 00_00_00 still counts toward previous logical day`() {
        val clock = clockAt("2026-12-27T00:00:00+00:00")
        assertThat(clock.logicalDateAt()).isEqualTo(LocalDate.of(2026, 12, 26))
    }

    @Test
    fun `exact 04_00_00 starts new logical day`() {
        val clock = clockAt("2026-12-27T04:00:00+00:00")
        assertThat(clock.logicalDateAt()).isEqualTo(LocalDate.of(2026, 12, 27))
    }

    @Test
    fun `saturday 03_30 AM still belongs to previous saturday quest cycle`() {
        // 2026-12-26 is Saturday; before 04:00 AM logical date is Friday 2026-12-25 -> anchor 2026-12-19
        val beforeReset = clockAt("2026-12-26T03:30:00+00:00")
        assertThat(beforeReset.questWeekAnchorAt()).isEqualTo(LocalDate.of(2026, 12, 19))

        // At Saturday 04:00 AM, new weekly quest cycle begins -> anchor 2026-12-26
        val atReset = clockAt("2026-12-26T04:00:00+00:00")
        assertThat(atReset.questWeekAnchorAt()).isEqualTo(LocalDate.of(2026, 12, 26))
    }

    @Test
    fun `friday late night and sunday afternoon resolve to same saturday quest anchor`() {
        val sunday = clockAt("2026-12-27T15:00:00+00:00")
        val nextFridayLate = clockAt("2027-01-02T03:59:59+00:00") // logical Friday 2027-01-01
        assertThat(sunday.questWeekAnchorAt()).isEqualTo(LocalDate.of(2026, 12, 26))
        assertThat(nextFridayLate.questWeekAnchorAt()).isEqualTo(LocalDate.of(2026, 12, 26))
    }

    @Test
    fun `local timezone offset is respected for 04_00 AM boundary`() {
        val tehran = ZoneId.of("Asia/Tehran") // UTC+03:30
        // 00:15 UTC = 03:45 Tehran -> still previous logical day in Tehran
        val instantBefore = Instant.parse("2026-12-27T00:15:00Z")
        val clock = SystemDayClock(clockZoneProvider = { tehran }, instantProvider = { instantBefore })
        assertThat(clock.logicalDateAt()).isEqualTo(LocalDate.of(2026, 12, 26))

        // 00:30 UTC = 04:00 Tehran -> new logical day in Tehran
        val instantAt = Instant.parse("2026-12-27T00:30:00Z")
        assertThat(clock.logicalDateAt(instantAt, tehran)).isEqualTo(LocalDate.of(2026, 12, 27))
    }

    @Test
    fun `logical day start and end boundaries span 24 hours on standard day`() {
        val clock = clockAt("2026-12-27T10:00:00+00:00")
        val day = LocalDate.of(2026, 12, 27)
        val start = clock.startOfLogicalDay(day, utc)
        val end = clock.endOfLogicalDayExclusive(day, utc)
        assertThat(Duration.between(start, end)).isEqualTo(Duration.ofHours(24))
        assertThat(clock.logicalDateAt(start, utc)).isEqualTo(day)
        assertThat(clock.logicalDateAt(end.minusSeconds(1), utc)).isEqualTo(day)
        assertThat(clock.logicalDateAt(end, utc)).isEqualTo(day.plusDays(1))
    }

    @Test
    fun `dst spring forward transition keeps 04_00 AM local boundary intact`() {
        val ny = ZoneId.of("America/New_York")
        // 2026-03-08 is US spring-forward DST day (02:00 jumps to 03:00 -> 23h wall-clock day)
        val day = LocalDate.of(2026, 3, 8)
        val clock = SystemDayClock(clockZoneProvider = { ny })
        val start = clock.startOfLogicalDay(day, ny)
        val prevDayStart = clock.startOfLogicalDay(day.minusDays(1), ny)
        assertThat(Duration.between(prevDayStart, start)).isEqualTo(Duration.ofHours(23))
        assertThat(clock.logicalDateAt(start.minusSeconds(1), ny)).isEqualTo(day.minusDays(1))
        assertThat(clock.logicalDateAt(start, ny)).isEqualTo(day)
    }
}
