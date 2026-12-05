package com.jtech.zemer.playback

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ExpiredUrlRefreshTest {
    @Test
    fun `the first 403 refreshes at once, retries within the gap do not`() {
        val r = ExpiredUrlRefresh(minGapMs = 15_000, maxPerKey = 4)
        assertEquals(1, r.shouldRefresh("a", 0))
        assertNull(r.shouldRefresh("a", 5_000))
        assertNull(r.shouldRefresh("a", 10_000))
        assertEquals(2, r.shouldRefresh("a", 15_000))
    }

    @Test
    fun `a link that cannot be fixed stops being refreshed after the cap`() {
        val r = ExpiredUrlRefresh(minGapMs = 1, maxPerKey = 3, resetAfterMs = 60_000)
        assertEquals(1, r.shouldRefresh("a", 0))
        assertEquals(2, r.shouldRefresh("a", 10))
        assertEquals(3, r.shouldRefresh("a", 20))
        assertNull(r.shouldRefresh("a", 30))
        assertNull(r.shouldRefresh("a", 40))
    }

    @Test
    fun `a later expiry after a quiet spell starts a new series`() {
        val r = ExpiredUrlRefresh(minGapMs = 1, maxPerKey = 2, resetAfterMs = 60_000)
        assertEquals(1, r.shouldRefresh("a", 0))
        assertEquals(2, r.shouldRefresh("a", 10))
        assertNull(r.shouldRefresh("a", 20))
        assertEquals(1, r.shouldRefresh("a", 10 + 60_001))
    }

    @Test
    fun `items are counted separately`() {
        val r = ExpiredUrlRefresh(minGapMs = 15_000)
        assertEquals(1, r.shouldRefresh("a", 0))
        assertEquals(1, r.shouldRefresh("b", 1))
    }
}
