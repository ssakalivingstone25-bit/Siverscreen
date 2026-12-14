package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.SubcomposeAsyncImage
import com.example.data.repository.AudioDramaCategory
import com.example.data.repository.AudioDramaEpisode
import com.example.data.repository.AudioDramaShow
import com.example.data.repository.AudioDramasUiState
import com.example.player.RadioPlaybackState
import com.example.ui.theme.CardSurface
import com.example.ui.theme.CharcoalBorder
import com.example.ui.theme.ElevatedSurface
import com.example.ui.theme.GoldContainer
import com.example.ui.theme.LiveGreen
import com.example.ui.theme.LiveGreenContainer
import com.example.ui.theme.MutedText
import com.example.ui.theme.PrimaryBackground
import com.example.ui.theme.PrimaryGold
import com.example.ui.theme.PrimaryText
import com.example.ui.theme.SecondaryBackground
import com.example.ui.theme.SecondaryText
import compose.icons.FontAwesomeIcons
import compose.icons.fontawesomeicons.Solid
import compose.icons.fontawesomeicons.solid.Clock
import compose.icons.fontawesomeicons.solid.Headphones
import compose.icons.fontawesomeicons.solid.Pause
import compose.icons.fontawesomeicons.solid.Play
import compose.icons.fontawesomeicons.solid.Search
import compose.icons.fontawesomeicons.solid.SyncAlt
import compose.icons.fontawesomeicons.solid.Times

