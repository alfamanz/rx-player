package com.salz.rxplayer.ui.components

import android.net.Uri
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.datasource.HttpDataSource
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.PlayerView
import com.salz.rxplayer.RxPlayerApp
import com.salz.rxplayer.ui.theme.Accent
import java.io.File

/** ExoPlayer-backed main video surface (MP4 + HLS). Switches source while keeping position. */
@Composable
fun VideoPlayer(
    source: String?,
    modifier: Modifier = Modifier,
    onExpired: () -> Unit = {},
) {
    val context = LocalContext.current
    val latestOnExpired by rememberUpdatedState(onExpired)
    var reportedFor by remember { mutableStateOf<String?>(null) }
    val player = remember {
        ExoPlayer.Builder(context).build().apply {
            setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(C.USAGE_MEDIA)
                    .setContentType(C.AUDIO_CONTENT_TYPE_MOVIE)
                    .build(),
                true,
            )
            playWhenReady = true
        }
    }
    DisposableEffect(Unit) {
        val listener = object : Player.Listener {
            override fun onPlayerError(error: PlaybackException) {
                val code = generateSequence<Throwable>(error) { it.cause }
                    .filterIsInstance<HttpDataSource.InvalidResponseCodeException>()
                    .firstOrNull()
                    ?.responseCode
                if (code == 403 || code == 401) {
                    val current = player.currentMediaItem?.localConfiguration?.uri?.toString()
                    if (current != null && reportedFor != current) {
                        reportedFor = current
                        latestOnExpired()
                    }
                }
            }
        }
        player.addListener(listener)
        onDispose {
            player.removeListener(listener)
            player.release()
        }
    }
    LaunchedEffect(source) {
        if (source.isNullOrBlank()) {
            // Source nulled while the signed URL is being renewed: keep the
            // media item and position so playback resumes where it stopped.
            return@LaunchedEffect
        }
        val pos = player.currentPosition
        val wasPlaying = player.playWhenReady
        player.setMediaItem(MediaItem.fromUri(source))
        player.prepare()
        if (pos > 0) player.seekTo(pos)
        player.playWhenReady = wasPlaying
    }
    AndroidView(
        factory = { ctx ->
            PlayerView(ctx).apply {
                useController = true
                keepScreenOn = true
                setShowBuffering(PlayerView.SHOW_BUFFERING_WHEN_PLAYING)
                this.player = player
            }
        },
        modifier = modifier,
        update = { it.player = player },
    )
}

/** Muted looping preview clip played from the local preview cache file. */
@Composable
fun PreviewPlayer(filePath: String, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val player = remember {
        ExoPlayer.Builder(context).build().apply {
            setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(C.USAGE_MEDIA)
                    .setContentType(C.AUDIO_CONTENT_TYPE_MOVIE)
                    .build(),
                true,
            )
            volume = 0f
            repeatMode = androidx.media3.common.Player.REPEAT_MODE_ONE
            playWhenReady = true
        }
    }
    DisposableEffect(Unit) {
        onDispose { player.release() }
    }
    LaunchedEffect(filePath) {
        player.setMediaItem(MediaItem.fromUri(Uri.fromFile(File(filePath))))
        player.prepare()
    }
    AndroidView(
        factory = { ctx ->
            PlayerView(ctx).apply {
                useController = false
                this.player = player
            }
        },
        modifier = modifier,
        update = { it.player = player },
    )
}

/**
 * Fullscreen preview dialog. Pulls the preview clip through PreviewStore so it
 * plays from disk when cached (no CDN refetch on rewatches / app relaunch).
 */
@Composable
fun PreviewDialog(
    previewUrl: String,
    title: String,
    onClose: () -> Unit,
    onOpen: () -> Unit,
) {
    val context = LocalContext.current
    val app = context.applicationContext as RxPlayerApp
    var localPath by remember(previewUrl) { mutableStateOf<String?>(null) }
    var failed by remember(previewUrl) { mutableStateOf(false) }

    LaunchedEffect(previewUrl) {
        val file = app.previews.ensure(previewUrl)
        if (file != null) {
            localPath = file.absolutePath
        } else {
            failed = true
        }
    }

    Dialog(
        onDismissRequest = onClose,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        Box(modifier = Modifier.fillMaxSize().background(Color.Black)) {
            val path = localPath
            when {
                path != null -> PreviewPlayer(filePath = path, modifier = Modifier.fillMaxSize())
                failed -> Text(
                    text = "Preview tidak tersedia",
                    color = Color.White,
                    modifier = Modifier.align(Alignment.Center),
                )
                else -> CircularProgressIndicator(
                    color = Accent,
                    modifier = Modifier.align(Alignment.Center),
                )
            }
            Row(
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .fillMaxWidth()
                    .padding(12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                IconButton(onClick = onClose) {
                    Icon(Icons.Default.Close, contentDescription = "Tutup", tint = Color.White)
                }
                Spacer(Modifier.weight(1f))
                TextButton(onClick = onOpen) {
                    Text("Buka", color = Color.White)
                }
            }
        }
    }
}
