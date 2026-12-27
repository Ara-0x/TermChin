package ir.courseplanner.app.ui.presentation.courses

import ir.courseplanner.app.data.model.AttendanceStats
import ir.courseplanner.app.data.model.CourseDocument
import ir.courseplanner.app.data.model.CourseWithSections
import ir.courseplanner.app.data.model.DocumentCategory
import ir.courseplanner.app.data.model.PassedCourse
import ir.courseplanner.app.data.model.SectionWithDetails
import ir.courseplanner.app.ui.AppDestination
import ir.courseplanner.app.ui.CourseDegreeFilter
import ir.courseplanner.app.ui.CourseGroupFilter
import ir.courseplanner.app.ui.CourseMaterialFilter
import ir.courseplanner.app.ui.CourseSortOrder
import ir.courseplanner.app.ui.CourseStatusFilter
import ir.courseplanner.app.ui.CourseUnitsFilter
import ir.courseplanner.app.ui.ManualSessionInput
import ir.courseplanner.app.ui.mvi.UiEvent
import ir.courseplanner.app.ui.mvi.UiState

/** Which course/group form a [CourseFormFeedback] belongs to. */
enum class CourseFormKind {
    ADD_COURSE,
    EDIT_COURSE,
    ADD_SECTION,
    EDIT_SECTION,
}

/**
 * One-shot result of a course/group form. The dialog waits for this signal
 * so a rejected submission keeps every input intact and shows the reason
 * inline instead of closing and losing the student's work.
 */
data class CourseFormFeedback(
    val id: Long,
    val form: CourseFormKind,
    val success: Boolean,
    val message: String,
)

/** Immutable snapshot for «دروس من» plus its filters and records context. */
data class CoursesUiState(
    val searchQuery: String = "",
    val selectedDept: String? = null,
    val statusFilter: CourseStatusFilter = CourseStatusFilter.MY_COURSES,
    val groupFilter: CourseGroupFilter = CourseGroupFilter.ALL,
    val materialFilter: CourseMaterialFilter = CourseMaterialFilter.ALL,
    val sortOrder: CourseSortOrder = CourseSortOrder.NAME,
    val unitsFilter: CourseUnitsFilter = CourseUnitsFilter.ALL,
    val degreeFilter: CourseDegreeFilter = CourseDegreeFilter.ALL,
    val dayFilter: Int? = null,
    val onlyWithSessions: Boolean = false,
    val filteredCourses: List<CourseWithSections> = emptyList(),
    /** Active courses only (archived rows live in [archivedCoursesWithSections]). */
    val coursesWithSections: List<CourseWithSections> = emptyList(),
    val archivedCoursesWithSections: List<CourseWithSections> = emptyList(),
    val sectionsByCourse: Map<Long, List<SectionWithDetails>> = emptyMap(),
    val documentsByCourse: Map<Long, List<CourseDocument>> = emptyMap(),
    val documentCountByCourse: Map<Long, Int> = emptyMap(),
    val departmentNames: List<String> = emptyList(),
    val catalogOnlyCourseCount: Int = 0,
    val enrolledSections: List<SectionWithDetails> = emptyList(),
    val passedCourses: List<PassedCourse> = emptyList(),
    val passedCourseCodes: Set<String> = emptySet(),
    /** Per-course attendance aggregate, shown in details without duplicating attendance. */
    val attendanceByCourse: Map<Long, AttendanceStats> = emptyMap(),
    /** Latest archived-term label per course id, when historical data exists. */
    val lastArchivedTermByCourse: Map<Long, String> = emptyMap(),
    /** Course currently open in the dedicated details view, or null for the list. */
    val detailsCourseId: Long? = null,
    /** True only for the initial emission before Room delivers the first snapshot. */
    val isLoading: Boolean = false,
) : UiState

