package ir.courseplanner.app.engine

import ir.courseplanner.app.data.model.Course
import ir.courseplanner.app.data.model.Exam
import ir.courseplanner.app.data.model.ExamType
import ir.courseplanner.app.data.preferences.UserPreferences
import ir.courseplanner.app.util.JalaliDate
import ir.courseplanner.app.util.JalaliYmd
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Pure exam-center rules behind scenarios A–K: countdowns, duplicates, exact
 * reminder copy, per-exam/global gating and the smart end-of-semester
 * registration reminder derived from the configured semester window.
 */
class ExamCenterEngineTest {

    private val startDay = 1000L
    private val tenWeekDays = 70L

    private fun prefs(
        semesterStart: Long? = startDay,
        weeks: Int = 10,
        notifications: Boolean = true,
        registration: Boolean = true,
        firstDismissed: Boolean = false,
        followDismissed: Boolean = false,
        firstNotified: Boolean = false,
        followNotified: Boolean = false,
        termActive: Boolean = true,
        exam7: Boolean = true,
        exam3: Boolean = true,
        exam1: Boolean = true,
        firstThreshold: Int = 70,
        followThreshold: Int = 80
    ) = UserPreferences(
        isTermActive = termActive,
        semesterStartEpochDay = semesterStart,
        semesterWeeks = weeks,
        notificationsEnabled = notifications,
        examReminder7DaysEnabled = exam7,
        examReminder3DaysEnabled = exam3,
        examReminder1DayEnabled = exam1,
        examRegistrationReminderEnabled = registration,
        examRegistrationFirstThresholdPercent = firstThreshold,
        examRegistrationFollowUpThresholdPercent = followThreshold,
        examRegistrationFirstDismissed = firstDismissed,
        examRegistrationFollowUpDismissed = followDismissed,
        examRegistrationFirstNotified = firstNotified,
        examRegistrationFollowUpNotified = followNotified
    )

    private fun course(
        id: Long,
        code: String = "C$id",
        name: String = "درس $id",
        archived: Boolean = false
    ) = Course(id = id, code = code, name = name, isArchived = archived)

    private fun exam(
        id: Long = 1L,
        courseId: Long = 1L,
        type: ExamType = ExamType.FINAL,
        day: Long = 1050L,
        time: String = "",
        remind7: Boolean = true,
        remind3: Boolean = true,
        remind1: Boolean = true
    ) = Exam(
        id = id,
        courseId = courseId,
        examType = type,
        examDateEpochDay = day,
        examTime = time,
        remind7Days = remind7,
        remind3Days = remind3,
        remind1Day = remind1
    )

    // ------------------------------------------------------------ reminder copy

    @Test
    fun `reminder copy matches the exact required Persian messages`() {
        assertEquals(
            "۷ روز تا امتحان ریاضی باقی مانده است.",
            ExamCenterEngine.reminderBody("ریاضی", 7)
        )
        assertEquals(
            "فقط ۳ روز تا امتحان ریاضی فرصت داری.",
            ExamCenterEngine.reminderBody("ریاضی", 3)
        )
        assertEquals(
            "یادآوری: امتحان ریاضی فرداست.",
            ExamCenterEngine.reminderBody("ریاضی", 1)
        )
    }

    @Test
    fun `effective reminder intervals require both global and per-exam flags`() {
        val allOn = exam(id = 1, remind7 = true, remind3 = true, remind1 = true)
        assertEquals(
            listOf(7, 3, 1),
            ExamCenterEngine.effectiveReminderIntervals(prefs(), allOn)
        )
        assertEquals(
            listOf(7, 1),
            ExamCenterEngine.effectiveReminderIntervals(prefs(exam3 = false), allOn)
        )
        val disabledOne = exam(id = 2, remind7 = false, remind3 = true, remind1 = false)
        assertEquals(
            listOf(3),
            ExamCenterEngine.effectiveReminderIntervals(prefs(), disabledOne)
        )
        val allOff = exam(id = 3, remind7 = false, remind3 = false, remind1 = false)
        assertTrue(ExamCenterEngine.effectiveReminderIntervals(prefs(), allOff).isEmpty())
    }

    // -------------------------------------------------------------- countdown

