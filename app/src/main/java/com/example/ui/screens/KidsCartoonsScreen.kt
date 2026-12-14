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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.repository.KidsCartoonCategory
import com.example.data.repository.KidsCartoonChannelRepository
import com.example.data.repository.KidsCartoonsUiState
import com.example.model.LiveNewsBroadcast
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
import compose.icons.fontawesomeicons.solid.Play
import compose.icons.fontawesomeicons.solid.Search
import compose.icons.fontawesomeicons.solid.Star
import compose.icons.fontawesomeicons.solid.SyncAlt
import compose.icons.fontawesomeicons.solid.Times
import compose.icons.fontawesomeicons.solid.Tv

/**
 * Kid-safe, free-to-air international Cartoons-Only live television hub.
 * Always features Akili Kids! East Africa at the top followed by verified public
 * cartoon & animation channels.
 */
@Composable
fun KidsCartoonsScreen(
    uiState: KidsCartoonsUiState,
    onWatchChannel: (LiveNewsBroadcast) -> Unit,
    onRefresh: () -> Unit,
    modifier: Modifier = Modifier
) {
    var selectedCategory by remember { mutableStateOf(KidsCartoonCategory.ALL) }
    var searchQuery by remember { mutableStateOf("") }

    val akiliFeatured = remember(uiState.channels) {
        uiState.channels.firstOrNull {
            it.id == KidsCartoonChannelRepository.AKILI_KIDS_ID ||
                it.broadcasterName.contains("akili", ignoreCase = true)
        } ?: KidsCartoonChannelRepository.PINNED_CARTOON_CHANNELS.first()
    }

    val filteredChannels = remember(uiState.channels, selectedCategory, searchQuery) {
        val q = searchQuery.trim()
        uiState.channels.filter { ch ->
            val matchesCat = selectedCategory == KidsCartoonCategory.ALL ||
                KidsCartoonChannelRepository.classifyCategory(ch) == selectedCategory
            val matchesQuery = q.isBlank() ||
                ch.broadcasterName.contains(q, ignoreCase = true) ||
                ch.title.contains(q, ignoreCase = true) ||
                ch.category.contains(q, ignoreCase = true)
            matchesCat && matchesQuery
        }
    }

    BoxWithConstraints(
        modifier = modifier
            .fillMaxSize()
            .background(PrimaryBackground)
            .testTag("kids_cartoons_screen")
    ) {
        val columns = if (maxWidth >= 680.dp) 2 else 1

        LazyVerticalGrid(
            columns = GridCells.Fixed(columns),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier.fillMaxSize()
        ) {
            // Header + Live Sync Action
            item(span = { GridItemSpan(columns) }) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(
                                imageVector = FontAwesomeIcons.Solid.Star,
                                contentDescription = null,
                                tint = PrimaryGold,
                                modifier = Modifier.size(16.dp)
                            )
                            Text(
                                text = "Kids Cartoons TV",
                                style = MaterialTheme.typography.headlineSmall,
                                fontWeight = FontWeight.Bold,
                                color = PrimaryText
                            )
                        }
                        Text(
                            text = uiState.lastUpdatedLabel
                                ?: "Free public cartoons-only channels • Akili Kids! & global",
                            style = MaterialTheme.typography.bodySmall,
                            color = SecondaryText,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    IconButton(
                        onClick = onRefresh,
                        enabled = !uiState.isSyncingLive,
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("kids_refresh_button")
                    ) {
                        if (uiState.isSyncingLive) {
                            CircularProgressIndicator(
                                color = LiveGreen,
                                strokeWidth = 2.dp,
                                modifier = Modifier.size(18.dp)
                            )
                        } else {
                            Icon(
                                imageVector = FontAwesomeIcons.Solid.SyncAlt,
                                contentDescription = "Refresh cartoon channels",
                                tint = LiveGreen,
                                modifier = Modifier.size(17.dp)
                            )
                        }
                    }
                }
            }

            // Featured Akili Kids! East Africa Hero Card
            item(span = { GridItemSpan(columns) }) {
                AkiliFeaturedHeroCard(
                    channel = akiliFeatured,
                    onWatch = { onWatchChannel(akiliFeatured) }
                )
            }

            // Instant Cartoon Search Bar
            item(span = { GridItemSpan(columns) }) {
                OutlinedTextField(
                    value = searchQuery,
                    onValueChange = { searchQuery = it },
                    placeholder = {
                        Text(
                            text = "Search cartoons (e.g. Akili, Toon, Anime)...",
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
                        if (searchQuery.isNotEmpty()) {
                            IconButton(
                                onClick = { searchQuery = "" },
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
                        .testTag("kids_search_input")
                )
            }

            // Category Filter Chips
            item(span = { GridItemSpan(columns) }) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    KidsCartoonCategory.entries.forEach { cat ->
                        val selected = selectedCategory == cat
                        FilterChip(
                            selected = selected,
                            onClick = { selectedCategory = cat },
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
                                selectedContainerColor = if (cat == KidsCartoonCategory.EAST_AFRICA) PrimaryGold else LiveGreen,
                                selectedLabelColor = PrimaryBackground
                            ),
                            border = FilterChipDefaults.filterChipBorder(
                                enabled = true,
                                selected = selected,
                                borderColor = CharcoalBorder,
                                selectedBorderColor = if (cat == KidsCartoonCategory.EAST_AFRICA) PrimaryGold else LiveGreen
                            ),
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .testTag("kids_category_${cat.name.lowercase()}")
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

            // Section Title
            item(span = { GridItemSpan(columns) }) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 4.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = if (selectedCategory == KidsCartoonCategory.ALL) {
                            "LIVE CARTOON CHANNELS (${filteredChannels.size})"
                        } else {
                            "${selectedCategory.label.uppercase()} (${filteredChannels.size})"
                        },
                        style = MaterialTheme.typography.labelSmall.copy(letterSpacing = 1.2.sp),
                        fontWeight = FontWeight.Bold,
                        color = PrimaryGold
                    )
                    Text(
                        text = "FREE • KID-SAFE",
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        color = LiveGreen
                    )
                }
            }

            if (filteredChannels.isEmpty()) {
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
                                imageVector = FontAwesomeIcons.Solid.Tv,
                                contentDescription = null,
                                tint = SecondaryText,
                                modifier = Modifier.size(28.dp)
                            )
                            Text(
                                text = "No cartoon channels match this filter",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                                color = PrimaryText
                            )
                            Text(
                                text = "Tap 'All Cartoons' or clear your search to see all live channels.",
                                style = MaterialTheme.typography.bodySmall,
                                color = SecondaryText
                            )
                        }
                    }
                }
            } else {
                items(
                    items = filteredChannels,
                    key = { it.id }
                ) { channel ->
                    KidsCartoonChannelCard(
                        channel = channel,
                        onClick = { onWatchChannel(channel) }
                    )
                }
            }

            // Friendly bottom safety disclaimer for parents
            item(span = { GridItemSpan(columns) }) {
                Text(
                    text = "All streams are free-to-air public children's & animation broadcasts. News, sports, radio, and adult feeds are automatically blocked.",
                    style = MaterialTheme.typography.labelSmall,
                    color = MutedText,
                    modifier = Modifier.padding(top = 8.dp, bottom = 18.dp)
                )
            }
        }
    }
}

