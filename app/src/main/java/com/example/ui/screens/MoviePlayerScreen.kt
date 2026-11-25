package com.example.ui.screens

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import com.example.model.FootballMatch
import com.example.model.LiveMatchChannel
import com.example.model.PlayerMode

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
    liveChannels: List<LiveMatchChannel> = emptyList(),
    liveMatches: List<FootballMatch> = emptyList(),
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
        PlayerMode.CINEMA,
        PlayerMode.ORIGINAL -> {
            CinemaPlayerContainer(
                mode = mode,
                title = title,
                subtitle = subtitle,
                streamUrl = streamUrl,
                overview = overview,
                onBack = onBack,
                modifier = modifier
            )
        }
    }
}
