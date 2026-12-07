package com.jtech.zemer.playback

import com.jtech.zemer.models.MediaMetadata
import com.jtech.zemer.models.PersistQueue
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Test

class LegacyDriveTest {
    private fun item(id: String) = MediaMetadata(id = id, title = id, artists = emptyList(), duration = 100)
    private fun queue(vararg ids: String, index: Int = 0, position: Long = 5_000) =
        PersistQueue(title = null, items = ids.map(::item), mediaItemIndex = index, position = position)

    @Test
    fun `a queue without Drive items is untouched`() {
        val q = queue("a", "b")
        assertSame(q, LegacyDrive.withoutDriveItems(q))
    }

    @Test
    fun `Drive items are dropped and the playing item stays current`() {
        val q = LegacyDrive.withoutDriveItems(queue("drive:x", "a", "drive:y", "b", index = 3, position = 7_000))!!
        assertEquals(listOf("a", "b"), q.items.map { it.id })
        assertEquals(1, q.mediaItemIndex)
        assertEquals(7_000, q.position)
    }

    @Test
    fun `a playing Drive item starts the queue at the top`() {
        val q = LegacyDrive.withoutDriveItems(queue("a", "drive:x", "b", index = 1, position = 9_000))!!
        assertEquals(0, q.mediaItemIndex)
        assertEquals(0, q.position)
    }

    @Test
    fun `a queue of only Drive items is not restored`() {
        assertNull(LegacyDrive.withoutDriveItems(queue("drive:x", "drive:y")))
    }
}
