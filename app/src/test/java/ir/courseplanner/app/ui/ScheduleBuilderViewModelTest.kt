package ir.courseplanner.app.ui

import android.app.Application
import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import ir.courseplanner.app.data.local.AppDatabase
import ir.courseplanner.app.data.model.AttendanceRecord
import ir.courseplanner.app.data.model.AttendanceStatus
import ir.courseplanner.app.data.model.ClassSession
import ir.courseplanner.app.data.model.Course
import ir.courseplanner.app.data.model.CourseSection
import ir.courseplanner.app.data.preferences.PreferencesManager
import ir.courseplanner.app.data.repository.CourseRepository
import ir.courseplanner.app.engine.BlockedSlot
import ir.courseplanner.app.engine.OptimizationPreference
import ir.courseplanner.app.engine.PlannerConstraintType
import ir.courseplanner.app.engine.PlannerConstraints
import ir.courseplanner.app.engine.ScheduleEngine
import ir.courseplanner.app.engine.SoftPreferenceKind
import ir.courseplanner.app.ui.presentation.courses.CoursesEvent
import ir.courseplanner.app.ui.presentation.schedule.ScheduleEvent
import ir.courseplanner.app.ui.presentation.schedule.ScheduleUiState
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.combine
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
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * ViewModel-level acceptance tests for the redesigned Schedule Builder:
 * - Scenario I: save matches the confirmed preview, never auto-saves, no duplicates,
 * - Scenario J: existing timetable overwrite requires explicit confirmation and
 *   preserves unrelated enrollments/attendance,
 * - manual group adjustment (valid + conflicting, naming the conflict),
 * - Scenario H: soft preferences still produce valid schedules with violations,
 * - extended constraint events: validation, persistence, re-search and selection.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
