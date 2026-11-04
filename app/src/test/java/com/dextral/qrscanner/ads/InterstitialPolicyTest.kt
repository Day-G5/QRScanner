package com.dextral.qrscanner.ads

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class InterstitialPolicyTest {
    private val policy = InterstitialPolicy(minActions = 4, minIntervalMs = 180_000L)

    @Test fun notBeforeEnoughActions() {
        assertFalse(policy.canShow(actionsSinceLastAd = 3, lastShownMs = 0L, nowMs = 1_000_000L))
    }

    @Test fun firstAdAfterEnoughActions() {
        assertTrue(policy.canShow(4, 0L, 1_000_000L))
    }

    @Test fun respectsMinimumInterval() {
        assertFalse(policy.canShow(10, lastShownMs = 1_000_000L, nowMs = 1_100_000L))
        assertTrue(policy.canShow(10, lastShownMs = 1_000_000L, nowMs = 1_180_000L))
    }
}
