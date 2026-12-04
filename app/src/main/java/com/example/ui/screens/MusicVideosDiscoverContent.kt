package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.SubcomposeAsyncImage
import com.example.data.download.DownloadPhase
import com.example.data.download.MovieDownloadState
import com.example.model.AudiusTrack
import com.example.model.MusicGenreFilter
import com.example.model.MusicSubTabMode
import com.example.model.MusicVideoItem
import com.example.model.PublishedMovie
import com.example.model.isAudioOnlyRelease
import com.example.model.parseArtistSpotlight
import com.example.player.MusicPlaybackState
import com.example.ui.components.PosterFallback
import com.example.ui.components.SectionHeader
import com.example.ui.components.ShimmerBox
import com.example.ui.theme.AmberPrimary
import com.example.ui.theme.CinemaBrandFontFamily
import com.example.ui.theme.EmeraldMatch
import com.example.ui.viewmodel.MusicUiState
import compose.icons.FontAwesomeIcons
import compose.icons.fontawesomeicons.Solid
import compose.icons.fontawesomeicons.solid.BroadcastTower
import compose.icons.fontawesomeicons.solid.CheckCircle
import compose.icons.fontawesomeicons.solid.Clock
import compose.icons.fontawesomeicons.solid.Download
import compose.icons.fontawesomeicons.solid.Headphones
import compose.icons.fontawesomeicons.solid.Music
import compose.icons.fontawesomeicons.solid.Pause
import compose.icons.fontawesomeicons.solid.Play
import compose.icons.fontawesomeicons.solid.Plus
import compose.icons.fontawesomeicons.solid.Search
import compose.icons.fontawesomeicons.solid.StepBackward
import compose.icons.fontawesomeicons.solid.StepForward
import compose.icons.fontawesomeicons.solid.Times
import compose.icons.fontawesomeicons.solid.Video
import compose.icons.fontawesomeicons.solid.VolumeMute
import compose.icons.fontawesomeicons.solid.VolumeUp
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MusicVideosDiscoverFeed(
    musicUiState: MusicUiState,
    musicPlaybackState: MusicPlaybackState,
    curatorMusicReleases: List<PublishedMovie>,
    isCuratorAdmin: Boolean,
    onSelectSubTab: (MusicSubTabMode) -> Unit = {},
    onSelectGenre: (MusicGenreFilter) -> Unit,
    onSearchQueryChange: (String) -> Unit,
    onRefresh: () -> Unit,
    onPlayTrack: (AudiusTrack, List<AudiusTrack>) -> Unit,
    onTogglePlayPause: () -> Unit,
    onNextTrack: () -> Unit,
    onPrevTrack: () -> Unit,
    onToggleMute: () -> Unit,
    onSeekFraction: (Float) -> Unit,
    onStopMusic: () -> Unit,
    onWatchCuratorVideo: (PublishedMovie) -> Unit,
    onPlayCuratorAudio: (PublishedMovie) -> Unit,
    onOpenMovieDetail: (PublishedMovie) -> Unit,
    onOpenCuratorStudio: () -> Unit,
    downloads: Map<String, MovieDownloadState> = emptyMap(),
    onDownloadTrack: (AudiusTrack) -> Unit = {},
    onPlayDownloadedTrack: (MovieDownloadState) -> Unit = {},
    onDownloadCuratorRelease: (PublishedMovie) -> Unit = {},
    onPlayDownloadedMovie: (MovieDownloadState) -> Unit = {},
    onWatchMusicVideo: (MusicVideoItem) -> Unit = {},
    onDownloadMusicVideo: (MusicVideoItem) -> Unit = {},
    modifier: Modifier = Modifier
) {
    val curatorVideos = curatorMusicReleases.filterNot { it.isAudioOnlyRelease() }
    val curatorAudioDrops = curatorMusicReleases.filter { it.isAudioOnlyRelease() }
    val totalVideoCount = curatorVideos.size + musicUiState.musicVideos.size
    val totalAudioCount = curatorAudioDrops.size + musicUiState.tracks.size

    if (musicUiState.isLoading &&
        musicUiState.tracks.isEmpty() &&
        musicUiState.musicVideos.isEmpty() &&
        curatorMusicReleases.isEmpty()
    ) {
        MusicDiscoverSkeleton(modifier = modifier)
        return
    }

    val subTab = musicUiState.selectedSubTab
    val showAudioSection = subTab == MusicSubTabMode.ALL || subTab == MusicSubTabMode.AUDIO
    val showVideoSection = subTab == MusicSubTabMode.ALL || subTab == MusicSubTabMode.VIDEO

    PullToRefreshBox(
        isRefreshing = musicUiState.isRefreshing,
        onRefresh = onRefresh,
        modifier = modifier.fillMaxSize()
    ) {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .testTag("music_videos_discover_list"),
            contentPadding = PaddingValues(top = 6.dp, bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            // 1. Clean Audio vs Music Videos Separation Switcher
            item(key = "music_subtab_switcher") {
                MusicAudioVideoSubTabs(
                    selectedSubTab = subTab,
                    audioCount = totalAudioCount,
                    videoCount = totalVideoCount,
                    onSelectSubTab = onSelectSubTab,
                    modifier = Modifier.padding(horizontal = 16.dp)
                )
            }

            // 2. Search Bar (searches Audio Songs & Music Videos simultaneously)
            item(key = "music_unified_search") {
                OutlinedTextField(
                    value = musicUiState.searchQuery,
                    onValueChange = onSearchQueryChange,
                    singleLine = true,
                    placeholder = { Text("Search Kenny Rogers, Don Williams, Afrobeats…") },
                    leadingIcon = {
                        Icon(
                            imageVector = FontAwesomeIcons.Solid.Search,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(15.dp)
                        )
                    },
                    trailingIcon = {
                        if (musicUiState.searchQuery.isNotBlank()) {
                            IconButton(
                                onClick = { onSearchQueryChange("") },
                                modifier = Modifier.minimumInteractiveComponentSize()
                            ) {
                                Icon(
                                    imageVector = FontAwesomeIcons.Solid.Times,
                                    contentDescription = "Clear music search",
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(14.dp)
                                )
                            }
                        }
                    },
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = MaterialTheme.colorScheme.primary,
                        unfocusedBorderColor = MaterialTheme.colorScheme.outlineVariant,
                        focusedContainerColor = MaterialTheme.colorScheme.surfaceVariant,
                        unfocusedContainerColor = MaterialTheme.colorScheme.surfaceVariant
                    ),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp)
                        .testTag("music_search_input")
                )
            }

            // 3. Active Track Playback Deck (always visible while playing)
            if (musicPlaybackState.activeTrack != null) {
                item(key = "music_now_playing_deck") {
                    MusicNowPlayingCard(
                        playbackState = musicPlaybackState,
                        onTogglePlayPause = onTogglePlayPause,
                        onNextTrack = onNextTrack,
                        onPrevTrack = onPrevTrack,
                        onToggleMute = onToggleMute,
                        onSeekFraction = onSeekFraction,
                        onStop = onStopMusic,
                        modifier = Modifier.padding(horizontal = 16.dp)
                    )
                }
            }

            // 4. DEDICATED MUSIC VIDEOS SECTION
            if (showVideoSection && (curatorVideos.isNotEmpty() || musicUiState.musicVideos.isNotEmpty() || isCuratorAdmin)) {
                item(key = "music_videos_section_header") {
                    SectionHeader(
                        title = "Music Videos",
                        subtitle = if (totalVideoCount > 0) {
                            "$totalVideoCount MP4 music ${if (totalVideoCount == 1) "video" else "videos"} • Stream or save offline"
                        } else {
                            "Upload music videos (.mp4) in Studio or search live videos"
                        }
                    )
                }

                if (curatorVideos.isNotEmpty()) {
                    item(key = "curator_music_videos_row") {
                        LazyRow(
                            contentPadding = PaddingValues(horizontal = 16.dp),
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            items(curatorVideos.distinctBy { it.id }, key = { it.id }) { release ->
                                val dlState = downloads[release.id]
                                CuratorMusicReleaseCard(
                                    release = release,
                                    isAudioOnly = false,
                                    isPlayingAudio = false,
                                    downloadState = dlState,
                                    onPlayClick = { onWatchCuratorVideo(release) },
                                    onDownloadOrPlayOffline = {
                                        if (dlState?.phase == DownloadPhase.COMPLETED && !dlState.localUri.isNullOrBlank()) {
                                            onPlayDownloadedMovie(dlState)
                                        } else {
                                            onDownloadCuratorRelease(release)
                                        }
                                    },
                                    onDetailsClick = { onOpenMovieDetail(release) }
                                )
                            }
                        }
                    }
                } else if (isCuratorAdmin && musicUiState.musicVideos.isEmpty()) {
                    item(key = "curator_music_upload_prompt") {
                        CuratorMusicUploadPromptCard(
                            onOpenCuratorStudio = onOpenCuratorStudio,
                            modifier = Modifier.padding(horizontal = 16.dp)
                        )
                    }
                }

                if (musicUiState.musicVideos.isNotEmpty()) {
                    if (subTab == MusicSubTabMode.VIDEO) {
                        items(musicUiState.musicVideos.distinctBy { it.id }, key = { "vid_${it.id}" }) { video ->
                            val dlState = downloads[video.id] ?: downloads["archive_video_${video.id}"]
                            MusicVideoCard(
                                video = video,
                                downloadState = dlState,
                                fullWidth = true,
                                onWatchClick = {
                                    if (dlState?.phase == DownloadPhase.COMPLETED && !dlState.localUri.isNullOrBlank()) {
                                        onPlayDownloadedMovie(dlState)
                                    } else {
                                        onWatchMusicVideo(video)
                                    }
                                },
                                onDownloadOrPlayOffline = {
                                    if (dlState?.phase == DownloadPhase.COMPLETED && !dlState.localUri.isNullOrBlank()) {
                                        onPlayDownloadedMovie(dlState)
                                    } else {
                                        onDownloadMusicVideo(video)
                                    }
                                },
                                modifier = Modifier.padding(horizontal = 16.dp)
                            )
                        }
                    } else {
                        item(key = "public_music_videos_row") {
                            LazyRow(
                                contentPadding = PaddingValues(horizontal = 16.dp),
                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                items(musicUiState.musicVideos.distinctBy { it.id }, key = { "vid_${it.id}" }) { video ->
                                    val dlState = downloads[video.id] ?: downloads["archive_video_${video.id}"]
                                    MusicVideoCard(
                                        video = video,
                                        downloadState = dlState,
                                        fullWidth = false,
                                        onWatchClick = {
                                            if (dlState?.phase == DownloadPhase.COMPLETED && !dlState.localUri.isNullOrBlank()) {
                                                onPlayDownloadedMovie(dlState)
                                            } else {
                                                onWatchMusicVideo(video)
                                            }
                                        },
                                        onDownloadOrPlayOffline = {
                                            if (dlState?.phase == DownloadPhase.COMPLETED && !dlState.localUri.isNullOrBlank()) {
                                                onPlayDownloadedMovie(dlState)
                                            } else {
                                                onDownloadMusicVideo(video)
                                            }
                                        }
                                    )
                                }
                            }
                        }
                    }
                } else if (subTab == MusicSubTabMode.VIDEO && curatorVideos.isEmpty()) {
                    item(key = "music_videos_empty_state") {
                        MusicEmptySearchCard(
                            query = musicUiState.searchQuery,
                            emptyTitle = "No Music Videos Found",
                            emptyHint = "Try searching an artist or concert title, or switch back to All.",
                            onReset = {
                                onSearchQueryChange("")
                                onSelectSubTab(MusicSubTabMode.ALL)
                            },
                            modifier = Modifier.padding(horizontal = 16.dp)
                        )
                    }
                }
            }

            // 5. DEDICATED AUDIO SONGS SECTION
            if (showAudioSection) {
                if (musicUiState.featuredTracks.isNotEmpty() && musicUiState.searchQuery.isBlank()) {
                    item(key = "music_hero_pager") {
                        val pagerState = rememberPagerState(pageCount = { musicUiState.featuredTracks.size })
                        Column {
                            HorizontalPager(
                                state = pagerState,
                                contentPadding = PaddingValues(horizontal = 16.dp),
                                pageSpacing = 12.dp
                            ) { page ->
                                val track = musicUiState.featuredTracks[page]
                                val isActive = musicPlaybackState.activeTrack?.id == track.id
                                val isPlaying = isActive && musicPlaybackState.isPlaying
                                val isBuffering = isActive && musicPlaybackState.isBuffering
                                val dlState = resolveTrackDownloadState(track, downloads)
                                FeaturedMusicHeroBanner(
                                    track = track,
                                    isPlaying = isPlaying,
                                    isBuffering = isBuffering,
                                    downloadState = dlState,
                                    onPlayClick = {
                                        onPlayTrack(track, musicUiState.tracks)
                                    },
                                    onDownloadOrPlayOffline = {
                                        if (dlState?.phase == DownloadPhase.COMPLETED && !dlState.localUri.isNullOrBlank()) {
                                            onPlayDownloadedTrack(dlState)
                                        } else {
                                            onDownloadTrack(track)
                                        }
                                    }
                                )
                            }

                            if (musicUiState.featuredTracks.size > 1) {
                                Spacer(modifier = Modifier.height(10.dp))
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.Center,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    repeat(musicUiState.featuredTracks.size) { index ->
                                        val selected = pagerState.currentPage == index
                                        Box(
                                            modifier = Modifier
                                                .padding(horizontal = 3.dp)
                                                .height(6.dp)
                                                .width(if (selected) 20.dp else 6.dp)
                                                .clip(CircleShape)
                                                .background(
                                                    if (selected) MaterialTheme.colorScheme.primary
                                                    else MaterialTheme.colorScheme.outline
                                                )
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                if (curatorAudioDrops.isNotEmpty()) {
                    item(key = "curator_audio_drops_shelf") {
                        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            SectionHeader(
                                title = "Curator Audio Drops",
                                subtitle = "${curatorAudioDrops.size} featured MP3 audio ${if (curatorAudioDrops.size == 1) "drop" else "drops"}"
                            )
                            LazyRow(
                                contentPadding = PaddingValues(horizontal = 16.dp),
                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                items(curatorAudioDrops.distinctBy { it.id }, key = { "aud_drop_${it.id}" }) { release ->
                                    val isPlayingAudio = musicPlaybackState.activeTrack?.id == "curator_${release.id}" &&
                                        musicPlaybackState.isPlaying
                                    val dlState = downloads[release.id]
                                    CuratorMusicReleaseCard(
                                        release = release,
                                        isAudioOnly = true,
                                        isPlayingAudio = isPlayingAudio,
                                        downloadState = dlState,
                                        onPlayClick = { onPlayCuratorAudio(release) },
                                        onDownloadOrPlayOffline = {
                                            if (dlState?.phase == DownloadPhase.COMPLETED && !dlState.localUri.isNullOrBlank()) {
                                                onPlayDownloadedMovie(dlState)
                                            } else {
                                                onDownloadCuratorRelease(release)
                                            }
                                        },
                                        onDetailsClick = { onOpenMovieDetail(release) }
                                    )
                                }
                            }
                        }
                    }
                }

                item(key = "music_audio_genres") {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        SectionHeader(
                            title = "Audio Songs & Classics",
                            subtitle = "Country legends, Afrobeats, Gospel & live Indie MP3s"
                        )

                        LazyRow(
                            contentPadding = PaddingValues(horizontal = 16.dp),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            items(MusicGenreFilter.entries, key = { it.id }) { filter ->
                                val selected = musicUiState.selectedGenre == filter &&
                                    musicUiState.searchQuery.isBlank()
                                FilterChip(
                                    selected = selected,
                                    onClick = { onSelectGenre(filter) },
                                    label = { Text(filter.label) },
                                    colors = FilterChipDefaults.filterChipColors(
                                        selectedContainerColor = MaterialTheme.colorScheme.primary,
                                        selectedLabelColor = MaterialTheme.colorScheme.onPrimary
                                    ),
                                    modifier = Modifier.testTag("music_genre_chip_${filter.id}")
                                )
                            }
                        }
                    }
                }

                when {
                    musicUiState.errorMessage != null && musicUiState.tracks.isEmpty() -> {
                        item(key = "music_error_state") {
                            MusicErrorCard(
                                message = musicUiState.errorMessage,
                                onRetry = onRefresh,
                                modifier = Modifier.padding(horizontal = 16.dp)
                            )
                        }
                    }
                    musicUiState.tracks.isEmpty() -> {
                        item(key = "music_empty_state") {
                            MusicEmptySearchCard(
                                query = musicUiState.searchQuery,
                                onReset = {
                                    onSearchQueryChange("")
                                    onSelectGenre(MusicGenreFilter.TRENDING)
                                },
                                modifier = Modifier.padding(horizontal = 16.dp)
                            )
                        }
                    }
                    else -> {
                        item(key = "music_feed_header") {
                            val headerTitle = if (musicUiState.searchQuery.isNotBlank()) {
                                "Audio Results for \"${musicUiState.searchQuery.trim()}\""
                            } else {
                                "${musicUiState.selectedGenre.label} Audio"
                            }
                            SectionHeader(
                                title = headerTitle,
                                subtitle = "${musicUiState.tracks.size} playable MP3 & audio streams"
                            )
                        }

                        items(musicUiState.tracks.distinctBy { it.id }, key = { it.id }) { track ->
                            val isActive = musicPlaybackState.activeTrack?.id == track.id
                            val isPlaying = isActive && musicPlaybackState.isPlaying
                            val isBuffering = isActive && musicPlaybackState.isBuffering
                            val dlState = resolveTrackDownloadState(track, downloads)
                            AudiusTrackCard(
                                track = track,
                                isActive = isActive,
                                isPlaying = isPlaying,
                                isBuffering = isBuffering,
                                downloadState = dlState,
                                onPlayToggle = {
                                    onPlayTrack(track, musicUiState.tracks)
                                },
                                onDownloadOrPlayOffline = {
                                    if (dlState?.phase == DownloadPhase.COMPLETED && !dlState.localUri.isNullOrBlank()) {
                                        onPlayDownloadedTrack(dlState)
                                    } else {
                                        onDownloadTrack(track)
                                    }
                                },
                                modifier = Modifier.padding(horizontal = 16.dp)
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun MusicAudioVideoSubTabs(
    selectedSubTab: MusicSubTabMode,
    audioCount: Int,
    videoCount: Int,
    onSelectSubTab: (MusicSubTabMode) -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        border = BorderStroke(0.75.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(4.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            MusicSubTabMode.entries.forEach { tab ->
                val selected = tab == selectedSubTab
                val countSuffix = when (tab) {
                    MusicSubTabMode.ALL -> ""
                    MusicSubTabMode.AUDIO -> if (audioCount > 0) " ($audioCount)" else ""
                    MusicSubTabMode.VIDEO -> if (videoCount > 0) " ($videoCount)" else ""
                }
                val icon = when (tab) {
                    MusicSubTabMode.ALL -> FontAwesomeIcons.Solid.Music
                    MusicSubTabMode.AUDIO -> FontAwesomeIcons.Solid.Headphones
                    MusicSubTabMode.VIDEO -> FontAwesomeIcons.Solid.Video
                }
                Surface(
                    shape = RoundedCornerShape(9.dp),
                    color = if (selected) MaterialTheme.colorScheme.surfaceContainerHigh else Color.Transparent,
                    border = if (selected) BorderStroke(0.75.dp, AmberPrimary.copy(alpha = 0.55f)) else null,
                    modifier = Modifier
                        .weight(1f)
                        .minimumInteractiveComponentSize()
                        .clip(RoundedCornerShape(9.dp))
                        .clickable { onSelectSubTab(tab) }
                        .testTag("music_subtab_${tab.id}")
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 8.dp, vertical = 10.dp),
                        horizontalArrangement = Arrangement.Center,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = icon,
                            contentDescription = null,
                            tint = if (selected) AmberPrimary else MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(12.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = "${tab.label}$countSuffix",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                            color = if (selected) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun MusicVideoCard(
    video: MusicVideoItem,
    downloadState: MovieDownloadState?,
    fullWidth: Boolean,
    onWatchClick: () -> Unit,
    onDownloadOrPlayOffline: () -> Unit,
    modifier: Modifier = Modifier
) {
    val isDlDone = downloadState?.phase == DownloadPhase.COMPLETED && !downloadState.localUri.isNullOrBlank()
    val isDlBusy = downloadState?.phase == DownloadPhase.QUEUED || downloadState?.phase == DownloadPhase.DOWNLOADING
    val isDlNight = downloadState?.phase == DownloadPhase.SCHEDULED_NIGHT

    Card(
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
        border = BorderStroke(0.75.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = modifier
            .then(if (fullWidth) Modifier.fillMaxWidth() else Modifier.width(268.dp))
            .clickable { onWatchClick() }
            .testTag("public_music_video_card_${video.id}")
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(if (fullWidth) 168.dp else 132.dp)
                    .background(Color.Black)
            ) {
                if (video.thumbnailUrl.isNotBlank()) {
                    SubcomposeAsyncImage(
                        model = video.thumbnailUrl,
                        contentDescription = video.title,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize(),
                        error = { PosterFallback(video.title) }
                    )
                } else {
                    PosterFallback(video.title)
                }

                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(
                            Brush.verticalGradient(
                                colors = listOf(Color.Transparent, Color.Black.copy(alpha = 0.78f))
                            )
                        )
                )

                Surface(
                    shape = RoundedCornerShape(6.dp),
                    color = MaterialTheme.colorScheme.background.copy(alpha = 0.88f),
                    border = BorderStroke(0.75.dp, EmeraldMatch.copy(alpha = 0.65f)),
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .padding(8.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp)
                    ) {
                        Icon(
                            imageVector = FontAwesomeIcons.Solid.Video,
                            contentDescription = null,
                            tint = EmeraldMatch,
                            modifier = Modifier.size(10.dp)
                        )
                        Spacer(modifier = Modifier.width(5.dp))
                        Text(
                            text = "MUSIC VIDEO",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                }

                Surface(
                    shape = RoundedCornerShape(6.dp),
                    color = MaterialTheme.colorScheme.background.copy(alpha = 0.88f),
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(8.dp)
                ) {
                    Text(
                        text = video.formattedDuration,
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        color = AmberPrimary,
                        modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp)
                    )
                }
            }

            Column(
                modifier = Modifier.padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    text = video.title,
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = video.artistName,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Button(
                        onClick = onWatchClick,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = MaterialTheme.colorScheme.primary,
                            contentColor = MaterialTheme.colorScheme.onPrimary
                        ),
                        shape = MaterialTheme.shapes.small,
                        contentPadding = PaddingValues(horizontal = 10.dp),
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .testTag("watch_music_video_${video.id}")
                    ) {
                        Icon(
                            imageVector = FontAwesomeIcons.Solid.Play,
                            contentDescription = null,
                            modifier = Modifier.size(11.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = if (isDlDone) "Play Offline" else "Watch Video",
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }

                    OutlinedButton(
                        onClick = onDownloadOrPlayOffline,
                        border = BorderStroke(
                            1.dp,
                            if (isDlDone) EmeraldMatch else MaterialTheme.colorScheme.primary
                        ),
                        shape = MaterialTheme.shapes.small,
                        contentPadding = PaddingValues(horizontal = 10.dp),
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .testTag("download_music_video_${video.id}")
                    ) {
                        Icon(
                            imageVector = when {
                                isDlDone -> FontAwesomeIcons.Solid.CheckCircle
                                isDlNight -> FontAwesomeIcons.Solid.Clock
                                else -> FontAwesomeIcons.Solid.Download
                            },
                            contentDescription = null,
                            tint = if (isDlDone) EmeraldMatch else MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(12.dp)
                        )
                        Spacer(modifier = Modifier.width(5.dp))
                        Text(
                            text = when {
                                isDlDone -> "Saved"
                                isDlBusy -> "${downloadState?.progressPercent ?: 0}%"
                                isDlNight -> "Night"
                                else -> "Save MP4"
                            },
                            color = if (isDlDone) EmeraldMatch else MaterialTheme.colorScheme.primary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }
    }
}

private fun resolveTrackDownloadState(
    track: AudiusTrack,
    downloads: Map<String, MovieDownloadState>
): MovieDownloadState? =
    downloads[track.id] ?: downloads["audius_${track.id}"]

@Composable
private fun FeaturedMusicHeroBanner(
    track: AudiusTrack,
    isPlaying: Boolean,
    isBuffering: Boolean,
    downloadState: MovieDownloadState?,
    onPlayClick: () -> Unit,
    onDownloadOrPlayOffline: () -> Unit
) {
    val isDlDone = downloadState?.phase == DownloadPhase.COMPLETED && !downloadState.localUri.isNullOrBlank()
    val isDlBusy = downloadState?.phase == DownloadPhase.QUEUED || downloadState?.phase == DownloadPhase.DOWNLOADING
    val isDlNight = downloadState?.phase == DownloadPhase.SCHEDULED_NIGHT
    val sourceLabel = if (track.id.startsWith("archive_")) "ARCHIVE CLASSIC" else "AUDIO STREAM"

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .height(274.dp)
            .clickable { onPlayClick() }
            .testTag("hero_music_${track.id}"),
        shape = MaterialTheme.shapes.large,
        border = BorderStroke(0.75.dp, MaterialTheme.colorScheme.outlineVariant)
    ) {
        Box(modifier = Modifier.fillMaxSize()) {
            if (track.artworkUrl.isNotBlank()) {
                SubcomposeAsyncImage(
                    model = track.artworkUrl,
                    contentDescription = track.title,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize(),
                    loading = { ShimmerBox(Modifier.fillMaxSize()) },
                    error = { PosterFallback(track.title) }
                )
            } else {
                PosterFallback(track.title)
            }

            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.verticalGradient(
                            colors = listOf(
                                Color.Transparent,
                                MaterialTheme.colorScheme.background.copy(alpha = 0.52f),
                                MaterialTheme.colorScheme.background.copy(alpha = 0.96f)
                            )
                        )
                    )
            )

            Canvas(modifier = Modifier.fillMaxSize()) {
                val glowCenter = Offset(size.width * 0.18f, size.height * 0.72f)
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(
                            AmberPrimary.copy(alpha = 0.18f),
                            Color.Transparent
                        ),
                        center = glowCenter,
                        radius = size.maxDimension * 0.55f
                    ),
                    center = glowCenter,
                    radius = size.maxDimension * 0.55f
                )
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(14.dp)
                    .align(Alignment.TopCenter),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = MaterialTheme.colorScheme.background.copy(alpha = 0.85f),
                    border = BorderStroke(0.75.dp, EmeraldMatch.copy(alpha = 0.65f))
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                    ) {
                        Icon(
                            imageVector = FontAwesomeIcons.Solid.BroadcastTower,
                            contentDescription = null,
                            tint = EmeraldMatch,
                            modifier = Modifier.size(11.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = sourceLabel,
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                }

                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = MaterialTheme.colorScheme.background.copy(alpha = 0.85f),
                    border = BorderStroke(0.75.dp, AmberPrimary.copy(alpha = 0.55f))
                ) {
                    Text(
                        text = track.formattedPlays,
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        color = AmberPrimary,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                    )
                }
            }

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .align(Alignment.BottomStart)
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    if (track.genre.isNotBlank()) {
                        Surface(
                            shape = RoundedCornerShape(6.dp),
                            color = AmberPrimary.copy(alpha = 0.18f),
                            border = BorderStroke(0.75.dp, AmberPrimary.copy(alpha = 0.5f))
                        ) {
                            Text(
                                text = track.genre,
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold,
                                color = AmberPrimary,
                                modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                            )
                        }
                    }
                    Text(
                        text = track.formattedDuration,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                Text(
                    text = track.title,
                    style = MaterialTheme.typography.headlineSmall.copy(
                        fontFamily = CinemaBrandFontFamily,
                        fontWeight = FontWeight.Bold
                    ),
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Text(
                            text = track.artistName,
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        if (track.isArtistVerified) {
                            Icon(
                                imageVector = FontAwesomeIcons.Solid.CheckCircle,
                                contentDescription = "Verified artist",
                                tint = EmeraldMatch,
                                modifier = Modifier.size(13.dp)
                            )
                        }
                    }

                    Spacer(modifier = Modifier.width(10.dp))

                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(
                            onClick = onDownloadOrPlayOffline,
                            border = BorderStroke(
                                1.dp,
                                if (isDlDone) EmeraldMatch else MaterialTheme.colorScheme.primary
                            ),
                            contentPadding = PaddingValues(horizontal = 12.dp),
                            modifier = Modifier
                                .height(48.dp)
                                .testTag("hero_music_download_${track.id}")
                        ) {
                            Icon(
                                imageVector = when {
                                    isDlDone -> FontAwesomeIcons.Solid.CheckCircle
                                    isDlNight -> FontAwesomeIcons.Solid.Clock
                                    else -> FontAwesomeIcons.Solid.Download
                                },
                                contentDescription = if (isDlDone) "Play downloaded song" else "Download song",
                                tint = if (isDlDone) EmeraldMatch else MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(13.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = when {
                                    isDlDone -> "Offline"
                                    isDlBusy -> "${downloadState?.progressPercent ?: 0}%"
                                    isDlNight -> "Night"
                                    else -> "Save"
                                },
                                color = if (isDlDone) EmeraldMatch else MaterialTheme.colorScheme.primary,
                                maxLines = 1
                            )
                        }

                        Button(
                            onClick = onPlayClick,
                            colors = ButtonDefaults.buttonColors(
                                containerColor = MaterialTheme.colorScheme.primary,
                                contentColor = MaterialTheme.colorScheme.onPrimary
                            ),
                            contentPadding = PaddingValues(horizontal = 16.dp),
                            modifier = Modifier.height(48.dp)
                        ) {
                            if (isBuffering) {
                                CircularProgressIndicator(
                                    strokeWidth = 2.dp,
                                    color = MaterialTheme.colorScheme.onPrimary,
                                    modifier = Modifier.size(14.dp)
                                )
                            } else {
                                Icon(
                                    imageVector = if (isPlaying) FontAwesomeIcons.Solid.Pause else FontAwesomeIcons.Solid.Play,
                                    contentDescription = null,
                                    modifier = Modifier.size(12.dp)
                                )
                            }
                            Spacer(modifier = Modifier.width(7.dp))
                            Text(
                                text = if (isPlaying) "Pause" else "Play",
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun MusicNowPlayingCard(
    playbackState: MusicPlaybackState,
    onTogglePlayPause: () -> Unit,
    onNextTrack: () -> Unit,
    onPrevTrack: () -> Unit,
    onToggleMute: () -> Unit,
    onSeekFraction: (Float) -> Unit,
    onStop: () -> Unit,
    modifier: Modifier = Modifier
) {
    val track = playbackState.activeTrack ?: return
    val totalMs = playbackState.durationMs.takeIf { it > 0L }
        ?: (track.durationSeconds * 1000L).coerceAtLeast(0L)

    Card(
        modifier = modifier
            .fillMaxWidth()
            .testTag("music_now_playing_card"),
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainer
        ),
        border = BorderStroke(1.dp, AmberPrimary.copy(alpha = 0.6f))
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant,
                    border = BorderStroke(0.75.dp, MaterialTheme.colorScheme.outlineVariant),
                    modifier = Modifier.size(52.dp)
                ) {
                    if (track.artworkUrl.isNotBlank()) {
                        SubcomposeAsyncImage(
                            model = track.artworkUrl,
                            contentDescription = track.title,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier
                                .fillMaxSize()
                                .clip(RoundedCornerShape(10.dp)),
                            error = { MusicThumbFallback() }
                        )
                    } else {
                        MusicThumbFallback()
                    }
                }

                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = track.title,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = track.artistName,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = when {
                            playbackState.errorMessage != null -> playbackState.errorMessage
                            playbackState.isBuffering -> "Buffering stream…"
                            playbackState.isPlaying -> "Playing now • Audio"
                            else -> "Paused"
                        },
                        style = MaterialTheme.typography.labelSmall,
                        color = when {
                            playbackState.errorMessage != null -> MaterialTheme.colorScheme.error
                            playbackState.isPlaying -> EmeraldMatch
                            else -> AmberPrimary
                        }
                    )
                }

                IconButton(
                    onClick = onStop,
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .testTag("music_now_playing_stop")
                ) {
                    Icon(
                        imageVector = FontAwesomeIcons.Solid.Times,
                        contentDescription = "Stop music playback",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(15.dp)
                    )
                }
            }

            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Slider(
                    value = playbackState.progressFraction,
                    onValueChange = onSeekFraction,
                    colors = SliderDefaults.colors(
                        thumbColor = AmberPrimary,
                        activeTrackColor = AmberPrimary,
                        inactiveTrackColor = MaterialTheme.colorScheme.outlineVariant
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("music_seek_slider")
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = formatMillisToMinSec(playbackState.positionMs),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Text(
                        text = if (totalMs > 0L) formatMillisToMinSec(totalMs) else track.formattedDuration,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceEvenly,
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(
                    onClick = onToggleMute,
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .testTag("music_now_playing_mute")
                ) {
                    Icon(
                        imageVector = if (playbackState.isMuted) FontAwesomeIcons.Solid.VolumeMute else FontAwesomeIcons.Solid.VolumeUp,
                        contentDescription = if (playbackState.isMuted) "Unmute music" else "Mute music",
                        tint = if (playbackState.isMuted) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(16.dp)
                    )
                }

                IconButton(
                    onClick = onPrevTrack,
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .testTag("music_now_playing_prev")
                ) {
                    Icon(
                        imageVector = FontAwesomeIcons.Solid.StepBackward,
                        contentDescription = "Previous track",
                        tint = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.size(17.dp)
                    )
                }

                Surface(
                    shape = CircleShape,
                    color = AmberPrimary
                ) {
                    IconButton(
                        onClick = onTogglePlayPause,
                        modifier = Modifier
                            .size(50.dp)
                            .testTag("music_now_playing_toggle")
                    ) {
                        if (playbackState.isBuffering) {
                            CircularProgressIndicator(
                                strokeWidth = 2.dp,
                                color = Color.Black,
                                modifier = Modifier.size(18.dp)
                            )
                        } else {
                            Icon(
                                imageVector = if (playbackState.isPlaying) FontAwesomeIcons.Solid.Pause else FontAwesomeIcons.Solid.Play,
                                contentDescription = if (playbackState.isPlaying) "Pause track" else "Play track",
                                tint = Color.Black,
                                modifier = Modifier.size(17.dp)
                            )
                        }
                    }
                }

                IconButton(
                    onClick = onNextTrack,
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .testTag("music_now_playing_next")
                ) {
                    Icon(
                        imageVector = FontAwesomeIcons.Solid.StepForward,
                        contentDescription = "Next track",
                        tint = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.size(17.dp)
                    )
                }

                Spacer(modifier = Modifier.width(48.dp))
            }
        }
    }
}

@Composable
private fun CuratorMusicReleaseCard(
    release: PublishedMovie,
    isAudioOnly: Boolean,
    isPlayingAudio: Boolean,
    downloadState: MovieDownloadState?,
    onPlayClick: () -> Unit,
    onDownloadOrPlayOffline: () -> Unit,
    onDetailsClick: () -> Unit
) {
    val spotlight = release.parseArtistSpotlight()
    val isDlDone = downloadState?.phase == DownloadPhase.COMPLETED && !downloadState.localUri.isNullOrBlank()
    val isDlBusy = downloadState?.phase == DownloadPhase.QUEUED || downloadState?.phase == DownloadPhase.DOWNLOADING
    val isDlNight = downloadState?.phase == DownloadPhase.SCHEDULED_NIGHT

    Card(
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
        border = BorderStroke(0.75.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier
            .width(268.dp)
            .clickable { onDetailsClick() }
            .testTag("curator_music_card_${release.id}")
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(126.dp)
                    .background(Color.Black)
            ) {
                val artUrl = release.effectiveBackdropUrl ?: release.effectivePosterUrl
                if (!artUrl.isNullOrBlank()) {
                    SubcomposeAsyncImage(
                        model = artUrl,
                        contentDescription = release.title,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize(),
                        error = { PosterFallback(release.title) }
                    )
                } else {
                    PosterFallback(release.title)
                }

                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(
                            Brush.verticalGradient(
                                colors = listOf(Color.Transparent, Color.Black.copy(alpha = 0.72f))
                            )
                        )
                )

                Surface(
                    shape = RoundedCornerShape(6.dp),
                    color = MaterialTheme.colorScheme.background.copy(alpha = 0.85f),
                    border = BorderStroke(
                        0.75.dp,
                        if (isAudioOnly) AmberPrimary.copy(alpha = 0.6f) else EmeraldMatch.copy(alpha = 0.6f)
                    ),
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .padding(8.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp)
                    ) {
                        Icon(
                            imageVector = if (isAudioOnly) FontAwesomeIcons.Solid.Headphones else FontAwesomeIcons.Solid.Video,
                            contentDescription = null,
                            tint = if (isAudioOnly) AmberPrimary else EmeraldMatch,
                            modifier = Modifier.size(10.dp)
                        )
                        Spacer(modifier = Modifier.width(5.dp))
                        Text(
                            text = if (isAudioOnly) "AUDIO DROP" else "MUSIC VIDEO",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                }

                if (spotlight.spotlightTag.isNotBlank()) {
                    Surface(
                        shape = RoundedCornerShape(6.dp),
                        color = AmberPrimary,
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .padding(8.dp)
                    ) {
                        Text(
                            text = spotlight.spotlightTag.uppercase(Locale.US),
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.ExtraBold,
                            color = Color.Black,
                            modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp)
                        )
                    }
                }
            }

            Column(
                modifier = Modifier.padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    text = release.title,
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )

                val sub = listOfNotNull(
                    spotlight.artistName.takeIf { it.isNotBlank() },
                    spotlight.originCity.takeIf { it.isNotBlank() },
                    release.releaseYear.takeIf { it.isNotBlank() },
                    release.formattedRuntime.takeIf { release.runtimeMinutes > 0L || release.runtimeSeconds > 0L }
                ).joinToString(" • ").ifBlank { "SilverScreen Exclusive" }

                Text(
                    text = sub,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Button(
                        onClick = onPlayClick,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = MaterialTheme.colorScheme.primary,
                            contentColor = MaterialTheme.colorScheme.onPrimary
                        ),
                        shape = MaterialTheme.shapes.small,
                        contentPadding = PaddingValues(horizontal = 10.dp),
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .testTag("play_curator_music_${release.id}")
                    ) {
                        Icon(
                            imageVector = when {
                                isPlayingAudio -> FontAwesomeIcons.Solid.Pause
                                isAudioOnly -> FontAwesomeIcons.Solid.Headphones
                                else -> FontAwesomeIcons.Solid.Play
                            },
                            contentDescription = null,
                            modifier = Modifier.size(12.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = when {
                                isPlayingAudio -> "Pause"
                                isAudioOnly -> "Play Audio"
                                else -> "Watch"
                            },
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }

                    OutlinedButton(
                        onClick = onDownloadOrPlayOffline,
                        border = BorderStroke(
                            1.dp,
                            if (isDlDone) EmeraldMatch else MaterialTheme.colorScheme.primary
                        ),
                        shape = MaterialTheme.shapes.small,
                        contentPadding = PaddingValues(horizontal = 10.dp),
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .testTag("download_curator_music_${release.id}")
                    ) {
                        Icon(
                            imageVector = when {
                                isDlDone -> FontAwesomeIcons.Solid.CheckCircle
                                isDlNight -> FontAwesomeIcons.Solid.Clock
                                else -> FontAwesomeIcons.Solid.Download
                            },
                            contentDescription = null,
                            tint = if (isDlDone) EmeraldMatch else MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(12.dp)
                        )
                        Spacer(modifier = Modifier.width(5.dp))
                        Text(
                            text = when {
                                isDlDone -> "Offline"
                                isDlBusy -> "${downloadState?.progressPercent ?: 0}%"
                                isDlNight -> "Night"
                                else -> "Download"
                            },
                            color = if (isDlDone) EmeraldMatch else MaterialTheme.colorScheme.primary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun CuratorMusicUploadPromptCard(
    onOpenCuratorStudio: () -> Unit,
    modifier: Modifier = Modifier
) {
    Card(
        shape = MaterialTheme.shapes.medium,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
        border = BorderStroke(0.75.dp, MaterialTheme.colorScheme.outline),
        modifier = modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Surface(
                shape = CircleShape,
                color = MaterialTheme.colorScheme.primaryContainer,
                modifier = Modifier.size(40.dp)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = FontAwesomeIcons.Solid.Music,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(16.dp)
                    )
                }
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "Curator Music Drops",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = "Upload local music videos (.mp4) or audio in Studio using the Music tag.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Button(
                onClick = onOpenCuratorStudio,
                modifier = Modifier.height(48.dp)
            ) {
                Icon(
                    imageVector = FontAwesomeIcons.Solid.Plus,
                    contentDescription = null,
                    modifier = Modifier.size(12.dp)
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text("Upload")
            }
        }
    }
}

@Composable
private fun AudiusTrackCard(
    track: AudiusTrack,
    isActive: Boolean,
    isPlaying: Boolean,
    isBuffering: Boolean,
    downloadState: MovieDownloadState?,
    onPlayToggle: () -> Unit,
    onDownloadOrPlayOffline: () -> Unit,
    modifier: Modifier = Modifier
) {
    val isDlDone = downloadState?.phase == DownloadPhase.COMPLETED && !downloadState.localUri.isNullOrBlank()
    val isDlBusy = downloadState?.phase == DownloadPhase.QUEUED || downloadState?.phase == DownloadPhase.DOWNLOADING
    val isDlNight = downloadState?.phase == DownloadPhase.SCHEDULED_NIGHT

    Card(
        modifier = modifier
            .fillMaxWidth()
            .clickable { onPlayToggle() }
            .testTag("music_track_card_${track.id}"),
        shape = MaterialTheme.shapes.medium,
        colors = CardDefaults.cardColors(
            containerColor = if (isActive) {
                MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.28f)
            } else {
                MaterialTheme.colorScheme.surfaceVariant
            }
        ),
        border = BorderStroke(
            width = if (isActive) 1.dp else 0.75.dp,
            color = if (isActive) AmberPrimary else MaterialTheme.colorScheme.outlineVariant
        )
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(11.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Surface(
                shape = RoundedCornerShape(10.dp),
                color = MaterialTheme.colorScheme.surfaceContainer,
                border = BorderStroke(0.75.dp, MaterialTheme.colorScheme.outlineVariant),
                modifier = Modifier.size(56.dp)
            ) {
                if (track.artworkUrl.isNotBlank()) {
                    SubcomposeAsyncImage(
                        model = track.artworkUrl,
                        contentDescription = track.title,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .fillMaxSize()
                            .clip(RoundedCornerShape(10.dp)),
                        error = { MusicThumbFallback() }
                    )
                } else {
                    MusicThumbFallback()
                }
            }

            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Surface(
                        shape = RoundedCornerShape(4.dp),
                        color = AmberPrimary.copy(alpha = 0.16f),
                        border = BorderStroke(0.5.dp, AmberPrimary.copy(alpha = 0.45f))
                    ) {
                        Text(
                            text = track.genre.ifBlank { "AUDIO" },
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                            color = AmberPrimary,
                            maxLines = 1,
                            modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp)
                        )
                    }
                    Text(
                        text = track.formattedDuration,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1
                    )
                    Text(
                        text = "• ${track.formattedPlays}",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                Text(
                    text = track.title,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                ) {
                    Text(
                        text = track.artistName,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false)
                    )
                    if (track.isArtistVerified) {
                        Icon(
                            imageVector = FontAwesomeIcons.Solid.CheckCircle,
                            contentDescription = "Verified artist",
                            tint = EmeraldMatch,
                            modifier = Modifier.size(12.dp)
                        )
                    }
                }
            }

            IconButton(
                onClick = onDownloadOrPlayOffline,
                modifier = Modifier
                    .size(48.dp)
                    .testTag("music_download_${track.id}")
            ) {
                when {
                    isDlBusy -> CircularProgressIndicator(
                        modifier = Modifier.size(18.dp),
                        strokeWidth = 2.dp,
                        color = MaterialTheme.colorScheme.primary
                    )
                    isDlDone -> Icon(
                        imageVector = FontAwesomeIcons.Solid.CheckCircle,
                        contentDescription = "Saved offline — play ${track.title}",
                        tint = EmeraldMatch,
                        modifier = Modifier.size(18.dp)
                    )
                    isDlNight -> Icon(
                        imageVector = FontAwesomeIcons.Solid.Clock,
                        contentDescription = "Download scheduled for Night Bundle / Wi-Fi",
                        tint = AmberPrimary,
                        modifier = Modifier.size(16.dp)
                    )
                    else -> Icon(
                        imageVector = FontAwesomeIcons.Solid.Download,
                        contentDescription = "Download ${track.title} offline",
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(16.dp)
                    )
                }
            }

            Surface(
                shape = CircleShape,
                color = if (isPlaying) AmberPrimary else MaterialTheme.colorScheme.primaryContainer,
                border = BorderStroke(
                    0.75.dp,
                    if (isPlaying) AmberPrimary else MaterialTheme.colorScheme.primary.copy(alpha = 0.45f)
                )
            ) {
                IconButton(
                    onClick = onPlayToggle,
                    modifier = Modifier
                        .size(48.dp)
                        .testTag("music_play_${track.id}")
                ) {
                    if (isBuffering) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(18.dp),
                            strokeWidth = 2.dp,
                            color = if (isPlaying) Color.Black else MaterialTheme.colorScheme.primary
                        )
                    } else {
                        Icon(
                            imageVector = if (isPlaying) FontAwesomeIcons.Solid.Pause else FontAwesomeIcons.Solid.Play,
                            contentDescription = if (isPlaying) "Pause ${track.title}" else "Play ${track.title}",
                            tint = if (isPlaying) Color.Black else MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(14.dp)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun MusicThumbFallback() {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(AmberPrimary.copy(alpha = 0.14f)),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            imageVector = FontAwesomeIcons.Solid.Music,
            contentDescription = null,
            tint = AmberPrimary,
            modifier = Modifier.size(20.dp)
        )
    }
}

@Composable
private fun MusicErrorCard(
    message: String,
    onRetry: () -> Unit,
    modifier: Modifier = Modifier
) {
    Card(
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
        border = BorderStroke(0.75.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.5f)),
        modifier = modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Surface(
                shape = CircleShape,
                color = MaterialTheme.colorScheme.errorContainer,
                modifier = Modifier.size(54.dp)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = FontAwesomeIcons.Solid.Music,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.error,
                        modifier = Modifier.size(22.dp)
                    )
                }
            }
            Text(
                text = "Unable to Load Music",
                style = MaterialTheme.typography.titleLarge,
                color = MaterialTheme.colorScheme.onSurface,
                textAlign = TextAlign.Center
            )
            Text(
                text = message,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center
            )
            Button(
                onClick = onRetry,
                modifier = Modifier.height(48.dp)
            ) {
                Text("Retry")
            }
        }
    }
}

@Composable
private fun MusicEmptySearchCard(
    query: String,
    emptyTitle: String = "No Matching Tracks",
    emptyHint: String? = null,
    onReset: () -> Unit,
    modifier: Modifier = Modifier
) {
    Card(
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
        border = BorderStroke(0.75.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Icon(
                imageVector = FontAwesomeIcons.Solid.Headphones,
                contentDescription = null,
                tint = AmberPrimary,
                modifier = Modifier.size(28.dp)
            )
            Text(
                text = emptyTitle,
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface,
                textAlign = TextAlign.Center
            )
            Text(
                text = emptyHint ?: if (query.isNotBlank()) {
                    "Nothing matched \"$query\". Try another artist name like Kenny Rogers or browse Country."
                } else {
                    "No tracks returned for this category right now. Pull to refresh or switch genres."
                },
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center
            )
            OutlinedButton(
                onClick = onReset,
                modifier = Modifier.height(48.dp)
            ) {
                Text("Show Trending Music")
            }
        }
    }
}

@Composable
private fun MusicDiscoverSkeleton(modifier: Modifier = Modifier) {
    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        item {
            ShimmerBox(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(270.dp)
                    .clip(MaterialTheme.shapes.large)
            )
        }
        items(4) {
            ShimmerBox(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(78.dp)
                    .clip(MaterialTheme.shapes.medium)
            )
        }
    }
}

private fun formatMillisToMinSec(ms: Long): String {
    val totalSecs = (ms.coerceAtLeast(0L) / 1000L).toInt()
    val mins = totalSecs / 60
    val secs = totalSecs % 60
    return String.format(Locale.US, "%d:%02d", mins, secs)
}
