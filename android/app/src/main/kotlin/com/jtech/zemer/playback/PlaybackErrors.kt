package com.jtech.zemer.playback

import androidx.media3.common.ParserException
import androidx.media3.datasource.HttpDataSource
import androidx.media3.exoplayer.upstream.Loader
import java.io.EOFException

/** Pure classification of player errors, shared by [MusicService]'s recovery and [PlayerConnection]'s reporting. */
object PlaybackErrors {
    /** The HTTP status in [error]'s cause chain, or null when no HTTP response caused it. */
    fun httpStatus(error: Throwable): Int? =
        generateSequence(error) { it.cause }.take(MAX_CAUSES)
            .filterIsInstance<HttpDataSource.InvalidResponseCodeException>()
            .firstOrNull()?.responseCode

    /** HTTP 403/410: an expired or address-bound stream URL, which [MusicService] re-resolves itself. */
    fun isExpiredStreamUrl(error: Throwable): Boolean = httpStatus(error).let { it == 403 || it == 410 }

    /**
     * The extractor rejected or choked on the bytes (MKV varint, peek-buffer overrun, unknown container, early end).
     * Only an extractor-style runtime error counts inside a loader wrapper: the loader also wraps the stream
     * resolver's own failures (a bot check, an unplayable id), which a refetch would not fix.
     */
    fun isCorruptMedia(error: Throwable): Boolean =
        generateSequence(error) { it.cause }.take(MAX_CAUSES).any {
            it is ParserException || it is EOFException ||
                (it is Loader.UnexpectedLoaderException &&
                    (it.cause is IllegalStateException || it.cause is IndexOutOfBoundsException))
        }

    /**
     * HTTP 416: a range at or past the end of the resource, i.e. cached spans or a resume position that no longer
     * match the stream (a re-resolved URL for another format/size). Fixed the same way as corrupt bytes.
     */
    fun isStaleRange(error: Throwable): Boolean = httpStatus(error) == 416 ||
        // Stalow: a saved file length shorter than the file (an early-ended response recorded as the end).
        generateSequence(error) { it.cause }.take(MAX_CAUSES).any {
            (it is androidx.media3.common.PlaybackException &&
                it.errorCode == androidx.media3.common.PlaybackException.ERROR_CODE_IO_READ_POSITION_OUT_OF_RANGE) ||
                (it is androidx.media3.datasource.DataSourceException &&
                    it.reason == androidx.media3.common.PlaybackException.ERROR_CODE_IO_READ_POSITION_OUT_OF_RANGE)
        }

    private const val MAX_CAUSES = 10
}

/**
 * A stream whose bytes do not parse (a torn cache span, a truncated or garbled response) is re-fetched once, from
 * scratch, before the track is failed: the extractor cannot recover from bad bytes in place, but a fresh fetch
 * almost always plays. [shouldRetry] allows one retry per item in a row, so a source that is really broken still
 * reaches the normal error handling instead of looping.
 */
class CorruptMediaRetry {
    private var lastRetriedMediaId: String? = null

    fun shouldRetry(mediaId: String, error: Throwable): Boolean {
        val refetchFixes = PlaybackErrors.isCorruptMedia(error) || PlaybackErrors.isStaleRange(error)
        if (!refetchFixes || mediaId == lastRetriedMediaId) return false
        lastRetriedMediaId = mediaId
        return true
    }
}

/**
 * A stream link that expires while the player still has plenty buffered. ExoPlayer's loader retries a 403 every few
 * seconds with the SAME cached link and only reports a player error once the buffer runs dry, so a long podcast kept
 * 403ing for over an hour (a playback report: "Response code: 403" every 5 s, buffer draining) before anything
 * re-resolved it. [shouldRefresh] says when to drop the cached link so the loader's next retry resolves a fresh one,
 * without interrupting what is playing: at most once per [minGapMs] for a key (the retry after a refresh must get
 * the chance to use the new link), and at most [maxPerKey] times in one series, so a link that cannot be fixed still
 * reaches the normal player-error handling. A series ends after [resetAfterMs] without a refresh (a progressive load
 * only completes at the end of the file, so success is not a usable signal; links last hours, so a later expiry in
 * the same item starts a new series).
 */
class ExpiredUrlRefresh(
    private val minGapMs: Long = 15_000,
    private val maxPerKey: Int = 4,
    private val resetAfterMs: Long = 10 * 60_000,
) {
    private val lastAt = HashMap<String, Long>()
    private val count = HashMap<String, Int>()

    /** The refresh attempt number (1-based) for [key] at [nowMs], or null when no refresh should happen now. */
    @Synchronized
    fun shouldRefresh(key: String, nowMs: Long): Int? {
        val last = lastAt[key]
        if (last != null && nowMs - last < minGapMs) return null
        if (last != null && nowMs - last > resetAfterMs) count.remove(key)
        val n = (count[key] ?: 0) + 1
        if (n > maxPerKey) return null
        lastAt[key] = nowMs
        count[key] = n
        return n
    }
}
