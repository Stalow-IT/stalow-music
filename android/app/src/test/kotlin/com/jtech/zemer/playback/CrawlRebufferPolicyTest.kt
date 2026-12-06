package com.jtech.zemer.playback

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class CrawlRebufferPolicyTest {
    private val hold = 15_000_000L

    @Test
    fun `a first rebuffer resumes as soon as the normal rule allows`() {
        val p = CrawlRebufferPolicy(holdBufferUs = hold)
        assertTrue(p.shouldStart(rebuffering = true, bufferedUs = 2_000_000, defaultSays = true, nowMs = 0))
    }

    @Test
    fun `repeated rebuffers wait for a longer stretch`() {
        val p = CrawlRebufferPolicy(holdBufferUs = hold)
        assertTrue(p.shouldStart(true, 2_000_000, true, 0)) // first rebuffer, resumes
        assertTrue(p.shouldStart(false, 0, true, 1_000)) // playing
        assertFalse(p.shouldStart(true, 2_000_000, true, 20_000)) // second within the window: hold
        assertFalse(p.shouldStart(true, 10_000_000, true, 60_000))
        assertTrue(p.shouldStart(true, 15_000_000, true, 100_000))
    }

    @Test
    fun `the normal rule still decides first`() {
        val p = CrawlRebufferPolicy(holdBufferUs = hold)
        assertFalse(p.shouldStart(true, 20_000_000, false, 0))
    }

    @Test
    fun `seeks and normal play are not counted`() {
        val p = CrawlRebufferPolicy(holdBufferUs = hold)
        repeat(5) { assertTrue(p.shouldStart(false, 0, true, it * 1_000L)) }
        assertTrue(p.shouldStart(true, 2_000_000, true, 10_000))
    }

    @Test
    fun `rebuffers far apart do not hold`() {
        val p = CrawlRebufferPolicy(windowMs = 90_000, holdBufferUs = hold)
        assertTrue(p.shouldStart(true, 2_000_000, true, 0))
        assertTrue(p.shouldStart(false, 0, true, 1_000))
        assertTrue(p.shouldStart(true, 2_000_000, true, 200_000))
    }
}