    @Test
    fun `countdown labels and ordering treat today as upcoming and past as history`() {
        val today = 1050L
        val examToday = exam(id = 1, day = today)
        val examTomorrow = exam(id = 2, day = today + 1)
        val examLater = exam(id = 3, day = today + 5)
        val examPast = exam(id = 4, day = today - 1)

        assertEquals("امروز", ExamCenterEngine.countdownLabel(examToday, today))
        assertEquals("فردا", ExamCenterEngine.countdownLabel(examTomorrow, today))
        assertEquals("۵ روز مانده", ExamCenterEngine.countdownLabel(examLater, today))
        assertEquals("۱ روز گذشته", ExamCenterEngine.countdownLabel(examPast, today))
        assertEquals(0L, ExamCenterEngine.daysUntil(examToday, today))
        assertTrue(ExamCenterEngine.isToday(examToday, today))
        assertTrue(ExamCenterEngine.isPast(examPast, today))
        assertFalse(ExamCenterEngine.isPast(examToday, today))

        val all = listOf(examLater, examPast, examToday, examTomorrow)
        assertEquals(
            listOf(1L, 2L, 3L),
            ExamCenterEngine.upcomingExams(all, today).map { it.id }
        )
        assertEquals(listOf(4L), ExamCenterEngine.pastExams(all, today).map { it.id })
        assertEquals(1L, ExamCenterEngine.nearestUpcoming(all, today)?.id)
        assertEquals(listOf(3L), ExamCenterEngine.examsOnDay(all, today + 5).map { it.id })
    }

    // ---------------------------------------------------------------- duplicates

    @Test
    fun `duplicate detection allows different type or date but rejects same triple`() {
        val existing = listOf(
            exam(id = 10, courseId = 1, type = ExamType.FINAL, day = 1050)
        )
        assertTrue(
            ExamCenterEngine.isDuplicate(existing, 1, ExamType.FINAL, 1050)
        )
        assertFalse(
            ExamCenterEngine.isDuplicate(existing, 1, ExamType.MIDTERM, 1050)
        )
        assertFalse(
            ExamCenterEngine.isDuplicate(existing, 1, ExamType.FINAL, 1051)
        )
        assertFalse(
            ExamCenterEngine.isDuplicate(existing, 2, ExamType.FINAL, 1050)
        )
        // Editing the same row keeps its own row and is not a duplicate.
        assertFalse(
            ExamCenterEngine.isDuplicate(existing, 1, ExamType.FINAL, 1050, excludingId = 10)
        )
    }

    // --------------------------------------------------------------- formatting

    @Test
    fun `time normalization accepts Persian digits and rejects invalid values`() {
        assertEquals("09:30", ExamCenterEngine.normalizeTime("۹:۳۰"))
        assertEquals("09:30", ExamCenterEngine.normalizeTime("9.30"))
        assertEquals("23:59", ExamCenterEngine.normalizeTime(" 23 : 59 "))
        assertEquals("", ExamCenterEngine.normalizeTime(""))
        assertEquals("", ExamCenterEngine.normalizeTime("   "))
        assertEquals("", ExamCenterEngine.normalizeTime("24:00"))
        assertEquals("", ExamCenterEngine.normalizeTime("09:60"))
        assertEquals("", ExamCenterEngine.normalizeTime("abc"))
        assertEquals("۰۹:۳۰", ExamCenterEngine.formatTimeFa("09:30"))
        assertEquals("", ExamCenterEngine.formatTimeFa(""))
    }

    @Test
    fun `formatDateFa formats a Jalali date with Persian digits and weekday`() {
        val epoch = JalaliDate.toEpochDay(1404, 7, 5)!!
        val text = ExamCenterEngine.formatDateFa(epoch)
        assertTrue(text.contains("۱۴۰۴"))
        assertTrue(text.contains("مهر"))
        assertTrue(text.contains("۵"))
        assertFalse(ExamCenterEngine.formatDateFa(epoch, includeWeekday = false).contains("شنبه"))
    }

    // ------------------------------------------------------------ semester progress

