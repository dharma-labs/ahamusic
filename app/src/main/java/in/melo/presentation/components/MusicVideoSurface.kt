package `in`.melo.presentation.components

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.os.SystemClock
import android.view.TextureView
import androidx.annotation.OptIn
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.PlaybackParameters
import androidx.media3.common.Player
import androidx.media3.common.VideoSize
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.okhttp.OkHttpDataSource
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.ProgressiveMediaSource
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.withContext
import `in`.melo.data.youtube.YouTubeMusic
import `in`.melo.data.youtube.YouTubeVideo
import `in`.melo.playback.MusicVideoClock
import kotlin.math.abs

/**
 * The picture of a music video, muted, kept in step with the song playing underneath. Its own small
 * player, apart from the one playing audio: it takes no audio track and asks for no audio focus, so
 * the song is never interrupted. A TextureView, so the blur and scrim over the cover still apply.
 * Nothing is fetched until the full player actually asks for it.
 */
@OptIn(UnstableApi::class)
@Composable
internal fun MusicVideoSurface(videoId: String?, clock: MusicVideoClock, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    var stream by remember(videoId) { mutableStateOf<YouTubeVideo?>(null) }
    LaunchedEffect(videoId) {
        stream = videoId?.let { id ->
            val ceiling = if (metered(context)) METERED_HEIGHT else FREE_HEIGHT
            withContext(Dispatchers.IO) { runCatching { YouTubeMusic.videoStream(id, ceiling) }.getOrNull() }
        }
    }
    val video = stream ?: return
    val player = remember(video) {
        ExoPlayer.Builder(context).build().apply {
            volume = 0f
            trackSelectionParameters = trackSelectionParameters.buildUpon()
                .setTrackTypeDisabled(C.TRACK_TYPE_AUDIO, true).build()
            // The address only answers the client that obtained it, exactly as the audio stream does.
            val source = OkHttpDataSource.Factory(YouTubeMusic.http).setUserAgent(video.userAgent)
            setMediaSource(ProgressiveMediaSource.Factory(source).createMediaSource(MediaItem.fromUri(video.url)))
            playWhenReady = clock.playing()
            prepare()
        }
    }
    var framed by remember(video) { mutableStateOf(false) }
    val shown by animateFloatAsState(if (framed) 1f else 0f, tween(420), label = "MusicVideoFade")

    LifecycleEventEffect(Lifecycle.Event.ON_STOP) { player.pause() }
    LifecycleEventEffect(Lifecycle.Event.ON_START) { if (clock.playing()) player.play() }
    DisposableEffect(player) {
        val failures = object : Player.Listener {
            override fun onPlayerError(error: PlaybackException) { framed = false }
        }
        player.addListener(failures)
        onDispose {
            player.removeListener(failures)
            player.release()
        }
    }
    LaunchedEffect(player) {
        var lastSeekAt = 0L
        var applied = 1f
        while (isActive) {
            delay(SYNC_EVERY_MS)
            val music = clock.position()
            if (music < 0 || !clock.playing()) {
                if (player.isPlaying) player.pause()
                continue
            }
            if (!player.isPlaying && player.playbackState != Player.STATE_ENDED) player.playWhenReady = true
            val drift = player.currentPosition - music
            if (abs(drift) > SEEK_DRIFT_MS) {
                // A seek drops frames, so only one a second and a half however far the picture has run.
                val now = SystemClock.elapsedRealtime()
                if (now - lastSeekAt > SEEK_COOLDOWN_MS) {
                    lastSeekAt = now
                    player.seekTo(music)
                }
            } else {
                // A short gap is closed by the frame rate rather than by a seek.
                val nudge = if (abs(drift) > IGNORE_DRIFT_MS) (-drift / 1000f).coerceIn(-0.1f, 0.1f) else 0f
                val wanted = clock.speed() * (1f + nudge)
                if (abs(wanted - applied) > 0.005f) {
                    applied = wanted
                    player.playbackParameters = PlaybackParameters(wanted)
                }
            }
        }
    }

    AndroidView(
        factory = { viewContext ->
            TextureView(viewContext).also { view ->
                player.setVideoTextureView(view)
                var size = player.videoSizeOf()
                view.addOnLayoutChangeListener { _, _, _, _, _, _, _, _, _ -> view.cropTo(size) }
                player.addListener(object : Player.Listener {
                    override fun onVideoSizeChanged(videoSize: VideoSize) {
                        size = videoSize
                        view.cropTo(videoSize)
                    }
                    override fun onRenderedFirstFrame() { framed = true }
                })
            }
        },
        modifier = modifier.graphicsLayer { alpha = shown },
    )
}

/** The frame size the surface is showing, in the shape a [TextureView] can be cropped to. */
@OptIn(UnstableApi::class)
private fun ExoPlayer.videoSizeOf(): VideoSize {
    val size = videoSize
    return if (size.width > 0 && size.height > 0) VideoSize(size.width, size.height) else VideoSize.UNKNOWN
}

private const val FREE_HEIGHT = 1080
private const val METERED_HEIGHT = 480
private const val SYNC_EVERY_MS = 250L
private const val SEEK_DRIFT_MS = 450L
private const val IGNORE_DRIFT_MS = 25L
private const val SEEK_COOLDOWN_MS = 1_500L

/** A phone plan that counts what it carries: the picture is kept small. */
private fun metered(context: Context): Boolean {
    val manager = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager ?: return true
    val capabilities = manager.getNetworkCapabilities(manager.activeNetwork) ?: return true
    return !capabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_NOT_METERED)
}
