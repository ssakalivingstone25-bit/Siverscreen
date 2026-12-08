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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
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
import androidx.compose.material3.RangeSlider
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.model.GenreItem
import com.example.model.PublishedMovie
import com.example.model.SearchFilterState
import com.example.model.SortOption
import com.example.model.UiState
import com.example.ui.components.ErrorStateCard
import com.example.ui.components.PublishedMoviePosterCard
import com.example.ui.components.ShimmerBox
import com.example.ui.components.SilverScreenEmptyStateCard
import com.example.ui.components.SilverScreenPageHeader
import com.example.ui.components.SilverScreenPrimaryButton
import com.example.ui.components.WrappingFlowRow
import com.example.ui.theme.CardSurface
import com.example.ui.theme.CharcoalBorder
import com.example.ui.theme.ElevatedSurface
import com.example.ui.theme.GoldContainer
import com.example.ui.theme.PrimaryBackground
import com.example.ui.theme.PrimaryGold
import com.example.ui.theme.PrimaryText
import com.example.ui.theme.SecondaryBackground
import com.example.ui.theme.SecondaryText
import com.example.ui.viewmodel.SearchUiModel
import compose.icons.FontAwesomeIcons
import compose.icons.fontawesomeicons.Solid
import compose.icons.fontawesomeicons.solid.Film
import compose.icons.fontawesomeicons.solid.MicrophoneAlt
import compose.icons.fontawesomeicons.solid.Search
import compose.icons.fontawesomeicons.solid.SlidersH
import compose.icons.fontawesomeicons.solid.Star
import compose.icons.fontawesomeicons.solid.Times
import java.util.Locale
import kotlin.math.roundToInt

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SearchFilterScreen(
    filterState: SearchFilterState,
    uiState: UiState<SearchUiModel>,
    onQueryChange: (String) -> Unit,
    onToggleQuickGenre: (Int) -> Unit,
    onApplyFilters: (SearchFilterState) -> Unit,
    onClearFilters: () -> Unit,
    onMovieClick: (PublishedMovie) -> Unit,
    onToggleFavorite: (PublishedMovie, Boolean) -> Unit,
    onRetry: () -> Unit,
    modifier: Modifier = Modifier
) {
    var showFilterSheet by remember { mutableStateOf(false) }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(PrimaryBackground)
    ) {
        SilverScreenPageHeader(
            title = "Search",
            subtitle = "Movies, series & VJ-narrated releases",
            modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 4.dp)
        )

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 16.dp, end = 16.dp, top = 6.dp, bottom = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            OutlinedTextField(
                value = filterState.query,
                onValueChange = onQueryChange,
                placeholder = {
                    Text(
                        text = stringResource(R.string.search_placeholder),
                        color = SecondaryText,
                        maxLines = 1
                    )
                },
                leadingIcon = {
                    Icon(
                        imageVector = FontAwesomeIcons.Solid.Search,
                        contentDescription = "Search",
                        tint = PrimaryGold,
                        modifier = Modifier.size(16.dp)
                    )
                },
                trailingIcon = {
                    if (filterState.query.isNotEmpty()) {
                        IconButton(
                            onClick = { onQueryChange("") },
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
                    focusedBorderColor = PrimaryGold,
                    unfocusedBorderColor = CharcoalBorder,
                    focusedContainerColor = CardSurface,
                    unfocusedContainerColor = CardSurface,
                    focusedTextColor = PrimaryText,
                    unfocusedTextColor = PrimaryText,
                    cursorColor = PrimaryGold
                ),
                modifier = Modifier
                    .weight(1f)
                    .testTag("search_query_input")
            )

            Surface(
                shape = RoundedCornerShape(14.dp),
                color = if (filterState.activeFilterCount > 0) GoldContainer else CardSurface,
                border = BorderStroke(
                    1.dp,
                    if (filterState.activeFilterCount > 0) PrimaryGold else CharcoalBorder
                )
            ) {
                IconButton(
                    onClick = { showFilterSheet = true },
                    modifier = Modifier
                        .size(54.dp)
                        .testTag("open_filters_button")
                ) {
                    BadgedBox(
                        badge = {
                            if (filterState.activeFilterCount > 0) {
                                Badge(
                                    containerColor = PrimaryGold,
                                    contentColor = PrimaryBackground
                                ) {
                                    Text(
                                        text = "${filterState.activeFilterCount}",
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                            }
                        }
                    ) {
                        Icon(
                            imageVector = FontAwesomeIcons.Solid.SlidersH,
                            contentDescription = "Search Filters",
                            tint = if (filterState.activeFilterCount > 0) PrimaryGold else PrimaryText,
                            modifier = Modifier.size(17.dp)
                        )
                    }
                }
            }
        }

        val genres = (uiState as? UiState.Success)?.data?.genres.orEmpty()
        if (genres.isNotEmpty()) {
            LazyRow(
                contentPadding = PaddingValues(horizontal = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                items(genres.distinctBy { it.id }, key = { it.id }) { genre ->
                    val selected = genre.id in filterState.selectedGenreIds
                    FilterChip(
                        selected = selected,
                        onClick = { onToggleQuickGenre(genre.id) },
                        label = {
                            Text(
                                text = genre.name,
                                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium
                            )
                        },
                        border = FilterChipDefaults.filterChipBorder(
                            enabled = true,
                            selected = selected,
                            borderColor = CharcoalBorder,
                            selectedBorderColor = PrimaryGold
                        ),
                        colors = FilterChipDefaults.filterChipColors(
                            containerColor = CardSurface,
                            labelColor = SecondaryText,
                            selectedContainerColor = PrimaryGold,
                            selectedLabelColor = PrimaryBackground
                        )
                    )
                }
            }
        }

        if (filterState.activeFilterCount > 0) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 6.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.weight(1f)
                ) {
                    Text(
                        text = filterState.sortOption.label,
                        style = MaterialTheme.typography.bodySmall,
                        color = PrimaryGold,
                        fontWeight = FontWeight.SemiBold
                    )
                    if (filterState.minRating > 0f) {
                        Text(
                            text = " • ${String.format(Locale.US, "%.1f+", filterState.minRating)} ",
                            style = MaterialTheme.typography.bodySmall,
                            color = PrimaryGold
                        )
                        Icon(
                            imageVector = FontAwesomeIcons.Solid.Star,
                            contentDescription = null,
                            tint = PrimaryGold,
                            modifier = Modifier.size(11.dp)
                        )
                    }
                    val suffix = buildString {
                        if (filterState.minYear > 1980 || filterState.maxYear < 2026) {
                            append(" • ${filterState.minYear}-${filterState.maxYear}")
                        }
                        if (filterState.onlyVjPicks) {
                            append(" • VJ Narrated")
                        }
                    }
                    if (suffix.isNotEmpty()) {
                        Text(
                            text = suffix,
                            style = MaterialTheme.typography.bodySmall,
                            color = PrimaryGold
                        )
                    }
                }
                TextButton(onClick = onClearFilters) {
                    Text(stringResource(R.string.action_clear_filters), color = PrimaryGold)
                }
            }
        } else {
            Spacer(modifier = Modifier.height(6.dp))
        }

        when (uiState) {
            is UiState.Loading -> {
                LazyVerticalGrid(
                    columns = GridCells.Adaptive(minSize = 152.dp),
                    contentPadding = PaddingValues(16.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                    modifier = Modifier.fillMaxSize()
                ) {
                    items(6) {
                        ShimmerBox(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(250.dp)
                                .clip(RoundedCornerShape(16.dp))
                        )
                    }
                }
            }
            is UiState.Error -> ErrorStateCard(
                message = uiState.message,
                onRetry = onRetry,
                modifier = Modifier.weight(1f)
            )
            is UiState.Success -> {
                val results = uiState.data.results
                if (results.isEmpty()) {
                    val hasActiveQueryOrFilters = filterState.query.isNotBlank() || filterState.activeFilterCount > 0
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(24.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        SilverScreenEmptyStateCard(
                            icon = if (hasActiveQueryOrFilters) FontAwesomeIcons.Solid.Search else FontAwesomeIcons.Solid.Film,
                            title = if (hasActiveQueryOrFilters) "No matching movies found" else "No movies uploaded yet",
                            description = if (hasActiveQueryOrFilters) {
                                "Try widening your search, minimum rating, or genre filters."
                            } else {
                                "Published movies will appear here immediately for search and filtering."
                            },
                            actionLabel = if (hasActiveQueryOrFilters) stringResource(R.string.action_clear_filters) else null,
                            onAction = if (hasActiveQueryOrFilters) {
                                {
                                    onQueryChange("")
                                    onClearFilters()
                                }
                            } else null
                        )
                    }
                } else {
                    LazyVerticalGrid(
                        columns = GridCells.Adaptive(minSize = 152.dp),
                        contentPadding = PaddingValues(16.dp),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        verticalArrangement = Arrangement.spacedBy(14.dp),
                        modifier = Modifier.fillMaxSize()
                    ) {
                        items(results.distinctBy { it.id }, key = { it.id }) { movie ->
                            val isFav = movie.id in uiState.data.favoriteMovieIds
                            PublishedMoviePosterCard(
                                movie = movie,
                                seriesSummary = uiState.data.seriesSummariesByMovieId[movie.id],
                                ratingStats = uiState.data.ratingStatsByMovieId[movie.id],
                                isFavorite = isFav,
                                onMovieClick = onMovieClick,
                                onToggleFavorite = onToggleFavorite
                            )
                        }
                    }
                }
            }
        }
    }

    if (showFilterSheet) {
        val genres = (uiState as? UiState.Success)?.data?.genres.orEmpty()
        DetailedFilterModalSheet(
            initialState = filterState,
            genres = genres,
            onDismiss = { showFilterSheet = false },
            onApply = { updated ->
                showFilterSheet = false
                onApplyFilters(updated)
            }
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun DetailedFilterModalSheet(
    initialState: SearchFilterState,
    genres: List<GenreItem>,
    onDismiss: () -> Unit,
    onApply: (SearchFilterState) -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var draft by remember(initialState) { mutableStateOf(initialState) }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = SecondaryBackground,
        contentColor = PrimaryText
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(18.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Filter & Sort",
                    style = MaterialTheme.typography.headlineMedium,
                    color = PrimaryText
                )
                TextButton(
                    onClick = { draft = SearchFilterState(query = draft.query) }
                ) {
                    Text(stringResource(R.string.action_clear_filters), color = PrimaryGold)
                }
            }

            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = "Sort Movies By",
                    style = MaterialTheme.typography.titleSmall,
                    color = PrimaryText
                )
                WrappingFlowRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalSpacing = 8.dp,
                    verticalSpacing = 8.dp
                ) {
                    SortOption.entries.forEach { option ->
                        val selected = draft.sortOption == option
                        FilterChip(
                            selected = selected,
                            onClick = { draft = draft.copy(sortOption = option) },
                            label = { Text(option.label) },
                            border = FilterChipDefaults.filterChipBorder(
                                enabled = true,
                                selected = selected,
                                borderColor = CharcoalBorder,
                                selectedBorderColor = PrimaryGold
                            ),
                            colors = FilterChipDefaults.filterChipColors(
                                containerColor = CardSurface,
                                labelColor = SecondaryText,
                                selectedContainerColor = PrimaryGold,
                                selectedLabelColor = PrimaryBackground
                            )
                        )
                    }
                }
            }

            HorizontalDivider(color = CharcoalBorder)

            Column {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = "Minimum Viewer Rating",
                        style = MaterialTheme.typography.titleSmall,
                        color = PrimaryText
                    )
                    if (draft.minRating == 0f) {
                        Text(
                            text = "Any",
                            style = MaterialTheme.typography.labelLarge,
                            color = PrimaryGold
                        )
                    } else {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                text = String.format(Locale.US, "%.1f", draft.minRating),
                                style = MaterialTheme.typography.labelLarge,
                                color = PrimaryGold
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                            Icon(
                                imageVector = FontAwesomeIcons.Solid.Star,
                                contentDescription = null,
                                tint = PrimaryGold,
                                modifier = Modifier.size(13.dp)
                            )
                        }
                    }
                }
                Slider(
                    value = draft.minRating,
                    onValueChange = {
                        val snapped = (it * 2f).roundToInt() / 2f
                        draft = draft.copy(minRating = snapped)
                    },
                    valueRange = 0f..5f,
                    colors = SliderDefaults.colors(
                        thumbColor = PrimaryGold,
                        activeTrackColor = PrimaryGold,
                        inactiveTrackColor = ElevatedSurface
                    )
                )
            }

            Column {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = "Release Year Range",
                        style = MaterialTheme.typography.titleSmall,
                        color = PrimaryText
                    )
                    Text(
                        text = "${draft.minYear} – ${draft.maxYear}",
                        style = MaterialTheme.typography.labelLarge,
                        color = PrimaryGold
                    )
                }
                RangeSlider(
                    value = draft.minYear.toFloat()..draft.maxYear.toFloat(),
                    onValueChange = { range ->
                        draft = draft.copy(
                            minYear = range.start.roundToInt(),
                            maxYear = range.endInclusive.roundToInt()
                        )
                    },
                    valueRange = 1980f..2026f,
                    colors = SliderDefaults.colors(
                        thumbColor = PrimaryGold,
                        activeTrackColor = PrimaryGold,
                        inactiveTrackColor = ElevatedSurface
                    )
                )
            }

            Surface(
                shape = RoundedCornerShape(14.dp),
                color = CardSurface,
                border = BorderStroke(1.dp, CharcoalBorder)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 10.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(
                            imageVector = FontAwesomeIcons.Solid.MicrophoneAlt,
                            contentDescription = null,
                            tint = PrimaryGold,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(12.dp))
                        Column {
                            Text(
                                text = "VJ Narrated Only",
                                style = MaterialTheme.typography.titleSmall,
                                color = PrimaryText
                            )
                            Text(
                                text = "Limit results to movies with a VJ narrator",
                                style = MaterialTheme.typography.bodySmall,
                                color = SecondaryText
                            )
                        }
                    }
                    Switch(
                        checked = draft.onlyVjPicks,
                        onCheckedChange = { draft = draft.copy(onlyVjPicks = it) },
                        colors = SwitchDefaults.colors(
                            checkedThumbColor = PrimaryBackground,
                            checkedTrackColor = PrimaryGold
                        )
                    )
                }
            }

            if (genres.isNotEmpty()) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = "Genres",
                        style = MaterialTheme.typography.titleSmall,
                        color = PrimaryText
                    )
                    WrappingFlowRow(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalSpacing = 8.dp,
                        verticalSpacing = 8.dp
                    ) {
                        genres.forEach { genre ->
                            val selected = genre.id in draft.selectedGenreIds
                            FilterChip(
                                selected = selected,
                                onClick = {
                                    val updated = if (selected) {
                                        draft.selectedGenreIds - genre.id
                                    } else {
                                        draft.selectedGenreIds + genre.id
                                    }
                                    draft = draft.copy(selectedGenreIds = updated)
                                },
                                label = { Text(genre.name) },
                                border = FilterChipDefaults.filterChipBorder(
                                    enabled = true,
                                    selected = selected,
                                    borderColor = CharcoalBorder,
                                    selectedBorderColor = PrimaryGold
                                ),
                                colors = FilterChipDefaults.filterChipColors(
                                    containerColor = CardSurface,
                                    labelColor = SecondaryText,
                                    selectedContainerColor = PrimaryGold,
                                    selectedLabelColor = PrimaryBackground
                                )
                            )
                        }
                    }
                }
            }

            SilverScreenPrimaryButton(
                text = stringResource(R.string.action_apply_filters),
                onClick = { onApply(draft) },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(52.dp)
                    .testTag("apply_filters_button")
            )

            Spacer(modifier = Modifier.height(16.dp))
        }
    }
}
