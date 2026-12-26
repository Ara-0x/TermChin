package ir.courseplanner.app.engine

import ir.courseplanner.app.data.model.AttendancePolicyEntity
import ir.courseplanner.app.data.model.AttendanceRecord
import ir.courseplanner.app.data.model.AttendanceSessionOverride
import ir.courseplanner.app.data.model.AttendanceSessionState
import ir.courseplanner.app.data.model.AttendanceStats
import ir.courseplanner.app.data.model.AttendanceStatus
import ir.courseplanner.app.data.model.ClassSession
import ir.courseplanner.app.data.model.Course
import ir.courseplanner.app.data.model.CourseSection
import ir.courseplanner.app.data.model.SectionWithDetails
import ir.courseplanner.app.data.model.WeekType
import ir.courseplanner.app.data.preferences.UserPreferences
import ir.courseplanner.app.util.JalaliDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Centralized business rules for the hybrid attendance system.
 * Scenarios A–H from the product spec are covered explicitly.
 */
class AttendanceEngineTest {

    private val startDay = 20_000L
    private val startDow = JalaliDate.appDayIndexOfEpochDay(startDay)
    private val today = startDay + 35L // week 6, same weekday as the session
    private val nowMinutes = 10 * 60 // session at 08:00 has already started today

    private fun section(
        courseId: Long = 1L,
        sectionId: Long = 11L,
        code: String = "MATH101",
        name: String = "ریاضی ۱",
        dayOfWeek: Int = startDow,
        startTime: String = "08:00",
        endTime: String = "10:00",
        weekType: WeekType = WeekType.EVERY_WEEK,
        sessions: List<ClassSession>? = null
    ): SectionWithDetails = SectionWithDetails(
        section = CourseSection(
            id = sectionId,
            courseId = courseId,
            sectionCode = "01",
            instructor = "استاد الف",
            isEnrolled = true
        ),
        course = Course(id = courseId, code = code, name = name, credits = 3),
        sessions = sessions ?: listOf(
            ClassSession(
                id = sectionId * 10,
                sectionId = sectionId,
                dayOfWeek = dayOfWeek,
                startTime = startTime,
                endTime = endTime,
                weekType = weekType
            )
        )
    )

    private fun prefs(
        absenceLimit: Int = 3,
        start: Long? = startDay,
        notifications: Boolean = true,
        firstWeekIsOdd: Boolean = true
    ) = UserPreferences(
        semesterStartEpochDay = start,
        absenceLimit = absenceLimit,
        notificationsEnabled = notifications,
        firstWeekIsOdd = firstWeekIsOdd
    )

    private fun record(
        sectionId: Long = 11L,
        date: Long,
        startTime: String = "08:00",
        status: AttendanceStatus,
        note: String = "",
        id: Long = 0L,
        createdAt: Long = 1_700_000_000_000L,
        updatedAt: Long = createdAt
    ) = AttendanceRecord(
        id = id,
        sectionId = sectionId,
        dateEpochDay = date,
        startTime = startTime,
        endTime = "10:00",
        status = status,
        note = note,
        updatedAt = updatedAt,
        createdAt = createdAt
    )

    private fun overview(
        sections: List<SectionWithDetails> = listOf(section()),
        records: List<AttendanceRecord> = emptyList(),
        overrides: List<AttendanceSessionOverride> = emptyList(),
        policies: List<AttendancePolicyEntity> = emptyList(),
        preferences: UserPreferences = prefs(),
        todayEpochDay: Long = today,
        now: Int = nowMinutes
    ) = AttendanceEngine.buildOverview(
        sections = sections,
        records = records,
        overrides = overrides,
        policyEntities = policies,
        preferences = preferences,
        todayEpochDay = todayEpochDay,
        nowMinutes = now
    )

    // ------------------------------------------------------------ generation

