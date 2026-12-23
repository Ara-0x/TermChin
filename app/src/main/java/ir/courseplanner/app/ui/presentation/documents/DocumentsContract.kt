package ir.courseplanner.app.ui.presentation.documents

import ir.courseplanner.app.data.model.Course
import ir.courseplanner.app.data.model.CourseDocument
import ir.courseplanner.app.data.model.DocumentCategory
import ir.courseplanner.app.data.model.DocumentWithCourse
import ir.courseplanner.app.data.model.SectionWithDetails
import ir.courseplanner.app.ui.AppDestination
import ir.courseplanner.app.ui.mvi.UiEvent
import ir.courseplanner.app.ui.mvi.UiState

/** Immutable snapshot for the documents library and its filters. */
data class DocumentsUiState(
    val allCourses: List<Course> = emptyList(),
    val enrolledSections: List<SectionWithDetails> = emptyList(),
    val documentsWithCourse: List<DocumentWithCourse> = emptyList(),
    val filteredDocuments: List<DocumentWithCourse> = emptyList(),
    val selectedCourseId: Long? = null,
    val selectedCategory: DocumentCategory? = null,
    val searchQuery: String = "",
    val onlyBookmarked: Boolean = false,
) : UiState

/** Every intent the documents screen can send upward. */
sealed interface DocumentsEvent : UiEvent {
    data class Navigate(val destination: AppDestination) : DocumentsEvent
    data class SelectCourseFilter(val courseId: Long?) : DocumentsEvent
    data class SelectCategoryFilter(val category: DocumentCategory?) : DocumentsEvent
    data class SearchQueryChange(val query: String) : DocumentsEvent
    data object ToggleOnlyBookmarked : DocumentsEvent
    data object ClearFilters : DocumentsEvent

    data class ToggleBookmark(val id: Long, val current: Boolean) : DocumentsEvent

    data class AddDocument(
        val courseId: Long,
        val title: String,
        val category: DocumentCategory,
        val notes: String,
        val fileUri: String?,
        val fileName: String?,
        val fileSizeBytes: Long,
        val isBookmarked: Boolean,
    ) : DocumentsEvent

    data class UpdateDocument(val doc: CourseDocument) : DocumentsEvent
    data class DeleteDocument(val id: Long) : DocumentsEvent
}
