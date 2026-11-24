package com.example.ui.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.repository.NewsRepository
import com.example.model.NewsArticle
import com.example.model.NewsCategory
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class NewsUiState(
    val isLoading: Boolean = true,
    val isRefreshing: Boolean = false,
    val selectedCategory: NewsCategory = NewsCategory.ALL,
    val searchQuery: String = "",
    val articles: List<NewsArticle> = emptyList(),
    val expandedArticleIds: Set<String> = emptySet(),
    val loadingFullArticleIds: Set<String> = emptySet(),
    val fullTextByArticleId: Map<String, String> = emptyMap(),
    val totalCount: Int = 0,
    val ugandaCount: Int = 0,
    val lastUpdatedMillis: Long = 0L,
    val errorMessage: String? = null
)

class NewsViewModel(
    private val newsRepository: NewsRepository = NewsRepository()
) : ViewModel() {

    private val _allArticles = MutableStateFlow<List<NewsArticle>>(emptyList())
    private val _selectedCategory = MutableStateFlow(NewsCategory.ALL)
    private val _searchQuery = MutableStateFlow("")
    private val _isLoading = MutableStateFlow(true)
    private val _isRefreshing = MutableStateFlow(false)
    private val _lastUpdatedMillis = MutableStateFlow(0L)
    private val _errorMessage = MutableStateFlow<String?>(null)
    private val _expandedArticleIds = MutableStateFlow<Set<String>>(emptySet())
    private val _loadingFullArticleIds = MutableStateFlow<Set<String>>(emptySet())
    private val _fullTextByArticleId = MutableStateFlow<Map<String, String>>(emptyMap())

    private val _events = MutableSharedFlow<String>(extraBufferCapacity = 4)
    val events: SharedFlow<String> = _events.asSharedFlow()

    private val statusFlow = combine(
        _isLoading,
        _isRefreshing,
        _lastUpdatedMillis,
        _errorMessage
    ) { isLoading, isRefreshing, lastUpdated, error ->
        NewsStatusSnapshot(isLoading, isRefreshing, lastUpdated, error)
    }

    private val expansionFlow = combine(
        _expandedArticleIds,
        _loadingFullArticleIds,
        _fullTextByArticleId
    ) { expandedIds, loadingIds, fullTextMap ->
        NewsExpansionSnapshot(expandedIds, loadingIds, fullTextMap)
    }

    val uiState: StateFlow<NewsUiState> = combine(
        _allArticles,
        _selectedCategory,
        _searchQuery,
        statusFlow,
        expansionFlow
    ) { all, category, query, status, expansion ->
        val filteredByCategory = when (category) {
            NewsCategory.ALL -> all
            NewsCategory.UGANDA -> all.filter { it.isUgandaFocus || it.category == NewsCategory.UGANDA }
            else -> all.filter { it.category == category }
        }
        val trimmedQuery = query.trim()
        val finalArticles = if (trimmedQuery.isBlank()) {
            filteredByCategory
        } else {
            filteredByCategory.filter { article ->
                article.title.contains(trimmedQuery, ignoreCase = true) ||
                    article.summary.contains(trimmedQuery, ignoreCase = true) ||
                    article.fullText.contains(trimmedQuery, ignoreCase = true) ||
                    article.sourceName.contains(trimmedQuery, ignoreCase = true)
            }
        }

        NewsUiState(
            isLoading = status.isLoading && all.isEmpty(),
            isRefreshing = status.isRefreshing,
            selectedCategory = category,
            searchQuery = query,
            articles = finalArticles,
            expandedArticleIds = expansion.expandedIds,
            loadingFullArticleIds = expansion.loadingIds,
            fullTextByArticleId = expansion.fullTextMap,
            totalCount = all.size,
            ugandaCount = all.count { it.isUgandaFocus || it.category == NewsCategory.UGANDA },
            lastUpdatedMillis = status.lastUpdatedMillis,
            errorMessage = if (all.isEmpty()) status.errorMessage else null
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000L),
        initialValue = NewsUiState()
    )

    init {
        refresh(force = false)
    }

    fun selectCategory(category: NewsCategory) {
        _selectedCategory.value = category
    }

    fun onSearchQueryChange(query: String) {
        _searchQuery.value = query
    }

    fun toggleArticleExpanded(article: NewsArticle) {
        val currentlyExpanded = article.id in _expandedArticleIds.value
        if (currentlyExpanded) {
            _expandedArticleIds.update { it - article.id }
            return
        }

        _expandedArticleIds.update { it + article.id }
        val alreadyLoaded = article.hasEmbeddedFullText || article.id in _fullTextByArticleId.value
        if (alreadyLoaded || article.id in _loadingFullArticleIds.value) {
            return
        }

        viewModelScope.launch {
            _loadingFullArticleIds.update { it + article.id }
            newsRepository.loadFullArticleText(article)
                .onSuccess { text ->
                    if (text.isNotBlank()) {
                        _fullTextByArticleId.update { it + (article.id to text) }
                    }
                }
                .onFailure {
                    _events.tryEmit("Showing headline summary — full story could not be loaded.")
                }
            _loadingFullArticleIds.update { it - article.id }
        }
    }

    fun refresh(force: Boolean = true) {
        if (_isRefreshing.value && force) return
        viewModelScope.launch {
            if (_allArticles.value.isEmpty()) {
                _isLoading.value = true
            }
            if (force) {
                _isRefreshing.value = true
            }
            _errorMessage.value = null

            newsRepository.getLatestNews(forceRefresh = force)
                .onSuccess { result ->
                    _allArticles.value = result.articles
                    _lastUpdatedMillis.value = result.fetchedAtMillis
                    _errorMessage.value = null
                    if (force && result.articles.isNotEmpty()) {
                        _events.tryEmit("Updated ${result.articles.size} live news stories")
                    }
                }
                .onFailure { err ->
                    val message = err.localizedMessage
                        ?: "Unable to load live news right now. Check your connection and retry."
                    _errorMessage.value = message
                    if (_allArticles.value.isNotEmpty()) {
                        _events.tryEmit("Could not refresh right now — showing cached stories.")
                    }
                }

            _isLoading.value = false
            _isRefreshing.value = false
        }
    }

    private data class NewsStatusSnapshot(
        val isLoading: Boolean,
        val isRefreshing: Boolean,
        val lastUpdatedMillis: Long,
        val errorMessage: String?
    )

    private data class NewsExpansionSnapshot(
        val expandedIds: Set<String>,
        val loadingIds: Set<String>,
        val fullTextMap: Map<String, String>
    )
}