    @Test
    fun `weekly sessions are generated for all 16 weeks with unique ids`() {
        val result = overview()
        assertEquals(16, result.sessions.size)
        assertEquals(16, result.sessions.map { it.id }.distinct().size)
        assertNotNull(result.window)
        assertEquals(startDay, result.window!!.startEpochDay)
        assertEquals(startDay + 112, result.window!!.endEpochDayExclusive)
        // 5 past + 1 today held, 10 future
        assertEquals(6, result.overallStats.held)
        assertEquals(6, result.overallStats.unrecorded)
        assertEquals(0, result.overallStats.recorded)
        assertNull(result.overallPercent)
        assertEquals(6, result.pendingSessions.size)
    }

    @Test
    fun `configured semester weeks drive the session horizon`() {
        val custom = overview(
            preferences = prefs().copy(semesterWeeks = 20)
        )
        assertEquals(20, custom.sessions.size)
        assertEquals(startDay + 140, custom.window!!.endEpochDayExclusive)
        // The same 6 held sessions fall in the past, whichever term length.
        assertEquals(6, custom.overallStats.held)
        assertEquals(6, custom.overallStats.unrecorded)

        val shorter = overview(
            preferences = prefs().copy(semesterWeeks = 5)
        )
        // Five weeks only: weeks 1..5 (today is week 6, outside the horizon).
        assertEquals(5, shorter.sessions.size)
        assertEquals(startDay + 35, shorter.window!!.endEpochDayExclusive)

        // Out-of-range values normalize to 1..30 weeks instead of exploding.
        val clamped = AttendanceEngine.semesterWindow(startDay, 99)
        assertEquals(startDay + 30 * 7L, clamped!!.endEpochDayExclusive)
        val minimum = AttendanceEngine.semesterWindow(startDay, 0)
        assertEquals(startDay + 7L, minimum!!.endEpochDayExclusive)
        assertNull(AttendanceEngine.semesterWindow(null, 20))
    }

    @Test
    fun `biweekly sessions only generate in matching parity weeks`() {
        val oddOnly = section(weekType = WeekType.ODD_WEEKS)
        val result = overview(sections = listOf(oddOnly))
        // Weeks 1,3,5,...,15 → 8 occurrences.
        assertEquals(8, result.sessions.size)
        val evenOnly = section(sectionId = 12L, weekType = WeekType.EVEN_WEEKS)
        val evenResult = overview(sections = listOf(evenOnly))
        assertEquals(8, evenResult.sessions.size)
    }

    @Test
    fun `without a semester start no sessions are invented`() {
        val result = overview(preferences = prefs(start = null))
        assertNull(result.window)
        assertTrue(result.sessions.isEmpty())
        assertTrue(result.pendingSessions.isEmpty())
    }

    @Test
    fun `today future sessions are held only after their start time`() {
        val beforeStart = overview(now = 7 * 60)
        // Today's 08:00 class has not started at 07:00.
        assertEquals(0, beforeStart.todaySessions.first { it.dateEpochDay == today && it.startTime == "08:00" }.let {
            if (it.isHeld) 1 else 0
        })
        val afterStart = overview(now = 9 * 60)
        assertTrue(afterStart.todaySessions.first { it.startTime == "08:00" }.isHeld)
    }

    @Test
    fun `a record on a timetable that later changed stays visible`() {
        val recordDay = startDay + 1L // does not match the Wednesday-only timetable
        val result = overview(
            records = listOf(record(date = recordDay, startTime = "14:00", status = AttendanceStatus.PRESENT))
        )
        val orphan = result.sessions.firstOrNull { it.dateEpochDay == recordDay && it.startTime == "14:00" }
        assertNotNull(orphan)
        assertEquals(AttendanceSessionState.PRESENT, orphan!!.state)
        assertEquals(1, result.overallStats.present)
    }

    // -------------------------------------------------------- scenarios A–H

