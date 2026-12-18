package ir.courseplanner.app.util

import ir.courseplanner.app.engine.ScheduleEngine
import java.util.Calendar
import java.util.TimeZone

/** One wall-clock reading in a given time zone, split into pure integer parts. */
data class LocalClock(
    val epochDay: Long,
    /** Iranian academic weekday index: Saturday = 0 … Friday = 6. */
    val appDayIndex: Int,
    /** Minutes since local midnight, 0..1439. */
    val minutesOfDay: Int
)

/**
 * Pure local-time conversions that work on API 24 (no java.time / desugaring).
 * Everything takes an explicit [TimeZone] so unit tests are deterministic.
 */
object EpochTime {

    fun clockAt(millis: Long, tz: TimeZone = TimeZone.getDefault()): LocalClock {
        val cal = Calendar.getInstance(tz).apply { timeInMillis = millis }
        val epochDay = JalaliDate.daysFromCivil(
            cal.get(Calendar.YEAR),
            cal.get(Calendar.MONTH) + 1,
            cal.get(Calendar.DAY_OF_MONTH)
        )
        return LocalClock(
            epochDay = epochDay,
            appDayIndex = ScheduleEngine.calendarDayOfWeekToAppDay(cal.get(Calendar.DAY_OF_WEEK)),
            minutesOfDay = cal.get(Calendar.HOUR_OF_DAY) * 60 + cal.get(Calendar.MINUTE)
        )
    }

    /**
     * Epoch millis of local wall time [minutesOfDay] on [epochDay]. Uses a
     * cleared Calendar so daylight-saving/timezone rules of [tz] apply.
     */
    fun localDateTimeMillis(
        epochDay: Long,
        minutesOfDay: Int,
        tz: TimeZone = TimeZone.getDefault()
    ): Long {
        val date = JalaliDate.civilFromEpochDay(epochDay)
        val cal = Calendar.getInstance(tz)
        cal.clear()
        cal.set(
            date.year,
            date.month - 1,
            date.day,
            Math.floorDiv(minutesOfDay, 60),
            Math.floorMod(minutesOfDay, 60),
            0
        )
        return cal.timeInMillis
    }
}
