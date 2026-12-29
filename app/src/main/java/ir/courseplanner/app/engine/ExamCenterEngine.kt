package ir.courseplanner.app.engine

import ir.courseplanner.app.data.model.ClassSession
import ir.courseplanner.app.data.model.Course
import ir.courseplanner.app.data.model.Exam
import ir.courseplanner.app.data.model.ExamType
import ir.courseplanner.app.data.preferences.DEFAULT_EXAM_REGISTRATION_FIRST_THRESHOLD_PERCENT
import ir.courseplanner.app.data.preferences.DEFAULT_EXAM_REGISTRATION_FOLLOW_UP_THRESHOLD_PERCENT
import ir.courseplanner.app.data.preferences.UserPreferences
import ir.courseplanner.app.data.preferences.normalizeExamRegistrationThreshold
import ir.courseplanner.app.data.preferences.normalizeSemesterWeeks
import ir.courseplanner.app.util.JalaliDate
import ir.courseplanner.app.util.JalaliYmd

/** Exam + owning course, the shape every exam list/calendar consumes. */
data class ExamWithCourse(
    val exam: Exam,
    val course: Course
)

enum class ExamSemesterStatus {
    NOT_CONFIGURED,
    BEFORE_START,
    IN_PROGRESS,
    ENDED
}

data class SemesterProgress(
    val status: ExamSemesterStatus,
    /** 0..100 progress through the configured semester. */
    val percent: Int,
    val startEpochDay: Long,
    val endEpochDayExclusive: Long
) {
    val isConfigured: Boolean get() = status != ExamSemesterStatus.NOT_CONFIGURED
}

data class RegistrationReminderDecision(
    /** 1 = initial threshold (default 70%), 2 = single follow-up (default 80%). */
    val stage: Int,
    val thresholdPercent: Int,
    val progressPercent: Int,
    val missingCourses: List<Course>
)

/**
 * Pure exam-center rules: countdowns, ordering, duplicate detection, per-exam
 * reminder selection, exact reminder copy and the smart end-of-semester
 * registration reminder derived from the real configured semester window.
 *
 * No Android/clock dependencies, so every boundary is unit-testable with fixed
 * epoch days and preferences.
 */
object ExamCenterEngine {

    val REMINDER_INTERVALS: List<Int> = listOf(7, 3, 1)

    // ---------------------------------------------------------------- listing

    fun isPast(exam: Exam, todayEpochDay: Long): Boolean =
        exam.examDateEpochDay < todayEpochDay

    fun isToday(exam: Exam, todayEpochDay: Long): Boolean =
        exam.examDateEpochDay == todayEpochDay

    fun daysUntil(exam: Exam, todayEpochDay: Long): Long =
        exam.examDateEpochDay - todayEpochDay

    private val examComparator: Comparator<Exam> = compareBy<Exam> { it.examDateEpochDay }
        .thenBy { if (it.examTime.isBlank()) 1 else 0 }
        .thenBy { it.examTime }
        .thenBy { it.id }

    fun upcomingExams(exams: List<Exam>, todayEpochDay: Long): List<Exam> =
        exams.filter { it.examDateEpochDay >= todayEpochDay }
            .sortedWith(examComparator)

    fun pastExams(exams: List<Exam>, todayEpochDay: Long): List<Exam> =
        exams.filter { it.examDateEpochDay < todayEpochDay }
            .sortedWith(compareByDescending<Exam> { it.examDateEpochDay }
                .thenByDescending { it.examTime }
                .thenBy { it.id })

    fun examsOnDay(exams: List<Exam>, epochDay: Long): List<Exam> =
        exams.filter { it.examDateEpochDay == epochDay }.sortedWith(examComparator)

    fun nearestUpcoming(exams: List<Exam>, todayEpochDay: Long): Exam? =
        upcomingExams(exams, todayEpochDay).firstOrNull()

    /**
     * Accidental duplicates are the same course + type + date. Different
     * type/date (for example a midterm and a final) are allowed; [excludingId]
     * lets an edit keep its own row.
     */
    fun isDuplicate(
        exams: List<Exam>,
        courseId: Long,
        examType: ExamType,
        examDateEpochDay: Long,
        excludingId: Long = 0L
    ): Boolean = exams.any {
        it.id != excludingId &&
            it.courseId == courseId &&
            it.examType == examType &&
            it.examDateEpochDay == examDateEpochDay
    }

    // ------------------------------------------------------------- formatting