    /** Scenario A: a normal present session counts as attended. */
    @Test
    fun `scenario A - normal present session`() {
        val result = overview(
            records = listOf(record(date = startDay, status = AttendanceStatus.PRESENT))
        )
        assertEquals(1, result.overallStats.present)
        assertEquals(0, result.overallStats.absent)
        assertEquals(5, result.overallStats.unrecorded)
        assertEquals(100.0, result.overallPercent!!, 0.001)
    }

    /** Scenario B: a forgotten absence marked later is retroactive and updates stats. */
    @Test
    fun `scenario B - forgotten absence can be recorded weeks later`() {
        val before = overview()
        assertEquals(0, before.overallStats.absent)
        assertEquals(6, before.pendingSessions.size)

        val lateRecord = record(
            date = startDay,
            status = AttendanceStatus.ABSENT,
            note = "بیمار بودم",
            createdAt = 1_700_000_500_000L
        )
        val after = overview(records = listOf(lateRecord))
        assertEquals(1, after.overallStats.absent)
        assertEquals(5, after.overallStats.unrecorded)
        assertEquals(5, after.pendingSessions.size)
        assertEquals(0.0, after.overallPercent!!, 0.001)
        val saved = after.sessions.first { it.dateEpochDay == startDay }
        assertEquals(AttendanceSessionState.ABSENT, saved.state)
        assertEquals("بیمار بودم", saved.note)
        assertEquals(1_700_000_500_000L, saved.recordCreatedAt)
        // Session date and record creation timestamp are distinct concepts.
        assertTrue(saved.dateEpochDay != saved.recordCreatedAt)
    }

    /** Scenario C: forgotten attendance (present) marked later. */
    @Test
    fun `scenario C - forgotten attendance can be recorded retroactively`() {
        val result = overview(
            records = listOf(record(date = startDay + 14, status = AttendanceStatus.PRESENT))
        )
        assertEquals(1, result.overallStats.present)
        assertEquals(5, result.overallStats.unrecorded)
        assertEquals(100.0, result.overallPercent!!, 0.001)
        val session = result.sessions.first { it.dateEpochDay == startDay + 14 }
        assertEquals(AttendanceSessionState.PRESENT, session.state)
        assertFalse(session.isPending)
    }

    /** Scenario D: editing absent → present keeps a single record and updates stats. */
    @Test
    fun `scenario D - editing absent to present replaces the decision`() {
        val absence = record(date = startDay, status = AttendanceStatus.ABSENT)
        val first = overview(records = listOf(absence))
        assertEquals(0.0, first.overallPercent!!, 0.001)

        val edited = absence.copy(
            status = AttendanceStatus.PRESENT,
            note = "اشتباه ثبت شد",
            updatedAt = 1_700_000_900_000L
        )
        val second = overview(records = listOf(edited))
        assertEquals(1, second.overallStats.present)
        assertEquals(0, second.overallStats.absent)
        assertEquals(1, second.overallStats.recorded)
        assertEquals(100.0, second.overallPercent!!, 0.001)
    }

    /** Scenario E: duplicate rows for the same occurrence never double-count. */
    @Test
    fun `scenario E - duplicate rows for one occurrence are counted once`() {
        val duplicates = listOf(
            record(id = 1, date = startDay, status = AttendanceStatus.ABSENT, updatedAt = 1L),
            record(id = 2, date = startDay, status = AttendanceStatus.PRESENT, updatedAt = 2L)
        )
        val result = overview(records = duplicates)
        assertEquals(1, result.overallStats.recorded)
        assertEquals(1, result.overallStats.present)
        assertEquals(0, result.overallStats.absent)
        assertEquals(1, result.sessions.count { it.dateEpochDay == startDay })
    }

