package ir.courseplanner.app.notifications

import ir.courseplanner.app.data.model.Course
import ir.courseplanner.app.data.model.CourseSection
import ir.courseplanner.app.data.model.Exam
import ir.courseplanner.app.data.model.ExamType
import ir.courseplanner.app.data.model.SectionWithDetails
import ir.courseplanner.app.data.preferences.UserPreferences
import ir.courseplanner.app.engine.ExamWithCourse
import ir.courseplanner.app.util.EpochTime
import ir.courseplanner.app.util.JalaliDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.TimeZone

/**
 * Dedicated exam-center reminder planning (scenarios A–K): 7/3/1 day events,
 * late registration, changed dates, cancellation inputs and the smart
 * end-of-semester registration notification.
 */
class ExamReminderScheduleTest {

    private val tehran = TimeZone.getTimeZone("Asia/Tehran")
    private val today = 20_001L

    private fun prefs(
        notifications: Boolean = true,
        termActive: Boolean = true,
        semesterStart: Long? = today - 48,
        weeks: Int = 10,
        exam7: Boolean = true,
        exam3: Boolean = true,
        exam1: Boolean = true,
        registration: Boolean = true,
        firstDismissed: Boolean = false,
        followDismissed: Boolean = false,
        firstNotified: Boolean = false,
        followNotified: Boolean = false,
        reminderMinutes: Int = 12 * 60
    ) = UserPreferences(
        isTermActive = termActive,
        semesterStartEpochDay = semesterStart,
        semesterWeeks = weeks,
        notificationsEnabled = notifications,
        examReminder7DaysEnabled = exam7,
        examReminder3DaysEnabled = exam3,
        examReminder1DayEnabled = exam1,
        examReminderTimeMinutes = reminderMinutes,
        examRegistrationReminderEnabled = registration,
        examRegistrationFirstDismissed = firstDismissed,
        examRegistrationFollowUpDismissed = followDismissed,
        examRegistrationFirstNotified = firstNotified,
        examRegistrationFollowUpNotified = followNotified
    )

    private fun at(day: Long, hour: Int, minute: Int = 0): Long =
        EpochTime.localDateTimeMillis(day, hour * 60 + minute, tehran)

    private fun course(id: Long = 1, name: String = "ریاضی", archived: Boolean = false) =
        Course(id = id, code = "C$id", name = name, isArchived = archived)

    private fun examWith(
        course: Course = course(),
        id: Long = 1,
        type: ExamType = ExamType.FINAL,
        day: Long = today + 10,
        time: String = "",
        remind7: Boolean = true,
        remind3: Boolean = true,
        remind1: Boolean = true
    ) = ExamWithCourse(
        exam = Exam(
            id = id,
            courseId = course.id,
            examType = type,
            examDateEpochDay = day,
            examTime = time,
            remind7Days = remind7,
            remind3Days = remind3,
            remind1Day = remind1
        ),
        course = course
    )

    private fun examEvents(
        exams: List<ExamWithCourse>,
        preferences: UserPreferences,
        now: Long,
        activeCourses: List<Course> = emptyList(),
        sections: List<SectionWithDetails> = emptyList()
    ) = ReminderSchedule.reminderEvents(
        sections = sections,
        preferences = preferences,
        nowMillis = now,
        tz = tehran,
        exams = exams,
        activeCourses = activeCourses
    ).filter { it.kind == ReminderKind.EXAM }

    // -------------------------------------------------------- A / B: 7, 3, 1

    @Test
    fun `future exam schedules all three reminders at noon with exact copy`() {
        val exam = examWith(day = today + 10)
        val now = at(today, 8)

        val events = examEvents(listOf(exam), prefs(), now)
        assertEquals(3, events.size)

        val byKey = events.associateBy { it.key }
        val seven = byKey.getValue("exam-reminder:1:7:${today + 10}")
        val three = byKey.getValue("exam-reminder:1:3:${today + 10}")
        val one = byKey.getValue("exam-reminder:1:1:${today + 10}")

        assertEquals(at(today + 3, 12), seven.triggerAtMillis)
        assertEquals(at(today + 7, 12), three.triggerAtMillis)
        assertEquals(at(today + 9, 12), one.triggerAtMillis)
        assertEquals("۷ روز تا امتحان ریاضی باقی مانده است.", seven.body)
        assertEquals("فقط ۳ روز تا امتحان ریاضی فرصت داری.", three.body)
        assertEquals("یادآوری: امتحان ریاضی فرداست.", one.body)
        assertTrue(events.all { it.title == "یادآوری امتحان" })
        assertEquals(events.size, events.map { it.notificationId }.toSet().size)
    }

