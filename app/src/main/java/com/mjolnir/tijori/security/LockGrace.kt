package com.mjolnir.tijori.security

/**
 * The one and only relaxation of the background-lock rule: while an external flow (document scanner or
 * file picker) is in progress, returning to the app does not lock, but only for a hard-capped time.
 * Pure function so the rule is unit-testable.
 */
object LockGrace {
    /** Hard cap on the external-flow pause: 3 minutes. */
    const val MAX_EXTERNAL_FLOW_MS: Long = 180_000L

    fun shouldLock(
        elapsedInBackgroundMs: Long,
        timeoutMs: Long,
        externalFlowActive: Boolean,
        externalFlowAgeMs: Long,
    ): Boolean {
        if (externalFlowActive && externalFlowAgeMs in 0..MAX_EXTERNAL_FLOW_MS) return false
        return elapsedInBackgroundMs >= timeoutMs
    }
}