    /** Scenario F: a cancelled session is not absent and is excluded from stats. */
    @Test
    fun `scenario F - cancelled session never counts as absence`() {
        val cancel = AttendanceSessionOverride(
            sectionId = 11L,
            dateEpochDay = startDay,
            startTime = "08:00",
            endTime = "10:00",
            isCancelled = true,
            note = "تعطیل رسمی"
        )
        // Even a stale absence row must not leak into stats.
        val stale = record(date = startDay, status = AttendanceStatus.ABSENT)
        val result = overview(records = listOf(stale), overrides = listOf(cancel))
        val session = result.sessions.first { it.dateEpochDay == startDay }
        assertEquals(AttendanceSessionState.CANCELLED, session.state)
        assertEquals(0, result.overallStats.absent)
        assertEquals(1, result.overallStats.cancelled)
        assertEquals(5, result.pendingSessions.size)
        assertFalse(result.pendingSessions.any { it.dateEpochDay == startDay })
        assertEquals("تعطیل رسمی", session.sessionNote)
    }

    /** Scenario G: future sessions are excluded from every statistic. */
    @Test
    fun `scenario G - future sessions are excluded even if pre-marked`() {
        val futureDay = startDay + 70L
        val result = overview(
            records = listOf(record(date = futureDay, status = AttendanceStatus.ABSENT))
        )
        val future = result.sessions.first { it.dateEpochDay == futureDay }
        assertTrue(future.isFuture)
        assertEquals(0, result.overallStats.absent)
        assertEquals(0, result.overallStats.recorded)
        assertEquals(6, result.overallStats.held)
        assertFalse(result.pendingSessions.any { it.dateEpochDay == futureDay })
    }

    /** Scenario H: unrecorded sessions are listed but never treated as absences. */
    @Test
    fun `scenario H - unrecorded past sessions are listed and not absences`() {
        val result = overview()
        assertEquals(6, result.pendingSessions.size)
        assertEquals(6, result.overallStats.unrecorded)
        assertEquals(0, result.overallStats.absent)
        assertEquals(0, result.overallStats.recorded)
        assertNull(result.overallPercent)
        assertTrue(result.pendingSessions.all { it.state == AttendanceSessionState.NOT_RECORDED })
        assertTrue(result.reminders.any { it.kind == AttendanceReminderKind.UNRECORDED_PAST })
        // Pending sessions are ordered newest first (quick-action order).
        assertEquals(
            result.pendingSessions.map { it.dateEpochDay }.sortedDescending(),
            result.pendingSessions.map { it.dateEpochDay }
        )
    }

    // ---------------------------------------------------- percentages/policy

    @Test
    fun `percentage excludes unrecorded and cancelled sessions`() {
        val sessions = listOf(
            record(date = startDay, status = AttendanceStatus.PRESENT),
            record(date = startDay + 7, status = AttendanceStatus.ABSENT)
        )
        val cancel = AttendanceSessionOverride(
            sectionId = 11L,
            dateEpochDay = startDay + 14,
            startTime = "08:00",
            endTime = "10:00",
            isCancelled = true
        )
        val result = overview(records = sessions, overrides = listOf(cancel))
        // 1 present / (1 present + 1 absent) = 50%; 3 held unrecorded ignored.
        assertEquals(50.0, result.overallPercent!!, 0.001)
        assertEquals(3, result.overallStats.unrecorded)
        assertEquals(1, result.overallStats.cancelled)
    }

    @Test
    fun `late counts as present by default and can be configured per course`() {
        val late = record(date = startDay, status = AttendanceStatus.LATE)
        val present = record(date = startDay + 7, status = AttendanceStatus.PRESENT)
        val defaultResult = overview(records = listOf(late, present))
        assertEquals(100.0, defaultResult.overallPercent!!, 0.001)

        val policy = AttendancePolicyEntity(courseId = 1L, lateCountsAsPresent = false)
        val custom = overview(records = listOf(late, present), policies = listOf(policy))
        assertEquals(50.0, custom.courses.single().percent!!, 0.001)
        assertEquals(true, custom.courses.single().policy.hasCourseOverride)
    }

