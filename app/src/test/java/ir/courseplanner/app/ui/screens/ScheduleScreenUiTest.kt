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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import ir.courseplanner.app.R
import ir.courseplanner.app.data.local.AppDatabase
import ir.courseplanner.app.data.model.ClassSession
import ir.courseplanner.app.data.model.Course
import ir.courseplanner.app.data.model.CourseSection
import ir.courseplanner.app.data.preferences.PreferencesManager
import ir.courseplanner.app.data.repository.CourseRepository
import ir.courseplanner.app.engine.OptimizationPreference
import ir.courseplanner.app.engine.ScheduleEngine
import ir.courseplanner.app.ui.AppDestination
import ir.courseplanner.app.ui.CoursePlannerViewModel
import ir.courseplanner.app.ui.presentation.courses.CoursesEvent
import ir.courseplanner.app.ui.cancelForTest
import ir.courseplanner.app.ui.theme.MyApplicationTheme
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import kotlinx.coroutines.withTimeout
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * Compose/Robolectric acceptance tests for the redesigned Schedule Builder
 * screen: full mobile RTL flow (Scenario K), save preview/overwrite
 * confirmation, no-valid-schedule diagnosis, target selection, manual
 * adjustment, explanation sheet, and soft preference trade-offs.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w411dp-h891dp-mdpi")
