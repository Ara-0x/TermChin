package ir.courseplanner.app.ui

import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.runBlocking

/**
 * Cancels the ViewModel's own coroutine scope and waits for its children to
 * finish before a test resets `Dispatchers.Main`.
 *
 * Without this, in-flight `viewModelScope` work (Room writes, schedule search)
 * can resume on the test main dispatcher while `Dispatchers.resetMain()` is
 * running, which makes the suite flaky with
 * "Dispatchers.Main is used concurrently with setting it".
 */
internal fun CoursePlannerViewModel.cancelForTest() {
    runBlocking {
        viewModelScope.coroutineContext[Job]?.cancelAndJoin()
    }
}
