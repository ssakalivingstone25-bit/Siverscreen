package com.example.ui.screens

import androidx.compose.animation.animateContentSize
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
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.SubcomposeAsyncImage
import com.example.data.repository.LiveNewsBroadcastRepository
import com.example.data.repository.NewsRepository
import com.example.model.NewsArticle
import com.example.model.NewsCategory
import com.example.ui.components.ErrorStateCard
import com.example.ui.components.SectionHeader
import com.example.ui.components.ShimmerBox
import com.example.ui.theme.AmberPrimary
import com.example.ui.theme.CinemaBrandFontFamily
import com.example.ui.theme.EditorialSerifFontFamily
import com.example.ui.theme.EmeraldMatch
import com.example.ui.viewmodel.NewsUiState
import compose.icons.FontAwesomeIcons
import compose.icons.fontawesomeicons.Solid
import compose.icons.fontawesomeicons.solid.BroadcastTower
import compose.icons.fontawesomeicons.solid.ChevronDown
import compose.icons.fontawesomeicons.solid.ChevronUp
import compose.icons.fontawesomeicons.solid.GlobeAfrica
import compose.icons.fontawesomeicons.solid.Newspaper
import compose.icons.fontawesomeicons.solid.Search
import compose.icons.fontawesomeicons.solid.Play
import compose.icons.fontawesomeicons.solid.SyncAlt
import compose.icons.fontawesomeicons.solid.Times
import com.example.model.LiveNewsBroadcast

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun NewsScreen(
    uiState: NewsUiState,
    onSelectCategory: (NewsCategory) -> Unit,
    onSearchQueryChange: (String) -> Unit,
    onRefresh: () -> Unit,
    onToggleExpandArticle: (NewsArticle) -> Unit,
    onWatchLiveBroadcast: (LiveNewsBroadcast) -> Unit = {},
    modifier: Modifier = Modifier
) {
    when {
        uiState.isLoading -> NewsSkeleton(modifier = modifier)
        uiState.errorMessage != null && uiState.articles.isEmpty() -> ErrorStateCard(
            message = uiState.errorMessage,
            onRetry = onRefresh,
            modifier = modifier
        )
        else -> {
            val leadArticle = uiState.articles.firstOrNull { !it.imageUrl.isNullOrBlank() }
                ?: uiState.articles.firstOrNull()
            val remainingArticles = if (leadArticle != null) {
                uiState.articles.filterNot { it.id == leadArticle.id }
            } else {
                emptyList()
            }

            PullToRefreshBox(
                isRefreshing = uiState.isRefreshing,
                onRefresh = onRefresh,
                modifier = modifier.fillMaxSize()
            ) {
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(top = 8.dp, bottom = 24.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    item(key = "news_header") {
                        NewsHeaderBanner(
                            ugandaCount = uiState.ugandaCount,
                            totalCount = uiState.totalCount,
                            lastUpdatedMillis = uiState.lastUpdatedMillis,
                            isRefreshing = uiState.isRefreshing,
                            onRefresh = onRefresh
                        )
                    }

                    item(key = "news_search") {
                        OutlinedTextField(
                            value = uiState.searchQuery,
                            onValueChange = onSearchQueryChange,
                            singleLine = true,
                            placeholder = {
                                Text(
                                    text = "Search Uganda & world headlines...",
                                    style = MaterialTheme.typography.bodyMedium
                                )
                            },
                            leadingIcon = {
                                Icon(
                                    imageVector = FontAwesomeIcons.Solid.Search,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(16.dp)
                                )
                            },
                            trailingIcon = {
                                if (uiState.searchQuery.isNotBlank()) {
                                    IconButton(
                                        onClick = { onSearchQueryChange("") },
                                        modifier = Modifier.minimumInteractiveComponentSize()
                                    ) {
                                        Icon(
                                            imageVector = FontAwesomeIcons.Solid.Times,
                                            contentDescription = "Clear search",
                                            modifier = Modifier.size(15.dp)
                                        )
                                    }
                                }
                            },
                            shape = MaterialTheme.shapes.medium,
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedBorderColor = MaterialTheme.colorScheme.primary,
                                unfocusedBorderColor = MaterialTheme.colorScheme.outlineVariant,
                                focusedContainerColor = MaterialTheme.colorScheme.surfaceVariant,
                                unfocusedContainerColor = MaterialTheme.colorScheme.surfaceVariant
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp)
                                .testTag("news_search_input")
                        )
                    }

                    if (uiState.liveBroadcasts.isNotEmpty()) {
                        item(key = "news_live_broadcasts_carousel") {
                            LiveNewsBroadcastsSection(
                                broadcasts = uiState.liveBroadcasts,
                                onWatchBroadcast = onWatchLiveBroadcast
                            )
                        }
                    }

                    item(key = "news_categories") {
                        LazyRow(
                            contentPadding = PaddingValues(horizontal = 16.dp),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            items(NewsCategory.entries, key = { it.id }) { category ->
                                val selected = uiState.selectedCategory == category
                                FilterChip(
                                    selected = selected,
                                    onClick = { onSelectCategory(category) },
                                    label = {
                                        Text(
                                            text = category.label,
                                            style = MaterialTheme.typography.labelMedium
                                        )
                                    },
                                    leadingIcon = if (category == NewsCategory.UGANDA) {
                                        {
                                            Icon(
                                                imageVector = FontAwesomeIcons.Solid.GlobeAfrica,
                                                contentDescription = null,
                                                modifier = Modifier.size(13.dp)
                                            )
                                        }
                                    } else null,
                                    colors = FilterChipDefaults.filterChipColors(
                                        selectedContainerColor = MaterialTheme.colorScheme.primary,
                                        selectedLabelColor = MaterialTheme.colorScheme.onPrimary,
                                        selectedLeadingIconColor = MaterialTheme.colorScheme.onPrimary
                                    ),
                                    modifier = Modifier.testTag("news_category_${category.id}")
                                )
                            }
                        }
                    }

                    if (leadArticle != null) {
                        val isLeadExpanded = leadArticle.id in uiState.expandedArticleIds
                        val isLeadLoadingFull = leadArticle.id in uiState.loadingFullArticleIds
                        val resolvedLeadText = uiState.fullTextByArticleId[leadArticle.id]
                            ?: leadArticle.fullText.ifBlank { leadArticle.summary }

                        item(key = "news_lead_${leadArticle.id}") {
                            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                SectionHeader(
                                    title = if (uiState.selectedCategory == NewsCategory.UGANDA) {
                                        "Uganda Top Story"
                                    } else {
                                        "Breaking Dispatch"
                                    },
                                    subtitle = "Tap Read more to expand full coverage inside the app"
                                )
                                LeadNewsCard(
                                    article = leadArticle,
                                    isExpanded = isLeadExpanded,
                                    isLoadingFullText = isLeadLoadingFull,
                                    resolvedFullText = resolvedLeadText,
                                    onToggleExpand = { onToggleExpandArticle(leadArticle) },
                                    modifier = Modifier.padding(horizontal = 16.dp)
                                )
                            }
                        }
                    }

                    if (remainingArticles.isEmpty() && leadArticle == null) {
                        item(key = "news_empty_filter") {
                            Card(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 16.dp),
                                shape = MaterialTheme.shapes.large,
                                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                            ) {
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(24.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    Icon(
                                        imageVector = FontAwesomeIcons.Solid.Newspaper,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.size(28.dp)
                                    )
                                    Text(
                                        text = "No matching stories found",
                                        style = MaterialTheme.typography.titleMedium,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                    Text(
                                        text = "Try switching news categories or clearing your search.",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }
                    } else if (remainingArticles.isNotEmpty()) {
                        item(key = "news_feed_header") {
                            SectionHeader(
                                title = "Latest Stories",
                                subtitle = "${uiState.articles.size} live articles from Uganda & around the world"
                            )
                        }

                        items(remainingArticles.distinctBy { it.id }, key = { it.id }) { article ->
                            val isExpanded = article.id in uiState.expandedArticleIds
                            val isLoadingFull = article.id in uiState.loadingFullArticleIds
                            val resolvedFullText = uiState.fullTextByArticleId[article.id]
                                ?: article.fullText.ifBlank { article.summary }

                            NewsArticleRowCard(
                                article = article,
                                isExpanded = isExpanded,
                                isLoadingFullText = isLoadingFull,
                                resolvedFullText = resolvedFullText,
                                onToggleExpand = { onToggleExpandArticle(article) },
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
private fun NewsHeaderBanner(
    ugandaCount: Int,
    totalCount: Int,
    lastUpdatedMillis: Long,
    isRefreshing: Boolean,
    onRefresh: () -> Unit
) {
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp),
        shape = MaterialTheme.shapes.medium,
        color = MaterialTheme.colorScheme.surfaceVariant,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.35f))
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 14.dp, end = 6.dp, top = 6.dp, bottom = 6.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = "Daily Newsroom",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Surface(
                        shape = RoundedCornerShape(4.dp),
                        color = EmeraldMatch.copy(alpha = 0.16f),
                        border = BorderStroke(1.dp, EmeraldMatch.copy(alpha = 0.5f))
                    ) {
                        Text(
                            text = "LIVE",
                            style = MaterialTheme.typography.labelSmall,
                            fontSize = 9.sp,
                            fontWeight = FontWeight.ExtraBold,
                            color = EmeraldMatch,
                            modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp)
                        )
                    }
                }
                val refreshedLabel = if (lastUpdatedMillis > 0L) {
                    NewsRepository.formatRelativeTime(lastUpdatedMillis)
                } else {
                    "Live RSS"
                }
                Text(
                    text = "$ugandaCount UG • $totalCount stories • $refreshedLabel",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            IconButton(
                onClick = onRefresh,
                enabled = !isRefreshing,
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .testTag("news_refresh_button")
            ) {
                if (isRefreshing) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(18.dp),
                        strokeWidth = 2.dp,
                        color = MaterialTheme.colorScheme.primary
                    )
                } else {
                    Icon(
                        imageVector = FontAwesomeIcons.Solid.SyncAlt,
                        contentDescription = "Refresh news",
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(15.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun LeadNewsCard(
    article: NewsArticle,
    isExpanded: Boolean,
    isLoadingFullText: Boolean,
    resolvedFullText: String,
    onToggleExpand: () -> Unit,
    modifier: Modifier = Modifier
) {
    Card(
        modifier = modifier
            .fillMaxWidth()
            .animateContentSize()
            .testTag("news_lead_card_${article.id}")
            .clickable { onToggleExpand() },
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
        border = BorderStroke(
            width = if (isExpanded) 1.5.dp else 1.dp,
            color = MaterialTheme.colorScheme.primary.copy(alpha = if (isExpanded) 0.75f else 0.42f)
        )
    ) {
        Column {
            if (!article.imageUrl.isNullOrBlank()) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(172.dp)
                        .background(MaterialTheme.colorScheme.surfaceContainer)
                ) {
                    SubcomposeAsyncImage(
                        model = article.imageUrl,
                        contentDescription = article.title,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize(),
                        loading = { ShimmerBox(Modifier.fillMaxSize()) },
                        error = { NewsImageFallback(article.sourceName) }
                    )
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(
                                Brush.verticalGradient(
                                    colors = listOf(
                                        Color.Transparent,
                                        MaterialTheme.colorScheme.background.copy(alpha = 0.65f)
                                    )
                                )
                            )
                    )
                    Row(
                        modifier = Modifier
                            .align(Alignment.TopStart)
                            .padding(12.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        if (article.isUgandaFocus) {
                            UgandaBadge()
                        }
                        SourcePill(article.sourceName)
                    }
                }
            }

            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                if (article.imageUrl.isNullOrBlank()) {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        if (article.isUgandaFocus) {
                            UgandaBadge()
                        }
                        SourcePill(article.sourceName)
                    }
                }

                Text(
                    text = article.title,
                    fontFamily = EditorialSerifFontFamily,
                    style = MaterialTheme.typography.headlineSmall,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = if (isExpanded) Int.MAX_VALUE else 3,
                    overflow = if (isExpanded) TextOverflow.Clip else TextOverflow.Ellipsis
                )

                if (isExpanded) {
                    ExpandedArticleBody(
                        resolvedFullText = resolvedFullText,
                        fallbackSummary = article.summary,
                        isLoadingFullText = isLoadingFullText
                    )
                } else if (article.summary.isNotBlank()) {
                    Text(
                        text = article.summary,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 3,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = NewsRepository.formatRelativeTime(article.publishedAtMillis),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.primary
                    )

                    if (isExpanded) {
                        OutlinedButton(
                            onClick = onToggleExpand,
                            shape = MaterialTheme.shapes.small,
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.65f)),
                            contentPadding = PaddingValues(horizontal = 14.dp),
                            modifier = Modifier
                                .height(48.dp)
                                .testTag("news_show_less_${article.id}")
                        ) {
                            Text("Show less")
                            Spacer(modifier = Modifier.width(6.dp))
                            Icon(
                                imageVector = FontAwesomeIcons.Solid.ChevronUp,
                                contentDescription = null,
                                modifier = Modifier.size(12.dp)
                            )
                        }
                    } else {
                        Button(
                            onClick = onToggleExpand,
                            colors = ButtonDefaults.buttonColors(
                                containerColor = MaterialTheme.colorScheme.primary,
                                contentColor = MaterialTheme.colorScheme.onPrimary
                            ),
                            shape = MaterialTheme.shapes.small,
                            contentPadding = PaddingValues(horizontal = 14.dp),
                            modifier = Modifier
                                .height(48.dp)
                                .testTag("news_read_more_${article.id}")
                        ) {
                            Text("Read more")
                            Spacer(modifier = Modifier.width(6.dp))
                            Icon(
                                imageVector = FontAwesomeIcons.Solid.ChevronDown,
                                contentDescription = null,
                                modifier = Modifier.size(12.dp)
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun NewsArticleRowCard(
    article: NewsArticle,
    isExpanded: Boolean,
    isLoadingFullText: Boolean,
    resolvedFullText: String,
    onToggleExpand: () -> Unit,
    modifier: Modifier = Modifier
) {
    Card(
        modifier = modifier
            .fillMaxWidth()
            .animateContentSize()
            .testTag("news_article_${article.id}")
            .clickable { onToggleExpand() },
        shape = MaterialTheme.shapes.medium,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
        border = BorderStroke(
            width = if (isExpanded) 1.5.dp else 1.dp,
            color = if (isExpanded) {
                MaterialTheme.colorScheme.primary.copy(alpha = 0.65f)
            } else {
                MaterialTheme.colorScheme.outlineVariant
            }
        )
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            if (isExpanded && !article.imageUrl.isNullOrBlank()) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(176.dp)
                        .clip(MaterialTheme.shapes.small)
                        .background(MaterialTheme.colorScheme.surfaceContainer)
                ) {
                    SubcomposeAsyncImage(
                        model = article.imageUrl,
                        contentDescription = article.title,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize(),
                        loading = { ShimmerBox(Modifier.fillMaxSize()) },
                        error = { NewsImageFallback(article.sourceName) }
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.Top
            ) {
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        if (article.isUgandaFocus) {
                            UgandaBadge()
                        }
                        Surface(
                            shape = RoundedCornerShape(6.dp),
                            color = MaterialTheme.colorScheme.surfaceContainer
                        ) {
                            Text(
                                text = article.sourceName,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.primary,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp)
                            )
                        }
                        Text(
                            text = NewsRepository.formatRelativeTime(article.publishedAtMillis),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1
                        )
                    }

                    Text(
                        text = article.title,
                        fontFamily = if (isExpanded) EditorialSerifFontFamily else null,
                        style = if (isExpanded) MaterialTheme.typography.titleLarge else MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = if (isExpanded) Int.MAX_VALUE else 3,
                        overflow = if (isExpanded) TextOverflow.Clip else TextOverflow.Ellipsis
                    )

                    if (!isExpanded && article.summary.isNotBlank()) {
                        Text(
                            text = article.summary,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 3,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                if (!isExpanded && !article.imageUrl.isNullOrBlank()) {
                    Box(
                        modifier = Modifier
                            .size(88.dp)
                            .clip(MaterialTheme.shapes.small)
                            .background(MaterialTheme.colorScheme.surfaceContainer)
                    ) {
                        SubcomposeAsyncImage(
                            model = article.imageUrl,
                            contentDescription = article.title,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize(),
                            loading = { ShimmerBox(Modifier.fillMaxSize()) },
                            error = { NewsImageFallback(article.sourceName) }
                        )
                    }
                }
            }

            if (isExpanded) {
                ExpandedArticleBody(
                    resolvedFullText = resolvedFullText,
                    fallbackSummary = article.summary,
                    isLoadingFullText = isLoadingFullText
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End,
                verticalAlignment = Alignment.CenterVertically
            ) {
                TextButton(
                    onClick = onToggleExpand,
                    contentPadding = PaddingValues(horizontal = 10.dp),
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .testTag(
                            if (isExpanded) "news_show_less_${article.id}" else "news_read_more_${article.id}"
                        )
                ) {
                    Text(
                        text = if (isExpanded) "Show less" else "Read more",
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.primary
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Icon(
                        imageVector = if (isExpanded) {
                            FontAwesomeIcons.Solid.ChevronUp
                        } else {
                            FontAwesomeIcons.Solid.ChevronDown
                        },
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(11.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun ExpandedArticleBody(
    resolvedFullText: String,
    fallbackSummary: String,
    isLoadingFullText: Boolean
) {
    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.7f))

        if (isLoadingFullText) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.padding(vertical = 6.dp)
            ) {
                CircularProgressIndicator(
                    modifier = Modifier.size(16.dp),
                    strokeWidth = 2.dp,
                    color = MaterialTheme.colorScheme.primary
                )
                Text(
                    text = "Loading full story…",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.primary
                )
            }
        }

        val displayBody = resolvedFullText.ifBlank { fallbackSummary }
        val paragraphs = displayBody
            .split("\n\n")
            .map { it.trim() }
            .filter { it.isNotBlank() }

        if (paragraphs.isEmpty() && !isLoadingFullText) {
            Text(
                text = "Full article text is unavailable for this media dispatch.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        } else {
            paragraphs.forEach { paragraph ->
                Text(
                    text = paragraph,
                    style = MaterialTheme.typography.bodyMedium.copy(
                        fontSize = 15.sp,
                        lineHeight = 23.sp
                    ),
                    color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.92f)
                )
            }
        }
    }
}

@Composable
private fun UgandaBadge() {
    Surface(
        shape = RoundedCornerShape(6.dp),
        color = MaterialTheme.colorScheme.tertiaryContainer,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.tertiary.copy(alpha = 0.55f))
    ) {
        Text(
            text = "UG",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onTertiaryContainer,
            fontWeight = FontWeight.Bold,
            modifier = Modifier.padding(horizontal = 6.dp, vertical = 3.dp)
        )
    }
}

@Composable
private fun SourcePill(sourceName: String) {
    Surface(
        shape = RoundedCornerShape(6.dp),
        color = MaterialTheme.colorScheme.background.copy(alpha = 0.88f),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    ) {
        Text(
            text = sourceName,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurface,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
        )
    }
}

@Composable
private fun NewsImageFallback(sourceName: String) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(
                Brush.linearGradient(
                    colors = listOf(
                        MaterialTheme.colorScheme.surfaceContainer,
                        MaterialTheme.colorScheme.surfaceVariant
                    )
                )
            ),
        contentAlignment = Alignment.Center
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(4.dp),
            modifier = Modifier.padding(6.dp)
        ) {
            Icon(
                imageVector = FontAwesomeIcons.Solid.Newspaper,
                contentDescription = sourceName,
                tint = MaterialTheme.colorScheme.primary.copy(alpha = 0.8f),
                modifier = Modifier.size(20.dp)
            )
        }
    }
}

@Composable
private fun NewsSkeleton(modifier: Modifier = Modifier) {
    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        item {
            ShimmerBox(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(104.dp)
                    .clip(MaterialTheme.shapes.large)
            )
        }
        item {
            ShimmerBox(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(220.dp)
                    .clip(MaterialTheme.shapes.large)
            )
        }
        items(4) {
            ShimmerBox(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(96.dp)
                    .clip(MaterialTheme.shapes.medium)
            )
        }
    }
}

private enum class LiveBroadcastFilter(val label: String) {
    ALL("All Live"),
    UGANDA("Uganda FTA"),
    AFRICA("Africa & EA"),
    WORLD("World News"),
    SPORTS_ENT("Sports & Ent.")
}

@Composable
private fun LiveNewsBroadcastsSection(
    broadcasts: List<LiveNewsBroadcast>,
    onWatchBroadcast: (LiveNewsBroadcast) -> Unit,
    modifier: Modifier = Modifier
) {
    val ugandaStations = remember(broadcasts) {
        broadcasts.filter { LiveNewsBroadcastRepository.isUgandaBroadcast(it) }
    }
    val africaStations = remember(broadcasts) {
        broadcasts.filter { LiveNewsBroadcastRepository.isAfricanRegionBroadcast(it) }
    }
    val sportsEntStations = remember(broadcasts) {
        broadcasts.filter {
            !LiveNewsBroadcastRepository.isUgandaBroadcast(it) &&
                LiveNewsBroadcastRepository.isSportsOrEntertainmentBroadcast(it)
        }
    }
    val worldNewsStations = remember(broadcasts) {
        broadcasts.filterNot {
            LiveNewsBroadcastRepository.isAfricanRegionBroadcast(it) ||
                LiveNewsBroadcastRepository.isSportsOrEntertainmentBroadcast(it)
        }
    }

    var channelFilter by remember { mutableStateOf(LiveBroadcastFilter.ALL) }
    var showExpandedGrid by remember { mutableStateOf(false) }

    val effectiveFilter = when {
        channelFilter == LiveBroadcastFilter.UGANDA && ugandaStations.isEmpty() -> LiveBroadcastFilter.ALL
        channelFilter == LiveBroadcastFilter.AFRICA && africaStations.isEmpty() -> LiveBroadcastFilter.ALL
        channelFilter == LiveBroadcastFilter.WORLD && worldNewsStations.isEmpty() -> LiveBroadcastFilter.ALL
        channelFilter == LiveBroadcastFilter.SPORTS_ENT && sportsEntStations.isEmpty() -> LiveBroadcastFilter.ALL
        else -> channelFilter
    }
    val visibleBroadcasts = remember(
        effectiveFilter,
        broadcasts,
        ugandaStations,
        africaStations,
        worldNewsStations,
        sportsEntStations
    ) {
        when (effectiveFilter) {
            LiveBroadcastFilter.ALL -> broadcasts
            LiveBroadcastFilter.UGANDA -> ugandaStations
            LiveBroadcastFilter.AFRICA -> africaStations
            LiveBroadcastFilter.WORLD -> worldNewsStations
            LiveBroadcastFilter.SPORTS_ENT -> sportsEntStations
        }.distinctBy { it.id }
    }
    val internationalCount = broadcasts.size - ugandaStations.size

    Column(
        modifier = modifier
            .fillMaxWidth()
            .animateContentSize(),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(end = 12.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(modifier = Modifier.weight(1f)) {
                SectionHeader(
                    title = "Uganda & World Live TV (Free-to-Air)",
                    subtitle = "${ugandaStations.size} Ugandan & $internationalCount African/global live TV • In-app PiP"
                )
            }
            TextButton(
                onClick = { showExpandedGrid = !showExpandedGrid },
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .testTag("live_tv_expand_toggle")
            ) {
                Text(
                    text = if (showExpandedGrid) "Carousel" else "All (${visibleBroadcasts.size})",
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.Bold,
                    color = AmberPrimary
                )
                Spacer(modifier = Modifier.width(4.dp))
                Icon(
                    imageVector = if (showExpandedGrid) {
                        FontAwesomeIcons.Solid.ChevronUp
                    } else {
                        FontAwesomeIcons.Solid.ChevronDown
                    },
                    contentDescription = if (showExpandedGrid) "Collapse channel grid" else "Show all live channels",
                    tint = AmberPrimary,
                    modifier = Modifier.size(12.dp)
                )
            }
        }

        LazyRow(
            contentPadding = PaddingValues(horizontal = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            val tabs = listOf(
                LiveBroadcastFilter.ALL to broadcasts.size,
                LiveBroadcastFilter.UGANDA to ugandaStations.size,
                LiveBroadcastFilter.AFRICA to africaStations.size,
                LiveBroadcastFilter.WORLD to worldNewsStations.size,
                LiveBroadcastFilter.SPORTS_ENT to sportsEntStations.size
            ).filter { it.second > 0 }
            items(tabs, key = { it.first.name }) { (filter, count) ->
                val selected = effectiveFilter == filter
                FilterChip(
                    selected = selected,
                    onClick = { channelFilter = filter },
                    label = {
                        Text(
                            text = "${filter.label} ($count)",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium
                        )
                    },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = if (filter == LiveBroadcastFilter.UGANDA) AmberPrimary else MaterialTheme.colorScheme.primary,
                        selectedLabelColor = if (filter == LiveBroadcastFilter.UGANDA) Color.Black else MaterialTheme.colorScheme.onPrimary
                    ),
                    modifier = Modifier.testTag("live_tv_filter_${filter.name.lowercase()}")
                )
            }
        }

        if (showExpandedGrid) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                visibleBroadcasts.chunked(2).forEach { rowItems ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        rowItems.forEach { broadcast ->
                            LiveBroadcastChannelCard(
                                broadcast = broadcast,
                                onWatchBroadcast = onWatchBroadcast,
                                compact = true,
                                modifier = Modifier.weight(1f)
                            )
                        }
                        if (rowItems.size == 1) {
                            Spacer(modifier = Modifier.weight(1f))
                        }
                    }
                }
            }
        } else {
            LazyRow(
                contentPadding = PaddingValues(horizontal = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                items(visibleBroadcasts.distinctBy { it.id }, key = { it.id }) { broadcast ->
                    LiveBroadcastChannelCard(
                        broadcast = broadcast,
                        onWatchBroadcast = onWatchBroadcast,
                        compact = false,
                        modifier = Modifier.width(246.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun LiveBroadcastChannelCard(
    broadcast: LiveNewsBroadcast,
    onWatchBroadcast: (LiveNewsBroadcast) -> Unit,
    compact: Boolean = false,
    modifier: Modifier = Modifier
) {
    val isUgandaStation = LiveNewsBroadcastRepository.isUgandaBroadcast(broadcast)
    val isAfricaStation = !isUgandaStation && LiveNewsBroadcastRepository.isAfricanRegionBroadcast(broadcast)
    Card(
        modifier = modifier
            .clickable { onWatchBroadcast(broadcast) }
            .testTag("live_news_card_${broadcast.id}"),
        shape = MaterialTheme.shapes.medium,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
        border = BorderStroke(
            1.2.dp,
            if (isUgandaStation) AmberPrimary.copy(alpha = 0.72f)
            else if (broadcast.liveNow) EmeraldMatch.copy(alpha = 0.7f)
            else MaterialTheme.colorScheme.outlineVariant
        )
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(11.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = MaterialTheme.colorScheme.primaryContainer,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.4f)),
                    modifier = Modifier.weight(1f, fill = false)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                    ) {
                        Icon(
                            imageVector = FontAwesomeIcons.Solid.BroadcastTower,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(11.dp)
                        )
                        Spacer(modifier = Modifier.width(5.dp))
                        Text(
                            text = broadcast.broadcasterName.ifBlank { "Live News" },
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.primary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                if (broadcast.liveNow) {
                    Spacer(modifier = Modifier.width(6.dp))
                    Surface(
                        shape = RoundedCornerShape(6.dp),
                        color = EmeraldMatch
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 3.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(6.dp)
                                    .background(Color.White, CircleShape)
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(
                                text = "LIVE",
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Black,
                                color = Color.Black
                            )
                        }
                    }
                }
            }

            Text(
                text = broadcast.title,
                style = if (compact) MaterialTheme.typography.titleSmall else MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )

            Text(
                text = broadcast.description.ifBlank { "Official free-to-air international live broadcast." },
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                    modifier = Modifier.weight(1f, fill = false)
                ) {
                    Surface(
                        shape = RoundedCornerShape(4.dp),
                        color = MaterialTheme.colorScheme.surface,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                    ) {
                        Text(
                            text = if (compact) broadcast.qualityLabel.substringBefore(" ") else broadcast.qualityLabel,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                        )
                    }
                    if (isUgandaStation || isAfricaStation) {
                        Surface(
                            shape = RoundedCornerShape(4.dp),
                            color = AmberPrimary.copy(alpha = 0.16f),
                            border = BorderStroke(1.dp, AmberPrimary.copy(alpha = 0.5f))
                        ) {
                            Text(
                                text = when {
                                    isUgandaStation && compact -> "UG FTA"
                                    isUgandaStation -> "UGANDA FTA"
                                    compact -> "AFRICA"
                                    else -> "AFRICA TV"
                                },
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold,
                                color = AmberPrimary,
                                maxLines = 1,
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.width(4.dp))

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Icon(
                        imageVector = FontAwesomeIcons.Solid.Play,
                        contentDescription = null,
                        tint = EmeraldMatch,
                        modifier = Modifier.size(10.dp)
                    )
                    Text(
                        text = if (compact) "Watch" else "Watch Stream",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Bold,
                        color = EmeraldMatch,
                        maxLines = 1
                    )
                }
            }
        }
    }
}

