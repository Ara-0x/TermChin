package ir.courseplanner.app.widget

import ir.courseplanner.app.data.model.ClassSession
import ir.courseplanner.app.data.model.ExamType
import ir.courseplanner.app.data.model.SectionWithDetails
import ir.courseplanner.app.data.preferences.UserPreferences
import ir.courseplanner.app.engine.ExamCenterEngine
import ir.courseplanner.app.engine.ExamSemesterStatus
import ir.courseplanner.app.engine.ExamWithCourse
import ir.courseplanner.app.engine.ScheduleEngine
import ir.courseplanner.app.notifications.NotificationDeepLinks
import ir.courseplanner.app.util.EpochTime
import ir.courseplanner.app.util.JalaliDate
import java.util.TimeZone

/** What the "next class" widget displays (all three responsive sizes share this model). */
data class NextClassWidgetSnapshot(
    val headline: String,
    val courseName: String,
    val timeAndDay: String,
    val location: String,
    val hasClass: Boolean,
    val startTime: String = "",
    val endTime: String = "",
    val remainingText: String = "",
    val dayLabel: String = "",
    val isOngoing: Boolean = false,
    val followingCourse: String = "",
    val followingTime: String = "",
    val dailyPreview: List<String> = emptyList(),
    val currentStatus: String = "",
    val emptyState: String? = null
)

enum class ClassTimelineStatus { COMPLETED, CURRENT, UPCOMING }

data class TodayClassRow(
    val courseName: String,
    val timeText: String,
    val locationText: String,
    val status: ClassTimelineStatus = ClassTimelineStatus.UPCOMING,
    val statusLabel: String = "",
    val startTime: String = "",
    val endTime: String = "",
    val sectionId: Long = 0L,
    val courseId: Long = 0L,
    val sessionId: Long = 0L
)

