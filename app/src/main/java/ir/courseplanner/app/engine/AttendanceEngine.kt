package ir.courseplanner.app.engine

import ir.courseplanner.app.data.model.AttendancePolicy
import ir.courseplanner.app.data.model.AttendancePolicyEntity
import ir.courseplanner.app.data.model.AttendanceRecord
import ir.courseplanner.app.data.model.AttendanceSessionOverride
import ir.courseplanner.app.data.model.AttendanceSessionState
import ir.courseplanner.app.data.model.AttendanceStats
import ir.courseplanner.app.data.model.AttendanceStatus
import ir.courseplanner.app.data.model.ClassSession
import ir.courseplanner.app.data.model.SectionWithDetails
import ir.courseplanner.app.data.preferences.DEFAULT_SEMESTER_WEEKS
import ir.courseplanner.app.data.preferences.UserPreferences
import ir.courseplanner.app.data.preferences.normalizeSemesterWeeks
import ir.courseplanner.app.util.JalaliDate

/** Progress state of one course against its effective absence limit. */
enum class AttendanceLimitState {
    /** No limit is configured (global limit is 0 or the course inherits 0). */
    NOT_CONFIGURED,
    SAFE,
    /** Remaining allowance is 1 or fewer, or at least 75% of the limit is used. */
    NEAR,
    REACHED,
    EXCEEDED
}

/** One auto-generated class occurrence, merged with its optional record/override. */
data class AttendanceSession(
    /** Stable unique id: sectionId:epochDay:startTime. */
    val id: String,
    val sectionId: Long,
    val courseId: Long,
    val courseName: String,
    val courseCode: String,
    val sectionCode: String,
    val instructor: String,
    val dateEpochDay: Long,
    val startTime: String,
    val endTime: String,
    val dayOfWeek: Int,
    val state: AttendanceSessionState,
    /** Attendance record note (if recorded). */
    val note: String = "",
    /** Session-level note from a cancellation/override row. */
    val sessionNote: String = "",
    val recordId: Long? = null,
    /** Wall-clock time the record was first created (never the session date). */
    val recordCreatedAt: Long? = null,
    /** Wall-clock time the record was last modified. */
    val recordUpdatedAt: Long? = null,
    val sessionUpdatedAt: Long? = null,
    val isToday: Boolean = false,
    val isFuture: Boolean = false,
    /** A held session may be recorded (past days or a class that already started today). */
    val isHeld: Boolean = false
) {
    /** Session date is in the past (strictly before today). */
    val isPast: Boolean get() = !isToday && !isFuture

    /** Pending = held, non-cancelled, still without an attendance decision. */
    val isPending: Boolean
        get() = isHeld && state == AttendanceSessionState.NOT_RECORDED

    val canBeRecorded: Boolean
        get() = isHeld && state != AttendanceSessionState.CANCELLED

    val primaryNote: String
        get() = note.ifBlank { sessionNote }
}

/** Summary of one course across all generated sessions. */
data class CourseAttendanceSummary(
    val courseId: Long,
    val name: String,
    val code: String,
    val instructor: String,
    val sectionIds: List<Long>,
    val stats: AttendanceStats,
    val policy: AttendancePolicy,
    val percent: Double?,
    /** Absences counted against the limit (absent + excused when policy says so). */
    val absenceCount: Int,
    /** Effective limit minus used absences; negative when exceeded. Null = not configured. */
    val remainingAbsences: Int?,
    val limitState: AttendanceLimitState,
    val sessions: List<AttendanceSession>,
    /** Non-cancelled future sessions still left in the term (simulator ceiling). */
    val futureSessions: Int
)

/** Whole-term dashboard snapshot computed from real sessions and records. */
data class AttendanceOverview(
    val window: AttendanceWindow?,
    val sessions: List<AttendanceSession>,
    val overallStats: AttendanceStats,
    val overallPercent: Double?,
    val defaultPolicy: AttendancePolicy,
    val courses: List<CourseAttendanceSummary>,
    /** Held, non-cancelled past sessions still awaiting a decision (newest first). */
    val pendingSessions: List<AttendanceSession>,
    /** Today's non-cancelled sessions, sorted by start time. */
    val todaySessions: List<AttendanceSession>,
    val reminders: List<AttendanceReminder> = emptyList()
)

data class AttendanceWindow(
    val startEpochDay: Long,
    val endEpochDayExclusive: Long
)

