package com.example.ui.screens

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import com.example.model.FootballMatch
import com.example.model.LiveMatchChannel
import com.example.model.LiveNewsBroadcast
import com.example.model.PlayerMode
import com.example.model.PublishedMovie

@Composable
fun MoviePlayerScreen(
    mode: PlayerMode = PlayerMode.CINEMA,
    title: String,
    subtitle: String,
    streamUrl: String,
    overview: String = "",
    competition: String = "",
    qualityLabel: String = "HD Live",
    channelId: String = "",
    startPositionMs: Long = 0L,
    nextEpisode: PublishedMovie? = null,
    onSaveWatchProgress: (positionMs: Long, durationMs: Long) -> Unit = { _, _ -> },
    onPlayNextEpisode: (PublishedMovie) -> Unit = {},
    liveChannels: List<LiveMatchChannel> = emptyList(),
    liveMatches: List<FootballMatch> = emptyList(),
    liveNewsBroadcasts: List<LiveNewsBroadcast> = emptyList(),
    onBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    when (mode) {
        PlayerMode.LIVE_FOOTBALL -> {
            LiveFootballPlayerContainer(
                initialTitle = title,
                initialCompetition = competition.ifBlank { subtitle },
                initialQualityLabel = qualityLabel,
                initialStreamUrl = streamUrl,
                initialChannelId = channelId,
                liveChannels = liveChannels,
                liveMatches = liveMatches,
                onBack = onBack,
                modifier = modifier
            )
        }
        PlayerMode.LIVE_NEWS -> {
            LiveNewsPlayerContainer(
                initialTitle = title,
                initialCategory = competition.ifBlank { subtitle },
                initialQualityLabel = qualityLabel,
                initialStreamUrl = streamUrl,
                initialBroadcastId = channelId,
                liveBroadcasts = liveNewsBroadcasts,
                onBack = onBack,
                modifier = modifier
            )
        }
        PlayerMode.CINEMA,
        PlayerMode.ORIGINAL -> {
            CinemaPlayerContainer(
                mode = mode,
                title = title,
                subtitle = subtitle,
                streamUrl = streamUrl,
                overview = overview,
                startPositionMs = startPositionMs,
                nextEpisode = nextEpisode,
                onSaveWatchProgress = onSaveWatchProgress,
                onPlayNextEpisode = onPlayNextEpisode,
                onBack = onBack,
                modifier = modifier
            )
        }
    }
}
