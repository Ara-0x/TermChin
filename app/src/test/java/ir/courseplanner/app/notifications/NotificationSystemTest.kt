package ir.courseplanner.app.notifications

import ir.courseplanner.app.data.model.AttendancePolicy
import ir.courseplanner.app.data.model.AttendanceSessionState
import ir.courseplanner.app.data.model.AttendanceStats
import ir.courseplanner.app.data.model.ClassSession
import ir.courseplanner.app.data.model.Course
import ir.courseplanner.app.data.model.CourseSection
import ir.courseplanner.app.data.model.Exam
import ir.courseplanner.app.data.model.ExamType
import ir.courseplanner.app.data.model.SectionWithDetails
import ir.courseplanner.app.data.model.WeekType
import ir.courseplanner.app.data.preferences.UserPreferences
import ir.courseplanner.app.data.preferences.isWithinQuietHours
import ir.courseplanner.app.engine.AttendanceLimitState
import ir.courseplanner.app.engine.AttendanceOverview
import ir.courseplanner.app.engine.AttendanceSession
import ir.courseplanner.app.engine.CourseAttendanceSummary
import ir.courseplanner.app.engine.ExamWithCourse
import ir.courseplanner.app.util.EpochTime
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.TimeZone

/**
 * Pure contract for the centralized notification planner: category gating,
 * cancelled/out-of-timetable classes, attendance conditions, semester
 * milestones, duplicate prevention, delivery policy and quiet hours.
 */
class NotificationSystemTest {

    private val tehran = TimeZone.getTimeZone("Asia/Tehran")
    private val saturday = 20_001L

    private fun at(day: Long, hour: Int, minute: Int = 0): Long =
        EpochTime.localDateTimeMillis(day, hour * 60 + minute, tehran)

    private fun prefs(
        notifications: Boolean = true,
        termActive: Boolean = true,
        semesterStart: Long? = saturday,
        weeks: Int = 16,
        classOn: Boolean = true,
        examOn: Boolean = true,
        attendanceOn: Boolean = true,
        missingOn: Boolean = true,
        limitOn: Boolean = true,
        semesterOn: Boolean = true,
        milestoneOn: Boolean = true,
        missingExamOn: Boolean = true,
        quietHours: Boolean = false,
        quietStart: Int = 22 * 60,
        quietEnd: Int = 7 * 60,
        sound: Boolean = true,
        vibration: Boolean = true
    ) = UserPreferences(
        isTermActive = termActive,
        semesterStartEpochDay = semesterStart,
        semesterWeeks = weeks,
        notificationsEnabled = notifications,
        classNotificationsEnabled = classOn,
        examNotificationsEnabled = examOn,
        attendanceNotificationsEnabled = attendanceOn,
        attendanceMissingRecordReminderEnabled = missingOn,
        attendanceAbsenceLimitReminderEnabled = limitOn,
        semesterNotificationsEnabled = semesterOn,
        semesterMilestoneReminderEnabled = milestoneOn,
        semesterMissingExamReminderEnabled = missingExamOn,
        quietHoursEnabled = quietHours,
        quietHoursStartMinutes = quietStart,
        quietHoursEndMinutes = quietEnd,
        notificationSoundEnabled = sound,
        notificationVibrationEnabled = vibration
    )

    private fun section(
        id: Long = 1,
        name: String = "شیمی",
        day: Int = 0,
        start: String = "10:00",
        end: String = "12:00",
        examDate: String = ""
    ): SectionWithDetails {
        val course = Course(id = id, code = "C$id", name = name)
        return SectionWithDetails(
            section = CourseSection(
                id = id,
                courseId = id,
                sectionCode = "01",
                isEnrolled = true,
                examDate = examDate
            ),
            course = course,
            sessions = listOf(
                ClassSession(
                    id = id * 10,
                    sectionId = id,
                    dayOfWeek = day,
                    startTime = start,
                    endTime = end,
                    location = "اتاق ۲",
                    weekType = WeekType.EVERY_WEEK
                )
            )
        )
    }