data class AttendanceWeekPoint(
    val weekNumber: Int,
    val labelFa: String,
    val stats: AttendanceStats,
    val percent: Double?
)

data class AttendanceDistributionSlice(
    val state: AttendanceSessionState,
    val count: Int,
    /** Share of recorded (non-cancelled, non-pending) sessions, 0..100. */
    val percent: Double
)

data class AttendanceAnalytics(
    val weekly: List<AttendanceWeekPoint>,
    val comparison: List<CourseAttendanceSummary>,
    val distribution: List<AttendanceDistributionSlice>,
    val totalLate: Int,
    val lateRatePercent: Double?
)

/** Prediction from the absence simulator; never written to the database. */
data class AttendanceSimulation(
    val courseId: Long,
    val simulatedMissed: Int,
    val futureSessions: Int,
    val feasible: Boolean,
    val projectedAbsent: Int,
    val projectedPercent: Double?,
    val projectedRemaining: Int?,
    val projectedLimitState: AttendanceLimitState
)

enum class AttendanceReminderKind {
    UNRECORDED_PAST,
    LIMIT_APPROACHING,
    LIMIT_REACHED,
    LIMIT_EXCEEDED
}

data class AttendanceReminder(
    val kind: AttendanceReminderKind,
    val courseId: Long?,
    val titleFa: String,
    val bodyFa: String
)

/**
 * Centralized, pure attendance calculations.
 *
 * Business rules encoded here (and covered by unit tests):
 * - sessions are generated from the weekly timetable inside the configured
 *   semester window; a missing semester start never invents dates;
 * - a generated session is separate from an attendance record: unrecorded is
 *   NOT absent and stays [AttendanceSessionState.NOT_RECORDED];
 * - future sessions and cancelled sessions never count in stats or percentages;
 * - percentage excludes Not Recorded / Cancelled; late counts as attended and
 *   excused does not count against the limit unless the course policy says so;
 * - missing absence limit stays null ("limit not set"), never a guessed value.
 */
object AttendanceEngine {

    /** Default 16-week (112-day) term — kept as the default horizon constant. */
    const val SEMESTER_TOTAL_DAYS = DEFAULT_SEMESTER_WEEKS * 7

    const val DEFAULT_LATE_COUNTS_AS_PRESENT = true
    const val DEFAULT_EXCUSED_COUNTS_AS_ABSENCE = false

    fun absenceLimitOrNull(raw: Int?): Int? = raw?.takeIf { it > 0 }

    /**
     * Attendance horizon derived from the configured semester start and term
     * length in weeks. Missing start -> null; out-of-range weeks normalize.
     */
    fun semesterWindow(
        semesterStartEpochDay: Long?,
        semesterWeeks: Int = DEFAULT_SEMESTER_WEEKS
    ): AttendanceWindow? {
        if (semesterStartEpochDay == null) return null
        val weeks = normalizeSemesterWeeks(semesterWeeks)
        return AttendanceWindow(
            startEpochDay = semesterStartEpochDay,
            endEpochDayExclusive = semesterStartEpochDay + weeks * 7L
        )
    }

    /** Resolves the effective policy from the global setting plus optional course override. */
    fun policyFor(
        courseId: Long,
        globalAbsenceLimit: Int,
        policies: List<AttendancePolicyEntity>
    ): AttendancePolicy {
        val entity = policies.firstOrNull { it.courseId == courseId }
        val limit = absenceLimitOrNull(entity?.absenceLimit ?: globalAbsenceLimit)
        return AttendancePolicy(
            absenceLimit = limit,
            lateCountsAsPresent = entity?.lateCountsAsPresent ?: DEFAULT_LATE_COUNTS_AS_PRESENT,
            excusedCountsAsAbsence = entity?.excusedCountsAsAbsence
                ?: DEFAULT_EXCUSED_COUNTS_AS_ABSENCE,
            hasCourseOverride = entity != null
        )
    }

    fun defaultPolicy(globalAbsenceLimit: Int): AttendancePolicy = AttendancePolicy(
        absenceLimit = absenceLimitOrNull(globalAbsenceLimit),
        lateCountsAsPresent = DEFAULT_LATE_COUNTS_AS_PRESENT,
        excusedCountsAsAbsence = DEFAULT_EXCUSED_COUNTS_AS_ABSENCE
    )

