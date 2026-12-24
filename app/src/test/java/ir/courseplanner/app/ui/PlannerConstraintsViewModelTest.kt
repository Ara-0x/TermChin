package ir.courseplanner.app.ui

import android.app.Application
import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import ir.courseplanner.app.data.local.AppDatabase
import ir.courseplanner.app.data.model.ClassSession
import ir.courseplanner.app.data.model.Course
import ir.courseplanner.app.data.model.CourseSection
import ir.courseplanner.app.data.preferences.PreferencesManager
import ir.courseplanner.app.data.repository.CourseRepository
import ir.courseplanner.app.engine.BlockedSlot
import ir.courseplanner.app.engine.CourseConstraintRemoval
import ir.courseplanner.app.engine.PlannerConstraintType
import ir.courseplanner.app.engine.PlannerConstraints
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
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
@kotlin.OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)
class PlannerConstraintsViewModelTest {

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
        instructor: String,
        day: Int,
        sectionCode: String = "01"
    ) {
        repository.addManualCourse(
            Course(code = code, name = name, credits = 3, isSelectedForGeneration = true),
            CourseSection(courseId = 0, sectionCode = sectionCode, instructor = instructor),
            listOf(
                ClassSession(
                    sectionId = 0,
                    dayOfWeek = day,
                    startTime = "10:00",
                    endTime = "12:00"
                )
            )
        )
    }

    private suspend fun awaitWarmData(courseCount: Int) {
        withTimeout(10_000) { viewModel.coursesWithSections.first { it.size == courseCount } }
        withTimeout(10_000) { viewModel.allSections.first { it.isNotEmpty() } }
    }

    @Test
    fun `constraint changes trigger re-search and clearing reproduces original results`() = runBlocking {
        seedCourse("MATH101", "ریاضی ۱", instructor = "دکتر مریم احمدی", day = 0)
        seedCourse("PHYS101", "فیزیک ۱", instructor = "استاد سارا کاظمی", day = 1)
        awaitWarmData(courseCount = 2)

        viewModel.runScheduleGenerator()
        val baseline = withTimeout(10_000) {
            viewModel.generationState.first { it.isGenerated && it.combinations.isNotEmpty() }
        }
        assertTrue(baseline.constraintRemovals.isEmpty())
        assertEquals(1, baseline.combinations.size)

        // Adding a hard blocked slot changes the search result and reports why.
        viewModel.addBlockedSlot(dayOfWeek = 0, startTime = "10:00", endTime = "12:00")
        val blocked = withTimeout(10_000) {
            viewModel.generationState.first {
                it.constraintRemovals.any { removal ->
                    removal.courseName == "ریاضی ۱" &&
                        PlannerConstraintType.BLOCKED_SLOT in removal.constraints
                }
            }
        }
        assertTrue(blocked.combinations.isNotEmpty())
        assertTrue(
            blocked.combinations.none { scored ->
                scored.schedule.any { section -> section.course.name == "ریاضی ۱" }
            }
        )
        assertTrue(!blocked.isComplete)
        assertTrue(blocked.skippedCourses.contains("ریاضی ۱"))
        val removal: CourseConstraintRemoval = blocked.constraintRemovals.first()
        assertEquals(setOf(PlannerConstraintType.BLOCKED_SLOT), removal.constraints)
        assertTrue(blocked.message.orEmpty().contains("ریاضی ۱"))
        withTimeout(10_000) {
            viewModel.plannerConstraints.first { constraints ->
                constraints.blockedSlots == listOf(BlockedSlot(0, "10:00", "12:00"))
            }
        }
        val persistedBlocked = withTimeout(10_000) {
            repository.plannerConstraints.first { constraints ->
                constraints.blockedSlots == listOf(BlockedSlot(0, "10:00", "12:00"))
            }
        }
        assertEquals(listOf(BlockedSlot(0, "10:00", "12:00")), persistedBlocked.blockedSlots)

        // Clearing constraints re-runs the search and reproduces exact baseline output.
        viewModel.clearPlannerConstraints()
        val restored = withTimeout(10_000) {
            viewModel.generationState.first {
                it.isGenerated && it.constraintRemovals.isEmpty() && it.combinations.isNotEmpty()
            }
        }
        assertEquals(baseline.combinations, restored.combinations)
        assertEquals(baseline.rawCombinations, restored.rawCombinations)
        assertEquals(baseline.message, restored.message)
        assertTrue(viewModel.plannerConstraints.value.isEmpty)
        withTimeout(10_000) {
            viewModel.plannerConstraints.first { it.isEmpty }
        }
        val persistedEmpty = withTimeout(10_000) {
            repository.plannerConstraints.first { it.isEmpty }
        }
        assertTrue(persistedEmpty.isEmpty)
    }

    @Test
    fun `preferred instructor change re-ranks an existing result`() = runBlocking {
        // Four active days exceed the free three-day allowance by 6 points, so
        // the preferred-instructor bonus (+5) is visible without hitting the
        // 100-point score clamp.
        seedCourse("MATH101", "ریاضی ۱", instructor = "دکتر مریم احمدی", day = 0)
        seedCourse("PHYS101", "فیزیک ۱", instructor = "استاد سارا کاظمی", day = 1)
        seedCourse("CHEM101", "شیمی ۱", instructor = "استاد علی رضایی", day = 2)
        seedCourse("BIO101", "زیست ۱", instructor = "استاد نگار حسینی", day = 3)
        awaitWarmData(courseCount = 4)

        viewModel.setInstructorPreferred("مریم احمدی", true)
        viewModel.runScheduleGenerator()
        val preferred = withTimeout(10_000) {
            viewModel.generationState.first { it.isGenerated && it.combinations.isNotEmpty() }
        }
        val preferredScore = preferred.combinations.first().score
        assertTrue(preferred.combinations.any { scored ->
            scored.breakdown.any { row -> row.delta == 5 }
        })

        viewModel.setInstructorPreferred("مریم احمدی", false)
        val after = withTimeout(10_000) {
            viewModel.generationState.first { state ->
                state.isGenerated && state.combinations.firstOrNull()?.score != preferredScore
            }
        }
        assertEquals(preferredScore - 5, after.combinations.first().score)
        assertTrue(after.combinations.first().breakdown.none { row -> row.delta == 5 })
    }
}