    private fun examWith(id: Long = 1, course: Course = Course(id = 1, code = "C1", name = "ریاضی"), day: Long = saturday + 5) =
        ExamWithCourse(
            exam = Exam(
                id = id,
                courseId = course.id,
                examType = ExamType.FINAL,
                examDateEpochDay = day
            ),
            course = course
        )

    private fun attendanceSession(id: String, courseId: Long = 1) = AttendanceSession(
        id = id,
        sectionId = courseId,
        courseId = courseId,
        courseName = "شیمی",
        courseCode = "C1",
        sectionCode = "01",
        instructor = "",
        dateEpochDay = saturday - 1,
        startTime = "10:00",
        endTime = "12:00",
        dayOfWeek = 5,
        state = AttendanceSessionState.NOT_RECORDED,
        isHeld = true
    )

    private fun courseSummary(
        courseId: Long = 1,
        limit: Int?,
        absenceCount: Int,
        state: AttendanceLimitState
    ) = CourseAttendanceSummary(
        courseId = courseId,
        name = "شیمی",
        code = "C1",
        instructor = "",
        sectionIds = listOf(courseId),
        stats = AttendanceStats(absent = absenceCount),
        policy = AttendancePolicy(absenceLimit = limit),
        percent = 50.0,
        absenceCount = absenceCount,
        remainingAbsences = limit?.minus(absenceCount),
        limitState = state,
        sessions = emptyList(),
        futureSessions = 2
    )

    private fun overview(
        pending: List<AttendanceSession> = emptyList(),
        courses: List<CourseAttendanceSummary> = emptyList()
    ) = AttendanceOverview(
        window = null,
        sessions = pending,
        overallStats = AttendanceStats(),
        overallPercent = null,
        defaultPolicy = AttendancePolicy(absenceLimit = null),
        courses = courses,
        pendingSessions = pending,
        todaySessions = emptyList()
    )

    // ------------------------------------------------------------- quiet hours

    @Test
    fun `quiet hours wrap midnight and treat equal start and end as always quiet`() {
        assertTrue(isWithinQuietHours(22 * 60, 22 * 60, 7 * 60))
        assertTrue(isWithinQuietHours(23 * 60 + 59, 22 * 60, 7 * 60))
        assertTrue(isWithinQuietHours(0, 22 * 60, 7 * 60))
        assertTrue(isWithinQuietHours(6 * 60 + 59, 22 * 60, 7 * 60))
        assertFalse(isWithinQuietHours(7 * 60, 22 * 60, 7 * 60))
        assertFalse(isWithinQuietHours(12 * 60, 22 * 60, 7 * 60))

        // Same-day window works too.
        assertTrue(isWithinQuietHours(13 * 60, 12 * 60, 14 * 60))
        assertFalse(isWithinQuietHours(14 * 60, 12 * 60, 14 * 60))
        // Equal start/end never divides time: treat as always quiet.
        assertTrue(isWithinQuietHours(9 * 60, 8 * 60, 8 * 60))
    }

    @Test
    fun `delivery policy respects master switch permission quiet hours and silence`() {
        val normal = NotificationDeliveryPolicy.decide(prefs(), 9 * 60, hasSystemPermission = true)
        assertTrue(normal.postSystem)
        assertFalse(normal.silent)
        assertEquals(DeliveryStatus.DELIVERED, normal.status)

        val globalOff = NotificationDeliveryPolicy.decide(
            prefs(notifications = false), 9 * 60, hasSystemPermission = true
        )
        assertFalse(globalOff.postSystem)
        assertEquals(DeliveryStatus.IN_APP_ONLY, globalOff.status)

        val denied = NotificationDeliveryPolicy.decide(prefs(), 9 * 60, hasSystemPermission = false)
        assertFalse(denied.postSystem)
        assertEquals(DeliveryStatus.IN_APP_ONLY, denied.status)

        val quiet = NotificationDeliveryPolicy.decide(
            prefs(quietHours = true), 23 * 60, hasSystemPermission = true
        )
        assertFalse(quiet.postSystem)
        assertEquals(DeliveryStatus.QUIET_HOURS, quiet.status)

        val outsideQuiet = NotificationDeliveryPolicy.decide(
            prefs(quietHours = true), 9 * 60, hasSystemPermission = true
        )
        assertTrue(outsideQuiet.postSystem)
        assertEquals(DeliveryStatus.DELIVERED, outsideQuiet.status)

        val muted = NotificationDeliveryPolicy.decide(
            prefs(sound = false, vibration = false), 9 * 60, hasSystemPermission = true
        )
        assertTrue(muted.postSystem)
        assertTrue(muted.silent)
        assertEquals(DeliveryStatus.SILENCED, muted.status)
    }

