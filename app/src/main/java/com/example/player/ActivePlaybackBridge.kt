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
    var isPlaying: Boolean = false
        private set

    @Volatile
    var isLive: Boolean = false
        private set

    @Volatile
    var backgroundPlayEnabled: Boolean = true
        private set

    @Volatile
    var videoBoundsRect: Rect? = null
        private set

    private var positionProvider: (() -> Long)? = null
    private var onPauseLocal: (() -> Unit)? = null
    private var onTogglePlayPause: (() -> Unit)? = null
    private var onSecondaryAction: (() -> Unit)? = null
    private var onStopPlayback: (() -> Unit)? = null
    var onPipParamsDirty: (() -> Unit)? = null

    fun registerPlayer(
        title: String,
        subtitle: String,
        streamUrl: String = "",
        isPlaying: Boolean,
        isLive: Boolean,
        backgroundPlayEnabled: Boolean,
        positionProvider: (() -> Long)? = null,
        onPauseLocal: (() -> Unit)? = null,
        onTogglePlayPause: () -> Unit,
        onSecondaryAction: () -> Unit,
        onStopPlayback: () -> Unit
    ) {
        this.isPlayerActive = true
        this.title = title
        this.subtitle = subtitle
        this.streamUrl = streamUrl
        this.isPlaying = isPlaying
        this.isLive = isLive
        this.backgroundPlayEnabled = backgroundPlayEnabled
        this.positionProvider = positionProvider
        this.onPauseLocal = onPauseLocal
        this.onTogglePlayPause = onTogglePlayPause
        this.onSecondaryAction = onSecondaryAction
        this.onStopPlayback = onStopPlayback
        onPipParamsDirty?.invoke()
    }

    fun updateState(
        title: String = this.title,
        subtitle: String = this.subtitle,
        streamUrl: String = this.streamUrl,
        isPlaying: Boolean = this.isPlaying,
        isLive: Boolean = this.isLive,
        backgroundPlayEnabled: Boolean = this.backgroundPlayEnabled
    ) {
        this.title = title
        this.subtitle = subtitle
        this.streamUrl = streamUrl
        this.isPlaying = isPlaying
        this.isLive = isLive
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
        videoBoundsRect = null
        positionProvider = null
        onPauseLocal = null
        onTogglePlayPause = null
        onSecondaryAction = null
        onStopPlayback = null
        onPipParamsDirty?.invoke()
    }

    fun currentPositionMs(): Long = runCatching { positionProvider?.invoke() ?: 0L }.getOrDefault(0L)

    fun pauseLocalPlayback() {
        onPauseLocal?.invoke()
    }

    fun shouldAutoEnterPip(): Boolean = isPlayerActive && isPlaying

    fun shouldKeepPlayingInBackground(): Boolean =
        isPlayerActive && backgroundPlayEnabled && isPlaying

    fun triggerTogglePlayPause() {
        onTogglePlayPause?.invoke()
    }

    fun triggerSecondaryAction() {
        onSecondaryAction?.invoke()
    }

    fun triggerStopPlayback() {
        onStopPlayback?.invoke()
    }
}