@kotlin.OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)
class ScheduleBuilderViewModelTest {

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
            launch { viewModel.generationState.collect { } }
            launch { viewModel.plannerConstraints.collect { } }
            launch { viewModel.scheduleUiState.collect { } }
        }
    }

    @After
    fun tearDown() {
        collectorScope.cancel()
        if (::viewModel.isInitialized) viewModel.cancelForTest()
        Dispatchers.resetMain()
        db.close()
    }

    private suspend fun seedCourse(
        code: String,
        name: String,
        credits: Int = 3,
        selected: Boolean = true,
        sections: List<Pair<String, List<Pair<Int, Pair<String, String>>>>>,
        instructor: String = "استاد"
    ): Long {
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
        return courseId
    }

    private suspend fun awaitWarmData(expectedCourses: Int) {
        withTimeout(10_000) { viewModel.coursesWithSections.first { it.size == expectedCourses } }
        withTimeout(10_000) { viewModel.allSections.first { it.isNotEmpty() } }
    }

    /**
     * Waits on BOTH generationState and isGenerating via combine so a result
     * emitted right before invokeOnCompletion flips isGenerating to false can
     * never be missed (which made plain generationState.first flaky on CI).
     */
    private suspend fun awaitGeneration(
        predicate: (GenerationState) -> Boolean = { it.isGenerated }
    ): GenerationState {
        return withTimeout(10_000) {
            combine(viewModel.generationState, viewModel.isGenerating) { state, generating ->
                state to generating
            }.first { (state, generating) -> !generating && predicate(state) }.first
        }
    }

    private suspend fun awaitGenerated(): GenerationState = awaitGeneration { it.isGenerated }

    // ---------------------------------------------------------------- Scenario I

    @Test
    fun `scenario I save matches the confirmed preview never auto-saves and creates no duplicates`() = runBlocking {
        seedCourse(
            "MATH101", "ریاضی ۱",
            sections = listOf(
                "01" to listOf(0 to ("08:00" to "10:00")),
                "02" to listOf(1 to ("10:00" to "12:00"))
            )
        )
        seedCourse(
            "PHYS101", "فیزیک ۱",
            sections = listOf("01" to listOf(0 to ("10:00" to "12:00")))
        )
        awaitWarmData(2)

        viewModel.onScheduleEvent(ScheduleEvent.Generate)
        val generated = awaitGenerated()
        assertTrue(generated.isComplete)
        assertTrue(generated.combinations.isNotEmpty())

        // Opening the preview writes nothing.
        viewModel.onScheduleEvent(ScheduleEvent.RequestApplyGeneratedSchedule)
        val firstPreview = withTimeout(10_000) {
            viewModel.scheduleUiState.first { it.pendingApply != null }.pendingApply!!
        }
        assertFalse(firstPreview.replacesExisting)
        assertTrue(firstPreview.schedule.isNotEmpty())
        assertTrue(db.sectionDao().getEnrolledSectionsOnce().isEmpty())

        // Dismissing cancels the save without writing.
        viewModel.onScheduleEvent(ScheduleEvent.DismissApplyPreview)
        withTimeout(10_000) { viewModel.scheduleUiState.first { it.pendingApply == null } }
        assertTrue(db.sectionDao().getEnrolledSectionsOnce().isEmpty())

        // Switch to another option; the configuration is untouched.
        val targetIndex = if (generated.combinations.size > 1) 1 else 0
        val prefBefore = viewModel.optimizationPreference.value
        viewModel.onScheduleEvent(ScheduleEvent.SelectCombination(targetIndex))
        val switched = withTimeout(10_000) {
            viewModel.generationState.first { it.currentIndex == targetIndex }
        }
        assertEquals(prefBefore, viewModel.optimizationPreference.value)
        val expectedIds = switched.combinations[targetIndex].schedule.map { it.section.id }.sorted()

        viewModel.onScheduleEvent(ScheduleEvent.RequestApplyGeneratedSchedule)
        val preview = withTimeout(10_000) {
            viewModel.scheduleUiState.first { it.pendingApply != null }.pendingApply!!
        }
        assertEquals(expectedIds, preview.schedule.map { it.section.id }.sorted())

        viewModel.onScheduleEvent(ScheduleEvent.ConfirmApplyGeneratedSchedule)
        val enrolled = withTimeout(10_000) {
            viewModel.enrolledSections.first { it.isNotEmpty() }
        }
        // The saved active timetable is exactly the previewed timetable.
        assertEquals(expectedIds, enrolled.map { it.section.id }.sorted())
        assertEquals(expectedIds, db.sectionDao().getEnrolledSectionsOnce().map { it.section.id }.sorted())
        assertEquals(AppDestination.HOME, viewModel.currentDestination.value)
        withTimeout(10_000) {
            viewModel.scheduleUiState.first { it.pendingApply == null && !it.isSaving }
        }

        // Saving the same option again must not duplicate timetable rows.
        viewModel.onScheduleEvent(ScheduleEvent.RequestApplyGeneratedSchedule)
        withTimeout(10_000) { viewModel.scheduleUiState.first { it.pendingApply != null } }
        viewModel.onScheduleEvent(ScheduleEvent.ConfirmApplyGeneratedSchedule)
        withTimeout(10_000) {
            viewModel.scheduleUiState.first { it.pendingApply == null && !it.isSaving }
        }
        val afterRepeat = db.sectionDao().getEnrolledSectionsOnce()
        assertEquals(expectedIds, afterRepeat.map { it.section.id }.sorted())
        assertEquals(expectedIds.size, afterRepeat.size)
    }

    // ---------------------------------------------------------------- Scenario J

    @Test
    fun `scenario J existing timetable overwrite requires confirmation and preserves unrelated data`() = runBlocking {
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
        val artId = seedCourse(
            "ART101", "هنر", credits = 2, selected = false,
            sections = listOf("01" to listOf(3 to ("08:00" to "10:00")))
        )

        val oldMath = db.sectionDao().getSectionsByCourseId(mathId).first { it.sectionCode == "01" }
        val artSection = db.sectionDao().getSectionsByCourseId(artId).single()
        db.sectionDao().setSectionEnrolled(oldMath.id, true)
        db.sectionDao().setSectionEnrolled(artSection.id, true)
        db.attendanceDao().upsertAttendance(
            AttendanceRecord(
                sectionId = oldMath.id,
                dateEpochDay = 20_000L,
                startTime = "08:00",
                endTime = "10:00",
                status = AttendanceStatus.PRESENT,
                note = "ثبت قبلی",
                updatedAt = 1L
            )
        )
        awaitWarmData(3)

        viewModel.onScheduleEvent(ScheduleEvent.Generate)
        val generated = awaitGenerated()
        assertTrue(generated.isComplete)
        val targetIndex = generated.combinations.indexOfFirst { scored ->
            scored.schedule.any { it.course.code == "MATH101" && it.section.sectionCode == "02" }
        }
        assertTrue("expected an option using math group 02", targetIndex >= 0)
        viewModel.onScheduleEvent(ScheduleEvent.SelectCombination(targetIndex))

        viewModel.onScheduleEvent(ScheduleEvent.RequestApplyGeneratedSchedule)
        val preview = withTimeout(10_000) {
            viewModel.scheduleUiState.first { it.pendingApply != null }.pendingApply!!
        }
        assertTrue(preview.replacesExisting)
        assertTrue(preview.existingCourseNames.contains("ریاضی ۱"))
        assertTrue(preview.existingCourseNames.contains("هنر"))
        assertTrue(preview.newCourseNames.contains("فیزیک ۱"))

        // Merely requesting the preview never touches the active timetable.
        assertEquals(
            setOf(oldMath.id, artSection.id),
            db.sectionDao().getEnrolledSectionsOnce().map { it.section.id }.toSet()
        )

        // Cancelling leaves everything untouched.
        viewModel.onScheduleEvent(ScheduleEvent.DismissApplyPreview)
        withTimeout(10_000) { viewModel.scheduleUiState.first { it.pendingApply == null } }
        assertEquals(
            setOf(oldMath.id, artSection.id),
            db.sectionDao().getEnrolledSectionsOnce().map { it.section.id }.toSet()
        )

        // Confirm replaces only courses covered by the new plan; unrelated
        // enrollment + attendance history survive.
        viewModel.onScheduleEvent(ScheduleEvent.RequestApplyGeneratedSchedule)
        withTimeout(10_000) { viewModel.scheduleUiState.first { it.pendingApply != null } }
        viewModel.onScheduleEvent(ScheduleEvent.ConfirmApplyGeneratedSchedule)
        withTimeout(10_000) {
            viewModel.enrolledSections.first { list -> list.any { it.course.code == "PHYS101" } }
        }
        withTimeout(10_000) {
            viewModel.scheduleUiState.first { it.pendingApply == null && !it.isSaving }
        }
        val after = db.sectionDao().getEnrolledSectionsOnce()
        val afterIds = after.map { it.section.id }.toSet()
        assertTrue("unrelated course enrollment must survive", artSection.id in afterIds)
        assertFalse("old group of the replaced course must be unenrolled", oldMath.id in afterIds)
        assertTrue(after.any { it.course.code == "PHYS101" })
        assertTrue(
            "attendance history must be preserved",
            db.attendanceDao().getAllAttendanceOnce().any { it.sectionId == oldMath.id }
        )
    }

    // ---------------------------------------------------------------- Manual adjust

    @Test
    fun `manual group change rejects conflicts by name and accepts valid groups with recalculated score`() = runBlocking {
        val mathId = seedCourse(
            "MATH101", "ریاضی ۱",
            sections = listOf(
                "02" to listOf(0 to ("12:00" to "14:00")), // initially only conflict-free group
                "01" to listOf(0 to ("08:00" to "10:00")), // overlaps physics
                "03" to listOf(3 to ("10:00" to "12:00"))  // valid alternative
            )
        )
        val physicsId = seedCourse(
            "PHYS101", "فیزیک ۱",
            sections = listOf("01" to listOf(0 to ("08:00" to "10:00")))
        )
        awaitWarmData(2)

        viewModel.onScheduleEvent(ScheduleEvent.Generate)
        val generated = awaitGenerated()
        assertTrue(generated.isComplete)
        assertTrue(generated.combinations.isNotEmpty())
        val initialIndex = generated.combinations.indexOfFirst { scored ->
            scored.schedule.any {
                it.course.id == mathId && it.section.sectionCode == "02"
            }
        }
        assertTrue("expected a generated option using group 02", initialIndex >= 0)
        if (initialIndex != 0) {
            viewModel.onScheduleEvent(ScheduleEvent.SelectCombination(initialIndex))
        }
        val current = viewModel.generationState.value.combinations[initialIndex]
        val conflictSection = db.sectionDao().getSectionsByCourseId(mathId).first { it.sectionCode == "01" }
        val validSection = db.sectionDao().getSectionsByCourseId(mathId).first { it.sectionCode == "03" }
        val originalMathSectionId = current.schedule.first { it.course.id == mathId }.section.id
        assertEquals("02", current.schedule.first { it.course.id == mathId }.section.sectionCode)

        // Invalid change: overlapping with physics on Saturday 08:00-10:00.
        viewModel.onScheduleEvent(
            ScheduleEvent.AdjustCurrentGroup(courseId = mathId, sectionId = conflictSection.id)
        )
        val error = withTimeout(10_000) {
            viewModel.userMessage.first { it?.contains("تغییر گروه ممکن نیست") == true }
        }
        assertTrue(viewModel.isErrorMessage.value)
        assertTrue(error!!.contains("ریاضی ۱"))
        assertTrue(error.contains("فیزیک ۱"))
        assertTrue(error.contains("شنبه"))
        val afterRejected = viewModel.generationState.value
        val stillCurrent = afterRejected.combinations[afterRejected.currentIndex]
        assertEquals(
            originalMathSectionId,
            stillCurrent.schedule.first { it.course.id == mathId }.section.id
        )
        assertTrue(stillCurrent.tags.none { it == "ویرایش دستی" })

        // Valid change: updates preview, clears pending save, recalculates score.
        viewModel.onScheduleEvent(ScheduleEvent.RequestApplyGeneratedSchedule)
        withTimeout(10_000) { viewModel.scheduleUiState.first { it.pendingApply != null } }
        viewModel.onScheduleEvent(
            ScheduleEvent.AdjustCurrentGroup(courseId = mathId, sectionId = validSection.id)
        )
        val edited = withTimeout(10_000) {
            viewModel.generationState.first { state ->
                val active = state.combinations.getOrNull(state.currentIndex)
                active?.schedule?.any { it.course.id == mathId && it.section.id == validSection.id } == true &&
                    active.tags.contains("ویرایش دستی")
            }
        }
        val editedScored = edited.combinations[edited.currentIndex]
        assertEquals(validSection.id, editedScored.schedule.first { it.course.id == mathId }.section.id)
        assertTrue("ویرایش دستی" in editedScored.tags)
        assertTrue(edited.message.orEmpty().contains("دستی"))
        val recomputed = ScheduleEngine.evaluateSchedule(
            editedScored.schedule,
            viewModel.optimizationPreference.value,
            viewModel.plannerConstraints.value
        )
        assertEquals(recomputed.score, editedScored.score)
        withTimeout(10_000) {
            viewModel.scheduleUiState.first { it.pendingApply == null }
        }
        assertNull(
            "an open save preview must close when the schedule changes",
            viewModel.scheduleUiState.value.pendingApply
        )

        // Saving after the manual edit uses the edited group.
        viewModel.onScheduleEvent(ScheduleEvent.RequestApplyGeneratedSchedule)
        val preview = withTimeout(10_000) {
            viewModel.scheduleUiState.first { it.pendingApply != null }.pendingApply!!
        }
        assertTrue(preview.schedule.any { it.section.id == validSection.id })
        assertTrue(preview.schedule.any { it.course.id == physicsId })
    }

    // ---------------------------------------------------------------- Scenario H (VM)

    @Test
    fun `scenario H soft preferences still produce valid schedules with trade-off explanations`() = runBlocking {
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
        awaitWarmData(2)

        viewModel.setMaxGapMinutes(30)
        viewModel.setAvoidedDay(0, true)
        viewModel.onScheduleEvent(ScheduleEvent.Generate)
        val generated = awaitGenerated()

        assertTrue(generated.isComplete)
        assertEquals(2, generated.combinations.size)
        assertTrue(generated.skippedCourses.isEmpty())
        assertTrue(
            generated.combinations.all { scored ->
                scored.softViolations.any { it.kind == SoftPreferenceKind.AVOIDED_DAY }
            }
        )
        val gappyOption = generated.combinations.first { it.totalGapMinutes > 0 }
        assertTrue(gappyOption.softViolations.any { it.kind == SoftPreferenceKind.MAX_GAP })
        val explanation = ScheduleEngine.explainSchedule(
            gappyOption,
            viewModel.optimizationPreference.value,
            generated.combinations
        )
        assertTrue(explanation.any { it.contains("ترجیحات نرم") || it.contains("مصالحه") })
        assertTrue(explanation.any { it.contains("گپ") })

        // Generated options are not saved until explicit confirmation.
        assertTrue(db.sectionDao().getEnrolledSectionsOnce().isEmpty())
        withTimeout(10_000) {
            repository.plannerConstraints.first {
                it.maxGapMinutes == 30 && it.avoidedDays == setOf(0)
            }
        }
        Unit
    }

    // ---------------------------------------------------------------- Constraints / selection

    @Test
    fun `extended constraint events validate persist and re-run the generator`() = runBlocking {
        val mathId = seedCourse(
            "MATH101", "ریاضی ۱",
            sections = listOf(
                // Both math groups start before the 09:00 hard window, so the
                // earliest-start rule removes the whole course from the search.
                "01" to listOf(0 to ("08:30" to "10:30")),
                "02" to listOf(1 to ("08:00" to "10:00"))
            )
        )
        val physicsId = seedCourse(
            "PHYS101", "فیزیک ۱",
            sections = listOf("01" to listOf(2 to ("10:00" to "12:00")))
        )
        awaitWarmData(2)

        viewModel.onScheduleEvent(ScheduleEvent.Generate)
        val first = awaitGenerated()
        assertTrue(first.isComplete)

        // Invalid values are refused with a user-visible error and never stored.
        viewModel.onScheduleEvent(ScheduleEvent.SetEarliestStart("25:99"))
        assertTrue(viewModel.isErrorMessage.value)
        assertNull(viewModel.plannerConstraints.value.earliestStartTime)
        viewModel.onScheduleEvent(ScheduleEvent.SetLatestEnd("18:00"))
        withTimeout(10_000) { viewModel.plannerConstraints.first { it.latestEndTime == "18:00" } }
        // earliest >= latest is refused.
        viewModel.onScheduleEvent(ScheduleEvent.SetEarliestStart("18:00"))
        assertTrue(viewModel.isErrorMessage.value)
        assertNull(viewModel.plannerConstraints.value.earliestStartTime)

        // Individual hard + soft events.
        viewModel.onScheduleEvent(ScheduleEvent.SetEarliestStart("09:00"))
        viewModel.onScheduleEvent(ScheduleEvent.SetUnavailableDay(6, true))
        viewModel.onScheduleEvent(ScheduleEvent.SetMaxClassesPerDay(2))
        viewModel.onScheduleEvent(ScheduleEvent.SetMaxDailyCredits(6))
        viewModel.onScheduleEvent(ScheduleEvent.SetPreferredDay(2, true))
        viewModel.onScheduleEvent(ScheduleEvent.SetAvoidedDay(0, true))
        viewModel.onScheduleEvent(ScheduleEvent.SetPreferredClassesPerDay(1))
        viewModel.onScheduleEvent(ScheduleEvent.SetBalanceDailyLoad(true))
        viewModel.onScheduleEvent(ScheduleEvent.SetMaxGapMinutes(45))
        viewModel.onScheduleEvent(ScheduleEvent.SetPreferConsecutiveClasses(true))
        viewModel.onScheduleEvent(ScheduleEvent.SetPreferShorterWaits(true))
        viewModel.onScheduleEvent(ScheduleEvent.SetMaxLongGapsPerDay(0))
        viewModel.onScheduleEvent(ScheduleEvent.AddPreferredFreeSlot(3, "10:00", "12:00"))

        val expected = PlannerConstraints(
            earliestStartTime = "09:00",
            latestEndTime = "18:00",
            unavailableDays = setOf(6),
            preferredDays = setOf(2),
            avoidedDays = setOf(0),
            preferredFreeSlots = listOf(BlockedSlot(3, "10:00", "12:00")),
            maxClassesPerDay = 2,
            preferredClassesPerDay = 1,
            maxDailyCredits = 6,
            balanceDailyLoad = true,
            maxGapMinutes = 45,
            preferConsecutiveClasses = true,
            preferShorterWaits = true,
            maxLongGapsPerDay = 0
        ).normalized()
        withTimeout(10_000) { viewModel.plannerConstraints.first { it == expected } }
        withTimeout(10_000) { repository.plannerConstraints.first { it == expected } }

        // The hardest rule (earliest 09:00) removes math group 02 (08:00) and
        // the regenerated result reports the affected course + reason.
        val regenerated = awaitGeneration { state ->
            state.isGenerated && state.constraintRemovals.any { it.courseId == mathId }
        }
        assertTrue(regenerated.combinations.isNotEmpty())
        assertTrue(
            PlannerConstraintType.EARLIEST_START in
                regenerated.constraintRemovals.first { it.courseId == mathId }.constraints
        )
        assertTrue(
            regenerated.combinations.all { scored ->
                scored.schedule.all { section -> section.sessions.all { it.startMinutes >= 9 * 60 } }
            }
        )

        // Applying an updated full constraint set replaces the state and clears
        // completed soft preferences again.
        viewModel.onScheduleEvent(ScheduleEvent.RemovePreferredFreeSlot(BlockedSlot(3, "10:00", "12:00")))
        viewModel.onScheduleEvent(ScheduleEvent.SetPreferredDay(2, false))
        viewModel.onScheduleEvent(ScheduleEvent.SetAvoidedDay(0, false))
        viewModel.onScheduleEvent(ScheduleEvent.SetPreferredClassesPerDay(null))
        viewModel.onScheduleEvent(ScheduleEvent.SetBalanceDailyLoad(false))
        viewModel.onScheduleEvent(ScheduleEvent.SetMaxGapMinutes(null))
        viewModel.onScheduleEvent(ScheduleEvent.SetPreferConsecutiveClasses(false))
        viewModel.onScheduleEvent(ScheduleEvent.SetPreferShorterWaits(false))
        viewModel.onScheduleEvent(ScheduleEvent.SetMaxLongGapsPerDay(null))
        val clearedSoft = PlannerConstraints(
            earliestStartTime = "09:00",
            latestEndTime = "18:00",
            unavailableDays = setOf(6),
            maxClassesPerDay = 2,
            maxDailyCredits = 6
        ).normalized()
        withTimeout(10_000) { viewModel.plannerConstraints.first { it == clearedSoft } }
        withTimeout(10_000) { repository.plannerConstraints.first { it == clearedSoft } }

        // Clear all constraints so both courses are schedulable again for the
        // course-selection checks below.
        viewModel.onScheduleEvent(ScheduleEvent.ClearPlannerConstraints)
        withTimeout(10_000) { viewModel.plannerConstraints.first { it.isEmpty } }
        withTimeout(10_000) { repository.plannerConstraints.first { it.isEmpty } }

        // Builder picker selection: excluding a course re-runs and removes it from
        // results without flipping the persisted «در برنامه‌ساز» eligibility flag;
        // deselect-all yields a clean empty state, select-all restores both.
        viewModel.onScheduleEvent(ScheduleEvent.SetPlannerCourseSelected(mathId, false))
        val withoutMath = awaitGeneration { state ->
            state.isGenerated &&
                state.combinations.isNotEmpty() &&
                state.combinations.all { scored ->
                    scored.schedule.none { it.course.id == mathId }
                }
        }
        assertTrue(withoutMath.combinations.isNotEmpty())
        assertTrue(
            "picker deselection must not change the persisted eligibility control",
            viewModel.coursesWithSections.value.first { it.course.id == mathId }
                .course.isSelectedForGeneration
        )
        withTimeout(10_000) {
            viewModel.scheduleUiState.first { it.selectedCourseIds == setOf(physicsId) }
        }

        viewModel.onScheduleEvent(ScheduleEvent.SetAllPlannerCoursesSelected(false))
        val none = awaitGeneration { state ->
            state.isGenerated && state.combinations.isEmpty()
        }
        assertTrue(none.message.orEmpty().contains("هیچ درسی"))
        withTimeout(10_000) {
            viewModel.scheduleUiState.first { it.selectedCourseIds.isEmpty() }
        }
        assertTrue(
            "deselect-all only changes the runtime picker selection",
            viewModel.coursesWithSections.value.all { it.course.isSelectedForGeneration }
        )
        assertTrue(db.sectionDao().getEnrolledSectionsOnce().isEmpty())

        viewModel.onScheduleEvent(ScheduleEvent.SetAllPlannerCoursesSelected(true))
        val restored = awaitGeneration { state ->
            state.isGenerated && state.combinations.isNotEmpty()
        }
        assertTrue(restored.combinations.any { scored -> scored.schedule.any { it.course.id == mathId } })
        withTimeout(10_000) {
            viewModel.scheduleUiState.first { it.selectedCourseIds == setOf(mathId, physicsId) }
        }
        Unit
    }

    @Test
    fun `eligibility changes in Courses safely drop selected courses with a notice and ineligible courses cannot be picked`() = runBlocking {
        val mathId = seedCourse(
            "MATH101", "ریاضی ۱",
            sections = listOf("01" to listOf(0 to ("08:00" to "10:00")))
        )
        val physicsId = seedCourse(
            "PHYS101", "فیزیک ۱",
            sections = listOf("01" to listOf(1 to ("10:00" to "12:00")))
        )
        awaitWarmData(2)
        withTimeout(10_000) {
            viewModel.scheduleUiState.first { it.selectedCourseIds == setOf(mathId, physicsId) }
        }

        // Switching «در برنامه‌ساز» off on the Courses page removes the course
        // from the runtime selection and surfaces a clear notice.
        viewModel.onCoursesEvent(CoursesEvent.ToggleCourseSelectedForGeneration(mathId, false))
        val dropped = withTimeout(10_000) {
            viewModel.scheduleUiState.first { state ->
                mathId !in state.selectedCourseIds &&
                    state.unavailableSelectionNames.any { it.contains("ریاضی ۱") }
            }
        }
        assertEquals(setOf(physicsId), dropped.selectedCourseIds)
        assertTrue(
            viewModel.coursesWithSections.value.first { it.course.id == mathId }
                .course.isSelectedForGeneration.not()
        )

        // Ineligible courses stay unavailable to the picker.
        viewModel.onScheduleEvent(ScheduleEvent.SetPlannerCourseSelected(mathId, true))
        withTimeout(10_000) {
            viewModel.scheduleUiState.first { it.selectedCourseIds == setOf(physicsId) }
        }

        viewModel.onScheduleEvent(ScheduleEvent.DismissPlannerSelectionNotice)
        withTimeout(10_000) {
            viewModel.scheduleUiState.first { it.unavailableSelectionNames.isEmpty() }
        }
        Unit
    }

    @Test
    fun `generation revalidates missing groups and apply accepts a deselected eligible course`() = runBlocking {
        val mathId = seedCourse(
            "MATH101", "ریاضی ۱",
            sections = listOf("01" to listOf(0 to ("08:00" to "10:00")))
        )
        val physicsId = seedCourse(
            "PHYS101", "فیزیک ۱",
            sections = listOf("01" to listOf(1 to ("10:00" to "12:00")))
        )
        val noGroupsId = seedCourse(
            "NOSEC101", "درس بدون گروه", selected = true,
            sections = emptyList()
        )
        awaitWarmData(3)

        // A selected course without groups blocks generation with a named message.
        viewModel.onScheduleEvent(ScheduleEvent.Generate)
        val blocked = awaitGeneration { it.isGenerated && it.combinations.isEmpty() }
        assertTrue(blocked.message.orEmpty().contains("درس بدون گروه"))
        assertTrue(blocked.message.orEmpty().contains("گروه"))

        // Deselecting that course only in the picker allows generation; the
        // persisted eligibility flag stays on, and applying the complete
        // schedule is not rejected for the eligible-but-deselected course.
        viewModel.onScheduleEvent(ScheduleEvent.SetPlannerCourseSelected(noGroupsId, false))
        viewModel.onScheduleEvent(ScheduleEvent.Generate)
        val generated = awaitGeneration { it.isGenerated && it.combinations.isNotEmpty() }
        assertTrue(generated.isComplete)
        assertEquals(
            setOf(mathId, physicsId),
            generated.combinations.first().schedule.map { it.course.id }.toSet()
        )
        assertTrue(
            viewModel.coursesWithSections.value.first { it.course.id == noGroupsId }
                .course.isSelectedForGeneration
        )

        viewModel.onScheduleEvent(ScheduleEvent.RequestApplyGeneratedSchedule)
        withTimeout(10_000) { viewModel.scheduleUiState.first { it.pendingApply != null } }
        viewModel.onScheduleEvent(ScheduleEvent.ConfirmApplyGeneratedSchedule)
        withTimeout(10_000) {
            viewModel.enrolledSections.first { list ->
                list.map { it.course.id }.toSet() == setOf(mathId, physicsId)
            }
        }
        withTimeout(10_000) {
            viewModel.scheduleUiState.first { it.pendingApply == null && !it.isSaving }
        }
        assertFalse(viewModel.isErrorMessage.value)
        assertEquals(
            setOf(mathId, physicsId),
            db.sectionDao().getEnrolledSectionsOnce().map { it.course.id }.toSet()
        )
    }

    @Test
    fun `deselecting an eligible course in the picker is not rejected when applying generated plan`() = runBlocking {
        val mathId = seedCourse(
            "MATH101", "ریاضی ۱",
            sections = listOf("01" to listOf(0 to ("08:00" to "10:00")))
        )
        val physicsId = seedCourse(
            "PHYS101", "فیزیک ۱",
            sections = listOf("01" to listOf(1 to ("10:00" to "12:00")))
        )
        // Third eligible course stays persisted as eligible but is unchecked in
        // the picker before generation; apply completeness follows the snapshot.
        val artId = seedCourse(
            "ART101", "هنر", selected = true,
            sections = listOf("01" to listOf(2 to ("08:00" to "10:00")))
        )
        awaitWarmData(3)

        viewModel.onScheduleEvent(ScheduleEvent.SetPlannerCourseSelected(artId, false))
        viewModel.onScheduleEvent(ScheduleEvent.Generate)
        val generated = awaitGeneration { it.isGenerated && it.combinations.isNotEmpty() }
        assertEquals(
            setOf(mathId, physicsId),
            generated.combinations.first().schedule.map { it.course.id }.toSet()
        )

        viewModel.onScheduleEvent(ScheduleEvent.RequestApplyGeneratedSchedule)
        withTimeout(10_000) { viewModel.scheduleUiState.first { it.pendingApply != null } }
        viewModel.onScheduleEvent(ScheduleEvent.ConfirmApplyGeneratedSchedule)
        withTimeout(10_000) {
            viewModel.enrolledSections.first { list ->
                list.map { it.course.id }.toSet() == setOf(mathId, physicsId)
            }
        }
        assertTrue(
            viewModel.coursesWithSections.value.first { it.course.id == artId }
                .course.isSelectedForGeneration
        )
    }

    @Test
    fun `hard cap conflicts explain the exact course and reason through the viewmodel`() = runBlocking {
        seedCourse("MATH101", "ریاضی ۱", sections = listOf("01" to listOf(0 to ("08:00" to "10:00"))))
        seedCourse("PHYS101", "فیزیک ۱", sections = listOf("01" to listOf(1 to ("08:00" to "10:00"))))
        awaitWarmData(2)

        viewModel.onScheduleEvent(ScheduleEvent.SetMaxDaysPerWeek(1))
        viewModel.onScheduleEvent(ScheduleEvent.Generate)
        val empty = awaitGeneration { it.isGenerated }
        assertTrue(empty.combinations.isEmpty())
        assertNotNull(empty.diagnosis)
        assertTrue(empty.diagnosis!!.activeHardLimits.any { it.contains("1 روز") })
        assertTrue(empty.diagnosis!!.suggestions.isNotEmpty())
        assertTrue(empty.message.orEmpty().contains("هیچ ترکیب بدون تداخلی"))
    }
}
