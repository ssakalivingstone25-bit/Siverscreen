package com.example.ui.viewmodel

import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.repository.LiveNewsBroadcastRepository
import com.example.data.repository.NewsRepository
import com.example.model.LiveNewsBroadcast
import com.example.model.NewsArticle
import com.example.model.NewsCategory
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.catch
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
    val liveBroadcasts: List<LiveNewsBroadcast> = emptyList(),
    val expandedArticleIds: Set<String> = emptySet(),
    val loadingFullArticleIds: Set<String> = emptySet(),
    val fullTextByArticleId: Map<String, String> = emptyMap(),
    val totalCount: Int = 0,
    val ugandaCount: Int = 0,
    val lastUpdatedMillis: Long = 0L,
    val errorMessage: String? = null
)

class NewsViewModel(
    private val newsRepository: NewsRepository = NewsRepository(),
    private val broadcastRepository: LiveNewsBroadcastRepository? = null
) : ViewModel() {

    private val _allArticles = MutableStateFlow<List<NewsArticle>>(emptyList())
    private val _liveBroadcasts = MutableStateFlow<List<LiveNewsBroadcast>>(emptyList())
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

    private var hasInitialized = false
    private var broadcastObservationStarted = false

    fun ensureLoaded() {
        if (!hasInitialized) {
            hasInitialized = true
            refresh(force = false)
        }
        observeLiveBroadcasts()
    }

    private fun observeLiveBroadcasts() {
        if (broadcastObservationStarted) return
        val repo = broadcastRepository ?: return
        broadcastObservationStarted = true
        viewModelScope.launch {
            repo.observeActiveBroadcasts()
                .catch { err ->
                    val firestoreErr = generateSequence(err) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreErr == null && err is CancellationException) throw err
                    Log.w("NewsVM", "Live news broadcasts fallback", firestoreErr ?: err)
                    emit(emptyList())
                }
                .collect { list ->
                    _liveBroadcasts.value = list.distinctBy { it.id }
                }
        }
    }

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

    private val statusAndExpansionFlow = combine(
        statusFlow,
        expansionFlow
    ) { status, expansion ->
        status to expansion
    }

    val uiState: StateFlow<NewsUiState> = combine(
        _allArticles,
        _liveBroadcasts,
        _selectedCategory,
        _searchQuery,
        statusAndExpansionFlow
    ) { allArticles, broadcasts, category, query, (status, expansion) ->
        val filteredByCategory = when (category) {
            NewsCategory.ALL -> allArticles
            NewsCategory.UGANDA -> allArticles.filter { it.isUgandaFocus || it.category == NewsCategory.UGANDA }
            else -> allArticles.filter { it.category == category }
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

        val prioritizedBroadcasts = when (category) {
            NewsCategory.UGANDA -> broadcasts.filter {
                LiveNewsBroadcastRepository.isUgandaBroadcast(it) ||
                    it.id.contains("africanews", ignoreCase = true)
            }.ifEmpty { broadcasts }
            else -> broadcasts
        }

        NewsUiState(
            isLoading = status.isLoading && allArticles.isEmpty(),
            isRefreshing = status.isRefreshing,
            selectedCategory = category,
            searchQuery = query,
            articles = finalArticles,
            liveBroadcasts = prioritizedBroadcasts,
            expandedArticleIds = expansion.expandedIds,
            loadingFullArticleIds = expansion.loadingIds,
            fullTextByArticleId = expansion.fullTextMap,
            totalCount = allArticles.size,
            ugandaCount = allArticles.count { it.isUgandaFocus || it.category == NewsCategory.UGANDA },
            lastUpdatedMillis = status.lastUpdatedMillis,
            errorMessage = if (allArticles.isEmpty()) status.errorMessage else null
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000L),
        initialValue = NewsUiState()
    )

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
                broadcastRepository?.let { repo ->
                    launch { runCatching { repo.refreshPublicChannels() } }
                }
            }
            _errorMessage.value = null

            newsRepository.getLatestNews(forceRefresh = force)
                .onSuccess { result ->
                    _allArticles.value = result.articles.distinctBy { it.id }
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