    fun occurrenceId(sectionId: Long, dateEpochDay: Long, startTime: String): String =
        "$sectionId:$dateEpochDay:$startTime"

    private fun key(sectionId: Long, dateEpochDay: Long, startTime: String): String =
        occurrenceId(sectionId, dateEpochDay, startTime)

    fun stateOf(status: AttendanceStatus): AttendanceSessionState = when (status) {
        AttendanceStatus.PRESENT -> AttendanceSessionState.PRESENT
        AttendanceStatus.ABSENT -> AttendanceSessionState.ABSENT
        AttendanceStatus.LATE -> AttendanceSessionState.LATE
        AttendanceStatus.EXCUSED -> AttendanceSessionState.EXCUSED
    }

    /** Generates every session in the window (or today's timetable when unconfigured). */
    fun generateSessions(
        sections: List<SectionWithDetails>,
        records: List<AttendanceRecord>,
        overrides: List<AttendanceSessionOverride>,
        preferences: UserPreferences,
        todayEpochDay: Long,
        nowMinutes: Int
    ): List<AttendanceSession> {
        val sectionById = sections.associateBy { it.section.id }
        val recordByKey = records.associateBy { key(it.sectionId, it.dateEpochDay, it.startTime) }
        val overrideByKey = overrides.associateBy { key(it.sectionId, it.dateEpochDay, it.startTime) }
        val generated = LinkedHashMap<String, AttendanceSession>()
        val window = semesterWindow(preferences.semesterStartEpochDay, preferences.semesterWeeks)

        fun heldOn(date: Long, startTime: String): Boolean {
            if (date < todayEpochDay) return true
            if (date > todayEpochDay) return false
            val start = ClassSession.parseTimeMinutesOrNull(startTime) ?: 0
            return nowMinutes >= start
        }

        fun buildSession(
            section: SectionWithDetails,
            date: Long,
            startTime: String,
            endTime: String,
            id: String
        ): AttendanceSession {
            val record = recordByKey[id]
            val override = overrideByKey[id]
            val cancelled = override?.isCancelled == true
            val state = when {
                cancelled -> AttendanceSessionState.CANCELLED
                record != null -> stateOf(record.status)
                else -> AttendanceSessionState.NOT_RECORDED
            }
            return AttendanceSession(
                id = id,
                sectionId = section.section.id,
                courseId = section.course.id,
                courseName = section.courseName,
                courseCode = section.courseCode,
                sectionCode = section.sectionCode,
                instructor = section.instructor,
                dateEpochDay = date,
                startTime = startTime,
                endTime = endTime,
                dayOfWeek = JalaliDate.appDayIndexOfEpochDay(date),
                state = state,
                note = record?.note.orEmpty(),
                sessionNote = override?.note.orEmpty(),
                recordId = record?.id,
                recordCreatedAt = record?.createdAt?.takeIf { it > 0L } ?: record?.updatedAt,
                recordUpdatedAt = record?.updatedAt,
                sessionUpdatedAt = override?.updatedAt,
                isToday = date == todayEpochDay,
                isFuture = date > todayEpochDay,
                // An existing decision on a past/today session always means the
                // class was held, but a pre-marked FUTURE occurrence stays
                // excluded from stats until its day arrives.
                isHeld = heldOn(date, startTime) ||
                    (record != null && date <= todayEpochDay)
            )
        }

        if (window != null) {
            for (date in window.startEpochDay until window.endEpochDayExclusive) {
                val appDay = JalaliDate.appDayIndexOfEpochDay(date)
                val parity = ScheduleEngine.academicWeek(
                    date,
                    window.startEpochDay,
                    preferences.firstWeekIsOdd
                )?.parity
                for (section in sections) {
                    for (session in section.sessions) {
                        if (session.dayOfWeek != appDay) continue
                        if (!ScheduleEngine.occursInWeek(session, parity)) continue
                        val id = key(section.section.id, date, session.startTime)
                        if (generated.containsKey(id)) continue
                        generated[id] = buildSession(
                            section = section,
                            date = date,
                            startTime = session.startTime,
                            endTime = session.endTime,
                            id = id
                        )
                    }
                }
            }
        }

        // Keep historical rows visible even if the timetable changed, an old
        // session time was edited, or the semester window moved: records and
        // overrides not covered by generated occurrences become synthetic rows.
        val merged = generated.values.toMutableList()
        val seen = generated.keys.toMutableSet()
        for (record in records) {
            val id = key(record.sectionId, record.dateEpochDay, record.startTime)
            if (id in seen) continue
            val section = sectionById[record.sectionId] ?: continue
            seen.add(id)
            merged.add(
                buildSession(
                    section = section,
                    date = record.dateEpochDay,
                    startTime = record.startTime,
                    endTime = record.endTime,
                    id = id
                )
            )
        }
        for (override in overrides) {
            val id = key(override.sectionId, override.dateEpochDay, override.startTime)
            if (id in seen) continue
            val section = sectionById[override.sectionId] ?: continue
            seen.add(id)
            merged.add(
                buildSession(
                    section = section,
                    date = override.dateEpochDay,
                    startTime = override.startTime,
                    endTime = override.endTime,
                    id = id
                )
            )
        }

        return merged.sortedWith(
            compareByDescending<AttendanceSession> { it.dateEpochDay }
                .thenByDescending { it.startTime }
                .thenBy { it.sectionId }
        )
    }

