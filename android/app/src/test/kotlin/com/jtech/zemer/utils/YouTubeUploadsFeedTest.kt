package com.jtech.zemer.utils

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant

class YouTubeUploadsFeedTest {
    private val xml = """<?xml version="1.0" encoding="UTF-8"?>
<feed xmlns:yt="http://www.youtube.com/xml/schemas/2015" xmlns:media="http://search.yahoo.com/mrss/" xmlns="http://www.w3.org/2005/Atom">
 <title>Some Channel &amp; Friends</title>
 <entry>
  <id>yt:video:AAA</id>
  <yt:videoId>AAA</yt:videoId>
  <yt:channelId>UCxyz</yt:channelId>
  <title>Episode 2 &quot;New&quot;</title>
  <link rel="alternate" href="https://www.youtube.com/watch?v=AAA"/>
  <author><name>Some Channel &amp; Friends</name></author>
  <published>2026-12-19T10:00:00+00:00</published>
  <media:group><media:title>Episode 2 &quot;New&quot;</media:title><media:thumbnail url="https://i1.ytimg.com/vi/AAA/hqdefault.jpg" width="480" height="360"/></media:group>
 </entry>
 <entry>
  <yt:videoId>SSS</yt:videoId>
  <yt:channelId>UCxyz</yt:channelId>
  <title>A short</title>
  <link rel="alternate" href="https://www.youtube.com/shorts/SSS"/>
  <published>2026-12-18T10:00:00+00:00</published>
 </entry>
 <entry>
  <yt:videoId>BBB</yt:videoId>
  <yt:channelId>UCxyz</yt:channelId>
  <title>Episode 1</title>
  <link rel="alternate" href="https://www.youtube.com/watch?v=BBB"/>
  <published>2026-12-10T10:00:00+00:00</published>
 </entry>
</feed>"""

    @Test fun readsEntries() {
        val u = YouTubeUploadsFeed.parse(xml)
        assertEquals(listOf("AAA", "SSS", "BBB"), u.map { it.videoId })
        assertEquals("Episode 2 \"New\"", u[0].title)
        assertEquals("Some Channel & Friends", u[0].channelName)
        assertEquals("UCxyz", u[0].channelId)
        assertEquals("https://i1.ytimg.com/vi/AAA/hqdefault.jpg", u[0].thumbnail)
        assertEquals(Instant.parse("2026-12-19T10:00:00Z"), u[0].published)
        assertTrue(u[1].isShort)
        assertEquals("https://i.ytimg.com/vi/BBB/hqdefault.jpg", u[2].thumbnail)
    }

    @Test fun newerThanKnownStopsAtFirstKnown() {
        val u = YouTubeUploadsFeed.parse(xml).filter { !it.isShort }
        assertEquals(listOf("AAA"), YouTubeUploadsFeed.newerThanKnown(u, setOf("BBB")).map { it.videoId })
        assertEquals(emptyList<String>(), YouTubeUploadsFeed.newerThanKnown(u, setOf("AAA")).map { it.videoId })
    }

    @Test fun nothingKnownKeepsOnlyRecent() {
        val u = YouTubeUploadsFeed.parse(xml).filter { !it.isShort }
        val now = Instant.parse("2026-12-20T10:00:00Z")
        assertEquals(listOf("AAA"), YouTubeUploadsFeed.newerThanKnown(u, emptySet(), now).map { it.videoId })
    }
}
