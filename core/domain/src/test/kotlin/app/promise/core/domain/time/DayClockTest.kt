package app.promise.core.domain.time

import com.google.common.truth.Truth.assertThat
import org.junit.Test
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZonedDateTime

class DayClockTest {
    private val zone = ZoneId.of("UTC")

    private fun clockAt(isoLocal: String): DayClock {
        val instant = ZonedDateTime.parse("${isoLocal}Z").toInstant()
        return object : DayClock {
            override fun nowInstant(): Instant = instant
            override fun zoneId(): ZoneId = zone
        }
    }

    @Test
    fun `late night study at 03_59_59 counts toward previous logical day`() {
        val clock = clockAt("2026-12-27T03:59:59")
        assertThat(clock.logicalDateAt()).isEqualTo(LocalDate.of(2026, 12, 26))
    }

    @Test
    fun `exact 04_00_00 starts new logical day`() {
        val clock = clockAt("2026-12-27T04:00:00")
        assertThat(clock.logicalDateAt()).isEqualTo(LocalDate.of(2026, 12, 27))
    }

    @Test
    fun `saturday 03_30 AM still belongs to previous saturday quest cycle`() {
        // 2026-12-26 is Saturday; before 04:00 AM logical date is Friday 2026-12-25 -> anchor 2026-12-19
        val beforeReset = clockAt("2026-12-26T03:30:00")
        assertThat(beforeReset.questWeekAnchorAt()).isEqualTo(LocalDate.of(2026, 12, 19))

        // At Saturday 04:00 AM, new weekly quest cycle begins -> anchor 2026-12-26
        val atReset = clockAt("2026-12-26T04:00:00")
        assertThat(atReset.questWeekAnchorAt()).isEqualTo(LocalDate.of(2026, 12, 26))
    }
}
