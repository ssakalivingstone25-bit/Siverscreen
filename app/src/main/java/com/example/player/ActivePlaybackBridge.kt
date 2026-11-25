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

    private var onTogglePlayPause: (() -> Unit)? = null
    private var onSecondaryAction: (() -> Unit)? = null
    private var onStopPlayback: (() -> Unit)? = null
    var onPipParamsDirty: (() -> Unit)? = null

    fun registerPlayer(
        title: String,
        subtitle: String,
        isPlaying: Boolean,
        isLive: Boolean,
        backgroundPlayEnabled: Boolean,
        onTogglePlayPause: () -> Unit,
        onSecondaryAction: () -> Unit,
        onStopPlayback: () -> Unit
    ) {
        this.isPlayerActive = true
        this.title = title
        this.subtitle = subtitle
        this.isPlaying = isPlaying
        this.isLive = isLive
        this.backgroundPlayEnabled = backgroundPlayEnabled
        this.onTogglePlayPause = onTogglePlayPause
        this.onSecondaryAction = onSecondaryAction
        this.onStopPlayback = onStopPlayback
        onPipParamsDirty?.invoke()
    }

    fun updateState(
        title: String = this.title,
        subtitle: String = this.subtitle,
        isPlaying: Boolean = this.isPlaying,
        isLive: Boolean = this.isLive,
        backgroundPlayEnabled: Boolean = this.backgroundPlayEnabled
    ) {
        this.title = title
        this.subtitle = subtitle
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
        videoBoundsRect = null
        onTogglePlayPause = null
        onSecondaryAction = null
        onStopPlayback = null
        onPipParamsDirty?.invoke()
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
