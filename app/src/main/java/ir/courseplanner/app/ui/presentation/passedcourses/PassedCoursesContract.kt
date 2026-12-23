package ir.courseplanner.app.ui.presentation.passedcourses

import ir.courseplanner.app.data.model.PassedCourse
import ir.courseplanner.app.ui.AppDestination
import ir.courseplanner.app.ui.mvi.UiEvent
import ir.courseplanner.app.ui.mvi.UiState

/** Immutable snapshot for the passed-courses record. */
data class PassedCoursesUiState(
    val passedCourses: List<PassedCourse> = emptyList(),
    val totalCredits: Int = 0,
) : UiState

/** Every intent the passed-courses screen can send upward. */
sealed interface PassedCoursesEvent : UiEvent {
    data class Navigate(val destination: AppDestination) : PassedCoursesEvent

    data class AddPassedCourse(
        val code: String,
        val name: String,
        val credits: Int,
        val grade: String?,
        val termLabel: String?,
        val note: String,
    ) : PassedCoursesEvent

    data class UpdatePassedCourse(
        val id: Long,
        val code: String,
        val name: String,
        val credits: Int,
        val grade: String?,
        val termLabel: String?,
        val note: String,
    ) : PassedCoursesEvent

    data class DeletePassedCourse(val id: Long, val name: String) : PassedCoursesEvent
}