    @Test
    fun `excused is excluded from absence limit by default and configurable`() {
        val excused = record(date = startDay, status = AttendanceStatus.EXCUSED)
        val absent = record(date = startDay + 7, status = AttendanceStatus.ABSENT)
        val defaultResult = overview(records = listOf(excused, absent), preferences = prefs(absenceLimit = 3))
        val defaultCourse = defaultResult.courses.single()
        assertEquals(1, defaultCourse.absenceCount)
        assertEquals(2, defaultCourse.remainingAbsences)
        // Excused still counts in percentage denominator as not attended.
        assertEquals(0.0, defaultCourse.percent!!, 0.001)

        val policy = AttendancePolicyEntity(courseId = 1L, excusedCountsAsAbsence = true)
        val custom = overview(
            records = listOf(excused, absent),
            policies = listOf(policy),
            preferences = prefs(absenceLimit = 3)
        )
        assertEquals(2, custom.courses.single().absenceCount)
        assertEquals(1, custom.courses.single().remainingAbsences)
    }

    @Test
    fun `unset absence limit stays unset and is never invented`() {
        val result = overview(preferences = prefs(absenceLimit = 0))
        val course = result.courses.single()
        assertNull(course.policy.absenceLimit)
        assertEquals(AttendanceLimitState.NOT_CONFIGURED, course.limitState)
        assertNull(course.remainingAbsences)
        assertTrue(result.reminders.none { it.kind.name.startsWith("LIMIT") })
        assertFalse(result.defaultPolicy.hasLimit)
    }

    @Test
    fun `negative global limit is treated as not configured`() {
        val course = overview(preferences = prefs(absenceLimit = -2)).courses.single()
        assertNull(course.policy.absenceLimit)
        assertEquals(AttendanceLimitState.NOT_CONFIGURED, course.limitState)
    }

    @Test
    fun `limit progresses through safe near reached and exceeded`() {
        val policy = AttendanceEngine.defaultPolicy(3)
        assertEquals(AttendanceLimitState.SAFE, AttendanceEngine.limitState(1, policy))
        assertEquals(AttendanceLimitState.NEAR, AttendanceEngine.limitState(2, policy))
        assertEquals(AttendanceLimitState.REACHED, AttendanceEngine.limitState(3, policy))
        assertEquals(AttendanceLimitState.EXCEEDED, AttendanceEngine.limitState(4, policy))
        assertEquals(AttendanceLimitState.NOT_CONFIGURED, AttendanceEngine.limitState(0, AttendanceEngine.defaultPolicy(0)))

        val safe = overview(
            records = listOf(record(date = startDay, status = AttendanceStatus.ABSENT)),
            preferences = prefs(absenceLimit = 3)
        ).courses.single()
        assertEquals(2, safe.remainingAbsences)
        assertEquals(AttendanceLimitState.SAFE, safe.limitState)

        val exceeded = overview(
            records = listOf(
                record(date = startDay, status = AttendanceStatus.ABSENT),
                record(date = startDay + 7, status = AttendanceStatus.ABSENT),
                record(date = startDay + 14, status = AttendanceStatus.ABSENT),
                record(date = startDay + 21, status = AttendanceStatus.ABSENT)
            ),
            preferences = prefs(absenceLimit = 3)
        ).courses.single()
        assertEquals(-1, exceeded.remainingAbsences)
        assertEquals(AttendanceLimitState.EXCEEDED, exceeded.limitState)
    }

    @Test
    fun `per-course limit override wins over the global setting and zero unsets it`() {
        val overrideFive = AttendancePolicyEntity(courseId = 1L, absenceLimit = 5)
        val course = overview(policies = listOf(overrideFive), preferences = prefs(absenceLimit = 3))
            .courses.single()
        assertEquals(5, course.policy.absenceLimit)
        assertTrue(course.policy.hasCourseOverride)

        val overrideNone = AttendancePolicyEntity(courseId = 1L, absenceLimit = 0)
        val courseNone = overview(policies = listOf(overrideNone), preferences = prefs(absenceLimit = 3))
            .courses.single()
        assertNull(courseNone.policy.absenceLimit)
        assertEquals(AttendanceLimitState.NOT_CONFIGURED, courseNone.limitState)
    }

