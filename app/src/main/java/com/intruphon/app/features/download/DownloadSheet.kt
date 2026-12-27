package com.intruphon.app.features.download

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.selectable
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.intruphon.app.R
import com.intruphon.app.core.ui.AppSheet
import com.intruphon.app.data.download.DownloadEngine
import com.intruphon.app.data.media.DownloadOption
import com.intruphon.app.data.media.FailReason
import com.intruphon.app.data.media.Kind
import com.intruphon.app.data.media.LoadResult
import com.intruphon.app.data.media.MediaInfo
import com.intruphon.app.data.media.MediaRepository
import com.intruphon.app.data.media.SpotifyLinks
import com.intruphon.app.data.media.SpotifyPage
import com.intruphon.app.data.media.SpotifyTrack
import com.intruphon.app.data.media.SpotifyResolve
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.runtime.State
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.style.TextOverflow
import android.graphics.Bitmap
import com.intruphon.app.data.media.LinkPreview
import com.intruphon.app.data.media.LinkPreviews
import com.intruphon.app.data.net.Thumbnails
import java.util.Locale

/** Bottom sheet that reads [link], lists the formats and starts the download. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DownloadSheet(link: String, onDismiss: () -> Unit, onStarted: () -> Unit = {}) {
    // A playlist link opens the list with checkboxes instead of the format list of one item.
    if (com.intruphon.app.core.LinkExtractor.isPlaylist(link)) {
        PlaylistSheet(link, onDismiss)
        return
    }
    // A Spotify song link becomes the YouTube link of its best match first; everything below then works on that link.
    val appContext = LocalContext.current.applicationContext
    var target by remember(link) { mutableStateOf(link) }
    var spotifyPreview by remember(link) { mutableStateOf<LinkPreview?>(null) }
    var spotifyTrack by remember(link) { mutableStateOf<SpotifyTrack?>(null) }
    val result by produceState<LoadResult?>(initialValue = null, link) {
        if (SpotifyLinks.isTrack(link)) {
            val track = SpotifyLinks.lookup(appContext, link)
            if (track == null) { value = LoadResult.Failed(FailReason.UNREADABLE); return@produceState }
            spotifyTrack = track
            spotifyPreview = LinkPreview(listOfNotNull(track.artist, track.title).joinToString(" - "), track.coverUrl)
            when (val r = SpotifyLinks.find(appContext, track)) {
                is SpotifyResolve.Found -> target = r.url
                is SpotifyResolve.Failed -> { value = LoadResult.Failed(r.reason); return@produceState }
            }
        }
        value = MediaRepository.load(target)
    }
    // The title and picture arrive in a fraction of the time the formats take, so the sheet looks filled while they load.
    val preview by produceState(LinkPreviews.peek(link), link) { if (value == null) value = LinkPreviews.load(link) }
    // TEMPORARY diagnostic (LoadLog): how long the person waited, by phase.
    val logContext = LocalContext.current.applicationContext
    val openedAt = remember { android.os.SystemClock.elapsedRealtime() }
    val share = remember { com.intruphon.app.data.stats.LoadLog.takeShare() }
    LaunchedEffect(result) {
        val r = result ?: return@LaunchedEffect
        val timing = MediaRepository.lastTiming
        val name = when (r) { is LoadResult.Ready -> "ok"; is LoadResult.Failed -> r.reason.name }
        withContext(Dispatchers.IO) {
            com.intruphon.app.data.stats.LoadLog.add(
                logContext,
                com.intruphon.app.data.stats.LoadEntry(
                    System.currentTimeMillis(), if (share != null) "share" else "app", share?.second ?: -1, share?.let { openedAt - it.first } ?: -1,
                    timing?.initMs ?: 0, timing?.fetchMs ?: 0, timing?.extractMs ?: 0, timing?.buildMs ?: 0, android.os.SystemClock.elapsedRealtime() - openedAt, timing == null, name,
                ),
            )
        }
    }
    // AppSheet opens fully from the start, so the Download button is never hidden below the fold.
    AppSheet(onDismiss = onDismiss) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 24.dp).padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            when (val r = result) {
                null -> LoadingFormats(spotifyPreview ?: preview)
                is LoadResult.Failed -> {
                    val message = when (r.reason) {
                        FailReason.NETWORK -> R.string.download_error_network
                        FailReason.UNREADABLE -> R.string.download_error_unreadable
                        FailReason.NO_FORMATS -> R.string.download_error_no_formats
                        FailReason.AGE_RESTRICTED -> R.string.download_error_age_restricted
                    }
                    Text(stringResource(message))
                    TextButton(onClick = onDismiss) { Text(stringResource(R.string.download_close)) }
                }
                is LoadResult.Ready -> FormatList(spotifyTrack?.let { SpotifyPage.applyTags(r.info, it) } ?: r.info, (spotifyPreview ?: preview)?.thumbnailUrl ?: r.info.metadata.coverUrl, target, onDismiss, onStarted)
            }
        }
    }
}

@Composable
private fun ColumnScope.FormatList(info: MediaInfo, thumbnailUrl: String?, link: String, onDismiss: () -> Unit, onStarted: () -> Unit) {
    val context = LocalContext.current
    val options = info.options
    val audio = options.filter { it.kind == Kind.AUDIO }
    val video = options.filter { it.kind == Kind.VIDEO }
    val audioPicks = picks(audio)
    val videoPicks = picks(video)
    val shownCount = audioPicks.size + videoPicks.size
    var expanded by rememberSaveable { mutableStateOf(false) }
    var selectedId by rememberSaveable { mutableStateOf<String?>(null) }
    val default = (audioPicks.firstOrNull() ?: videoPicks.first()).option
    val selected = options.firstOrNull { it.id == selectedId } ?: default

    fun start() {
        DownloadEngine.enqueue(info, selected, link)
        Toast.makeText(context, R.string.download_started, Toast.LENGTH_LONG).show()
        onStarted()
        onDismiss()
    }

    // Android 13+: ask once for permission to show the progress notification. Download starts either way.
    val askNotifications = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { start() }

    Text(stringResource(R.string.download_title), style = MaterialTheme.typography.titleLarge)
    LinkHeader(info.title, thumbnailUrl)
    // Only the list scrolls; the Download button below stays in view.
    Column(
        modifier = Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        if (expanded) {
            Section(R.string.download_section_audio, audio.map { Pick(it, null) }, selected) { selectedId = it.id }
            Section(R.string.download_section_video, video.map { Pick(it, null) }, selected) { selectedId = it.id }
        } else {
            Section(R.string.download_section_audio, audioPicks, selected) { selectedId = it.id }
            Section(R.string.download_section_video, videoPicks, selected) { selectedId = it.id }
        }
        if (options.size > shownCount) {
            TextButton(
                onClick = {
                    expanded = !expanded
                    // Back to the short list: keep the choice only if that list still shows it.
                    if (!expanded && (audioPicks + videoPicks).none { it.option.id == selected.id }) selectedId = null
                },
                modifier = Modifier.fillMaxWidth(),
            ) { Text(stringResource(if (expanded) R.string.download_fewer else R.string.download_more)) }
        }
    }
    Button(
        onClick = {
            val needsAsk = Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
            if (needsAsk) askNotifications.launch(Manifest.permission.POST_NOTIFICATIONS) else start()
        },
        modifier = Modifier.fillMaxWidth().height(56.dp),
    ) { Text(stringResource(R.string.download_button), style = MaterialTheme.typography.titleMedium) }
}

/** The picture of the link (small, from memory when already loaded) and its title; a grey bar stands in for the title until it is known. */
@Composable
private fun LinkHeader(title: String?, thumbnailUrl: String?) {
    val picture by rememberThumbnail(thumbnailUrl)
    Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(80.dp, 45.dp).clip(RoundedCornerShape(10.dp)).background(MaterialTheme.colorScheme.surfaceVariant)) {
            picture?.let { Image(it.asImageBitmap(), contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize()) }
        }
        if (title != null) {
            Text(title, style = MaterialTheme.typography.bodyMedium, maxLines = 2, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
        } else {
            Box(Modifier.weight(1f).height(16.dp).clip(CircleShape).background(MaterialTheme.colorScheme.surfaceVariant))
        }
    }
}

