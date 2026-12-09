package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.repository.LiveMatchChannelRepository
import com.example.model.LiveMatchChannel
import com.example.ui.components.SectionHeader
import com.example.ui.components.SilverScreenBadge
import com.example.ui.components.SilverScreenBadgeStyle
import com.example.ui.theme.CardSurface
import com.example.ui.theme.CharcoalBorder
import com.example.ui.theme.ElevatedSurface
import com.example.ui.theme.GoldContainer
import com.example.ui.theme.LiveGreen
import com.example.ui.theme.LiveGreenContainer
import com.example.ui.theme.PrimaryBackground
import com.example.ui.theme.PrimaryGold
import com.example.ui.theme.PrimaryText
import com.example.ui.theme.SecondaryBackground
import com.example.ui.theme.SecondaryText
import com.example.ui.theme.SubtleGold
import compose.icons.FontAwesomeIcons
import compose.icons.fontawesomeicons.Solid
import compose.icons.fontawesomeicons.solid.BroadcastTower
import compose.icons.fontawesomeicons.solid.Play
import compose.icons.fontawesomeicons.solid.Plus
import compose.icons.fontawesomeicons.solid.SyncAlt
import compose.icons.fontawesomeicons.solid.Tv

enum class DiscoverBroadcastFilter(val id: String, val label: String) {
    ALL("all", "All Broadcasts"),
    CURATOR("curator", "Studio Live"),
    UGANDA("uganda", "Uganda TV"),
    GLOBAL("global", "Global Sports")
}

