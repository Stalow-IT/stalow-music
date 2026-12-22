package com.jtech.zemer.playback

import android.net.Uri
import androidx.media3.common.C
import androidx.media3.datasource.DataSource
import androidx.media3.datasource.DataSpec
import androidx.media3.datasource.TransferListener
import java.io.IOException

/**
 * Stalow: reads the whole range that was asked for, even when YouTube ends a response early.
 *
 * A report: a 4 MB request for the start of a long podcast's video file came back with 2.7 MB. The player cache
 * takes a response that ends early as the end of the file and records that length, so the next read, further into
 * the video, failed as "position out of range" and video went back to audio. The same cut-off (about 1.5 MB) was
 * behind every "video fails at 2 MB" report. Here a response that ends before the range is complete is continued
 * with a new request from where it stopped, so the cache only ever sees complete ranges.
 */
class ResumingDataSource(private val upstream: DataSource) : DataSource {
    private var spec: DataSpec? = null
    private var wanted = C.LENGTH_UNSET.toLong()
    private var bytesRead = 0L
    private var reopens = 0

    override fun addTransferListener(transferListener: TransferListener) = upstream.addTransferListener(transferListener)

    override fun open(dataSpec: DataSpec): Long {
        spec = dataSpec
        bytesRead = 0
        reopens = 0
        val got = upstream.open(dataSpec)
        wanted = wantedLength(dataSpec.position, dataSpec.length, got, documentSize(upstream.responseHeaders))
        return wanted
    }

    override fun read(buffer: ByteArray, offset: Int, length: Int): Int {
        if (length == 0) return 0
        while (true) {
            if (wanted != C.LENGTH_UNSET.toLong() && bytesRead >= wanted) return C.RESULT_END_OF_INPUT
            val n = try {
                upstream.read(buffer, offset, if (wanted == C.LENGTH_UNSET.toLong()) length else minOf(length.toLong(), wanted - bytesRead).toInt())
            } catch (e: IOException) {
                if (!canResume()) throw e
                resume()
                continue
            }
            if (n == C.RESULT_END_OF_INPUT) {
                if (!canResume()) return C.RESULT_END_OF_INPUT
                if (!resume()) return C.RESULT_END_OF_INPUT
                continue
            }
            bytesRead += n
            return n
        }
    }

    private fun canResume(): Boolean =
        wanted != C.LENGTH_UNSET.toLong() && bytesRead < wanted && reopens < MAX_REOPENS

    /** A new request for the rest of the range; false when the source has nothing more there. */
    private fun resume(): Boolean {
        val current = spec ?: return false
        reopens++
        runCatching { upstream.close() }
        val rest = current.subrange(bytesRead, wanted - bytesRead)
        val got = try {
            upstream.open(rest)
        } catch (e: IOException) {
            // Out of range: the file really ends here (its size was not known), so this is the end.
            if (PlaybackErrors.httpStatus(e) == 416) { wanted = bytesRead; return false }
            throw e
        }
        if (got == 0L) { wanted = bytesRead; return false }
        PlaybackReport.add("a download ended early after ${bytesRead / 1024} KB of ${wanted / 1024} KB: continuing it (try $reopens)")
        return true
    }

    override fun getUri(): Uri? = upstream.uri

    override fun getResponseHeaders(): Map<String, List<String>> = upstream.responseHeaders

    override fun close() {
        spec = null
        upstream.close()
    }

    class Factory(private val upstream: DataSource.Factory) : DataSource.Factory {
        override fun createDataSource(): DataSource = ResumingDataSource(upstream.createDataSource())
    }

    companion object {
        private const val MAX_REOPENS = 20

        /**
         * How many bytes the range holds: the length asked for, cut at the end of the file when the response says
         * where that is. Unbounded requests keep what the response said.
         */
        fun wantedLength(position: Long, requested: Long, opened: Long, documentSize: Long): Long {
            val unset = C.LENGTH_UNSET.toLong()
            if (requested == unset) return opened
            if (documentSize != unset) return maxOf(0L, minOf(requested, documentSize - position))
            return requested
        }

        /** The file's total size from a `Content-Range: bytes a-b/total` header, or LENGTH_UNSET. */
        fun documentSize(headers: Map<String, List<String>>): Long {
            val value = headers.entries.firstOrNull { it.key.equals("Content-Range", ignoreCase = true) }?.value?.firstOrNull()
                ?: return C.LENGTH_UNSET.toLong()
            return value.substringAfterLast('/', "").trim().toLongOrNull() ?: C.LENGTH_UNSET.toLong()
        }
    }
}
