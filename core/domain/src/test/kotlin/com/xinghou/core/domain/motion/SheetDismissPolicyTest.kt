package com.xinghou.core.domain.motion

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SheetDismissPolicyTest {

    @Test
    fun dragBeyondThresholdTriggersDismiss() {
        assertTrue(shouldDismissSheetOnDrag(91f, 90f))
        assertTrue(shouldDismissSheetOnDrag(90.5f, 90f))
        assertFalse(shouldDismissSheetOnDrag(90f, 90f))
        assertFalse(shouldDismissSheetOnDrag(89f, 90f))
    }

    @Test
    fun nonPositiveThresholdOrNegativeDragNeverDismisses() {
        assertFalse(shouldDismissSheetOnDrag(0f, 0f))
        assertFalse(shouldDismissSheetOnDrag(50f, 0f))
        assertFalse(shouldDismissSheetOnDrag(100f, -1f))
        assertFalse(shouldDismissSheetOnDrag(-1f, 90f))
        assertFalse(shouldDismissSheetOnDrag(-50f, 90f))
        assertFalse(shouldDismissSheetOnDrag(Float.NaN, 90f))
        assertFalse(shouldDismissSheetOnDrag(100f, Float.NaN))
    }

    @Test
    fun domainAndModelThresholdPoliciesAgree() {
        val drags = listOf(-10f, 0f, 45f, 89.9f, 90f, 90.1f, 120f)
        val thresholds = listOf(-1f, 0f, 45f, 90f)
        for (d in drags) {
            for (t in thresholds) {
                assertEquals(
                    com.xinghou.core.model.shouldDismissSheetOnDrag(d, t),
                    shouldDismissSheetOnDrag(d, t),
                )
            }
        }
    }
}
