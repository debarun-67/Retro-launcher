package com.retro.launcher.data

import android.app.PendingIntent
import android.content.ComponentName
import android.content.Context
import android.graphics.Bitmap
import android.media.MediaMetadata
import android.media.session.MediaController
import android.media.session.MediaSession
import android.media.session.MediaSessionManager
import android.media.session.PlaybackState
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import com.retro.launcher.ui.pager.PagerListener

/**
 * Observes active media sessions (music/video) ONLY while Home is visible.
 * Uses PagerListener's NotificationListener component; degrades silently if access is not granted.
 */
class MediaState(private val context: Context) {

    var active: Boolean = false
        private set
    var playing: Boolean = false
        private set
    var controllable: Boolean = false
        private set
    var title: String = ""
        private set
    var artist: String = ""
        private set
    var album: String = ""
        private set
    var sourceLabel: String = ""
        private set
    var durationMs: Long = 0L
        private set
    var artBitmap: Bitmap? = null
        private set

    private val sessionManager = context.getSystemService(MediaSessionManager::class.java)
    private val listenerComponent = ComponentName(context, PagerListener::class.java)
    private val mainHandler = Handler(Looper.getMainLooper())
    private val retainedTokens = HashSet<MediaSession.Token>()

    private var activeController: MediaController? = null
    private var lastPlaybackState: PlaybackState? = null
    private var started = false
    private var onChanged: (() -> Unit)? = null

    private val sessionsListener = MediaSessionManager.OnActiveSessionsChangedListener { controllers ->
        bindBestController(controllers)
    }

    private val controllerCallback = object : MediaController.Callback() {
        override fun onPlaybackStateChanged(state: PlaybackState?) {
            syncFromController(activeController)
        }

        override fun onMetadataChanged(metadata: MediaMetadata?) {
            syncFromController(activeController)
        }

        override fun onSessionDestroyed() {
            refreshSessions()
        }
    }

    fun start(listener: () -> Unit) {
        onChanged = listener
        if (started) {
            refreshSessions()
            return
        }
        val sm = sessionManager ?: return
        try {
            sm.addOnActiveSessionsChangedListener(sessionsListener, listenerComponent, mainHandler)
            started = true
            bindBestController(sm.getActiveSessions(listenerComponent))
        } catch (_: SecurityException) {
            retainedTokens.clear()
            clearState()
        } catch (_: Exception) {
            retainedTokens.clear()
            clearState()
        }
    }

    fun stop() {
        onChanged = null
        detachController()
        if (started) {
            try {
                sessionManager?.removeOnActiveSessionsChangedListener(sessionsListener)
            } catch (_: Exception) {
            }
            started = false
        }
    }

    fun refreshSessions() {
        val sm = sessionManager ?: return
        try {
            bindBestController(sm.getActiveSessions(listenerComponent))
        } catch (_: SecurityException) {
            clearState()
        }
    }

    fun currentPositionMs(): Long {
        val st = lastPlaybackState ?: return 0L
        val pos = st.position.coerceAtLeast(0L)
        if (!playing) return pos
        val updatedAt = st.lastPositionUpdateTime
        if (updatedAt <= 0L) return pos
        val elapsed = (SystemClock.elapsedRealtime() - updatedAt).coerceAtLeast(0L)
        val rate = if (st.playbackSpeed > 0f) st.playbackSpeed else 1f
        val est = pos + (elapsed * rate).toLong()
        return if (durationMs > 0L) est.coerceIn(0L, durationMs) else est
    }

    fun seekTo(posMs: Long) {
        try {
            activeController?.transportControls?.seekTo(posMs.coerceAtLeast(0L))
        } catch (_: Exception) {
        }
    }

    fun skipPrevious() {
        try {
            activeController?.transportControls?.skipToPrevious()
        } catch (_: Exception) {
        }
    }

    fun togglePlayPause() {
        val ctrl = activeController ?: return
        try {
            if (playing) {
                ctrl.transportControls.pause()
            } else {
                ctrl.transportControls.play()
            }
        } catch (_: Exception) {
        }
    }

    fun skipNext() {
        try {
            activeController?.transportControls?.skipToNext()
        } catch (_: Exception) {
        }
    }

    fun openPlayer() {
        val ctrl = activeController ?: return
        try {
            ctrl.sessionActivity?.send()
            return
        } catch (_: PendingIntent.CanceledException) {
        } catch (_: Exception) {
        }
        try {
            val launch = context.packageManager.getLaunchIntentForPackage(ctrl.packageName)
            if (launch != null) {
                context.startActivity(launch)
            }
        } catch (_: Exception) {
        }
    }

    private fun bindBestController(controllers: List<MediaController>?) {
        if (controllers.isNullOrEmpty()) {
            retainedTokens.clear()
            detachController()
            clearState()
            return
        }
        val alive = HashSet<MediaSession.Token>(controllers.size)
        for (c in controllers) alive.add(c.sessionToken)
        retainedTokens.retainAll(alive)

        val best = controllers.firstOrNull { MediaSessionRules.isPlayingState(it.playbackState?.state) && hasTrackTitle(it) }
            ?: controllers.firstOrNull {
                (MediaSessionRules.isRetainedState(it.playbackState?.state) || it.sessionToken in retainedTokens) &&
                    hasTrackTitle(it)
            }
            ?: controllers.firstOrNull { MediaSessionRules.isPlayingState(it.playbackState?.state) }
            ?: controllers.firstOrNull { MediaSessionRules.isRetainedState(it.playbackState?.state) }
            ?: controllers.firstOrNull()

        if (best?.sessionToken != activeController?.sessionToken) {
            detachController()
            activeController = best
            best?.registerCallback(controllerCallback, mainHandler)
        }
        syncFromController(best)
    }

