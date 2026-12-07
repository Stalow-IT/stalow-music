package com.jtech.zemer.playback

import com.jtech.zemer.models.PersistQueue

/**
 * Stalow: Google Drive playback was removed in 1.25. Drive files were played under `drive:<fileId>` ids, which
 * the stream resolver now treats as YouTube ids and cannot play, so they are dropped quietly: from the saved
 * queue here, and from the library (history, playlists, Continue listening) by MusicDatabase.deleteDriveSongs.
 */
object LegacyDrive {
    const val PREFIX = "drive:"

    fun isDrive(id: String?): Boolean = id?.startsWith(PREFIX) == true

    /**
     * [queue] without Drive items: the same object when it had none, null when nothing would be left. When the
     * playing item survives, the queue keeps pointing at it (and its position); otherwise it starts at the top.
     */
    fun withoutDriveItems(queue: PersistQueue): PersistQueue? {
        if (queue.items.none { isDrive(it.id) }) return queue
        val kept = queue.items.filterNot { isDrive(it.id) }
        if (kept.isEmpty()) return null
        val current = queue.items.getOrNull(queue.mediaItemIndex)
        val newIndex = current?.let { c -> kept.indexOfFirst { it.id == c.id } } ?: -1
        return queue.copy(
            items = kept,
            mediaItemIndex = newIndex.coerceAtLeast(0),
            position = if (newIndex >= 0) queue.position else 0L,
        )
    }
}