/** What the "today's classes" widget displays at each size. */
data class TodayClassesWidgetSnapshot(
    val title: String,
    val subtitle: String,
    val rows: List<TodayClassRow>,
    val emptyText: String?,
    val summaryLine: String = "",
    val nextClassLine: String = "",
    val currentIndex: Int = -1,
    val nextIndex: Int = -1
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

// ---------------------------------------------------------------------------
// Responsive widget models (v2.26): next class, today timeline, next exam,
// semester progress. All pure functions of real stored data + fixed clock.
// ---------------------------------------------------------------------------

/** Responsive size bucket derived from the launcher's widget options. */
enum class WidgetSize { SMALL, MEDIUM, LARGE }

fun widgetSizeFromDp(widthDp: Float, heightDp: Float): WidgetSize = when {
    widthDp >= 250f && heightDp >= 150f -> WidgetSize.LARGE
    widthDp >= 170f || heightDp >= 110f -> WidgetSize.MEDIUM
    else -> WidgetSize.SMALL
}

private fun faNum(value: Int): String = JalaliDate.toFaDigits(value)

private fun minutesTextFa(totalMinutes: Int): String {
    val m = totalMinutes.coerceAtLeast(0)
    val hours = m / 60
    val mins = m % 60
    return when {
        hours > 0 && mins > 0 -> "${faNum(hours)} ساعت و ${faNum(mins)} دقیقه"
        hours > 0 -> "${faNum(hours)} ساعت"
        else -> "${faNum(mins)} دقیقه"
    }
}

private fun rangeFa(startTime: String, endTime: String): String {
    val start = timeFa(startTime)
    val end = timeFa(endTime)
    return when {
        start.isNotBlank() && end.isNotBlank() -> "$start تا $end"
        start.isNotBlank() -> start
        else -> end
    }
}

/** Attendance override key for one class occurrence: sectionId:epochDay:startTime. */
fun widgetSessionKey(sectionId: Long, epochDay: Long, startTime: String): String =
    "$sectionId:$epochDay:${ClassSession.normalizeDigits(startTime.trim())}"

private fun SectionWithDetails.hasAnySessions(): Boolean = sessions.isNotEmpty()

/**
 * Rich next-class snapshot for all three widget sizes. Dynamic states follow
 * the spec exactly: ongoing class, no more classes today, or no timetable.
 */
fun buildNextClassWidgetData(
    sections: List<SectionWithDetails>,
    preferences: UserPreferences,
    nowMillis: Long,
    tz: TimeZone = TimeZone.getDefault(),
    cancelledSessionKeys: Set<String> = emptySet()
): NextClassWidgetSnapshot {
    if (!preferences.isTermActive) {
        return NextClassWidgetSnapshot(
            headline = "کلاس بعدی",
            courseName = "ترم فعالی نیست",
            timeAndDay = "",
            location = "",
            hasClass = false,
            emptyState = "ترم فعالی نیست"
        )
    }
    val now = EpochTime.clockAt(nowMillis, tz)
    val parity = parityForDay(now.epochDay, preferences)
    val today = ScheduleEngine.sessionsOnDay(
        sections = sections,
        dayOfWeek = now.appDayIndex,
        currentParity = parity
    ).filterNot { occ ->
        widgetSessionKey(occ.section.section.id, now.epochDay, occ.session.startTime) in
            cancelledSessionKeys
    }

    fun toRange(occ: ScheduleEngine.UpcomingSession): Pair<Int, Int>? {
        val start = ClassSession.parseTimeMinutesOrNull(occ.session.startTime) ?: return null
        val end = ClassSession.parseTimeMinutesOrNull(occ.session.endTime) ?: (start + 1)
        return start to end
    }

    val timed = today.mapNotNull { occ -> toRange(occ)?.let { occ to it } }
        .sortedBy { it.second.first }
    val current = timed.firstOrNull { (_, span) ->
        span.first <= now.minutesOfDay && now.minutesOfDay < span.second
    }
    val upcoming = timed.filter { (_, span) -> span.first > now.minutesOfDay }
    val dailyPreview = timed.take(6).map { (occ, _) ->
        "${timeFa(occ.session.startTime)} تا ${timeFa(occ.session.endTime)} • ${occ.section.course.name}"
    }

    if (current == null && upcoming.isEmpty()) {
        val hasTimetable = sections.any { it.hasAnySessions() }
        if (!hasTimetable) {
            return NextClassWidgetSnapshot(
                headline = "کلاس بعدی",
                courseName = "برنامه هفتگی ثبت نشده است",
                timeAndDay = "",
                location = "",
                hasClass = false,
                dailyPreview = dailyPreview,
                currentStatus = "برنامه هفتگی ثبت نشده است",
                emptyState = "برنامه هفتگی ثبت نشده است"
            )
        }
        return NextClassWidgetSnapshot(
            headline = "کلاس بعدی",
            courseName = "کلاس دیگری برای امروز نداری",
            timeAndDay = "",
            location = "",
            hasClass = false,
            dailyPreview = dailyPreview,
            currentStatus = "کلاس دیگری برای امروز نداری",
            emptyState = "کلاس دیگری برای امروز نداری"
        )
    }

    val chosen = (current ?: upcoming.first()).first
    val chosenSpan = (current ?: upcoming.first()).second
    val following = if (current != null) upcoming.firstOrNull() else upcoming.drop(1).firstOrNull()
    val range = rangeFa(chosen.session.startTime, chosen.session.endTime)
    val isOngoing = current != null
    val remaining = if (isOngoing) {
        val left = chosenSpan.second - now.minutesOfDay
        if (left <= 1) "پایان نزدیک است" else "${minutesTextFa(left)} مانده"
    } else {
        "${minutesTextFa(chosenSpan.first - now.minutesOfDay)} تا شروع"
    }
    val headline = if (isOngoing) "کلاس در حال برگزاری است" else "کلاس بعدی"
    return NextClassWidgetSnapshot(
        headline = headline,
        courseName = chosen.section.course.name,
        timeAndDay = "امروز • $range",
        location = chosen.session.location.trim(),
        hasClass = true,
        startTime = timeFa(chosen.session.startTime),
        endTime = timeFa(chosen.session.endTime),
        remainingText = remaining,
        dayLabel = "امروز",
        isOngoing = isOngoing,
        followingCourse = following?.first?.section?.course?.name.orEmpty(),
        followingTime = following?.let { (occ, _) ->
            "${timeFa(occ.session.startTime)} تا ${timeFa(occ.session.endTime)}"
        }.orEmpty(),
        dailyPreview = dailyPreview,
        currentStatus = headline
    )
}

/**
 * Rich Today schedule timeline: distinguishes completed/current/upcoming and
 * never includes cancelled occurrences as active.
 */
fun buildTodayClassesWidgetData(
    sections: List<SectionWithDetails>,
    preferences: UserPreferences,
    nowMillis: Long,
    tz: TimeZone = TimeZone.getDefault(),
    cancelledSessionKeys: Set<String> = emptySet()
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
    if (sections.none { it.hasAnySessions() }) {
        return TodayClassesWidgetSnapshot(
            title = "برنامه امروز",
            subtitle = subtitle,
            rows = emptyList(),
            emptyText = "برنامه هفتگی ثبت نشده است"
        )
    }
    val today = ScheduleEngine.sessionsOnDay(
        sections = sections,
        dayOfWeek = now.appDayIndex,
        currentParity = parityForDay(now.epochDay, preferences)
    ).filterNot { occ ->
        widgetSessionKey(occ.section.section.id, now.epochDay, occ.session.startTime) in
            cancelledSessionKeys
    }
    if (today.isEmpty()) {
        return TodayClassesWidgetSnapshot(
            title = "برنامه امروز",
            subtitle = subtitle,
            rows = emptyList(),
            emptyText = "امروز کلاسی ندارید"
        )
    }

    var currentIndex = -1
    var nextIndex = -1
    val allRows = today.mapIndexed { index, occ ->
        val start = ClassSession.parseTimeMinutesOrNull(occ.session.startTime) ?: 0
        val end = ClassSession.parseTimeMinutesOrNull(occ.session.endTime) ?: start
        val status = when {
            now.minutesOfDay >= end -> ClassTimelineStatus.COMPLETED
            now.minutesOfDay >= start -> ClassTimelineStatus.CURRENT
            else -> ClassTimelineStatus.UPCOMING
        }
        if (status == ClassTimelineStatus.CURRENT && currentIndex < 0) currentIndex = index
        if (status == ClassTimelineStatus.UPCOMING && nextIndex < 0) nextIndex = index
        TodayClassRow(
            courseName = occ.section.course.name,
            timeText = rangeFa(occ.session.startTime, occ.session.endTime),
            locationText = occ.session.location.trim(),
            status = status,
            statusLabel = when (status) {
                ClassTimelineStatus.COMPLETED -> "برگزار شد"
                ClassTimelineStatus.CURRENT -> "در حال برگزاری"
                ClassTimelineStatus.UPCOMING -> "در پیش"
            },
            startTime = timeFa(occ.session.startTime),
            endTime = timeFa(occ.session.endTime),
            sectionId = occ.section.section.id,
            courseId = occ.section.course.id,
            sessionId = occ.session.id
        )
    }
    val upcomingCount = allRows.count { it.status == ClassTimelineStatus.UPCOMING }
    val completedCount = allRows.count { it.status == ClassTimelineStatus.COMPLETED }
    val currentRow = allRows.getOrNull(currentIndex)
    val nextRow = allRows.getOrNull(nextIndex)
    val nextClassLine = when {
        currentRow != null -> "در حال برگزاری: ${currentRow.courseName} • ${currentRow.timeText}"
        nextRow != null -> "بعدی: ${nextRow.courseName} • ${nextRow.timeText}"
        else -> "کلاس دیگری برای امروز نداری"
    }
    val summaryLine = when {
        currentRow != null && upcomingCount > 0 ->
            "در حال برگزاری • ${faNum(upcomingCount)} کلاس در پیش"
        currentRow != null -> "در حال برگزاری • آخرین کلاس امروز"
        upcomingCount > 0 -> "${faNum(upcomingCount)} کلاس در پیش • ${faNum(completedCount)} برگزارشده"
        else -> "همهٔ کلاس‌های امروز برگزار شد"
    }
    val visible = allRows.take(MAX_TODAY_WIDGET_ROWS)
    val rows = visible.toMutableList()
    val hidden = allRows.size - visible.size
    if (hidden > 0) {
        rows.add(
            TodayClassRow(
                courseName = "و ${faNum(hidden)} کلاس دیگر",
                timeText = "",
                locationText = ""
            )
        )
    }
    return TodayClassesWidgetSnapshot(
        title = "برنامه امروز",
        subtitle = subtitle,
        rows = rows,
        emptyText = null,
        summaryLine = summaryLine,
        nextClassLine = nextClassLine,
        currentIndex = currentIndex.takeIf { it < visible.size } ?: -1,
        nextIndex = nextIndex.takeIf { it < visible.size } ?: -1
    )
}

// ---------------------------------------------------------------- next exam

data class NextExamWidgetSnapshot(
    val headline: String = "امتحان بعدی",
    val examName: String = "",
    val courseName: String = "",
    val daysRemaining: Long? = null,
    val countdownText: String = "",
    val dateText: String = "",
    val timeText: String = "",
    val typeText: String = "",
    val locationText: String = "",
    val nextExamLine: String = "",
    val upcomingPreview: List<String> = emptyList(),
    val hasExam: Boolean = false,
    val emptyText: String? = null,
    val examId: Long? = null
)

/** Next exam widget from the exact same ExamCenterEngine ordering as Exams. */
fun buildNextExamWidgetSnapshot(
    exams: List<ExamWithCourse>,
    todayEpochDay: Long
): NextExamWidgetSnapshot {
    val all = exams.map { it.exam }
    if (all.isEmpty()) {
        return NextExamWidgetSnapshot(
            hasExam = false,
            emptyText = "هنوز امتحانی ثبت نشده است"
        )
    }
    val upcoming = ExamCenterEngine.upcomingExams(all, todayEpochDay)
    if (upcoming.isEmpty()) {
        return NextExamWidgetSnapshot(
            hasExam = false,
            emptyText = "امتحان آینده‌ای ثبت نشده است"
        )
    }
    val courseByExamId = exams.associate { it.exam.id to it.course }
    val nearest = upcoming.first()
    val course = courseByExamId[nearest.id]
    val days = ExamCenterEngine.daysUntil(nearest, todayEpochDay).coerceAtLeast(0L)
    val countdown = when {
        days == 0L -> "امروز"
        days == 1L -> "فردا"
        else -> "${faNum(days.toInt())} روز مانده"
    }
    val preview = upcoming.take(4).map { exam ->
        val name = courseByExamId[exam.id]?.name ?: exam.courseId.toString()
        val d = ExamCenterEngine.daysUntil(exam, todayEpochDay).coerceAtLeast(0L)
        val c = when {
            d == 0L -> "امروز"
            d == 1L -> "فردا"
            else -> "${faNum(d.toInt())} روز مانده"
        }
        "$name • ${ExamCenterEngine.formatDateFa(exam.examDateEpochDay, includeWeekday = false)} • $c"
    }
    val nextLine = upcoming.drop(1).firstOrNull()?.let { next ->
        val name = courseByExamId[next.id]?.name ?: ""
        val d = ExamCenterEngine.daysUntil(next, todayEpochDay).coerceAtLeast(0L)
        "امتحان بعدی: $name • ${ExamCenterEngine.formatDateFa(next.examDateEpochDay, includeWeekday = false)} • ${faNum(d.toInt())} روز"
    }.orEmpty()
    return NextExamWidgetSnapshot(
        examName = course?.name ?: "امتحان",
        courseName = course?.name ?: "",
        daysRemaining = days,
        countdownText = countdown,
        dateText = ExamCenterEngine.formatDateFa(nearest.examDateEpochDay),
        timeText = ExamCenterEngine.formatTimeFa(nearest.examTime),
        typeText = nearest.examType.titleFa,
        locationText = nearest.location.trim(),
        nextExamLine = nextLine,
        upcomingPreview = preview,
        hasExam = true,
        examId = nearest.id
    )
}

// ------------------------------------------------------------ semester view

data class SemesterProgressWidgetSnapshot(
    val title: String = "وضعیت ترم",
    val status: ExamSemesterStatus = ExamSemesterStatus.NOT_CONFIGURED,
    val percent: Int = 0,
    val percentText: String = "",
    val remainingDays: Int = 0,
    val remainingText: String = "",
    val currentWeek: Int? = null,
    val currentWeekText: String = "",
    val startDateText: String = "",
    val endDateText: String = "",
    val statusText: String = "",
    val isConfigured: Boolean = false,
    val isCompleted: Boolean = false,
    val emptyText: String? = null
)

/** Semester progress widget derived from the real configured start/weeks. */
fun buildSemesterProgressWidgetSnapshot(
    preferences: UserPreferences,
    todayEpochDay: Long
): SemesterProgressWidgetSnapshot {
    val progress = ExamCenterEngine.semesterProgress(
        preferences.semesterStartEpochDay,
        preferences.semesterWeeks,
        todayEpochDay
    )
    if (progress.status == ExamSemesterStatus.NOT_CONFIGURED) {
        return SemesterProgressWidgetSnapshot(
            status = ExamSemesterStatus.NOT_CONFIGURED,
            emptyText = "اطلاعات ترم تکمیل نشده است.",
            isConfigured = false
        )
    }
    val startText = ExamCenterEngine.formatDateFa(progress.startEpochDay, includeWeekday = false)
    val endLastDay = progress.endEpochDayExclusive - 1
    val endText = ExamCenterEngine.formatDateFa(endLastDay, includeWeekday = false)
    val weeks = preferences.semesterWeeks.coerceAtLeast(1)
    return when (progress.status) {
        ExamSemesterStatus.BEFORE_START -> {
            val daysToStart = (progress.startEpochDay - todayEpochDay).coerceAtLeast(0L).toInt()
            SemesterProgressWidgetSnapshot(
                status = progress.status,
                percent = 0,
                percentText = "۰٪",
                remainingDays = daysToStart,
                remainingText = "${faNum(daysToStart)} روز تا شروع ترم",
                currentWeek = 0,
                currentWeekText = "ترم هنوز شروع نشده است",
                startDateText = startText,
                endDateText = endText,
                statusText = "پیش از شروع ترم",
                isConfigured = true,
                isCompleted = false
            )
        }
        ExamSemesterStatus.ENDED -> SemesterProgressWidgetSnapshot(
            status = progress.status,
            percent = 100,
            percentText = "۱۰۰٪",
            remainingDays = 0,
            remainingText = "ترم به پایان رسیده است",
            currentWeek = weeks,
            currentWeekText = "هفتهٔ ${faNum(weeks)} از ${faNum(weeks)}",
            startDateText = startText,
            endDateText = endText,
            statusText = "ترم تکمیل شده است",
            isConfigured = true,
            isCompleted = true
        )
        else -> {
            val elapsed = (todayEpochDay - progress.startEpochDay).coerceAtLeast(0L)
            val week = ((elapsed / 7L) + 1L).toInt().coerceIn(1, weeks)
            val remaining = (progress.endEpochDayExclusive - todayEpochDay).coerceAtLeast(0L).toInt()
            SemesterProgressWidgetSnapshot(
                status = progress.status,
                percent = progress.percent,
                percentText = "${faNum(progress.percent)}٪",
                remainingDays = remaining,
                remainingText = "${faNum(remaining)} روز باقی‌مانده",
                currentWeek = week,
                currentWeekText = "هفتهٔ ${faNum(week)} از ${faNum(weeks)}",
                startDateText = startText,
                endDateText = endText,
                statusText = "در حال گذراندن ترم",
                isConfigured = true,
                isCompleted = false
            )
        }
    }
}
