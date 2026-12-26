package ir.courseplanner.app.ui

import android.app.Application
import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import ir.courseplanner.app.data.local.AppDatabase
import ir.courseplanner.app.data.model.AttendancePolicyEntity
import ir.courseplanner.app.data.model.AttendanceRecord
import ir.courseplanner.app.data.model.AttendanceSessionOverride
import ir.courseplanner.app.data.model.AttendanceStatus
import ir.courseplanner.app.data.model.Course
import ir.courseplanner.app.data.model.CourseSection
import ir.courseplanner.app.data.preferences.AppColorTheme
import ir.courseplanner.app.data.preferences.PreferencesManager
import ir.courseplanner.app.data.preferences.ThemeMode
import ir.courseplanner.app.data.repository.CourseRepository
import ir.courseplanner.app.engine.OptimizationPreference
import ir.courseplanner.app.ui.presentation.settings.SettingsEvent
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * ViewModel-level contract for Settings writes: preference changes persist
 * through DataStore without ever touching attendance records, overrides or
 * course policies, and resetting preferences restores the defaults plus the
 * BALANCED optimization preference.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
@kotlin.OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)
class SettingsPreferencesViewModelTest {

    private lateinit var db: AppDatabase
    private lateinit var viewModel: CoursePlannerViewModel
    private lateinit var preferences: PreferencesManager
    private lateinit var collectorScope: CoroutineScope

    @Before
    fun setUp() {
        Dispatchers.setMain(UnconfinedTestDispatcher())
        val context = ApplicationProvider.getApplicationContext<Context>()
        db = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        val repository = CourseRepository(
            db,
            db.courseDao(),
            db.sectionDao(),
            db.documentDao(),
            db.passedCourseDao(),
            db.attendanceDao()
        )
        preferences = PreferencesManager(context)
        viewModel = CoursePlannerViewModel(
            application = ApplicationProvider.getApplicationContext<Application>(),
            repository = repository,
            preferencesManager = preferences
        )
        collectorScope = CoroutineScope(SupervisorJob() + Dispatchers.Unconfined)
        collectorScope.launch {
            launch { viewModel.userPreferences.collect { } }
            launch { viewModel.optimizationPreference.collect { } }
            launch { viewModel.settingsUiState.collect { } }
        }
    }

    @After
    fun tearDown() {
        collectorScope.cancel()
        if (::viewModel.isInitialized) viewModel.cancelForTest()
        Dispatchers.resetMain()
        db.close()
    }

    private fun awaitUntil(timeoutMs: Long = 5_000, condition: () -> Boolean) {
        val deadline = System.currentTimeMillis() + timeoutMs
        while (!condition() && System.currentTimeMillis() < deadline) {
            Thread.sleep(10)
        }
        assertTrue("Condition not met within ${timeoutMs}ms", condition())
    }

    @Test
    fun academicPreferenceWritesPersistWithoutTouchingAttendance() {
        runBlocking {
            val courseId = db.courseDao().insertCourse(
                Course(code = "CS101", name = "مبانی برنامه‌نویسی")
            )
            val sectionId = db.sectionDao().insertSection(
                CourseSection(courseId = courseId, sectionCode = "01", isEnrolled = true)
            )
            db.attendanceDao().upsertAttendance(
                AttendanceRecord(
                    sectionId = sectionId,
                    dateEpochDay = 19_000L,
                    startTime = "08:00",
                    endTime = "09:30",
                    status = AttendanceStatus.ABSENT,
                    note = "manual"
                )
            )
            db.attendanceSessionDao().upsertSessionState(
                AttendanceSessionOverride(
                    sectionId = sectionId,
                    dateEpochDay = 19_001L,
                    startTime = "10:00",
                    endTime = "11:30",
                    isCancelled = true,
                    note = "holiday"
                )
            )
            db.attendancePolicyDao().upsertPolicy(
                AttendancePolicyEntity(
                    courseId = courseId,
                    absenceLimit = 2,
                    lateCountsAsPresent = false
                )
            )
        }

        viewModel.onSettingsEvent(SettingsEvent.SetSemesterStartEpochDay(18_900L))
        viewModel.onSettingsEvent(SettingsEvent.SetFirstWeekIsOdd(false))
        viewModel.onSettingsEvent(SettingsEvent.SetSemesterWeeks(20))
        viewModel.onSettingsEvent(SettingsEvent.SetAbsenceLimit(7))
        awaitUntil {
            val prefs = viewModel.userPreferences.value
            prefs.semesterStartEpochDay == 18_900L &&
                !prefs.firstWeekIsOdd &&
                prefs.semesterWeeks == 20 &&
                prefs.absenceLimit == 7
        }
        assertEquals(20, preferences.preferences.value.semesterWeeks)
        assertEquals(7, preferences.preferences.value.absenceLimit)

        // Out-of-range writes clamp, they never explode the attendance horizon.
        viewModel.onSettingsEvent(SettingsEvent.SetSemesterWeeks(99))
        viewModel.onSettingsEvent(SettingsEvent.SetAbsenceLimit(50))
        awaitUntil {
            viewModel.userPreferences.value.semesterWeeks == 30 &&
                viewModel.userPreferences.value.absenceLimit == 20
        }

        // Changing global attendance settings is a pure preference write:
        // recorded sessions, per-session overrides and course policies stay
        // byte-for-byte untouched, and no session is auto-marked absent.
        runBlocking {
            val records = db.attendanceDao().getAllAttendanceOnce()
            assertEquals(1, records.size)
            assertEquals(AttendanceStatus.ABSENT, records.single().status)
            assertEquals("manual", records.single().note)

            val overrides = db.attendanceSessionDao().getAllSessionStatesOnce()
            assertEquals(1, overrides.size)
            assertTrue(overrides.single().isCancelled)
            assertEquals("holiday", overrides.single().note)

            val policies = db.attendancePolicyDao().getAllPoliciesOnce()
            assertEquals(1, policies.size)
            assertEquals(2, policies.single().absenceLimit)
            assertEquals(false, policies.single().lateCountsAsPresent)
        }
    }