    @Test
    fun `semester progress derives from configured start and weeks not a fixed 16`() {
        val halfway = ExamCenterEngine.semesterProgress(startDay, 10, startDay + 35)
        assertEquals(ExamSemesterStatus.IN_PROGRESS, halfway.status)
        assertEquals(50, halfway.percent)
        assertEquals(startDay, halfway.startEpochDay)
        assertEquals(startDay + tenWeekDays, halfway.endEpochDayExclusive)

        // With 10 weeks, day 49 is exactly 70%, while with 16 weeks it is only ~43%.
        assertEquals(70, ExamCenterEngine.semesterProgress(startDay, 10, startDay + 49).percent)
        assertEquals(43, ExamCenterEngine.semesterProgress(startDay, 16, startDay + 49).percent)

        val before = ExamCenterEngine.semesterProgress(startDay, 10, startDay - 1)
        assertEquals(ExamSemesterStatus.BEFORE_START, before.status)
        assertEquals(0, before.percent)

        val after = ExamCenterEngine.semesterProgress(startDay, 10, startDay + tenWeekDays)
        assertEquals(ExamSemesterStatus.ENDED, after.status)
        assertEquals(100, after.percent)
    }

    @Test
    fun `missing or invalid semester info yields not configured`() {
        assertEquals(
            ExamSemesterStatus.NOT_CONFIGURED,
            ExamCenterEngine.semesterProgress(null, 16, 1000).status
        )
        assertEquals(
            ExamSemesterStatus.NOT_CONFIGURED,
            ExamCenterEngine.semesterProgress(startDay, 0, 1000).status
        )
        assertEquals(
            ExamSemesterStatus.NOT_CONFIGURED,
            ExamCenterEngine.semesterProgress(startDay, 31, 1000).status
        )
        assertFalse(ExamCenterEngine.semesterProgress(null, 16, 1000).isConfigured)
    }

    // ------------------------------------------- end-of-semester registration

    private val activeCourses = listOf(
        course(1, code = "CS101", name = "برنامه‌نویسی"),
        course(2, code = "MATH101", name = "ریاضی"),
        course(3, code = "OLD101", name = "درس بایگانی", archived = true)
    )

    @Test
    fun `registration reminder waits for the 70 percent threshold and lists missing active courses`() {
        assertNull(
            ExamCenterEngine.registrationReminderDecision(
                activeCourses = activeCourses,
                exams = emptyList(),
                preferences = prefs(),
                todayEpochDay = startDay + 48 // 68%
            )
        )

        val decision = ExamCenterEngine.registrationReminderDecision(
            activeCourses = activeCourses,
            exams = listOf(exam(courseId = 1, day = 1050)),
            preferences = prefs(),
            todayEpochDay = startDay + 49 // 70%
        )
        assertNotNull(decision)
        assertEquals(1, decision!!.stage)
        assertEquals(70, decision.thresholdPercent)
        assertEquals(70, decision.progressPercent)
        assertEquals(listOf(2L), decision.missingCourses.map { it.id })
    }

    @Test
    fun `registration reminder hides once every active course has an exam`() {
        val exams = listOf(
            exam(id = 1, courseId = 1, day = 1050),
            exam(id = 2, courseId = 2, day = 1055)
        )
        assertNull(
            ExamCenterEngine.registrationReminderDecision(
                activeCourses = activeCourses,
                exams = exams,
                preferences = prefs(),
                todayEpochDay = startDay + 49
            )
        )
    }

    @Test
    fun `partial registration only lists courses without any exam`() {
        val decision = ExamCenterEngine.registrationReminderDecision(
            activeCourses = activeCourses,
            exams = listOf(
                exam(id = 1, courseId = 2, type = ExamType.MIDTERM, day = 1040),
                exam(id = 2, courseId = 2, type = ExamType.FINAL, day = 1060)
            ),
            preferences = prefs(),
            todayEpochDay = startDay + 49
        )
        assertNotNull(decision)
        assertEquals(listOf(1L), decision!!.missingCourses.map { it.id })
    }