    /** Stats of held, non-cancelled sessions; unrecorded is tracked separately. */
    fun statsOf(sessions: Iterable<AttendanceSession>): AttendanceStats {
        var present = 0
        var absent = 0
        var late = 0
        var excused = 0
        var unrecorded = 0
        var cancelled = 0
        for (session in sessions) {
            if (session.state == AttendanceSessionState.CANCELLED) {
                cancelled++
                continue
            }
            if (!session.isHeld) continue
            when (session.state) {
                AttendanceSessionState.PRESENT -> present++
                AttendanceSessionState.ABSENT -> absent++
                AttendanceSessionState.LATE -> late++
                AttendanceSessionState.EXCUSED -> excused++
                AttendanceSessionState.NOT_RECORDED -> unrecorded++
                AttendanceSessionState.CANCELLED -> cancelled++
            }
        }
        return AttendanceStats(present, absent, late, excused, unrecorded, cancelled)
    }

    /**
     * Attendance percentage, or null when nothing has been recorded yet.
     * Denominator = recorded decisions only (present+absent+late+excused);
     * Not Recorded and Cancelled are excluded by construction.
     */
    fun percentOf(stats: AttendanceStats, policy: AttendancePolicy): Double? {
        val accounted = stats.recorded
        if (accounted == 0) return null
        var attended = stats.present
        if (policy.lateCountsAsPresent) attended += stats.late
        return attended * 100.0 / accounted
    }

    fun absenceCount(stats: AttendanceStats, policy: AttendancePolicy): Int {
        var value = stats.absent
        if (policy.excusedCountsAsAbsence) value += stats.excused
        return value
    }

    fun remainingAbsences(used: Int, policy: AttendancePolicy): Int? =
        policy.absenceLimit?.let { it - used }

    fun limitState(used: Int, policy: AttendancePolicy): AttendanceLimitState {
        val limit = policy.absenceLimit ?: return AttendanceLimitState.NOT_CONFIGURED
        return when {
            used > limit -> AttendanceLimitState.EXCEEDED
            used == limit && limit > 0 -> AttendanceLimitState.REACHED
            used > 0 && (limit - used <= 1 || used * 100 >= limit * 75) ->
                AttendanceLimitState.NEAR
            else -> AttendanceLimitState.SAFE
        }
    }

