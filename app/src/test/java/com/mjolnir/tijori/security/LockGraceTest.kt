package com.mjolnir.tijori.security

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class LockGraceTest {
    private val timeout = 30_000L

    @Test fun shortBackgroundDoesNotLock() =
        assertFalse(LockGrace.shouldLock(10_000, timeout, false, 0))

    @Test fun longBackgroundWithoutExternalFlowLocks() =
        assertTrue(LockGrace.shouldLock(60_000, timeout, false, 0))

    @Test fun externalFlowWithinCapDoesNotLock() =
        assertFalse(LockGrace.shouldLock(60_000, timeout, true, 61_000))

    @Test fun externalFlowOlderThanCapLocks() {
        val four = 4 * 60_000L
        assertTrue(LockGrace.shouldLock(four, timeout, true, four))
    }

    @Test fun clearedFlagUsesNormalRule() {
        assertTrue(LockGrace.shouldLock(60_000, timeout, false, 61_000))
        assertFalse(LockGrace.shouldLock(10_000, timeout, false, 5_000))
    }

    @Test fun capBoundary() {
        assertFalse(LockGrace.shouldLock(500_000, timeout, true, 180_000))
        assertTrue(LockGrace.shouldLock(500_000, timeout, true, 180_001))
    }

    @Test fun capIsThreeMinutes() = assertEquals(180_000L, LockGrace.MAX_EXTERNAL_FLOW_MS)
}
