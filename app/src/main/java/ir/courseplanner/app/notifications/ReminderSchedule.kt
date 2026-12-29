package ir.courseplanner.app.notifications

import ir.courseplanner.app.data.model.ClassSession
import ir.courseplanner.app.data.model.Course
import ir.courseplanner.app.data.model.SectionWithDetails
import ir.courseplanner.app.data.preferences.UserPreferences
import ir.courseplanner.app.data.preferences.normalizeMinutesOfDay
import ir.courseplanner.app.data.preferences.DEFAULT_EXAM_REMINDER_TIME_MINUTES
import ir.courseplanner.app.data.preferences.normalizeReminderLeadMinutes
import ir.courseplanner.app.engine.ExamCenterEngine
import ir.courseplanner.app.engine.ExamWithCourse
import ir.courseplanner.app.engine.ScheduleEngine
import ir.courseplanner.app.util.EpochTime
import ir.courseplanner.app.util.JalaliDate
import java.util.TimeZone

/** One scheduled reminder occurrence with ready-to-show Persian content. */
data class ReminderEvent(
    val kind: ReminderKind,
    val triggerAtMillis: Long,
    val title: String,
    val body: String,
    val key: String,
    val notificationId: Int
)

/**
 * Pure reminder planning: turns enrolled sections + preferences into concrete
 * notification events at exact epoch millis. No Android alarm/notification
 * APIs here, so every boundary is unit-testable with a fixed clock/zone.
 */
object ReminderSchedule {

    /** Night-before-exam reminder is shown at 21:00 local time. */
    const val NIGHT_BEFORE_EXAM_MINUTES = 21 * 60

    /** Rolling scheduling window for weekly classes; alarms resync on fire. */
    const val CLASS_WINDOW_DAYS = 14

    /** Window used for one-off exam reminders (enough for a full term). */
    const val EXAM_WINDOW_DAYS = 180

    const val REGISTRATION_REMINDER_TITLE = "ثبت تاریخ امتحانات"
    const val REGISTRATION_REMINDER_BODY =
        "به روزهای پایانی ترم نزدیک می‌شویم! تاریخ امتحاناتت را ثبت کن تا یادآوری‌ها را به‌موقع دریافت کنی."