    fun buildOverview(
        sections: List<SectionWithDetails>,
        records: List<AttendanceRecord>,
        overrides: List<AttendanceSessionOverride>,
        policyEntities: List<AttendancePolicyEntity>,
        preferences: UserPreferences,
        todayEpochDay: Long,
        nowMinutes: Int
    ): AttendanceOverview {
        val window = semesterWindow(preferences.semesterStartEpochDay, preferences.semesterWeeks)
        val sessions = generateSessions(
            sections = sections,
            records = records,
            overrides = overrides,
            preferences = preferences,
            todayEpochDay = todayEpochDay,
            nowMinutes = nowMinutes
        )
        val defaultPolicy = defaultPolicy(preferences.absenceLimit)

        val courses = sections
            .groupBy { it.course.id }
            .map { (courseId, courseSections) ->
                val ids = courseSections.map { it.section.id }.toSet()
                val courseSessions = sessions.filter { it.courseId == courseId }
                val stats = statsOf(courseSessions)
                val policy = policyFor(courseId, preferences.absenceLimit, policyEntities)
                val used = absenceCount(stats, policy)
                CourseAttendanceSummary(
                    courseId = courseId,
                    name = courseSections.first().courseName,
                    code = courseSections.first().courseCode,
                    instructor = courseSections.firstOrNull { it.section.isEnrolled }?.instructor
                        ?: courseSections.first().instructor,
                    sectionIds = ids.sorted(),
                    stats = stats,
                    policy = policy,
                    percent = percentOf(stats, policy),
                    absenceCount = used,
                    remainingAbsences = remainingAbsences(used, policy),
                    limitState = limitState(used, policy),
                    sessions = courseSessions.filter { it.courseId == courseId }
                        .sortedWith(
                            compareByDescending<AttendanceSession> { it.dateEpochDay }
                                .thenByDescending { it.startTime }
                        ),
                    // Not-yet-held, non-cancelled sessions left in the term
                    // (later today + future days) — the simulator ceiling.
                    futureSessions = courseSessions.count {
                        !it.isHeld && it.state != AttendanceSessionState.CANCELLED
                    }
                )
            }
            .sortedBy { it.name }

        val overallStats = statsOf(sessions)
        // Newest-first so the quick-action list starts with the most recent
        // unrecorded classes; older backlog stays reachable.
        val pending = sessions
            .filter { it.isPending }
            .sortedWith(compareByDescending<AttendanceSession> { it.dateEpochDay }.thenBy { it.startTime })
        val today = sessions
            .filter { it.isToday && it.state != AttendanceSessionState.CANCELLED }
            .sortedWith(compareBy<AttendanceSession> { it.startTime }.thenBy { it.sectionId })
        val overview = AttendanceOverview(
            window = window,
            sessions = sessions,
            overallStats = overallStats,
            overallPercent = percentOf(overallStats, defaultPolicy),
            defaultPolicy = defaultPolicy,
            courses = courses,
            pendingSessions = pending,
            todaySessions = today
        )
        return overview.copy(
            reminders = if (preferences.notificationsEnabled) {
                AttendanceReminderPolicy.reminders(overview)
            } else {
                emptyList()
            }
        )
    }

    /** Charts + weekly trend + course comparison, all from real held sessions. */
    fun analytics(overview: AttendanceOverview, semesterStartEpochDay: Long?): AttendanceAnalytics {
        val recordedStates = setOf(
            AttendanceSessionState.PRESENT,
            AttendanceSessionState.ABSENT,
            AttendanceSessionState.LATE,
            AttendanceSessionState.EXCUSED
        )
        val heldSessions = overview.sessions.filter {
            it.isHeld && it.state != AttendanceSessionState.CANCELLED
        }
        val anchor = semesterStartEpochDay
            ?: heldSessions.minOfOrNull { it.dateEpochDay }
        val weekly = if (anchor == null) emptyList() else {
            heldSessions
                .filter { it.state in recordedStates }
                .groupBy { ((it.dateEpochDay - anchor) / 7).toInt().coerceAtLeast(0) }
                .toSortedMap()
                .map { (weekIndex, weekSessions) ->
                    val stats = statsOf(weekSessions)
                    AttendanceWeekPoint(
                        weekNumber = weekIndex + 1,
                        labelFa = "هفتهٔ ${JalaliDate.toFaDigits(weekIndex + 1)}",
                        stats = stats,
                        percent = percentOf(stats, overview.defaultPolicy)
                    )
                }
        }

        val recordedTotal = listOf(
            AttendanceSessionState.PRESENT,
            AttendanceSessionState.ABSENT,
            AttendanceSessionState.LATE,
            AttendanceSessionState.EXCUSED
        ).sumOf { state -> heldSessions.count { it.state == state } }
        val distribution = listOf(
            AttendanceSessionState.PRESENT,
            AttendanceSessionState.ABSENT,
            AttendanceSessionState.LATE,
            AttendanceSessionState.EXCUSED
        ).map { state ->
            val count = heldSessions.count { it.state == state }
            AttendanceDistributionSlice(
                state = state,
                count = count,
                percent = if (recordedTotal == 0) 0.0 else count * 100.0 / recordedTotal
            )
        }

        val totalLate = overview.overallStats.late
        val lateRate = if (recordedTotal == 0) null else totalLate * 100.0 / recordedTotal
        return AttendanceAnalytics(
            weekly = weekly,
            comparison = overview.courses.filter { it.stats.held > 0 },
            distribution = distribution,
            totalLate = totalLate,
            lateRatePercent = lateRate
        )
    }

