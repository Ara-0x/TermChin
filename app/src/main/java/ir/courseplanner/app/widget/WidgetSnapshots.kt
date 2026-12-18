package ir.courseplanner.app.widget

import ir.courseplanner.app.data.model.ClassSession
import ir.courseplanner.app.data.model.SectionWithDetails
import ir.courseplanner.app.data.preferences.UserPreferences
import ir.courseplanner.app.engine.ScheduleEngine
import ir.courseplanner.app.util.EpochTime
import ir.courseplanner.app.util.JalaliDate
import java.util.TimeZone

/** What the small "next class" widget displays. */
data class NextClassWidgetSnapshot(
    val headline: String,
    val courseName: String,
    val timeAndDay: String,
    val location: String,
    val hasClass: Boolean
)

data class TodayClassRow(
    val courseName: String,
    val timeText: String,
    val locationText: String
)

/** What the large "today's classes" widget displays. */
data class TodayClassesWidgetSnapshot(
    val title: String,
    val subtitle: String,
    val rows: List<TodayClassRow>,
    val emptyText: String?
)

/** Cap keeps the RemoteViews transaction small on days with many classes. */
const val MAX_TODAY_WIDGET_ROWS = 8

private fun parityForDay(epochDay: Long, preferences: UserPreferences): ScheduleEngine.WeekParity? {
    return ScheduleEngine.academicWeek(
        epochDay,
        preferences.semesterStartEpochDay,
        preferences.firstWeekIsOdd
    )?.parity
}

private fun timeFa(raw: String): String =
    JalaliDate.toFaDigits(ClassSession.normalizeDigits(raw.trim()))

private fun timeRangeFa(startTime: String, endTime: String): String {
    val start = timeFa(startTime)
    val end = timeFa(endTime)
    return when {
        start.isNotBlank() && end.isNotBlank() -> "$start تا $end"
        start.isNotBlank() -> start
        else -> end
    }
}

/**
 * Pure next-class snapshot using the exact same parity-aware selection as the
 * Home dashboard, so the widget can never show an odd-week class in an even week.
 */
fun buildNextClassWidgetSnapshot(
    sections: List<SectionWithDetails>,
    preferences: UserPreferences,
    nowMillis: Long,
    tz: TimeZone = TimeZone.getDefault()
): NextClassWidgetSnapshot {
    if (!preferences.isTermActive) {
        return NextClassWidgetSnapshot(
            headline = "کلاس بعدی",
            courseName = "ترم فعالی نیست",
            timeAndDay = "",
            location = "",
            hasClass = false
        )
    }
    val now = EpochTime.clockAt(nowMillis, tz)
    val next = ScheduleEngine.nextUpcomingSession(
        sections = sections,
        dayOfWeek = now.appDayIndex,
        nowMinutes = now.minutesOfDay,
        todayParity = parityForDay(now.epochDay, preferences),
        parityForOffset = { offset -> parityForDay(now.epochDay + offset, preferences) }
    ) ?: return NextClassWidgetSnapshot(
        headline = "کلاس بعدی",
        courseName = "کلاسی در برنامه نیست",
        timeAndDay = "",
        location = "",
        hasClass = false
    )

    val dayLabel = when {
        next.dayOfWeek == now.appDayIndex -> "امروز"
        next.dayOfWeek == (now.appDayIndex + 1) % 7 -> "فردا"
        else -> ClassSession.getDayName(next.dayOfWeek, isFarsi = true)
    }
    val range = timeRangeFa(next.session.startTime, next.session.endTime)
    return NextClassWidgetSnapshot(
        headline = if (next.ongoing) "در حال برگزاری" else "کلاس بعدی",
        courseName = next.section.course.name,
        timeAndDay = listOf(dayLabel, range).filter { it.isNotBlank() }.joinToString(" • "),
        location = next.session.location.trim(),
        hasClass = true
    )
}

/** Pure today's-class list snapshot for the large widget (parity-aware). */
fun buildTodayClassesWidgetSnapshot(
    sections: List<SectionWithDetails>,
    preferences: UserPreferences,
    nowMillis: Long,
    tz: TimeZone = TimeZone.getDefault()
): TodayClassesWidgetSnapshot {
    val now = EpochTime.clockAt(nowMillis, tz)
    val dayName = ClassSession.getDayName(now.appDayIndex, isFarsi = true)
    val date = JalaliDate.fromEpochDay(now.epochDay)
    val subtitle = buildString {
        append(dayName)
        if (date != null) {
            append(" • ")
            append(JalaliDate.toFaDigits(date.day))
            append(" ")
            append(JalaliDate.monthNameFa(date.month))
        }
    }
    if (!preferences.isTermActive) {
        return TodayClassesWidgetSnapshot(
            title = "برنامه امروز",
            subtitle = subtitle,
            rows = emptyList(),
            emptyText = "ترم فعالی نیست"
        )
    }
    val today = ScheduleEngine.sessionsOnDay(
        sections = sections,
        dayOfWeek = now.appDayIndex,
        currentParity = parityForDay(now.epochDay, preferences)
    )
    if (today.isEmpty()) {
        return TodayClassesWidgetSnapshot(
            title = "برنامه امروز",
            subtitle = subtitle,
            rows = emptyList(),
            emptyText = if (sections.isEmpty()) "کلاسی در برنامه نیست" else "امروز کلاسی ندارید"
        )
    }
    val visible = today.take(MAX_TODAY_WIDGET_ROWS)
    val rows = visible.map { upcoming ->
        TodayClassRow(
            courseName = upcoming.section.course.name,
            timeText = timeRangeFa(upcoming.session.startTime, upcoming.session.endTime),
            locationText = upcoming.session.location.trim()
        )
    }.toMutableList()
    val remaining = today.size - visible.size
    if (remaining > 0) {
        rows.add(
            TodayClassRow(
                courseName = "و ${JalaliDate.toFaDigits(remaining)} کلاس دیگر",
                timeText = "",
                locationText = ""
            )
        )
    }
    return TodayClassesWidgetSnapshot(
        title = "برنامه امروز",
        subtitle = subtitle,
        rows = rows,
        emptyText = null
    )
}
