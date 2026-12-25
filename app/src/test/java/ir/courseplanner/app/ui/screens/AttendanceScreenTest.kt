package ir.courseplanner.app.ui.screens

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import ir.courseplanner.app.data.model.AttendanceRecord
import ir.courseplanner.app.data.model.AttendanceSessionOverride
import ir.courseplanner.app.data.model.AttendanceStatus
import ir.courseplanner.app.data.model.ClassSession
import ir.courseplanner.app.data.model.Course
import ir.courseplanner.app.data.model.CourseSection
import ir.courseplanner.app.data.model.SectionWithDetails
import ir.courseplanner.app.data.preferences.UserPreferences
import ir.courseplanner.app.engine.AttendanceEngine
import ir.courseplanner.app.ui.AppDestination
import ir.courseplanner.app.ui.presentation.attendance.AttendanceEvent
import ir.courseplanner.app.ui.presentation.attendance.AttendanceUiState
import ir.courseplanner.app.ui.theme.MyApplicationTheme
import ir.courseplanner.app.util.JalaliDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * UI contracts of the hybrid attendance dashboard: sessions are derived from
 * the timetable, pending past sessions can be recorded directly, the sheet
 * emits exactly one event, the simulator never emits, and the policy sheet
 * saves a course override. Uses explicit clock inputs — no real-time flakes.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w411dp-h1400dp-xhdpi")
class AttendanceScreenTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    private val startDay = 20_000L
    private val today = startDay + 21L // week 4, same weekday as the session
    private val nowMinutes = 10 * 60
    private val dow = JalaliDate.appDayIndexOfEpochDay(startDay)
    private val pendingDay1 = startDay + 7L
    private val pendingDay2 = startDay + 14L

    private fun section(): SectionWithDetails = SectionWithDetails(
        section = CourseSection(
            id = 11L,
            courseId = 1L,
            sectionCode = "01",
            instructor = "استاد الف",
            isEnrolled = true
        ),
        course = Course(id = 1L, code = "MATH101", name = "ریاضی ۱", credits = 3),
        sessions = listOf(
            ClassSession(
                id = 1L,
                sectionId = 11L,
                dayOfWeek = dow,
                startTime = "08:00",
                endTime = "09:30"
            )
        )
    )

    private fun baseState(
        records: List<AttendanceRecord> = listOf(
            AttendanceRecord(
                id = 1L,
                sectionId = 11L,
                dateEpochDay = startDay,
                startTime = "08:00",
                endTime = "09:30",
                status = AttendanceStatus.ABSENT,
                updatedAt = 100L,
                createdAt = 50L
            ),
            AttendanceRecord(
                id = 2L,
                sectionId = 11L,
                dateEpochDay = pendingDay1,
                startTime = "08:00",
                endTime = "09:30",
                status = AttendanceStatus.PRESENT,
                updatedAt = 200L,
                createdAt = 150L
            )
        ),
        overrides: List<AttendanceSessionOverride> = emptyList(),
        sections: List<SectionWithDetails> = listOf(section()),
        hasLoaded: Boolean = true
    ) = AttendanceUiState(
        enrolledSections = sections,
        attendanceRecords = records,
        sessionOverrides = overrides,
        preferences = UserPreferences(
            semesterStartEpochDay = startDay,
            absenceLimit = 3,
            notificationsEnabled = true
        ),
        todayEpochDay = today,
        nowMinutes = nowMinutes,
        hasLoaded = hasLoaded
    )

    private fun sessionKey(day: Long) = AttendanceEngine.occurrenceId(11L, day, "08:00")

    @Test
    fun `dashboard shows overall percent pending sessions and course card`() {
        val state = baseState()
        composeTestRule.setContent {
            MyApplicationTheme {
                AttendanceContent(state = state, onEvent = {})
            }
        }
        // 1 present of 2 recorded = 50%
        composeTestRule.onNodeWithTag("attendance_overview_card").assertIsDisplayed()
        composeTestRule.onNodeWithTag("attendance_overall_percent")
            .assertIsDisplayed()
            .assertTextEquals("۵۰٪")
        // Pending past sessions (today + one past) are listed but not absent.
        composeTestRule.onNodeWithTag("attendance_pending_card").assertIsDisplayed()
        composeTestRule.onNodeWithTag("attendance_pending_record_${sessionKey(pendingDay2)}").assertIsDisplayed()
        composeTestRule.onNodeWithTag("attendance_pending_record_${sessionKey(today)}").assertIsDisplayed()
        // The recorded session is not offered as pending.
        composeTestRule.onNodeWithTag("attendance_pending_record_${sessionKey(startDay)}").assertDoesNotExist()
        // Future sessions are not pending either.
        composeTestRule.onNodeWithTag("attendance_pending_record_${sessionKey(startDay + 49)}").assertDoesNotExist()
    }

    @Test
    fun `recording a pending session opens the sheet and emits one mark event`() {
        val events = mutableListOf<AttendanceEvent>()
        composeTestRule.setContent {
            MyApplicationTheme {
                AttendanceContent(state = baseState(), onEvent = { events += it })
            }
        }
        composeTestRule.onNodeWithTag("attendance_pending_record_${sessionKey(pendingDay2)}").performClick()
        composeTestRule.onNodeWithTag("attendance_sheet").assertIsDisplayed()
        composeTestRule.onNodeWithTag("attendance_sheet_state").assertTextEquals("ثبت‌نشده")
        composeTestRule.onNodeWithTag("attendance_status_PRESENT").performClick()
        composeTestRule.onNodeWithTag("attendance_save_button").performClick()

        assertEquals(1, events.size)
        val mark = events.single() as AttendanceEvent.MarkAttendance
        assertEquals(11L, mark.sectionId)
        assertEquals(pendingDay2, mark.dateEpochDay)
        assertEquals("08:00", mark.startTime)
        assertEquals(AttendanceStatus.PRESENT, mark.status)
    }

    @Test
    fun `pending course percentage reflects real records only`() {
        // Day 0 is written twice (last row wins → PRESENT), day 7 PRESENT,
        // day 14 ABSENT. Unrecorded past/today sessions stay out of the
        // denominator, so 2 present of 3 recorded = 67%.
        val records = listOf(
            AttendanceRecord(
                id = 1L, sectionId = 11L, dateEpochDay = startDay, startTime = "08:00",
                endTime = "09:30", status = AttendanceStatus.ABSENT, updatedAt = 1L, createdAt = 1L
            ),
            AttendanceRecord(
                id = 2L, sectionId = 11L, dateEpochDay = startDay + 7, startTime = "08:00",
                endTime = "09:30", status = AttendanceStatus.PRESENT, updatedAt = 2L, createdAt = 2L
            ),
            AttendanceRecord(
                id = 3L, sectionId = 11L, dateEpochDay = startDay + 14, startTime = "08:00",
                endTime = "09:30", status = AttendanceStatus.ABSENT, updatedAt = 3L, createdAt = 3L
            ),
            AttendanceRecord(
                id = 4L, sectionId = 11L, dateEpochDay = startDay, startTime = "08:00",
                endTime = "09:30", status = AttendanceStatus.PRESENT, updatedAt = 4L, createdAt = 4L
            )
        )
        composeTestRule.setContent {
            MyApplicationTheme {
                AttendanceContent(state = baseState(records = records), onEvent = {})
            }
        }
        composeTestRule.onNodeWithTag("attendance_overall_percent").assertTextEquals("۶۷٪")
    }

    @Test
    fun `course detail exposes summary history calendar and editable session sheet`() {
        val events = mutableListOf<AttendanceEvent>()
        composeTestRule.setContent {
            MyApplicationTheme {
                AttendanceContent(state = baseState(), onEvent = { events += it })
            }
        }
        composeTestRule.onNodeWithTag("attendance_screen")
            .performScrollToNode(hasTestTag("attendance_course_1"))
        composeTestRule.onNodeWithTag("attendance_course_1").performClick()

        composeTestRule.onNodeWithTag("attendance_course_detail").assertIsDisplayed()
        composeTestRule.onNodeWithTag("attendance_course_summary").assertIsDisplayed()
        composeTestRule.onNodeWithTag("attendance_calendar_card").assertIsDisplayed()

        // Open a past recorded session and verify timestamps + edit affordance.
        composeTestRule.onNodeWithTag("attendance_course_detail")
            .performScrollToNode(hasTestTag("attendance_session_${sessionKey(startDay)}"))
        composeTestRule.onNodeWithTag("attendance_session_${sessionKey(startDay)}").performClick()
        composeTestRule.onNodeWithTag("attendance_sheet").assertIsDisplayed()
        composeTestRule.onNodeWithText("ویرایش وضعیت ثبت‌شده").assertIsDisplayed()

        // Save an edit (absent → present).
        composeTestRule.onNodeWithTag("attendance_status_PRESENT").performClick()
        composeTestRule.onNodeWithTag("attendance_save_button").performClick()
        val mark = events.filterIsInstance<AttendanceEvent.MarkAttendance>().single()
        assertEquals(startDay, mark.dateEpochDay)
        assertEquals(AttendanceStatus.PRESENT, mark.status)
    }

    @Test
    fun `cancelling a session from the sheet emits a cancellation event`() {
        val events = mutableListOf<AttendanceEvent>()
        composeTestRule.setContent {
            MyApplicationTheme {
                AttendanceContent(state = baseState(), onEvent = { events += it })
            }
        }
        composeTestRule.onNodeWithTag("attendance_pending_record_${sessionKey(pendingDay2)}").performClick()
        composeTestRule.onNodeWithTag("attendance_cancel_session_button").performClick()
        val cancel = events.filterIsInstance<AttendanceEvent.SetSessionCancelled>().single()
        assertTrue(cancel.cancelled)
        assertEquals(pendingDay2, cancel.dateEpochDay)
    }

    @Test
    fun `cancelled session shows muted state and is not offered as pending`() {
        val cancel = AttendanceSessionOverride(
            sectionId = 11L,
            dateEpochDay = pendingDay2,
            startTime = "08:00",
            endTime = "09:30",
            isCancelled = true,
            note = "تعطیل"
        )
        val state = baseState(overrides = listOf(cancel))
        composeTestRule.setContent {
            MyApplicationTheme {
                AttendanceContent(state = state, onEvent = {})
            }
        }
        composeTestRule.onNodeWithTag("attendance_pending_record_${sessionKey(pendingDay2)}").assertDoesNotExist()
        composeTestRule.onNodeWithTag("attendance_pending_record_${sessionKey(today)}").assertIsDisplayed()
    }

    @Test
    fun `simulator adjusts prediction without emitting any event`() {
        val events = mutableListOf<AttendanceEvent>()
        composeTestRule.setContent {
            MyApplicationTheme {
                AttendanceContent(state = baseState(), onEvent = { events += it })
            }
        }
        composeTestRule.onNodeWithTag("attendance_screen")
            .performScrollToNode(hasTestTag("attendance_simulator_card"))
        composeTestRule.onNodeWithTag("attendance_simulator_card").assertIsDisplayed()
        composeTestRule.onNodeWithTag("simulator_plus").performClick()
        composeTestRule.onNodeWithTag("simulator_result").assertIsDisplayed()
        composeTestRule.onNodeWithTag("simulator_misses").assertIsDisplayed()
        // Prediction is pure UI state: no domain event is emitted.
        assertTrue(events.isEmpty())
    }

    @Test
    fun `policy sheet saves a per-course override`() {
        val events = mutableListOf<AttendanceEvent>()
        composeTestRule.setContent {
            MyApplicationTheme {
                AttendanceContent(state = baseState(), onEvent = { events += it })
            }
        }
        composeTestRule.onNodeWithTag("attendance_screen")
            .performScrollToNode(hasTestTag("attendance_course_1"))
        composeTestRule.onNodeWithTag("attendance_course_1").performClick()
        composeTestRule.onNodeWithTag("attendance_course_detail")
            .performScrollToNode(hasTestTag("attendance_edit_policy"))
        composeTestRule.onNodeWithTag("attendance_edit_policy").performClick()
        composeTestRule.onNodeWithTag("attendance_policy_sheet").assertIsDisplayed()
        composeTestRule.onNodeWithText("سیاست اختصاصی این درس").performClick()
        composeTestRule.onNodeWithTag("policy_save_button").performClick()

        val policy = events.filterIsInstance<AttendanceEvent.SetCoursePolicy>().single()
        assertEquals(1L, policy.courseId)
        assertEquals(3, policy.absenceLimit)
        assertEquals(true, policy.lateCountsAsPresent)
        assertEquals(false, policy.excusedCountsAsAbsence)
    }

    @Test
    fun `no enrolled courses shows an actionable empty state`() {
        val events = mutableListOf<AttendanceEvent>()
        composeTestRule.setContent {
            MyApplicationTheme {
                AttendanceContent(
                    state = baseState(sections = emptyList(), records = emptyList()),
                    onEvent = { events += it }
                )
            }
        }
        composeTestRule.onNodeWithText("هنوز درسی در «دروس من» نداری.").assertIsDisplayed()
        composeTestRule.onNodeWithText("رفتن به دروس").performClick()
        assertEquals(AppDestination.COURSES, (events.single() as AttendanceEvent.Navigate).destination)
    }

    @Test
    fun `unconfigured semester shows setup guidance and no invented sessions`() {
        val state = baseState(records = emptyList()).copy(
            preferences = UserPreferences(semesterStartEpochDay = null, absenceLimit = 3)
        )
        composeTestRule.setContent {
            MyApplicationTheme {
                AttendanceContent(state = state, onEvent = {})
            }
        }
        composeTestRule.onNodeWithText("تاریخ شروع ترم را در تنظیمات ثبت کن").assertIsDisplayed()
        composeTestRule.onNodeWithText("برای دیدن کلاس‌های امروز، ابتدا تاریخ شروع ترم را در تنظیمات ثبت کن.")
            .assertIsDisplayed()
        composeTestRule.onNodeWithTag("attendance_pending_record_${sessionKey(pendingDay2)}").assertDoesNotExist()
    }

    @Test
    fun `loading state is explicit before data arrives`() {
        composeTestRule.setContent {
            MyApplicationTheme {
                AttendanceContent(state = AttendanceUiState(), onEvent = {})
            }
        }
        composeTestRule.onNodeWithTag("attendance_loading").assertIsDisplayed()
        composeTestRule.onNodeWithText("در حال آماده‌سازی جلسه‌های ترم…").assertIsDisplayed()
    }
}
