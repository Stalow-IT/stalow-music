package com.jtech.zemer.ui.screens.settings

import android.content.Intent
import android.os.Build
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarScrollBehavior
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.navigation.NavController
import com.jtech.zemer.BuildConfig
import com.jtech.zemer.LocalPlayerAwareWindowInsets
import com.jtech.zemer.R
import com.jtech.zemer.playback.PlaybackReport
import com.jtech.zemer.ui.component.AppBarTitle
import com.jtech.zemer.ui.component.BackNavigationIcon
import com.jtech.zemer.ui.component.PreferenceEntry
import com.jtech.zemer.ui.component.SettingsCardGroup
import com.jtech.zemer.ui.component.SettingsScreenTopSpacing
import com.jtech.zemer.ui.component.zemerTopAppBarColors

/** Settings > Playback report: share what playback did, when the sound cuts out (see [PlaybackReport]). */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PlaybackReportSettings(
    navController: NavController,
    scrollBehavior: TopAppBarScrollBehavior,
) {
    val context = LocalContext.current
    var lines by remember { mutableIntStateOf(PlaybackReport.size) }

    Column(
        Modifier
            .windowInsetsPadding(LocalPlayerAwareWindowInsets.current)
            .verticalScroll(rememberScrollState()),
    ) {
        Spacer(Modifier.height(SettingsScreenTopSpacing))
        Text(
            stringResource(R.string.stalow_playback_report_explain),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(horizontal = 24.dp, vertical = 8.dp),
        )
        SettingsCardGroup(
            rows = listOf({
                PreferenceEntry(
                    title = { Text(stringResource(R.string.stalow_playback_report_share)) },
                    description = stringResource(R.string.stalow_playback_report_lines, lines),
                    icon = { Icon(painterResource(R.drawable.share), null) },
                    onClick = {
                        val header = "Stalow Music ${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE}) on Android ${Build.VERSION.RELEASE}, ${Build.MANUFACTURER} ${Build.MODEL}"
                        val crash = java.io.File(context.filesDir, PlaybackReport.CRASH_FILE)
                        val crashText = if (crash.exists()) runCatching { crash.readText() }.getOrDefault("") else ""
                        // Full report also goes as a file, oldest first, so nothing is lost to a length limit.
                        val attached = runCatching {
                            val f = java.io.File(context.cacheDir, "stalow-playback-report.txt")
                            f.writeText(PlaybackReport.text(header) + (if (crashText.isNotBlank()) "\n\n===== Last crash =====\n$crashText" else ""))
                            androidx.core.content.FileProvider.getUriForFile(context, "${context.packageName}.FileProvider", f)
                        }.getOrNull()
                        val send = Intent(Intent.ACTION_SEND).apply {
                            type = "text/plain"
                            putExtra(Intent.EXTRA_SUBJECT, "Stalow Music playback report")
                            putExtra(Intent.EXTRA_TEXT, PlaybackReport.textNewestFirst(header, crashText))
                            if (attached != null) {
                                putExtra(Intent.EXTRA_STREAM, attached)
                                clipData = android.content.ClipData.newRawUri(null, attached)
                                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                            }
                        }
                        context.startActivity(Intent.createChooser(send, null))
                    },
                )
            }, {
                PreferenceEntry(
                    title = { Text(stringResource(R.string.stalow_playback_report_save)) },
                    description = stringResource(R.string.stalow_playback_report_save_desc),
                    icon = { Icon(painterResource(R.drawable.download), null) },
                    onClick = {
                        val header = "Stalow Music ${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE}) on Android ${Build.VERSION.RELEASE}, ${Build.MANUFACTURER} ${Build.MODEL}"
                        val crash = java.io.File(context.filesDir, PlaybackReport.CRASH_FILE)
                        val crashText = if (crash.exists()) runCatching { crash.readText() }.getOrDefault("") else ""
                        val name = saveReportToDownloads(context, PlaybackReport.textNewestFirst(header, crashText))
                        android.widget.Toast.makeText(
                            context,
                            if (name != null) context.getString(R.string.stalow_playback_report_saved, name)
                            else context.getString(R.string.stalow_playback_report_save_failed),
                            android.widget.Toast.LENGTH_LONG,
                        ).show()
                    },
                )
                val playerConnection = com.jtech.zemer.LocalPlayerConnection.current
                var askFreshStart by remember { androidx.compose.runtime.mutableStateOf(false) }
                PreferenceEntry(
                    title = { Text(stringResource(R.string.stalow_fresh_start)) },
                    description = stringResource(R.string.stalow_fresh_start_desc),
                    icon = { Icon(painterResource(R.drawable.replay), null) },
                    onClick = { askFreshStart = true },
                )
                if (askFreshStart) {
                    androidx.compose.material3.AlertDialog(
                        onDismissRequest = { askFreshStart = false },
                        title = { Text(stringResource(R.string.stalow_fresh_start)) },
                        text = { Text(stringResource(R.string.stalow_fresh_start_confirm)) },
                        confirmButton = {
                            androidx.compose.material3.TextButton(onClick = {
                                askFreshStart = false
                                playerConnection?.freshStart()
                                android.widget.Toast.makeText(context, R.string.stalow_fresh_start_done, android.widget.Toast.LENGTH_LONG).show()
                            }) { Text(stringResource(R.string.stalow_fresh_start)) }
                        },
                        dismissButton = {
                            androidx.compose.material3.TextButton(onClick = { askFreshStart = false }) { Text(stringResource(android.R.string.cancel)) }
                        },
                    )
                }
                PreferenceEntry(
                    title = { Text(stringResource(R.string.stalow_playback_report_clear)) },
                    icon = { Icon(painterResource(R.drawable.history), null) },
                    onClick = { PlaybackReport.clear(); java.io.File(context.filesDir, PlaybackReport.CRASH_FILE).delete(); lines = 0 },
                )
            }),
        )
    }

    TopAppBar(
        title = { AppBarTitle(stringResource(R.string.stalow_playback_report)) },
        navigationIcon = { BackNavigationIcon(navController) },
        scrollBehavior = scrollBehavior,
        colors = zemerTopAppBarColors(),
    )
}

/**
 * Writes the report to the phone's public Downloads folder, where any app (a chat, email, Files) can pick it
 * up as an attachment. Returns the file name, or null when it could not be saved.
 */
private fun saveReportToDownloads(context: android.content.Context, text: String): String? = runCatching {
    val stamp = java.text.SimpleDateFormat("yyyy-MM-dd_HH-mm", java.util.Locale.US).format(java.util.Date())
    val name = "stalow-playback-report_$stamp.txt"
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
        val values = android.content.ContentValues().apply {
            put(android.provider.MediaStore.MediaColumns.DISPLAY_NAME, name)
            put(android.provider.MediaStore.MediaColumns.MIME_TYPE, "text/plain")
            put(android.provider.MediaStore.MediaColumns.RELATIVE_PATH, android.os.Environment.DIRECTORY_DOWNLOADS)
        }
        val resolver = context.contentResolver
        val uri = resolver.insert(android.provider.MediaStore.Downloads.EXTERNAL_CONTENT_URI, values) ?: return null
        resolver.openOutputStream(uri)?.use { it.write(text.toByteArray(Charsets.UTF_8)) } ?: return null
        name
    } else {
        @Suppress("DEPRECATION")
        val dir = android.os.Environment.getExternalStoragePublicDirectory(android.os.Environment.DIRECTORY_DOWNLOADS)
        dir.mkdirs()
        java.io.File(dir, name).writeText(text)
        name
    }
}.getOrNull()
