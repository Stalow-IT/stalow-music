package com.jtech.zemer.ui.player

import androidx.compose.ui.unit.sp

import androidx.compose.ui.res.painterResource

import androidx.compose.foundation.layout.padding

import androidx.compose.foundation.layout.size

import androidx.compose.foundation.layout.height

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.jtech.zemer.LocalDatabase
import com.jtech.zemer.LocalDownloadUtil
import com.jtech.zemer.LocalPlayerConnection
import com.jtech.zemer.R
import com.jtech.zemer.constants.BlockVideosKey
import com.jtech.zemer.models.MediaMetadata
import com.jtech.zemer.playback.DownloadStateResolver
import com.jtech.zemer.playback.DownloadStatus
import com.jtech.zemer.ui.stalow.StalowOutlinedButton
import com.jtech.zemer.utils.rememberPreference
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

/**
 * The bottom row of the Now playing screen (Stalow design): Up next, Lyrics, Download, plus the sleep
 * timer. Shuffle and Repeat moved up next to Play; "more options" is in the header.
 */
@Composable
fun StalowPlayerActionRow(
    mediaMetadata: MediaMetadata?,
    onUpNext: () -> Unit,
    onLyrics: (() -> Unit)?,
    sleepTimerContent: @Composable () -> Unit,
    modifier: Modifier = Modifier,
) {
    // Equal tiles, each an icon with a short label under it, so every label fits on a phone.
    Row(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
        modifier = modifier.fillMaxWidth(),
    ) {
        StalowActionTile(R.drawable.queue_music, stringResource(R.string.stalow_up_next), onUpNext, Modifier.weight(1f))
        // Stalow: podcasts and long items get Bookmark (and Video when listening as audio) instead of Lyrics,
        // so the row keeps room on a phone.
        val bookmarkable = com.jtech.zemer.playback.Bookmarks.offeredFor(mediaMetadata)
        if (onLyrics != null && !bookmarkable) {
            StalowActionTile(R.drawable.lyrics, stringResource(R.string.stalow_lyrics), onLyrics, Modifier.weight(1f))
        }
        if (mediaMetadata != null && bookmarkable) {
            StalowBookmarkButton(mediaMetadata, Modifier.weight(1f))
        }
        StalowWatchVideoTile(Modifier.weight(1f))
        StalowRefreshTile(alwaysShown = bookmarkable, modifier = Modifier.weight(1f))
        if (mediaMetadata != null && !mediaMetadata.isEpisode) {
            StalowDownloadButton(mediaMetadata, Modifier.weight(1f))
        }
        androidx.compose.foundation.layout.Box(Modifier.weight(1f)) { sleepTimerContent() }
    }
}

/** One tile of the bottom row: an icon with a short label under it. */
@Composable
fun StalowActionTile(
    icon: Int,
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    content: (@Composable () -> Unit)? = null,
) {
    val c = com.jtech.zemer.ui.stalow.stalowColors
    androidx.compose.material3.Surface(
        onClick = onClick,
        enabled = enabled,
        shape = androidx.compose.foundation.shape.RoundedCornerShape(12.dp),
        color = c.surface,
        contentColor = c.text,
        border = androidx.compose.foundation.BorderStroke(1.dp, c.border),
        modifier = modifier.height(60.dp),
    ) {
        androidx.compose.foundation.layout.Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
            modifier = Modifier.fillMaxWidth().padding(horizontal = 3.dp),
        ) {
            if (content != null) content() else androidx.compose.material3.Icon(painterResource(icon), contentDescription = null, modifier = Modifier.size(22.dp))
            androidx.compose.foundation.layout.Spacer(Modifier.height(4.dp))
            // The label shrinks (down to 9sp) to fit the tile on a narrow phone, so it is never cut off.
            androidx.compose.foundation.text.BasicText(
                text = label,
                style = androidx.compose.ui.text.TextStyle(
                    color = c.text,
                    fontWeight = androidx.compose.ui.text.font.FontWeight.SemiBold,
                    textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                ),
                maxLines = 1,
                autoSize = androidx.compose.foundation.text.TextAutoSize.StepBased(minFontSize = 9.sp, maxFontSize = 13.sp, stepSize = 0.5.sp),
            )
        }
    }
}

/**
 * Download for the song that is playing: "Download", then the progress while it downloads, then
 * "Downloaded". Same rules as the player menu's download row (a video-capable item downloads its
 * video unless videos are blocked). Removing a download stays in the player menu.
 */
@Composable
private fun StalowDownloadButton(mediaMetadata: MediaMetadata, modifier: Modifier = Modifier) {
    val database = LocalDatabase.current
    val downloadUtil = LocalDownloadUtil.current
    val playerConnection = LocalPlayerConnection.current ?: return
    val coroutineScope = rememberCoroutineScope()
    val (blockVideos, _) = rememberPreference(BlockVideosKey, false)
    val live by downloadUtil.getMediaStoreDownload(mediaMetadata.id).collectAsState(initial = null)
    val librarySong by database.song(mediaMetadata.id).collectAsState(initial = null)
    val currentItemIsVideo by playerConnection.currentItemIsVideo.collectAsState()
    val isDownloaded = librarySong?.song?.isDownloaded == true
    val status = DownloadStateResolver.forSong(isDownloaded, live)
    val progress = DownloadStateResolver.songProgress(isDownloaded, live)
    val label = when (status) {
        DownloadStatus.DOWNLOADED -> stringResource(R.string.stalow_downloaded)
        DownloadStatus.DOWNLOADING -> "${(progress * 100).roundToInt()}%"
        DownloadStatus.NOT_DOWNLOADED -> stringResource(R.string.action_download)
    }
    StalowActionTile(
        icon = if (status == DownloadStatus.DOWNLOADED) R.drawable.offline else R.drawable.download,
        label = label,
        enabled = status == DownloadStatus.NOT_DOWNLOADED,
        onClick = {
            // Stalow: downloads are always the sound (videos and podcasts too).
            coroutineScope.launch(Dispatchers.IO) {
                database.transaction { insert(mediaMetadata) }
                database.song(mediaMetadata.id).first()?.let {
                    downloadUtil.downloadToMediaStore(it)
                }
            }
        },
        modifier = modifier,
    )
}