    // --------------------------------------------------------- category gating

    @Test
    fun `class notifications can be disabled independently while exams still schedule`() {
        val examDay = saturday + 3
        val sec = section(examDate = ir.courseplanner.app.util.JalaliDate.fromEpochDay(examDay)!!.toString())
        val events = ReminderSchedule.reminderEvents(
            sections = listOf(sec),
            preferences = prefs(classOn = false),
            nowMillis = at(saturday, 6),
            tz = tehran,
            exams = listOf(examWith(day = examDay))
        )
        assertTrue(events.none { it.kind == ReminderKind.CLASS })
        assertTrue(events.any { it.kind == ReminderKind.EXAM })
    }

    @Test
    fun `exam notifications disabled removes both legacy and exam-center reminders`() {
        val examDay = saturday + 3
        val sec = section(examDate = ir.courseplanner.app.util.JalaliDate.fromEpochDay(examDay)!!.toString())
        val events = ReminderSchedule.reminderEvents(
            sections = listOf(sec),
            preferences = prefs(examOn = false),
            nowMillis = at(saturday, 6),
            tz = tehran,
            exams = listOf(examWith(day = examDay))
        )
        assertTrue(events.none { it.kind == ReminderKind.EXAM })
        assertTrue(events.any { it.kind == ReminderKind.CLASS })
    }

    @Test
    fun `cancelled class occurrence is skipped and rescheduled only for real sessions`() {
        val sec = section()
        val cancelledKey = "1:$saturday:10:00"
        val events = ReminderSchedule.reminderEvents(
            sections = listOf(sec),
            preferences = prefs(),
            nowMillis = at(saturday, 6),
            tz = tehran,
            cancelledSessionKeys = setOf(cancelledKey)
        )
        assertTrue(events.none { it.key == "class:1:10:$saturday" })
        // Next week's session is still real and scheduled.
        assertTrue(events.any { it.key == "class:1:10:${saturday + 7}" })
    }

    @Test
    fun `class reminder carries location when available and deep links to timetable`() {
        val events = ReminderSchedule.reminderEvents(
            sections = listOf(section()),
            preferences = prefs(),
            nowMillis = at(saturday, 6),
            tz = tehran
        )
        val event = events.first { it.key == "class:1:10:$saturday" }
        assertTrue(event.body.contains("اتاق ۲"))
        assertEquals(NotificationDeepLinks.SCHEDULE, event.deepLink)
        assertEquals(NotificationCategory.CLASS, event.category)
        assertEquals(1L, event.relatedCourseId)
    }

    // ------------------------------------------------------------- attendance

