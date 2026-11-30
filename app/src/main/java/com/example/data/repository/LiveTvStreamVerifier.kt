package com.example.data.repository

import com.example.model.LiveMatchChannel
import com.example.model.LiveNewsBroadcast
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean

class LiveTvStreamVerifier(
    private val httpClient: OkHttpClient = defaultVerifierClient(),
    private val customProbe: (suspend (String) -> Boolean)? = null
) {
    private data class CachedProbeResult(
        val isPlayable: Boolean,
        val checkedAtMillis: Long
    )

    private val probeCache = ConcurrentHashMap<String, CachedProbeResult>()

    suspend fun isStreamPlayable(url: String, bypassCache: Boolean = false): Boolean {
        val normalized = url.trim()
        if (!normalized.startsWith("https://", ignoreCase = true) &&
            !normalized.startsWith("http://", ignoreCase = true)
        ) {
            return false
        }

        val now = System.currentTimeMillis()
        if (!bypassCache) {
            val cached = probeCache[normalized]
            if (cached != null) {
                val ttl = if (cached.isPlayable) POSITIVE_TTL_MS else NEGATIVE_TTL_MS
                if ((now - cached.checkedAtMillis) < ttl) {
                    return cached.isPlayable
                }
            }
        }

        val probe = customProbe
        val result = if (probe != null) {
            runCatching { probe.invoke(normalized) }.getOrDefault(false)
        } else {
            probeUrlOverHttp(normalized)
        }

        if (probeCache.size > MAX_CACHE_ENTRIES) {
            probeCache.clear()
        }
        probeCache[normalized] = CachedProbeResult(
            isPlayable = result,
            checkedAtMillis = System.currentTimeMillis()
        )
        return result
    }

    suspend fun selectFirstWorkingUrl(
        candidates: List<String>,
        bypassCache: Boolean = false
    ): String? {
        val cleanCandidates = candidates
            .map { it.trim() }
            .filter { it.isNotBlank() }
            .distinctBy { it.lowercase(Locale.US) }
        for (candidate in cleanCandidates) {
            if (isStreamPlayable(candidate, bypassCache = bypassCache)) {
                return candidate
            }
        }
        return null
    }

    suspend fun verifyBroadcasts(
        candidates: List<LiveNewsBroadcast>,
        extraFallbacksProvider: (LiveNewsBroadcast) -> List<String>,
        bypassCache: Boolean = false
    ): List<LiveNewsBroadcast> = coroutineScope {
        if (candidates.isEmpty()) return@coroutineScope emptyList()

        val semaphore = Semaphore(MAX_CONCURRENT_PROBES)
        val anyReachable = AtomicBoolean(false)

        val resolved = candidates.map { item ->
            async(Dispatchers.IO) {
                semaphore.withPermit {
                    val urls = buildList {
                        add(item.streamUrl)
                        addAll(extraFallbacksProvider(item))
                    }
                    val workingUrl = selectFirstWorkingUrl(urls, bypassCache = bypassCache)
                    if (workingUrl != null) {
                        anyReachable.set(true)
                        if (workingUrl == item.streamUrl) item else item.copy(streamUrl = workingUrl)
                    } else {
                        null
                    }
                }
            }
        }.awaitAll().filterNotNull()

        // If at least one channel succeeded, we are online -> drop broken TV streams.
        // If zero succeeded, device is likely offline -> keep fallback list instead of blank screen.
        if (anyReachable.get() || resolved.isNotEmpty()) {
            resolved
        } else {
            candidates
        }
    }

    suspend fun verifyMatchChannels(
        candidates: List<LiveMatchChannel>,
        extraFallbacksProvider: (LiveMatchChannel) -> List<String>,
        bypassCache: Boolean = false
    ): List<LiveMatchChannel> = coroutineScope {
        if (candidates.isEmpty()) return@coroutineScope emptyList()

        val semaphore = Semaphore(MAX_CONCURRENT_PROBES)
        val anyReachable = AtomicBoolean(false)

        val resolved = candidates.map { item ->
            async(Dispatchers.IO) {
                semaphore.withPermit {
                    val urls = buildList {
                        add(item.streamUrl)
                        addAll(extraFallbacksProvider(item))
                    }
                    val workingUrl = selectFirstWorkingUrl(urls, bypassCache = bypassCache)
                    if (workingUrl != null) {
                        anyReachable.set(true)
                        if (workingUrl == item.streamUrl) item else item.copy(streamUrl = workingUrl)
                    } else {
                        null
                    }
                }
            }
        }.awaitAll().filterNotNull()

        if (anyReachable.get() || resolved.isNotEmpty()) {
            resolved
        } else {
            candidates
        }
    }

    private suspend fun probeUrlOverHttp(url: String): Boolean = withContext(Dispatchers.IO) {
        runCatching {
            val request = Request.Builder()
                .url(url)
                .header("User-Agent", "Mozilla/5.0 (Linux; Android 14) ExoPlayer/2.19 SilverScreen/1.2")
                .header("Accept", "application/vnd.apple.mpegurl, application/x-mpegurl, application/dash+xml, */*")
                .get()
                .build()

            httpClient.newCall(request).execute().use { response ->
                if (!response.isSuccessful) return@use false

                val contentType = response.header("Content-Type").orEmpty().lowercase(Locale.US)
                if (contentType.contains("text/html") || contentType.contains("application/xhtml")) {
                    return@use false
                }

                val body = response.body ?: return@use false
                val source = body.source()
                val bytesToRead = minOf(4096L, if (body.contentLength() > 0) body.contentLength() else 4096L)
                source.request(bytesToRead)
                val peekBuffer = source.buffer.clone()
                val snippet = peekBuffer.readUtf8(minOf(peekBuffer.size, 2048L))
                evaluatePlaylistPayload(
                    url = url,
                    contentType = contentType,
                    bodySnippet = snippet
                )
            }
        }.onFailure { err ->
            if (err is CancellationException) throw err
        }.getOrDefault(false)
    }

    companion object {
        private const val POSITIVE_TTL_MS = 5 * 60_000L
        private const val NEGATIVE_TTL_MS = 90_000L
        private const val MAX_CACHE_ENTRIES = 256
        private const val MAX_CONCURRENT_PROBES = 10

        val shared: LiveTvStreamVerifier by lazy { LiveTvStreamVerifier() }

        fun evaluatePlaylistPayload(
            url: String,
            contentType: String,
            bodySnippet: String
        ): Boolean {
            val trimmedSnippet = bodySnippet.trimStart()
            val lowerSnippet = trimmedSnippet.lowercase(Locale.US)
            val lowerType = contentType.lowercase(Locale.US)
            val lowerUrl = url.lowercase(Locale.US)

            if (lowerSnippet.startsWith("<!doctype") ||
                lowerSnippet.startsWith("<html") ||
                lowerSnippet.startsWith("<head") ||
                lowerSnippet.contains("<title>404") ||
                lowerSnippet.contains("access denied") ||
                lowerSnippet.contains("just a moment...")
            ) {
                return false
            }

            if (trimmedSnippet.contains("#EXTM3U", ignoreCase = true) ||
                trimmedSnippet.contains("#EXT-X-", ignoreCase = true) ||
                trimmedSnippet.contains("<MPD", ignoreCase = true)
            ) {
                return true
            }

            if (lowerType.contains("mpegurl") ||
                lowerType.contains("dash+xml") ||
                lowerType.contains("video/") ||
                lowerType.contains("application/vnd.apple")
            ) {
                return true
            }

            // Binary TS segments or direct octet-stream feeds when URL is explicitly a stream segment
            if (lowerType.contains("octet-stream") &&
                (lowerUrl.contains(".ts") || lowerUrl.contains(".m3u8") || lowerUrl.contains(".mpd"))
            ) {
                return trimmedSnippet.isNotEmpty()
            }

            return false
        }

        fun defaultVerifierClient(): OkHttpClient = OkHttpClient.Builder()
            .connectTimeout(3500, TimeUnit.MILLISECONDS)
            .readTimeout(4000, TimeUnit.MILLISECONDS)
            .followRedirects(true)
            .followSslRedirects(true)
            .build()
    }
}