/**
 * Stalow: saves the exact place in a podcast, shiur or long video, so you can play music in between and
 * come back to it from Home > Bookmarks. Offered for episodes and long items ([com.jtech.zemer.playback.Bookmarks.offeredFor]).
 */
@Composable
private fun StalowBookmarkButton(mediaMetadata: MediaMetadata, modifier: Modifier = Modifier) {
    val playerConnection = LocalPlayerConnection.current ?: return
    val context = androidx.compose.ui.platform.LocalContext.current
    var saved by rememberPreference(com.jtech.zemer.playback.BookmarksKey, "")
    StalowActionTile(
        icon = R.drawable.bookmark,
        label = stringResource(R.string.stalow_bookmark),
        onClick = {
            val position = playerConnection.player.currentPosition
            val bookmark = com.jtech.zemer.playback.Bookmarks.of(mediaMetadata, position, System.currentTimeMillis())
            saved = com.jtech.zemer.playback.Bookmarks.encode(
                com.jtech.zemer.playback.Bookmarks.add(com.jtech.zemer.playback.Bookmarks.decode(saved), bookmark),
            )
            android.widget.Toast.makeText(
                context,
                context.getString(R.string.stalow_bookmark_saved, com.jtech.zemer.utils.makeTimeString(position)),
                android.widget.Toast.LENGTH_SHORT,
            ).show()
        },
        modifier = modifier,
    )
}

/**
 * Stalow: the way back to video after Audio only. Shown only while the item plays as audio and has a
 * video (the same availability as the Song/Video pill); a tap switches to video and remembers the choice.
 */
@Composable
private fun androidx.compose.foundation.layout.RowScope.StalowWatchVideoTile(modifier: Modifier = Modifier) {
    val playerConnection = LocalPlayerConnection.current ?: return
    val available by playerConnection.videoModeAvailable.collectAsState()
    val isVideoMode by playerConnection.isVideoMode.collectAsState()
    if (!available || isVideoMode) return
    StalowActionTile(
        icon = R.drawable.ondemand_video,
        label = stringResource(R.string.video),
        onClick = { playerConnection.chooseVideo(true) },
        modifier = modifier,
    )
}

/**
 * Stalow: Refresh, for a stuck item. Always there for podcasts and long items (a report: it was missing when needed);
 * for songs, while the item has been loading for a few seconds when it should play, or after a playback error. A tap
 * starts it again from the same place (a second tap tries another source), says so, and shows "Refreshing…" until
 * it plays again.
 */
@Composable
private fun androidx.compose.foundation.layout.RowScope.StalowRefreshTile(
    alwaysShown: Boolean,
    modifier: Modifier = Modifier,
) {
    val playerConnection = LocalPlayerConnection.current ?: return
    val context = androidx.compose.ui.platform.LocalContext.current
    val state by playerConnection.playbackState.collectAsState()
    val error by playerConnection.error.collectAsState()
    val isPlaying by playerConnection.isPlaying.collectAsState()
    var stuck by androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateOf(false) }
    var refreshingSince by androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateOf(0L) }
    androidx.compose.runtime.LaunchedEffect(state, error) {
        stuck = false
        if (error != null) { stuck = true; return@LaunchedEffect }
        if (state == androidx.media3.common.Player.STATE_BUFFERING || state == androidx.media3.common.Player.STATE_IDLE) {
            kotlinx.coroutines.delay(3_000)
            stuck = playerConnection.player.playWhenReady
        }
    }
    // "Refreshing…" until the item plays again, for at most 20 s.
    androidx.compose.runtime.LaunchedEffect(refreshingSince) {
        if (refreshingSince != 0L) { kotlinx.coroutines.delay(20_000); refreshingSince = 0L }
    }
    androidx.compose.runtime.LaunchedEffect(isPlaying, state) {
        if (refreshingSince != 0L && isPlaying && state == androidx.media3.common.Player.STATE_READY &&
            android.os.SystemClock.elapsedRealtime() - refreshingSince > 1_500
        ) refreshingSince = 0L
    }
    val refreshing = refreshingSince != 0L
    if (!alwaysShown && !stuck && !refreshing) return
    StalowActionTile(
        icon = R.drawable.replay,
        label = stringResource(if (refreshing) R.string.stalow_refreshing else R.string.stalow_refresh),
        onClick = {
            val message = when (playerConnection.refresh()) {
                com.jtech.zemer.playback.MusicService.RefreshResult.REFRESHED -> R.string.stalow_refresh_started
                com.jtech.zemer.playback.MusicService.RefreshResult.OTHER_SOURCE -> R.string.stalow_refresh_other_source
                com.jtech.zemer.playback.MusicService.RefreshResult.BUSY -> R.string.stalow_refresh_busy
                com.jtech.zemer.playback.MusicService.RefreshResult.NOTHING -> null
            }
            if (message != null) {
                android.widget.Toast.makeText(context, message, android.widget.Toast.LENGTH_SHORT).show()
                refreshingSince = android.os.SystemClock.elapsedRealtime()
            }
        },
        modifier = modifier,
        content = if (refreshing) {
            { androidx.compose.material3.CircularProgressIndicator(strokeWidth = 2.dp, modifier = Modifier.size(20.dp)) }
        } else null,
    )
}
