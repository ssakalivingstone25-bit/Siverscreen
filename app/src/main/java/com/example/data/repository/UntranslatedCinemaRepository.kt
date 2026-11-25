package com.example.data.repository

import android.util.Log
import com.example.model.OriginalCinemaCategory
import com.example.model.OriginalCinemaFilm
import com.example.model.UntranslatedArchiveParser
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.net.URLEncoder
import java.util.concurrent.TimeUnit

class UntranslatedCinemaRepository(
    private val httpClient: OkHttpClient = defaultOriginalHttpClient()
) {
    private val cacheMutex = Mutex()
    private val categoryCache = HashMap<String, CachedCategoryCatalog>()

    suspend fun getCatalog(
        category: OriginalCinemaCategory,
        searchQuery: String = "",
        forceRefresh: Boolean = false
    ): Result<List<OriginalCinemaFilm>> {
        val cleanQuery = searchQuery.trim()
        if (cleanQuery.length >= 3) {
            return searchCatalog(cleanQuery)
        }

        val now = System.currentTimeMillis()
        if (!forceRefresh) {
            cacheMutex.withLock {
                val cached = categoryCache[category.id]
                if (cached != null && now - cached.fetchedAtMillis < CACHE_TTL_MS && cached.films.isNotEmpty()) {
                    return Result.success(cached.films)
                }
            }
        }

        return withContext(Dispatchers.IO) {
            runCatching {
                val films = fetchAndResolveQuery(
                    luceneQuery = category.archiveQuery,
                    categoryId = category.id,
                    maxCandidates = 18
                )
                if (films.isNotEmpty()) {
                    cacheMutex.withLock {
                        categoryCache[category.id] = CachedCategoryCatalog(
                            films = films,
                            fetchedAtMillis = System.currentTimeMillis()
                        )
                    }
                }
                films
            }.recoverCatching { err ->
                val fallback = cacheMutex.withLock { categoryCache[category.id]?.films.orEmpty() }
                if (fallback.isNotEmpty()) fallback else throw err
            }
        }
    }

    private suspend fun searchCatalog(query: String): Result<List<OriginalCinemaFilm>> = withContext(Dispatchers.IO) {
        runCatching {
            val safeTerm = query.replace(Regex("[^a-zA-Z0-9\\s]"), " ").trim()
            if (safeTerm.isBlank()) return@runCatching emptyList()
            val lucene = "collection:(feature_films) AND mediatype:movies AND (format:MPEG4 OR format:h.264) AND ($safeTerm) AND -title:(sex OR erotic OR nudist OR naked OR nude) AND -subject:(sex OR erotic OR exploitation OR nudity)"
            fetchAndResolveQuery(
                luceneQuery = lucene,
                categoryId = "search",
                maxCandidates = 14
            )
        }
    }

    private suspend fun fetchAndResolveQuery(
        luceneQuery: String,
        categoryId: String,
        maxCandidates: Int
    ): List<OriginalCinemaFilm> {
        val searchUrl = buildString {
            append("https://archive.org/advancedsearch.php?q=")
            append(URLEncoder.encode(luceneQuery, "UTF-8"))
            append("&fl[]=identifier&fl[]=title&fl[]=description&fl[]=year&fl[]=subject&fl[]=runtime&fl[]=downloads")
            append("&sort[]=downloads+desc&rows=")
            append(maxCandidates)
            append("&page=1&output=json")
        }

        val searchJson = executeGet(searchUrl)
        val candidates = UntranslatedArchiveParser.parseSearchDocs(searchJson)
        if (candidates.isEmpty()) return emptyList()

        val gate = Semaphore(5)
        val resolved = coroutineScope {
            candidates.take(14).map { doc ->
                async {
                    gate.withPermit {
                        runCatching {
                            val metaUrl = "https://archive.org/metadata/${doc.identifier}/files"
                            val filesJson = executeGet(metaUrl)
                            val video = UntranslatedArchiveParser.resolveBestMp4FromFilesJson(
                                identifier = doc.identifier,
                                rawFilesJson = filesJson
                            ) ?: return@runCatching null

                            val finalRuntimeMinutes = if (doc.runtimeMinutes > 0) {
                                doc.runtimeMinutes
                            } else {
                                ((video.lengthSeconds + 59L) / 60L).toInt().coerceIn(0, 600)
                            }
                            val finalRuntimeLabel = UntranslatedArchiveParser.formatRuntime(finalRuntimeMinutes)
                            val thumbUrl = "https://archive.org/services/img/${doc.identifier}"

                            OriginalCinemaFilm(
                                id = doc.identifier,
                                title = doc.title,
                                synopsis = doc.synopsis,
                                releaseYear = doc.releaseYear,
                                runtimeMinutes = finalRuntimeMinutes,
                                runtimeLabel = finalRuntimeLabel,
                                posterUrl = thumbUrl,
                                backdropUrl = thumbUrl,
                                streamUrl = video.streamUrl,
                                genres = doc.genres,
                                categoryId = categoryId
                            )
                        }.onFailure { err ->
                            Log.w(TAG, "Skipping ${doc.identifier}: ${err.message}")
                        }.getOrNull()
                    }
                }
            }.awaitAll()
        }

        return resolved.filterNotNull()
    }

    private fun executeGet(url: String): String {
        val request = Request.Builder()
            .url(url)
            .header("User-Agent", "SilverScreen-Android/1.0")
            .header("Accept", "application/json")
            .get()
            .build()
        httpClient.newCall(request).execute().use { response ->
            if (!response.isSuccessful) {
                throw IllegalStateException("Catalog request failed (${response.code})")
            }
            return response.body?.string().orEmpty()
        }
    }

    private data class CachedCategoryCatalog(
        val films: List<OriginalCinemaFilm>,
        val fetchedAtMillis: Long
    )

    companion object {
        private const val TAG = "OriginalCinemaRepo"
        private const val CACHE_TTL_MS = 15 * 60 * 1000L

        fun defaultOriginalHttpClient(): OkHttpClient = OkHttpClient.Builder()
            .connectTimeout(15, TimeUnit.SECONDS)
            .readTimeout(20, TimeUnit.SECONDS)
            .followRedirects(true)
            .build()
    }
}
