package ir.courseplanner.app.data.preferences

import android.app.Application
import androidx.test.core.app.ApplicationProvider
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * Contract tests for applying a full backup's preferences: every user field is
 * overwritten with setter-equivalent normalization/clamping, a null semester
 * start clears the stored value, and the local update-prompt marker survives.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class PreferencesRestoreTest {

    private lateinit var preferencesManager: PreferencesManager

    @Before
    fun setup() {
        val application = ApplicationProvider.getApplicationContext<Application>()
        preferencesManager = PreferencesManager(application)
    }

    @Test
    fun `restorePreferences applies fields normalizes clamps and keeps update prompt marker`() = runBlocking {
        preferencesManager.setSemesterStartEpochDay(12_345L)
        preferencesManager.setStudentProfile("قبلی", "قبلی", "قبلی")
        preferencesManager.setLastPromptedUpdateVersionSync("2.22.0")
        withTimeout(10_000) {
            preferencesManager.preferences.first {
                it.semesterStartEpochDay == 12_345L && it.studentName == "قبلی"
            }
        }

        preferencesManager.restorePreferences(
            UserPreferences(
                theme = AppColorTheme.SLATE,
                themeMode = ThemeMode.DARK,
                studentName = "  علی  ",
                major = "  برق  ",
                semesterName = "   ",
                creditTarget = 99,
                showThursday = false,
                timetableDensity = TimetableDensity.COMPACT,
                semesterStartEpochDay = null,
                firstWeekIsOdd = false,
                absenceLimit = -5,
                isTermActive = false,
                notificationsEnabled = true,
                reminderLeadMinutes = 7
            )
        )

        withTimeout(10_000) {
            preferencesManager.preferences.first {
                it.theme == AppColorTheme.SLATE && it.studentName == "علی"
            }
        }
        val restored = preferencesManager.preferences.value
        assertEquals(AppColorTheme.SLATE, restored.theme)
        assertEquals(ThemeMode.DARK, restored.themeMode)
        assertEquals("علی", restored.studentName)
        assertEquals("برق", restored.major)
        assertEquals("نیم‌سال اول ۱۴۰۳-۱۴۰۴", restored.semesterName)
        assertEquals(30, restored.creditTarget)
        assertFalse(restored.showThursday)
        assertEquals(TimetableDensity.COMPACT, restored.timetableDensity)
        assertNull(restored.semesterStartEpochDay)
        assertFalse(restored.firstWeekIsOdd)
        assertEquals(DEFAULT_SEMESTER_WEEKS, restored.semesterWeeks)
        assertEquals(0, restored.absenceLimit)
        assertFalse(restored.isTermActive)
        assertTrue(restored.notificationsEnabled)
        assertEquals(15, restored.reminderLeadMinutes)

        val marker = withTimeout(10_000) { preferencesManager.lastPromptedUpdateVersion.first() }
        assertEquals("2.22.0", marker)
    }

    @Test
    fun `restorePreferences writes custom values including non null semester start`() = runBlocking {
        preferencesManager.restorePreferences(
            UserPreferences(
                theme = AppColorTheme.OCEAN,
                themeMode = ThemeMode.LIGHT,
                studentName = "مریم",
                major = "ریاضی",
                semesterName = "نیم‌سال دوم ۱۴۰۴-۱۴۰۵",
                creditTarget = 18,
                showThursday = false,
                timetableDensity = TimetableDensity.SPACIOUS,
                semesterStartEpochDay = 20_500L,
                firstWeekIsOdd = false,
                semesterWeeks = 24,
                absenceLimit = 7,
                isTermActive = true,
                notificationsEnabled = false,
                reminderLeadMinutes = 10
            )
        )

        withTimeout(10_000) {
            preferencesManager.preferences.first {
                it.theme == AppColorTheme.OCEAN && it.semesterStartEpochDay == 20_500L
            }
        }
        val restored = preferencesManager.preferences.value
        assertEquals(AppColorTheme.OCEAN, restored.theme)
        assertEquals(ThemeMode.LIGHT, restored.themeMode)
        assertEquals("مریم", restored.studentName)
        assertEquals("ریاضی", restored.major)
        assertEquals("نیم‌سال دوم ۱۴۰۴-۱۴۰۵", restored.semesterName)
        assertEquals(18, restored.creditTarget)
        assertFalse(restored.showThursday)
        assertEquals(TimetableDensity.SPACIOUS, restored.timetableDensity)
        assertEquals(20_500L, restored.semesterStartEpochDay)
        assertFalse(restored.firstWeekIsOdd)
        assertEquals(24, restored.semesterWeeks)
        assertEquals(7, restored.absenceLimit)
        assertTrue(restored.isTermActive)
        assertFalse(restored.notificationsEnabled)
        assertEquals(10, restored.reminderLeadMinutes)
    }

    @Test
    fun `semester weeks setter persists and clamps to 1 through 30`() = runBlocking {
        assertEquals(DEFAULT_SEMESTER_WEEKS, preferencesManager.preferences.value.semesterWeeks)

        preferencesManager.setSemesterWeeks(22)
        withTimeout(10_000) {
            preferencesManager.preferences.first { it.semesterWeeks == 22 }
        }
        assertEquals(22, preferencesManager.preferences.value.semesterWeeks)

        preferencesManager.setSemesterWeeks(0)
        withTimeout(10_000) {
            preferencesManager.preferences.first { it.semesterWeeks == MIN_SEMESTER_WEEKS }
        }

        preferencesManager.setSemesterWeeks(99)
        withTimeout(10_000) {
            preferencesManager.preferences.first { it.semesterWeeks == MAX_SEMESTER_WEEKS }
        }
        assertEquals(30, preferencesManager.preferences.value.semesterWeeks)
        assertEquals(1, normalizeSemesterWeeks(-4))
        assertEquals(15, normalizeSemesterWeeks(15))
    }

    @Test
    fun `resetToDefaults restores semester weeks and all preferences while keeping update marker`() = runBlocking {
        preferencesManager.setStudentProfile("زهرا", "کامپیوتر", "نیم‌سال دوم")
        preferencesManager.setCreditTarget(24)
        preferencesManager.setSemesterWeeks(20)
        preferencesManager.setAbsenceLimit(6)
        preferencesManager.setNotificationsEnabled(true)
        preferencesManager.setReminderLeadMinutes(30)
        preferencesManager.setLastPromptedUpdateVersionSync("2.23.0")
        withTimeout(10_000) {
            preferencesManager.preferences.first {
                it.semesterWeeks == 20 && it.absenceLimit == 6 && it.notificationsEnabled
            }
        }

        preferencesManager.resetToDefaults()

        withTimeout(10_000) {
            preferencesManager.preferences.first {
                it.semesterWeeks == DEFAULT_SEMESTER_WEEKS && it.studentName.isEmpty()
            }
        }
        val reset = preferencesManager.preferences.value
        assertEquals(UserPreferences(), reset)
        val marker = withTimeout(10_000) { preferencesManager.lastPromptedUpdateVersion.first() }
        assertEquals("2.23.0", marker)
    }
}
