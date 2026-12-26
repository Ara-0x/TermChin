package ir.courseplanner.app.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.unit.LayoutDirection
import com.github.takahirom.roborazzi.RobolectricDeviceQualifiers
import ir.courseplanner.app.BuildConfig
import ir.courseplanner.app.data.preferences.AppColorTheme
import ir.courseplanner.app.data.preferences.ThemeMode
import ir.courseplanner.app.data.preferences.TimetableDensity
import ir.courseplanner.app.data.preferences.UserPreferences
import ir.courseplanner.app.engine.OptimizationPreference
import ir.courseplanner.app.ui.presentation.settings.SettingsEvent
import ir.courseplanner.app.ui.presentation.settings.SettingsUiState
import ir.courseplanner.app.ui.theme.MyApplicationTheme
import ir.courseplanner.app.util.JalaliDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * UI contract for the Settings control center: exclusive categories on mobile
 * chips and desktop sidebar, real category search with empty state, immediate
 * control intents, explicit multi-field dialog saves, and confirmation gates on
 * every destructive action.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = RobolectricDeviceQualifiers.Pixel8, sdk = [34])
class SettingsScreenTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    private val todayEpochDay = JalaliDate.daysFromCivil(2024, 11, 9)

    private fun samplePreferences() = UserPreferences(
        theme = AppColorTheme.INDIGO,
        themeMode = ThemeMode.SYSTEM,
        studentName = "امیررضا",
        major = "مهندسی کامپیوتر",
        semesterName = "نیم‌سال اول ۱۴۰۴",
        creditTarget = 20,
        showThursday = true,
        timetableDensity = TimetableDensity.STANDARD,
        semesterStartEpochDay = todayEpochDay - 42,
        firstWeekIsOdd = true,
        semesterWeeks = 16,
        absenceLimit = 3
    )

    private fun setSettingsContent(
        preferences: UserPreferences = samplePreferences(),
        optimizationPreference: OptimizationPreference = OptimizationPreference.BALANCED,
        events: MutableList<SettingsEvent> = mutableListOf()
    ): MutableList<SettingsEvent> {
        val state = SettingsUiState(
            preferences = preferences,
            optimizationPreference = optimizationPreference
        )
        composeTestRule.setContent {
            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
                MyApplicationTheme {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(MaterialTheme.colorScheme.background)
                    ) {
                        SettingsContent(
                            state = state,
                            onEvent = { events += it },
                            todayEpochDay = todayEpochDay
                        )
                    }
                }
            }
        }
        composeTestRule.waitForIdle()
        return events
    }

    private fun selectCategory(id: String) {
        composeTestRule.onNodeWithTag("settings_category_$id")
            .performScrollTo()
            .performClick()
        composeTestRule.waitForIdle()
    }

    @Test
    fun onlySelectedCategoryPanelIsShown() {
        setSettingsContent()

        composeTestRule.onNodeWithTag("settings_section_profile").assertIsDisplayed()
        composeTestRule.onAllNodesWithTag("settings_section_appearance").assertCountEquals(0)
        composeTestRule.onAllNodesWithTag("settings_section_notifications").assertCountEquals(0)
        composeTestRule.onAllNodesWithTag("settings_group_data").assertCountEquals(0)
        composeTestRule.onNodeWithTag("settings_profile_summary").assertIsDisplayed()

        selectCategory("appearance")
        composeTestRule.onNodeWithTag("settings_section_appearance").assertIsDisplayed()
        composeTestRule.onAllNodesWithTag("settings_section_profile").assertCountEquals(0)
    }

    @Test
    @Config(qualifiers = "w1100dp-h1000dp-mdpi", sdk = [34])
    fun desktopLayoutShowsSidebarWithAllCategories() {
        setSettingsContent()

        listOf(
            "account", "appearance", "academic", "schedule",
            "notifications", "privacy", "data", "about"
        ).forEach { id ->
            composeTestRule.onNodeWithTag("settings_category_$id").assertExists()
        }
        composeTestRule.onNodeWithTag("settings_profile_summary").assertIsDisplayed()
        composeTestRule.onNodeWithTag("settings_search_input").assertIsDisplayed()

        selectCategory("privacy")
        composeTestRule.onNodeWithTag("settings_section_privacy").assertIsDisplayed()
    }

    @Test
    fun appearanceControlsEmitImmediateChanges() {
        val events = setSettingsContent()
        selectCategory("appearance")

        composeTestRule.onNodeWithTag("theme_mode_dark")
            .performScrollTo()
            .performClick()
        composeTestRule.onNodeWithTag("theme_palette_ocean")
            .performScrollTo()
            .performClick()
        composeTestRule.waitForIdle()

        assertTrue(events.contains(SettingsEvent.SetThemeMode(ThemeMode.DARK)))
        assertTrue(events.contains(SettingsEvent.SetColorTheme(AppColorTheme.OCEAN)))
    }

    @Test
    @Config(qualifiers = "w320dp-h470dp-mdpi", sdk = [34])
    fun profileDialogSavesIdentityAndValidatedCreditTarget() {
        val events = setSettingsContent()

        // Semantics-based clicks open/confirm the dialog without a lingering
        // pointer ripple on the background window under Robolectric.
        composeTestRule.onNodeWithTag("profile_edit_button")
            .performScrollTo()
            .performSemanticsAction(SemanticsActions.OnClick)

        composeTestRule.onNodeWithTag("profile_credit_target_input")
            .performTextReplacement("5")
        composeTestRule.onNodeWithTag("profile_save_button")
            .performSemanticsAction(SemanticsActions.OnClick)
        assertTrue(events.none { it is SettingsEvent.SetCreditTarget })
        composeTestRule.onNodeWithText("سقف واحد باید عددی بین ۱۰ تا ۳۰ باشد.")
            .assertIsDisplayed()

        composeTestRule.onNodeWithTag("profile_credit_target_input")
            .performTextReplacement("۲۴")
        composeTestRule.onNodeWithTag("profile_save_button")
            .performSemanticsAction(SemanticsActions.OnClick)
        composeTestRule.waitForIdle()

        assertTrue(
            events.contains(
                SettingsEvent.SetStudentProfile(
                    name = "امیررضا",
                    major = "مهندسی کامپیوتر",
                    semester = "نیم‌سال اول ۱۴۰۴"
                )
            )
        )
        assertTrue(events.contains(SettingsEvent.SetCreditTarget(24)))
        composeTestRule.onAllNodesWithTag("profile_credit_target_input").assertCountEquals(0)
    }

    @Test
    @Config(qualifiers = "w320dp-h470dp-mdpi", sdk = [34])
    fun academicPanelSavesSemesterStartWeeksAndAbsenceLimit() {
        val events = setSettingsContent()
        selectCategory("academic")

        composeTestRule.onNodeWithTag("settings_section_semester").assertIsDisplayed()
        composeTestRule.onNodeWithTag("semester_start_edit_button")
            .performScrollTo()
            .performSemanticsAction(SemanticsActions.OnClick)
        composeTestRule.onNodeWithTag("semester_start_input").assertIsDisplayed()
        composeTestRule.onNodeWithTag("semester_start_save_button")
            .performSemanticsAction(SemanticsActions.OnClick)
        composeTestRule.waitForIdle()
        val startEpoch = todayEpochDay - 42
        assertTrue(events.contains(SettingsEvent.SetSemesterStartEpochDay(startEpoch)))
        assertTrue(events.contains(SettingsEvent.SetFirstWeekIsOdd(true)))

        composeTestRule.onNodeWithTag("semester_weeks_edit_button")
            .performScrollTo()
            .performSemanticsAction(SemanticsActions.OnClick)
        composeTestRule.onNodeWithTag("semester_weeks_input")
            .performTextReplacement("31")
        composeTestRule.onNodeWithTag("semester_weeks_save_button")
            .performSemanticsAction(SemanticsActions.OnClick)
        assertFalse(events.any { it is SettingsEvent.SetSemesterWeeks })
        composeTestRule.onNodeWithText("طول ترم باید عددی بین ۱ تا ۳۰ هفته باشد.")
            .assertIsDisplayed()

        composeTestRule.onNodeWithTag("semester_weeks_input")
            .performTextReplacement("18")
        composeTestRule.onNodeWithTag("semester_weeks_save_button")
            .performSemanticsAction(SemanticsActions.OnClick)
        composeTestRule.waitForIdle()
        assertTrue(events.contains(SettingsEvent.SetSemesterWeeks(18)))

        composeTestRule.onNodeWithTag("settings_section_attendance").assertExists()
        composeTestRule.onNodeWithTag("absence_limit_increase")
            .performScrollTo()
            .performClick()
        composeTestRule.onNodeWithTag("absence_limit_decrease").performClick()
        composeTestRule.waitForIdle()
        assertTrue(events.contains(SettingsEvent.SetAbsenceLimit(4)))
        assertTrue(events.contains(SettingsEvent.SetAbsenceLimit(2)))
    }

    @Test
    fun scheduleAndNotificationsControlsEmitRealPreferences() {
        val events = setSettingsContent(
            optimizationPreference = OptimizationPreference.BALANCED
        )
        selectCategory("schedule")

        composeTestRule.onNodeWithTag("show_thursday_switch").performClick()
        composeTestRule.onNodeWithTag("timetable_density_compact")
            .performScrollTo()
            .performClick()
        composeTestRule.onNodeWithTag("optimization_preference_min_gaps")
            .performScrollTo()
            .performClick()
        composeTestRule.waitForIdle()

        assertTrue(events.contains(SettingsEvent.SetShowThursday(false)))
        assertTrue(events.contains(SettingsEvent.SetTimetableDensity(TimetableDensity.COMPACT)))
        assertTrue(
            events.contains(
                SettingsEvent.SetOptimizationPreference(OptimizationPreference.MIN_GAPS)
            )
        )
    }

    @Test
    fun notificationsMasterSwitchAndLeadChipsEmitRealPreferences() {
        val events = setSettingsContent(
            preferences = samplePreferences().copy(notificationsEnabled = true)
        )
        selectCategory("notifications")

        composeTestRule.onNodeWithTag("notifications_switch").performClick()
        composeTestRule.onNodeWithTag("widget_hint_text")
            .performScrollTo()
            .assertIsDisplayed()
        composeTestRule.onNodeWithTag("reminder_lead_30_chip")
            .performScrollTo()
            .performClick()
        composeTestRule.waitForIdle()

        assertTrue(events.contains(SettingsEvent.SetNotificationsEnabled(false)))
        assertTrue(events.contains(SettingsEvent.SetReminderLeadMinutes(30)))
    }

    @Test
    fun resetPreferencesRequiresConfirmation() {
        val events = setSettingsContent()
        selectCategory("privacy")

        composeTestRule.onNodeWithTag("reset_preferences_button")
            .performScrollTo()
            .performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("reset_preferences_dialog").assertExists()
        composeTestRule.onNodeWithTag("reset_preferences_cancel_button").performClick()
        composeTestRule.waitForIdle()
        assertFalse(events.contains(SettingsEvent.ResetPreferences))

        composeTestRule.onNodeWithTag("reset_preferences_button").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("reset_preferences_confirm_button").performClick()
        composeTestRule.waitForIdle()
        assertTrue(events.contains(SettingsEvent.ResetPreferences))
    }

    @Test
    fun clearScheduleRequiresConfirmationAndAdvancedDeleteOpensSelection() {
        val events = setSettingsContent()
        selectCategory("data")

        composeTestRule.onNodeWithTag("clear_schedule_button")
            .performScrollTo()
            .performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("clear_schedule_dialog").assertExists()
        composeTestRule.onNodeWithTag("clear_schedule_cancel_button").performClick()
        composeTestRule.waitForIdle()
        assertFalse(events.contains(SettingsEvent.ClearScheduleOnly))

        composeTestRule.onNodeWithTag("clear_schedule_button").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("clear_schedule_confirm_button").performClick()
        composeTestRule.waitForIdle()
        assertTrue(events.contains(SettingsEvent.ClearScheduleOnly))

        composeTestRule.onNodeWithTag("delete_all_data_button")
            .performScrollTo()
            .performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("confirm_advanced_delete").assertExists()
        // Opening the dialog alone must not delete anything.
        assertTrue(events.none { it is SettingsEvent.DeleteSelectedData })
    }

    @Test
    fun searchFiltersCategoriesAutoSelectsFirstMatchAndShowsEmptyState() {
        setSettingsContent()

        composeTestRule.onNodeWithTag("settings_search_input")
            .performTextReplacement("تم تاریک")
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("settings_section_appearance").assertIsDisplayed()
        composeTestRule.onAllNodesWithTag("settings_category_account").assertCountEquals(0)

        composeTestRule.onNodeWithTag("settings_search_clear").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("settings_category_account").assertExists()
        composeTestRule.onNodeWithTag("settings_category_about").assertExists()

        composeTestRule.onNodeWithTag("settings_search_input")
            .performTextReplacement("اعلان")
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("settings_section_notifications").assertIsDisplayed()

        composeTestRule.onNodeWithTag("settings_search_input")
            .performTextReplacement("zzzz-no-settings")
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("settings_search_empty").assertIsDisplayed()
        composeTestRule.onAllNodesWithTag("settings_section_notifications").assertCountEquals(0)

        composeTestRule.onNodeWithTag("settings_search_clear_button").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onAllNodesWithTag("settings_search_empty").assertCountEquals(0)
        composeTestRule.onNodeWithTag("settings_category_account").assertExists()
        composeTestRule.onNodeWithTag("settings_category_about").assertExists()
    }

    @Test
    fun selectingACategoryClearsActiveSearchQuery() {
        setSettingsContent()

        composeTestRule.onNodeWithTag("settings_search_input")
            .performTextReplacement("ترم")
        composeTestRule.waitForIdle()
        // Multiple categories match; clicking another result clears the query
        // and restores the full category list.
        selectCategory("academic")
        composeTestRule.onNodeWithTag("settings_section_semester").assertIsDisplayed()
        composeTestRule.onNodeWithTag("settings_category_account").performScrollTo().assertExists()
        composeTestRule.onNodeWithTag("settings_category_about").performScrollTo().assertExists()
    }

    @Test
    fun aboutPanelShowsRealVersionAndLinks() {
        setSettingsContent()
        selectCategory("about")

        composeTestRule.onNodeWithTag("settings_section_about").assertIsDisplayed()
        composeTestRule.onNodeWithTag("about_version_text")
            .assertIsDisplayed()
            .assertTextContains(
                JalaliDate.toFaDigits(BuildConfig.VERSION_NAME),
                substring = true
            )
        composeTestRule.onNodeWithTag("about_github_link")
            .performScrollTo()
            .assertIsDisplayed()
        composeTestRule.onNodeWithTag("about_license_link")
            .performScrollTo()
            .assertIsDisplayed()
    }

    @Test
    fun academicPanelReflectsConfiguredWeeksInEndAndWeekInfo() {
        setSettingsContent(
            preferences = samplePreferences().copy(
                semesterWeeks = 20,
                absenceLimit = 20
            )
        )
        selectCategory("academic")

        composeTestRule.onNodeWithTag("academic_current_week")
            .assertTextContains("هفتهٔ ۷ از ۲۰", substring = true)
        composeTestRule.onNodeWithTag("absence_limit_increase")
            .performScrollTo()
            .assertIsNotEnabled()
    }
}
