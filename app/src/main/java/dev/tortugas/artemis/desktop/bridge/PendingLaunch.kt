package dev.tortugas.artemis.desktop.bridge

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

/**
 * Coming back to the library starts a fresh check of the PC, and its address is unknown until it answers.
 * A launch pressed in that moment waits for the answer instead of failing.
 */
class PendingLaunch(private val scope: CoroutineScope, private val isAwaitingAnswer: (String) -> Boolean) {
    private var job: Job? = null
    private val _waiting = MutableStateFlow(false)
    val waiting: StateFlow<Boolean> = _waiting.asStateFlow()

    fun launchWhenKnown(hostUuid: String, launch: () -> Unit) {
        if (_waiting.value) return
        if (!isAwaitingAnswer(hostUuid)) return launch()
        _waiting.value = true
        job = scope.launch {
            var waited = 0L
            while (waited < MAX_WAIT_MS && isAwaitingAnswer(hostUuid)) { delay(STEP_MS); waited += STEP_MS }
            _waiting.value = false
            launch()
        }
    }

    fun cancel() {
        job?.cancel(); job = null
        _waiting.value = false
    }

    private companion object {
        const val MAX_WAIT_MS = 15_000L
        const val STEP_MS = 100L
    }
}
