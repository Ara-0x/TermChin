package ir.courseplanner.app.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.unit.LayoutDirection
import com.github.takahirom.roborazzi.RobolectricDeviceQualifiers
import com.github.takahirom.roborazzi.captureRoboImage
import ir.courseplanner.app.data.model.AttendancePolicyEntity
import ir.courseplanner.app.data.model.AttendanceRecord
import ir.courseplanner.app.data.model.AttendanceSessionOverride
import ir.courseplanner.app.data.model.AttendanceStats
import ir.courseplanner.app.data.model.AttendanceStatus
import ir.courseplanner.app.data.model.ClassSession
import ir.courseplanner.app.data.model.Course
import ir.courseplanner.app.data.model.CourseSection
import ir.courseplanner.app.data.model.SectionWithDetails
import ir.courseplanner.app.data.preferences.AppColorTheme
import ir.courseplanner.app.data.preferences.UserPreferences
import ir.courseplanner.app.engine.AttendanceEngine
import ir.courseplanner.app.ui.components.AttendanceSummaryCard
import ir.courseplanner.app.ui.presentation.attendance.AttendanceUiState
import ir.courseplanner.app.ui.theme.MyApplicationTheme
import ir.courseplanner.app.util.JalaliDate
import androidx.compose.ui.unit.dp
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * Deterministic visual baselines for the hybrid attendance UI.
 *
 * The clock and semester start are pinned (Mehr 1, 1404 / week 7), so
 * re-recording never drifts with the wall clock. Covers the dashboard in both
 * themes, the course detail with its Jalali calendar, the simulator and the
 * expanded analytics section.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = RobolectricDeviceQualifiers.Pixel8, sdk = [34])
class AttendanceDesignScreenshotTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    private val startDay = JalaliDate.toEpochDay(1404, 7, 1)!! // Mehr 1, 1404
    private val today = startDay + 42L // week 7
    private val nowMinutes = 11 * 60
    private val day0 = JalaliDate.appDayIndexOfEpochDay(startDay)
    private val stamp = 1_760_000_000_000L

    private fun section(
        courseId: Long,
        sectionId: Long,
        code: String,
        name: String,
        instructor: String,
        dayOffset: Int,
        sessions: List<Triple<String, String, Int>>,
    ): SectionWithDetails = SectionWithDetails(
        section = CourseSection(
            id = sectionId,
            courseId = courseId,
            sectionCode = "01",
            instructor = instructor,
            isEnrolled = true
        ),
        course = Course(id = courseId, code = code, name = name, credits = 3),
        sessions = sessions.mapIndexed { index, (start, end, extraDay) ->
            ClassSession(
                id = sectionId * 100 + index,
                sectionId = sectionId,
                dayOfWeek = (day0 + dayOffset + extraDay) % 7,
                startTime = start,
                endTime = end
            )
        }
    )

    private fun record(
        id: Long,
        sectionId: Long,
        day: Long,
        startTime: String,
        endTime: String,
        status: AttendanceStatus,
        note: String = "",
        edited: Boolean = false
    ): AttendanceRecord = AttendanceRecord(
        id = id,
        sectionId = sectionId,
        dateEpochDay = day,
        startTime = startTime,
        endTime = endTime,
        status = status,
        note = note,
        createdAt = stamp + id * 1_000L,
        updatedAt = stamp + id * 1_000L + if (edited) 86_400_000L else 0L,
    )

    private fun state(): AttendanceUiState {
        val math = section(
            courseId = 1L,
            sectionId = 11L,
            code = "10103",
            name = "ریاضی عمومی ۱",
            instructor = "دکتر رضایی",
            dayOffset = 0,
            sessions = listOf(Triple("08:00", "09:30", 0), Triple("10:00", "11:30", 2)),
        )
        val programming = section(
            courseId = 2L,
            sectionId = 21L,
            code = "10201",
            name = "برنامه‌سازی پیشرفته",
            instructor = "دکتر احمدی",
            dayOffset = 1,
            sessions = listOf(Triple("13:30", "15:00", 0)),
        )
        val circuits = section(
            courseId = 3L,
            sectionId = 31L,
            code = "10404",
            name = "مدارهای الکتریکی",
            instructor = "دکتر نوری",
            dayOffset = 3,
            sessions = listOf(Triple("15:30", "17:00", 0)),
        )

        val records = mutableListOf<AttendanceRecord>()
        var id = 1L
        // Math: weeks 1–5 recorded, week 6 unrecorded, week 7 (today) unrecorded.
        listOf(
            Triple(0L, AttendanceStatus.PRESENT, ""),
            Triple(2L, AttendanceStatus.PRESENT, ""),
            Triple(7L, AttendanceStatus.PRESENT, ""),
            Triple(9L, AttendanceStatus.LATE, "ترافیک"),
            Triple(14L, AttendanceStatus.ABSENT, "بیمار بودم"),
            Triple(16L, AttendanceStatus.EXCUSED, "گواهی پزشکی"),
            Triple(21L, AttendanceStatus.PRESENT, ""),
            Triple(23L, AttendanceStatus.PRESENT, ""),
            Triple(28L, AttendanceStatus.PRESENT, ""),
            Triple(30L, AttendanceStatus.PRESENT, ""),
        ).forEachIndexed { index, (offset, status, note) ->
            val isSecond = index % 2 == 1
            records += record(
                id = id++,
                sectionId = 11L,
                day = startDay + offset,
                startTime = if (isSecond) "10:00" else "08:00",
                endTime = if (isSecond) "11:30" else "09:30",
                status = status,
                note = note,
                edited = status == AttendanceStatus.LATE,
            )
        }
        // Programming: limit 3 reached.
        listOf(
            1L to AttendanceStatus.PRESENT,
            8L to AttendanceStatus.ABSENT,
            15L to AttendanceStatus.ABSENT,
            22L to AttendanceStatus.ABSENT,
            29L to AttendanceStatus.LATE,
        ).forEach { (offset, status) ->
            records += record(
                id = id++,
                sectionId = 21L,
                day = startDay + offset,
                startTime = "13:30",
                endTime = "15:00",
                status = status,
            )
        }
        // Circuits: per-course override limit 4, healthy.
        listOf(
            3L to AttendanceStatus.PRESENT,
            10L to AttendanceStatus.PRESENT,
            17L to AttendanceStatus.PRESENT,
            24L to AttendanceStatus.ABSENT,
            31L to AttendanceStatus.PRESENT,
        ).forEach { (offset, status) ->
            records += record(
                id = id++,
                sectionId = 31L,
                day = startDay + offset,
                startTime = "15:30",
                endTime = "17:00",
                status = status,
            )
        }

        val cancelledMath = AttendanceSessionOverride(
            sectionId = 11L,
            dateEpochDay = startDay + 37L,
            startTime = "10:00",
            endTime = "11:30",
            isCancelled = true,
            note = "تعطیل رسمی",
            updatedAt = stamp,
        )

        return AttendanceUiState(
            enrolledSections = listOf(math, programming, circuits),
            attendanceRecords = records,
            sessionOverrides = listOf(cancelledMath),
            policyOverrides = listOf(
                AttendancePolicyEntity(courseId = 2L, absenceLimit = 3, updatedAt = stamp),
                AttendancePolicyEntity(courseId = 3L, absenceLimit = 4, updatedAt = stamp),
            ),
            preferences = UserPreferences(
                semesterStartEpochDay = startDay,
                absenceLimit = 3,
                notificationsEnabled = true,
            ),
            todayEpochDay = today,
            nowMinutes = nowMinutes,
            hasLoaded = true,
        )
    }

    private fun render(dark: Boolean, content: @androidx.compose.runtime.Composable () -> Unit) {
        composeTestRule.setContent {
            CompositionLocalProvider(
                LocalInspectionMode provides true,
                LocalLayoutDirection provides LayoutDirection.Rtl
            ) {
                MyApplicationTheme(darkTheme = dark, colorTheme = AppColorTheme.INDIGO) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(MaterialTheme.colorScheme.background)
                    ) {
                        content()
                    }
                }
            }
        }
        composeTestRule.waitForIdle()
    }

    private fun capture(name: String) {
        composeTestRule.onRoot().captureRoboImage("src/test/screenshots/$name.png")
    }

    @Test
    fun dashboard_light() {
        render(dark = false) { AttendanceContent(state = state(), onEvent = {}) }
        capture("design_attendance_dashboard_light")
    }

    @Test
    fun dashboard_dark() {
        render(dark = true) { AttendanceContent(state = state(), onEvent = {}) }
        capture("design_attendance_dashboard_dark")
    }

    @Test
    fun course_detail_light() {
        render(dark = false) { AttendanceContent(state = state(), onEvent = {}) }
        composeTestRule.onNodeWithTag("attendance_screen")
            .performScrollToNode(hasTestTag("attendance_course_1"))
        composeTestRule.onNodeWithTag("attendance_course_1").performClick()
        composeTestRule.waitForIdle()
        capture("design_attendance_detail_light")
    }

    @Test
    fun course_detail_dark() {
        render(dark = true) { AttendanceContent(state = state(), onEvent = {}) }
        composeTestRule.onNodeWithTag("attendance_screen")
            .performScrollToNode(hasTestTag("attendance_course_1"))
        composeTestRule.onNodeWithTag("attendance_course_1").performClick()
        composeTestRule.waitForIdle()
        capture("design_attendance_detail_dark")
    }

    @Test
    fun simulator_light() {
        render(dark = false) { AttendanceContent(state = state(), onEvent = {}) }
        composeTestRule.onNodeWithTag("attendance_screen")
            .performScrollToNode(hasTestTag("attendance_simulator_card"))
        composeTestRule.waitForIdle()
        capture("design_attendance_simulator_light")
    }

    private fun captureHomeSummary(name: String, dark: Boolean) {
        val state = state()
        val overview = AttendanceEngine.buildOverview(
            sections = state.enrolledSections,
            records = state.attendanceRecords,
            overrides = state.sessionOverrides,
            policyEntities = state.policyOverrides,
            preferences = state.preferences,
            todayEpochDay = state.todayEpochDay,
            nowMinutes = state.nowMinutes,
        )
        render(dark = dark) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .background(MaterialTheme.colorScheme.background)
                    .padding(16.dp)
            ) {
                AttendanceSummaryCard(
                    enrolledSections = state.enrolledSections,
                    statsByCourse = state.attendanceRecords
                        .groupBy { record ->
                            state.enrolledSections.first { it.section.id == record.sectionId }.course.id
                        }
                        .mapValues { (_, records) -> AttendanceStats.from(records) },
                    absenceLimit = state.preferences.absenceLimit,
                    onOpenAttendance = {},
                    modifier = Modifier.fillMaxWidth(),
                    attendanceOverview = overview,
                )
            }
        }
        capture(name)
    }

    @Test
    fun home_summary_light() = captureHomeSummary("design_attendance_home_summary_light", dark = false)

    @Test
    fun home_summary_dark() = captureHomeSummary("design_attendance_home_summary_dark", dark = true)

    @Test
    fun analytics_light() {
        render(dark = false) { AttendanceContent(state = state(), onEvent = {}) }
        composeTestRule.onNodeWithTag("attendance_screen")
            .performScrollToNode(hasTestTag("attendance_analytics_card"))
        composeTestRule.onNodeWithTag("attendance_analytics_toggle").performClick()
        composeTestRule.waitForIdle()
        capture("design_attendance_analytics_light")
    }
}
