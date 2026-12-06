package com.fathi.voicerecorder

/** Independent terminal cleanup steps. A diagnostic failure cannot skip remaining cleanup.
 * Does not authorize deleting audio or retrying publication. Called by the capture owner once. */
internal object CaptureCompletion {
    fun finish(releasePower: () -> Unit, resetState: () -> Unit, completeSession: () -> Unit,
               logFinished: () -> Unit, leaveForeground: () -> Unit, failure: (String, Throwable) -> Unit) {
        val actions = listOf("power release" to releasePower, "state reset" to resetState,
            "session completion" to completeSession, "completion log" to logFinished,
            "foreground release" to leaveForeground)
        for ((stage, action) in actions) {
            try { action() } catch (problem: Throwable) {
                try { failure(stage, problem) } catch (_: Throwable) { /* Continue independent cleanup. */ }
            }
        }
    }
}