    @Test
    fun `unrecorded attendance reminder fires once per condition and respects toggle`() {
        val ov = overview(pending = listOf(attendanceSession("1:20000:10:00"), attendanceSession("2:20000:10:00", courseId = 2)))
        val events = ReminderSchedule.reminderEvents(
            sections = emptyList(),
            preferences = prefs(),
            nowMillis = at(saturday, 9),
            tz = tehran,
            attendanceOverview = ov
        )
        val event = events.single { it.kind == ReminderKind.ATTENDANCE }
        assertTrue(event.key.startsWith("attendance:unrecorded:"))
        assertTrue(event.body.contains("۲"))
        assertEquals(NotificationDeepLinks.ATTENDANCE, event.deepLink)
        assertEquals(NotificationCategory.ATTENDANCE, event.category)

        // Same condition already delivered -> no repeat.
        val again = ReminderSchedule.reminderEvents(
            sections = emptyList(),
            preferences = prefs(),
            nowMillis = at(saturday, 9),
            tz = tehran,
            attendanceOverview = ov,
            firedKeys = setOf(event.key)
        )
        assertTrue(again.none { it.kind == ReminderKind.ATTENDANCE })

        // Individual toggle off suppresses it even when pending sessions exist.
        val off = ReminderSchedule.reminderEvents(
            sections = emptyList(),
            preferences = prefs(missingOn = false),
            nowMillis = at(saturday, 9),
            tz = tehran,
            attendanceOverview = ov
        )
        assertTrue(off.none { it.kind == ReminderKind.ATTENDANCE })
    }

    @Test
    fun `absence limit warning requires a real configured policy and dedupes by condition`() {
        val noPolicy = overview(
            courses = listOf(courseSummary(limit = null, absenceCount = 5, state = AttendanceLimitState.NOT_CONFIGURED))
        )
        assertTrue(
            ReminderSchedule.reminderEvents(
                sections = emptyList(),
                preferences = prefs(),
                nowMillis = at(saturday, 9),
                tz = tehran,
                attendanceOverview = noPolicy
            ).none { it.kind == ReminderKind.ATTENDANCE }
        )

        val configured = overview(
            courses = listOf(courseSummary(limit = 3, absenceCount = 3, state = AttendanceLimitState.REACHED))
        )
        val event = ReminderSchedule.reminderEvents(
            sections = emptyList(),
            preferences = prefs(),
            nowMillis = at(saturday, 9),
            tz = tehran,
            attendanceOverview = configured
        ).single { it.kind == ReminderKind.ATTENDANCE }
        assertEquals("attendance:limit:1:REACHED:3", event.key)
        assertTrue(event.title.contains("شیمی"))
        assertEquals(NotificationDeepLinks.ATTENDANCE, event.deepLink)

        val repeated = ReminderSchedule.reminderEvents(
            sections = emptyList(),
            preferences = prefs(),
            nowMillis = at(saturday, 9),
            tz = tehran,
            attendanceOverview = configured,
            firedKeys = setOf(event.key)
        )
        assertTrue(repeated.none { it.kind == ReminderKind.ATTENDANCE })

        val toggleOff = ReminderSchedule.reminderEvents(
            sections = emptyList(),
            preferences = prefs(limitOn = false),
            nowMillis = at(saturday, 9),
            tz = tehran,
            attendanceOverview = configured
        )
        assertTrue(toggleOff.none { it.kind == ReminderKind.ATTENDANCE })
    }

    // --------------------------------------------------------------- semester