/**
 * Low-data Audio Dramas, Storytelling & Public-Domain Dramatic Readings Hub.
 * Streams real MP3 episodes from keyless public RSS feeds via ExoPlayer / RadioAudioManager.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AudioDramasScreen(
    uiState: AudioDramasUiState,
    playbackState: RadioPlaybackState,
    onSelectCategory: (AudioDramaCategory) -> Unit,
    onSearchQueryChange: (String) -> Unit,
    onRefresh: () -> Unit,
    onOpenShow: (AudioDramaShow) -> Unit,
    onCloseShow: () -> Unit,
    onPlayEpisode: (AudioDramaEpisode, List<AudioDramaEpisode>) -> Unit,
    modifier: Modifier = Modifier
) {
    var localSearch by remember(uiState.searchQuery) { mutableStateOf(uiState.searchQuery) }

    BoxWithConstraints(
        modifier = modifier
            .fillMaxSize()
            .background(PrimaryBackground)
            .testTag("audio_dramas_screen")
    ) {
        val columns = if (maxWidth >= 680.dp) 2 else 1

        LazyVerticalGrid(
            columns = GridCells.Fixed(columns),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier.fillMaxSize()
        ) {
            item(span = { GridItemSpan(columns) }) {
                Surface(
                    shape = RoundedCornerShape(18.dp),
                    color = CardSurface,
                    border = BorderStroke(1.dp, PrimaryGold.copy(alpha = 0.55f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(
                                Brush.horizontalGradient(
                                    colors = listOf(
                                        GoldContainer.copy(alpha = 0.72f),
                                        LiveGreenContainer.copy(alpha = 0.4f),
                                        CardSurface
                                    )
                                )
                            )
                            .padding(14.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Icon(
                                    imageVector = FontAwesomeIcons.Solid.Headphones,
                                    contentDescription = null,
                                    tint = PrimaryGold,
                                    modifier = Modifier.size(16.dp)
                                )
                                Text(
                                    text = "Audio Dramas & Stories",
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = PrimaryText
                                )
                            }
                            Text(
                                text = uiState.lastUpdatedLabel
                                    ?: "Real MP3 story series • Uses ~30 MB/hr (8x less than TV)",
                                style = MaterialTheme.typography.bodySmall,
                                color = SecondaryText,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        IconButton(
                            onClick = onRefresh,
                            enabled = !uiState.isLoadingShows,
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .testTag("dramas_refresh_button")
                        ) {
                            if (uiState.isLoadingShows) {
                                CircularProgressIndicator(
                                    color = LiveGreen,
                                    strokeWidth = 2.dp,
                                    modifier = Modifier.size(18.dp)
                                )
                            } else {
                                Icon(
                                    imageVector = FontAwesomeIcons.Solid.SyncAlt,
                                    contentDescription = "Refresh audio dramas",
                                    tint = LiveGreen,
                                    modifier = Modifier.size(17.dp)
                                )
                            }
                        }
                    }
                }
            }

            item(span = { GridItemSpan(columns) }) {
                OutlinedTextField(
                    value = localSearch,
                    onValueChange = {
                        localSearch = it
                        onSearchQueryChange(it)
                    },
                    placeholder = {
                        Text(
                            text = "Search African stories, mystery, sci-fi...",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MutedText
                        )
                    },
                    leadingIcon = {
                        Icon(
                            imageVector = FontAwesomeIcons.Solid.Search,
                            contentDescription = null,
                            tint = PrimaryGold,
                            modifier = Modifier.size(16.dp)
                        )
                    },
                    trailingIcon = {
                        if (localSearch.isNotEmpty()) {
                            IconButton(
                                onClick = {
                                    localSearch = ""
                                    onSearchQueryChange("")
                                },
                                modifier = Modifier.minimumInteractiveComponentSize()
                            ) {
                                Icon(
                                    imageVector = FontAwesomeIcons.Solid.Times,
                                    contentDescription = "Clear search",
                                    tint = SecondaryText,
                                    modifier = Modifier.size(15.dp)
                                )
                            }
                        }
                    },
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = LiveGreen,
                        unfocusedBorderColor = CharcoalBorder,
                        focusedContainerColor = CardSurface,
                        unfocusedContainerColor = CardSurface,
                        focusedTextColor = PrimaryText,
                        unfocusedTextColor = PrimaryText
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("dramas_search_input")
                )
            }

            item(span = { GridItemSpan(columns) }) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    AudioDramaCategory.entries.forEach { cat ->
                        val selected = uiState.selectedCategory == cat
                        FilterChip(
                            selected = selected,
                            onClick = { onSelectCategory(cat) },
                            label = {
                                Text(
                                    text = cat.label,
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                    maxLines = 1
                                )
                            },
                            colors = FilterChipDefaults.filterChipColors(
                                containerColor = CardSurface,
                                labelColor = PrimaryText,
                                selectedContainerColor = if (cat == AudioDramaCategory.AFRICAN) PrimaryGold else LiveGreen,
                                selectedLabelColor = PrimaryBackground
                            ),
                            border = FilterChipDefaults.filterChipBorder(
                                enabled = true,
                                selected = selected,
                                borderColor = CharcoalBorder,
                                selectedBorderColor = if (cat == AudioDramaCategory.AFRICAN) PrimaryGold else LiveGreen
                            ),
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .testTag("dramas_category_${cat.name.lowercase()}")
                        )
                    }
                }
            }

            if (!uiState.errorMessage.isNullOrBlank()) {
                item(span = { GridItemSpan(columns) }) {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = SecondaryBackground,
                        border = BorderStroke(1.dp, PrimaryGold.copy(alpha = 0.45f)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = uiState.errorMessage,
                            style = MaterialTheme.typography.bodySmall,
                            color = PrimaryGold,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp)
                        )
                    }
                }
            }

            item(span = { GridItemSpan(columns) }) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "${uiState.selectedCategory.label.uppercase()} (${uiState.shows.size})",
                        style = MaterialTheme.typography.labelSmall.copy(letterSpacing = 1.2.sp),
                        fontWeight = FontWeight.Bold,
                        color = PrimaryGold
                    )
                    Text(
                        text = "LOW DATA • FREE",
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        color = LiveGreen
                    )
                }
            }

            if (uiState.isLoadingShows && uiState.shows.isEmpty()) {
                item(span = { GridItemSpan(columns) }) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 36.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        CircularProgressIndicator(color = PrimaryGold)
                    }
                }
            } else if (uiState.shows.isEmpty()) {
                item(span = { GridItemSpan(columns) }) {
                    Card(
                        shape = RoundedCornerShape(16.dp),
                        colors = CardDefaults.cardColors(containerColor = CardSurface),
                        border = BorderStroke(1.dp, CharcoalBorder),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(24.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                imageVector = FontAwesomeIcons.Solid.Headphones,
                                contentDescription = null,
                                tint = SecondaryText,
                                modifier = Modifier.size(28.dp)
                            )
                            Text(
                                text = "No audio dramas found",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                                color = PrimaryText
                            )
                            Text(
                                text = "Try another category or tap refresh to load real story feeds.",
                                style = MaterialTheme.typography.bodySmall,
                                color = SecondaryText
                            )
                        }
                    }
                }
            } else {
                items(items = uiState.shows, key = { it.id }) { show ->
                    AudioDramaShowCard(
                        show = show,
                        onClick = { onOpenShow(show) }
                    )
                }
            }

            item(span = { GridItemSpan(columns) }) {
                Text(
                    text = "Episodes stream directly as lightweight MP3 audio from public podcast feeds and LibriVox public-domain recordings.",
                    style = MaterialTheme.typography.labelSmall,
                    color = MutedText,
                    modifier = Modifier.padding(top = 6.dp, bottom = 20.dp)
                )
            }
        }
    }

    val activeShow = uiState.activeShow
    if (activeShow != null) {
        val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        ModalBottomSheet(
            onDismissRequest = onCloseShow,
            sheetState = sheetState,
            containerColor = SecondaryBackground,
            contentColor = PrimaryText
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp)
                    .padding(bottom = 24.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    ShowArtworkBox(show = activeShow, sizeDp = 62)
                    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(
                            text = activeShow.title,
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = PrimaryText,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = "${activeShow.author} • ${activeShow.sourceLabel}",
                            style = MaterialTheme.typography.bodySmall,
                            color = SecondaryText,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                HorizontalDivider(color = CharcoalBorder)

                when {
                    uiState.isLoadingEpisodes -> {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(160.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                CircularProgressIndicator(color = PrimaryGold, modifier = Modifier.size(28.dp))
                                Text(
                                    text = "Loading real MP3 episodes...",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = SecondaryText
                                )
                            }
                        }
                    }
                    !uiState.episodesError.isNullOrBlank() -> {
                        Text(
                            text = uiState.episodesError,
                            style = MaterialTheme.typography.bodyMedium,
                            color = PrimaryGold,
                            modifier = Modifier.padding(vertical = 20.dp)
                        )
                    }
                    else -> {
                        LazyColumn(
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(max = 420.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            items(items = uiState.episodes, key = { it.id }) { ep ->
                                val isActiveEp = playbackState.activeLocalAudio?.contentUri == ep.audioUrl
                                val isPlayingEp = isActiveEp && playbackState.isPlaying
                                Card(
                                    onClick = { onPlayEpisode(ep, uiState.episodes) },
                                    shape = RoundedCornerShape(14.dp),
                                    colors = CardDefaults.cardColors(
                                        containerColor = if (isActiveEp) LiveGreenContainer.copy(alpha = 0.45f) else CardSurface
                                    ),
                                    border = BorderStroke(
                                        1.dp,
                                        if (isActiveEp) LiveGreen else CharcoalBorder
                                    ),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("drama_episode_${ep.id}")
                                ) {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(12.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                                    ) {
                                        Surface(
                                            shape = CircleShape,
                                            color = if (isActiveEp) LiveGreen else GoldContainer,
                                            modifier = Modifier.size(40.dp)
                                        ) {
                                            Box(contentAlignment = Alignment.Center) {
                                                Icon(
                                                    imageVector = if (isPlayingEp) FontAwesomeIcons.Solid.Pause else FontAwesomeIcons.Solid.Play,
                                                    contentDescription = if (isPlayingEp) "Pause ${ep.title}" else "Play ${ep.title}",
                                                    tint = if (isActiveEp) PrimaryBackground else PrimaryGold,
                                                    modifier = Modifier.size(13.dp)
                                                )
                                            }
                                        }
                                        Column(
                                            modifier = Modifier.weight(1f),
                                            verticalArrangement = Arrangement.spacedBy(2.dp)
                                        ) {
                                            Text(
                                                text = ep.title,
                                                style = MaterialTheme.typography.titleSmall,
                                                fontWeight = FontWeight.Bold,
                                                color = PrimaryText,
                                                maxLines = 2,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                            if (ep.description.isNotBlank()) {
                                                Text(
                                                    text = ep.description,
                                                    style = MaterialTheme.typography.bodySmall,
                                                    color = SecondaryText,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                            }
                                            Row(
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                                            ) {
                                                Icon(
                                                    imageVector = FontAwesomeIcons.Solid.Clock,
                                                    contentDescription = null,
                                                    tint = MutedText,
                                                    modifier = Modifier.size(10.dp)
                                                )
                                                Text(
                                                    text = ep.durationLabel,
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = if (isActiveEp) LiveGreen else MutedText
                                                )
                                                if (ep.pubDate.isNotBlank()) {
                                                    Text(
                                                        text = "• ${ep.pubDate}",
                                                        style = MaterialTheme.typography.labelSmall,
                                                        color = MutedText,
                                                        maxLines = 1
                                                    )
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun AudioDramaShowCard(
    show: AudioDramaShow,
    onClick: () -> Unit
) {
    Card(
        onClick = onClick,
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = CardSurface),
        border = BorderStroke(1.dp, CharcoalBorder),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("drama_show_card_${show.id}")
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            ShowArtworkBox(show = show, sizeDp = 58)

            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(3.dp)
            ) {
                Text(
                    text = show.title,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    color = PrimaryText,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = show.author,
                    style = MaterialTheme.typography.bodySmall,
                    color = SecondaryText,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Row(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Surface(
                        shape = RoundedCornerShape(6.dp),
                        color = LiveGreenContainer
                    ) {
                        Text(
                            text = show.sourceLabel,
                            fontSize = 9.5.sp,
                            fontWeight = FontWeight.Bold,
                            color = LiveGreen,
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                        )
                    }
                    if (show.episodeCount > 0) {
                        Surface(
                            shape = RoundedCornerShape(6.dp),
                            color = ElevatedSurface
                        ) {
                            Text(
                                text = "${show.episodeCount} eps",
                                fontSize = 9.5.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = SecondaryText,
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                            )
                        }
                    }
                }
            }

            Surface(
                shape = CircleShape,
                color = GoldContainer,
                border = BorderStroke(1.dp, PrimaryGold.copy(alpha = 0.6f)),
                modifier = Modifier.size(44.dp)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = FontAwesomeIcons.Solid.Headphones,
                        contentDescription = "Open ${show.title}",
                        tint = PrimaryGold,
                        modifier = Modifier.size(14.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun ShowArtworkBox(show: AudioDramaShow, sizeDp: Int) {
    val accent = remember(show.title) {
        val palette = listOf(
            PrimaryGold,
            LiveGreen,
            Color(0xFF4CC9F0),
            Color(0xFFF4A261),
            Color(0xFF9B87F5)
        )
        palette[(show.title.hashCode() and 0x7fffffff) % palette.size]
    }
    val monogram = remember(show.title) {
        show.title.split(" ")
            .filter { it.isNotBlank() }
            .take(2)
            .joinToString("") { it.first().uppercaseChar().toString() }
            .ifBlank { "AD" }
    }

    if (show.artworkUrl.startsWith("https://", ignoreCase = true)) {
        SubcomposeAsyncImage(
            model = show.artworkUrl,
            contentDescription = show.title,
            contentScale = ContentScale.Crop,
            modifier = Modifier
                .size(sizeDp.dp)
                .clip(RoundedCornerShape(14.dp)),
            error = {
                ArtworkFallbackBox(monogram = monogram, accent = accent, sizeDp = sizeDp)
            }
        )
    } else {
        ArtworkFallbackBox(monogram = monogram, accent = accent, sizeDp = sizeDp)
    }
}

@Composable
private fun ArtworkFallbackBox(monogram: String, accent: Color, sizeDp: Int) {
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = accent.copy(alpha = 0.16f),
        border = BorderStroke(1.2.dp, accent.copy(alpha = 0.65f)),
        modifier = Modifier.size(sizeDp.dp)
    ) {
        Box(contentAlignment = Alignment.Center) {
            Text(
                text = monogram,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Black,
                color = accent
            )
        }
    }
}
