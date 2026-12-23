package ir.courseplanner.app.ui.presentation.endterm

import ir.courseplanner.app.data.model.TermCourseStatus
import ir.courseplanner.app.data.preferences.UserPreferences
import ir.courseplanner.app.ui.AppDestination
import ir.courseplanner.app.ui.EndTermUiState
import ir.courseplanner.app.ui.mvi.UiEvent
import ir.courseplanner.app.ui.mvi.UiState

/** Immutable snapshot for the end-of-term form and review flow. */
data class EndTermScreenUiState(
    val endTerm: EndTermUiState = EndTermUiState(),
    val preferences: UserPreferences = UserPreferences(),
) : UiState

/** Every intent the end-of-term flow can send upward. */
sealed interface EndTermEvent : UiEvent {
    data class Navigate(val destination: AppDestination) : EndTermEvent
    data object Edit : EndTermEvent
    data object Review : EndTermEvent
    data class SetStatus(val courseId: Long, val status: TermCourseStatus) : EndTermEvent
    data class SetGrade(val courseId: Long, val grade: String) : EndTermEvent
    data class Confirm(val termName: String) : EndTermEvent
    data object RequestStartNewTerm : EndTermEvent
    data object OpenAcademicRecords : EndTermEvent
}
