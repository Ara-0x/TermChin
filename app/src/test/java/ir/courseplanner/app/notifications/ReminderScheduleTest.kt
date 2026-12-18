package ir.courseplanner.app.notifications

import ir.courseplanner.app.data.model.ClassSession
import ir.courseplanner.app.data.model.Course
import ir.courseplanner.app.data.model.CourseSection
import ir.courseplanner.app.data.model.SectionWithDetails
import ir.courseplanner.app.data.model.WeekType
import ir.courseplanner.app.data.preferences.UserPreferences
import ir.courseplanner.app.util.EpochTime
import ir.courseplanner.app.util.JalaliDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.TimeZone

/**
 * Pure local reminder planning: lead-time offsets, two channels, night-before
 * exam reminder, parity filtering and disabled-switch behavior.
 */
class ReminderScheduleTest {

    private val tehran = TimeZone.getTimeZone("Asia/Tehran")

    // Epoch day 20001 is a Saturday (app weekday 0).
    private val saturday = 20001L

    private fun section(
        id: Long,
        name: String,
        day: Int = 0,
        start: String = "10:00",
        end: String = "12:00",
        weekType: WeekType = WeekType.EVERY_WEEK,
        examDate: String = "",
        examStart: String = "",
        examEnd: String = ""
    ): SectionWithDetails {
        val course = Course(id = id, code = "C$id", name = name)
        return SectionWithDetails(
            section = CourseSection(
                id = id,
                courseId = id,
                sectionCode = "01",
                examDate = examDate,
                examStartTime = examStart,
                examEndTime = examEnd,
                isEnrolled = true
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
                    weekType = weekType
                )
            )
        )
    }

    private fun prefs(
        enabled: Boolean = true,
        termActive: Boolean = true,
        leadMinutes: Int = 15,
        firstWeekIsOdd: Boolean = true
    ) = UserPreferences(
        isTermActive = termActive,
        semesterStartEpochDay = saturday,
        firstWeekIsOdd = firstWeekIsOdd,
        notificationsEnabled = enabled,
        reminderLeadMinutes = leadMinutes
    )

    private fun at(day: Long, hour: Int, minute: Int = 0): Long =
        EpochTime.localDateTimeMillis(day, hour * 60 + minute, tehran)

    @Test
    fun `class reminder fires lead minutes before odd week session and excludes even week`() {
        val odd = section(1, "شیمی", day = 0, weekType = WeekType.ODD_WEEKS)
        val even = section(2, "فیزیک", day = 0, start = "08:00", end = "09:00", weekType = WeekType.EVEN_WEEKS)
        val now = at(saturday, 6)

        val events = ReminderSchedule.reminderEvents(listOf(odd, even), prefs(leadMinutes = 10), now, tehran)

        val todaysClasses = events.filter { it.kind == ReminderKind.CLASS && it.key.endsWith(":$saturday") }
        assertEquals(1, todaysClasses.size)
        val event = todaysClasses.single()
        assertEquals("class:1:10:$saturday", event.key)
        assertTrue(events.none { it.key == "class:2:20:$saturday" })
        assertEquals(at(saturday, 9, 50), event.triggerAtMillis)
        assertTrue(event.title.contains("شیمی"))
        assertTrue(event.body.contains("۱۰ دقیقه"))
        assertTrue(event.body.contains("۱۰:۰۰ تا ۱۲:۰۰"))
        assertTrue(event.body.contains("اتاق ۲"))
        assertTrue(event.notificationId > 0)
    }

    @Test
    fun `lead time option shifts trigger and earlier past trigger is skipped`() {
        val sec = section(1, "شیمی", day = 0, start = "10:00", end = "12:00")

        val nowAt6 = at(saturday, 6)
        val events30 = ReminderSchedule.reminderEvents(listOf(sec), prefs(leadMinutes = 30), nowAt6, tehran)
        val class30 = events30.single { it.key == "class:1:10:$saturday" }
        assertEquals(at(saturday, 9, 30), class30.triggerAtMillis)
        assertTrue(class30.body.contains("۳۰ دقیقه"))

        // 09:55 is past 09:50 (10 min lead) for a 10:00 class: no future class event today.
        val nowAt955 = at(saturday, 9, 55)
        val classEvents = ReminderSchedule.reminderEvents(listOf(sec), prefs(leadMinutes = 10), nowAt955, tehran)
            .filter { it.kind == ReminderKind.CLASS }
        assertTrue(classEvents.none { it.key == "class:1:10:$saturday" })
    }

    @Test
    fun `exam produces night-before and day-of reminders on exam channel`() {
        val examDay = saturday + 2
        val examDate = JalaliDate.fromEpochDay(examDay)!!.toString()
        val sec = section(
            id = 5,
            name = "ریاضی",
            examDate = examDate,
            examStart = "09:00",
            examEnd = "11:00"
        )
        val now = at(saturday, 7)

        val events = ReminderSchedule.reminderEvents(listOf(sec), prefs(leadMinutes = 15), now, tehran)
        val examEvents = events.filter { it.kind == ReminderKind.EXAM }
        assertEquals(2, examEvents.size)

        val night = examEvents.single { it.key.startsWith("exam-night:") }
        assertEquals(EpochTime.localDateTimeMillis(examDay - 1, ReminderSchedule.NIGHT_BEFORE_EXAM_MINUTES, tehran), night.triggerAtMillis)
        assertTrue(night.title.contains("فردا"))
        assertTrue(night.body.contains("ریاضی"))
        assertTrue(night.body.contains("۰۹:۰۰ تا ۱۱:۰۰"))

        val dayOf = examEvents.single { it.key.startsWith("exam-day:") }
        assertEquals(at(examDay, 8, 45), dayOf.triggerAtMillis)
        assertTrue(dayOf.title.contains("ریاضی"))
        assertTrue(dayOf.body.contains("۱۵ دقیقه"))
        assertTrue(dayOf.body.contains("۰۹:۰۰ تا ۱۱:۰۰"))
    }

    @Test
    fun `night-before exam still fires when exact start time is unknown`() {
        val examDay = saturday + 3
        val examDate = JalaliDate.fromEpochDay(examDay)!!.toString()
        val sec = section(id = 6, name = "زیست", examDate = examDate)
        val now = at(saturday, 7)

        val examEvents = ReminderSchedule.reminderEvents(listOf(sec), prefs(), now, tehran)
            .filter { it.kind == ReminderKind.EXAM }

        assertEquals(1, examEvents.size)
        assertTrue(examEvents.single().key.startsWith("exam-night:"))
        assertEquals(
            EpochTime.localDateTimeMillis(examDay - 1, ReminderSchedule.NIGHT_BEFORE_EXAM_MINUTES, tehran),
            examEvents.single().triggerAtMillis
        )
    }

    @Test
    fun `disabled notifications or inactive term schedule nothing`() {
        val sec = section(
            id = 1,
            name = "شیمی",
            examDate = JalaliDate.fromEpochDay(saturday + 1)!!.toString(),
            examStart = "09:00"
        )
        val now = at(saturday, 6)

        assertTrue(ReminderSchedule.reminderEvents(listOf(sec), prefs(enabled = false), now, tehran).isEmpty())
        assertTrue(ReminderSchedule.reminderEvents(listOf(sec), prefs(termActive = false), now, tehran).isEmpty())
    }

    @Test
    fun `events are unique keys sorted by trigger time with stable ids`() {
        val sec1 = section(1, "شیمی", day = 0, start = "10:00", end = "12:00")
        val sec2 = section(2, "فیزیک", day = 0, start = "08:00", end = "09:00")
        val now = at(saturday, 6)

        val events = ReminderSchedule.reminderEvents(listOf(sec1, sec2), prefs(leadMinutes = 10), now, tehran)

        assertEquals(events.map { it.triggerAtMillis }.sorted(), events.map { it.triggerAtMillis })
        assertEquals(events.size, events.map { it.key }.toSet().size)
        assertEquals(events.size, events.map { it.notificationId }.toSet().size)
        val again = ReminderSchedule.reminderEvents(listOf(sec2, sec1), prefs(leadMinutes = 10), now, tehran)
        assertEquals(events.map { it.key }, again.map { it.key })
        assertEquals(events.map { it.notificationId }, again.map { it.notificationId })
    }
}
