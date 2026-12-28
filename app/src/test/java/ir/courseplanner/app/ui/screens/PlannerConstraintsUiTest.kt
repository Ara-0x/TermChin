package ir.courseplanner.app.ui.screens

import android.app.Application
import android.content.Context
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.unit.LayoutDirection
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import ir.courseplanner.app.R
import ir.courseplanner.app.data.local.AppDatabase
import ir.courseplanner.app.data.model.ClassSession
import ir.courseplanner.app.data.model.Course
import ir.courseplanner.app.data.model.CourseSection
import ir.courseplanner.app.data.model.CourseWithSections
import ir.courseplanner.app.data.model.SectionWithSessions
import ir.courseplanner.app.data.preferences.PreferencesManager
import ir.courseplanner.app.data.repository.CourseRepository
import ir.courseplanner.app.engine.BlockedSlot
import ir.courseplanner.app.engine.PlannerConstraints
import ir.courseplanner.app.ui.CoursePlannerViewModel
import ir.courseplanner.app.ui.cancelForTest
import ir.courseplanner.app.ui.components.PlannerConstraintsSheet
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
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34])
@kotlin.OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)
class PlannerConstraintsUiTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    private lateinit var db: AppDatabase
    private lateinit var viewModel: CoursePlannerViewModel
    private lateinit var collectorScope: CoroutineScope

    @Before
    fun setUp() {
        Dispatchers.setMain(UnconfinedTestDispatcher())
    }

    @After
    fun tearDown() {
        if (::collectorScope.isInitialized) collectorScope.cancel()
        if (::viewModel.isInitialized) viewModel.cancelForTest()
        if (::db.isInitialized) db.close()
        Dispatchers.resetMain()
    }

    private fun sampleSelectedCourses(): List<CourseWithSections> {
        val math = Course(
            id = 10L,
            code = "MATH101",
            name = "ریاضی ۱",
            credits = 3,
            isSelectedForGeneration = true
        )
        val physics = Course(
            id = 20L,
            code = "PHYS101",
            name = "فیزیک ۱",
            credits = 3,
            isSelectedForGeneration = true
        )
        return listOf(
            CourseWithSections(
                course = math,
                sections = listOf(
                    SectionWithSessions(
                        section = CourseSection(
                            id = 101L,
                            courseId = 10L,
                            sectionCode = "01",
                            instructor = "دکتر مریم احمدی"
                        ),
                        sessions = emptyList()
                    ),
                    SectionWithSessions(
                        section = CourseSection(
                            id = 102L,
                            courseId = 10L,
                            sectionCode = "02",
                            instructor = "استاد سارا کاظمی"
                        ),
                        sessions = emptyList()
                    )
                )
            ),
            CourseWithSections(
                course = physics,
                sections = listOf(
                    SectionWithSessions(
                        section = CourseSection(
                            id = 201L,
                            courseId = 20L,
                            sectionCode = "01",
                            instructor = "استاد علی رضایی"
                        ),
                        sessions = emptyList()
                    )
                )
            )
        )
    }

    @Test
    fun sheetShowsSectionsAndEmitsEveryConstraintAction() {
        val selected = sampleSelectedCourses()
        val constraints = PlannerConstraints(
            blockedSlots = listOf(BlockedSlot(0, "08:00", "10:00")),
            bannedInstructors = setOf("رضایی"),
            preferredInstructors = setOf("احمدی"),
            lockedGroups = mapOf(10L to 101L),
            maxDaysPerWeek = 4
        )
        val events = mutableListOf<String>()

        composeTestRule.setContent {
            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
                MyApplicationTheme {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(MaterialTheme.colorScheme.background)
                    ) {
                        PlannerConstraintsSheet(
                            constraints = constraints,
                            selectedCourses = selected,
                            onAddBlockedSlot = { day, start, end -> events.add("addBlocked:$day:$start:$end") },
                            onRemoveBlockedSlot = { slot -> events.add("removeBlocked:${slot.dayOfWeek}:${slot.startTime}") },
                            onSetLockedGroup = { courseId, sectionId -> events.add("lock:$courseId:$sectionId") },
                            onClearLockedGroup = { courseId -> events.add("unlock:$courseId") },
                            onSetInstructorBanned = { name, banned -> events.add("ban:$name:$banned") },
                            onSetInstructorPreferred = { name, preferred -> events.add("prefer:$name:$preferred") },
                            onSetMaxDaysPerWeek = { days -> events.add("maxDays:$days") },
                            onClearAll = { events.add("clearAll") },
                            onDismiss = { events.add("dismiss") }
                        )
                    }
                }
            }
        }
        composeTestRule.waitForIdle()
        val context = ApplicationProvider.getApplicationContext<Context>()

        // Sheet root and active chips are rendered.
        composeTestRule.onNodeWithTag("planner_constraints_sheet").assertIsDisplayed()
        val removePreferred = context.getString(
            R.string.planner_constraints_remove,
            context.getString(R.string.planner_constraints_preferred_chip, "احمدی")
        )
        composeTestRule.onNodeWithContentDescription(removePreferred).performClick()

        // Locked group chip for the already locked group removes the lock.
        composeTestRule.onNodeWithTag("constraints_locked_course_10_section_101")
            .performScrollTo()
            .performClick()
        // Clicking an unlocked group locks it.
        composeTestRule.onNodeWithTag("constraints_locked_course_10_section_102")
            .performScrollTo()
            .performClick()

        // Blocked slot: pick Tuesday, adjust times, add.
        composeTestRule.onNodeWithTag("constraints_day_chip_3")
            .performScrollTo()
            .performClick()
        composeTestRule.onNodeWithTag("constraints_blocked_start")
            .performScrollTo()
            .performTextReplacement("14:00")
        composeTestRule.onNodeWithTag("constraints_blocked_end")
            .performScrollTo()
            .performTextReplacement("16:30")
        composeTestRule.onNodeWithTag("constraints_add_blocked")
            .performScrollTo()
            .performClick()

        // Banned and preferred instructor inputs.
        composeTestRule.onNodeWithTag("constraints_ban_input")
            .performScrollTo()
            .performTextReplacement("دکتر حسنی")
        composeTestRule.onNodeWithTag("constraints_add_ban")
            .performScrollTo()
            .performClick()
        composeTestRule.onNodeWithTag("constraints_prefer_input")
            .performScrollTo()
            .performTextReplacement("استاد کاظمی")
        composeTestRule.onNodeWithTag("constraints_add_prefer")
            .performScrollTo()
            .performClick()

        // Max days chips.
        composeTestRule.onNodeWithTag("constraints_max_days_3")
            .performScrollTo()
            .performClick()
        composeTestRule.onNodeWithTag("constraints_max_days_none")
            .performScrollTo()
            .performClick()

        // Clear all and done.
        composeTestRule.onNodeWithText(context.getString(R.string.planner_constraints_clear_all))
            .performScrollTo()
            .performClick()
        composeTestRule.onNodeWithTag("constraints_done")
            .performScrollTo()
            .performClick()

        assertTrue(events.contains("prefer:احمدی:false"))
        assertTrue(events.contains("unlock:10"))
        assertTrue(events.contains("lock:10:102"))
        assertTrue(events.contains("addBlocked:3:14:00:16:30"))
        assertTrue(events.contains("ban:دکتر حسنی:true"))
        assertTrue(events.contains("prefer:استاد کاظمی:true"))
        assertTrue(events.contains("maxDays:3"))
        assertTrue(events.contains("maxDays:null"))
        assertTrue(events.contains("clearAll"))
        assertTrue(events.contains("dismiss"))
    }

    @Test
    fun categorizedSheetExposesNewTimeDayGapAndDailyWorkloadControls() {
        val events = mutableListOf<String>()
        composeTestRule.setContent {
            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
                MyApplicationTheme {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(MaterialTheme.colorScheme.background)
                    ) {
                        PlannerConstraintsSheet(
                            constraints = PlannerConstraints(),
                            selectedCourses = emptyList(),
                            onAddBlockedSlot = { _, _, _ -> },
                            onRemoveBlockedSlot = { },
                            onSetLockedGroup = { _, _ -> },
                            onClearLockedGroup = { },
                            onSetInstructorBanned = { _, _ -> },
                            onSetInstructorPreferred = { _, _ -> },
                            onSetMaxDaysPerWeek = { },
                            onClearAll = { },
                            onDismiss = { },
                            onSetEarliestStart = { events.add("earliest:$it") },
                            onSetLatestEnd = { events.add("latest:$it") },
                            onSetUnavailableDay = { day, value -> events.add("unavailable:$day:$value") },
                            onSetPreferredDay = { day, value -> events.add("preferred:$day:$value") },
                            onSetAvoidedDay = { day, value -> events.add("avoided:$day:$value") },
                            onAddPreferredFreeSlot = { day, start, end ->
                                events.add("free:$day:$start:$end")
                            },
                            onRemovePreferredFreeSlot = { },
                            onSetMaxClassesPerDay = { events.add("maxClasses:$it") },
                            onSetPreferredClassesPerDay = { events.add("preferredClasses:$it") },
                            onSetMaxDailyCredits = { events.add("maxCredits:$it") },
                            onSetBalanceDailyLoad = { events.add("balance:$it") },
                            onSetMaxGapMinutes = { events.add("maxGap:$it") },
                            onSetPreferConsecutiveClasses = { events.add("consecutive:$it") },
                            onSetPreferShorterWaits = { events.add("shorterWaits:$it") },
                            onSetMaxLongGapsPerDay = { events.add("longGaps:$it") }
                        )
                    }
                }
            }
        }
        composeTestRule.waitForIdle()

        // All five categories exist and are expanded by default.
        listOf(
            "constraints_category_time",
            "constraints_category_days",
            "constraints_category_gap",
            "constraints_category_daily",
            "constraints_category_personal"
        ).forEach { tag -> composeTestRule.onNodeWithTag(tag).performScrollTo().assertExists() }

        // Time window
        composeTestRule.onNodeWithTag("constraints_earliest_input")
            .performScrollTo()
            .performTextReplacement("09:30")
        composeTestRule.onNodeWithTag("constraints_earliest_apply")
            .performScrollTo()
            .performClick()
        composeTestRule.onNodeWithTag("constraints_latest_input")
            .performScrollTo()
            .performTextReplacement("17:00")
        composeTestRule.onNodeWithTag("constraints_latest_apply")
            .performScrollTo()
            .performClick()

        // Days: hard unavailable + soft preferred/avoided
        composeTestRule.onNodeWithTag("constraints_unavailable_day_5")
            .performScrollTo()
            .performClick()
        composeTestRule.onNodeWithTag("constraints_preferred_day_2")
            .performScrollTo()
            .performClick()
        composeTestRule.onNodeWithTag("constraints_avoided_day_0")
            .performScrollTo()
            .performClick()

        // Gaps & waiting
        composeTestRule.onNodeWithTag("constraints_max_gap_60")
            .performScrollTo()
            .performClick()
        composeTestRule.onNodeWithTag("constraints_long_gaps_1")
            .performScrollTo()
            .performClick()
        composeTestRule.onNodeWithTag("constraints_consecutive_toggle")
            .performScrollTo()
            .performClick()
        composeTestRule.onNodeWithTag("constraints_shorter_waits_toggle")
            .performScrollTo()
            .performClick()
        composeTestRule.onNodeWithTag("constraints_free_day_3")
            .performScrollTo()
            .performClick()
        composeTestRule.onNodeWithTag("constraints_free_start")
            .performScrollTo()
            .performTextReplacement("10:00")
        composeTestRule.onNodeWithTag("constraints_free_end")
            .performScrollTo()
            .performTextReplacement("12:00")
        composeTestRule.onNodeWithTag("constraints_add_free")
            .performScrollTo()
            .performClick()

        // Daily workload
        composeTestRule.onNodeWithTag("constraints_max_classes_2")
            .performScrollTo()
            .performClick()
        composeTestRule.onNodeWithTag("constraints_preferred_classes_1")
            .performScrollTo()
            .performClick()
        composeTestRule.onNodeWithTag("constraints_max_credits_6")
            .performScrollTo()
            .performClick()
        composeTestRule.onNodeWithTag("constraints_balance_toggle")
            .performScrollTo()
            .performClick()

        assertTrue(events.contains("earliest:09:30"))
        assertTrue(events.contains("latest:17:00"))
        assertTrue(events.contains("unavailable:5:true"))
        assertTrue(events.contains("preferred:2:true"))
        assertTrue(events.contains("avoided:0:true"))
        assertTrue(events.contains("maxGap:60"))
        assertTrue(events.contains("longGaps:1"))
        assertTrue(events.contains("consecutive:true"))
        assertTrue(events.contains("shorterWaits:true"))
        assertTrue(events.contains("free:3:10:00:12:00"))
        assertTrue(events.contains("maxClasses:2"))
        assertTrue(events.contains("preferredClasses:1"))
        assertTrue(events.contains("maxCredits:6"))
        assertTrue(events.contains("balance:true"))

        // A category header collapses and re-expands its body.
        composeTestRule.onNodeWithTag("constraints_category_gap")
            .performScrollTo()
            .performSemanticsAction(SemanticsActions.OnClick)
        composeTestRule.onNodeWithTag("constraints_max_gap_60").assertDoesNotExist()
        composeTestRule.onNodeWithTag("constraints_category_gap")
            .performScrollTo()
            .performSemanticsAction(SemanticsActions.OnClick)
        composeTestRule.onNodeWithTag("constraints_max_gap_60").assertExists()
    }

    @Test
    fun plannerScreenShowsBadgeAndOpensConstraintsSheet() {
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
        viewModel = CoursePlannerViewModel(
            application = ApplicationProvider.getApplicationContext<Application>(),
            repository = repository,
            preferencesManager = PreferencesManager(context)
        )
        collectorScope = CoroutineScope(SupervisorJob() + Dispatchers.Unconfined)
        collectorScope.launch {
            launch { viewModel.coursesWithSections.collect { } }
            launch { viewModel.allSections.collect { } }
            launch { viewModel.enrolledSections.collect { } }
            launch { viewModel.userPreferences.collect { } }
            launch { viewModel.optimizationPreference.collect { } }
            launch { viewModel.plannerConstraints.collect { } }
        }
        kotlinx.coroutines.runBlocking {
            repository.addManualCourse(
                Course(code = "MATH101", name = "ریاضی ۱", credits = 3, isSelectedForGeneration = true),
                CourseSection(courseId = 0, sectionCode = "01", instructor = "دکتر مریم احمدی"),
                listOf(
                    ClassSession(
                        sectionId = 0,
                        dayOfWeek = 0,
                        startTime = "10:00",
                        endTime = "12:00"
                    )
                )
            )
        }

        composeTestRule.setContent {
            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
                MyApplicationTheme {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(MaterialTheme.colorScheme.background)
                    ) {
                        ScheduleScreen(viewModel = viewModel)
                    }
                }
            }
        }
        composeTestRule.waitForIdle()

        // No badge while there are no active constraints.
        composeTestRule.onNodeWithTag("planner_constraints_button_badge", useUnmergedTree = true)
            .assertDoesNotExist()

        composeTestRule.onNodeWithTag("planner_constraints_button")
            .performScrollTo()
            .performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("planner_constraints_sheet").assertIsDisplayed()

        // Add a max-days constraint through the sheet; state persists to ViewModel.
        composeTestRule.onNodeWithTag("constraints_max_days_3")
            .performScrollTo()
            .performClick()
        composeTestRule.waitUntil(5_000) {
            viewModel.plannerConstraints.value.maxDaysPerWeek == 3
        }
        composeTestRule.onNodeWithTag("constraints_done")
            .performScrollTo()
            .performClick()
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithTag("planner_constraints_button_badge", useUnmergedTree = true)
            .assertIsDisplayed()
        composeTestRule.onNodeWithTag("generate_schedules_button").performScrollTo()
        composeTestRule.onNodeWithTag("generate_schedules_badge", useUnmergedTree = true)
            .assertIsDisplayed()
        assertEquals(1, viewModel.plannerConstraints.value.activeConstraintCount)
    }
}