@Composable
private fun AkiliFeaturedHeroCard(
    channel: LiveNewsBroadcast,
    onWatch: () -> Unit
) {
    Card(
        onClick = onWatch,
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = CardSurface),
        border = BorderStroke(1.2.dp, PrimaryGold.copy(alpha = 0.72f)),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("kids_akili_hero_card")
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .background(
                    Brush.horizontalGradient(
                        colors = listOf(
                            GoldContainer,
                            LiveGreenContainer.copy(alpha = 0.75f),
                            CardSurface
                        )
                    )
                )
                .padding(16.dp)
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = LiveGreenContainer,
                        border = BorderStroke(1.dp, LiveGreen)
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(5.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(6.dp)
                                    .clip(CircleShape)
                                    .background(LiveGreen)
                            )
                            Text(
                                text = "FEATURED • LIVE NOW",
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold,
                                color = LiveGreen
                            )
                        }
                    }
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = GoldContainer,
                        border = BorderStroke(1.dp, PrimaryGold.copy(alpha = 0.7f))
                    ) {
                        Text(
                            text = "FREE FOREVER",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                            color = PrimaryGold,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                        )
                    }
                }

                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(
                        text = channel.broadcasterName.ifBlank { "Akili Kids!" },
                        style = MaterialTheme.typography.headlineSmall,
                        fontWeight = FontWeight.ExtraBold,
                        color = PrimaryText
                    )
                    Text(
                        text = channel.description.ifBlank {
                            "East Africa's favorite free children's TV with Ubongo Kids, cartoons, science, and stories."
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = PrimaryText.copy(alpha = 0.85f),
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                Button(
                    onClick = onWatch,
                    shape = RoundedCornerShape(12.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = PrimaryGold,
                        contentColor = PrimaryBackground
                    ),
                    contentPadding = PaddingValues(horizontal = 18.dp, vertical = 0.dp),
                    modifier = Modifier
                        .height(48.dp)
                        .testTag("kids_akili_hero_play")
                ) {
                    Icon(
                        imageVector = FontAwesomeIcons.Solid.Play,
                        contentDescription = null,
                        modifier = Modifier.size(13.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = "Watch Akili Kids! Live",
                        fontWeight = FontWeight.Bold,
                        fontSize = 14.sp
                    )
                }
            }
        }
    }
}

