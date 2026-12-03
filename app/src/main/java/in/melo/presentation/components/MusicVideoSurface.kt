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
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.PlaybackParameters
import androidx.media3.common.Player
import androidx.media3.common.VideoSize
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.okhttp.OkHttpDataSource
import androidx.media3.exoplayer.DefaultLoadControl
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
 *
 * Built to stay out of the way of the picture. The player is made once and only ever handed a new
 * source, so a change of song costs a buffer and not a rebuild; the address of a video is remembered,
 * so a song played twice is fetched once; and [active] lets the full player close without the surface
 * being torn down underneath it.
 */
@OptIn(UnstableApi::class)
@Composable
internal fun MusicVideoSurface(
    videoId: String?,
    clock: MusicVideoClock,
    modifier: Modifier = Modifier,
    active: Boolean = true,
    /** Show the whole frame with bars, rather than the middle of it filling the box. */
    contain: Boolean = false,
) {
    val context = LocalContext.current
    var stream by remember(videoId) { mutableStateOf<YouTubeVideo?>(null) }
    LaunchedEffect(videoId, active) {
        if (videoId == null || !active) return@LaunchedEffect
        val ceiling = if (metered(context)) METERED_HEIGHT else FREE_HEIGHT
        stream = cachedStream(videoId, ceiling)
            ?: withContext(Dispatchers.IO) {
                runCatching { YouTubeMusic.videoStream(videoId, ceiling) }.getOrNull()
                    ?.also { rememberStream(videoId, ceiling, it) }
            }
    }

    val player = remember {
        ExoPlayer.Builder(context)
            .setLoadControl(
                DefaultLoadControl.Builder()
                    .setBufferDurationsMs(MIN_BUFFER_MS, MAX_BUFFER_MS, START_MS, RESTART_MS)
                    .setPrioritizeTimeOverSizeThresholds(true)
                    .build(),
            )
            .build()
            .apply {
                volume = 0f
                trackSelectionParameters = trackSelectionParameters.buildUpon()
                    .setTrackTypeDisabled(C.TRACK_TYPE_AUDIO, true).build()
            }
    }
    var framed by remember { mutableStateOf(false) }
    val shown by animateFloatAsState(if (framed && active) 1f else 0f, tween(320), label = "MusicVideoFade")

    // The address only answers the client that obtained it, exactly as the audio stream does.
    LaunchedEffect(stream, active) {
        val video = stream
        if (video == null) {
            framed = false
            player.pause()
            return@LaunchedEffect
        }
        val source = OkHttpDataSource.Factory(YouTubeMusic.http).setUserAgent(video.userAgent)
        player.setMediaSource(ProgressiveMediaSource.Factory(source).createMediaSource(MediaItem.fromUri(video.url)))
        // Start the picture where the song already is. Prepared at zero, the first frames decoded
        // are the video's own opening, and the listener sees them before the first sync tick lands.
        player.seekTo(clock.position().coerceAtLeast(0L))
        player.prepare()
        framed = false
        player.playWhenReady = active && clock.playing()
    }

    LifecycleEventEffect(Lifecycle.Event.ON_STOP) { player.pause() }
    LifecycleEventEffect(Lifecycle.Event.ON_START) { if (active && clock.playing()) player.play() }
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
    LaunchedEffect(player, active) {
        if (!active) {
            // The surface is still mounted but nothing is looking at it: stop decoding rather than
            // spend the picture's battery behind an opaque sheet.
            player.pause()
            return@LaunchedEffect
        }
        var lastSeekAt = 0L
        var applied = 1f
        var drift = 0L
        var lastMusic = clock.position()
        var lastWall = SystemClock.elapsedRealtime()
        while (isActive) {
            // A picture that is badly wrong is worth looking at more often than one that is only
            // sliding; a settled one costs four frames a second.
            delay(if (abs(drift) > CATCH_UP_MS) CATCH_UP_EVERY_MS else SYNC_EVERY_MS)
            val music = clock.position()
            val wall = SystemClock.elapsedRealtime()
            // The song moved further than the clock did: the listener scrubbed, skipped, or a new
            // track arrived. The picture follows at once, whatever the cooldown says.
            val jumped = abs((music - lastMusic) - (wall - lastWall)) > JUMP_MS
            lastMusic = music
            lastWall = wall
            if (music < 0 || !clock.playing()) {
                if (player.isPlaying) player.pause()
                continue
            }
            if (!player.isPlaying && player.playbackState != Player.STATE_ENDED) player.playWhenReady = true
            drift = player.currentPosition - music
            // A seek costs the picture a stall, so the frame rate closes anything it can reach and
            // only a drift it would take seconds to unwind, or a jump, is worth one.
            if (jumped || abs(drift) > SEEK_DRIFT_MS) {
                val now = SystemClock.elapsedRealtime()
                if (jumped || now - lastSeekAt > SEEK_COOLDOWN_MS) {
                    lastSeekAt = now
                    player.seekTo(music)
                    drift = 0L
                }
            } else {
                val nudge = if (abs(drift) > IGNORE_DRIFT_MS) (-drift / 1000f).coerceIn(-0.15f, 0.15f) else 0f
                val wanted = clock.speed() * (1f + nudge)
                if (abs(wanted - applied) > 0.005f) {
                    applied = wanted
                    player.playbackParameters = PlaybackParameters(wanted)
                }
            }
        }
    }

    var frame by remember { mutableStateOf(player.videoSizeOf()) }
    var texture by remember { mutableStateOf<TextureView?>(null) }
    val fit: (TextureView) -> Unit = remember(contain) {
        { view -> if (contain) view.letterboxTo(frame) else view.cropTo(frame) }
    }
    LaunchedEffect(contain, frame, texture) { texture?.let(fit) }

    AndroidView(
        factory = { viewContext ->
            TextureView(viewContext).also { view ->
                player.setVideoTextureView(view)
                texture = view
                view.addOnLayoutChangeListener { _, _, _, _, _, _, _, _, _ -> fit(view) }
                player.addListener(object : Player.Listener {
                    override fun onVideoSizeChanged(videoSize: VideoSize) {
                        frame = videoSize
                        fit(view)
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
private const val CATCH_UP_MS = 250L
private const val CATCH_UP_EVERY_MS = 60L
private const val SEEK_DRIFT_MS = 700L
private const val IGNORE_DRIFT_MS = 25L
private const val SEEK_COOLDOWN_MS = 2_000L

/** Less than this, and the song's own clock is what moved, not the listener. */
private const val JUMP_MS = 400L

/** Half a minute of picture held in hand, and two seconds to start moving again after a stall. */
private const val MIN_BUFFER_MS = 20_000
private const val MAX_BUFFER_MS = 50_000
private const val START_MS = 1_500
private const val RESTART_MS = 2_000

/**
 * The addresses already looked up, keyed by the video and the ceiling it was asked under.
 *
 * Small and oldest-first out: a queue is walked once, and an address is only good for the client
 * that got it, so nothing here is worth keeping past the session.
 */
private const val STREAM_CACHE_SIZE = 12
private val streamCache = object : LinkedHashMap<String, YouTubeVideo>(16, 0.75f, true) {
    override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, YouTubeVideo>) = size > STREAM_CACHE_SIZE
}

private fun cachedStream(videoId: String, ceiling: Int): YouTubeVideo? =
    synchronized(streamCache) { streamCache["$videoId@$ceiling"] }

private fun rememberStream(videoId: String, ceiling: Int, video: YouTubeVideo) {
    synchronized(streamCache) { streamCache["$videoId@$ceiling"] = video }
}

/** A phone plan that counts what it carries: the picture is kept small. */
private fun metered(context: Context): Boolean {
    val manager = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager ?: return true
    val capabilities = manager.getNetworkCapabilities(manager.activeNetwork) ?: return true
    return !capabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_NOT_METERED)
}
