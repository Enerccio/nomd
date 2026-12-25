package io.github.enerccio.nomd.app.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SeenCodesTest {
    private val seen = SeenCodes()

    @Test
    fun aCodeCountsOnceWhileItIsInSight() {
        val new = (0L..5000L step 100).count { seen.isNew("5901234123457", it) }
        assertEquals(1, new)
    }

    @Test
    fun theSameCodeCountsAgainAfterItWasOutOfSight() {
        assertFalse(seen.isNew("5901234123457", 0))
        assertTrue(seen.isNew("5901234123457", 100))
        (200L..2900L step 100).forEach { assertFalse(seen.isNew(null, it)) }
        assertFalse(seen.isNew("5901234123457", 3000))
        assertTrue(seen.isNew("5901234123457", 3100))
    }

    @Test
    fun aDeviceThatLooksSeldomDoesNotCountItAgain() {
        val new = (0L..60_000L step 1900).count { seen.isNew("5901234123457", it) } + (70_000L..200_000L step 5000).count { seen.isNew("5901234123457", it) }
        assertEquals(1, new)
    }

    @Test
    fun aSingleReadingDoesNotCount() {
        assertFalse(seen.isNew("5901234123457", 0))
        assertFalse(seen.isNew("4006381333931", 100))
        assertFalse(seen.isNew("5901234123457", 200))
        assertTrue(seen.isNew("5901234123457", 300))
    }
}
