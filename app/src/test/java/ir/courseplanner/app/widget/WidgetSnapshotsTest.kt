package ir.courseplanner.app.widget

import ir.courseplanner.app.data.model.ClassSession
import ir.courseplanner.app.data.model.Course
import ir.courseplanner.app.data.model.CourseSection
import ir.courseplanner.app.data.model.SectionWithDetails
import ir.courseplanner.app.data.model.WeekType
import ir.courseplanner.app.data.preferences.UserPreferences
import ir.courseplanner.app.util.EpochTime
import ir.courseplanner.app.util.JalaliDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.TimeZone

/**
 * Home-screen widget snapshots are pure functions of enrolled sections +
 * preferences + clock, sharing ScheduleEngine parity rules with the dashboard.
 */
class WidgetSnapshotsTest {

    private val tehran = TimeZone.getTimeZone("Asia/Tehran")

    // Epoch day 20001 is a Saturday (app weekday 0, Iranian academic week start).
    private val saturday = 20001L

    private fun section(
        id: Long,
        name: String,
        day: Int,
        start: String,
        end: String,
        location: String = "",
        weekType: WeekType = WeekType.EVERY_WEEK
    ): SectionWithDetails {
        val course = Course(id = id, code = "C$id", name = name)
        val sec = CourseSection(
            id = id,
            courseId = id,
            sectionCode = "01",
            isEnrolled = true
        )
        return SectionWithDetails(
            section = sec,
            course = course,
            sessions = listOf(
                ClassSession(
                    id = id * 10,
                    sectionId = id,
                    dayOfWeek = day,
                    startTime = start,
                    endTime = end,
                    location = location,
                    weekType = weekType
                )
            )
        )
    }

    private fun prefs(
        termActive: Boolean = true,
        firstWeekIsOdd: Boolean = true,
        start: Long? = saturday
    ) = UserPreferences(
        isTermActive = termActive,
        semesterStartEpochDay = start,
        firstWeekIsOdd = firstWeekIsOdd,
        notificationsEnabled = true
    )

    @Test
    fun `next class uses odd week parity and reports today time and location`() {
        val sections = listOf(
            section(1, "فیزیک", day = 0, start = "08:00", end = "09:00", weekType = WeekType.EVEN_WEEKS),
            section(2, "شیمی", day = 0, start = "10:00", end = "12:00", location = "کلاس ۱۰۱", weekType = WeekType.ODD_WEEKS)
        )
        val now = EpochTime.localDateTimeMillis(saturday, 7 * 60, tehran)

        val odd = buildNextClassWidgetSnapshot(sections, prefs(firstWeekIsOdd = true), now, tehran)
        assertTrue(odd.hasClass)
        assertEquals("کلاس بعدی", odd.headline)
        assertEquals("شیمی", odd.courseName)
        assertTrue(odd.timeAndDay.contains("امروز"))
        assertTrue(odd.timeAndDay.contains("۱۰:۰۰ تا ۱۲:۰۰"))
        assertEquals("کلاس ۱۰۱", odd.location)

        // Next week is even: only the even-week 08:00 session applies.
        val even = buildNextClassWidgetSnapshot(sections, prefs(firstWeekIsOdd = true, start = saturday - 7), now, tehran)
        assertTrue(even.hasClass)
        assertEquals("فیزیک", even.courseName)
        assertTrue(even.timeAndDay.contains("۰۸:۰۰ تا ۰۹:۰۰"))
    }

    @Test
    fun `next class that is running now is marked ongoing`() {
        val sections = listOf(section(1, "شیمی", day = 0, start = "10:00", end = "12:00"))
        val now = EpochTime.localDateTimeMillis(saturday, 11 * 60 + 15, tehran)

        val snapshot = buildNextClassWidgetSnapshot(sections, prefs(), now, tehran)

        assertTrue(snapshot.hasClass)
        assertEquals("در حال برگزاری", snapshot.headline)
        assertEquals("شیمی", snapshot.courseName)
    }

    @Test
    fun `inactive term shows honest empty snapshots`() {
        val sections = listOf(section(1, "شیمی", day = 0, start = "10:00", end = "12:00"))
        val now = EpochTime.localDateTimeMillis(saturday, 7 * 60, tehran)

        val next = buildNextClassWidgetSnapshot(sections, prefs(termActive = false), now, tehran)
        assertFalse(next.hasClass)
        assertEquals("ترم فعالی نیست", next.courseName)

        val today = buildTodayClassesWidgetSnapshot(sections, prefs(termActive = false), now, tehran)
        assertTrue(today.rows.isEmpty())
        assertEquals("ترم فعالی نیست", today.emptyText)
    }

    @Test
    fun `today list is parity-aware sorted and explains extra classes`() {
        val sessions = (0 until 9).map { i ->
            section(
                id = (i + 1).toLong(),
                name = "درس ${i + 1}",
                day = 0,
                start = "%02d:00".format(8 + i),
                end = "%02d:30".format(8 + i),
                weekType = WeekType.EVERY_WEEK
            )
        }
        val evenOnly = section(
            id = 99,
            name = "فقط زوج",
            day = 0,
            start = "07:00",
            end = "07:30",
            weekType = WeekType.EVEN_WEEKS
        )
        val now = EpochTime.localDateTimeMillis(saturday, 6 * 60, tehran)

        val snapshot = buildTodayClassesWidgetSnapshot(sessions + evenOnly, prefs(firstWeekIsOdd = true), now, tehran)

        // 9 weekly sessions, odd-week-only excludes the even-only one.
        assertEquals(MAX_TODAY_WIDGET_ROWS + 1, snapshot.rows.size)
        assertEquals("درس 1", snapshot.rows.first().courseName)
        assertTrue(snapshot.rows.last().courseName.contains("۱ کلاس دیگر"))
        assertEquals(null, snapshot.emptyText)
        val date = JalaliDate.fromEpochDay(saturday)!!
        assertTrue(snapshot.subtitle.contains(JalaliDate.monthNameFa(date.month)))
        assertTrue(snapshot.subtitle.contains(JalaliDate.toFaDigits(date.day)))
    }
}