@Composable
fun LiveBroadcastsDiscoverContent(
    channels: List<LiveMatchChannel>,
    isCuratorAdmin: Boolean,
    onWatchChannel: (LiveMatchChannel) -> Unit,
    onOpenCuratorStudio: () -> Unit,
    onRefreshChannels: () -> Unit,
    modifier: Modifier = Modifier
) {
    val activeChannels = remember(channels) {
        channels.distinctBy { it.id }.filter { it.active }
    }
    val curatorChannels = remember(activeChannels) {
        activeChannels.filter { LiveMatchChannelRepository.isCuratorBroadcast(it) }
    }
    val ugandaChannels = remember(activeChannels) {
        activeChannels.filter {
            !LiveMatchChannelRepository.isCuratorBroadcast(it) &&
                LiveMatchChannelRepository.isUgandaSportsChannel(it)
        }
    }
    val globalChannels = remember(activeChannels) {
        activeChannels.filter {
            !LiveMatchChannelRepository.isCuratorBroadcast(it) &&
                !LiveMatchChannelRepository.isUgandaSportsChannel(it)
        }
    }

    var selectedFilter by rememberSaveable { mutableStateOf(DiscoverBroadcastFilter.ALL) }
    val liveCount = remember(activeChannels) { activeChannels.count { it.liveNow } }

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .background(PrimaryBackground)
            .testTag("discover_live_broadcasts_list"),
        contentPadding = PaddingValues(top = 6.dp, bottom = 28.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        item(key = "broadcasts_hero_header") {
            Surface(
                shape = RoundedCornerShape(18.dp),
                color = CardSurface,
                border = BorderStroke(
                    1.dp,
                    if (curatorChannels.isNotEmpty()) LiveGreen.copy(alpha = 0.55f) else SubtleGold
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp)
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Surface(
                                shape = CircleShape,
                                color = if (liveCount > 0) LiveGreenContainer else GoldContainer,
                                border = BorderStroke(
                                    1.dp,
                                    if (liveCount > 0) LiveGreen.copy(alpha = 0.65f) else SubtleGold
                                ),
                                modifier = Modifier.size(40.dp)
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Icon(
                                        imageVector = FontAwesomeIcons.Solid.BroadcastTower,
                                        contentDescription = null,
                                        tint = if (liveCount > 0) LiveGreen else PrimaryGold,
                                        modifier = Modifier.size(16.dp)
                                    )
                                }
                            }
                            Column {
                                Text(
                                    text = "Live Broadcasts",
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = PrimaryText
                                )
                                Text(
                                    text = buildString {
                                        append("${curatorChannels.size} studio ")
                                        append(if (curatorChannels.size == 1) "channel" else "channels")
                                        append(" • $liveCount live now")
                                    },
                                    style = MaterialTheme.typography.labelSmall,
                                    color = SecondaryText
                                )
                            }
                        }

                        Row(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            IconButton(
                                onClick = onRefreshChannels,
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .testTag("discover_broadcasts_refresh")
                            ) {
                                Icon(
                                    imageVector = FontAwesomeIcons.Solid.SyncAlt,
                                    contentDescription = "Refresh live broadcasts",
                                    tint = SecondaryText,
                                    modifier = Modifier.size(15.dp)
                                )
                            }
                            if (isCuratorAdmin) {
                                Button(
                                    onClick = onOpenCuratorStudio,
                                    shape = RoundedCornerShape(12.dp),
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = PrimaryGold,
                                        contentColor = PrimaryBackground
                                    ),
                                    contentPadding = PaddingValues(horizontal = 12.dp),
                                    modifier = Modifier
                                        .height(44.dp)
                                        .testTag("discover_broadcasts_open_studio")
                                ) {
                                    Icon(
                                        imageVector = FontAwesomeIcons.Solid.Plus,
                                        contentDescription = null,
                                        modifier = Modifier.size(11.dp)
                                    )
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text(
                                        text = if (curatorChannels.isEmpty()) "Add URL" else "Studio",
                                        style = MaterialTheme.typography.labelMedium,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                            }
                        }
                    }

                    Text(
                        text = if (isCuratorAdmin) {
                            "Live broadcast URLs you publish inside Curator Studio stream here instantly for viewers."
                        } else {
                            "Watch active live broadcasts, matchday streams, and Uganda free-to-air live channels."
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = SecondaryText
                    )
                }
            }
        }

        item(key = "broadcasts_filter_chips") {
            val counts = mapOf(
                DiscoverBroadcastFilter.ALL to activeChannels.size,
                DiscoverBroadcastFilter.CURATOR to curatorChannels.size,
                DiscoverBroadcastFilter.UGANDA to ugandaChannels.size,
                DiscoverBroadcastFilter.GLOBAL to globalChannels.size
            )
            LazyRow(
                contentPadding = PaddingValues(horizontal = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                items(DiscoverBroadcastFilter.entries, key = { it.id }) { filter ->
                    val count = counts[filter] ?: 0
                    if (filter == DiscoverBroadcastFilter.ALL ||
                        filter == DiscoverBroadcastFilter.CURATOR ||
                        count > 0
                    ) {
                        val selected = selectedFilter == filter
                        FilterChip(
                            selected = selected,
                            onClick = { selectedFilter = filter },
                            label = {
                                Text(
                                    text = "${filter.label} ($count)",
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium
                                )
                            },
                            colors = FilterChipDefaults.filterChipColors(
                                containerColor = CardSurface,
                                labelColor = SecondaryText,
                                selectedContainerColor = GoldContainer,
                                selectedLabelColor = PrimaryGold
                            ),
                            border = FilterChipDefaults.filterChipBorder(
                                enabled = true,
                                selected = selected,
                                borderColor = CharcoalBorder,
                                selectedBorderColor = PrimaryGold
                            ),
                            modifier = Modifier.testTag("discover_broadcast_filter_${filter.id}")
                        )
                    }
                }
            }
        }

        val showCuratorSection = selectedFilter == DiscoverBroadcastFilter.ALL ||
            selectedFilter == DiscoverBroadcastFilter.CURATOR
        if (showCuratorSection) {
            item(key = "curator_broadcasts_header") {
                SectionHeader(
                    title = "Curator Studio Broadcasts",
                    subtitle = if (curatorChannels.isNotEmpty()) {
                        "${curatorChannels.size} published ${if (curatorChannels.size == 1) "stream" else "streams"} ready to watch"
                    } else {
                        "Linked directly with Curator Studio → Live Broadcast Channels"
                    }
                )
            }

            if (curatorChannels.isEmpty()) {
                item(key = "curator_broadcasts_empty") {
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = SecondaryBackground,
                        border = BorderStroke(1.dp, SubtleGold.copy(alpha = 0.65f)),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp)
                            .testTag("discover_curator_broadcasts_empty")
                    ) {
                        Column(
                            modifier = Modifier.padding(18.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Icon(
                                    imageVector = FontAwesomeIcons.Solid.Tv,
                                    contentDescription = null,
                                    tint = PrimaryGold,
                                    modifier = Modifier.size(18.dp)
                                )
                                Text(
                                    text = "No Studio Broadcasts Active Yet",
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = PrimaryText
                                )
                            }
                            Text(
                                text = if (isCuratorAdmin) {
                                    "Add a live .m3u8, .mpd, or .mp4 URL in Curator Studio and turn on \"Visible to Viewers\" to feature your broadcast right here."
                                } else {
                                    "Curator-hosted live broadcasts will appear here as soon as a stream is published."
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = SecondaryText
                            )
                            if (isCuratorAdmin) {
                                OutlinedButton(
                                    onClick = onOpenCuratorStudio,
                                    shape = RoundedCornerShape(12.dp),
                                    border = BorderStroke(1.dp, SubtleGold),
                                    modifier = Modifier
                                        .height(48.dp)
                                        .testTag("discover_empty_open_studio_button")
                                ) {
                                    Icon(
                                        imageVector = FontAwesomeIcons.Solid.Plus,
                                        contentDescription = null,
                                        tint = PrimaryGold,
                                        modifier = Modifier.size(12.dp)
                                    )
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text(
                                        text = "Add Live Broadcast in Studio",
                                        color = PrimaryGold,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                            }
                        }
                    }
                }
            } else {
                items(curatorChannels, key = { "curator_${it.id}" }) { channel ->
                    DiscoverLiveBroadcastCard(
                        channel = channel,
                        isCuratorStudioChannel = true,
                        onWatchClick = { onWatchChannel(channel) },
                        modifier = Modifier.padding(horizontal = 16.dp)
                    )
                }
            }
        }

        val showUgandaSection = (selectedFilter == DiscoverBroadcastFilter.ALL ||
            selectedFilter == DiscoverBroadcastFilter.UGANDA) && ugandaChannels.isNotEmpty()
        if (showUgandaSection) {
            item(key = "uganda_broadcasts_header") {
                SectionHeader(
                    title = "Uganda Live TV & Sports",
                    subtitle = "${ugandaChannels.size} free-to-air national & regional broadcasts"
                )
            }
            items(ugandaChannels, key = { "ug_${it.id}" }) { channel ->
                DiscoverLiveBroadcastCard(
                    channel = channel,
                    isCuratorStudioChannel = false,
                    onWatchClick = { onWatchChannel(channel) },
                    modifier = Modifier.padding(horizontal = 16.dp)
                )
            }
        }

        val showGlobalSection = (selectedFilter == DiscoverBroadcastFilter.ALL ||
            selectedFilter == DiscoverBroadcastFilter.GLOBAL) && globalChannels.isNotEmpty()
        if (showGlobalSection) {
            item(key = "global_broadcasts_header") {
                SectionHeader(
                    title = "Global Live Sports & TV",
                    subtitle = "${globalChannels.size} live international channels"
                )
            }
            items(globalChannels, key = { "global_${it.id}" }) { channel ->
                DiscoverLiveBroadcastCard(
                    channel = channel,
                    isCuratorStudioChannel = false,
                    onWatchClick = { onWatchChannel(channel) },
                    modifier = Modifier.padding(horizontal = 16.dp)
                )
            }
        }
    }
}