    /**
     * Normalizes an optional local wall-clock time to `HH:mm` (Latin digits).
     * Accepts Persian/Arabic digits, `H:mm`, `HH:mm`, `.` or `:` separators.
     * Returns empty string when blank or invalid, so callers never store an
     * unparseable time.
     */
    fun normalizeTime(raw: String): String {
        val latin = buildString {
            for (ch in raw.trim()) {
                when (ch) {
                    in '۰'..'۹' -> append(('0' + (ch - '۰')))
                    in '٠'..'٩' -> append(('0' + (ch - '٠')))
                    else -> append(ch)
                }
            }
        }.replace('٫', ':').replace('.', ':').replace('：', ':').trim()
        if (latin.isEmpty()) return ""
        val match = Regex("""^(\d{1,2})\s*:\s*(\d{1,2})$""").matchEntire(latin) ?: return ""
        val hour = match.groupValues[1].toIntOrNull() ?: return ""
        val minute = match.groupValues[2].toIntOrNull() ?: return ""
        if (hour !in 0..23 || minute !in 0..59) return ""
        return hour.toString().padStart(2, '0') + ":" + minute.toString().padStart(2, '0')
    }

    fun countdownLabel(exam: Exam, todayEpochDay: Long): String {
        val days = daysUntil(exam, todayEpochDay)
        return when {
            days == 0L -> "امروز"
            days == 1L -> "فردا"
            days > 1L -> "${JalaliDate.toFaDigits(days.toInt())} روز مانده"
            else -> "${JalaliDate.toFaDigits((-days).toInt())} روز گذشته"
        }
    }

    /** «شنبه ۵ مهر ۱۴۰۴» — Jalali weekday + day + month + year. */
    fun formatDateFa(epochDay: Long, includeWeekday: Boolean = true): String {
        val ymd = JalaliDate.fromEpochDay(epochDay) ?: return JalaliDate.toFaDigits(epochDay.toString())
        val datePart = "${JalaliDate.toFaDigits(ymd.day)} ${JalaliDate.monthNameFa(ymd.month)} ${JalaliDate.toFaDigits(ymd.year)}"
        if (!includeWeekday) return datePart
        val weekday = ClassSession.getDayName(JalaliDate.appDayIndexOfEpochDay(epochDay))
        return "$weekday $datePart"
    }

    /** Normalized local `HH:mm` in Persian digits, empty when not provided. */
    fun formatTimeFa(examTime: String): String {
        if (examTime.isBlank()) return ""
        return JalaliDate.toFaDigits(examTime.trim())
    }

    fun formatDateTimeFa(exam: Exam): String {
        val date = formatDateFa(exam.examDateEpochDay)
        val time = formatTimeFa(exam.examTime)
        return if (time.isBlank()) date else "$date • ساعت $time"
    }

    // --------------------------------------------------------------- reminders

    fun globalReminderEnabled(preferences: UserPreferences, daysBefore: Int): Boolean =
        when (daysBefore) {
            7 -> preferences.examReminder7DaysEnabled
            3 -> preferences.examReminder3DaysEnabled
            1 -> preferences.examReminder1DayEnabled
            else -> false
        }

    /** Intervals that would actually notify for this exam (global AND per-exam). */
    fun effectiveReminderIntervals(preferences: UserPreferences, exam: Exam): List<Int> =
        REMINDER_INTERVALS.filter { days ->
            globalReminderEnabled(preferences, days) && exam.reminderEnabled(days)
        }

    /** The exact Persian reminder copy required for each interval. */
    fun reminderBody(courseName: String, daysBefore: Int): String {
        val daysFa = JalaliDate.toFaDigits(daysBefore)
        return when (daysBefore) {
            7 -> "$daysFa روز تا امتحان $courseName باقی مانده است."
            3 -> "فقط $daysFa روز تا امتحان $courseName فرصت داری."
            1 -> "یادآوری: امتحان $courseName فرداست."
            else -> "$daysFa روز تا امتحان $courseName باقی مانده است."
        }
    }

    // ------------------------------------------- end-of-semester registration

    /**
     * Progress from the actual configured semester start and length (weeks).
     * Returns null (NOT_CONFIGURED) when the start is missing or the window is
     * invalid, so callers suppress progress and registration reminders.
     */
    fun semesterProgress(
        semesterStartEpochDay: Long?,
        semesterWeeks: Int,
        todayEpochDay: Long
    ): SemesterProgress {
        if (semesterStartEpochDay == null || semesterWeeks !in 1..30) {
            return SemesterProgress(ExamSemesterStatus.NOT_CONFIGURED, 0, 0L, 0L)
        }
        val totalDays = semesterWeeks.toLong() * 7L
        val endExclusive = semesterStartEpochDay + totalDays
        if (endExclusive <= semesterStartEpochDay) {
            return SemesterProgress(ExamSemesterStatus.NOT_CONFIGURED, 0, 0L, 0L)
        }
        return when {
            todayEpochDay < semesterStartEpochDay -> SemesterProgress(
                status = ExamSemesterStatus.BEFORE_START,
                percent = 0,
                startEpochDay = semesterStartEpochDay,
                endEpochDayExclusive = endExclusive
            )
            todayEpochDay >= endExclusive -> SemesterProgress(
                status = ExamSemesterStatus.ENDED,
                percent = 100,
                startEpochDay = semesterStartEpochDay,
                endEpochDayExclusive = endExclusive
            )
            else -> {
                val elapsed = todayEpochDay - semesterStartEpochDay
                val percent = ((elapsed * 100L) / totalDays).toInt().coerceIn(0, 100)
                SemesterProgress(
                    status = ExamSemesterStatus.IN_PROGRESS,
                    percent = percent,
                    startEpochDay = semesterStartEpochDay,
                    endEpochDayExclusive = endExclusive
                )
            }
        }
    }

