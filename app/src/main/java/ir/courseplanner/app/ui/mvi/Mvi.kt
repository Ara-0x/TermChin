package ir.courseplanner.app.ui.mvi

import kotlinx.coroutines.flow.StateFlow

/**
 * One-way data flow (UDF / MVI) contracts for the presentation layer.
 *
 * Every screen is described by exactly three things:
 *  - an immutable [UiState] snapshot that is rendered top-down,
 *  - an [UiEvent] describing what the student did,
 *  - an optional one-shot [UiEffect] (snackbar, navigation hand-off) that is
 *    consumed once and never stored in state.
 *
 * The state holder owns the state flow and exposes a single [MviStore.onEvent]
 * entry point. Composables never call repositories or mutate domain objects;
 * they receive a state snapshot and emit events back up.
 */
interface UiState

interface UiEvent

interface UiEffect

/**
 * Minimal store contract implemented by presentation state holders. A single
 * `StateFlow` is the source of truth for one screen; events are handled on the
 * holder's coroutine scope in declaration order.
 */
interface MviStore<S : UiState, E : UiEvent> {
    val state: StateFlow<S>
    fun onEvent(event: E)
}
