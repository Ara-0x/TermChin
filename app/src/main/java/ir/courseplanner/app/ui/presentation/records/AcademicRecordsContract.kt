package ir.courseplanner.app.ui.presentation.records

import ir.courseplanner.app.data.model.AcademicTermWithCourses
import ir.courseplanner.app.ui.AcademicRecordsSummary
import ir.courseplanner.app.ui.AppDestination
import ir.courseplanner.app.ui.mvi.UiEvent
import ir.courseplanner.app.ui.mvi.UiState

/** Immutable snapshot for the read-only academic records page. */
data class AcademicRecordsUiState(
    val terms: List<AcademicTermWithCourses> = emptyList(),
    val summary: AcademicRecordsSummary = AcademicRecordsSummary(),
) : UiState

/** Every intent the academic records page can send upward. */
sealed interface AcademicRecordsEvent : UiEvent {
    data class Navigate(val destination: AppDestination) : AcademicRecordsEvent
}