    @Test
    fun `dismissed first reminder only allows one follow-up at the later threshold`() {
        val exams = listOf(exam(courseId = 1, day = 1050))

        // Dismissed first banner, still below 80%: no reminder.
        assertNull(
            ExamCenterEngine.registrationReminderDecision(
                activeCourses = activeCourses,
                exams = exams,
                preferences = prefs(firstDismissed = true),
                todayEpochDay = startDay + 50 // ~71%
            )
        )
        // At 80%: single follow-up appears.
        val followUp = ExamCenterEngine.registrationReminderDecision(
            activeCourses = activeCourses,
            exams = exams,
            preferences = prefs(firstDismissed = true),
            todayEpochDay = startDay + 56 // 80%
        )
        assertNotNull(followUp)
        assertEquals(2, followUp!!.stage)
        assertEquals(80, followUp.thresholdPercent)

        // Dismissing the follow-up ends the reminders for the term.
        assertNull(
            ExamCenterEngine.registrationReminderDecision(
                activeCourses = activeCourses,
                exams = exams,
                preferences = prefs(firstDismissed = true, followDismissed = true),
                todayEpochDay = startDay + 56
            )
        )
    }

    @Test
    fun `registration decision respects notification toggles term state and semester dates`() {
        val exams = listOf(exam(courseId = 1, day = 1050))
        val at70 = startDay + 49

        assertNull(
            ExamCenterEngine.registrationReminderDecision(
                activeCourses, exams, prefs(notifications = false), at70
            )
        )
        assertNull(
            ExamCenterEngine.registrationReminderDecision(
                activeCourses, exams, prefs(registration = false), at70
            )
        )
        assertNull(
            ExamCenterEngine.registrationReminderDecision(
                activeCourses, exams, prefs(semesterStart = null), at70
            )
        )
        assertNull(
            ExamCenterEngine.registrationReminderDecision(
                activeCourses, exams, prefs(termActive = false), at70
            )
        )
        // Ended semester: no progress reminder anymore.
        assertNull(
            ExamCenterEngine.registrationReminderDecision(
                activeCourses, exams, prefs(), startDay + tenWeekDays
            )
        )
    }

    @Test
    fun `pending registration notification fires at most once per stage`() {
        val exams = listOf(exam(courseId = 1, day = 1050))
        val at70 = startDay + 49

        val pendingFirst = ExamCenterEngine.pendingRegistrationNotification(
            activeCourses, exams, prefs(), at70
        )
        assertEquals(1, pendingFirst?.stage)

        // Once the local notification for stage 1 fired, it is not scheduled daily.
        assertNull(
            ExamCenterEngine.pendingRegistrationNotification(
                activeCourses, exams, prefs(firstNotified = true), at70
            )
        )
        assertNull(
            ExamCenterEngine.pendingRegistrationNotification(
                activeCourses, exams, prefs(firstNotified = true), at70 + 1
            )
        )

        // Dismissing the first banner re-enables a single follow-up at 80%, which
        // also fires once only.
        val at80 = startDay + 56
        val pendingFollow = ExamCenterEngine.pendingRegistrationNotification(
            activeCourses,
            exams,
            prefs(firstDismissed = true),
            at80
        )
        assertEquals(2, pendingFollow?.stage)
        assertNull(
            ExamCenterEngine.pendingRegistrationNotification(
                activeCourses,
                exams,
                prefs(firstDismissed = true, followNotified = true),
                at80
            )
        )
        assertNull(
            ExamCenterEngine.pendingRegistrationNotification(
                activeCourses,
                exams,
                prefs(firstDismissed = true, followNotified = true),
                at80 + 1
            )
        )
    }

    // ------------------------------------------------------------------ calendar

    @Test
    fun `calendar month cells align to Saturday-first weeks and navigate across years`() {
        val cells = ExamCenterEngine.monthDayEpochDays(1404, 7)
        assertEquals(0, cells.size % 7)
        val days = cells.filterNotNull()
        assertEquals(JalaliDate.monthLength(1404, 7), days.size)
        assertEquals(JalaliDate.toEpochDay(1404, 7, 1), days.first())
        assertEquals(
            ExamCenterEngine.firstWeekdayOfMonth(1404, 7),
            cells.indexOfFirst { it != null }
        )
        assertEquals(
            JalaliYmd(1405, 1, 1),
            ExamCenterEngine.shiftMonth(1404, 12, 1)
        )
        assertEquals(
            JalaliYmd(1403, 12, 1),
            ExamCenterEngine.shiftMonth(1404, 1, -1)
        )
        val ymd = ExamCenterEngine.currentYearMonth(JalaliDate.toEpochDay(1404, 7, 5)!!)
        assertEquals(JalaliYmd(1404, 7, 5), ymd)
    }
}
