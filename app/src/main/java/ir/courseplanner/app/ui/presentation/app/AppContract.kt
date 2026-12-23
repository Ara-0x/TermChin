package ir.courseplanner.app.ui.presentation.app

import ir.courseplanner.app.ui.AppDestination
import ir.courseplanner.app.ui.mvi.UiEvent
import ir.courseplanner.app.ui.mvi.UiState
import ir.courseplanner.app.update.AvailableUpdate
import ir.courseplanner.app.update.UpdateDownloadState

/**
 * Shell-level presentation state: destination, one-shot snackbar channel and
 * update/term dialogs. Screen-owned data lives in its own feature state, so the
 * shell never becomes a god state object.
 */
data class AppUiState(
    val destination: AppDestination = AppDestination.HOME,
    val availableUpdate: AvailableUpdate? = null,
    val showStartNewTermDialog: Boolean = false,
    val userMessage: String? = null,
    val isErrorMessage: Boolean = false,
    val updateDownload: UpdateDownloadState = UpdateDownloadState.Idle,
) : UiState

/** Intents handled by the root shell / app-level coordinator. */
sealed interface AppEvent : UiEvent {
    data class Navigate(val destination: AppDestination) : AppEvent
    data object DismissUserMessage : AppEvent
    data object DismissStartNewTerm : AppEvent
    data class StartNewTerm(val name: String, val startEpochDay: Long?) : AppEvent
    data object CheckForUpdateOnce : AppEvent
    data object RefreshScheduleSurfaces : AppEvent
    data object StartUpdateDownload : AppEvent
    data object CancelUpdateDownload : AppEvent
    data object DismissUpdatePrompt : AppEvent
    data object OnUpdateInstallerLaunched : AppEvent
    data class ShowMessage(val message: String, val isError: Boolean = false) : AppEvent
}
