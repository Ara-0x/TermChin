package ir.courseplanner.app.ui.screens

import android.Manifest
import android.app.Application
import android.content.Context
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.unit.LayoutDirection
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import ir.courseplanner.app.data.local.AppDatabase
import ir.courseplanner.app.data.preferences.PreferencesManager
import ir.courseplanner.app.data.repository.CourseRepository
import ir.courseplanner.app.ui.CoursePlannerViewModel
import ir.courseplanner.app.ui.cancelForTest
import ir.courseplanner.app.ui.theme.MyApplicationTheme
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * Contract for the «یادآوری‌ها و ویجت» settings card: lead-time chips persist
 * only 10/15/30 and the switch persists the opt-in when notification permission
 * is already granted.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34])
@kotlin.OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)
class SettingsNotificationsTest {

    @get:Rule
    val composeTestRule = createComposeRule()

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
            launch { viewModel.enrolledSections.collect { } }
            launch { viewModel.coursesWithSections.collect { } }
            launch { viewModel.userPreferences.collect { } }
            launch { viewModel.dataCounts.collect { } }
            launch { viewModel.optimizationPreference.collect { } }
            launch { viewModel.currentTermCourseCount.collect { } }
        }
    }

    @After
    fun tearDown() {
        collectorScope.cancel()
        if (::viewModel.isInitialized) viewModel.cancelForTest()
        Dispatchers.resetMain()
        db.close()
    }

    @Test
    fun notificationsCardPersistsLeadTimeAndOptIn() {
        val app = ApplicationProvider.getApplicationContext<Application>()
        shadowOf(app).grantPermissions(Manifest.permission.POST_NOTIFICATIONS)

        composeTestRule.setContent {
            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
                MyApplicationTheme {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(MaterialTheme.colorScheme.background)
                    ) {
                        SettingsScreen(viewModel = viewModel)
                    }
                }
            }
        }
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithTag("settings_category_notifications")
            .performScrollTo()
            .performClick()
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithTag("settings_section_notifications")
            .performScrollTo()
            .assertIsDisplayed()
        composeTestRule.onNodeWithTag("widget_hint_text")
            .performScrollTo()
            .assertIsDisplayed()

        composeTestRule.onNodeWithTag("reminder_lead_30_chip")
            .performScrollTo()
            .performClick()
        composeTestRule.waitUntil(5_000) {
            preferences.preferences.value.reminderLeadMinutes == 30
        }
        assertEquals(30, viewModel.userPreferences.value.reminderLeadMinutes)

        composeTestRule.onNodeWithTag("notifications_switch")
            .performScrollTo()
            .performClick()
        composeTestRule.waitUntil(5_000) {
            preferences.preferences.value.notificationsEnabled
        }
        assertTrue(viewModel.userPreferences.value.notificationsEnabled)

        // Turning it back off persists the opt-out.
        composeTestRule.onNodeWithTag("notifications_switch")
            .performScrollTo()
            .performClick()
        composeTestRule.waitUntil(5_000) {
            !preferences.preferences.value.notificationsEnabled
        }
    }
}
