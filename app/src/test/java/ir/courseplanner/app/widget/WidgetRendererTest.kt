package ir.courseplanner.app.widget

import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.content.Context
import android.view.View
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView
import androidx.test.core.app.ApplicationProvider
import ir.courseplanner.app.R
import ir.courseplanner.app.data.model.ClassSession
import ir.courseplanner.app.data.model.Course
import ir.courseplanner.app.data.model.CourseSection
import ir.courseplanner.app.data.model.SectionWithDetails
import ir.courseplanner.app.data.model.WeekType
import ir.courseplanner.app.data.preferences.UserPreferences
import ir.courseplanner.app.util.EpochTime
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import java.util.TimeZone

/** RemoteViews inflation contract for both widget sizes and the updater plumbing. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class WidgetRendererTest {

    private val context: Context = ApplicationProvider.getApplicationContext()
    private val tehran = TimeZone.getTimeZone("Asia/Tehran")
    private val saturday = 20001L

    private fun apply(views: android.widget.RemoteViews): View {
        val parent = FrameLayout(context)
        return views.apply(context, parent)
    }

    @Test
    fun `next class widget binds course time location and hides empty optional rows`() {
        val full = NextClassWidgetSnapshot(
            headline = "کلاس بعدی",
            courseName = "شیمی",
            timeAndDay = "امروز • ۱۰:۰۰ تا ۱۲:۰۰",
            location = "کلاس ۱۰۱",
            hasClass = true
        )
        val root = apply(ScheduleWidgetRenderer.nextClass(context, full))
        assertEquals("کلاس بعدی", root.findViewById<TextView>(R.id.widget_next_headline).text.toString())
        assertEquals("شیمی", root.findViewById<TextView>(R.id.widget_next_course).text.toString())
        val time = root.findViewById<TextView>(R.id.widget_next_time)
        assertEquals(View.VISIBLE, time.visibility)
        assertEquals("امروز • ۱۰:۰۰ تا ۱۲:۰۰", time.text.toString())
        val location = root.findViewById<TextView>(R.id.widget_next_location)
        assertEquals(View.VISIBLE, location.visibility)
        assertEquals("کلاس ۱۰۱", location.text.toString())

        val sparse = NextClassWidgetSnapshot(
            headline = "کلاس بعدی",
            courseName = "کلاسی در برنامه نیست",
            timeAndDay = "",
            location = "",
            hasClass = false
        )
        val sparseRoot = apply(ScheduleWidgetRenderer.nextClass(context, sparse))
        assertEquals(View.GONE, sparseRoot.findViewById<View>(R.id.widget_next_time).visibility)
        assertEquals(View.GONE, sparseRoot.findViewById<View>(R.id.widget_next_location).visibility)
        assertEquals(
            "کلاسی در برنامه نیست",
            sparseRoot.findViewById<TextView>(R.id.widget_next_course).text.toString()
        )
    }

    @Test
    fun `today widget binds row children and shows empty state when list is empty`() {
        val snapshot = TodayClassesWidgetSnapshot(
            title = "برنامه امروز",
            subtitle = "شنبه • ۱ مهر",
            rows = listOf(
                TodayClassRow("شیمی", "۱۰:۰۰ تا ۱۲:۰۰", "کلاس ۱۰۱"),
                TodayClassRow("فیزیک", "۱۴:۰۰ تا ۱۵:۰۰", "")
            ),
            emptyText = null
        )
        val root = apply(ScheduleWidgetRenderer.todayClasses(context, snapshot))
        assertEquals("برنامه امروز", root.findViewById<TextView>(R.id.widget_today_title).text.toString())
        assertEquals("شنبه • ۱ مهر", root.findViewById<TextView>(R.id.widget_today_subtitle).text.toString())
        assertEquals(View.GONE, root.findViewById<View>(R.id.widget_today_empty).visibility)

        val list = root.findViewById<LinearLayout>(R.id.widget_today_list)
        assertEquals(2, list.childCount)
        val first = list.getChildAt(0)
        assertEquals("شیمی", first.findViewById<TextView>(R.id.widget_row_course).text.toString())
        assertEquals("۱۰:۰۰ تا ۱۲:۰۰", first.findViewById<TextView>(R.id.widget_row_time).text.toString())
        assertEquals("کلاس ۱۰۱", first.findViewById<TextView>(R.id.widget_row_location).text.toString())
        val second = list.getChildAt(1)
        assertEquals("فیزیک", second.findViewById<TextView>(R.id.widget_row_course).text.toString())
        assertEquals(View.GONE, second.findViewById<View>(R.id.widget_row_location).visibility)

        val empty = TodayClassesWidgetSnapshot(
            title = "برنامه امروز",
            subtitle = "شنبه • ۱ مهر",
            rows = emptyList(),
            emptyText = "امروز کلاسی ندارید"
        )
        val emptyRoot = apply(ScheduleWidgetRenderer.todayClasses(context, empty))
        val emptyView = emptyRoot.findViewById<TextView>(R.id.widget_today_empty)
        assertEquals(View.VISIBLE, emptyView.visibility)
        assertEquals("امروز کلاسی ندارید", emptyView.text.toString())
        assertEquals(0, emptyRoot.findViewById<LinearLayout>(R.id.widget_today_list).childCount)
    }

    @Test
    fun `updater pushes snapshots to every bound widget of each provider`() {
        val manager = AppWidgetManager.getInstance(context)
        val shadowManager = shadowOf(manager)
        val nextComponent = ComponentName(context, NextClassWidgetProvider::class.java)
        val todayComponent = ComponentName(context, TodayClassesWidgetProvider::class.java)
        shadowManager.bindAppWidgetId(101, nextComponent)
        shadowManager.bindAppWidgetId(102, nextComponent)
        shadowManager.bindAppWidgetId(201, todayComponent)
        assertEquals(listOf(101, 102), manager.getAppWidgetIds(nextComponent).sorted())

        val section = SectionWithDetails(
            section = CourseSection(id = 1, courseId = 1, sectionCode = "01", isEnrolled = true),
            course = Course(id = 1, code = "C1", name = "شیمی"),
            sessions = listOf(
                ClassSession(
                    id = 10,
                    sectionId = 1,
                    dayOfWeek = 0,
                    startTime = "10:00",
                    endTime = "12:00",
                    location = "کلاس ۱۰۱",
                    weekType = WeekType.EVERY_WEEK
                )
            )
        )
        val preferences = UserPreferences(
            isTermActive = true,
            semesterStartEpochDay = saturday,
            firstWeekIsOdd = true
        )
        val now = EpochTime.localDateTimeMillis(saturday, 7 * 60, tehran)

        ScheduleWidgetUpdater.updateAllWith(
            context = context,
            sections = listOf(section),
            preferences = preferences,
            nowMillis = now,
            tz = tehran
        )

        for (id in listOf(101, 102)) {
            val view = shadowManager.getViewFor(id)
            assertNotNull("bound widget $id should have a view", view)
            assertEquals("شیمی", view.findViewById<TextView>(R.id.widget_next_course).text.toString())
        }
        val todayView = shadowManager.getViewFor(201)
        assertNotNull("today widget should have a view", todayView)
        val list = todayView.findViewById<LinearLayout>(R.id.widget_today_list)
        assertEquals(1, list.childCount)
        assertEquals("شیمی", list.getChildAt(0).findViewById<TextView>(R.id.widget_row_course).text.toString())
    }
}
