package ir.courseplanner.app.ui.presentation.addcourse

import ir.courseplanner.app.data.model.SectionWithDetails
import ir.courseplanner.app.engine.CourseSuggestionRanker
import ir.courseplanner.app.ui.AppDestination
import ir.courseplanner.app.ui.ManualSessionInput
import ir.courseplanner.app.ui.mvi.UiEvent
import ir.courseplanner.app.ui.mvi.UiState

/** Immutable snapshot for smart course discovery and add-course. */
data class AddCourseUiState(
    val query: String = "",
    val suggestions: List<CourseSuggestionRanker.CourseSuggestion> = emptyList(),
    val addableCount: Int = 0,
    /** Current enrollments, for pure conflict checks in the group picker. */
    val enrolledSections: List<SectionWithDetails> = emptyList(),
) : UiState

/** Every intent the add-course screen can send upward. */
sealed interface AddCourseEvent : UiEvent {
    data class QueryChange(val query: String) : AddCourseEvent
    data class Navigate(val destination: AppDestination) : AddCourseEvent
    data class AddCatalogCourse(val courseId: Long) : AddCourseEvent
    data class EnrollSection(val section: SectionWithDetails) : AddCourseEvent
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
    ) : AddCourseEvent
}
