package com.jtech.zemer.playback

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class BookmarksFollowTest {
    private fun b(id: String, pos: Long, durSec: Int = 3600) =
        Bookmark(id = id, title = id, positionMs = pos, durationSeconds = durSec, savedAt = 0)

    private val list = listOf(b("a", 10_000), b("p", 600_000), b("z", 5_000))

    @Test fun notBookmarkedChangesNothing() = assertNull(Bookmarks.follow(list, "x", 900_000))

    @Test fun movesForwardInPlace() {
        val out = Bookmarks.follow(list, "p", 900_000)!!
        assertEquals(listOf("a", "p", "z"), out.map { it.id })
        assertEquals(900_000L, out[1].positionMs)
    }

    @Test fun earlierPlaceKeepsBookmark() = assertNull(Bookmarks.follow(list, "p", 300_000))

    @Test fun finishedRemovesIt() {
        val out = Bookmarks.follow(list, "p", 3_600_000 - 30_000)!!
        assertEquals(listOf("a", "z"), out.map { it.id })
    }

    @Test fun unknownLengthNeverRemoves() {
        val out = Bookmarks.follow(listOf(b("p", 1_000, durSec = 0)), "p", 99_000_000)!!
        assertEquals(99_000_000L, out.single().positionMs)
    }
}