/** Every intent the courses screen can send upward. */
sealed interface CoursesEvent : UiEvent {
    data class Navigate(val destination: AppDestination) : CoursesEvent
    data object OpenAddCourse : CoursesEvent
    data object OpenPassedCourses : CoursesEvent
    data class OpenCourseDocuments(val courseId: Long) : CoursesEvent

    data class SearchQueryChange(val query: String) : CoursesEvent
    data class SetSortOrder(val order: CourseSortOrder) : CoursesEvent
    data class SelectDepartment(val department: String?) : CoursesEvent
    data class SetStatusFilter(val filter: CourseStatusFilter) : CoursesEvent
    data class SetGroupFilter(val filter: CourseGroupFilter) : CoursesEvent
    data class SetMaterialFilter(val filter: CourseMaterialFilter) : CoursesEvent
    data class SetUnitsFilter(val filter: CourseUnitsFilter) : CoursesEvent
    data class SetDegreeFilter(val filter: CourseDegreeFilter) : CoursesEvent
    data class SetDayFilter(val dayOfWeek: Int?) : CoursesEvent
    data class SetOnlyWithSessions(val only: Boolean) : CoursesEvent
    data object ClearCourseFilters : CoursesEvent

    data class AddCatalogCourse(val courseId: Long) : CoursesEvent
    data class ToggleCourseSelectedForGeneration(
        val courseId: Long,
        val isSelected: Boolean,
    ) : CoursesEvent

    data class ToggleSectionEnrolled(
        val section: SectionWithDetails,
        val isEnrolled: Boolean,
    ) : CoursesEvent

    data class DeleteSection(val sectionId: Long, val sectionCode: String) : CoursesEvent

    /** Card-level «برنامه هفتگی» toggle: enrolls/picks a group without duplicates. */
    data class ToggleCourseTimetable(
        val courseId: Long,
        val inTimetable: Boolean,
    ) : CoursesEvent

    data class AddManualCourse(
        val name: String,
        val code: String,
        val department: String,
        val credits: Int,
        val sectionCode: String,
        val instructor: String,
        val examDate: String,
        val examStartTime: String,
        val examEndTime: String,
        val sessions: List<ManualSessionInput>,
    ) : CoursesEvent

    data class AddSectionToCourse(
        val courseId: Long,
        val sectionCode: String,
        val instructor: String,
        val examDate: String,
        val examStartTime: String,
        val examEndTime: String,
        val sessions: List<ManualSessionInput>,
    ) : CoursesEvent

    data class UpdateSection(
        val sectionId: Long,
        val sectionCode: String,
        val instructor: String,
        val examDate: String,
        val examStartTime: String,
        val examEndTime: String,
        val sessions: List<ManualSessionInput>,
    ) : CoursesEvent

    data class UpdateCourse(
        val courseId: Long,
        val name: String,
        val code: String,
        val department: String,
        val credits: Int,
    ) : CoursesEvent

    data class DeleteCourse(val courseId: Long, val courseName: String) : CoursesEvent

    data class ArchiveCourse(val courseId: Long, val courseName: String) : CoursesEvent
    data class RestoreCourse(val courseId: Long, val courseName: String) : CoursesEvent

    data class OpenCourseDetails(val courseId: Long) : CoursesEvent
    data object CloseCourseDetails : CoursesEvent

    data object ClearCourseFormFeedback : CoursesEvent

    // In-detail syllabus/material management reuses the real document storage.
    data class AddDocument(
        val courseId: Long,
        val title: String,
        val category: DocumentCategory,
        val notes: String,
        val fileUri: String?,
        val fileName: String?,
        val fileSizeBytes: Long,
        val isBookmarked: Boolean,
    ) : CoursesEvent

    data class UpdateDocument(val document: CourseDocument) : CoursesEvent
    data class DeleteDocument(val documentId: Long) : CoursesEvent
    data class ToggleDocumentBookmark(val documentId: Long, val isBookmarked: Boolean) : CoursesEvent
}
