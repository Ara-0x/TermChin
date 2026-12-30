package ir.courseplanner.app.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import ir.courseplanner.app.data.model.AttendanceStats
import ir.courseplanner.app.data.model.ClassSession
import ir.courseplanner.app.data.model.Course
import ir.courseplanner.app.data.model.CourseDocument
import ir.courseplanner.app.data.model.CourseSection
import ir.courseplanner.app.data.model.CourseWithSections
import ir.courseplanner.app.data.model.DocumentCategory
import ir.courseplanner.app.data.model.PassedCourse
import ir.courseplanner.app.data.model.SectionWithDetails
import ir.courseplanner.app.data.model.SectionWithSessions
import ir.courseplanner.app.ui.CourseGroupFilter
import ir.courseplanner.app.ui.CourseMaterialFilter
import ir.courseplanner.app.ui.CourseStatusFilter
import ir.courseplanner.app.ui.presentation.courses.CourseFormFeedback
import ir.courseplanner.app.ui.presentation.courses.CourseFormKind
import ir.courseplanner.app.ui.presentation.courses.CoursesEvent
import ir.courseplanner.app.ui.presentation.courses.CoursesUiState
import ir.courseplanner.app.ui.theme.MyApplicationTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * UI contracts for the redesigned Courses center:
 * - header summary, search, collapsible filters, scope chips and matching count;
 * - course card one-tap details/toggles and overflow actions;
 * - explicit confirmation dialogs for group and course deletion;
 * - dedicated details view (schedule, groups, materials, attendance link);
 * - loading/empty/no-results/onboarding states;
 * - dialogs keep user input on inline validation errors.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w411dp-h1400dp-xhdpi")
class CoursesScreenTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    // ---------------------------------------------------------------- fixtures

    private fun cws(
        id: Long,
        code: String,
        name: String = "درس $code",
        department: String = "مهندسی کامپیوتر",
        credits: Int = 3,
        selected: Boolean = true,
        enrolled: Boolean = false,
        archived: Boolean = false,
        sectionCode: String = "01",
        instructor: String = "دکتر کریمی",
        sessions: List<ClassSession>? = listOf(
            ClassSession(
                id = id * 100,
                sectionId = id * 10,
                dayOfWeek = 0,
                startTime = "08:00",
                endTime = "10:00",
                location = "کلاس ۱۰۱"
            )
        ),
    ): CourseWithSections {
        val course = Course(
            id = id,
            code = code,
            name = name,
            department = department,
            credits = credits,
            degree = "کارشناسی",
            isSelectedForGeneration = selected && !archived,
            isArchived = archived
        )
        val section = CourseSection(
            id = id * 10,
            courseId = id,
            sectionCode = sectionCode,
            instructor = instructor,
            isEnrolled = enrolled && !archived
        )
        return CourseWithSections(
            course = course,
            sections = listOf(SectionWithSessions(section, sessions.orEmpty()))
        )
    }

    private fun setState(
        state: CoursesUiState,
        events: MutableList<CoursesEvent> = mutableListOf(),
    ) {
        composeTestRule.setContent {
            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
                MyApplicationTheme {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(MaterialTheme.colorScheme.background)
                    ) {
                        CoursesContent(
                            state = state,
                            onEvent = { events += it }
                        )
                    }
                }
            }
        }
    }

    private fun buildState(
        active: List<CourseWithSections> = emptyList(),
        archived: List<CourseWithSections> = emptyList(),
        filtered: List<CourseWithSections> = active,
        documents: Map<Long, List<CourseDocument>> = emptyMap(),
        attendance: Map<Long, AttendanceStats> = emptyMap(),
        archivedTerms: Map<Long, String> = emptyMap(),
        enrolledSectionsOverride: List<SectionWithDetails>? = null,
        passedCourses: List<PassedCourse> = emptyList(),
        detailsCourseId: Long? = null,
        statusFilter: CourseStatusFilter = CourseStatusFilter.MY_COURSES,
        groupFilter: CourseGroupFilter = CourseGroupFilter.ALL,
        materialFilter: CourseMaterialFilter = CourseMaterialFilter.ALL,
        searchQuery: String = "",
        isLoading: Boolean = false,
        catalogOnlyCourseCount: Int = 0,
        selectedDept: String? = null,
    ): CoursesUiState {
        val all = active + archived
        val sectionsByCourse = all.associate { cws ->
            cws.course.id to cws.sections.map { s ->
                SectionWithDetails(section = s.section, course = cws.course, sessions = s.sessions)
            }
        }
        val enrolled = enrolledSectionsOverride
            ?: sectionsByCourse.values.flatten().filter { it.section.isEnrolled }
        val docCounts = documents.mapValues { (_, docs) -> docs.size }
        return CoursesUiState(
            searchQuery = searchQuery,
            selectedDept = selectedDept,
            statusFilter = statusFilter,
            groupFilter = groupFilter,
            materialFilter = materialFilter,
            filteredCourses = filtered,
            coursesWithSections = active,
            archivedCoursesWithSections = archived,
            sectionsByCourse = sectionsByCourse,
            documentsByCourse = documents,
            documentCountByCourse = docCounts,
            departmentNames = listOf("همه") + all.map { it.course.department }.filter { it.isNotBlank() }.distinct(),
            catalogOnlyCourseCount = catalogOnlyCourseCount,
            enrolledSections = enrolled,
            passedCourses = passedCourses,
            passedCourseCodes = passedCourses.map { it.code }.toSet(),
            attendanceByCourse = attendance,
            lastArchivedTermByCourse = archivedTerms,
            detailsCourseId = detailsCourseId,
            isLoading = isLoading,
        )
    }

    // ---------------------------------------------------------------- list screen

    @Test
    fun `header summary search filter scope chips and add course dialog are wired`() {
        val active = listOf(
            cws(1, "CE205", "ساختمان داده", enrolled = true, selected = true),
            cws(2, "MATH101", "ریاضی ۱", department = "علوم پایه", credits = 4, selected = true, enrolled = false,
                instructor = "دکتر رضایی", sectionCode = "02"),
        )
        val archived = listOf(cws(3, "OLD100", "درس آرشیوی", archived = true, selected = false))
        val docs = mapOf(
            1L to listOf(
                CourseDocument(
                    id = 10,
                    courseId = 1,
                    title = "سرفصل درس",
                    category = DocumentCategory.PAMPHLET,
                    fileUri = "content://docs/syllabus.pdf",
                    fileName = "syllabus.pdf",
                    fileSizeBytes = 2048
                )
            )
        )
        val events = mutableListOf<CoursesEvent>()
        val state = buildState(
            active = active,
            archived = archived,
            filtered = active,
            documents = docs,
            attendance = mapOf(1L to AttendanceStats(present = 4, absent = 1, late = 1, excused = 0, unrecorded = 1)),
            archivedTerms = mapOf(3L to "نیم‌سال اول ۱۴۰۴"),
            passedCourses = listOf(PassedCourse(code = "OLD999", name = "درس گذرانده", credits = 2))
        )
        setState(state, events)

        // Header + honest summary (active only; archived kept separate).
        composeTestRule.onNodeWithTag("summary_courses").assertExists().assertTextContains("۲ درس فعال", substring = true)
        composeTestRule.onNodeWithTag("summary_units").assertExists().assertTextContains("۷ واحد", substring = true)
        composeTestRule.onNodeWithTag("summary_timetable").assertExists().assertTextContains("۱ در برنامه هفتگی", substring = true)
        composeTestRule.onNodeWithTag("summary_archived").assertExists().assertTextContains("۱ آرشیو", substring = true)
        composeTestRule.onNodeWithTag("add_course_button").assertIsDisplayed()
        composeTestRule.onNodeWithTag("fab_add_course").assertExists()
        composeTestRule.onNodeWithTag("course_search_input").assertExists()
        composeTestRule.onNodeWithTag("course_filter_button").assertExists()
        composeTestRule.onNodeWithTag("courses_result_count").assertExists()
            .assertTextContains("نمایش ۲ از ۲ درس", substring = true)
        composeTestRule.onNodeWithTag("status_filter_MY_COURSES").assertExists()
        composeTestRule.onNodeWithTag("status_filter_ALL").assertExists()
        composeTestRule.onNodeWithTag("status_filter_IN_TIMETABLE").assertExists()
        composeTestRule.onNodeWithTag("status_filter_NOT_IN_TIMETABLE").assertExists()
        composeTestRule.onNodeWithTag("status_filter_ARCHIVED").assertExists()
        composeTestRule.onNodeWithTag("open_passed_courses").assertExists()
        composeTestRule.onNodeWithTag("course_sort_control").assertExists()

        // Cards show real facts; archived rows are not mixed into the active grid.
        composeTestRule.onNodeWithTag("course_card_CE205").assertExists()
        composeTestRule.onNodeWithTag("course_card_MATH101").assertExists()
        composeTestRule.onNodeWithText("درس آرشیوی").assertDoesNotExist()
        composeTestRule.onNodeWithTag("course_docs_chip_CE205").assertExists()

        // Search emits every keystroke; sort cycles; scope chips emit real filters.
        composeTestRule.onNodeWithTag("course_search_input").performTextReplacement("کریمی")
        composeTestRule.onNodeWithTag("course_sort_control").performSemanticsAction(SemanticsActions.OnClick)
        composeTestRule.onNodeWithTag("status_filter_IN_TIMETABLE").performSemanticsAction(SemanticsActions.OnClick)
        composeTestRule.onNodeWithTag("status_filter_ARCHIVED").performSemanticsAction(SemanticsActions.OnClick)
        composeTestRule.onNodeWithTag("open_passed_courses").performSemanticsAction(SemanticsActions.OnClick)
        composeTestRule.onNodeWithTag("summary_archived").performSemanticsAction(SemanticsActions.OnClick)

        assertTrue(events.any { it is CoursesEvent.SearchQueryChange && it.query == "کریمی" })
        assertTrue(events.any { it is CoursesEvent.SetSortOrder })
        assertTrue(events.any { it is CoursesEvent.SetStatusFilter && it.filter == CourseStatusFilter.IN_TIMETABLE })
        assertTrue(events.any { it is CoursesEvent.SetStatusFilter && it.filter == CourseStatusFilter.ARCHIVED })
        assertTrue(events.any { it is CoursesEvent.OpenPassedCourses })

        // Prominent header Add Course opens the manual form using existing model fields.
        composeTestRule.onNodeWithTag("add_course_button").performSemanticsAction(SemanticsActions.OnClick)
        composeTestRule.onNodeWithTag("input_course_name").assertExists()
        composeTestRule.onNodeWithTag("input_course_code").assertExists()
        composeTestRule.onNodeWithTag("input_course_section_code").assertExists()
        composeTestRule.onNodeWithTag("submit_add_course_button").assertExists()
    }

    @Test
    fun `advanced filters expand combine reset and show matching count`() {
        val active = listOf(cws(1, "CE205", enrolled = true))
        val archived = listOf(cws(3, "OLD100", archived = true))
        val events = mutableListOf<CoursesEvent>()
        val state = buildState(
            active = active,
            archived = archived,
            filtered = emptyList(),
            statusFilter = CourseStatusFilter.ALL,
            searchQuery = "چیزی",
        )
        setState(state, events)

        composeTestRule.onNodeWithTag("course_advanced_filters").assertDoesNotExist()
        composeTestRule.onNodeWithTag("course_filter_button").performSemanticsAction(SemanticsActions.OnClick)
        composeTestRule.onNodeWithTag("course_advanced_filters").assertExists()
        composeTestRule.onNodeWithTag("filter_result_count").assertTextContains("۰ نتیجه", substring = true)

        composeTestRule.onNodeWithTag("group_filter_WITH_GROUPS").performSemanticsAction(SemanticsActions.OnClick)
        composeTestRule.onNodeWithTag("material_filter_WITH_MATERIALS").assertExists()
            .performSemanticsAction(SemanticsActions.OnClick)
        composeTestRule.onNodeWithTag("material_filter_WITHOUT_MATERIALS")
            .performSemanticsAction(SemanticsActions.OnClick)
        composeTestRule.onNodeWithTag("clear_filters_button").performSemanticsAction(SemanticsActions.OnClick)

        assertTrue(events.any { it is CoursesEvent.SetGroupFilter && it.filter == CourseGroupFilter.WITH_GROUPS })
        assertTrue(events.any { it is CoursesEvent.SetMaterialFilter && it.filter == CourseMaterialFilter.WITH_MATERIALS })
        assertTrue(events.any { it is CoursesEvent.SetMaterialFilter && it.filter == CourseMaterialFilter.WITHOUT_MATERIALS })
        assertTrue(events.any { it is CoursesEvent.ClearCourseFilters })
    }

    @Test
    fun `course card real-state toggles details overflow archive delete and group confirmation work`() {
        val course = cws(1, "CE205", "ساختمان داده", enrolled = true, selected = true)
        val archived = cws(3, "OLD100", "درس آرشیوی", archived = true, selected = false)
        val events = mutableListOf<CoursesEvent>()
        val state = buildState(
            active = listOf(course),
            archived = listOf(archived),
            filtered = listOf(course),
            statusFilter = CourseStatusFilter.ALL,
        )
        setState(state, events)

        // Timetable toggle reflects real enrollment (enrolled -> emits false).
        composeTestRule.onNodeWithTag("course_timetable_toggle_CE205")
            .performSemanticsAction(SemanticsActions.OnClick)
        assertTrue(events.any { it is CoursesEvent.ToggleCourseTimetable && it.courseId == 1L && !it.inTimetable })

        // Planner toggle mirrors selected flag.
        composeTestRule.onNodeWithTag("course_generator_switch_CE205")
            .performSemanticsAction(SemanticsActions.OnClick)
        assertTrue(
            events.any {
                it is CoursesEvent.ToggleCourseSelectedForGeneration && it.courseId == 1L && !it.isSelected
            }
        )

        // One-tap details.
        composeTestRule.onNodeWithTag("course_details_button_CE205").performSemanticsAction(SemanticsActions.OnClick)
        assertTrue(events.any { it is CoursesEvent.OpenCourseDetails && it.courseId == 1L })

        // Documents chip opens the existing documents screen for that course.
        composeTestRule.onNodeWithTag("course_docs_chip_CE205").performSemanticsAction(SemanticsActions.OnClick)
        assertTrue(events.any { it is CoursesEvent.OpenCourseDocuments && it.courseId == 1L })

        // Group drawer is closed by default; expanding reveals group + section actions.
        composeTestRule.onNodeWithText("گروه ۰۱").assertDoesNotExist()
        composeTestRule.onNodeWithTag("course_sections_toggle_CE205").performSemanticsAction(SemanticsActions.OnClick)
        composeTestRule.onNodeWithText("گروه ۰۱").assertExists()

        // Removing a group requires explicit confirmation and keeps the card in place.
        val sectionId = course.sections.single().section.id
        composeTestRule.onNodeWithTag("section_delete_$sectionId").performSemanticsAction(SemanticsActions.OnClick)
        composeTestRule.onNodeWithTag("confirm_delete_section_button").assertExists()
        composeTestRule.onNodeWithText("خود درس و سایر گروه‌ها باقی می‌مانند.", substring = true).assertExists()
        assertTrue(events.none { it is CoursesEvent.DeleteSection })
        composeTestRule.onNodeWithTag("confirm_delete_section_button").performSemanticsAction(SemanticsActions.OnClick)
        assertTrue(events.any { it is CoursesEvent.DeleteSection && it.sectionId == sectionId })

        // Overflow menu: archive is immediate, delete asks for explicit confirmation.
        composeTestRule.onNodeWithTag("course_menu_button_CE205").performSemanticsAction(SemanticsActions.OnClick)
        composeTestRule.onNodeWithText("انتقال به آرشیو").assertExists()
        composeTestRule.onNodeWithText("انتقال به آرشیو").performSemanticsAction(SemanticsActions.OnClick)
        assertTrue(events.any { it is CoursesEvent.ArchiveCourse && it.courseId == 1L })

        composeTestRule.onNodeWithTag("course_menu_button_CE205").performSemanticsAction(SemanticsActions.OnClick)
        composeTestRule.onNodeWithText("حذف درس").assertExists()
        composeTestRule.onNodeWithText("حذف درس").performSemanticsAction(SemanticsActions.OnClick)
        composeTestRule.onNodeWithTag("confirm_delete_course_button").assertExists()
        assertTrue(events.none { it is CoursesEvent.DeleteCourse })
        // Active delete dialog warns about history loss and uses non-permanent wording.
        composeTestRule.onNodeWithText("بله، حذف کن").assertExists()
        composeTestRule.onNodeWithTag("confirm_delete_course_button").performSemanticsAction(SemanticsActions.OnClick)
        assertTrue(events.any { it is CoursesEvent.DeleteCourse && it.courseId == 1L })
    }

    @Test
    fun `archived card shows restore strip preserved term and permanent delete confirmation`() {
        val archived = cws(3, "OLD100", "درس آرشیوی", archived = true, selected = false)
        val events = mutableListOf<CoursesEvent>()
        val state = buildState(
            active = emptyList(),
            archived = listOf(archived),
            filtered = listOf(archived),
            archivedTerms = mapOf(3L to "نیم‌سال اول ۱۴۰۴"),
            statusFilter = CourseStatusFilter.ARCHIVED,
        )
        setState(state, events)

        composeTestRule.onNodeWithTag("course_card_OLD100").assertExists()
        composeTestRule.onNodeWithTag("course_timetable_toggle_OLD100").assertDoesNotExist()
        composeTestRule.onNodeWithTag("course_restore_OLD100").assertExists()
            .performSemanticsAction(SemanticsActions.OnClick)
        assertTrue(events.any { it is CoursesEvent.RestoreCourse && it.courseId == 3L })

        composeTestRule.onNodeWithTag("course_menu_button_OLD100").performSemanticsAction(SemanticsActions.OnClick)
        composeTestRule.onNodeWithText("حذف دائمی درس").assertExists()
            .performSemanticsAction(SemanticsActions.OnClick)
        composeTestRule.onNodeWithText("بله، حذف دائمی").assertExists()
        composeTestRule.onNodeWithTag("confirm_delete_course_button").assertExists()
        assertTrue(events.none { it is CoursesEvent.DeleteCourse })
        composeTestRule.onNodeWithTag("confirm_delete_course_button").performSemanticsAction(SemanticsActions.OnClick)
        assertTrue(events.any { it is CoursesEvent.DeleteCourse && it.courseId == 3L })
    }

    // ---------------------------------------------------------------- details view

    @Test
    fun `details view shows overview schedule groups materials attendance and routes actions`() {
        val course = cws(1, "CE205", "ساختمان داده", enrolled = true, selected = true)
        val doc = CourseDocument(
            id = 10,
            courseId = 1,
            title = "سرفصل درس",
            category = DocumentCategory.PAMPHLET,
            contentNotes = "فصل اول",
            fileUri = "content://docs/syllabus.pdf",
            fileName = "syllabus.pdf",
            fileSizeBytes = 2048
        )
        val events = mutableListOf<CoursesEvent>()
        val state = buildState(
            active = listOf(course),
            filtered = listOf(course),
            documents = mapOf(1L to listOf(doc)),
            attendance = mapOf(1L to AttendanceStats(present = 4, absent = 1, late = 1, excused = 0, unrecorded = 1)),
            detailsCourseId = 1L,
        )
        setState(state, events)

        composeTestRule.onNodeWithTag("course_details_view").assertExists()
        composeTestRule.onNodeWithTag("course_details_overview").assertExists()
        composeTestRule.onNodeWithTag("course_details_name").assertTextContains("ساختمان داده")
        composeTestRule.onNodeWithTag("course_details_schedule").assertExists()
        composeTestRule.onNodeWithTag("course_details_groups").assertExists()
        composeTestRule.onNodeWithTag("course_details_documents").assertExists()
        composeTestRule.onNodeWithTag("course_details_attendance_section").assertExists()
        composeTestRule.onNodeWithTag("course_document_10").assertExists()
        composeTestRule.onNodeWithText("مشاهده فایل").assertExists()
        composeTestRule.onNodeWithText("حاضر ۴").assertExists()
        composeTestRule.onNodeWithText("غایب ۱").assertExists()
        // The FAB is hidden in details view.
        composeTestRule.onNodeWithTag("fab_add_course").assertDoesNotExist()

        composeTestRule.onNodeWithTag("details_timetable_toggle").performSemanticsAction(SemanticsActions.OnClick)
        assertTrue(events.any { it is CoursesEvent.ToggleCourseTimetable && it.courseId == 1L && !it.inTimetable })
        composeTestRule.onNodeWithTag("details_generator_toggle").performSemanticsAction(SemanticsActions.OnClick)
        assertTrue(events.any { it is CoursesEvent.ToggleCourseSelectedForGeneration && it.courseId == 1L && !it.isSelected })

        composeTestRule.onNodeWithTag("document_bookmark_10").performSemanticsAction(SemanticsActions.OnClick)
        assertTrue(events.any { it is CoursesEvent.ToggleDocumentBookmark && it.documentId == 10L && it.isBookmarked })

        composeTestRule.onNodeWithTag("course_details_attendance").performSemanticsAction(SemanticsActions.OnClick)
        assertTrue(
            events.any {
                it is CoursesEvent.Navigate && it.destination == ir.courseplanner.app.ui.AppDestination.ATTENDANCE
            }
        )

        // Deleting a material asks for confirmation first.
        composeTestRule.onNodeWithTag("document_delete_10").performSemanticsAction(SemanticsActions.OnClick)
        composeTestRule.onNodeWithTag("confirm_delete_document_button").assertExists()
        assertTrue(events.none { it is CoursesEvent.DeleteDocument })
        composeTestRule.onNodeWithTag("confirm_delete_document_button").performSemanticsAction(SemanticsActions.OnClick)
        assertTrue(events.any { it is CoursesEvent.DeleteDocument && it.documentId == 10L })

        // Edit course + add group + add document dialogs open from details.
        composeTestRule.onNodeWithTag("course_details_edit_course").performSemanticsAction(SemanticsActions.OnClick)
        composeTestRule.onNodeWithTag("input_edit_course_name").assertExists()
        composeTestRule.onNodeWithText("انصراف").performSemanticsAction(SemanticsActions.OnClick)

        composeTestRule.onNodeWithTag("course_details_add_section").performSemanticsAction(SemanticsActions.OnClick)
        composeTestRule.onNodeWithTag("input_section_code").assertExists()
        composeTestRule.onNodeWithText("انصراف").performSemanticsAction(SemanticsActions.OnClick)

        composeTestRule.onNodeWithTag("course_details_add_document").performSemanticsAction(SemanticsActions.OnClick)
        composeTestRule.onNodeWithTag("input_document_title").assertExists()
        composeTestRule.onNodeWithText("انصراف").performSemanticsAction(SemanticsActions.OnClick)

        composeTestRule.onNodeWithTag("course_details_back").performSemanticsAction(SemanticsActions.OnClick)
        assertTrue(events.any { it is CoursesEvent.CloseCourseDetails })
    }

    @Test
    fun `archived details are read-only with preserved term and restore action`() {
        val archived = cws(3, "OLD100", "درس آرشیوی", archived = true, selected = false)
        val events = mutableListOf<CoursesEvent>()
        val state = buildState(
            active = emptyList(),
            archived = listOf(archived),
            filtered = listOf(archived),
            archivedTerms = mapOf(3L to "نیم‌سال اول ۱۴۰۴"),
            statusFilter = CourseStatusFilter.ARCHIVED,
            detailsCourseId = 3L,
        )
        setState(state, events)

        composeTestRule.onNodeWithTag("course_details_view").assertExists()
        composeTestRule.onNodeWithText("آخرین ترم: نیم‌سال اول ۱۴۰۴").assertExists()
        composeTestRule.onNodeWithTag("course_details_add_section").assertDoesNotExist()
        composeTestRule.onNodeWithTag("course_details_add_document").assertDoesNotExist()
        composeTestRule.onNodeWithTag("course_details_edit_course").assertDoesNotExist()
        composeTestRule.onNodeWithTag("details_timetable_toggle").assertDoesNotExist()

        composeTestRule.onNodeWithTag("course_details_restore").assertExists()
            .performSemanticsAction(SemanticsActions.OnClick)
        assertTrue(events.any { it is CoursesEvent.RestoreCourse && it.courseId == 3L })

        composeTestRule.onNodeWithTag("course_details_delete").performSemanticsAction(SemanticsActions.OnClick)
        composeTestRule.onNodeWithText("بله، حذف دائمی").assertExists()
        composeTestRule.onNodeWithTag("confirm_delete_course_button").performSemanticsAction(SemanticsActions.OnClick)
        assertTrue(events.any { it is CoursesEvent.DeleteCourse && it.courseId == 3L })
    }

    // ---------------------------------------------------------------- states

    @Test
    fun `loading state is explicit and never renders an empty list`() {
        setState(buildState(isLoading = true))

        composeTestRule.onNodeWithTag("courses_loading").assertExists()
        composeTestRule.onNodeWithText("در حال بارگذاری دروس…").assertExists()
        composeTestRule.onNodeWithTag("courses_empty_state").assertDoesNotExist()
    }

    @Test
    fun `truly empty catalog offers manual add and opens the dialog`() {
        val events = mutableListOf<CoursesEvent>()
        setState(buildState(), events)

        composeTestRule.onNodeWithTag("courses_empty_state").assertExists()
        composeTestRule.onNodeWithText("کاتالوگ دروس هنوز خالی است.").assertExists()
        composeTestRule.onNodeWithTag("empty_add_manual_button").performSemanticsAction(SemanticsActions.OnClick)
        composeTestRule.onNodeWithTag("input_course_name").assertExists()
    }

    @Test
    fun `archived empty state explains archive and returns to active list`() {
        val active = listOf(cws(1, "CE205", enrolled = true))
        val events = mutableListOf<CoursesEvent>()
        setState(
            buildState(
                active = active,
                archived = emptyList(),
                filtered = emptyList(),
                statusFilter = CourseStatusFilter.ARCHIVED,
            ),
            events
        )

        composeTestRule.onNodeWithText("درسی در آرشیو نیست.").assertExists()
        composeTestRule.onNodeWithTag("empty_back_to_active_button").performSemanticsAction(SemanticsActions.OnClick)
        assertTrue(events.any { it is CoursesEvent.SetStatusFilter && it.filter == CourseStatusFilter.MY_COURSES })
    }

    @Test
    fun `no search results show clear message and reset action`() {
        val active = listOf(cws(1, "CE205", enrolled = true))
        val events = mutableListOf<CoursesEvent>()
        setState(
            buildState(
                active = active,
                filtered = emptyList(),
                searchQuery = "ناموجود",
            ),
            events
        )

        composeTestRule.onNodeWithTag("courses_empty_state").assertExists()
        composeTestRule.onNodeWithText("هیچ درسی با این مشخصات یافت نشد.").assertExists()
        composeTestRule.onNodeWithTag("empty_clear_filters_button").performSemanticsAction(SemanticsActions.OnClick)
        assertTrue(events.any { it is CoursesEvent.ClearCourseFilters })
    }

    @Test
    fun `catalog-only onboarding hints at portal courses and manual add`() {
        val catalogOnly = cws(2, "PHYS204", "فیزیک عمومی", selected = false, enrolled = false)
        val events = mutableListOf<CoursesEvent>()
        setState(
            buildState(
                active = listOf(catalogOnly),
                filtered = emptyList(),
                catalogOnlyCourseCount = 1,
            ),
            events
        )

        composeTestRule.onNodeWithText("کاتالوگ پرتال با ۱ درس آماده است.").assertExists()
        composeTestRule.onNodeWithTag("empty_add_manual_button").assertExists()
    }

    // ---------------------------------------------------------------- dialogs

    @Test
    fun `add course dialog validates required fields and duplicates keeping inputs then submits`() {
        val active = listOf(cws(1, "CE205"))
        val events = mutableListOf<CoursesEvent>()
        setState(buildState(active = active, filtered = active), events)

        composeTestRule.onNodeWithTag("add_course_button").performSemanticsAction(SemanticsActions.OnClick)
        // Required name is enforced inline without emitting an event.
        composeTestRule.onNodeWithTag("submit_add_course_button").performSemanticsAction(SemanticsActions.OnClick)
        composeTestRule.onNodeWithTag("add_course_error").assertExists()
            .assertTextContains("نام درس", substring = true)
        assertTrue(events.none { it is CoursesEvent.AddManualCourse })

        // Fill fields; a normalized duplicate of CE205 is rejected and inputs survive.
        composeTestRule.onNodeWithTag("input_course_name").performTextReplacement("شبکه‌های کامپیوتری")
        composeTestRule.onNodeWithTag("input_course_code").performTextReplacement(" ce 205 ")
        composeTestRule.onNodeWithTag("submit_add_course_button").performSemanticsAction(SemanticsActions.OnClick)
        composeTestRule.onNodeWithTag("add_course_error").assertExists()
            .assertTextContains("قبلاً", substring = true)
        composeTestRule.onNodeWithTag("input_course_name").assertTextContains("شبکه‌های کامپیوتری")
        composeTestRule.onNodeWithTag("input_course_code").assertTextContains("ce 205", substring = true)
        assertTrue(events.none { it is CoursesEvent.AddManualCourse })

        // Fixing the code emits the real add event with existing model fields.
        composeTestRule.onNodeWithTag("input_course_code").performTextReplacement("CE301")
        composeTestRule.onNodeWithTag("submit_add_course_button").performSemanticsAction(SemanticsActions.OnClick)
        val add = events.filterIsInstance<CoursesEvent.AddManualCourse>().single()
        assertEquals("شبکه‌های کامپیوتری", add.name)
        assertEquals("CE301", add.code)
        assertEquals(3, add.credits)
        assertEquals("01", add.sectionCode)
    }

    @Test
    fun `external failure feedback keeps dialog and inputs while success feedback closes it`() {
        val active = listOf(cws(1, "CE205"))
        val events = mutableListOf<CoursesEvent>()
        val feedback = mutableStateOf<CourseFormFeedback?>(null)
        composeTestRule.setContent {
            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
                MyApplicationTheme {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(MaterialTheme.colorScheme.background)
                    ) {
                        CoursesContent(
                            state = buildState(active = active, filtered = active),
                            onEvent = { events += it },
                            feedback = feedback.value
                        )
                    }
                }
            }
        }

        composeTestRule.onNodeWithTag("add_course_button").performSemanticsAction(SemanticsActions.OnClick)
        composeTestRule.onNodeWithTag("input_course_name").performTextReplacement("درس آزمایشی")
        composeTestRule.onNodeWithTag("input_course_code").performTextReplacement("LAB101")

        // Repository-side rejection arrives as feedback: stays open with input intact.
        composeTestRule.runOnIdle {
            feedback.value = CourseFormFeedback(
                id = 1L,
                form = CourseFormKind.ADD_COURSE,
                success = false,
                message = "کد «LAB101» قبلاً ثبت شده است."
            )
        }
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("add_course_error").assertExists()
            .assertTextContains("قبلاً ثبت شده است.", substring = true)
        composeTestRule.onNodeWithTag("input_course_name").assertTextContains("درس آزمایشی")
        composeTestRule.onNodeWithTag("input_course_code").assertTextContains("LAB101")

        // Success feedback of the matching form closes the dialog and clears the one-shot signal.
        composeTestRule.runOnIdle {
            feedback.value = CourseFormFeedback(
                id = 2L,
                form = CourseFormKind.ADD_COURSE,
                success = true,
                message = "درس «درس آزمایشی» اضافه شد."
            )
        }
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("input_course_name").assertDoesNotExist()
        assertTrue(events.any { it is CoursesEvent.ClearCourseFormFeedback })
    }

    @Test
    fun `add group dialog rejects duplicates inline preserves input and emits the unique group`() {
        val course = cws(1, "CE205", "ساختمان داده")
        val events = mutableListOf<CoursesEvent>()
        setState(buildState(active = listOf(course), filtered = listOf(course)), events)

        composeTestRule.onNodeWithTag("course_sections_toggle_CE205").performSemanticsAction(SemanticsActions.OnClick)
        composeTestRule.onNodeWithTag("course_add_section_CE205").performSemanticsAction(SemanticsActions.OnClick)
        composeTestRule.onNodeWithTag("input_section_code").performTextReplacement(" ۰۱ ")
        composeTestRule.onNodeWithTag("submit_section_button").performSemanticsAction(SemanticsActions.OnClick)
        composeTestRule.onNodeWithTag("section_form_error").assertExists()
            .assertTextContains("قبلاً", substring = true)
        composeTestRule.onNodeWithTag("input_section_code").assertTextContains("۰۱", substring = true)
        assertTrue(events.none { it is CoursesEvent.AddSectionToCourse })

        composeTestRule.onNodeWithTag("input_section_code").performTextReplacement("۰۲")
        composeTestRule.onNodeWithTag("submit_section_button").performSemanticsAction(SemanticsActions.OnClick)
        val add = events.filterIsInstance<CoursesEvent.AddSectionToCourse>().single()
        assertEquals(1L, add.courseId)
        assertEquals("۰۲", add.sectionCode)
    }

    @Test
    fun `edit course dialog rejects duplicate code keeping edits and emits update`() {
        val ce = cws(1, "CE205", "ساختمان داده")
        val math = cws(2, "MATH101", "ریاضی ۱", credits = 4)
        val events = mutableListOf<CoursesEvent>()
        setState(buildState(active = listOf(ce, math), filtered = listOf(ce, math)), events)

        composeTestRule.onNodeWithTag("course_menu_button_CE205").performSemanticsAction(SemanticsActions.OnClick)
        composeTestRule.onNodeWithText("ویرایش درس").performSemanticsAction(SemanticsActions.OnClick)
        composeTestRule.onNodeWithTag("input_edit_course_name").performTextReplacement("ساختمان داده ۲")
        composeTestRule.onNodeWithTag("input_edit_course_code").performTextReplacement("math101")
        composeTestRule.onNodeWithTag("submit_edit_course_button").performSemanticsAction(SemanticsActions.OnClick)
        composeTestRule.onNodeWithTag("edit_course_error").assertExists()
            .assertTextContains("قبلاً", substring = true)
        composeTestRule.onNodeWithTag("input_edit_course_name").assertTextContains("ساختمان داده ۲")
        assertTrue(events.none { it is CoursesEvent.UpdateCourse })

        composeTestRule.onNodeWithTag("input_edit_course_code").performTextReplacement("CE299")
        composeTestRule.onNodeWithTag("submit_edit_course_button").performSemanticsAction(SemanticsActions.OnClick)
        val update = events.filterIsInstance<CoursesEvent.UpdateCourse>().single()
        assertEquals(1L, update.courseId)
        assertEquals("ساختمان داده ۲", update.name)
        assertEquals("CE299", update.code)
        assertEquals(3, update.credits)
    }

    // ---------------------------------------------------------------- responsive / RTL

    @Test
    @Config(sdk = [34], qualifiers = "w1400dp-h1000dp-mdpi")
    fun `grid switches between one two and three columns in RTL without horizontal overflow`() {
        val courses = (1..3).map { cws(it.toLong(), "R$it", "درس $it") }
        val state = buildState(active = courses, filtered = courses)
        val widthDp = mutableStateOf(1200.dp)
        composeTestRule.setContent {
            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
                MyApplicationTheme {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(MaterialTheme.colorScheme.background),
                        contentAlignment = Alignment.TopStart
                    ) {
                        Box(
                            modifier = Modifier
                                .width(widthDp.value)
                                .fillMaxHeight()
                                .testTag("responsive_host")
                        ) {
                            CoursesContent(state = state, onEvent = {})
                        }
                    }
                }
            }
        }

        fun assertNoOverflow() {
            val host = composeTestRule.onNodeWithTag("responsive_host").fetchSemanticsNode().boundsInRoot
            courses.forEach { c ->
                val b = composeTestRule.onNodeWithTag("course_card_${c.course.code}")
                    .fetchSemanticsNode().boundsInRoot
                assertTrue("${c.course.code} overflows left: ${b.left} < ${host.left}", b.left >= host.left - 1f)
                assertTrue("${c.course.code} overflows right: ${b.right} > ${host.right}", b.right <= host.right + 1f)
            }
        }

        // Desktop: three cards share the first row.
        val firstRow = courses.map {
            composeTestRule.onNodeWithTag("course_card_${it.course.code}")
                .fetchSemanticsNode().boundsInRoot
        }
        assertTrue("3 columns expected", kotlin.math.abs(firstRow[0].top - firstRow[1].top) < 2f)
        assertTrue("3 columns expected", kotlin.math.abs(firstRow[1].top - firstRow[2].top) < 2f)
        assertNoOverflow()

        // Tablet: two cards in the first row, the third wraps.
        composeTestRule.runOnIdle { widthDp.value = 800.dp }
        composeTestRule.waitForIdle()
        val tablet = courses.map {
            composeTestRule.onNodeWithTag("course_card_${it.course.code}")
                .fetchSemanticsNode().boundsInRoot
        }
        assertTrue("2 columns expected", kotlin.math.abs(tablet[0].top - tablet[1].top) < 2f)
        assertTrue("third card should wrap", tablet[2].top > tablet[0].top + 10f)
        assertNoOverflow()

        // Phone: a single vertical column.
        composeTestRule.runOnIdle { widthDp.value = 360.dp }
        composeTestRule.waitForIdle()
        val phoneTop1 = composeTestRule.onNodeWithTag("course_card_R1").fetchSemanticsNode().boundsInRoot
        val phoneTop2 = composeTestRule.onNodeWithTag("course_card_R2").fetchSemanticsNode().boundsInRoot
        assertTrue("1 column expected", phoneTop2.top > phoneTop1.top + 10f)
        val host = composeTestRule.onNodeWithTag("responsive_host").fetchSemanticsNode().boundsInRoot
        listOf(phoneTop1, phoneTop2).forEach { b ->
            assertTrue("card overflows narrow host", b.left >= host.left - 1f && b.right <= host.right + 1f)
        }
    }

    @Test
    @Config(sdk = [34], qualifiers = "w320dp-h640dp-mdpi")
    fun `narrow phone layout keeps header search filters add button and card within bounds`() {
        val active = listOf(
            cws(1, "CE205", "ساختمان داده", enrolled = true, selected = true),
            cws(2, "MATH101", "ریاضی ۱", department = "علوم پایه", credits = 4, selected = true)
        )
        setState(buildState(active = active, filtered = active))

        val widthPx = with(composeTestRule.density) { 320.dp.toPx() }
        fun assertInside(tag: String) {
            val b = composeTestRule.onNodeWithTag(tag).fetchSemanticsNode().boundsInRoot
            assertTrue("$tag left ${b.left} < 0", b.left >= -1f)
            assertTrue("$tag right ${b.right} > $widthPx", b.right <= widthPx + 1f)
        }

        // Header, search, filter toggle, prominent add and FAB stay on screen.
        listOf(
            "add_course_button",
            "summary_courses",
            "summary_units",
            "summary_timetable",
            "summary_archived",
            "course_search_input",
            "course_filter_button",
            "courses_result_count",
            "course_card_CE205",
            "fab_add_course",
        ).forEach { assertInside(it) }
        // Both the masthead title and the «دروس من» scope chip are on screen.
        assertTrue(composeTestRule.onAllNodesWithText("دروس من").fetchSemanticsNodes().size >= 2)
        composeTestRule.onNodeWithTag("open_passed_courses").assertExists()

        // Advanced filters open without overflowing the narrow viewport.
        composeTestRule.onNodeWithTag("course_filter_button").performSemanticsAction(SemanticsActions.OnClick)
        composeTestRule.onNodeWithTag("course_advanced_filters").assertExists()
        assertInside("course_advanced_filters")
    }

    // ---------------------------------------------------------------- single-flow scrolling G–K

    private fun longActiveList(count: Int = 6): List<CourseWithSections> =
        (1..count).map { i ->
            cws(
                id = i.toLong(),
                code = if (i == 1) "CE205" else "C$i",
                name = if (i == 1) "ساختمان داده" else "درس شماره $i",
                credits = 3
            )
        }

    @Test
    @Config(sdk = [34], qualifiers = "w411dp-h640dp-mdpi")
    fun `whole courses page scrolls as one flow with header moving and last card clear of bottom overlay`() {
        val active = longActiveList(8)
        setState(buildState(active = active, filtered = active))

        // Header is at the top before scrolling; far cards are not composed yet.
        val headerBefore = composeTestRule.onNodeWithTag("summary_courses")
            .fetchSemanticsNode().boundsInRoot
        assertTrue(
            composeTestRule.onAllNodesWithTag("course_card_C8").fetchSemanticsNodes().isEmpty()
        )

        // Scroll the single grid container all the way to the last card.
        composeTestRule.onNodeWithTag("courses_grid")
            .performScrollToNode(hasTestTag("course_card_C8"))
        composeTestRule.waitForIdle()

        val lastCard = composeTestRule.onNodeWithTag("course_card_C8")
            .fetchSemanticsNode().boundsInRoot
        val grid = composeTestRule.onNodeWithTag("courses_grid").fetchSemanticsNode().boundsInRoot
        val host = composeTestRule.onNodeWithTag("course_card_C8").fetchSemanticsNode().boundsInRoot
        assertTrue("last card must be within the viewport", lastCard.height > 0f && lastCard.width > 0f)
        assertTrue(
            "last card overflows viewport horizontally",
            lastCard.left >= grid.left - 1f && lastCard.right <= grid.right + 1f
        )

        // Header scrolled away with the cards (disposed or moved above the viewport).
        val headerNodes = composeTestRule.onAllNodesWithTag("summary_courses").fetchSemanticsNodes()
        if (headerNodes.isNotEmpty()) {
            assertTrue(
                "header stayed fixed while cards scrolled",
                headerNodes.first().boundsInRoot.top < headerBefore.top - 200f
            )
        }

        // Bottom content padding clears the FAB and bottom navigation overlay.
        val bottomClearance = with(composeTestRule.density) { 80.dp.toPx() }
        assertTrue(
            "last card is too close to the bottom edge (${grid.bottom - lastCard.bottom}px)",
            grid.bottom - lastCard.bottom >= bottomClearance
        )
        val fab = composeTestRule.onNodeWithTag("fab_add_course").fetchSemanticsNode().boundsInRoot
        assertTrue(
            "floating action button overlaps the last card",
            lastCard.bottom <= fab.top + 1f
        )
        // Reaching the end leaves the last card fully visible and not clipped.
        composeTestRule.onNodeWithTag("course_card_C8").assertIsDisplayed()
        assertTrue(host.left >= grid.left - 1f)
    }

    @Test
    @Config(sdk = [34], qualifiers = "w411dp-h1400dp-mdpi")
    fun `expanded group sections grow naturally inside the page and scrolling continues to later cards`() {
        val active = longActiveList(5)
        setState(buildState(active = active, filtered = active))

        val firstId = active.first().sections.single().section.id
        composeTestRule.onNodeWithTag("section_item_$firstId").assertDoesNotExist()
        val cardBefore = composeTestRule.onNodeWithTag("course_card_CE205")
            .fetchSemanticsNode().boundsInRoot
        val nextBefore = composeTestRule.onNodeWithTag("course_card_C2")
            .fetchSemanticsNode().boundsInRoot

        composeTestRule.onNodeWithTag("course_sections_toggle_CE205")
            .performSemanticsAction(SemanticsActions.OnClick)
        composeTestRule.waitForIdle()
        composeTestRule.mainClock.advanceTimeBy(500)
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("section_item_$firstId").assertExists()
        composeTestRule.onNodeWithText("گروه ۰۱").assertExists()
        val cardAfter = composeTestRule.onNodeWithTag("course_card_CE205")
            .fetchSemanticsNode().boundsInRoot
        val nextAfter = composeTestRule.onNodeWithTag("course_card_C2")
            .fetchSemanticsNode().boundsInRoot
        assertTrue(
            "expanded group did not grow the card naturally inside the flow " +
                "(before=${cardBefore.height}, after=${cardAfter.height})",
            cardAfter.height > cardBefore.height + 20f
        )
        assertTrue(
            "cards below did not reflow naturally after expansion " +
                "(before=${nextBefore.top}, after=${nextAfter.top})",
            nextAfter.top > nextBefore.top + 20f
        )

        // Expand another card, then keep scrolling the same page to the last card.
        composeTestRule.onNodeWithTag("courses_grid")
            .performScrollToNode(hasTestTag("course_card_C3"))
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("course_sections_toggle_C3")
            .performSemanticsAction(SemanticsActions.OnClick)
        composeTestRule.waitForIdle()
        composeTestRule.mainClock.advanceTimeBy(500)
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("section_item_${active[2].sections.single().section.id}")
            .assertExists()

        composeTestRule.onNodeWithTag("courses_grid")
            .performScrollToNode(hasTestTag("course_card_C5"))
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("course_card_C5").assertIsDisplayed()
        val grid = composeTestRule.onNodeWithTag("courses_grid").fetchSemanticsNode().boundsInRoot
        val last = composeTestRule.onNodeWithTag("course_card_C5").fetchSemanticsNode().boundsInRoot
        assertTrue(
            "later card overflowed after expansion",
            last.left >= grid.left - 1f && last.right <= grid.right + 1f
        )
    }

    @Test
    @Config(sdk = [34], qualifiers = "w411dp-h640dp-mdpi")
    fun `advanced filters expand in the main flow without nested vertical scroll or height cap`() {
        val active = longActiveList(6)
        setState(
            buildState(
                active = active,
                filtered = active,
                selectedDept = "مهندسی کامپیوتر",
            )
        )

        composeTestRule.onNodeWithTag("course_filter_button")
            .performSemanticsAction(SemanticsActions.OnClick)
        composeTestRule.waitForIdle()
        val filters = composeTestRule.onNodeWithTag("course_advanced_filters")
            .fetchSemanticsNode().boundsInRoot
        val uncappedMin = with(composeTestRule.density) { 320.dp.toPx() }
        assertTrue(
            "advanced filters still look height-capped (${filters.height}px)",
            filters.height > uncappedMin
        )

        // The filter panel and the course cards scroll together in the same container.
        val grid = composeTestRule.onNodeWithTag("courses_grid").fetchSemanticsNode().boundsInRoot
        assertTrue(
            "filter panel overflows horizontally",
            filters.left >= grid.left - 1f && filters.right <= grid.right + 1f
        )
        composeTestRule.onNodeWithTag("courses_grid")
            .performScrollToNode(hasTestTag("course_card_C6"))
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("course_card_C6").assertIsDisplayed()

        // Scrolling back up still reaches the filter controls in the same flow.
        composeTestRule.onNodeWithTag("courses_grid")
            .performScrollToNode(hasTestTag("course_advanced_filters"))
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("group_filter_WITH_GROUPS").assertExists()
    }

    @Test
    @Config(sdk = [34], qualifiers = "w360dp-h640dp-mdpi")
    fun `mobile search field stays usable and updates query without horizontal overflow`() {
        val active = longActiveList(5)
        val events = mutableListOf<CoursesEvent>()
        setState(buildState(active = active, filtered = active), events)

        val field = composeTestRule.onNodeWithTag("course_search_input")
        field.assertIsDisplayed()
        val widthPx = with(composeTestRule.density) { 360.dp.toPx() }
        val before = field.fetchSemanticsNode().boundsInRoot
        field.performClick()
        field.performTextReplacement("ساختمان")
        composeTestRule.waitForIdle()
        assertTrue(
            events.any { it is CoursesEvent.SearchQueryChange && it.query == "ساختمان" }
        )
        val after = field.fetchSemanticsNode().boundsInRoot
        assertTrue("search field overflows left", after.left >= -1f)
        assertTrue("search field overflows right", after.right <= widthPx + 1f)
        assertTrue("search field shifted unexpectedly", kotlin.math.abs(after.top - before.top) < 4f)

        // Filter toggles and results remain reachable after typing.
        composeTestRule.onNodeWithTag("course_filter_button").assertIsDisplayed()
        composeTestRule.onNodeWithTag("courses_result_count").assertExists()
    }
}