@Composable
private fun DiscoverLiveBroadcastCard(
    channel: LiveMatchChannel,
    isCuratorStudioChannel: Boolean,
    onWatchClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val isUganda = LiveMatchChannelRepository.isUgandaSportsChannel(channel)
    Card(
        modifier = modifier
            .fillMaxWidth()
            .testTag("discover_broadcast_card_${channel.id}"),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = CardSurface),
        border = BorderStroke(
            1.dp,
            when {
                isCuratorStudioChannel && channel.liveNow -> LiveGreen.copy(alpha = 0.8f)
                isCuratorStudioChannel -> PrimaryGold.copy(alpha = 0.72f)
                channel.liveNow -> LiveGreen.copy(alpha = 0.55f)
                else -> CharcoalBorder
            }
        )
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.weight(1f)
                ) {
                    if (channel.liveNow) {
                        SilverScreenBadge(
                            text = "LIVE",
                            style = SilverScreenBadgeStyle.LIVE
                        )
                    } else if (channel.kickoffInfo.isNotBlank()) {
                        Surface(
                            shape = RoundedCornerShape(6.dp),
                            color = ElevatedSurface,
                            border = BorderStroke(1.dp, CharcoalBorder)
                        ) {
                            Text(
                                text = channel.kickoffInfo,
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold,
                                color = PrimaryGold,
                                modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                            )
                        }
                    }

                    if (isCuratorStudioChannel) {
                        SilverScreenBadge(
                            text = "STUDIO BROADCAST",
                            style = SilverScreenBadgeStyle.FEATURED
                        )
                    } else if (isUganda) {
                        Surface(
                            shape = RoundedCornerShape(6.dp),
                            color = GoldContainer,
                            border = BorderStroke(1.dp, SubtleGold)
                        ) {
                            Text(
                                text = "UG FTA",
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold,
                                color = PrimaryGold,
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                            )
                        }
                    }
                }

                SilverScreenBadge(
                    text = channel.qualityLabel.ifBlank { "HD Live" },
                    style = SilverScreenBadgeStyle.HD
                )
            }

            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    text = channel.matchTitle.ifBlank {
                        listOf(channel.homeTeam, channel.awayTeam)
                            .filter { it.isNotBlank() }
                            .joinToString(" vs ")
                            .ifBlank { "Live Broadcast" }
                    },
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = PrimaryText,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )

                val matchup = listOf(channel.homeTeam, channel.awayTeam)
                    .filter { it.isNotBlank() }
                    .joinToString(" vs ")
                val metaLine = listOfNotNull(
                    channel.competition.takeIf { it.isNotBlank() },
                    matchup.takeIf { it.isNotBlank() && !channel.matchTitle.contains(it, ignoreCase = true) },
                    channel.kickoffInfo.takeIf { it.isNotBlank() && channel.liveNow }
                ).joinToString(" • ")

                if (metaLine.isNotBlank()) {
                    Text(
                        text = metaLine,
                        style = MaterialTheme.typography.bodySmall,
                        color = SecondaryText,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            Button(
                onClick = onWatchClick,
                shape = RoundedCornerShape(12.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = if (isCuratorStudioChannel) PrimaryGold else LiveGreen,
                    contentColor = PrimaryBackground
                ),
                contentPadding = PaddingValues(horizontal = 14.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
                    .testTag("discover_watch_broadcast_${channel.id}")
            ) {
                Icon(
                    imageVector = FontAwesomeIcons.Solid.Play,
                    contentDescription = null,
                    modifier = Modifier.size(12.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = "Watch Live Broadcast",
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.Bold
                )
            }
        }
    }
}