@Composable
private fun rememberThumbnail(url: String?): State<Bitmap?> = produceState(url?.let { Thumbnails.peek(it) }, url) {
    if (url != null && value == null) value = withContext(Dispatchers.IO) { Thumbnails.load(url) }
}

/** What the sheet shows while the formats are being read: the same layout as the finished sheet, with grey rows where the formats will be. */
@Composable
private fun ColumnScope.LoadingFormats(preview: LinkPreview?) {
    Text(stringResource(R.string.download_title), style = MaterialTheme.typography.titleLarge)
    LinkHeader(preview?.title, preview?.thumbnailUrl)
    LinearProgressIndicator(Modifier.fillMaxWidth())
    repeat(2) {
        Box(Modifier.padding(top = 8.dp).size(64.dp, 16.dp).clip(CircleShape).background(MaterialTheme.colorScheme.surfaceVariant))
        repeat(2) {
            Box(Modifier.fillMaxWidth().height(64.dp).clip(MaterialTheme.shapes.large).background(MaterialTheme.colorScheme.surfaceContainerHigh))
        }
    }
    Button(onClick = {}, enabled = false, modifier = Modifier.fillMaxWidth().height(56.dp)) {
        Text(stringResource(R.string.download_button), style = MaterialTheme.typography.titleMedium)
    }
}

@Composable
private fun Section(title: Int, picks: List<Pick>, selected: DownloadOption, onSelect: (DownloadOption) -> Unit) {
    if (picks.isEmpty()) return
    Text(stringResource(title), style = MaterialTheme.typography.labelLarge, modifier = Modifier.padding(top = 8.dp))
    picks.forEach { pick ->
        val option = pick.option
        val isSelected = option.id == selected.id
        Surface(
            shape = MaterialTheme.shapes.large,
            color = if (isSelected) MaterialTheme.colorScheme.secondaryContainer else MaterialTheme.colorScheme.surfaceContainerHigh,
            modifier = Modifier
                .fillMaxWidth()
                .clip(MaterialTheme.shapes.large)
                .selectable(selected = isSelected, role = Role.RadioButton, onClick = { onSelect(option) }),
        ) {
            Row(Modifier.padding(horizontal = 16.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                RadioButton(selected = isSelected, onClick = null)
                Column(Modifier.weight(1f).padding(start = 12.dp)) {
                    Text(
                        text = listOf(option.format, option.quality).filter { it.isNotEmpty() }.joinToString(" · "),
                        style = MaterialTheme.typography.bodyLarge,
                    )
                    val label = when (pick.end) {
                        End.HIGHEST -> R.string.download_highest
                        End.SMALLEST -> R.string.download_smallest
                        null -> null
                    }
                    if (label != null) Text(stringResource(label), style = MaterialTheme.typography.labelSmall)
                }
                option.sizeBytes?.let { Text(formatSize(it), style = MaterialTheme.typography.bodySmall) }
            }
        }
    }
}

private fun formatSize(bytes: Long): String =
    String.format(Locale.getDefault(), "%.1f MB", bytes / 1_048_576.0)
