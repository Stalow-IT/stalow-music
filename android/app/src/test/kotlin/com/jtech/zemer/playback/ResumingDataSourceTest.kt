package com.jtech.zemer.playback

import org.junit.Assert.assertEquals
import org.junit.Test

class ResumingDataSourceTest {
    private val unset = -1L

    @Test
    fun documentSizeFromContentRange() {
        assertEquals(204_800_000L, ResumingDataSource.documentSize(mapOf("content-range" to listOf("bytes 0-4194303/204800000"))))
        assertEquals(unset, ResumingDataSource.documentSize(mapOf("Content-Range" to listOf("bytes 0-10/*"))))
        assertEquals(unset, ResumingDataSource.documentSize(emptyMap()))
    }

    @Test
    fun anEarlyEndedResponseStillOwesTheWholeRange() {
        // 4 MB asked, the response says 2.7 MB: the rest is still wanted (the file is 200 MB).
        assertEquals(4L shl 20, ResumingDataSource.wantedLength(0, 4L shl 20, 2_789_376, 204_800_000))
        // Size unknown: the range asked for.
        assertEquals(4L shl 20, ResumingDataSource.wantedLength(0, 4L shl 20, 2_789_376, unset))
    }

    @Test
    fun theRangeStopsAtTheEndOfTheFile() {
        assertEquals(1_000L, ResumingDataSource.wantedLength(9_000, 524_288, 1_000, 10_000))
        assertEquals(0L, ResumingDataSource.wantedLength(10_000, 524_288, 0, 10_000))
    }

    @Test
    fun anUnboundedRequestKeepsWhatTheResponseSaid() {
        assertEquals(unset, ResumingDataSource.wantedLength(0, unset, unset, unset))
        assertEquals(5_000L, ResumingDataSource.wantedLength(0, unset, 5_000, 10_000))
    }
}
