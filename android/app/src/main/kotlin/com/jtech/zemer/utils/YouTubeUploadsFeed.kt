package com.jtech.zemer.utils

import com.metrolist.innertube.models.Album
import com.metrolist.innertube.models.Artist
import com.metrolist.innertube.models.EpisodeItem
import com.metrolist.innertube.models.WatchEndpoint
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.time.Instant
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit

/**
 * Stalow: a channel's newest uploads from YouTube's public channel feed. YouTube Music's channel and podcast
 * pages pick a new episode up hours after YouTube does; this feed usually has it within minutes, so channel
 * pages and the New episodes row show it straight away.
 */
object YouTubeUploadsFeed {
    data class Upload(
        val videoId: String,
        val title: String,
        val channelId: String,
        val channelName: String,
        val published: Instant?,
        val thumbnail: String,
        val isShort: Boolean,
    ) {
        /** As an episode of [podcast] (or of the channel when null), ready for the app's lists and player. */
        fun asEpisode(podcast: Album? = null) = EpisodeItem(
            id = videoId,
            title = title,
            author = Artist(name = channelName, id = channelId),
            podcast = podcast,
            publishDateText = published?.toString(),
            thumbnail = thumbnail,
            endpoint = WatchEndpoint(videoId = videoId),
        )
    }

    private val client by lazy {
        OkHttpClient.Builder().callTimeout(15, TimeUnit.SECONDS).build()
    }

    // A few minutes of memory per channel, so opening the same page twice does not fetch twice.
    private const val FRESH_MS = 3 * 60_000L
    private val cache = ConcurrentHashMap<String, Pair<Long, List<Upload>>>()

    /** The channel's newest uploads (about 15), newest first, Shorts left out. Empty on any failure. */
    suspend fun latest(channelId: String): List<Upload> = withContext(Dispatchers.IO) {
        if (!channelId.startsWith("UC")) return@withContext emptyList()
        val now = System.currentTimeMillis()
        cache[channelId]?.takeIf { now - it.first < FRESH_MS }?.let { return@withContext it.second }
        val uploads = runCatching {
            val request = Request.Builder()
                .url("https://www.youtube.com/feeds/videos.xml?channel_id=$channelId")
                .build()
            client.newCall(request).execute().use { response ->
                if (!response.isSuccessful) emptyList() else parse(response.body?.string().orEmpty())
            }
        }.getOrDefault(emptyList()).filter { !it.isShort }
        if (uploads.isNotEmpty()) cache[channelId] = now to uploads
        uploads
    }

    private val entryRe = Regex("<entry>(.*?)</entry>", RegexOption.DOT_MATCHES_ALL)

    private fun tag(block: String, name: String): String? =
        Regex("<$name(?:\\s[^>]*)?>(.*?)</$name>", RegexOption.DOT_MATCHES_ALL).find(block)?.groupValues?.get(1)?.trim()

    private fun attr(block: String, element: String, attribute: String): String? =
        Regex("<$element\\b[^>]*\\b$attribute=\"([^\"]*)\"").find(block)?.groupValues?.get(1)

    /** Reads the feed's entries; internal for the unit tests. */
    internal fun parse(xml: String): List<Upload> {
        val feedChannelName = tag(xml.substringBefore("<entry>"), "title")?.let(::unescape).orEmpty()
        return entryRe.findAll(xml).mapNotNull { m ->
            val e = m.groupValues[1]
            val id = tag(e, "yt:videoId") ?: return@mapNotNull null
            val channelId = tag(e, "yt:channelId").orEmpty()
            val name = tag(e.substringAfter("<author>", "").substringBefore("</author>"), "name")?.let(::unescape)
                ?: feedChannelName
            val link = attr(e, "link", "href").orEmpty()
            Upload(
                videoId = id,
                title = unescape(tag(e, "media:title") ?: tag(e, "title").orEmpty()),
                channelId = channelId,
                channelName = name,
                published = tag(e, "published")?.let { runCatching { java.time.OffsetDateTime.parse(it).toInstant() }.getOrNull() },
                thumbnail = attr(e, "media:thumbnail", "url") ?: "https://i.ytimg.com/vi/$id/hqdefault.jpg",
                isShort = "/shorts/" in link,
            )
        }.toList()
    }

    private fun unescape(s: String): String = s
        .replace("&lt;", "<").replace("&gt;", ">").replace("&quot;", "\"")
        .replace("&#39;", "'").replace("&apos;", "'").replace("&amp;", "&")

    /**
     * The uploads that are newer than everything [knownIds] already shows: the feed's entries before the first
     * one already known. When none of the feed is known (the page lists only part of the channel's uploads),
     * only uploads from the last [recentDays] days.
     */
    fun newerThanKnown(uploads: List<Upload>, knownIds: Set<String>, now: Instant = Instant.now(), recentDays: Long = 3): List<Upload> {
        val firstKnown = uploads.indexOfFirst { it.videoId in knownIds }
        return if (firstKnown >= 0) uploads.take(firstKnown)
        else uploads.filter { it.published != null && it.published.isAfter(now.minusSeconds(recentDays * 86_400)) }
    }
}