@Composable
private fun KidsCartoonChannelCard(
    channel: LiveNewsBroadcast,
    onClick: () -> Unit
) {
    val badgeAccent = remember(channel.broadcasterName) {
        val palette = listOf(
            LiveGreen,
            PrimaryGold,
            Color(0xFF4CC9F0),
            Color(0xFFF4A261),
            Color(0xFF9B87F5)
        )
        palette[(channel.broadcasterName.hashCode() and 0x7fffffff) % palette.size]
    }
    val monogram = remember(channel.broadcasterName) {
        channel.broadcasterName
            .split(" ")
            .filter { it.isNotBlank() }
            .take(2)
            .joinToString("") { it.first().uppercaseChar().toString() }
            .ifBlank { "TV" }
    }

    Card(
        onClick = onClick,
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = CardSurface),
        border = BorderStroke(1.dp, CharcoalBorder),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("kids_channel_card_${channel.id}")
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Crisp deterministic channel avatar (no broken external logo URLs)
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = badgeAccent.copy(alpha = 0.16f),
                border = BorderStroke(1.2.dp, badgeAccent.copy(alpha = 0.65f)),
                modifier = Modifier.size(54.dp)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Text(
                        text = monogram,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Black,
                        color = badgeAccent
                    )
                }
            }

            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(3.dp)
            ) {
                Text(
                    text = channel.broadcasterName.ifBlank { channel.title },
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    color = PrimaryText,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = channel.category,
                    style = MaterialTheme.typography.labelSmall,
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
                        Row(
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(5.dp)
                                    .clip(CircleShape)
                                    .background(LiveGreen)
                            )
                            Text(
                                text = "LIVE",
                                fontSize = 9.5.sp,
                                fontWeight = FontWeight.Bold,
                                color = LiveGreen
                            )
                        }
                    }
                    Surface(
                        shape = RoundedCornerShape(6.dp),
                        color = ElevatedSurface
                    ) {
                        Text(
                            text = channel.qualityLabel.ifBlank { "HD Live" },
                            fontSize = 9.5.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = SecondaryText,
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                        )
                    }
                }
            }

            Surface(
                shape = CircleShape,
                color = badgeAccent.copy(alpha = 0.18f),
                border = BorderStroke(1.dp, badgeAccent.copy(alpha = 0.6f)),
                modifier = Modifier.size(44.dp)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = FontAwesomeIcons.Solid.Play,
                        contentDescription = "Watch ${channel.broadcasterName}",
                        tint = badgeAccent,
                        modifier = Modifier.size(13.dp)
                    )
                }
            }
        }
    }
}
