package app.promise.core.domain.time

import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.temporal.TemporalAdjusters

/**
 * Single source of time truth across Promise (PRD v1.3 §1):
 * - Daily Reset: 04:00 AM local time (00:00..03:59:59 still counts toward the previous day).
 * - Weekly Quest Reset: Saturday at 04:00 AM local time.
 */
interface DayClock {
    fun nowInstant(): Instant
    fun zoneId(): ZoneId

    /**
     * Converts any [instant] into its Promise logical date using the 04:00 AM boundary.
     */
    fun logicalDateAt(instant: Instant = nowInstant(), zone: ZoneId = zoneId()): LocalDate {
        val zoned = instant.atZone(zone)
        return if (zoned.toLocalTime().isBefore(ROLLOVER_TIME)) {
            zoned.toLocalDate().minusDays(1)
        } else {
            zoned.toLocalDate()
        }
    }

    /**
     * Returns the Saturday logical date that anchors the weekly quest cycle containing [instant].
     */
    fun questWeekAnchorAt(instant: Instant = nowInstant(), zone: ZoneId = zoneId()): LocalDate {
        val logicalDay = logicalDateAt(instant, zone)
        return logicalDay.with(TemporalAdjusters.previousOrSame(DayOfWeek.SATURDAY))
    }

    /**
     * Returns the Saturday quest-week anchor for a given [logicalDate].
     */
    fun questWeekAnchorForDate(logicalDate: LocalDate): LocalDate =
        logicalDate.with(TemporalAdjusters.previousOrSame(DayOfWeek.SATURDAY))

    /**
     * Returns the instant at which [logicalDate] begins (04:00 AM local time in [zone]).
     */
    fun startOfLogicalDay(logicalDate: LocalDate, zone: ZoneId = zoneId()): Instant =
        logicalDate.atTime(ROLLOVER_TIME).atZone(zone).toInstant()

    /**
     * Returns the instant at which [logicalDate] ends (04:00 AM next calendar day in [zone], exclusive).
     */
    fun endOfLogicalDayExclusive(logicalDate: LocalDate, zone: ZoneId = zoneId()): Instant =
        logicalDate.plusDays(1).atTime(ROLLOVER_TIME).atZone(zone).toInstant()

    companion object {
        val ROLLOVER_TIME: LocalTime = LocalTime.of(4, 0)
    }
}

class SystemDayClock(
    private val clockZoneProvider: () -> ZoneId = { ZoneId.systemDefault() },
    private val instantProvider: () -> Instant = { Instant.now() },
) : DayClock {
    override fun nowInstant(): Instant = instantProvider()
    override fun zoneId(): ZoneId = clockZoneProvider()
}