    private fun hasTrackTitle(ctrl: MediaController): Boolean {
        val meta = ctrl.metadata ?: return false
        val t = meta.getString(MediaMetadata.METADATA_KEY_TITLE)
            ?: meta.getString(MediaMetadata.METADATA_KEY_DISPLAY_TITLE)
        return !t.isNullOrBlank()
    }

    private fun detachController() {
        activeController?.let {
            try {
                it.unregisterCallback(controllerCallback)
            } catch (_: Exception) {
            }
        }
        activeController = null
    }

    private fun syncFromController(ctrl: MediaController?) {
        if (ctrl == null) {
            clearState()
            return
        }
        val pb = ctrl.playbackState
        lastPlaybackState = pb
        val state = pb?.state ?: PlaybackState.STATE_NONE
        val isPlay = MediaSessionRules.isPlayingState(state)
        val meta = ctrl.metadata
        val track = (meta?.getString(MediaMetadata.METADATA_KEY_TITLE)
            ?: meta?.getString(MediaMetadata.METADATA_KEY_DISPLAY_TITLE))
            ?.trim()
            .orEmpty()
        val nextArtist = (meta?.getString(MediaMetadata.METADATA_KEY_ARTIST)
            ?: meta?.getString(MediaMetadata.METADATA_KEY_ALBUM_ARTIST)
            ?: meta?.getString(MediaMetadata.METADATA_KEY_DISPLAY_SUBTITLE))
            ?.trim()
            .orEmpty()
        val nextAlbum = meta?.getString(MediaMetadata.METADATA_KEY_ALBUM)?.trim().orEmpty()
        val nextDur = (meta?.getLong(MediaMetadata.METADATA_KEY_DURATION) ?: 0L).coerceAtLeast(0L)
        val nextArt = meta?.getBitmap(MediaMetadata.METADATA_KEY_ALBUM_ART)
            ?: meta?.getBitmap(MediaMetadata.METADATA_KEY_ART)
            ?: meta?.getBitmap(MediaMetadata.METADATA_KEY_DISPLAY_ICON)
            ?: meta?.description?.iconBitmap
        val nextSource = resolveSourceLabel(ctrl.packageName)

        if (MediaSessionRules.isRetainedState(state) && track.isNotEmpty()) {
            retainedTokens.add(ctrl.sessionToken)
        }
        val seenInMemory = ctrl.sessionToken in retainedTokens

        // Stay visible (shown as paused when !playing) while the session stays in memory.
        val nextActive = MediaSessionRules.shouldShowSession(state, track, seenInMemory)
        val nextControllable = nextActive
        if (active != nextActive ||
            playing != isPlay ||
            controllable != nextControllable ||
            title != track ||
            artist != nextArtist ||
            album != nextAlbum ||
            durationMs != nextDur ||
            artBitmap !== nextArt
        ) {
            active = nextActive
            playing = isPlay
            controllable = nextControllable
            title = track
            artist = nextArtist
            album = nextAlbum
            durationMs = nextDur
            artBitmap = nextArt
            sourceLabel = nextSource
            onChanged?.invoke()
        }
    }

    private fun resolveSourceLabel(pkg: String): String = try {
        val ai = context.packageManager.getApplicationInfo(pkg, 0)
        context.packageManager.getApplicationLabel(ai).toString().trim().ifEmpty { pkg }
    } catch (_: Exception) {
        pkg.substringAfterLast('.')
    }

    private fun clearState() {
        lastPlaybackState = null
        if (active || playing || controllable || title.isNotEmpty()) {
            active = false
            playing = false
            controllable = false
            title = ""
            artist = ""
            album = ""
            durationMs = 0L
            artBitmap = null
            sourceLabel = ""
            onChanged?.invoke()
        }
    }

}

/**
 * Pure state rules for when a MediaSession should remain visible in the Dynamic Island.
 * Keeps paused and stopped sessions visible as Paused while they remain registered in memory,
 * hiding only once metadata is cleared or the session leaves memory (removed / destroyed).
 */
object MediaSessionRules {
    fun isPlayingState(state: Int?): Boolean =
        state == PlaybackState.STATE_PLAYING || state == PlaybackState.STATE_BUFFERING

    fun isRetainedState(state: Int?): Boolean = when (state) {
        PlaybackState.STATE_PLAYING,
        PlaybackState.STATE_BUFFERING,
        PlaybackState.STATE_PAUSED,
        PlaybackState.STATE_STOPPED,
        PlaybackState.STATE_CONNECTING,
        PlaybackState.STATE_FAST_FORWARDING,
        PlaybackState.STATE_REWINDING,
        PlaybackState.STATE_SKIPPING_TO_PREVIOUS,
        PlaybackState.STATE_SKIPPING_TO_NEXT,
        PlaybackState.STATE_SKIPPING_TO_QUEUE_ITEM -> true
        else -> false
    }

    fun shouldShowSession(
        state: Int?,
        trackTitle: String,
        wasActiveInMemory: Boolean = false,
    ): Boolean {
        if (trackTitle.isBlank()) return false
        if (isRetainedState(state)) return true
        return wasActiveInMemory && state == PlaybackState.STATE_NONE
    }
}