    @Test
    fun `limit reminders fire only when the app notifications preference is enabled`() {
        val absent = listOf(
            record(date = startDay, status = AttendanceStatus.ABSENT),
            record(date = startDay + 7, status = AttendanceStatus.ABSENT),
            record(date = startDay + 14, status = AttendanceStatus.ABSENT),
            record(date = startDay + 21, status = AttendanceStatus.ABSENT)
        )
        val enabled = overview(records = absent, preferences = prefs(notifications = true))
        val exceeded = enabled.reminders.filter { it.kind == AttendanceReminderKind.LIMIT_EXCEEDED }
        assertEquals(1, exceeded.size)
        assertEquals("ریاضی ۱", exceeded.single().titleFa)
        // Pending reminder is grouped into a single item, never one per session.
        assertEquals(1, enabled.reminders.count { it.kind == AttendanceReminderKind.UNRECORDED_PAST })

        val disabled = overview(records = absent, preferences = prefs(notifications = false))
        assertTrue(disabled.reminders.isEmpty())
    }

    // -------------------------------------------------------- simulator

    @Test
    fun `simulator projects absences and percentage without mutating real stats`() {
        val course = overview(
            records = listOf(
                record(date = startDay, status = AttendanceStatus.PRESENT),
                record(date = startDay + 7, status = AttendanceStatus.PRESENT),
                record(date = startDay + 14, status = AttendanceStatus.PRESENT),
                record(date = startDay + 21, status = AttendanceStatus.PRESENT)
            ),
            preferences = prefs(absenceLimit = 3)
        ).courses.single()
        val before = course.stats
        val simulation = AttendanceEngine.simulate(course, 2)
        assertTrue(simulation.feasible)
        assertEquals(2, simulation.simulatedMissed)
        assertEquals(2, simulation.projectedAbsent)
        // 4 present of (4 + 2) recorded = 66.7%
        assertEquals(66.666, simulation.projectedPercent!!, 0.01)
        assertEquals(1, simulation.projectedRemaining)
        assertEquals(AttendanceLimitState.NEAR, simulation.projectedLimitState)
        // Real data is untouched.
        assertEquals(before, course.stats)
        assertEquals(0, course.absenceCount)
        assertEquals(10, course.futureSessions)
    }

    @Test
    fun `simulator reports infeasible requests and unset limit honestly`() {
        val course = overview(preferences = prefs(absenceLimit = 0)).courses.single()
        val tooMany = AttendanceEngine.simulate(course, 99)
        assertFalse(tooMany.feasible)
        assertEquals(course.futureSessions, tooMany.simulatedMissed)
        assertNull(tooMany.projectedRemaining)
        assertEquals(AttendanceLimitState.NOT_CONFIGURED, tooMany.projectedLimitState)
        assertEquals(10, course.futureSessions)
    }

    // -------------------------------------------------------- analytics