    /**
     * Predicts the outcome of missing [missCount] of the remaining future
     * sessions. Pure: the real records are never mutated.
     */
    fun simulate(course: CourseAttendanceSummary, missCount: Int): AttendanceSimulation {
        val future = course.futureSessions.coerceAtLeast(0)
        val feasible = missCount in 0..future
        val missed = missCount.coerceIn(0, future)
        val projectedStats = course.stats.copy(absent = course.stats.absent + missed)
        val projectedUsed = absenceCount(projectedStats, course.policy)
        return AttendanceSimulation(
            courseId = course.courseId,
            simulatedMissed = missed,
            futureSessions = future,
            feasible = feasible,
            projectedAbsent = projectedUsed,
            projectedPercent = percentOf(projectedStats, course.policy),
            projectedRemaining = remainingAbsences(projectedUsed, course.policy),
            projectedLimitState = limitState(projectedUsed, course.policy)
        )
    }

    /** Aggregates held sessions that fall inside one Jalali month. */
    fun sessionsInJalaliMonth(
        sessions: List<AttendanceSession>,
        jy: Int,
        jm: Int
    ): Map<Int, List<AttendanceSession>> {
        val grouped = mutableMapOf<Int, MutableList<AttendanceSession>>()
        for (session in sessions) {
            val ymd = JalaliDate.fromEpochDay(session.dateEpochDay) ?: continue
            if (ymd.year != jy || ymd.month != jm) continue
            grouped.getOrPut(ymd.day) { mutableListOf() }.add(session)
        }
        return grouped
    }
}

/**
 * Non-intrusive attendance reminders: one grouped reminder for pending past
 * sessions and limited per-course limit warnings. The UI also respects the
 * existing app notification preference before posting anything.
 */
object AttendanceReminderPolicy {

    fun reminders(overview: AttendanceOverview): List<AttendanceReminder> {
        val reminders = mutableListOf<AttendanceReminder>()
        val pendingCount = overview.pendingSessions.size
        if (pendingCount > 0) {
            reminders.add(
                AttendanceReminder(
                    kind = AttendanceReminderKind.UNRECORDED_PAST,
                    courseId = null,
                    titleFa = "جلسه‌های ثبت‌نشده",
                    bodyFa = "${JalaliDate.toFaDigits(pendingCount)} جلسهٔ گذشته هنوز ثبت نشده است."
                )
            )
        }
        for (course in overview.courses) {
            if (course.absenceCount == 0 && course.limitState == AttendanceLimitState.SAFE) continue
            when (course.limitState) {
                AttendanceLimitState.NEAR -> reminders.add(
                    AttendanceReminder(
                        kind = AttendanceReminderKind.LIMIT_APPROACHING,
                        courseId = course.courseId,
                        titleFa = course.name,
                        bodyFa = "به حد مجاز غیبت نزدیک شده‌ای: " +
                            "${JalaliDate.toFaDigits(course.absenceCount)} از " +
                            "${JalaliDate.toFaDigits(course.policy.absenceLimit ?: 0)}"
                    )
                )
                AttendanceLimitState.REACHED -> reminders.add(
                    AttendanceReminder(
                        kind = AttendanceReminderKind.LIMIT_REACHED,
                        courseId = course.courseId,
                        titleFa = course.name,
                        bodyFa = "به حد مجاز غیبت رسیده‌ای: " +
                            "${JalaliDate.toFaDigits(course.absenceCount)} از " +
                            "${JalaliDate.toFaDigits(course.policy.absenceLimit ?: 0)}"
                    )
                )
                AttendanceLimitState.EXCEEDED -> reminders.add(
                    AttendanceReminder(
                        kind = AttendanceReminderKind.LIMIT_EXCEEDED,
                        courseId = course.courseId,
                        titleFa = course.name,
                        bodyFa = "حد مجاز غیبت رد شده است: " +
                            "${JalaliDate.toFaDigits(course.absenceCount)} غیبت (حد " +
                            "${JalaliDate.toFaDigits(course.policy.absenceLimit ?: 0)})"
                    )
                )
                AttendanceLimitState.SAFE,
                AttendanceLimitState.NOT_CONFIGURED -> Unit
            }
        }
        return reminders
    }
}