    @Test
    fun `disabled global or per-exam reminder intervals are not scheduled`() {
        val exam = examWith(day = today + 10)
        val now = at(today, 8)

        assertEquals(
            setOf("exam-reminder:1:7:${today + 10}", "exam-reminder:1:1:${today + 10}"),
            examEvents(listOf(exam), prefs(exam3 = false), now).map { it.key }.toSet()
        )

        val examWithoutSeven = examWith(day = today + 10, remind7 = false)
        assertEquals(
            setOf("exam-reminder:1:3:${today + 10}", "exam-reminder:1:1:${today + 10}"),
            examEvents(listOf(examWithoutSeven), prefs(), now).map { it.key }.toSet()
        )

        val examAllOff = examWith(day = today + 10, remind7 = false, remind3 = false, remind1 = false)
        assertTrue(examEvents(listOf(examAllOff), prefs(), now).isEmpty())
        assertTrue(examEvents(listOf(exam), prefs(notifications = false), now).isEmpty())
    }

    // ------------------------------------------------- C: late registration

    @Test
    fun `late registration skips expired intervals and schedules only future ones`() {
        // Two days before the exam at 08:00: 7- and 3-day moments are past,
        // only the 1-day reminder (tomorrow noon) remains.
        val exam = examWith(day = today + 2)
        val now = at(today, 8)

        val events = examEvents(listOf(exam), prefs(), now)
        assertEquals(
            listOf("exam-reminder:1:1:${today + 2}"),
            events.map { it.key }
        )
        assertEquals(at(today + 1, 12), events.single().triggerAtMillis)
    }

    @Test
    fun `late registration after the remaining interval time schedules nothing for that interval`() {
        // Exam is today at noon; even a 1-day interval would fall in the past
        // and the exam day itself is never scheduled.
        val exam = examWith(day = today)
        val now = at(today, 13)

        assertTrue(examEvents(listOf(exam), prefs(), now).isEmpty())

        // Two days out at 13:00 skips the expired 7/3-day intervals but the
        // 1-day reminder (tomorrow noon) is still ahead.
        val twoDaysOut = examWith(day = today + 2)
        assertEquals(
            listOf("exam-reminder:1:1:${today + 2}"),
            examEvents(listOf(twoDaysOut), prefs(), now).map { it.key }
        )
    }

    @Test
    fun `same-day registration can still schedule the noon reminder when it is ahead`() {
        val exam = examWith(day = today + 7)
        val morning = examEvents(listOf(exam), prefs(), at(today, 8))
        assertTrue(morning.any { it.key == "exam-reminder:1:7:${today + 7}" })
        // After noon today the 7-day target moment has passed, but the later
        // 3-day and 1-day reminders are still scheduled.
        val afternoon = examEvents(listOf(exam), prefs(), at(today, 13))
        assertEquals(
            setOf("exam-reminder:1:3:${today + 7}", "exam-reminder:1:1:${today + 7}"),
            afternoon.map { it.key }.toSet()
        )
    }

    @Test
    fun `exam today or in the past never schedules a reminder after it started`() {
        val todayExam = examWith(day = today)
        val pastExam = examWith(id = 2, day = today - 1)
        val now = at(today, 8)

        assertTrue(examEvents(listOf(todayExam), prefs(), now).isEmpty())
        assertTrue(examEvents(listOf(pastExam), prefs(), now).isEmpty())
    }

    // --------------------------------------------------- D: date change & dedupe

    @Test
    fun `changing exam date produces new keys and triggers and never duplicates`() {
        val original = examWith(day = today + 10)
        val moved = original.copy(exam = original.exam.copy(examDateEpochDay = today + 20))
        val now = at(today, 8)

        val before = examEvents(listOf(original), prefs(), now)
        val after = examEvents(listOf(moved), prefs(), now)
        assertTrue(before.all { it.key.endsWith(":${today + 10}") })
        assertTrue(after.all { it.key.endsWith(":${today + 20}") })
        assertEquals(at(today + 13, 12), after.single { it.key.contains(":7:") }.triggerAtMillis)
        assertTrue(before.map { it.key }.intersect(after.map { it.key }.toSet()).isEmpty())

        // Deduplicating the same exam row listed twice still yields one event per interval.
        val duplicated = examEvents(listOf(original, original), prefs(), now)
        assertEquals(3, duplicated.size)
        assertEquals(3, duplicated.map { it.key }.toSet().size)
        assertEquals(3, duplicated.map { it.notificationId }.toSet().size)
    }

    @Test
    fun `dedicated exam suppresses legacy section exam reminders for the same course and date`() {
        val examDay = today + 2
        val examDate = JalaliDate.fromEpochDay(examDay)!!.let {
            "${it.year}/${it.month}/${it.day}"
        }
        val exam = examWith(id = 5, day = examDay)
        val section = SectionWithDetails(
            section = CourseSection(
                id = 9,
                courseId = 1,
                sectionCode = "01",
                examDate = examDate,
                examStartTime = "09:00",
                examEndTime = "11:00",
                isEnrolled = true
            ),
            course = exam.course,
            sessions = emptyList()
        )
        val now = at(today, 7)

        val events = ReminderSchedule.reminderEvents(
            sections = listOf(section),
            preferences = prefs(semesterStart = today),
            nowMillis = now,
            tz = tehran,
            exams = listOf(exam),
            activeCourses = listOf(exam.course)
        )
        val examKinds = events.filter { it.kind == ReminderKind.EXAM }
        assertEquals(
            listOf("exam-reminder:5:1:$examDay"),
            examKinds.map { it.key }
        )
        assertFalse(events.any { it.key.startsWith("exam-night:") || it.key.startsWith("exam-day:") })
    }