    @Test
    fun `analytics computes weekly trend distribution comparison and late stats`() {
        val sections = listOf(
            section(courseId = 1L, sectionId = 11L, code = "MATH101", name = "ریاضی ۱"),
            section(courseId = 2L, sectionId = 21L, code = "PHYS101", name = "فیزیک ۱")
        )
        val records = listOf(
            record(sectionId = 11L, date = startDay, status = AttendanceStatus.PRESENT),
            record(sectionId = 11L, date = startDay + 7, status = AttendanceStatus.LATE),
            record(sectionId = 21L, date = startDay, status = AttendanceStatus.ABSENT),
            record(sectionId = 21L, date = startDay + 7, status = AttendanceStatus.EXCUSED)
        )
        val result = overview(sections = sections, records = records)
        val analytics = AttendanceEngine.analytics(result, startDay)
        assertEquals(2, analytics.weekly.size)
        assertEquals("هفتهٔ ۱", analytics.weekly[0].labelFa)
        assertEquals(50.0, analytics.weekly[0].percent!!, 0.001)
        assertEquals(50.0, analytics.weekly[1].percent!!, 0.001)
        assertEquals(2, analytics.comparison.size)
        assertEquals(4, analytics.distribution.sumOf { it.count })
        assertEquals(100.0, analytics.distribution.sumOf { it.percent }, 0.001)
        // Not Recorded never appears as a distribution slice.
        assertTrue(analytics.distribution.none { it.state == AttendanceSessionState.NOT_RECORDED || it.state == AttendanceSessionState.CANCELLED })
        assertEquals(1, analytics.totalLate)
        assertEquals(25.0, analytics.lateRatePercent!!, 0.001)
        // Course comparison excludes courses with no held sessions.
        val noHeld = overview(sections = listOf(section(courseId = 3L, sectionId = 31L, code = "EMPTY", sessions = emptyList())), records = records)
        assertTrue(AttendanceEngine.analytics(noHeld, startDay).comparison.none { it.courseId == 3L })
    }

    @Test
    fun `analytics is empty-safe when nothing is recorded`() {
        val analytics = AttendanceEngine.analytics(overview(), startDay)
        assertTrue(analytics.weekly.isEmpty())
        assertEquals(0, analytics.totalLate)
        assertNull(analytics.lateRatePercent)
        assertTrue(analytics.distribution.all { it.count == 0 && it.percent == 0.0 })
    }

    @Test
    fun `monthly calendar groups sessions by Jalali day`() {
        val ymd = JalaliDate.fromEpochDay(startDay)!!
        val result = overview()
        val grouped = AttendanceEngine.sessionsInJalaliMonth(result.sessions, ymd.year, ymd.month)
        assertTrue(grouped.isNotEmpty())
        assertTrue(grouped.values.flatten().all {
            val d = JalaliDate.fromEpochDay(it.dateEpochDay)!!
            d.year == ymd.year && d.month == ymd.month
        })
        val otherMonth = if (ymd.month == 12) 1 else ymd.month + 1
        val otherYear = if (ymd.month == 12) ymd.year + 1 else ymd.year
        // Sessions generated from startDay+35 onward may be in another month, but
        // the start month must contain at least the first week's session.
        assertTrue(AttendanceEngine.sessionsInJalaliMonth(result.sessions, otherYear, otherMonth).isNotEmpty() || result.sessions.all {
            JalaliDate.fromEpochDay(it.dateEpochDay)!!.month == ymd.month
        })
    }

    @Test
    fun `stats helpers keep excluded counts out of the recorded total`() {
        val stats = AttendanceStats(present = 2, absent = 1, late = 1, excused = 1, unrecorded = 4, cancelled = 2)
        assertEquals(5, stats.recorded)
        assertEquals(5, stats.total)
        assertEquals(9, stats.held)
        assertEquals(1, stats.absenceCount)
        val sum = stats + AttendanceStats(present = 1, unrecorded = 1)
        assertEquals(6, sum.recorded)
        assertEquals(11, sum.held)
        assertEquals(2, sum.cancelled)
    }

    @Test
    fun `zero limit reminder logic does not flag a clean course`() {
        val result = overview(preferences = prefs(absenceLimit = 3))
        assertTrue(result.reminders.none { it.kind.name.startsWith("LIMIT") })
        val withOneAbsence = overview(
            records = listOf(record(date = startDay, status = AttendanceStatus.ABSENT)),
            preferences = prefs(absenceLimit = 3)
        )
        assertTrue(withOneAbsence.reminders.none { it.kind.name.startsWith("LIMIT") })
    }
}
