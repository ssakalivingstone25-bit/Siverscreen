package com.example.player

import android.graphics.Rect

object ActivePlaybackBridge {
    const val ACTION_PIP_TOGGLE_PLAY = "com.example.silverscreen.ACTION_PIP_TOGGLE_PLAY"
    const val ACTION_PIP_SECONDARY = "com.example.silverscreen.ACTION_PIP_SECONDARY"

    @Volatile
    var isPlayerActive: Boolean = false
        private set

    @Volatile
    var title: String = ""
        private set

    @Volatile
    var subtitle: String = ""
        private set

    @Volatile
    var streamUrl: String = ""
        private set

    @Volatile
    var artworkUri: String = ""
        private set

    @Volatile
    var isPlaying: Boolean = false
        private set

    @Volatile
    var isLive: Boolean = false
        private set

    @Volatile
    var isAudioPlayer: Boolean = false
        private set

    @Volatile
    var backgroundPlayEnabled: Boolean = true
        private set

    @Volatile
    var videoBoundsRect: Rect? = null
        private set

    private var positionProvider: (() -> Long)? = null
    private var durationProvider: (() -> Long)? = null
    private var playbackSpeedProvider: (() -> Float)? = null
    private var onPauseLocal: (() -> Unit)? = null
    private var onTogglePlayPause: (() -> Unit)? = null
    private var onSkipPrevious: (() -> Unit)? = null
    private var onSkipNext: (() -> Unit)? = null
    private var onSeekTo: ((Long) -> Unit)? = null
    private var onSecondaryAction: (() -> Unit)? = null
    private var onStopPlayback: (() -> Unit)? = null
    var onPipParamsDirty: (() -> Unit)? = null

    fun registerPlayer(
        title: String,
        subtitle: String,
        streamUrl: String = "",
        artworkUri: String = "",
        isPlaying: Boolean,
        isLive: Boolean,
        isAudioPlayer: Boolean = false,
        backgroundPlayEnabled: Boolean,
        positionProvider: (() -> Long)? = null,
        durationProvider: (() -> Long)? = null,
        playbackSpeedProvider: (() -> Float)? = null,
        onPauseLocal: (() -> Unit)? = null,
        onTogglePlayPause: () -> Unit,
        onSkipPrevious: (() -> Unit)? = null,
        onSkipNext: (() -> Unit)? = null,
        onSeekTo: ((Long) -> Unit)? = null,
        onSecondaryAction: () -> Unit,
        onStopPlayback: () -> Unit
    ) {
        this.isPlayerActive = true
        this.title = title
        this.subtitle = subtitle
        this.streamUrl = streamUrl
        this.artworkUri = artworkUri
        this.isPlaying = isPlaying
        this.isLive = isLive
        this.isAudioPlayer = isAudioPlayer
        this.backgroundPlayEnabled = backgroundPlayEnabled
        this.positionProvider = positionProvider
        this.durationProvider = durationProvider
        this.playbackSpeedProvider = playbackSpeedProvider
        this.onPauseLocal = onPauseLocal
        this.onTogglePlayPause = onTogglePlayPause
        this.onSkipPrevious = onSkipPrevious
        this.onSkipNext = onSkipNext
        this.onSeekTo = onSeekTo
        this.onSecondaryAction = onSecondaryAction
        this.onStopPlayback = onStopPlayback
        onPipParamsDirty?.invoke()
    }

    fun updateState(
        title: String = this.title,
        subtitle: String = this.subtitle,
        streamUrl: String = this.streamUrl,
        artworkUri: String = this.artworkUri,
        isPlaying: Boolean = this.isPlaying,
        isLive: Boolean = this.isLive,
        isAudioPlayer: Boolean = this.isAudioPlayer,
        backgroundPlayEnabled: Boolean = this.backgroundPlayEnabled
    ) {
        this.title = title
        this.subtitle = subtitle
        this.streamUrl = streamUrl
        this.artworkUri = artworkUri
        this.isPlaying = isPlaying
        this.isLive = isLive
        this.isAudioPlayer = isAudioPlayer
        this.backgroundPlayEnabled = backgroundPlayEnabled
        onPipParamsDirty?.invoke()
    }

    fun updateBounds(rect: Rect?) {
        this.videoBoundsRect = rect
        onPipParamsDirty?.invoke()
    }

    fun unregisterPlayer() {
        isPlayerActive = false
        isPlaying = false
        streamUrl = ""
        artworkUri = ""
        isAudioPlayer = false
        videoBoundsRect = null
        positionProvider = null
        durationProvider = null
        playbackSpeedProvider = null
        onPauseLocal = null
        onTogglePlayPause = null
        onSkipPrevious = null
        onSkipNext = null
        onSeekTo = null
        onSecondaryAction = null
        onStopPlayback = null
        onPipParamsDirty?.invoke()
    }

    fun currentPositionMs(): Long = runCatching { positionProvider?.invoke() ?: 0L }.getOrDefault(0L)

    fun currentDurationMs(): Long = runCatching { durationProvider?.invoke() ?: 0L }.getOrDefault(0L)

    fun currentPlaybackSpeed(): Float = runCatching { playbackSpeedProvider?.invoke() ?: 1.0f }.getOrDefault(1.0f)

    fun hasSkipControls(): Boolean = onSkipPrevious != null || onSkipNext != null

    fun canSeek(): Boolean = !isLive && onSeekTo != null

    fun pauseLocalPlayback() {
        onPauseLocal?.invoke()
    }

    fun shouldAutoEnterPip(): Boolean = isPlayerActive && isPlaying && !isAudioPlayer

    fun shouldKeepPlayingInBackground(): Boolean =
        isPlayerActive && backgroundPlayEnabled && isPlaying

    fun triggerTogglePlayPause() {
        onTogglePlayPause?.invoke()
    }

    fun triggerSkipPrevious() {
        onSkipPrevious?.invoke()
    }

    fun triggerSkipNext() {
        onSkipNext?.invoke()
    }

    fun triggerSeekTo(positionMs: Long) {
        onSeekTo?.invoke(positionMs.coerceAtLeast(0L))
    }

    fun triggerSecondaryAction() {
        onSecondaryAction?.invoke()
    }

    fun triggerStopPlayback() {
        onStopPlayback?.invoke()
    }
}