    @Test
    fun `semester milestones fire once at midpoint and near end and respect toggles`() {
        val course = Course(id = 1, code = "C1", name = "ریاضی")
        val exam = examWith(course = course, day = saturday + 10)
        // 10-week semester: 35 days elapsed = exactly 50%.
        val midpointPrefs = prefs(semesterStart = saturday - 35, weeks = 10)
        val midEvents = ReminderSchedule.reminderEvents(
            sections = emptyList(),
            preferences = midpointPrefs,
            nowMillis = at(saturday, 8),
            tz = tehran,
            exams = listOf(exam),
            activeCourses = listOf(course)
        )
        val midpoint = midEvents.single { it.kind == ReminderKind.SEMESTER }
        assertTrue(midpoint.key.startsWith("semester:milestone:1:"))
        assertEquals(NotificationDeepLinks.HOME, midpoint.deepLink)

        val suppressed = ReminderSchedule.reminderEvents(
            sections = emptyList(),
            preferences = midpointPrefs,
            nowMillis = at(saturday, 8),
            tz = tehran,
            exams = listOf(exam),
            activeCourses = listOf(course),
            firedKeys = setOf(midpoint.key)
        )
        assertTrue(suppressed.none { it.kind == ReminderKind.SEMESTER })

        // 90% of 70 days = 63 days elapsed.
        val nearEnd = prefs(semesterStart = saturday - 63, weeks = 10)
        val nearEvents = ReminderSchedule.reminderEvents(
            sections = emptyList(),
            preferences = nearEnd,
            nowMillis = at(saturday, 8),
            tz = tehran,
            exams = listOf(exam),
            activeCourses = listOf(course)
        )
        assertTrue(nearEvents.single { it.kind == ReminderKind.SEMESTER }.key.startsWith("semester:milestone:2:"))

        assertTrue(
            ReminderSchedule.reminderEvents(
                sections = emptyList(),
                preferences = midpointPrefs.copy(semesterNotificationsEnabled = false),
                nowMillis = at(saturday, 8),
                tz = tehran,
                exams = listOf(exam),
                activeCourses = listOf(course)
            ).none { it.kind == ReminderKind.SEMESTER }
        )
        assertTrue(
            ReminderSchedule.reminderEvents(
                sections = emptyList(),
                preferences = midpointPrefs.copy(semesterMilestoneReminderEnabled = false),
                nowMillis = at(saturday, 8),
                tz = tehran,
                exams = listOf(exam),
                activeCourses = listOf(course)
            ).none { it.kind == ReminderKind.SEMESTER }
        )
    }

    @Test
    fun `missing exam registration reminder is gated by semester missing exam toggle and deep links to add exam`() {
        val course = Course(id = 1, code = "C1", name = "ریاضی")
        val withoutExam = prefs(semesterStart = saturday - 49, weeks = 10) // 70%
        val events = ReminderSchedule.reminderEvents(
            sections = emptyList(),
            preferences = withoutExam,
            nowMillis = at(saturday, 8),
            tz = tehran,
            activeCourses = listOf(course)
        )
        val registration = events.single { it.kind == ReminderKind.REGISTRATION }
        assertEquals(NotificationDeepLinks.EXAM_ADD, registration.deepLink)
        assertEquals(NotificationCategory.SEMESTER, registration.category)

        val disabledBySemester = ReminderSchedule.reminderEvents(
            sections = emptyList(),
            preferences = withoutExam.copy(semesterMissingExamReminderEnabled = false),
            nowMillis = at(saturday, 8),
            tz = tehran,
            activeCourses = listOf(course)
        )
        assertTrue(disabledBySemester.none { it.kind == ReminderKind.REGISTRATION })

        // Adding an exam date for every active course stops the reminder.
        val covered = ReminderSchedule.reminderEvents(
            sections = emptyList(),
            preferences = withoutExam,
            nowMillis = at(saturday, 8),
            tz = tehran,
            exams = listOf(examWith(course = course, day = saturday + 10)),
            activeCourses = listOf(course)
        )
        assertTrue(covered.none { it.kind == ReminderKind.REGISTRATION })
    }

    // --------------------------------------------------------- deep-link helper

    @Test
    fun `deep links parse ids and default by kind`() {
        assertEquals(42L, NotificationDeepLinks.courseId(NotificationDeepLinks.course(42)))
        assertEquals(9L, NotificationDeepLinks.examId(NotificationDeepLinks.exam(9)))
        assertEquals(null, NotificationDeepLinks.courseId("schedule"))
        assertEquals(NotificationDeepLinks.SCHEDULE, NotificationDeepLinks.forKind(ReminderKind.CLASS))
        assertEquals(NotificationDeepLinks.EXAMS, NotificationDeepLinks.forKind(ReminderKind.EXAM))
        assertEquals(NotificationDeepLinks.EXAM_ADD, NotificationDeepLinks.forKind(ReminderKind.REGISTRATION))
        assertEquals(NotificationDeepLinks.ATTENDANCE, NotificationDeepLinks.forKind(ReminderKind.ATTENDANCE))
        assertEquals(NotificationDeepLinks.HOME, NotificationDeepLinks.forKind(ReminderKind.SEMESTER))
    }
}
