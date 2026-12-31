package io.github.gobinathm.portalistv.player.vlc

import android.content.Context
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.view.View
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.net.toUri
import io.github.gobinathm.portalistv.core.player.AspectMode
import io.github.gobinathm.portalistv.core.player.Deinterlace
import io.github.gobinathm.portalistv.core.player.HardwareDecoding
import io.github.gobinathm.portalistv.core.player.MediaSource
import io.github.gobinathm.portalistv.core.player.PlaybackState
import io.github.gobinathm.portalistv.core.player.PlaybackState.Status
import io.github.gobinathm.portalistv.core.player.Player
import io.github.gobinathm.portalistv.core.player.PlayerError
import io.github.gobinathm.portalistv.core.player.PlayerSettings
import io.github.gobinathm.portalistv.core.player.Track
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import org.videolan.libvlc.LibVLC
import org.videolan.libvlc.Media
import org.videolan.libvlc.MediaPlayer
import org.videolan.libvlc.util.VLCVideoLayout
import java.io.File
import java.util.concurrent.Executors
import org.videolan.R as VlcR

/**
 * [Player] on libVLC. Create and use it on the main thread; libVLC delivers events there too.
 * Calls that can block on the network (changing media, stopping, seeking) run in order on a
 * private thread, so a stalled stream never freezes the UI.
 */
