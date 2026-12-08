package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import coil.compose.SubcomposeAsyncImage
import com.example.data.download.DownloadPhase
import com.example.data.download.MovieDownloadState
import com.example.model.PublishedMovie
import com.example.model.SeriesSeasonGroup
import com.example.ui.theme.CardSurface
import com.example.ui.theme.CharcoalBorder
import com.example.ui.theme.ElevatedSurface
import com.example.ui.theme.LiveGreen
import com.example.ui.theme.PrimaryBackground
import com.example.ui.theme.PrimaryGold
import com.example.ui.theme.PrimaryText
import com.example.ui.theme.SecondaryText
import compose.icons.FontAwesomeIcons
import compose.icons.fontawesomeicons.Solid
import compose.icons.fontawesomeicons.solid.CheckCircle
import compose.icons.fontawesomeicons.solid.Download
import compose.icons.fontawesomeicons.solid.Play

@Composable
fun SeriesEpisodesSection(
    seasonGroups: List<SeriesSeasonGroup>,
    selectedSeasonNumber: Int,
    onSelectSeason: (Int) -> Unit,
    downloads: Map<String, MovieDownloadState>,
    onWatchEpisode: (PublishedMovie) -> Unit,
    onDownloadOrPlayOffline: (PublishedMovie, MovieDownloadState?) -> Unit,
    modifier: Modifier = Modifier
) {
    if (seasonGroups.isEmpty()) return

    val activeSeason = seasonGroups.firstOrNull { it.seasonNumber == selectedSeasonNumber }
        ?: seasonGroups.first()
    val totalEpisodes = seasonGroups.sumOf { it.episodes.size }

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        SectionHeader(
            title = "Seasons & Episodes",
            subtitle = "${seasonGroups.size} ${if (seasonGroups.size == 1) "Season" else "Seasons"} • $totalEpisodes ${if (totalEpisodes == 1) "Episode" else "Episodes"}"
        )

        LazyRow(
            contentPadding = PaddingValues(horizontal = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            items(seasonGroups.distinctBy { it.seasonNumber }, key = { it.seasonNumber }) { group ->
                val isSelected = group.seasonNumber == activeSeason.seasonNumber
                FilterChip(
                    selected = isSelected,
                    onClick = { onSelectSeason(group.seasonNumber) },
                    label = {
                        Text(
                            text = "Season ${group.seasonNumber} (${group.episodes.size})",
                            fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium
                        )
                    },
                    colors = FilterChipDefaults.filterChipColors(
                        containerColor = CardSurface,
                        labelColor = SecondaryText,
                        selectedContainerColor = PrimaryGold,
                        selectedLabelColor = PrimaryBackground
                    ),
                    border = FilterChipDefaults.filterChipBorder(
                        enabled = true,
                        selected = isSelected,
                        borderColor = CharcoalBorder,
                        selectedBorderColor = PrimaryGold
                    ),
                    modifier = Modifier.testTag("season_chip_${group.seasonNumber}")
                )
            }
        }

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            activeSeason.episodes.distinctBy { it.id }.forEach { episode ->
                val dlState = downloads[episode.id]
                EpisodeMovieCard(
                    episode = episode,
                    downloadState = dlState,
                    onPlay = { onWatchEpisode(episode) },
                    onDownloadOrPlayOffline = { onDownloadOrPlayOffline(episode, dlState) }
                )
            }
        }
    }
}

