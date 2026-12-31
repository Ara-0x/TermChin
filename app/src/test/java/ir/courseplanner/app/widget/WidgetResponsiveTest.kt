package ir.courseplanner.app.widget

import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.content.Context
import android.os.Bundle
import android.view.View
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.ProgressBar
import android.widget.TextView
import androidx.test.core.app.ApplicationProvider
import ir.courseplanner.app.R
import ir.courseplanner.app.data.model.ClassSession
import ir.courseplanner.app.data.model.Course
import ir.courseplanner.app.data.model.CourseSection
import ir.courseplanner.app.data.model.Exam
import ir.courseplanner.app.data.model.ExamType
import ir.courseplanner.app.data.model.SectionWithDetails
import ir.courseplanner.app.data.model.WeekType
import ir.courseplanner.app.data.preferences.UserPreferences
import ir.courseplanner.app.engine.ExamWithCourse
import ir.courseplanner.app.notifications.NotificationDeepLinks
import ir.courseplanner.app.util.EpochTime
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import java.util.TimeZone

/**
 * Responsive native widget contract: next class, today timeline, next exam and
 * semester progress in all three sizes, including dynamic/empty states,
 * cancellation handling, deep links and refresh after data changes.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class WidgetResponsiveTest {

    private val context: Context = ApplicationProvider.getApplicationContext()
    private val tehran = TimeZone.getTimeZone("Asia/Tehran")
    private val saturday = 20_001L

    private fun at(day: Long, hour: Int, minute: Int = 0): Long =
        EpochTime.localDateTimeMillis(day, hour * 60 + minute, tehran)

    private fun apply(views: android.widget.RemoteViews): View =
        views.apply(context, FrameLayout(context))

    private fun section(
        id: Long,
        name: String,
        day: Int = 0,
        start: String = "10:00",
        end: String = "12:00",
        location: String = ""
    ): SectionWithDetails {
        val course = Course(id = id, code = "C$id", name = name)
        return SectionWithDetails(
            section = CourseSection(id = id, courseId = id, sectionCode = "01", isEnrolled = true),
            course = course,
            sessions = listOf(
                ClassSession(
                    id = id * 10,
                    sectionId = id,
                    dayOfWeek = day,
                    startTime = start,
                    endTime = end,
                    location = location,
                    weekType = WeekType.EVERY_WEEK
                )
            )
        )
    }

    private fun prefs(
        termActive: Boolean = true,
        start: Long? = saturday,
        weeks: Int = 16
    ) = UserPreferences(
        isTermActive = termActive,
        semesterStartEpochDay = start,
        semesterWeeks = weeks
    )

    private fun examWith(id: Long = 1, day: Long, name: String = "ریاضی", type: ExamType = ExamType.FINAL, time: String = "09:00", location: String = "سالن ۱") =
        ExamWithCourse(
            exam = Exam(
                id = id,
                courseId = id,
                examType = type,
                examDateEpochDay = day,
                examTime = time,
                location = location
            ),
            course = Course(id = id, code = "C$id", name = name)
        )

    // -------------------------------------------------------------- next class

    @Test
    fun `next class data covers ongoing upcoming following and daily preview`() {
        val sections = listOf(
            section(1, "شیمی", start = "10:00", end = "12:00", location = "کلاس ۱۰۱"),
            section(2, "فیزیک", start = "14:00", end = "15:30")
        )
        val upcoming = buildNextClassWidgetData(sections, prefs(), at(saturday, 8), tehran)
        assertTrue(upcoming.hasClass)
        assertEquals("کلاس بعدی", upcoming.headline)
        assertEquals("شیمی", upcoming.courseName)
        assertEquals("۱۰:۰۰", upcoming.startTime)
        assertEquals("۱۲:۰۰", upcoming.endTime)
        assertTrue(upcoming.remainingText.contains("۲ ساعت"))
        assertEquals("کلاس ۱۰۱", upcoming.location)
        assertEquals("فیزیک", upcoming.followingCourse)
        assertTrue(upcoming.followingTime.contains("۱۴:۰۰"))
        assertEquals(2, upcoming.dailyPreview.size)

        val ongoing = buildNextClassWidgetData(sections, prefs(), at(saturday, 11), tehran)
        assertTrue(ongoing.hasClass)
        assertTrue(ongoing.isOngoing)
        assertEquals("کلاس در حال برگزاری است", ongoing.headline)
        assertTrue(ongoing.remainingText.contains("مانده"))
        assertEquals("فیزیک", ongoing.followingCourse)
    }

    @Test
    fun `next class shows calm empty states for finished day no timetable and cancelled sessions`() {
        val onlyMorning = listOf(section(1, "شیمی", start = "08:00", end = "09:00"))
        val finished = buildNextClassWidgetData(onlyMorning, prefs(), at(saturday, 13), tehran)
        assertFalse(finished.hasClass)
        assertEquals("کلاس دیگری برای امروز نداری", finished.courseName)
        assertEquals("کلاس دیگری برای امروز نداری", finished.emptyState)

        val noTimetable = buildNextClassWidgetData(emptyList(), prefs(), at(saturday, 8), tehran)
        assertFalse(noTimetable.hasClass)
        assertEquals("برنامه هفتگی ثبت نشده است", noTimetable.courseName)

        val cancelled = buildNextClassWidgetData(
            sections = listOf(section(1, "شیمی", start = "10:00", end = "12:00")),
            preferences = prefs(),
            nowMillis = at(saturday, 9),
            tz = tehran,
            cancelledSessionKeys = setOf("1:$saturday:10:00")
        )
        assertFalse(cancelled.hasClass)
        assertEquals("کلاس دیگری برای امروز نداری", cancelled.courseName)
    }

    @Test
    fun `next class renders medium and large details including daily preview`() {
        val sections = listOf(
            section(1, "شیمی", start = "10:00", end = "12:00", location = "کلاس ۱۰۱"),
            section(2, "فیزیک", start = "14:00", end = "15:30")
        )
        val snapshot = buildNextClassWidgetData(sections, prefs(), at(saturday, 8), tehran)

        val medium = apply(ScheduleWidgetRenderer.nextClass(context, snapshot, WidgetSize.MEDIUM))
        assertEquals("شیمی", medium.findViewById<TextView>(R.id.widget_next_course).text.toString())
        assertTrue(medium.findViewById<TextView>(R.id.widget_next_remaining).text.contains("۲ ساعت"))
        assertTrue(medium.findViewById<TextView>(R.id.widget_next_following).text.contains("فیزیک"))
        assertEquals("کلاس ۱۰۱", medium.findViewById<TextView>(R.id.widget_next_location).text.toString())

        val large = apply(ScheduleWidgetRenderer.nextClass(context, snapshot, WidgetSize.LARGE))
        val list = large.findViewById<LinearLayout>(R.id.widget_next_daily_list)
        assertEquals(2, list.childCount)
        assertEquals("شیمی", large.findViewById<TextView>(R.id.widget_next_course).text.toString())
    }

    // ------------------------------------------------------------ today widget

    @Test
    fun `today timeline distinguishes completed current upcoming and excludes cancelled`() {
        val sections = listOf(
            section(1, "ریاضی", start = "08:00", end = "09:00"),
            section(2, "شیمی", start = "10:00", end = "12:00", location = "آزمایشگاه"),
            section(3, "فیزیک", start = "14:00", end = "15:00"),
            section(4, "لغوشده", start = "16:00", end = "17:00")
        )
        val snapshot = buildTodayClassesWidgetData(
            sections = sections,
            preferences = prefs(),
            nowMillis = at(saturday, 11),
            tz = tehran,
            cancelledSessionKeys = setOf("4:$saturday:16:00")
        )
        assertEquals(3, snapshot.rows.size)
        assertEquals(ClassTimelineStatus.COMPLETED, snapshot.rows[0].status)
        assertEquals("برگزار شد", snapshot.rows[0].statusLabel)
        assertEquals(ClassTimelineStatus.CURRENT, snapshot.rows[1].status)
        assertEquals("در حال برگزاری", snapshot.rows[1].statusLabel)
        assertEquals(ClassTimelineStatus.UPCOMING, snapshot.rows[2].status)
        assertTrue(snapshot.rows.none { it.courseName == "لغوشده" })
        assertTrue(snapshot.summaryLine.contains("در حال برگزاری"))
        assertTrue(snapshot.nextClassLine.contains("شیمی"))
        assertTrue(snapshot.subtitle.contains("شنبه"))
    }

    @Test
    fun `today widget small medium and large layouts are populated at their limits`() {
        val sections = (0 until 5).map { i ->
            section(
                id = (i + 1).toLong(),
                name = "درس ${i + 1}",
                start = "%02d:00".format(8 + i * 2),
                end = "%02d:30".format(8 + i * 2)
            )
        }
        val now = at(saturday, 8) // all upcoming
        val snapshot = buildTodayClassesWidgetData(sections, prefs(), now, tehran)

        val small = apply(ScheduleWidgetRenderer.todayClasses(context, snapshot, WidgetSize.SMALL))
        assertTrue(small.findViewById<TextView>(R.id.widget_today_small_next).text.isNotBlank())
        assertTrue(small.findViewById<TextView>(R.id.widget_today_small_summary).text.isNotBlank())

        val medium = apply(ScheduleWidgetRenderer.todayClasses(context, snapshot, WidgetSize.MEDIUM))
        assertEquals(3, medium.findViewById<LinearLayout>(R.id.widget_today_list).childCount)

        val large = apply(ScheduleWidgetRenderer.todayClasses(context, snapshot, WidgetSize.LARGE))
        assertEquals(5, large.findViewById<LinearLayout>(R.id.widget_today_list).childCount)

        val empty = buildTodayClassesWidgetData(emptyList(), prefs(), now, tehran)
        assertEquals("برنامه هفتگی ثبت نشده است", empty.emptyText)
        val emptyLarge = apply(ScheduleWidgetRenderer.todayClasses(context, empty, WidgetSize.LARGE))
        assertEquals(View.VISIBLE, emptyLarge.findViewById<View>(R.id.widget_today_empty).visibility)
        assertEquals(0, emptyLarge.findViewById<LinearLayout>(R.id.widget_today_list).childCount)
    }

    // ------------------------------------------------------------- next exam

    @Test
    fun `next exam countdown uses the nearest upcoming exam and honest empty states`() {
        val today = saturday
        val exams = listOf(
            examWith(id = 1, day = today + 5, name = "شیمی", type = ExamType.MIDTERM),
            examWith(id = 2, day = today + 2, name = "فیزیک", type = ExamType.FINAL),
            examWith(id = 3, day = today + 9, name = "ریاضی")
        )
        val snapshot = buildNextExamWidgetSnapshot(exams, today)
        assertTrue(snapshot.hasExam)
        assertEquals("فیزیک", snapshot.examName)
        assertEquals(2L, snapshot.daysRemaining)
        assertEquals("۲ روز مانده", snapshot.countdownText)
        assertTrue(snapshot.typeText.contains("پایان‌ترم"))
        assertEquals("سالن ۱", snapshot.locationText)
        assertTrue(snapshot.nextExamLine.contains("شیمی"))
        assertTrue(snapshot.upcomingPreview.any { it.contains("شیمی") })

        val todayExam = buildNextExamWidgetSnapshot(exams, today + 2)
        assertTrue(todayExam.hasExam)
        assertEquals("امروز", todayExam.countdownText)

        val none = buildNextExamWidgetSnapshot(emptyList(), today)
        assertFalse(none.hasExam)
        assertEquals("هنوز امتحانی ثبت نشده است", none.emptyText)

        val allPast = buildNextExamWidgetSnapshot(
            listOf(examWith(day = today - 1), examWith(id = 2, day = today - 5)),
            today
        )
        assertFalse(allPast.hasExam)
        assertEquals("امتحان آینده‌ای ثبت نشده است", allPast.emptyText)
    }

    @Test
    fun `next exam renders small medium and large plus empty layout`() {
        val today = saturday
        val snapshot = buildNextExamWidgetSnapshot(
            listOf(
                examWith(id = 1, day = today + 2, name = "فیزیک", type = ExamType.FINAL),
                examWith(id = 2, day = today + 6, name = "شیمی", type = ExamType.MIDTERM)
            ),
            today
        )
        val small = apply(ScheduleWidgetRenderer.nextExam(context, snapshot, WidgetSize.SMALL))
        assertEquals("فیزیک", small.findViewById<TextView>(R.id.widget_exam_name).text.toString())
        assertEquals("۲ روز مانده", small.findViewById<TextView>(R.id.widget_exam_countdown).text.toString())

        val medium = apply(ScheduleWidgetRenderer.nextExam(context, snapshot, WidgetSize.MEDIUM))
        assertTrue(medium.findViewById<TextView>(R.id.widget_exam_meta).text.contains("پایان‌ترم"))
        assertTrue(medium.findViewById<TextView>(R.id.widget_exam_next_line).text.contains("شیمی"))

        val large = apply(ScheduleWidgetRenderer.nextExam(context, snapshot, WidgetSize.LARGE))
        val list = large.findViewById<LinearLayout>(R.id.widget_exam_upcoming_list)
        assertEquals(2, list.childCount)

        val empty = buildNextExamWidgetSnapshot(emptyList(), today)
        val emptyMed = apply(ScheduleWidgetRenderer.nextExam(context, empty, WidgetSize.MEDIUM))
        assertEquals(
            "هنوز امتحانی ثبت نشده است",
            emptyMed.findViewById<TextView>(R.id.widget_exam_name).text.toString()
        )
        assertEquals(View.GONE, emptyMed.findViewById<View>(R.id.widget_exam_countdown).visibility)
    }

    // -------------------------------------------------------------- semester

    @Test
    fun `semester progress derives real percent remaining days and states`() {
        // 10-week semester, 21 days elapsed = 30%.
        val active = buildSemesterProgressWidgetSnapshot(
            prefs(start = saturday - 21, weeks = 10),
            todayEpochDay = saturday
        )
        assertTrue(active.isConfigured)
        assertFalse(active.isCompleted)
        assertEquals(30, active.percent)
        assertEquals("۳۰٪", active.percentText)
        assertEquals(49, active.remainingDays)
        assertEquals(4, active.currentWeek) // day 21 -> week 4
        assertTrue(active.currentWeekText.contains("هفتهٔ ۴ از ۱۰"))

        val notConfigured = buildSemesterProgressWidgetSnapshot(
            prefs(start = null),
            todayEpochDay = saturday
        )
        assertFalse(notConfigured.isConfigured)
        assertEquals("اطلاعات ترم تکمیل نشده است.", notConfigured.emptyText)

        val completed = buildSemesterProgressWidgetSnapshot(
            prefs(start = saturday - 71, weeks = 10),
            todayEpochDay = saturday
        )
        assertTrue(completed.isCompleted)
        assertEquals(100, completed.percent)
        assertEquals("۱۰۰٪", completed.percentText)
        assertTrue(completed.statusText.contains("تکمیل"))
    }

    @Test
    fun `semester widget renders small medium large and not-configured state`() {
        val snapshot = buildSemesterProgressWidgetSnapshot(
            prefs(start = saturday - 21, weeks = 10),
            todayEpochDay = saturday
        )
        val small = apply(ScheduleWidgetRenderer.semesterProgress(context, snapshot, WidgetSize.SMALL))
        assertEquals("۳۰٪", small.findViewById<TextView>(R.id.widget_semester_percent).text.toString())
        assertEquals(30, small.findViewById<ProgressBar>(R.id.widget_semester_progress).progress)

        val medium = apply(ScheduleWidgetRenderer.semesterProgress(context, snapshot, WidgetSize.MEDIUM))
        assertTrue(medium.findViewById<TextView>(R.id.widget_semester_week).text.contains("هفتهٔ"))
        assertTrue(medium.findViewById<TextView>(R.id.widget_semester_remaining).text.contains("۴۹"))

        val large = apply(ScheduleWidgetRenderer.semesterProgress(context, snapshot, WidgetSize.LARGE))
        assertTrue(large.findViewById<TextView>(R.id.widget_semester_dates).text.contains("شروع"))

        val empty = buildSemesterProgressWidgetSnapshot(prefs(start = null), saturday)
        val emptyMedium = apply(ScheduleWidgetRenderer.semesterProgress(context, empty, WidgetSize.MEDIUM))
        assertEquals(
            "اطلاعات ترم تکمیل نشده است.",
            emptyMedium.findViewById<TextView>(R.id.widget_semester_remaining).text.toString()
        )
        assertEquals(View.GONE, emptyMedium.findViewById<View>(R.id.widget_semester_progress).visibility)
    }

    // -------------------------------------------------- sizes, taps and refresh

    @Test
    fun `widget size buckets follow launcher dp options with sensible defaults`() {
        assertEquals(WidgetSize.SMALL, widgetSizeFromDp(110f, 60f))
        assertEquals(WidgetSize.MEDIUM, widgetSizeFromDp(180f, 100f))
        assertEquals(WidgetSize.LARGE, widgetSizeFromDp(280f, 180f))
        assertEquals(WidgetSize.MEDIUM, resolveWidgetSize(Bundle(), WidgetSize.MEDIUM))
        assertEquals(
            WidgetSize.LARGE,
            resolveWidgetSize(
                Bundle().apply {
                    putInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH, 280)
                    putInt(AppWidgetManager.OPTION_APPWIDGET_MIN_HEIGHT, 180)
                },
                WidgetSize.SMALL
            )
        )
    }

    @Test
    fun `widget tap pending intents carry specific deep links not generic home`() {
        val schedule = ScheduleWidgetRenderer.deepLinkIntent(
            context, 1, NotificationDeepLinks.SCHEDULE
        )
        assertEquals(
            NotificationDeepLinks.SCHEDULE,
            shadowOf(schedule).savedIntent.getStringExtra(NotificationDeepLinks.EXTRA_DEEP_LINK)
        )
        val exam = ScheduleWidgetRenderer.deepLinkIntent(context, 2, NotificationDeepLinks.exam(7))
        assertEquals(
            NotificationDeepLinks.exam(7),
            shadowOf(exam).savedIntent.getStringExtra(NotificationDeepLinks.EXTRA_DEEP_LINK)
        )
        val attendance = ScheduleWidgetRenderer.deepLinkIntent(context, 3, NotificationDeepLinks.ATTENDANCE)
        assertEquals(
            NotificationDeepLinks.ATTENDANCE,
            shadowOf(attendance).savedIntent.getStringExtra(NotificationDeepLinks.EXTRA_DEEP_LINK)
        )
    }

    @Test
    fun `updater refreshes every widget provider after data changes and honors widget sizes`() {
        val manager = AppWidgetManager.getInstance(context)
        val shadowManager = shadowOf(manager)
        val nextComponent = ComponentName(context, NextClassWidgetProvider::class.java)
        val todayComponent = ComponentName(context, TodayClassesWidgetProvider::class.java)
        val examComponent = ComponentName(context, NextExamWidgetProvider::class.java)
        val semesterComponent = ComponentName(context, SemesterProgressWidgetProvider::class.java)
        shadowManager.bindAppWidgetId(301, nextComponent)
        shadowManager.bindAppWidgetId(302, todayComponent)
        shadowManager.bindAppWidgetId(303, examComponent)
        shadowManager.bindAppWidgetId(304, semesterComponent)

        val sections = listOf(section(1, "شیمی", start = "10:00", end = "12:00"))
        val firstExams = listOf(examWith(id = 1, day = saturday + 3, name = "شیمی"))
        ScheduleWidgetUpdater.updateAllWith(
            context = context,
            sections = sections,
            preferences = prefs(start = saturday, weeks = 16),
            nowMillis = at(saturday, 8),
            tz = tehran,
            exams = firstExams
        )
        assertEquals(
            "شیمی",
            shadowManager.getViewFor(301).findViewById<TextView>(R.id.widget_next_course).text.toString()
        )
        assertNotNull(shadowManager.getViewFor(302))
        assertEquals(
            "شیمی",
            shadowManager.getViewFor(303).findViewById<TextView>(R.id.widget_exam_name).text.toString()
        )
        assertEquals(
            "۰٪",
            shadowManager.getViewFor(304).findViewById<TextView>(R.id.widget_semester_percent).text.toString()
        )

        // Course removed, exam moved, semester progressed: all widgets must refresh.
        val movedExams = listOf(examWith(id = 1, day = saturday + 8, name = "شیمی"))
        ScheduleWidgetUpdater.updateAllWith(
            context = context,
            sections = emptyList(),
            preferences = prefs(start = saturday - 35, weeks = 10),
            nowMillis = at(saturday, 8),
            tz = tehran,
            exams = movedExams
        )
        assertEquals(
            "برنامه هفتگی ثبت نشده است",
            shadowManager.getViewFor(301).findViewById<TextView>(R.id.widget_next_course).text.toString()
        )
        assertEquals(
            "۸ روز مانده",
            shadowManager.getViewFor(303).findViewById<TextView>(R.id.widget_exam_countdown).text.toString()
        )
        assertEquals(
            "۵۰٪",
            shadowManager.getViewFor(304).findViewById<TextView>(R.id.widget_semester_percent).text.toString()
        )
    }
}