    /** Active, non-archived courses with no registered exam at all. */
    fun missingExamCourses(activeCourses: List<Course>, exams: List<Exam>): List<Course> {
        val withExam = exams.mapTo(mutableSetOf()) { it.courseId }
        return activeCourses
            .filter { !it.isArchived && it.id !in withExam }
            .sortedBy { it.code }
    }

    fun firstRegistrationThreshold(preferences: UserPreferences): Int =
        normalizeExamRegistrationThreshold(
            preferences.examRegistrationFirstThresholdPercent,
            DEFAULT_EXAM_REGISTRATION_FIRST_THRESHOLD_PERCENT
        )

    fun followUpRegistrationThreshold(preferences: UserPreferences): Int =
        normalizeExamRegistrationThreshold(
            preferences.examRegistrationFollowUpThresholdPercent,
            DEFAULT_EXAM_REGISTRATION_FOLLOW_UP_THRESHOLD_PERCENT
        )

    /**
     * In-app registration banner decision. Shows only during an active,
     * configured semester once progress reaches the first threshold (default
     * 70%), only while active courses still lack exam dates, and respects the
     * global/registration toggles. After the first banner is dismissed, at most
     * one follow-up can appear at the later threshold (default 80%). It never
     * appears before the threshold, after the semester ends, or when semester
     * dates are missing/invalid.
     */
    fun registrationReminderDecision(
        activeCourses: List<Course>,
        exams: List<Exam>,
        preferences: UserPreferences,
        todayEpochDay: Long
    ): RegistrationReminderDecision? {
        if (!preferences.notificationsEnabled) return null
        if (!preferences.isTermActive) return null
        if (!preferences.examRegistrationReminderEnabled) return null
        val progress = semesterProgress(
            preferences.semesterStartEpochDay,
            normalizeSemesterWeeks(preferences.semesterWeeks),
            todayEpochDay
        )
        if (progress.status != ExamSemesterStatus.IN_PROGRESS) return null
        val missing = missingExamCourses(activeCourses, exams)
        if (missing.isEmpty()) return null

        val firstThreshold = firstRegistrationThreshold(preferences)
        val followThreshold = followUpRegistrationThreshold(preferences)
        if (progress.percent < firstThreshold) return null

        if (!preferences.examRegistrationFirstDismissed) {
            return RegistrationReminderDecision(
                stage = 1,
                thresholdPercent = firstThreshold,
                progressPercent = progress.percent,
                missingCourses = missing
            )
        }
        if (progress.percent >= followThreshold && !preferences.examRegistrationFollowUpDismissed) {
            return RegistrationReminderDecision(
                stage = 2,
                thresholdPercent = followThreshold,
                progressPercent = progress.percent,
                missingCourses = missing
            )
        }
        return null
    }

    /**
     * Stage that still needs a local notification (not yet notified), derived
     * from the banner decision. A dismissed-first stage 2 can notify once.
     */
    fun pendingRegistrationNotification(
        activeCourses: List<Course>,
        exams: List<Exam>,
        preferences: UserPreferences,
        todayEpochDay: Long
    ): RegistrationReminderDecision? {
        val decision = registrationReminderDecision(
            activeCourses,
            exams,
            preferences,
            todayEpochDay
        ) ?: return null
        return when (decision.stage) {
            1 -> if (preferences.examRegistrationFirstNotified) null else decision
            2 -> if (preferences.examRegistrationFollowUpNotified) null else decision
            else -> null
        }
    }

    // ---------------------------------------------------------------- calendar

    fun currentYearMonth(todayEpochDay: Long): JalaliYmd =
        JalaliDate.fromEpochDay(todayEpochDay) ?: JalaliYmd(1404, 1, 1)

    fun firstWeekdayOfMonth(year: Int, month: Int): Int {
        val firstEpoch = JalaliDate.toEpochDay(year, month, 1) ?: return 0
        return JalaliDate.appDayIndexOfEpochDay(firstEpoch)
    }

    fun monthDayEpochDays(year: Int, month: Int): List<Long?> {
        val length = JalaliDate.monthLength(year, month)
        val leading = firstWeekdayOfMonth(year, month)
        val cells = mutableListOf<Long?>()
        repeat(leading) { cells.add(null) }
        for (day in 1..length) {
            cells.add(JalaliDate.toEpochDay(year, month, day))
        }
        while (cells.size % 7 != 0) cells.add(null)
        return cells
    }

    fun shiftMonth(year: Int, month: Int, delta: Int): JalaliYmd {
        val zeroBased = year * 12 + (month - 1) + delta
        val newYear = Math.floorDiv(zeroBased, 12)
        val newMonth = Math.floorMod(zeroBased, 12) + 1
        return JalaliYmd(newYear, newMonth, 1)
    }
}
