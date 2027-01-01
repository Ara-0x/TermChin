package ir.courseplanner.app

import android.app.Application
import android.content.Context
import androidx.activity.ComponentActivity
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import ir.courseplanner.app.data.local.AppDatabase
import ir.courseplanner.app.data.preferences.PreferencesManager
import ir.courseplanner.app.data.repository.CourseRepository
import ir.courseplanner.app.ui.AppDestination
import ir.courseplanner.app.ui.CoursePlannerViewModel
import ir.courseplanner.app.ui.cancelForTest
import ir.courseplanner.app.update.UpdateChecker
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
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * End-to-end shell contract around the floating navigation bar:
 * - all five top-level destinations are reachable in the real app shell;
 * - selecting the already-open tab keeps that page's state intact;
 * - Android system back from a tab returns to Home instead of leaving the app.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w411dp-h891dp-mdpi")
@kotlin.OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)
class MainShellNavigationTest {

    @get:Rule
    val composeTestRule = createAndroidComposeRule<ComponentActivity>()

    private lateinit var db: AppDatabase
    private lateinit var viewModel: CoursePlannerViewModel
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
        val preferences = PreferencesManager(context)
        // Null current version makes the startup update check a no-op (no network).
        val offlineUpdater = UpdateChecker(
            currentVersion = null,
            dispatcher = Dispatchers.Unconfined,
            fetcher = { "" }
        )
        viewModel = CoursePlannerViewModel(
            application = ApplicationProvider.getApplicationContext<Application>(),
            repository = repository,
            preferencesManager = preferences,
            updateChecker = offlineUpdater
        )
        // Keep the WhileSubscribed state flows warm while assertions read them.
        collectorScope = CoroutineScope(SupervisorJob() + Dispatchers.Unconfined)
        collectorScope.launch { viewModel.currentDestination.collect { } }
        collectorScope.launch { viewModel.coursesUiState.collect { } }
    }

    @After
    fun tearDown() {
        collectorScope.cancel()
        if (::viewModel.isInitialized) viewModel.cancelForTest()
        Dispatchers.resetMain()
        db.close()
    }

    private fun setShell() {
        composeTestRule.setContent {
            CoursePlannerApp(viewModel = viewModel)
        }
        composeTestRule.waitForIdle()
    }

    @Test
    fun shellNavigatesAllFiveTabsAndKeepsCurrentTabState() {
        setShell()
        composeTestRule.onNodeWithTag("main_bottom_nav").assertIsDisplayed()
        composeTestRule.onNodeWithTag("nav_item_home").assertIsSelected()

        // Open Courses, type a query, then re-tap the active tab: state survives.
        composeTestRule.onNodeWithTag("nav_item_courses").performClick()
        composeTestRule.waitUntil(timeoutMillis = 5_000) {
            viewModel.currentDestination.value == AppDestination.COURSES
        }
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("nav_item_courses").assertIsSelected()
        composeTestRule.onNodeWithTag("course_search_input").assertIsDisplayed()
        composeTestRule.onNodeWithTag("course_search_input").performTextInput("ریاضی")
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("course_search_input").assertTextContains("ریاضی")

        composeTestRule.onNodeWithTag("nav_item_courses").performClick()
        composeTestRule.waitForIdle()
        assertEquals(AppDestination.COURSES, viewModel.currentDestination.value)
        composeTestRule.onNodeWithTag("course_search_input").assertTextContains("ریاضی")

        val remaining = listOf(
            "nav_item_schedule" to AppDestination.SCHEDULE,
            "nav_item_exams" to AppDestination.EXAMS,
            "nav_item_settings" to AppDestination.SETTINGS,
            "nav_item_home" to AppDestination.HOME
        )
        for ((tag, destination) in remaining) {
            composeTestRule.onNodeWithTag(tag).performClick()
            composeTestRule.waitUntil(timeoutMillis = 5_000) {
                viewModel.currentDestination.value == destination
            }
            composeTestRule.waitForIdle()
            composeTestRule.onNodeWithTag(tag).assertIsSelected()
        }
    }

    @Test
    fun systemBackFromATabReturnsHome() {
        setShell()

        composeTestRule.onNodeWithTag("nav_item_exams").performClick()
        composeTestRule.waitUntil(timeoutMillis = 5_000) {
            viewModel.currentDestination.value == AppDestination.EXAMS
        }
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("nav_item_exams").assertIsSelected()

        composeTestRule.runOnUiThread {
            composeTestRule.activity.onBackPressedDispatcher.onBackPressed()
        }
        composeTestRule.waitUntil(timeoutMillis = 5_000) {
            viewModel.currentDestination.value == AppDestination.HOME
        }
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("nav_item_home").assertIsSelected()
        assertTrue(
            "Back from a top-level tab must return Home without finishing the activity",
            !composeTestRule.activity.isFinishing
        )
    }
}
