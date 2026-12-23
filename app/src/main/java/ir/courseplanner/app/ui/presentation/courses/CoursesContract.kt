package ir.courseplanner.app.ui.presentation.courses

import ir.courseplanner.app.data.model.CourseWithSections
import ir.courseplanner.app.data.model.PassedCourse
import ir.courseplanner.app.data.model.SectionWithDetails
import ir.courseplanner.app.ui.AppDestination
import ir.courseplanner.app.ui.CourseDegreeFilter
import ir.courseplanner.app.ui.CourseSortOrder
import ir.courseplanner.app.ui.CourseUnitsFilter
import ir.courseplanner.app.ui.ManualSessionInput
import ir.courseplanner.app.ui.mvi.UiEvent
import ir.courseplanner.app.ui.mvi.UiState

/** Immutable snapshot for «دروس من» plus its filters and records context. */
data class CoursesUiState(
    val searchQuery: String = "",
    val selectedDept: String? = null,
    val sortOrder: CourseSortOrder = CourseSortOrder.NAME,
    val unitsFilter: CourseUnitsFilter = CourseUnitsFilter.ALL,
    val degreeFilter: CourseDegreeFilter = CourseDegreeFilter.ALL,
    val dayFilter: Int? = null,
    val onlyWithSessions: Boolean = false,
    val filteredCourses: List<CourseWithSections> = emptyList(),
    val coursesWithSections: List<CourseWithSections> = emptyList(),
    val sectionsByCourse: Map<Long, List<SectionWithDetails>> = emptyMap(),
    val documentCountByCourse: Map<Long, Int> = emptyMap(),
    val departmentNames: List<String> = emptyList(),
    val catalogOnlyCourseCount: Int = 0,
    val enrolledSections: List<SectionWithDetails> = emptyList(),
    val passedCourses: List<PassedCourse> = emptyList(),
    val passedCourseCodes: Set<String> = emptySet(),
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
}