    // ------------------------------------------- E: registration reminder logic

    @Test
    fun `registration notification fires at 70 percent for missing active courses only`() {
        // Semester starts 48 days ago with 10 weeks (70 days) => ~68.5% -> 68%.
        val at68 = prefs(semesterStart = today - 48, weeks = 10)
        val exam = examWith(course = course(1, "ریاضی"), day = today + 10)
        val active = listOf(course(1, "ریاضی"), course(2, "شیمی"))

        assertTrue(
            ReminderSchedule.reminderEvents(
                sections = emptyList(),
                preferences = at68,
                nowMillis = at(today, 8),
                tz = tehran,
                exams = listOf(exam),
                activeCourses = active
            ).none { it.kind == ReminderKind.REGISTRATION }
        )

        // 49 of 70 days = exactly 70%.
        val at70 = prefs(semesterStart = today - 49, weeks = 10)
        val events = ReminderSchedule.reminderEvents(
            sections = emptyList(),
            preferences = at70,
            nowMillis = at(today, 8),
            tz = tehran,
            exams = listOf(exam),
            activeCourses = active
        )
        val registration = events.single { it.kind == ReminderKind.REGISTRATION }
        assertEquals("exam-registration:1:70", registration.key)
        assertEquals(ReminderSchedule.REGISTRATION_REMINDER_TITLE, registration.title)
        assertEquals(
            "به روزهای پایانی ترم نزدیک می‌شویم! تاریخ امتحاناتت را ثبت کن تا یادآوری‌ها را به‌موقع دریافت کنی.",
            registration.body
        )
        assertEquals(registration, events.first { it.triggerAtMillis == registration.triggerAtMillis })
        assertEquals(at(today, 12), registration.triggerAtMillis)
    }

    @Test
    fun `registration notification is skipped when all courses have exams or after dismissals`() {
        val active = listOf(course(1), course(2))
        val exams = listOf(examWith(course = active[0], id = 1), examWith(course = active[1], id = 2))
        val at70 = prefs(semesterStart = today - 49, weeks = 10)
        val now = at(today, 8)

        assertTrue(
            ReminderSchedule.reminderEvents(
                sections = emptyList(),
                preferences = at70,
                nowMillis = now,
                tz = tehran,
                exams = exams,
                activeCourses = active
            ).none { it.kind == ReminderKind.REGISTRATION }
        )

        // Only course 2 is missing an exam; stage 1 already notified => no repeat.
        val partial = listOf(examWith(course = active[0], id = 1))
        assertTrue(
            ReminderSchedule.reminderEvents(
                sections = emptyList(),
                preferences = at70.copy(examRegistrationFirstNotified = true),
                nowMillis = now,
                tz = tehran,
                exams = partial,
                activeCourses = active
            ).none { it.kind == ReminderKind.REGISTRATION }
        )

        // Dismissing first banner at >= 80% allows the single follow-up.
        val at80 = prefs(
            semesterStart = today - 56,
            weeks = 10,
            firstDismissed = true
        )
        val follow = ReminderSchedule.reminderEvents(
            sections = emptyList(),
            preferences = at80,
            nowMillis = now,
            tz = tehran,
            exams = partial,
            activeCourses = active
        ).single { it.kind == ReminderKind.REGISTRATION }
        assertEquals("exam-registration:2:80", follow.key)

        // Follow-up already notified => nothing more.
        assertTrue(
            ReminderSchedule.reminderEvents(
                sections = emptyList(),
                preferences = at80.copy(examRegistrationFollowUpNotified = true),
                nowMillis = now,
                tz = tehran,
                exams = partial,
                activeCourses = active
            ).none { it.kind == ReminderKind.REGISTRATION }
        )
    }

    @Test
    fun `registration notification is suppressed when semester dates missing or notifications disabled`() {
        val active = listOf(course(1), course(2))
        val exam = examWith(course = active[0], id = 1)

        assertTrue(
            ReminderSchedule.reminderEvents(
                sections = emptyList(),
                preferences = prefs(semesterStart = null),
                nowMillis = at(today, 8),
                tz = tehran,
                exams = listOf(exam),
                activeCourses = active
            ).none { it.kind == ReminderKind.REGISTRATION }
        )
        assertTrue(
            ReminderSchedule.reminderEvents(
                sections = emptyList(),
                preferences = prefs(semesterStart = today - 49, notifications = false),
                nowMillis = at(today, 8),
                tz = tehran,
                exams = listOf(exam),
                activeCourses = active
            ).isEmpty()
        )
        assertTrue(
            ReminderSchedule.reminderEvents(
                sections = emptyList(),
                preferences = prefs(semesterStart = today - 49, registration = false),
                nowMillis = at(today, 8),
                tz = tehran,
                exams = listOf(exam),
                activeCourses = active
            ).none { it.kind == ReminderKind.REGISTRATION }
        )
    }
}