@kotlin.OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)
class ScheduleScreenUiTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    private lateinit var db: AppDatabase
    private lateinit var repository: CourseRepository
    private lateinit var viewModel: CoursePlannerViewModel
    private lateinit var collectorScope: CoroutineScope

    @Before
    fun setUp() {
        Dispatchers.setMain(UnconfinedTestDispatcher())
        val context = ApplicationProvider.getApplicationContext<Context>()
        db = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        repository = CourseRepository(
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
            launch { viewModel.generationState.collect { } }
            launch { viewModel.scheduleUiState.collect { } }
        }
    }

    @After
    fun tearDown() {
        if (::collectorScope.isInitialized) collectorScope.cancel()
        if (::viewModel.isInitialized) viewModel.cancelForTest()
        if (::db.isInitialized) db.close()
        Dispatchers.resetMain()
    }

    private fun seedCourse(
        code: String,
        name: String,
        credits: Int = 3,
        selected: Boolean = true,
        sections: List<Pair<String, List<Pair<Int, Pair<String, String>>>>>,
        instructor: String = "استاد"
    ): Long = runBlocking {
        val courseId = db.courseDao().insertCourse(
            Course(code = code, name = name, credits = credits, isSelectedForGeneration = selected)
        )
        sections.forEach { (sectionCode, sessions) ->
            val sectionId = db.sectionDao().insertSection(
                CourseSection(courseId = courseId, sectionCode = sectionCode, instructor = instructor)
            )
            sessions.forEach { (day, times) ->
                db.sectionDao().insertSession(
                    ClassSession(
                        sectionId = sectionId,
                        dayOfWeek = day,
                        startTime = times.first,
                        endTime = times.second
                    )
                )
            }
        }
        courseId
    }

    private fun awaitWarm(expectedCourses: Int) {
        runBlocking {
            withTimeout(10_000) { viewModel.coursesWithSections.first { it.size == expectedCourses } }
            withTimeout(10_000) { viewModel.scheduleUiState.first { !it.isLoading } }
        }
    }

    private fun setContent() {
        composeTestRule.setContent {
            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
                MyApplicationTheme {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(MaterialTheme.colorScheme.background)
                            .testTag("schedule_host")
                    ) {
                        ScheduleScreen(viewModel = viewModel)
                    }
                }
            }
        }
        composeTestRule.waitForIdle()
    }

    private fun clickTag(tag: String, scroll: Boolean = true) {
        val node = composeTestRule.onNodeWithTag(tag)
        if (scroll) node.performScrollTo()
        node.performSemanticsAction(SemanticsActions.OnClick)
    }

    private fun awaitGenerated() {
        composeTestRule.waitUntil(10_000) {
            val state = viewModel.generationState.value
            state.isGenerated && !viewModel.isGenerating.value
        }
        composeTestRule.waitForIdle()
    }

    private fun assertInsideHost(tag: String, scroll: Boolean = true) {
        val node = composeTestRule.onNodeWithTag(tag)
        if (scroll) node.performScrollTo()
        val bounds = node.fetchSemanticsNode().boundsInRoot
        val host = composeTestRule.onNodeWithTag("schedule_host").fetchSemanticsNode().boundsInRoot
        assertTrue(
            "$tag overflows left: ${bounds.left} < ${host.left}",
            bounds.left >= host.left - 1f
        )
        assertTrue(
            "$tag overflows right: ${bounds.right} > ${host.right}",
            bounds.right <= host.right + 1f
        )
    }

    private fun awaitSheetGone(tag: String) {
        composeTestRule.waitUntil(5_000) {
            composeTestRule.onAllNodesWithTag(tag, useUnmergedTree = true)
                .fetchSemanticsNodes().isEmpty()
        }
    }

    // ---------------------------------------------------------------- Scenario K

    @Test
    @Config(sdk = [34], qualifiers = "w320dp-h640dp-mdpi")
    fun `scenario K narrow RTL flow keeps controls in bounds and covers generate compare explain adjust preview save`() {
        val mathId = seedCourse(
            "MATH101", "ریاضی ۱",
            sections = listOf(
                "01" to listOf(0 to ("08:00" to "10:00")),
                "02" to listOf(1 to ("10:00" to "12:00")),
                "03" to listOf(0 to ("13:00" to "15:00"))
            ),
            instructor = "دکتر مریم احمدی"
        )
        val physicsId = seedCourse(
            "PHYS101", "فیزیک ۱",
            sections = listOf("01" to listOf(0 to ("10:00" to "12:00"))),
            instructor = "استاد علی رضایی"
        )
        val missingId = seedCourse("NOSEC101", "درس بدون گروه", sections = emptyList())
        seedCourse(
            "ART101", "هنر", credits = 2, selected = false,
            sections = listOf("01" to listOf(2 to ("08:00" to "10:00")))
        )
        runBlocking {
            viewModel.setAvoidedDay(0, true)
            withTimeout(10_000) { repository.plannerConstraints.first { it.avoidedDays == setOf(0) } }
        }
        awaitWarm(4)
        setContent()

        // Default state is a compact collapsed picker: no course rows are
        // rendered until the user opens it.
        assertTrue(
            composeTestRule.onAllNodesWithTag("schedule_target_row_$mathId")
                .fetchSemanticsNodes().isEmpty()
        )
        composeTestRule.onNodeWithTag("schedule_targets_open_button").assertExists()

        // Every primary setup control stays within the 320dp RTL viewport.
        assertInsideHost("schedule_summary_config")
        assertInsideHost("schedule_targets_summary")
        assertInsideHost("schedule_targets_missing_notice")
        assertInsideHost("schedule_targets_open_button")
        assertInsideHost("strategy_BALANCED")
        assertInsideHost("strategy_MIN_GAPS")
        assertInsideHost("planner_constraints_button")
        assertInsideHost("generate_schedules_button")

        // Opening the picker reveals compact rows inside the bounded panel.
        clickTag("schedule_targets_open_button")
        composeTestRule.waitForIdle()
        assertInsideHost("schedule_target_row_$mathId")
        composeTestRule.onNodeWithTag("schedule_targets_search_input").assertExists()

        // Courses without groups are clearly flagged and explained.
        composeTestRule.onNodeWithTag("schedule_targets_list")
            .performScrollToNode(hasTestTag("schedule_target_no_groups_$missingId"))
        composeTestRule.onNodeWithTag("schedule_target_no_groups_$missingId", useUnmergedTree = true)
            .assertExists()
        assertTrue(
            composeTestRule.onAllNodesWithText("درس بدون گروه", substring = true)
                .fetchSemanticsNodes().isNotEmpty()
        )

        // Available groups toggle reveals the real groups for a course.
        composeTestRule.onNodeWithTag("schedule_targets_list")
            .performScrollToNode(hasTestTag("schedule_targets_groups_toggle_$mathId"))
        composeTestRule.onNodeWithTag("schedule_targets_groups_toggle_$mathId")
            .performSemanticsAction(SemanticsActions.OnClick)
        composeTestRule.waitForIdle()
        assertTrue(
            composeTestRule.onAllNodesWithText("دکتر مریم احمدی", substring = true)
                .fetchSemanticsNodes().isNotEmpty()
        )

        // Exclude the unschedulable course in the picker before generating;
        // this only changes the runtime selection, never the persisted
        // «در برنامه‌ساز» eligibility flag.
        composeTestRule.onNodeWithTag("schedule_targets_list")
            .performScrollToNode(hasTestTag("schedule_target_toggle_$missingId"))
        composeTestRule.onNodeWithTag("schedule_target_toggle_$missingId")
            .performSemanticsAction(SemanticsActions.OnClick)
        composeTestRule.waitUntil(5_000) {
            missingId !in viewModel.scheduleUiState.value.selectedCourseIds
        }
        assertTrue(
            viewModel.coursesWithSections.value
                .first { it.course.id == missingId }.course.isSelectedForGeneration
        )
        clickTag("schedule_targets_close_button")
        composeTestRule.waitForIdle()
        assertTrue(
            composeTestRule.onAllNodesWithTag("schedule_target_row_$mathId")
                .fetchSemanticsNodes().isEmpty()
        )

        // Select a strategy; the selection is persisted in state.
        clickTag("strategy_MIN_GAPS")
        composeTestRule.waitUntil(5_000) {
            viewModel.optimizationPreference.value == OptimizationPreference.MIN_GAPS
        }

        // Generate; progress/success state renders real alternatives.
        clickTag("generate_schedules_button")
        awaitGenerated()
        val generated = viewModel.generationState.value
        assertTrue(generated.combinations.isNotEmpty())
        val optionCount = generated.combinations.size
        assertTrue(optionCount >= 2)
        assertInsideHost("schedule_results_subtitle")
        assertInsideHost("schedule_soft_tradeoff_notice")
        composeTestRule.onNodeWithTag("schedule_soft_tradeoff_notice").assertExists()
        assertInsideHost("schedule_comparison_strip")
        assertInsideHost("schedule_selected_option")
        assertInsideHost("schedule_option_metrics")
        assertInsideHost("schedule_option_timetable")
        assertInsideHost("schedule_option_labels")

        // Switch alternative through the next arrow, then back, without losing config.
        val nextDesc = ApplicationProvider.getApplicationContext<Context>()
            .getString(R.string.schedule_option_next)
        composeTestRule.onNodeWithContentDescription(nextDesc).performScrollTo()
            .performSemanticsAction(SemanticsActions.OnClick)
        composeTestRule.waitUntil(5_000) {
            viewModel.generationState.value.currentIndex == 1
        }
        assertEquals(OptimizationPreference.MIN_GAPS, viewModel.optimizationPreference.value)
        assertEquals(setOf(0), viewModel.plannerConstraints.value.avoidedDays)
        val prevDesc = ApplicationProvider.getApplicationContext<Context>()
            .getString(R.string.schedule_option_prev)
        composeTestRule.onNodeWithContentDescription(prevDesc).performScrollTo()
            .performSemanticsAction(SemanticsActions.OnClick)
        composeTestRule.waitUntil(5_000) {
            viewModel.generationState.value.currentIndex == 0
        }

        // Explanation sheet opens with real reasons and closes.
        clickTag("schedule_option_why_button")
        composeTestRule.waitUntil(5_000) {
            composeTestRule.onAllNodesWithTag("schedule_explanation_sheet", useUnmergedTree = true)
                .fetchSemanticsNodes().isNotEmpty()
        }
        composeTestRule.onNodeWithTag("schedule_explanation_sheet", useUnmergedTree = true)
            .assertExists()
        composeTestRule.onNodeWithTag("schedule_explanation_close_button")
            .performScrollTo()
            .performSemanticsAction(SemanticsActions.OnClick)
        awaitSheetGone("schedule_explanation_sheet")

        // Manual group adjustment: switch math to a different valid group.
        val currentState = viewModel.generationState.value
        val currentScored = currentState.combinations[currentState.currentIndex]
        val currentMathId = currentScored.schedule.first { it.course.id == mathId }.section.id
        val allDetails = runBlocking { repository.getAllSectionsWithDetailsOnce() }
        val mathSections = allDetails.filter { it.course.id == mathId }
        val validAlternative = mathSections.first { candidate ->
            candidate.section.id != currentMathId &&
                ScheduleEngine.validateSchedule(
                    currentScored.schedule.map { section ->
                        if (section.course.id == mathId) candidate else section
                    },
                    viewModel.plannerConstraints.value
                ).isEmpty()
        }
        val beforeSnapshot = "index=${currentState.currentIndex} mathId=$currentMathId(" +
            "${currentScored.schedule.first { it.course.id == mathId }.section.sectionCode})"
        clickTag("schedule_adjust_toggle")
        composeTestRule.onNodeWithTag("schedule_option_adjust_panel").assertExists()
        composeTestRule.onNodeWithTag(
            "schedule_adjust_course_${mathId}_section_${validAlternative.section.id}"
        ).performScrollTo().performClick()
        var adjusted = false
        val adjustDeadline = System.currentTimeMillis() + 8_000
        while (!adjusted && System.currentTimeMillis() < adjustDeadline) {
            composeTestRule.waitForIdle()
            Thread.sleep(25)
            val state = viewModel.generationState.value
            val scored = state.combinations.getOrNull(state.currentIndex)
            adjusted = scored?.schedule?.any {
                it.course.id == mathId && it.section.id == validAlternative.section.id
            } == true
        }
        val afterState = viewModel.generationState.value
        val afterScored = afterState.combinations.getOrNull(afterState.currentIndex)
        assertTrue(
            "manual adjust did not apply (message=${viewModel.userMessage.value}, " +
                "before=[$beforeSnapshot], altId=${validAlternative.section.id}(" +
                "${validAlternative.section.sectionCode}), afterIndex=${afterState.currentIndex}, " +
                "after=${afterScored?.schedule?.map { "${it.course.code}:${it.section.sectionCode}:${it.section.id}" }})",
            adjusted
        )
        composeTestRule.waitForIdle()
        assertTrue(
            viewModel.generationState.value.combinations.first().tags.contains("ویرایش دستی")
        )

        // Save preview shows the exact schedule and writes only after confirmation.
        clickTag("apply_generated_schedule_button")
        composeTestRule.waitUntil(5_000) {
            viewModel.scheduleUiState.value.pendingApply != null
        }
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("schedule_apply_sheet", useUnmergedTree = true)
            .assertExists()
        composeTestRule.onNodeWithTag("schedule_apply_first_time").assertExists()
        composeTestRule.onNodeWithTag("schedule_apply_group_line_$mathId", useUnmergedTree = true)
            .assertExists()
        val preview = viewModel.scheduleUiState.value.pendingApply!!
        val expectedIds = preview.schedule.map { it.section.id }.sorted()
        assertTrue(runBlocking { db.sectionDao().getEnrolledSectionsOnce() }.isEmpty())

        clickTag("apply_confirm_button")
        composeTestRule.waitUntil(10_000) {
            viewModel.enrolledSections.value.isNotEmpty()
        }
        assertEquals(
            expectedIds,
            runBlocking { db.sectionDao().getEnrolledSectionsOnce() }.map { it.section.id }.sorted()
        )
        assertEquals(AppDestination.HOME, viewModel.currentDestination.value)
        assertNull(viewModel.scheduleUiState.value.pendingApply)
    }

    // ---------------------------------------------------------------- Scenario J (UI)

    @Test
    fun `scenario J overwrite warning is shown and cancel keeps the active timetable untouched`() {
        val mathId = seedCourse(
            "MATH101", "ریاضی ۱",
            sections = listOf(
                "01" to listOf(0 to ("08:00" to "10:00")),
                "02" to listOf(1 to ("10:00" to "12:00"))
            )
        )
        seedCourse(
            "PHYS101", "فیزیک ۱",
            sections = listOf("01" to listOf(2 to ("10:00" to "12:00")))
        )
        val oldMathId = runBlocking {
            val section = db.sectionDao().getSectionsByCourseId(mathId)
                .first { it.sectionCode == "01" }
            db.sectionDao().setSectionEnrolled(section.id, true)
            section.id
        }
        awaitWarm(2)
        setContent()

        clickTag("generate_schedules_button")
        awaitGenerated()
        val state = viewModel.generationState.value
        val targetIndex = state.combinations.indexOfFirst { scored ->
            scored.schedule.any { it.course.id == mathId && it.section.sectionCode == "02" }
        }
        assertTrue("expected alternative using group 02", targetIndex >= 0)
        if (targetIndex > 0) {
            viewModel.selectCombination(targetIndex)
            composeTestRule.waitForIdle()
        }

        clickTag("apply_generated_schedule_button")
        composeTestRule.waitUntil(5_000) {
            viewModel.scheduleUiState.value.pendingApply != null
        }
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("schedule_apply_sheet", useUnmergedTree = true)
            .assertExists()
        composeTestRule.onNodeWithTag("schedule_apply_replace_warning").assertExists()
        assertTrue(
            composeTestRule.onAllNodesWithText("ریاضی ۱", substring = true)
                .fetchSemanticsNodes().isNotEmpty()
        )
        // Requesting the preview never writes to the active timetable.
        assertEquals(
            listOf(oldMathId),
            runBlocking { db.sectionDao().getEnrolledSectionsOnce() }.map { it.section.id }
        )

        clickTag("apply_cancel_button")
        awaitSheetGone("schedule_apply_sheet")
        assertNull(viewModel.scheduleUiState.value.pendingApply)
        assertEquals(
            listOf(oldMathId),
            runBlocking { db.sectionDao().getEnrolledSectionsOnce() }.map { it.section.id }
        )

        // Confirming replaces the old group of the covered course.
        clickTag("apply_generated_schedule_button")
        composeTestRule.waitUntil(5_000) {
            viewModel.scheduleUiState.value.pendingApply != null
        }
        composeTestRule.waitForIdle()
        clickTag("apply_confirm_button")
        composeTestRule.waitUntil(10_000) {
            viewModel.enrolledSections.value.any { it.course.code == "PHYS101" }
        }
        val after = runBlocking { db.sectionDao().getEnrolledSectionsOnce() }
        assertFalse(after.any { it.section.id == oldMathId })
        assertTrue(after.any { it.course.id == mathId && it.section.sectionCode == "02" })
        assertTrue(after.any { it.course.code == "PHYS101" })
    }

    // ---------------------------------------------------------------- No valid schedule

    @Test
    fun `impossible hard constraints render diagnosis and open the constraints editor`() {
        seedCourse("MATH101", "ریاضی ۱", sections = listOf("01" to listOf(0 to ("08:00" to "10:00"))))
        seedCourse("PHYS101", "فیزیک ۱", sections = listOf("01" to listOf(1 to ("08:00" to "10:00"))))
        runBlocking {
            viewModel.setMaxDaysPerWeek(1)
            withTimeout(10_000) { repository.plannerConstraints.first { it.maxDaysPerWeek == 1 } }
        }
        awaitWarm(2)
        setContent()

        clickTag("generate_schedules_button")
        awaitGenerated()
        assertTrue(viewModel.generationState.value.combinations.isEmpty())
        assertNotNull(viewModel.generationState.value.diagnosis)

        composeTestRule.onNodeWithTag("schedule_empty_state").performScrollTo().assertIsDisplayed()
        composeTestRule.onNodeWithTag("schedule_empty_message").assertExists()
        assertInsideHost("schedule_empty_hard_limits")
        assertInsideHost("schedule_empty_suggestions")

        // Edit constraints opens the categorized sheet; done closes it.
        clickTag("schedule_empty_edit_constraints")
        composeTestRule.waitUntil(5_000) {
            composeTestRule.onAllNodesWithTag("planner_constraints_sheet", useUnmergedTree = true)
                .fetchSemanticsNodes().isNotEmpty()
        }
        composeTestRule.onNodeWithTag("planner_constraints_sheet", useUnmergedTree = true)
            .assertExists()
        composeTestRule.onNodeWithTag("constraints_category_time", useUnmergedTree = true)
            .assertExists()
        clickTag("constraints_done")
        awaitSheetGone("planner_constraints_sheet")

        // Retry re-runs the search and keeps the explanation visible.
        clickTag("schedule_empty_retry")
        awaitGenerated()
        composeTestRule.onNodeWithTag("schedule_empty_state").performScrollTo().assertIsDisplayed()
    }

    // ---------------------------------------------------------------- Targets & soft trade-offs

    @Test
    fun `target toggles select all and deselect all update results and generate state`() {
        val mathId = seedCourse(
            "MATH101", "ریاضی ۱",
            sections = listOf("01" to listOf(0 to ("08:00" to "10:00")))
        )
        val physicsId = seedCourse(
            "PHYS101", "فیزیک ۱",
            sections = listOf("01" to listOf(1 to ("10:00" to "12:00")))
        )
        awaitWarm(2)
        setContent()

        clickTag("generate_schedules_button")
        awaitGenerated()
        assertEquals(
            setOf(mathId, physicsId),
            viewModel.generationState.value.combinations.first().schedule.map { it.course.id }.toSet()
        )

        // Open the picker; excluding one course updates runtime selection and
        // re-runs the generator while persisted eligibility stays intact.
        clickTag("schedule_targets_open_button")
        composeTestRule.waitForIdle()
        clickTag("schedule_target_toggle_$mathId")
        composeTestRule.waitUntil(10_000) {
            val state = viewModel.generationState.value
            state.isGenerated && !viewModel.isGenerating.value &&
                state.combinations.isNotEmpty() &&
                state.combinations.all { scored ->
                    scored.schedule.none { it.course.id == mathId }
                }
        }
        assertEquals(setOf(physicsId), viewModel.scheduleUiState.value.selectedCourseIds)
        assertTrue(
            viewModel.coursesWithSections.value.first { it.course.id == mathId }
                .course.isSelectedForGeneration
        )

        // Deselect all disables generation and explains why.
        clickTag("schedule_deselect_all")
        composeTestRule.waitUntil(10_000) {
            viewModel.scheduleUiState.value.selectedCourseIds.isEmpty()
        }
        composeTestRule.waitUntil(10_000) {
            val state = viewModel.generationState.value
            state.isGenerated && !viewModel.isGenerating.value && state.combinations.isEmpty()
        }
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("schedule_generate_needs_course").performScrollTo()
            .assertExists()
        assertTrue(viewModel.coursesWithSections.value.all { it.course.isSelectedForGeneration })

        // Select all restores both and regenerates when a result was showing.
        clickTag("schedule_select_all")
        composeTestRule.waitUntil(10_000) {
            viewModel.scheduleUiState.value.selectedCourseIds == setOf(mathId, physicsId)
        }
        composeTestRule.waitUntil(10_000) {
            val state = viewModel.generationState.value
            state.isGenerated && !viewModel.isGenerating.value &&
                state.combinations.any { scored ->
                    scored.schedule.map { it.course.id }.toSet() == setOf(mathId, physicsId)
                }
        }
    }

    @Test
    fun `soft preference violation keeps valid schedules visible with trade-off notice`() {
        seedCourse(
            "MATH101", "ریاضی ۱",
            sections = listOf(
                "01" to listOf(0 to ("08:00" to "10:00")),
                "02" to listOf(0 to ("13:00" to "15:00"))
            )
        )
        seedCourse(
            "PHYS101", "فیزیک ۱",
            sections = listOf("01" to listOf(0 to ("10:00" to "12:00")))
        )
        runBlocking {
            viewModel.setMaxGapMinutes(30)
            viewModel.setAvoidedDay(0, true)
            withTimeout(10_000) {
                repository.plannerConstraints.first {
                    it.maxGapMinutes == 30 && it.avoidedDays == setOf(0)
                }
            }
        }
        awaitWarm(2)
        setContent()

        clickTag("generate_schedules_button")
        awaitGenerated()
        val state = viewModel.generationState.value
        assertTrue(state.isComplete)
        assertEquals(2, state.combinations.size)
        assertTrue(
            state.combinations.all { scored ->
                scored.softViolations.any { it.kind == ir.courseplanner.app.engine.SoftPreferenceKind.AVOIDED_DAY }
            }
        )
        composeTestRule.onNodeWithTag("schedule_soft_tradeoff_notice").performScrollTo()
            .assertIsDisplayed()
        composeTestRule.onNodeWithTag("schedule_option_soft_violations").performScrollTo()
            .assertExists()
        assertInsideHost("schedule_option_soft_violations")
    }

    // ---------------------------------------------------------------- Picker A–F

    @Test
    fun `picker collapsed by default searches name code instructor and preserves selection across close reopen`() {
        val mathId = seedCourse(
            "MATH101", "ریاضی ۱",
            sections = listOf("01" to listOf(0 to ("08:00" to "10:00"))),
            instructor = "دکتر مریم احمدی"
        )
        val physicsId = seedCourse(
            "PHYS101", "فیزیک ۱",
            sections = listOf("01" to listOf(1 to ("10:00" to "12:00"))),
            instructor = "استاد علی رضایی"
        )
        val artId = seedCourse(
            "ART101", "هنر", credits = 2, selected = false,
            sections = listOf("01" to listOf(2 to ("08:00" to "10:00"))),
            instructor = "استاد هنر"
        )
        awaitWarm(3)
        withTimeoutSync { viewModel.scheduleUiState.value.selectedCourseIds == setOf(mathId, physicsId) }
        setContent()

        // A: collapsed by default — no list, no search field, compact summary.
        composeTestRule.onNodeWithTag("schedule_targets_open_button").assertExists()
        composeTestRule.onNodeWithTag("schedule_targets_summary")
            .assertTextContains("۲ درس انتخاب‌شده · ۶ واحد", substring = true)
        assertTrue(
            composeTestRule.onAllNodesWithTag("schedule_targets_search_input")
                .fetchSemanticsNodes().isEmpty()
        )
        assertTrue(
            composeTestRule.onAllNodesWithTag("schedule_target_row_$mathId")
                .fetchSemanticsNodes().isEmpty()
        )

        // B: open picker and search by course name, code and instructor.
        clickTag("schedule_targets_open_button")
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("schedule_targets_search_input").assertExists()
        composeTestRule.onNodeWithTag("schedule_targets_list").assertExists()

        composeTestRule.onNodeWithTag("schedule_targets_search_input").performTextReplacement("ریاضی")
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("schedule_target_row_$mathId").assertExists()
        assertTrue(
            composeTestRule.onAllNodesWithTag("schedule_target_row_$physicsId")
                .fetchSemanticsNodes().isEmpty()
        )

        composeTestRule.onNodeWithTag("schedule_targets_search_input").performTextReplacement("PHYS101")
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("schedule_target_row_$physicsId").assertExists()
        assertTrue(
            composeTestRule.onAllNodesWithTag("schedule_target_row_$mathId")
                .fetchSemanticsNodes().isEmpty()
        )

        composeTestRule.onNodeWithTag("schedule_targets_search_input").performTextReplacement("رضایی")
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("schedule_target_row_$physicsId").assertExists()

        composeTestRule.onNodeWithTag("schedule_targets_search_input").performTextReplacement("ناموجود")
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("schedule_targets_empty_search").assertExists()

        clickTag("schedule_targets_search_clear")
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("schedule_target_row_$mathId").assertExists()

        // Ineligible courses stay visible but disabled/unavailable to the picker.
        composeTestRule.onNodeWithTag("schedule_targets_list")
            .performScrollToNode(hasTestTag("schedule_target_toggle_$artId"))
        composeTestRule.onNodeWithTag("schedule_target_toggle_$artId").assertIsNotEnabled()
        composeTestRule.onNodeWithTag("schedule_target_unavailable_$artId", useUnmergedTree = true)
            .assertExists()

        // C/D: selecting/unselecting updates selection and totals immediately.
        composeTestRule.onNodeWithTag("schedule_targets_list")
            .performScrollToNode(hasTestTag("schedule_target_toggle_$physicsId"))
        clickTag("schedule_target_toggle_$physicsId")
        composeTestRule.waitUntil(5_000) {
            viewModel.scheduleUiState.value.selectedCourseIds == setOf(mathId)
        }
        composeTestRule.onNodeWithTag("schedule_targets_summary")
            .assertTextContains("۱ درس انتخاب‌شده · ۳ واحد", substring = true)

        // Selection survives closing and reopening the picker and search changes.
        clickTag("schedule_targets_close_button")
        composeTestRule.waitForIdle()
        assertTrue(
            composeTestRule.onAllNodesWithTag("schedule_target_row_$mathId")
                .fetchSemanticsNodes().isEmpty()
        )
        composeTestRule.onNodeWithTag("schedule_targets_summary")
            .assertTextContains("۱ درس انتخاب‌شده · ۳ واحد", substring = true)
        composeTestRule.onNodeWithTag("schedule_selected_chip_$mathId", useUnmergedTree = true)
            .assertExists()
        assertTrue(
            composeTestRule.onAllNodesWithTag("schedule_selected_chip_$physicsId", useUnmergedTree = true)
                .fetchSemanticsNodes().isEmpty()
        )

        clickTag("schedule_targets_open_button")
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("schedule_targets_search_input").performTextReplacement("فیزیک")
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("schedule_target_row_$physicsId").assertExists()
        assertEquals(setOf(mathId), viewModel.scheduleUiState.value.selectedCourseIds)

        // Re-selecting physics, closing, and removing its chip updates counts.
        clickTag("schedule_target_toggle_$physicsId")
        composeTestRule.waitUntil(5_000) {
            viewModel.scheduleUiState.value.selectedCourseIds == setOf(mathId, physicsId)
        }
        clickTag("schedule_targets_close_button")
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("schedule_selected_chip_remove_$physicsId", useUnmergedTree = true)
            .performSemanticsAction(SemanticsActions.OnClick)
        composeTestRule.waitUntil(5_000) {
            viewModel.scheduleUiState.value.selectedCourseIds == setOf(mathId)
        }
        composeTestRule.onNodeWithTag("schedule_targets_summary")
            .assertTextContains("۱ درس انتخاب‌شده · ۳ واحد", substring = true)
        // Picker selection never enrolls anything into the weekly timetable.
        assertTrue(runBlocking { db.sectionDao().getEnrolledSectionsOnce() }.isEmpty())
    }

    @Test
    fun `eligibility toggle on courses drops the builder selection with a visible notice`() {
        val mathId = seedCourse(
            "MATH101", "ریاضی ۱",
            sections = listOf("01" to listOf(0 to ("08:00" to "10:00")))
        )
        val physicsId = seedCourse(
            "PHYS101", "فیزیک ۱",
            sections = listOf("01" to listOf(1 to ("10:00" to "12:00")))
        )
        awaitWarm(2)
        withTimeoutSync { viewModel.scheduleUiState.value.selectedCourseIds == setOf(mathId, physicsId) }
        setContent()

        clickTag("schedule_targets_open_button")
        composeTestRule.waitForIdle()
        viewModel.onCoursesEvent(CoursesEvent.ToggleCourseSelectedForGeneration(mathId, false))
        composeTestRule.waitUntil(10_000) {
            val state = viewModel.scheduleUiState.value
            state.selectedCourseIds == setOf(physicsId) &&
                state.unavailableSelectionNames.any { it.contains("ریاضی ۱") }
        }
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("schedule_selection_unavailable_notice", useUnmergedTree = true)
            .assertExists()
        assertTrue(
            composeTestRule.onAllNodesWithText("ریاضی ۱", substring = true)
                .fetchSemanticsNodes().isNotEmpty()
        )
        composeTestRule.onNodeWithTag("schedule_targets_list")
            .performScrollToNode(hasTestTag("schedule_target_toggle_$mathId"))
        composeTestRule.onNodeWithTag("schedule_target_toggle_$mathId").assertIsNotEnabled()

        clickTag("schedule_selection_notice_dismiss")
        composeTestRule.waitUntil(5_000) {
            viewModel.scheduleUiState.value.unavailableSelectionNames.isEmpty()
        }
        composeTestRule.waitForIdle()
        assertTrue(
            composeTestRule.onAllNodesWithTag("schedule_selection_unavailable_notice", useUnmergedTree = true)
                .fetchSemanticsNodes().isEmpty()
        )
    }

    @Test
    fun `picker bounds long course lists and virtualizes rows with working search`() {
        val seeded = (0 until 40).map { index ->
            val code = "C%03d".format(index)
            code to seedCourse(
                code, "درس شماره $index",
                sections = listOf("01" to listOf(index % 5 to ("08:00" to "10:00")))
            )
        }
        val firstId = seeded.first().second
        val lastId = seeded.last().second
        awaitWarm(40)
        withTimeoutSync { viewModel.scheduleUiState.value.selectedCourseIds.size == 40 }
        setContent()

        clickTag("schedule_targets_open_button")
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("schedule_target_row_$firstId").assertExists()
        assertTrue(
            "far off-screen rows must not be composed eagerly",
            composeTestRule.onAllNodesWithTag("schedule_target_row_$lastId")
                .fetchSemanticsNodes().isEmpty()
        )
        val listBounds = composeTestRule.onNodeWithTag("schedule_targets_list")
            .fetchSemanticsNode().boundsInRoot
        val maxListHeight = with(composeTestRule.density) { 340.dp.toPx() }
        assertTrue(
            "picker list must stay bounded (was ${listBounds.height}px)",
            listBounds.height <= maxListHeight + 1f
        )

        composeTestRule.onNodeWithTag("schedule_targets_list")
            .performScrollToNode(hasTestTag("schedule_target_row_$lastId"))
        composeTestRule.onNodeWithTag("schedule_target_row_$lastId").assertExists()

        composeTestRule.onNodeWithTag("schedule_targets_search_input").performTextReplacement("C039")
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("schedule_target_row_$lastId").assertExists()
        assertTrue(
            composeTestRule.onAllNodesWithTag("schedule_target_row_$firstId")
                .fetchSemanticsNodes().isEmpty()
        )
    }

    private fun withTimeoutSync(condition: () -> Boolean) {
        val deadline = System.currentTimeMillis() + 10_000
        while (!condition() && System.currentTimeMillis() < deadline) {
            Thread.sleep(20)
        }
        assertTrue("condition not met before timeout", condition())
    }
}