@Composable
private fun EpisodeMovieCard(
    episode: PublishedMovie,
    downloadState: MovieDownloadState?,
    onPlay: () -> Unit,
    onDownloadOrPlayOffline: () -> Unit
) {
    val thumbUrl = episode.effectiveBackdropUrl ?: episode.effectivePosterUrl
    val isDlDone = downloadState?.phase == DownloadPhase.COMPLETED && !downloadState.localUri.isNullOrBlank()
    val isDlBusy = downloadState?.phase == DownloadPhase.QUEUED || downloadState?.phase == DownloadPhase.DOWNLOADING
    val isDlNight = downloadState?.phase == DownloadPhase.SCHEDULED_NIGHT

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("episode_card_s${episode.seasonNumber}_e${episode.episodeNumber}")
            .clickable { onPlay() },
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = CardSurface),
        border = BorderStroke(1.dp, CharcoalBorder)
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(14.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .width(130.dp)
                        .height(82.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(ElevatedSurface)
                ) {
                    if (!thumbUrl.isNullOrBlank()) {
                        SubcomposeAsyncImage(
                            model = thumbUrl,
                            contentDescription = episode.formattedSeasonEpisode,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize(),
                            loading = { ShimmerBox(Modifier.fillMaxSize()) },
                            error = { PosterFallback(episode.title) }
                        )
                    } else {
                        PosterFallback(episode.title)
                    }

                    // Vignette overlay
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(
                                Brush.verticalGradient(
                                    colors = listOf(
                                        Color.Transparent,
                                        PrimaryBackground.copy(alpha = 0.65f)
                                    )
                                )
                            )
                    )

                    SilverScreenBadge(
                        text = "EP ${episode.episodeNumber}",
                        style = SilverScreenBadgeStyle.SEASON,
                        modifier = Modifier
                            .align(Alignment.TopStart)
                            .padding(6.dp)
                    )

                    Surface(
                        shape = RoundedCornerShape(6.dp),
                        color = PrimaryBackground.copy(alpha = 0.85f),
                        modifier = Modifier
                            .align(Alignment.BottomEnd)
                            .padding(6.dp)
                    ) {
                        Text(
                            text = episode.formattedRuntime,
                            style = MaterialTheme.typography.labelSmall,
                            color = PrimaryText,
                            modifier = Modifier.padding(horizontal = 5.dp, vertical = 2.dp),
                            fontWeight = FontWeight.Medium
                        )
                    }
                }

                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Text(
                        text = if (episode.episodeTitle.isNotBlank()) {
                            episode.episodeTitle
                        } else {
                            "Episode ${episode.episodeNumber}"
                        },
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.onSurface,
                        fontWeight = FontWeight.Bold,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )

                    Text(
                        text = "Season ${episode.seasonNumber} • Episode ${episode.episodeNumber}",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.primary,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )

                    if (episode.vjName.isNotBlank()) {
                        Text(
                            text = "Narrated by ${episode.vjName}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }

            if (episode.overview.isNotBlank()) {
                Text(
                    text = episode.overview,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Button(
                    onClick = onPlay,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = PrimaryGold,
                        contentColor = PrimaryBackground
                    ),
                    shape = RoundedCornerShape(12.dp),
                    contentPadding = PaddingValues(horizontal = 12.dp),
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                        .testTag("play_episode_s${episode.seasonNumber}_e${episode.episodeNumber}")
                ) {
                    Icon(
                        imageVector = FontAwesomeIcons.Solid.Play,
                        contentDescription = null,
                        modifier = Modifier.size(11.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Watch Episode", maxLines = 1, fontWeight = FontWeight.Bold, style = MaterialTheme.typography.labelMedium)
                }

                OutlinedButton(
                    onClick = onDownloadOrPlayOffline,
                    border = BorderStroke(
                        1.dp,
                        if (isDlDone) LiveGreen else CharcoalBorder
                    ),
                    colors = ButtonDefaults.outlinedButtonColors(
                        containerColor = ElevatedSurface,
                        contentColor = if (isDlDone) LiveGreen else PrimaryText
                    ),
                    shape = RoundedCornerShape(12.dp),
                    contentPadding = PaddingValues(horizontal = 12.dp),
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                        .testTag("download_episode_s${episode.seasonNumber}_e${episode.episodeNumber}")
                ) {
                    Icon(
                        imageVector = if (isDlDone) FontAwesomeIcons.Solid.CheckCircle else FontAwesomeIcons.Solid.Download,
                        contentDescription = null,
                        tint = if (isDlDone) LiveGreen else PrimaryGold,
                        modifier = Modifier.size(12.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = when {
                            isDlDone -> "Downloaded"
                            isDlBusy -> "${downloadState?.progressPercent ?: 0}%"
                            isDlNight -> "Scheduled"
                            else -> "Download Offline"
                        },
                        color = if (isDlDone) LiveGreen else PrimaryText,
                        maxLines = 1,
                        style = MaterialTheme.typography.labelMedium,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }
}