@Suppress("TooManyFunctions") // Most are the Player interface.
internal class VlcPlayer(
    context: Context,
    private val settings: PlayerSettings,
    verboseLogging: Boolean,
) : Player {
    // LibVLC appends its own defaults to the list it is given, so it must be mutable.
    private val libVlc = LibVLC(
        context.applicationContext,
        ArrayList(vlcOptions(settings, verboseLogging, textSubtitles = VlcFonts.prepare(context))),
    )
    private val mediaPlayer = MediaPlayer(libVlc)
    private var videoLayout: VLCVideoLayout? = null
    private val control = Executors.newSingleThreadExecutor { Thread(it, "Portalis-VLC") }

    /** Where recordings opened partway put their shortened segment list. */
    private val playlistFile = File(context.cacheDir, "recording.m3u8")
    private val main = Handler(Looper.getMainLooper())

    private var source: MediaSource? = null

    /** The open recording's segments, loaded at the first skip; used on [control] only. */
    private var recording: Lazy<Recording?>? = null

    /** Counts openings, so that of several quick skips only the last is carried out. */
    @Volatile private var opening = 0

    /** A recording is about to be opened again; until it is, events are about the stream being left. */
    private var skipping = false

    /** Where in a recording the open part of it starts, or null when all of it is open. */
    private var partStartMs: Long? = null

    private val _state = MutableStateFlow(PlaybackState(aspect = settings.defaultAspect))
    override val state: StateFlow<PlaybackState> = _state.asStateFlow()

    init {
        mediaPlayer.setEventListener { if (!skipping) onEvent(it) }
    }

    @Composable
    override fun VideoSurface(modifier: Modifier) {
        AndroidView(
            factory = { context ->
                VLCVideoLayout(context).also {
                    videoLayout = it
                    attach(it)
                }
            },
            modifier = modifier,
            onRelease = {
                videoLayout = null
                mediaPlayer.detachViews()
            },
        )
    }

    private fun attach(layout: VLCVideoLayout) {
        mediaPlayer.attachViews(layout, null, ENABLE_SUBTITLES, USE_TEXTURE_VIEW)
        applyAspect()
    }

    /**
     * libVLC lets go of the view when Android takes its surface away, as it does when the app is left,
     * and doesn't take it back by itself: what plays next would have sound but no picture.
     */
    private fun reattachIfLost() {
        val layout = videoLayout ?: return
        if (mediaPlayer.vlcVout.areViewsAttached()) return
        mediaPlayer.detachViews()
        attach(layout)
    }

    override fun play(media: MediaSource) {
        reattachIfLost()
        _state.value = PlaybackState(status = Status.OPENING, aspect = _state.value.aspect)
        source = media
        partStartMs = null
        skipping = false
        val id = ++opening
        control.execute { recording = lazy { Recording.load(media.url, media.userAgent) } }
        // Recordings ignore libVLC's start time, so they are opened partway instead.
        if (media.isRecording && media.startMs > 0) {
            openAt(media, media.startMs, id)
        } else {
            control.execute { start(media, media.url.toUri()) }
        }
    }

    /** Opens a recording at [positionMs] and plays it; see [Recording]. One libVLC can seek in is left to it. */
    private fun openAt(media: MediaSource, positionMs: Long, id: Int) {
        skipping = true
        control.execute {
            if (id != opening) return@execute
            val (startMs, text) = recording?.value?.from(positionMs) ?: (0L to null)
            val saved = text != null && runCatching { playlistFile.writeText(text) }.isSuccess
            when {
                saved -> start(media, playlistFile.toUri(), startMs = 0) { onOpened(id, startMs) }
                positionMs == media.startMs -> start(media, media.url.toUri()) { onOpened(id, null) }
                else -> {
                    main.post { if (id == opening) skipping = false }
                    mediaPlayer.setTime(positionMs, FAST_SEEK)
                    mediaPlayer.play() // In case it was paused.
                }
            }
        }
    }

    private fun onOpened(id: Int, startMs: Long?) {
        if (id != opening) return
        partStartMs = startMs
        skipping = false
    }

    /**
     * Runs on [control]. [onReplaced] runs on the main thread between the last event of the previous
     * stream and the first of this one.
     */
    private fun start(media: MediaSource, uri: Uri, startMs: Long = media.startMs, onReplaced: () -> Unit = {}) {
        val vlcMedia = Media(libVlc, uri).apply {
            setHWDecoderEnabled(
                settings.hardwareDecoding != HardwareDecoding.OFF,
                settings.hardwareDecoding == HardwareDecoding.ON,
            )
            addOption(":network-caching=${settings.networkCachingMs}")
            media.userAgent?.let { addOption(":http-user-agent=${httpSafeAgent(it)}") }
            // Starting at the position avoids playing the opening seconds before a seek.
            if (startMs > 0) addOption(":start-time=${startMs / MILLIS_PER_SECOND}")
        }
        // Waits for the previous stream's input thread to close.
        mediaPlayer.media = vlcMedia
        // The player holds its own reference.
        vlcMedia.release()
        main.post(onReplaced)
        mediaPlayer.play()
    }

    override fun pause() = control.execute { mediaPlayer.pause() }

    override fun resume() = control.execute { mediaPlayer.play() }

    override fun seekTo(positionMs: Long) {
        val now = _state.value
        if (!now.seekable) return
        val target = positionMs.coerceAtLeast(0)
        val recorded = source?.takeIf { it.isRecording }
        if (recorded == null) {
            control.execute { mediaPlayer.setTime(target, FAST_SEEK) }
            return
        }
        _state.value = now.copy(positionMs = target, status = Status.BUFFERING)
        openAt(recorded, target, ++opening)
    }

    override fun stop() = control.execute { mediaPlayer.stop() }

    override fun selectAudioTrack(id: Int) = control.execute {
        mediaPlayer.setAudioTrack(id)
        refreshTracks()
    }

    override fun selectSubtitleTrack(id: Int?) = control.execute {
        mediaPlayer.setSpuTrack(id ?: DISABLED_TRACK)
        refreshTracks()
    }

    override fun setAspect(mode: AspectMode) {
        _state.update { it.copy(aspect = mode) }
        applyAspect()
    }

    /**
     * libVLC drops the scale unless a view is attached, starts every view at best fit, and can work
     * out Fill and Stretch only once it knows the picture's size. So this runs again for each new
     * view and each new picture, not just when the choice changes.
     *
     * The fixed zooms enlarge only the video's view, so subtitles stay whole and on screen.
     */
    private fun applyAspect() {
        val mode = _state.value.aspect
        mediaPlayer.setVideoScale(mode.toScale())
        videoLayout?.findViewById<View>(VlcR.id.surface_video)?.apply {
            scaleX = mode.zoom
            scaleY = mode.zoom
        }
    }

    override fun release() {
        mediaPlayer.setEventListener(null)
        control.execute {
            mediaPlayer.stop()
            mediaPlayer.release()
            libVlc.release()
            playlistFile.delete() // Its addresses can hold access tokens.
        }
        control.shutdown()
    }

    private fun onEvent(event: MediaPlayer.Event) {
        when (event.type) {
            MediaPlayer.Event.Opening -> onOpening()
            MediaPlayer.Event.Buffering -> onBuffering(event.buffering)
            MediaPlayer.Event.Playing -> setStatus(Status.PLAYING)
            MediaPlayer.Event.Paused -> setStatus(Status.PAUSED)
            MediaPlayer.Event.Stopped -> onStopped()
            MediaPlayer.Event.EndReached -> setStatus(Status.ENDED)
            MediaPlayer.Event.EncounteredError ->
                _state.update { it.copy(status = Status.ERROR, error = PlayerError.STREAM_FAILED) }
            MediaPlayer.Event.TimeChanged -> _state.update { it.copy(positionMs = inRecording(event.timeChanged)) }
            MediaPlayer.Event.LengthChanged -> _state.update { it.copy(durationMs = inRecording(event.lengthChanged)) }
            MediaPlayer.Event.SeekableChanged -> onSeekable(event.seekable)
            MediaPlayer.Event.Vout -> applyAspect()
            MediaPlayer.Event.ESAdded, MediaPlayer.Event.ESDeleted, MediaPlayer.Event.ESSelected -> refreshTracks()
            else -> Unit
        }
    }

    /** libVLC counts from the start of the part that is open. */
    private fun inRecording(millis: Long) = millis + (partStartMs ?: 0)

    /** A recording opened partway reports for a moment that it can't seek; skipping works all the same. */
    private fun onSeekable(seekable: Boolean) = _state.update { it.copy(seekable = seekable || partStartMs != null) }

    /** A skip in a recording opens it again, which should look like any other skip. */
    private fun onOpening() = setStatus(if (partStartMs == null) Status.OPENING else Status.BUFFERING)

    /** A failed stream stops too; its error stays on screen. */
    private fun onStopped() {
        if (_state.value.status != Status.ERROR) setStatus(Status.IDLE)
    }

    private fun onBuffering(percent: Float) {
        _state.update {
            it.copy(bufferingPercent = percent.toInt(), status = it.status.afterBuffering(percent))
        }
    }

    private fun setStatus(status: Status) = _state.update { it.copy(status = status) }

    private fun refreshTracks() {
        // libVLC lists a "Disable" entry with id -1; the UI offers its own "off" choice.
        val audio = mediaPlayer.audioTracks.orEmpty().filter { it.id != DISABLED_TRACK }.map { Track(it.id, it.name) }
        val subtitles = mediaPlayer.spuTracks.orEmpty().filter { it.id != DISABLED_TRACK }.map { Track(it.id, it.name) }
        _state.update {
            it.copy(
                audioTracks = audio,
                selectedAudioTrack = mediaPlayer.audioTrack.takeIf { id -> id != DISABLED_TRACK },
                subtitleTracks = subtitles,
                selectedSubtitleTrack = mediaPlayer.spuTrack.takeIf { id -> id != DISABLED_TRACK },
            )
        }
    }

    private companion object {
        const val ENABLE_SUBTITLES = true
        const val USE_TEXTURE_VIEW = false
        const val FAST_SEEK = true
        const val DISABLED_TRACK = -1
        const val MILLIS_PER_SECOND = 1000L

        /** A past programme as an HLS list of segments; live channels can be HLS too, but aren't skipped in. */
        val MediaSource.isRecording: Boolean get() = !isLive && ".m3u8" in url

        fun vlcOptions(settings: PlayerSettings, verbose: Boolean, textSubtitles: Boolean): List<String> = buildList {
            // libVLC logs to logcat directly, bypassing the redacting logger, and its errors contain
            // stream URLs. Only debug builds get its messages.
            add(if (verbose) "-vv" else "--quiet")
            add("--http-reconnect")
            // Without the small font set (see VlcFonts), FreeType would index every system font and stall
            // the video thread. Bitmap subtitles (DVB, teletext) render either way.
            if (!textSubtitles) add("--text-renderer=none")
            add(if (settings.audioTimeStretch) "--audio-time-stretch" else "--no-audio-time-stretch")
            when (settings.deinterlace) {
                Deinterlace.AUTO -> add("--deinterlace=-1")
                Deinterlace.ON -> add("--deinterlace=1")
                Deinterlace.OFF -> add("--deinterlace=0")
            }
            add("--deinterlace-mode=yadif")
            settings.preferredAudioLanguage?.let { add("--audio-language=$it") }
            settings.preferredSubtitleLanguage?.let { add("--sub-language=$it") }
        }

        fun AspectMode.toScale(): MediaPlayer.ScaleType = when (this) {
            AspectMode.BEST_FIT, AspectMode.ZOOM_115, AspectMode.ZOOM_133 -> MediaPlayer.ScaleType.SURFACE_BEST_FIT
            AspectMode.FILL -> MediaPlayer.ScaleType.SURFACE_FIT_SCREEN
            AspectMode.STRETCH -> MediaPlayer.ScaleType.SURFACE_FILL
            AspectMode.RATIO_16_9 -> MediaPlayer.ScaleType.SURFACE_16_9
            AspectMode.RATIO_4_3 -> MediaPlayer.ScaleType.SURFACE_4_3
            AspectMode.ORIGINAL -> MediaPlayer.ScaleType.SURFACE_ORIGINAL
        }
    }
}
