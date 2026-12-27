package ir.courseplanner.app.ui

import android.app.Application
import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import ir.courseplanner.app.data.local.AppDatabase
import ir.courseplanner.app.data.model.AttendanceStatus
import ir.courseplanner.app.data.model.ClassSession
import ir.courseplanner.app.data.model.Course
import ir.courseplanner.app.data.model.CourseSection
import ir.courseplanner.app.data.model.DocumentCategory
import ir.courseplanner.app.data.preferences.PreferencesManager
import ir.courseplanner.app.data.repository.CourseRepository
import ir.courseplanner.app.ui.presentation.courses.CourseFormKind
import ir.courseplanner.app.ui.presentation.courses.CoursesEvent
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
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * End-to-end ViewModel coverage for Scenarios A–H of the redesigned Courses
 * center on the real repository (in-memory Room):
 * A add course + duplicate rejection + form feedback;
 * B edit course isolation + duplicate rejection;
 * C group add/edit/remove keeps the parent course;
 * D timetable toggle never duplicates enrollment;
 * E syllabus/document attach, replace, bookmark and remove;
 * F archive/restore preserves history and permanent delete works;
 * G search + combinable filters + reset accuracy;
 * H details view navigation + attendance link destination.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
@kotlin.OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)
class CoursesCenterViewModelTest {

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
            launch { viewModel.coursesUiState.collect { } }
            launch { viewModel.coursesWithSections.collect { } }
            launch { viewModel.sectionsByCourse.collect { } }
            launch { viewModel.enrolledSections.collect { } }
            launch { viewModel.archivedCoursesWithSections.collect { } }
            launch { viewModel.documentsByCourse.collect { } }
            launch { viewModel.documentCountByCourse.collect { } }
            launch { viewModel.attendanceByCourse.collect { } }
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
        name: String = "درس $code",
        department: String = "مهندسی کامپیوتر",
        credits: Int = 3,
        degree: String? = "کارشناسی",
        selected: Boolean = true,
        enrolled: Boolean = false,
        sectionCode: String = "01",
        instructor: String = "دکتر کریمی",
        day: Int = 0,
        start: String = "10:00",
        end: String = "11:30",
        sessions: Boolean = true,
    ): Long {
        repository.addManualCourse(
            course = Course(
                code = code,
                name = name,
                department = department,
                credits = credits,
                degree = degree,
                isSelectedForGeneration = selected
            ),
            section = CourseSection(
                courseId = 0,
                sectionCode = sectionCode,
                instructor = instructor
            ),
            sessions = if (sessions) listOf(
                ClassSession(sectionId = 0, dayOfWeek = day, startTime = start, endTime = end, location = "کلاس ۱۰۱")
            ) else emptyList()
        )
        val id = db.courseDao().getCourseByCode(code)!!.id
        if (enrolled) {
            val section = db.sectionDao().getSectionWithDetailsById(
                db.sectionDao().getSectionsByCourseId(id).single().id
            )!!
            repository.setSectionEnrolled(section, true)
        }
        return id
    }

    private suspend fun awaitFeedback(
        form: CourseFormKind,
        afterId: Long = -1,
    ) = withTimeout(10_000) {
        viewModel.courseFormFeedback.first { it != null && it.form == form && it.id > afterId }!!
    }

    private suspend fun awaitState(
        predicate: (ir.courseplanner.app.ui.presentation.courses.CoursesUiState) -> Boolean,
    ) = withTimeout(10_000) { viewModel.coursesUiState.first(predicate) }

    // ------------------------------------------------------------------ A
    @Test
    fun `add course publishes success feedback and duplicate code is rejected inline`() = runBlocking {
        assertTrue(viewModel.coursesUiState.value.isLoading || viewModel.coursesUiState.value.coursesWithSections.isEmpty())

        viewModel.onCoursesEvent(
            CoursesEvent.AddManualCourse(
                name = "ساختمان داده",
                code = "CE205",
                department = "مهندسی کامپیوتر",
                credits = 3,
                sectionCode = "01",
                instructor = "دکتر کریمی",
                examDate = "",
                examStartTime = "",
                examEndTime = "",
                sessions = listOf(ManualSessionInput(dayOfWeek = 0, startTime = "08:00", endTime = "10:00"))
            )
        )
        val success = awaitFeedback(CourseFormKind.ADD_COURSE)
        assertTrue(success.success)
        assertTrue(success.message.contains("ساختمان داده"))

        val afterAdd = awaitState { state ->
            val added = state.coursesWithSections.firstOrNull { it.course.code == "CE205" }
            added != null &&
                state.filteredCourses.count { it.course.code == "CE205" } == 1 &&
                state.sectionsByCourse[added.course.id]?.singleOrNull()?.sessions?.size == 1
        }
        assertFalse("state stops loading once Room emits", afterAdd.isLoading)
        val added = afterAdd.coursesWithSections.single { it.course.code == "CE205" }
        assertTrue("manual course is added to my courses", added.course.isSelectedForGeneration)
        assertEquals(1, afterAdd.filteredCourses.count { it.course.code == "CE205" })
        assertEquals(1, afterAdd.sectionsByCourse[added.course.id]?.size)
        assertEquals(1, afterAdd.sectionsByCourse[added.course.id]?.single()?.sessions?.size)

        // Duplicate (normalized) code: failure feedback, inputs stay in dialog, no extra row.
        viewModel.onCoursesEvent(
            CoursesEvent.AddManualCourse(
                name = "درس تکراری",
                code = " ce 205 ",
                department = "مهندسی کامپیوتر",
                credits = 2,
                sectionCode = "01",
                instructor = "استاد دیگر",
                examDate = "",
                examStartTime = "",
                examEndTime = "",
                sessions = emptyList()
            )
        )
        val failure = awaitFeedback(CourseFormKind.ADD_COURSE, afterId = success.id)
        assertFalse(failure.success)
        assertTrue(failure.message.contains("قبلاً"))
        assertEquals(1, db.courseDao().getAllCoursesOnce().size)
        // Clearing feedback resets the one-shot signal.
        viewModel.onCoursesEvent(CoursesEvent.ClearCourseFormFeedback)
        assertNull(viewModel.courseFormFeedback.value)
    }

    // ------------------------------------------------------------------ B
    @Test
    fun `edit course updates fields in place and rejects duplicate codes without touching links`() =
        runBlocking {
            val id = seedCourse(code = "EDIT101", name = "نام قدیمی", enrolled = true, selected = true)
            repository.insertDocument(
                ir.courseplanner.app.data.model.CourseDocument(courseId = id, title = "جزوه ثابت")
            )
            awaitState { state -> state.coursesWithSections.any { it.course.id == id } }
            val sectionId = db.sectionDao().getSectionsByCourseId(id).single().id

            viewModel.onCoursesEvent(
                CoursesEvent.UpdateCourse(
                    courseId = id,
                    name = "نام تازه",
                    code = "EDIT202",
                    department = "دانشکده فنی",
                    credits = 4
                )
            )
            val success = awaitFeedback(CourseFormKind.EDIT_COURSE)
            assertTrue(success.success)
            val updated = awaitState { state ->
                state.coursesWithSections.any { it.course.id == id && it.course.code == "EDIT202" }
            }.coursesWithSections.single { it.course.id == id }
            assertEquals("نام تازه", updated.course.name)
            assertEquals(4, updated.course.credits)
            assertTrue("course id stays stable", updated.course.id == id)
            assertTrue(updated.course.isSelectedForGeneration)
            val section = db.sectionDao().getSectionWithDetailsById(sectionId)!!
            assertTrue("enrollment survives course edit", section.section.isEnrolled)
            assertEquals(id, section.section.courseId)
            assertEquals(1, db.documentDao().countDocuments())

            // Duplicate code against another course fails and keeps the previous values.
            seedCourse(code = "TAKEN1", selected = false)
            viewModel.onCoursesEvent(
                CoursesEvent.UpdateCourse(
                    courseId = id,
                    name = "نباید ذخیره شود",
                    code = " taken 1 ",
                    department = "",
                    credits = 1
                )
            )
            val failure = awaitFeedback(CourseFormKind.EDIT_COURSE, afterId = success.id)
            assertFalse(failure.success)
            assertTrue(failure.message.contains("قبلاً"))
            val still = db.courseDao().getCourseById(id)!!
            assertEquals("EDIT202", still.code)
            assertEquals("نام تازه", still.name)
            assertEquals(4, still.credits)
        }

    // ------------------------------------------------------------------ C
    @Test
    fun `group add edit remove keeps parent course and sibling groups intact`() = runBlocking {
        val courseId = seedCourse(code = "GRP101", enrolled = true, selected = true)
        awaitState { state -> state.sectionsByCourse[courseId]?.size == 1 }

        // Add group 02 -> success feedback.
        viewModel.onCoursesEvent(
            CoursesEvent.AddSectionToCourse(
                courseId = courseId,
                sectionCode = "02",
                instructor = "استاد ب",
                examDate = "",
                examStartTime = "",
                examEndTime = "",
                sessions = listOf(ManualSessionInput(dayOfWeek = 2, startTime = "14:00", endTime = "16:00"))
            )
        )
        val addSuccess = awaitFeedback(CourseFormKind.ADD_SECTION)
        assertTrue(addSuccess.success)
        val withTwo = awaitState { state -> state.sectionsByCourse[courseId]?.size == 2 }
        val second = withTwo.sectionsByCourse[courseId]!!.first { it.section.sectionCode == "02" }

        // Duplicate normalized code ("۰۲" == "02") -> failure; parent gets no duplicate.
        viewModel.onCoursesEvent(
            CoursesEvent.AddSectionToCourse(
                courseId = courseId,
                sectionCode = " ۰۲ ",
                instructor = "استاد تکراری",
                examDate = "",
                examStartTime = "",
                examEndTime = "",
                sessions = emptyList()
            )
        )
        val addFailure = awaitFeedback(CourseFormKind.ADD_SECTION, afterId = addSuccess.id)
        assertFalse(addFailure.success)
        assertTrue(addFailure.message.contains("قبلاً"))
        assertEquals(2, db.sectionDao().getSectionsByCourseId(courseId).size)

        // Enroll group 02, then edit it: enrollment and parent are preserved.
        viewModel.onCoursesEvent(CoursesEvent.ToggleSectionEnrolled(second, true))
        awaitState { state -> state.enrolledSections.any { it.section.id == second.section.id } }
        viewModel.onCoursesEvent(
            CoursesEvent.UpdateSection(
                sectionId = second.section.id,
                sectionCode = "03",
                instructor = "استاد ج",
                examDate = "",
                examStartTime = "",
                examEndTime = "",
                sessions = listOf(ManualSessionInput(dayOfWeek = 3, startTime = "10:00", endTime = "12:00"))
            )
        )
        val editSuccess = awaitFeedback(CourseFormKind.EDIT_SECTION)
        assertTrue(editSuccess.success)
        val afterEdit = awaitState { state ->
            state.sectionsByCourse[courseId]?.any { it.section.sectionCode == "03" } == true
        }
        val edited = afterEdit.sectionsByCourse[courseId]!!.first { it.section.id == second.section.id }
        assertEquals("استاد ج", edited.section.instructor)
        assertTrue("editing an enrolled group keeps it enrolled", edited.section.isEnrolled)
        assertEquals(courseId, edited.section.courseId)
        assertEquals(2, afterEdit.sectionsByCourse[courseId]?.size)

        // Duplicate edit code is refused without mutation.
        viewModel.onCoursesEvent(
            CoursesEvent.UpdateSection(
                sectionId = second.section.id,
                sectionCode = "01",
                instructor = "استاد ج",
                examDate = "",
                examStartTime = "",
                examEndTime = "",
                sessions = emptyList()
            )
        )
        val editFailure = awaitFeedback(CourseFormKind.EDIT_SECTION, afterId = editSuccess.id)
        assertFalse(editFailure.success)
        assertEquals("03", db.sectionDao().getSectionById(second.section.id)!!.sectionCode)

        // Remove the edited group: the parent course and sibling group survive.
        viewModel.onCoursesEvent(CoursesEvent.DeleteSection(second.section.id, "03"))
        val afterDelete = awaitState { state -> state.sectionsByCourse[courseId]?.size == 1 }
        assertEquals("01", afterDelete.sectionsByCourse[courseId]!!.single().section.sectionCode)
        assertNotNull(db.courseDao().getCourseById(courseId))
        assertTrue(afterDelete.coursesWithSections.any { it.course.id == courseId })
        assertTrue(afterDelete.archivedCoursesWithSections.none { it.course.id == courseId })
    }

    // ------------------------------------------------------------------ D
    @Test
    fun `timetable toggle adds one group removes cleanly and never duplicates enrollment`() =
        runBlocking {
            val courseId = seedCourse(code = "TT101", selected = true, enrolled = false)
            repository.addSectionToCourse(
                courseId,
                CourseSection(courseId = courseId, sectionCode = "02", instructor = "استاد ب"),
                listOf(ClassSession(sectionId = 0, dayOfWeek = 1, startTime = "08:00", endTime = "10:00"))
            )
            awaitState { state -> state.sectionsByCourse[courseId]?.size == 2 }

            // Add via card toggle: exactly one group becomes enrolled.
            viewModel.onCoursesEvent(CoursesEvent.ToggleCourseTimetable(courseId, true))
            val enrolled = awaitState { state -> state.enrolledSections.isNotEmpty() }.enrolledSections
            assertEquals(1, enrolled.size)
            assertEquals("01", enrolled.single().section.sectionCode)

            // Repeating "add" is idempotent: still a single enrollment.
            viewModel.onCoursesEvent(CoursesEvent.ToggleCourseTimetable(courseId, true))
            awaitState { state ->
                state.sectionsByCourse[courseId]?.count { it.section.isEnrolled } == 1
            }
            assertEquals(1, db.sectionDao().getEnrolledSectionCount())

            // Switching groups unenrolls the previous one (no duplicate in timetable).
            val second = viewModel.coursesUiState.value.sectionsByCourse[courseId]!!
                .first { it.section.sectionCode == "02" }
            viewModel.onCoursesEvent(CoursesEvent.ToggleSectionEnrolled(second, true))
            val switched = awaitState { state ->
                state.enrolledSections.singleOrNull()?.section?.sectionCode == "02"
            }.enrolledSections
            assertEquals(1, switched.size)
            assertEquals("02", switched.single().section.sectionCode)
            assertEquals(1, db.sectionDao().getEnrolledSectionCount())

            // Remove via card toggle: zero enrolled, groups remain.
            viewModel.onCoursesEvent(CoursesEvent.ToggleCourseTimetable(courseId, false))
            awaitState { state -> state.enrolledSections.isEmpty() }
            assertEquals(0, db.sectionDao().getEnrolledSectionCount())
            assertEquals(2, db.sectionDao().getSectionsByCourseId(courseId).size)

            // A course without any group cannot be added and reports a real reason.
            val noGroupId = db.courseDao().insertCourse(
                Course(code = "NOGRP1", name = "درس بدون گروه", isSelectedForGeneration = true)
            )
            awaitState { state -> state.coursesWithSections.any { it.course.id == noGroupId } }
            viewModel.onCoursesEvent(CoursesEvent.ToggleCourseTimetable(noGroupId, true))
            withTimeout(10_000) {
                viewModel.userMessage.first { it?.contains("گروهی ندارد") == true }
            }
            assertEquals(0, db.sectionDao().getEnrolledSectionCount())
        }

    // ------------------------------------------------------------------ E
    @Test
    fun `syllabus materials attach replace bookmark remove and open in documents screen`() =
        runBlocking {
            val courseId = seedCourse(code = "DOC101", selected = true)
            awaitState { state -> state.coursesWithSections.any { it.course.id == courseId } }

            viewModel.onCoursesEvent(
                CoursesEvent.AddDocument(
                    courseId = courseId,
                    title = "سرفصل درس",
                    category = DocumentCategory.PAMPHLET,
                    notes = "فصل اول",
                    fileUri = "content://docs/v1.pdf",
                    fileName = "v1.pdf",
                    fileSizeBytes = 1000,
                    isBookmarked = false
                )
            )
            val withDoc = awaitState { state ->
                state.documentsByCourse[courseId]?.size == 1 &&
                    state.documentCountByCourse[courseId] == 1
            }
            assertEquals(1, withDoc.documentCountByCourse[courseId])
            val doc = withDoc.documentsByCourse[courseId]!!.single()
            assertEquals("content://docs/v1.pdf", doc.fileUri)
            assertEquals("v1.pdf", doc.fileName)

            // Open in the existing Documents screen (no duplicate document system).
            viewModel.onCoursesEvent(CoursesEvent.OpenCourseDocuments(courseId))
            assertEquals(AppDestination.DOCUMENTS, viewModel.currentDestination.value)
            assertEquals(courseId, viewModel.selectedDocCourseId.value)
            viewModel.navigateTo(AppDestination.COURSES)

            // Replace file + metadata via update, then bookmark.
            viewModel.onCoursesEvent(
                CoursesEvent.UpdateDocument(
                    doc.copy(
                        title = "سرفصل ویرایش‌شده",
                        contentNotes = "فصل دوم",
                        fileUri = "content://docs/v2.pdf",
                        fileName = "v2.pdf",
                        fileSizeBytes = 2000,
                        category = DocumentCategory.SUMMARY
                    )
                )
            )
            val replaced = awaitState { state ->
                state.documentsByCourse[courseId]?.singleOrNull()?.fileUri == "content://docs/v2.pdf"
            }.documentsByCourse[courseId]!!.single()
            assertEquals("سرفصل ویرایش‌شده", replaced.title)
            assertEquals("فصل دوم", replaced.contentNotes)
            assertEquals(2000L, replaced.fileSizeBytes)
            assertEquals(DocumentCategory.SUMMARY, replaced.category)

            viewModel.onCoursesEvent(CoursesEvent.ToggleDocumentBookmark(replaced.id, true))
            awaitState { state ->
                state.documentsByCourse[courseId]?.singleOrNull()?.isBookmarked == true
            }
            assertTrue(db.documentDao().getDocumentById(replaced.id)!!.isBookmarked)

            // Remove: material disappears, parent course stays.
            viewModel.onCoursesEvent(CoursesEvent.DeleteDocument(replaced.id))
            val afterDelete = awaitState { state ->
                state.documentsByCourse[courseId].orEmpty().isEmpty() &&
                    (state.documentCountByCourse[courseId] ?: 0) == 0
            }
            assertEquals(0, afterDelete.documentCountByCourse[courseId] ?: 0)
            assertTrue(afterDelete.coursesWithSections.any { it.course.id == courseId })
            assertEquals(0, db.documentDao().countDocuments())
        }

    // ------------------------------------------------------------------ F
    @Test
    fun `archive moves course out of active views preserves history and restore and delete work`() =
        runBlocking {
            val courseId = seedCourse(code = "HIST101", enrolled = true, selected = true)
            val sectionId = db.sectionDao().getSectionsByCourseId(courseId).single().id
            repository.insertDocument(
                ir.courseplanner.app.data.model.CourseDocument(
                    courseId = courseId,
                    title = "جزوه تاریخ",
                    fileUri = "content://docs/hist.pdf"
                )
            )
            repository.markAttendance(
                sectionId = sectionId,
                dateEpochDay = 20_200L,
                startTime = "10:00",
                endTime = "11:30",
                status = AttendanceStatus.PRESENT
            )
            awaitState { state ->
                state.coursesWithSections.any { it.course.id == courseId } &&
                    state.sectionsByCourse[courseId]?.single()?.section?.isEnrolled == true &&
                    state.attendanceByCourse[courseId]?.recorded == 1
            }

            // Open details then archive: details closes automatically.
            viewModel.onCoursesEvent(CoursesEvent.OpenCourseDetails(courseId))
            assertEquals(courseId, viewModel.coursesUiState.value.detailsCourseId)

            viewModel.onCoursesEvent(CoursesEvent.ArchiveCourse(courseId, "درس HIST101"))
            val archived = awaitState { state ->
                state.archivedCoursesWithSections.any { it.course.id == courseId } &&
                    state.coursesWithSections.none { it.course.id == courseId } &&
                    state.filteredCourses.none { it.course.id == courseId } &&
                    state.enrolledSections.isEmpty()
            }
            assertTrue(archived.coursesWithSections.none { it.course.id == courseId })
            assertTrue(archived.filteredCourses.none { it.course.id == courseId })
            assertNull("archiving the open course closes details", archived.detailsCourseId)
            assertEquals(0, archived.enrolledSections.size)
            val archivedCourse = archived.archivedCoursesWithSections.single { it.course.id == courseId }
            assertTrue(archivedCourse.course.isArchived)
            assertFalse(archivedCourse.course.isSelectedForGeneration)
            assertEquals(1, archived.sectionsByCourse[courseId]?.size)
            assertEquals(1, archived.sectionsByCourse[courseId]?.single()?.sessions?.size)
            assertEquals(1, archived.documentsByCourse[courseId]?.size)
            assertEquals(1, archived.attendanceByCourse[courseId]?.recorded)
            assertEquals(1, archived.documentCountByCourse[courseId])

            // Archived changes are read-only: adding a group fails with inline feedback.
            viewModel.onCoursesEvent(
                CoursesEvent.AddSectionToCourse(
                    courseId = courseId,
                    sectionCode = "02",
                    instructor = "",
                    examDate = "",
                    examStartTime = "",
                    examEndTime = "",
                    sessions = emptyList()
                )
            )
            val blocked = awaitFeedback(CourseFormKind.ADD_SECTION)
            assertFalse(blocked.success)
            assertTrue(blocked.message.contains("آرشیو"))
            assertEquals(1, db.sectionDao().getSectionsByCourseId(courseId).size)

            // Viewing the archive scope lists the archived course.
            viewModel.onCoursesEvent(CoursesEvent.SetStatusFilter(CourseStatusFilter.ARCHIVED))
            awaitState { state ->
                state.filteredCourses.singleOrNull()?.course?.id == courseId
            }

            // Restore: back to active, history still intact, re-add is explicit.
            viewModel.onCoursesEvent(CoursesEvent.RestoreCourse(courseId, "درس HIST101"))
            val restored = awaitState { state ->
                state.coursesWithSections.any { it.course.id == courseId } &&
                    state.archivedCoursesWithSections.none { it.course.id == courseId }
            }
            assertFalse(restored.coursesWithSections.single { it.course.id == courseId }.course.isArchived)
            assertTrue(restored.archivedCoursesWithSections.isEmpty())
            assertFalse(
                "restore does not silently re-enroll the old group",
                restored.sectionsByCourse[courseId]!!.any { it.section.isEnrolled }
            )
            assertEquals(1, restored.documentsByCourse[courseId]?.size)
            assertEquals(1, restored.attendanceByCourse[courseId]?.recorded)
            assertEquals(1, db.documentDao().countDocuments())

            // Permanent delete removes it from both lists and cascades history.
            viewModel.onCoursesEvent(CoursesEvent.DeleteCourse(courseId, "درس HIST101"))
            val deleted = awaitState { state ->
                state.coursesWithSections.none { it.course.id == courseId } &&
                    state.archivedCoursesWithSections.none { it.course.id == courseId } &&
                    state.detailsCourseId == null
            }
            assertTrue(deleted.coursesWithSections.none { it.course.id == courseId })
            assertEquals(0, db.courseDao().getCourseCount())
            assertEquals(0, db.documentDao().countDocuments())
            assertEquals(0, db.attendanceDao().getAttendanceCount())
        }

    // ------------------------------------------------------------------ G
    @Test
    fun `search and combinable filters narrow correctly and reset restores defaults`() =
        runBlocking {
            val dataId = seedCourse(
                code = "CE205", name = "ساختمان داده", department = "مهندسی کامپیوتر",
                credits = 3, selected = true, enrolled = true, instructor = "دکتر کریمی", day = 0
            )
            val mathId = seedCourse(
                code = "MATH101", name = "ریاضی ۱", department = "علوم پایه",
                credits = 4, selected = true, enrolled = false, instructor = "دکتر رضایی", day = 1
            )
            val artId = db.courseDao().insertCourse(
                Course(code = "ART100", name = "تاریخ هنر", department = "هنر", credits = 2, degree = "کارشناسی")
            )
            repository.insertDocument(
                ir.courseplanner.app.data.model.CourseDocument(courseId = dataId, title = "جزوه")
            )
            // One archived course must never leak into active scopes.
            val archivedId = seedCourse(code = "OLD100", name = "درس قدیمی", selected = false)
            repository.archiveCourse(archivedId)

            val initial = awaitState { state ->
                state.coursesWithSections.size == 3 && state.archivedCoursesWithSections.size == 1 &&
                    state.documentCountByCourse[dataId] == 1 && state.sectionsByCourse[mathId]?.size == 1
            }
            assertEquals(setOf(dataId, mathId), initial.filteredCourses.map { it.course.id }.toSet())

            // Search by instructor narrows immediately.
            viewModel.onCoursesEvent(CoursesEvent.SearchQueryChange("کریمی"))
            awaitState { it.filteredCourses.map { c -> c.course.id } == listOf(dataId) }
            // Search is tracked separately from the advanced-filter badge count.
            assertEquals(0, viewModel.activeFilterCount())

            // Search by group code + schedule token.
            viewModel.onCoursesEvent(CoursesEvent.SearchQueryChange("گروه ۰۱"))
            awaitState { it.filteredCourses.map { c -> c.course.id }.toSet() == setOf(dataId, mathId) }
            // Search by code across all active scope.
            viewModel.onCoursesEvent(CoursesEvent.SetStatusFilter(CourseStatusFilter.ALL))
            viewModel.onCoursesEvent(CoursesEvent.SearchQueryChange("art100"))
            awaitState { it.filteredCourses.map { c -> c.course.id } == listOf(artId) }
            // Archived scope matches only archived rows and never active ones.
            viewModel.onCoursesEvent(CoursesEvent.SearchQueryChange(""))
            viewModel.onCoursesEvent(CoursesEvent.SetStatusFilter(CourseStatusFilter.ARCHIVED))
            awaitState { it.filteredCourses.map { c -> c.course.id } == listOf(archivedId) }

            // Reset, then combine filters on the active catalog.
            viewModel.onCoursesEvent(CoursesEvent.ClearCourseFilters)
            val reset = awaitState { state ->
                state.searchQuery.isEmpty() &&
                    state.statusFilter == CourseStatusFilter.MY_COURSES &&
                    state.filteredCourses.map { it.course.id }.toSet() == setOf(dataId, mathId)
            }
            assertEquals(CourseGroupFilter.ALL, reset.groupFilter)
            assertEquals(CourseMaterialFilter.ALL, reset.materialFilter)
            assertEquals(CourseUnitsFilter.ALL, reset.unitsFilter)
            assertEquals(CourseDegreeFilter.ALL, reset.degreeFilter)
            assertNull(reset.dayFilter)
            assertFalse(reset.onlyWithSessions)
            assertNull(reset.selectedDept)
            assertEquals(0, viewModel.activeFilterCount())

            // Status = ALL (includes catalog-only rows) + units 2 => هنر.
            viewModel.onCoursesEvent(CoursesEvent.SetStatusFilter(CourseStatusFilter.ALL))
            viewModel.onCoursesEvent(CoursesEvent.SetUnitsFilter(CourseUnitsFilter.U2))
            awaitState { it.filteredCourses.map { c -> c.course.id } == listOf(artId) }

            // Group presence filter combines with material filter.
            viewModel.onCoursesEvent(CoursesEvent.ClearCourseFilters)
            viewModel.onCoursesEvent(CoursesEvent.SetStatusFilter(CourseStatusFilter.ALL))
            viewModel.onCoursesEvent(CoursesEvent.SetGroupFilter(CourseGroupFilter.WITHOUT_GROUPS))
            awaitState { it.filteredCourses.map { c -> c.course.id } == listOf(artId) }
            viewModel.onCoursesEvent(CoursesEvent.SetGroupFilter(CourseGroupFilter.WITH_GROUPS))
            viewModel.onCoursesEvent(CoursesEvent.SetMaterialFilter(CourseMaterialFilter.WITH_MATERIALS))
            awaitState { it.filteredCourses.map { c -> c.course.id } == listOf(dataId) }
            viewModel.onCoursesEvent(CoursesEvent.SetMaterialFilter(CourseMaterialFilter.WITHOUT_MATERIALS))
            awaitState { it.filteredCourses.map { c -> c.course.id } == listOf(mathId) }

            // Day filter + in-timetable scope.
            viewModel.onCoursesEvent(CoursesEvent.ClearCourseFilters)
            viewModel.onCoursesEvent(CoursesEvent.SetStatusFilter(CourseStatusFilter.IN_TIMETABLE))
            awaitState { it.filteredCourses.map { c -> c.course.id } == listOf(dataId) }
            viewModel.onCoursesEvent(CoursesEvent.SetDayFilter(1))
            awaitState { it.filteredCourses.isEmpty() }
            viewModel.onCoursesEvent(CoursesEvent.ClearCourseFilters)
            viewModel.onCoursesEvent(CoursesEvent.SetStatusFilter(CourseStatusFilter.ALL))
            viewModel.onCoursesEvent(CoursesEvent.SetDayFilter(1))
            awaitState { it.filteredCourses.map { c -> c.course.id } == listOf(mathId) }
            viewModel.onCoursesEvent(CoursesEvent.SetOnlyWithSessions(true))
            awaitState { it.filteredCourses.map { c -> c.course.id } == listOf(mathId) }
            // Department filter combines with the rest.
            viewModel.onCoursesEvent(CoursesEvent.SelectDepartment("علوم پایه"))
            awaitState { it.filteredCourses.map { c -> c.course.id } == listOf(mathId) }
            viewModel.onCoursesEvent(CoursesEvent.SetDegreeFilter(CourseDegreeFilter.KARDANI))
            awaitState { it.filteredCourses.isEmpty() }

            // Reset returns the workspace default.
            viewModel.onCoursesEvent(CoursesEvent.ClearCourseFilters)
            val finalState = awaitState { state ->
                state.searchQuery.isEmpty() && state.statusFilter == CourseStatusFilter.MY_COURSES &&
                    state.filteredCourses.map { it.course.id }.toSet() == setOf(dataId, mathId)
            }
            assertEquals(0, viewModel.activeFilterCount())
            assertTrue(finalState.filteredCourses.none { it.course.isArchived })
        }

    // ------------------------------------------------------------------ H
    @Test
    fun `details view opens closes and attendance link navigates to attendance destination`() =
        runBlocking {
            val courseId = seedCourse(code = "DET101", selected = true, enrolled = true)
            awaitState { state -> state.coursesWithSections.any { it.course.id == courseId } }

            viewModel.onCoursesEvent(CoursesEvent.OpenCourseDetails(courseId))
            assertEquals(courseId, viewModel.coursesUiState.value.detailsCourseId)
            assertEquals(courseId, viewModel.detailsCourseId.value)

            // Attendance button in details goes to the real attendance screen.
            viewModel.onCoursesEvent(CoursesEvent.Navigate(AppDestination.ATTENDANCE))
            assertEquals(AppDestination.ATTENDANCE, viewModel.currentDestination.value)
            viewModel.navigateTo(AppDestination.COURSES)

            // Closing returns to the list without touching the data.
            viewModel.onCoursesEvent(CoursesEvent.CloseCourseDetails)
            assertNull(viewModel.coursesUiState.value.detailsCourseId)
            assertTrue(viewModel.coursesUiState.value.coursesWithSections.any { it.course.id == courseId })

            // Archived details can also be opened, and deleting closes them.
            viewModel.onCoursesEvent(CoursesEvent.ArchiveCourse(courseId, "درس DET101"))
            awaitState { it.archivedCoursesWithSections.any { c -> c.course.id == courseId } }
            viewModel.onCoursesEvent(CoursesEvent.OpenCourseDetails(courseId))
            assertEquals(courseId, viewModel.coursesUiState.value.detailsCourseId)
            viewModel.onCoursesEvent(CoursesEvent.DeleteCourse(courseId, "درس DET101"))
            awaitState { state -> state.detailsCourseId == null && state.archivedCoursesWithSections.isEmpty() }
            assertNull(viewModel.coursesUiState.value.detailsCourseId)
        }
}