    fun reminderEvents(
        sections: List<SectionWithDetails>,
        preferences: UserPreferences,
        nowMillis: Long,
        tz: TimeZone = TimeZone.getDefault(),
        exams: List<ExamWithCourse> = emptyList(),
        activeCourses: List<Course> = emptyList()
    ): List<ReminderEvent> {
        if (!preferences.notificationsEnabled || !preferences.isTermActive) return emptyList()
        if (sections.isEmpty() && exams.isEmpty() && activeCourses.isEmpty()) return emptyList()

        val now = EpochTime.clockAt(nowMillis, tz)
        val leadMinutes = normalizeReminderLeadMinutes(preferences.reminderLeadMinutes)
        val leadFa = JalaliDate.toFaDigits(leadMinutes)
        val events = mutableListOf<ReminderEvent>()
        // Legacy section exam reminders are skipped when the same course+date
        // is managed by the dedicated exam center, so one exam never produces
        // duplicate reminder streams.
        val managedExamKeys = exams.mapTo(mutableSetOf()) { it.exam.courseId to it.exam.examDateEpochDay }

        // ---- Before-class reminders (weekly sessions, parity-aware) ----
        for (offset in 0 until CLASS_WINDOW_DAYS) {
            val dayEpoch = now.epochDay + offset
            val appDay = JalaliDate.appDayIndexOfEpochDay(dayEpoch)
            val parity = ScheduleEngine.academicWeek(
                dayEpoch,
                preferences.semesterStartEpochDay,
                preferences.firstWeekIsOdd
            )?.parity
            for (section in sections) {
                val matching = section.sessions.filter {
                    it.dayOfWeek == appDay && ScheduleEngine.occursInWeek(it, parity)
                }
                for (session in matching) {
                    val startMinutes = ClassSession.parseTimeMinutesOrNull(session.startTime)
                        ?: continue
                    val endMinutes = ClassSession.parseTimeMinutesOrNull(session.endTime)
                    val trigger = EpochTime.localDateTimeMillis(dayEpoch, startMinutes, tz) -
                        leadMinutes * 60_000L
                    if (trigger <= nowMillis) continue
                    val startFa = formatTimeFa(session.startTime)
                    val endSuffix = if (endMinutes != null) " تا ${formatTimeFa(session.endTime)}" else ""
                    val locationSuffix = session.location.trim().takeIf { it.isNotBlank() }
                        ?.let { " • $it" }.orEmpty()
                    val body = "تا $leadFa دقیقه دیگر شروع می‌شود • ساعت $startFa$endSuffix$locationSuffix"
                    val key = "class:${section.section.id}:${session.id}:$dayEpoch"
                    events.add(
                        ReminderEvent(
                            kind = ReminderKind.CLASS,
                            triggerAtMillis = trigger,
                            title = "کلاس ${section.course.name}",
                            body = body,
                            key = key,
                            notificationId = stableNotificationId(key)
                        )
                    )
                }
            }
        }

        // ---- Before-exam + night-before-exam reminders ----
        for (section in sections) {
            val examDate = JalaliDate.parse(section.section.examDate) ?: continue
            val examDay = JalaliDate.toEpochDay(examDate.year, examDate.month, examDate.day)
                ?: continue
            val offsetDays = examDay - now.epochDay
            if (offsetDays !in 0..EXAM_WINDOW_DAYS) continue
            if (section.section.courseId to examDay in managedExamKeys) continue

            val examStart = ClassSession.parseTimeMinutesOrNull(section.section.examStartTime)
            val examEnd = ClassSession.parseTimeMinutesOrNull(section.section.examEndTime)
            val timeRangeFa = if (examStart != null) {
                val startFa = formatTimeFa(section.section.examStartTime)
                val endSuffix = if (examEnd != null) " تا ${formatTimeFa(section.section.examEndTime)}" else ""
                "ساعت $startFa$endSuffix"
            } else {
                ""
            }

            // Night before at 21:00 — useful even when exact exam time is unknown.
            val nightTrigger = EpochTime.localDateTimeMillis(
                examDay - 1,
                NIGHT_BEFORE_EXAM_MINUTES,
                tz
            )
            if (nightTrigger > nowMillis) {
                val timePart = if (timeRangeFa.isNotBlank()) " $timeRangeFa" else ""
                val body = "امتحان «${section.course.name}» فردا$timePart برگزار می‌شود."
                val key = "exam-night:${section.section.id}:$examDay"
                events.add(
                    ReminderEvent(
                        kind = ReminderKind.EXAM,
                        triggerAtMillis = nightTrigger,
                        title = "امتحان فردا: ${section.course.name}",
                        body = body,
                        key = key,
                        notificationId = stableNotificationId(key)
                    )
                )
            }

            // Day-of reminder before the exam start, when a valid time exists.
            if (examStart != null) {
                val trigger = EpochTime.localDateTimeMillis(examDay, examStart, tz) -
                    leadMinutes * 60_000L
                if (trigger > nowMillis) {
                    val body = "تا $leadFa دقیقه دیگر شروع می‌شود • $timeRangeFa"
                    val key = "exam-day:${section.section.id}:$examDay"
                    events.add(
                        ReminderEvent(
                            kind = ReminderKind.EXAM,
                            triggerAtMillis = trigger,
                            title = "امتحان ${section.course.name}",
                            body = body,
                            key = key,
                            notificationId = stableNotificationId(key)
                        )
                    )
                }
            }
        }

        // ---- Dedicated exam-center reminders (7 / 3 / 1 days before) ----
        val reminderMinutes = normalizeMinutesOfDay(
            preferences.examReminderTimeMinutes,
            DEFAULT_EXAM_REMINDER_TIME_MINUTES
        )
        for (examWithCourse in exams) {
            val exam = examWithCourse.exam
            val examDay = exam.examDateEpochDay
            val daysUntil = examDay - now.epochDay
            // Past exams never notify; intervals already in the past are skipped.
            if (daysUntil < 0L) continue
            val intervals = ExamCenterEngine.effectiveReminderIntervals(preferences, exam)
            for (daysBefore in intervals) {
                val targetDay = examDay - daysBefore
                if (targetDay < now.epochDay) continue
                val trigger = EpochTime.localDateTimeMillis(targetDay, reminderMinutes, tz)
                if (trigger <= nowMillis) continue
                // Safety: a reminder for an interval must never fire after the exam.
                if (trigger >= examDayStartMillis(examDay, tz)) continue
                val body = ExamCenterEngine.reminderBody(examWithCourse.course.name, daysBefore)
                val key = "exam-reminder:${exam.id}:$daysBefore:$examDay"
                events.add(
                    ReminderEvent(
                        kind = ReminderKind.EXAM,
                        triggerAtMillis = trigger,
                        title = "یادآوری امتحان",
                        body = body,
                        key = key,
                        notificationId = stableNotificationId(key)
                    )
                )
            }
        }

        // ---- Smart end-of-semester exam-date registration reminder ----
        val registration = ExamCenterEngine.pendingRegistrationNotification(
            activeCourses = activeCourses,
            exams = exams.map { it.exam },
            preferences = preferences,
            todayEpochDay = now.epochDay
        )
        if (registration != null) {
            val todayReminderMillis = EpochTime.localDateTimeMillis(
                now.epochDay,
                reminderMinutes,
                tz
            )
            // If today's reminder time already passed, notify shortly from now.
            val trigger = if (todayReminderMillis > nowMillis) {
                todayReminderMillis
            } else {
                nowMillis + 60_000L
            }
            val key = "exam-registration:${registration.stage}:${registration.thresholdPercent}"
            events.add(
                ReminderEvent(
                    kind = ReminderKind.REGISTRATION,
                    triggerAtMillis = trigger,
                    title = REGISTRATION_REMINDER_TITLE,
                    body = REGISTRATION_REMINDER_BODY,
                    key = key,
                    notificationId = stableNotificationId(key)
                )
            )
        }

        return events
            .distinctBy { it.key }
            .sortedWith(compareBy<ReminderEvent> { it.triggerAtMillis }.thenBy { it.key })
    }

    private fun examDayStartMillis(examDay: Long, tz: TimeZone): Long =
        EpochTime.localDateTimeMillis(examDay, 0, tz)

    /** Deterministic positive notification id derived from the stable event key. */
    fun stableNotificationId(key: String): Int {
        val id = key.hashCode() and 0x7fffffff
        return if (id == 0) 1 else id
    }

    internal fun formatTimeFa(raw: String): String =
        JalaliDate.toFaDigits(ClassSession.normalizeDigits(raw.trim()))
}