    @Test
    fun resetPreferencesRestoresDefaultsAndBalancedOptimization() {
        viewModel.onSettingsEvent(SettingsEvent.SetThemeMode(ThemeMode.DARK))
        viewModel.onSettingsEvent(SettingsEvent.SetColorTheme(AppColorTheme.OCEAN))
        viewModel.onSettingsEvent(
            SettingsEvent.SetStudentProfile("سارا", "ریاضی", "نیم‌سال دوم")
        )
        viewModel.onSettingsEvent(SettingsEvent.SetCreditTarget(24))
        viewModel.onSettingsEvent(SettingsEvent.SetSemesterStartEpochDay(18_900L))
        viewModel.onSettingsEvent(SettingsEvent.SetFirstWeekIsOdd(false))
        viewModel.onSettingsEvent(SettingsEvent.SetSemesterWeeks(22))
        viewModel.onSettingsEvent(SettingsEvent.SetAbsenceLimit(6))
        viewModel.onSettingsEvent(SettingsEvent.SetNotificationsEnabled(true))
        viewModel.onSettingsEvent(SettingsEvent.SetReminderLeadMinutes(30))
        viewModel.onSettingsEvent(
            SettingsEvent.SetOptimizationPreference(OptimizationPreference.MIN_GAPS)
        )
        awaitUntil {
            val prefs = viewModel.userPreferences.value
            prefs.theme == AppColorTheme.OCEAN &&
                prefs.semesterWeeks == 22 &&
                prefs.absenceLimit == 6 &&
                prefs.notificationsEnabled &&
                viewModel.optimizationPreference.value == OptimizationPreference.MIN_GAPS
        }

        viewModel.onSettingsEvent(SettingsEvent.ResetPreferences)

        awaitUntil {
            val prefs = viewModel.userPreferences.value
            prefs == ir.courseplanner.app.data.preferences.UserPreferences()
        }
        awaitUntil {
            viewModel.settingsUiState.value.userMessage ==
                "تنظیمات به حالت پیش‌فرض بازگردانده شد."
        }
        val state = viewModel.settingsUiState.value
        assertEquals(OptimizationPreference.BALANCED, state.optimizationPreference)
        assertEquals(OptimizationPreference.BALANCED, viewModel.optimizationPreference.value)
        assertEquals(AppColorTheme.INDIGO, state.preferences.theme)
        assertEquals(ThemeMode.SYSTEM, state.preferences.themeMode)
        assertEquals("", state.preferences.studentName)
        assertEquals("", state.preferences.major)
        assertEquals(16, state.preferences.semesterWeeks)
        assertEquals(3, state.preferences.absenceLimit)
        assertEquals(20, state.preferences.creditTarget)
        assertNull(state.preferences.semesterStartEpochDay)
        assertTrue(state.preferences.firstWeekIsOdd)
        assertFalse(state.preferences.notificationsEnabled)
        assertEquals(15, state.preferences.reminderLeadMinutes)
        assertNotNull(state.userMessage)
        assertFalse(state.isErrorMessage)
    }
}
