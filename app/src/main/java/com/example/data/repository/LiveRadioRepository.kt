package com.example.data.repository

import com.example.model.RadioCategory
import com.example.model.RadioStation
import kotlinx.coroutines.CancellationException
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
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean

object RadioStationParser {

    private val NON_ALNUM_REGEX = Regex("[^a-z0-9]")

    private val UGANDAN_UNIQUE_BRANDS = listOf(
        "bukedde",
        "eyobujjajja",
        "ebujjajja",
        "obujjajja",
        "emmanduso",
        "emanduso",
        "akaboozi",
        "sanyu",
        "radio simba",
        "simba fm",
        "kfm",
        "crooze",
        "radio pacis",
        "buddu fm",
        "mama fm",
        "pearl fm",
        "mega fm",
        "baboon fm",
        "voice of kigezi",
        "voice of teso",
        "kiis fm",
        "radiocity",
        "radio city 97",
        "xfm 94",
        "touch fm 95",
        "top radio uganda",
        "impact fm",
        "prime radio uganda",
        "kaboozi"
    )

    private val UGANDA_GEO_MARKERS = listOf(
        "uganda",
        "kampala",
        "buganda",
        "luganda",
        "entebbe",
        "jinja",
        "mbarara",
        "gulu",
        "wakiso",
        "mbale",
        "lira",
        "fort portal",
        "masaka",
        "arua",
        "soroti",
        "hoima"
    )

    fun parseRadioBrowserJson(
        rawJson: String,
        defaultCountry: String = "Uganda",
        isUgandanDefault: Boolean = true,
        allowHttpStreams: Boolean = false,
        includeUnchecked: Boolean = false,
        requireUgandanMatch: Boolean = false
    ): List<RadioStation> {
        val parsed = runCatching { SimpleJsonParser.parse(rawJson) }.getOrNull()
        val array = SimpleJsonParser.asArray(parsed) ?: return emptyList()
        val stations = ArrayList<RadioStation>(array.size)

        array.forEachIndexed { index, item ->
            val obj = SimpleJsonParser.asObject(item) ?: return@forEachIndexed
            val name = SimpleJsonParser.asString(obj["name"]).trim()
            if (name.isBlank()) return@forEachIndexed

            val resolvedUrl = SimpleJsonParser.asString(obj["url_resolved"]).trim()
                .ifBlank { SimpleJsonParser.asString(obj["url"]).trim() }

            val isValidUrl = if (allowHttpStreams) {
                isCandidateAudioUrl(resolvedUrl)
            } else {
                isPlayableHttpsAudioUrl(resolvedUrl)
            }
            if (!isValidUrl) return@forEachIndexed

            val sslError = SimpleJsonParser.asInt(obj["ssl_error"], default = 0)
            if (!includeUnchecked && sslError != 0) return@forEachIndexed
            if (includeUnchecked && resolvedUrl.startsWith("https://", ignoreCase = true) && sslError != 0 && !resolvedUrl.lowercase(Locale.US).endsWith(".pls") && !resolvedUrl.lowercase(Locale.US).endsWith(".m3u")) {
                // Keep HTTP/playlist candidates even when ssl_error was flagged by directory; live probe verifies playability
            }

            val lastCheckOk = SimpleJsonParser.asInt(obj["lastcheckok"], default = 1)
            if (!includeUnchecked && lastCheckOk == 0) return@forEachIndexed

            val tags = SimpleJsonParser.asString(obj["tags"]).trim()
            val country = SimpleJsonParser.asString(obj["country"]).trim().ifBlank { defaultCountry }
            val countryCode = SimpleJsonParser.asString(obj["countrycode"]).trim()
            val state = SimpleJsonParser.asString(obj["state"]).trim()
            val language = SimpleJsonParser.asString(obj["language"]).trim()

            val isDefinitelyUgandan = isUgandanStationMetadata(
                name = name,
                tags = tags,
                country = country,
                countryCode = countryCode,
                state = state,
                language = language
            )
            if (requireUgandanMatch && !isDefinitelyUgandan) {
                return@forEachIndexed
            }

            val bitrate = SimpleJsonParser.asInt(obj["bitrate"], default = 96).let {
                if (it in 24..320) it else 96
            }
            val uuid = SimpleJsonParser.asString(obj["stationuuid"]).trim()
                .ifBlank { "rb_${name.hashCode()}_$index" }
            val favicon = SimpleJsonParser.asString(obj["favicon"]).trim()
                .takeIf { it.startsWith("https://", ignoreCase = true) }
                .orEmpty()

            val effectiveUgandan = isUgandanDefault || isDefinitelyUgandan
            val category = classifyCategory(name = name, tags = tags, isUgandan = effectiveUgandan)
            val freqMatch = Regex("""(\d{2,3}\.\d)\s*(?:fm|mhz)?""", RegexOption.IGNORE_CASE).find(name)
            val frequency = freqMatch?.groupValues?.getOrNull(1)?.let { "$it FM" }
                ?: if (effectiveUgandan) "Uganda Live" else "World FM"

            val tagline = tags.split(",")
                .map { it.trim() }
                .filter { it.isNotBlank() }
                .take(3)
                .joinToString(" • ")
                .ifBlank {
                    when (category) {
                        RadioCategory.TALK_NEWS -> "$country News, Talk & Sports"
                        RadioCategory.MUSIC -> "$country Music & Hits"
                        else -> "$country Live Broadcast"
                    }
                }

            stations.add(
                RadioStation(
                    id = "rb_$uuid",
                    name = name,
                    frequency = frequency,
                    tagline = tagline,
                    category = category,
                    streamUrl = resolvedUrl,
                    bitrateKbps = bitrate,
                    country = if (effectiveUgandan && country.isBlank()) "Uganda" else country,
                    logoUrl = favicon,
                    isUgandan = effectiveUgandan
                )
            )
        }
        return stations
    }

    fun isUgandanStationMetadata(
        name: String,
        tags: String,
        country: String,
        countryCode: String,
        state: String = "",
        language: String = ""
    ): Boolean {
        if (countryCode.equals("UG", ignoreCase = true)) return true
        if (country.equals("Uganda", ignoreCase = true)) return true

        val geoHay = "$country $state $tags $language".lowercase(Locale.US)
        if (UGANDA_GEO_MARKERS.any { geoHay.contains(it) }) return true

        val nameHay = name.lowercase(Locale.US)
        if (UGANDA_GEO_MARKERS.any { nameHay.contains(it) }) return true
        if (UGANDAN_UNIQUE_BRANDS.any { nameHay.contains(it) }) return true

        // Handle explicit CBS Uganda frequencies without matching unrelated global CBS stations
        if (nameHay.contains("cbs") && (nameHay.contains("88.8") || nameHay.contains("89.2") || nameHay.contains("buganda"))) {
            return true
        }
        if (nameHay.contains("capital") && (nameHay.contains("91.3") || geoHay.contains("uganda") || geoHay.contains("kampala"))) {
            return true
        }
        if (nameHay.contains("beat") && (nameHay.contains("96.3") || geoHay.contains("uganda") || geoHay.contains("kampala"))) {
            return true
        }
        if (nameHay.contains("radio one") && (nameHay.contains("90.0") || geoHay.contains("uganda") || geoHay.contains("kampala"))) {
            return true
        }
        return false
    }

    fun isPlayableHttpsAudioUrl(url: String): Boolean {
        val trimmed = url.trim()
        if (!trimmed.startsWith("https://", ignoreCase = true)) return false
        val lower = trimmed.lowercase(Locale.US)
        if (lower.endsWith(".pls") || lower.endsWith(".asx") || lower.endsWith(".xspf")) return false
        return true
    }

    fun isCandidateAudioUrl(url: String): Boolean {
        val trimmed = url.trim()
        if (!trimmed.startsWith("https://", ignoreCase = true) &&
            !trimmed.startsWith("http://", ignoreCase = true)
        ) {
            return false
        }
        val lower = trimmed.lowercase(Locale.US)
        if (lower.endsWith(".asx") || lower.endsWith(".xspf") || lower.endsWith(".html") || lower.endsWith(".htm")) {
            return false
        }
        return true
    }

    fun extractStreamUrlFromPlaylist(rawText: String): String? {
        if (rawText.isBlank()) return null
        val lines = rawText.lineSequence().map { it.trim() }.filter { it.isNotEmpty() }.toList()
        // Check .pls File1=... format first
        for (line in lines) {
            if (line.startsWith("File", ignoreCase = true) && line.contains('=')) {
                val url = line.substringAfter('=').trim()
                if (url.startsWith("https://", ignoreCase = true) || url.startsWith("http://", ignoreCase = true)) {
                    return url
                }
            }
        }
        // Check .m3u / plain stream list
        for (line in lines) {
            if (line.startsWith("#")) continue
            if (line.startsWith("https://", ignoreCase = true) || line.startsWith("http://", ignoreCase = true)) {
                return line
            }
        }
        return null
    }

    fun normalizedStationKey(name: String): String = name
        .trim()
        .lowercase(Locale.US)
        .replace(NON_ALNUM_REGEX, "")

    fun mergeStations(
        seeds: List<RadioStation>,
        remote: List<RadioStation>
    ): List<RadioStation> {
        val seenUrls = HashSet<String>()
        val stationsByKey = LinkedHashMap<String, RadioStation>(seeds.size + remote.size)

        (seeds + remote).forEach { station ->
            val cleanUrl = station.streamUrl.trim()
            val urlKey = cleanUrl.lowercase(Locale.US)
            val nameKey = normalizedStationKey(station.name)
            if (urlKey.isBlank() || nameKey.isBlank()) return@forEach

            val existing = stationsByKey[nameKey]
            if (existing == null) {
                if (seenUrls.add(urlKey)) {
                    stationsByKey[nameKey] = station
                }
            } else if (!existing.streamUrl.startsWith("https://", ignoreCase = true) &&
                cleanUrl.startsWith("https://", ignoreCase = true) &&
                seenUrls.add(urlKey)
            ) {
                // Upgrade HTTP fallback to HTTPS stream when remote directory provides a live HTTPS URL
                stationsByKey[nameKey] = existing.copy(
                    streamUrl = cleanUrl,
                    logoUrl = existing.logoUrl.ifBlank { station.logoUrl },
                    bitrateKbps = maxOf(existing.bitrateKbps, station.bitrateKbps)
                )
            }
        }

        return stationsByKey.values.sortedWith(
            compareByDescending<RadioStation> { it.isUgandan }
                .thenBy { it.name.lowercase(Locale.US) }
        )
    }

    private fun classifyCategory(name: String, tags: String, isUgandan: Boolean): RadioCategory {
        val hay = "$name $tags".lowercase(Locale.US)
        return when {
            hay.contains("news") || hay.contains("sport") || hay.contains("talk") ||
                hay.contains("bbc") || hay.contains("rfi") || hay.contains("parliament") ||
                hay.contains("cbs") || hay.contains("bukedde") || hay.contains("akaboozi") ||
                hay.contains("simba") || hay.contains("kfm") ->
                RadioCategory.TALK_NEWS
            hay.contains("music") || hay.contains("hits") || hay.contains("afrobeat") ||
                hay.contains("gospel") || hay.contains("hiphop") || hay.contains("pop") ||
                hay.contains("reggae") || hay.contains("galaxy") || hay.contains("sanyu") ||
                hay.contains("beat") ->
                RadioCategory.MUSIC
            isUgandan -> RadioCategory.UGANDA_FM
            else -> RadioCategory.TALK_NEWS
        }
    }
}

class LiveRadioRepository(
    private val httpClient: OkHttpClient = defaultRadioHttpClient(),
    private val customStreamProbe: (suspend (String) -> Boolean)? = null
) {
    private val cacheMutex = Mutex()
    private var cachedStations: List<RadioStation> = builtInStations()
    private var lastSyncedAtMillis: Long = 0L

    private data class AudioProbeEntry(
        val isPlayable: Boolean,
        val checkedAtMillis: Long
    )
    private val audioProbeCache = ConcurrentHashMap<String, AudioProbeEntry>()

    suspend fun getStations(forceRefresh: Boolean = false): List<RadioStation> {
        val now = System.currentTimeMillis()
        if (!forceRefresh) {
            cacheMutex.withLock {
                if (lastSyncedAtMillis > 0L && (now - lastSyncedAtMillis) < SYNC_TTL_MS) {
                    return cachedStations
                }
            }
        }

        val remote = withContext(Dispatchers.IO) {
            fetchUgandanDirectoryStations(forceRefresh = forceRefresh)
        }
        val merged = RadioStationParser.mergeStations(
            seeds = builtInStations(),
            remote = remote
        )
        registerStationFallbacks(builtInStations() + remote)
        cacheMutex.withLock {
            cachedStations = merged
            lastSyncedAtMillis = System.currentTimeMillis()
        }
        return merged
    }

    private suspend fun fetchUgandanDirectoryStations(forceRefresh: Boolean): List<RadioStation> = coroutineScope {
        val rawCandidates = ArrayList<RadioStation>()

        // 1. Primary Ugandan country/tag queries across Radio Browser mirrors (run first match per query)
        val primaryQueryPaths = listOf(
            "/json/stations/bycountrycodeexact/UG?hidebroken=false&order=votes&reverse=true&limit=150",
            "/json/stations/bycountry/Uganda?hidebroken=false&order=votes&reverse=true&limit=150",
            "/json/stations/bytag/uganda?hidebroken=false&order=votes&reverse=true&limit=100",
            "/json/stations/bytag/kampala?hidebroken=false&order=votes&reverse=true&limit=80",
            "/json/stations/bytag/luganda?hidebroken=false&order=votes&reverse=true&limit=80"
        )

        val primaryResults = primaryQueryPaths.map { path ->
            async(Dispatchers.IO) {
                fetchFromAnyMirror(path, requireUgandanMatch = false)
            }
        }.awaitAll().flatten()
        rawCandidates += primaryResults

        // 2. Targeted Ugandan broadcaster name searches (strictly filtered to Ugandan stations)
        val nameSearchSemaphore = Semaphore(4)
        val targetedResults = TARGETED_UGANDA_NAMES.map { query ->
            async(Dispatchers.IO) {
                nameSearchSemaphore.withPermit {
                    fetchFromAnyMirror(
                        path = "/json/stations/byname/$query?hidebroken=false&order=votes&reverse=true&limit=25",
                        requireUgandanMatch = true
                    )
                }
            }
        }.awaitAll().flatten()
        rawCandidates += targetedResults

        if (rawCandidates.isEmpty()) return@coroutineScope emptyList()

        // Resolve .pls / .m3u playlists to direct audio stream URLs
        val resolveSemaphore = Semaphore(6)
        val resolvedStations = rawCandidates.map { station ->
            async(Dispatchers.IO) {
                resolveSemaphore.withPermit {
                    val lower = station.streamUrl.lowercase(Locale.US)
                    if (lower.endsWith(".pls") || lower.endsWith(".m3u")) {
                        val extracted = resolvePlaylistStreamUrl(station.streamUrl)
                        if (extracted != null) station.copy(streamUrl = extracted) else null
                    } else {
                        station
                    }
                }
            }
        }.awaitAll().filterNotNull()

        // Deduplicate by exact stream URL before probing so we probe each stream once
        val uniqueByUrl = resolvedStations.distinctBy { it.streamUrl.trim().lowercase(Locale.US) }
        registerStationFallbacks(uniqueByUrl)

        // Probe discovered streams concurrently so broken/dead streams are filtered out cleanly
        val probeSemaphore = Semaphore(8)
        val anyOnline = AtomicBoolean(false)
        val verified = uniqueByUrl.map { station ->
            async(Dispatchers.IO) {
                probeSemaphore.withPermit {
                    val playable = probeAudioStream(station.streamUrl, bypassCache = forceRefresh)
                    if (playable) {
                        anyOnline.set(true)
                        station
                    } else {
                        null
                    }
                }
            }
        }.awaitAll().filterNotNull()

        // If online and at least one station probed cleanly, return only working stations.
        // If offline (0 succeeded), fall back to parsed stations with https prioritized.
        if (anyOnline.get()) verified else uniqueByUrl
    }

    private fun fetchFromAnyMirror(path: String, requireUgandanMatch: Boolean): List<RadioStation> {
        for (mirror in RADIO_BROWSER_MIRRORS) {
            val url = "$mirror$path"
            val raw = runCatching {
                val req = Request.Builder()
                    .url(url)
                    .header("User-Agent", "SilverScreen-Android/1.2")
                    .header("Accept", "application/json")
                    .get()
                    .build()
                httpClient.newCall(req).execute().use { resp ->
                    if (resp.isSuccessful) resp.body?.string().orEmpty() else ""
                }
            }.getOrDefault("")
            if (raw.isNotBlank()) {
                val parsed = RadioStationParser.parseRadioBrowserJson(
                    rawJson = raw,
                    defaultCountry = "Uganda",
                    isUgandanDefault = !requireUgandanMatch,
                    allowHttpStreams = true,
                    includeUnchecked = true,
                    requireUgandanMatch = requireUgandanMatch
                )
                if (parsed.isNotEmpty()) return parsed
            }
        }
        return emptyList()
    }

    private fun resolvePlaylistStreamUrl(playlistUrl: String): String? =
        runCatching {
            val req = Request.Builder()
                .url(playlistUrl)
                .header("User-Agent", "SilverScreenRadio/1.2")
                .get()
                .build()
            httpClient.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) return@use null
                val body = resp.body?.string().orEmpty()
                RadioStationParser.extractStreamUrlFromPlaylist(body)
            }
        }.getOrNull()

    private suspend fun probeAudioStream(streamUrl: String, bypassCache: Boolean): Boolean {
        val normalized = streamUrl.trim()
        if (normalized.isBlank()) return false
        val now = System.currentTimeMillis()
        if (!bypassCache) {
            val cached = audioProbeCache[normalized]
            if (cached != null && (now - cached.checkedAtMillis) < PROBE_TTL_MS) {
                return cached.isPlayable
            }
        }

        val probe = customStreamProbe
        val ok = if (probe != null) {
            runCatching { probe.invoke(normalized) }
                .onFailure { if (it is CancellationException) throw it }
                .getOrDefault(false)
        } else {
            runCatching {
                val req = Request.Builder()
                    .url(normalized)
                    .header("User-Agent", "Mozilla/5.0 (Linux; Android 14) SilverScreenRadio/1.2")
                    .header("Icy-MetaData", "1")
                    .get()
                    .build()
                httpClient.newCall(req).execute().use { resp ->
                    if (!resp.isSuccessful && resp.code != 200) return@use false
                    val contentType = resp.header("Content-Type").orEmpty().lowercase(Locale.US)
                    if (contentType.contains("text/html") || contentType.contains("application/xhtml")) {
                        return@use false
                    }
                    // Audio stream, Shoutcast/Icecast, HLS audio, or octet-stream
                    val body = resp.body ?: return@use false
                    val source = body.source()
                    source.request(128L)
                    !source.buffer.exhausted() ||
                        contentType.contains("audio") ||
                        contentType.contains("mpegurl") ||
                        contentType.contains("ogg") ||
                        contentType.contains("aac") ||
                        resp.header("icy-name") != null
                }
            }.onFailure {
                if (it is CancellationException) throw it
            }.getOrDefault(false)
        }

        if (audioProbeCache.size > 512) audioProbeCache.clear()
        audioProbeCache[normalized] = AudioProbeEntry(isPlayable = ok, checkedAtMillis = System.currentTimeMillis())
        return ok
    }

    companion object {
        private const val SYNC_TTL_MS = 30 * 60_000L
        private const val PROBE_TTL_MS = 15 * 60_000L

        private val RADIO_BROWSER_MIRRORS = listOf(
            "https://de1.api.radio-browser.info",
            "https://nl1.api.radio-browser.info",
            "https://at1.api.radio-browser.info"
        )

        private val TARGETED_UGANDA_NAMES = listOf(
            "bukedde",
            "cbs",
            "eyobujjajja",
            "emmanduso",
            "simba",
            "akaboozi",
            "sanyu",
            "kfm",
            "capital",
            "beat",
            "radio%20one",
            "super%20fm",
            "pearl",
            "crooze",
            "mega",
            "maria"
        )

        private val stationFallbacksByKey = ConcurrentHashMap<String, MutableList<String>>()

        private fun registerStationFallbacks(stations: List<RadioStation>) {
            stations.forEach { station ->
                val key = RadioStationParser.normalizedStationKey(station.name)
                val url = station.streamUrl.trim()
                if (key.isNotBlank() && url.isNotBlank()) {
                    val list = stationFallbacksByKey.getOrPut(key) { mutableListOf() }
                    synchronized(list) {
                        if (list.none { it.equals(url, ignoreCase = true) }) {
                            list.add(url)
                        }
                    }
                }
            }
        }

        fun getFallbackUrls(stationName: String, currentStreamUrl: String): List<String> {
            val key = RadioStationParser.normalizedStationKey(stationName)
            val list = stationFallbacksByKey[key] ?: return emptyList()
            val cleanCurrent = currentStreamUrl.trim()
            return synchronized(list) {
                list.filterNot { it.equals(cleanCurrent, ignoreCase = true) }
            }
        }

        fun builtInStations(): List<RadioStation> = listOf(
            RadioStation(
                id = "seed_cbs_888_eyobujjajja",
                name = "CBS 88.8 FM Eyobujjajja",
                frequency = "88.8 FM",
                tagline = "Buganda's Heritage Radio • Luganda Talk, Culture & News",
                category = RadioCategory.TALK_NEWS,
                streamUrl = "http://s5.voscast.com:9908/EYOBUJJAJJA",
                bitrateKbps = 96,
                country = "Uganda",
                isUgandan = true
            ),
            RadioStation(
                id = "seed_kfm_933_ug",
                name = "93.3 KFM Kampala",
                frequency = "93.3 FM",
                tagline = "Ugandan Breaking News, Talk, Sports & Classic Hits",
                category = RadioCategory.TALK_NEWS,
                streamUrl = "http://stream.kfm.co.ug:8000/stream",
                bitrateKbps = 96,
                country = "Uganda",
                isUgandan = true
            ),
            RadioStation(
                id = "seed_galaxy_fm_ug",
                name = "Galaxy FM 100.2",
                frequency = "100.2 FM",
                tagline = "Kampala's #1 Urban Hits, Afrobeat & Entertainment",
                category = RadioCategory.MUSIC,
                streamUrl = "https://stream.zeno.fm/ahtmyttw5mftv",
                bitrateKbps = 96,
                country = "Uganda",
                isUgandan = true
            ),
            RadioStation(
                id = "seed_bbc_world_service",
                name = "BBC World Service",
                frequency = "Global Live",
                tagline = "Breaking Africa & World News, Sport & Focus on Africa",
                category = RadioCategory.TALK_NEWS,
                streamUrl = "https://stream.live.vc.bbcmedia.co.uk/bbc_world_service",
                bitrateKbps = 96,
                country = "United Kingdom",
                isUgandan = false
            ),
            RadioStation(
                id = "seed_rfi_english",
                name = "RFI English",
                frequency = "64 kbps",
                tagline = "Low-Data Africa & World Headlines, Culture & Sport",
                category = RadioCategory.TALK_NEWS,
                streamUrl = "https://rfienanglais64k.ice.infomaniak.ch/rfienanglais-64.mp3",
                bitrateKbps = 64,
                country = "France / Africa",
                isUgandan = false
            )
        )

        fun defaultRadioHttpClient(): OkHttpClient = OkHttpClient.Builder()
            .connectTimeout(4500, TimeUnit.MILLISECONDS)
            .readTimeout(6000, TimeUnit.MILLISECONDS)
            .followRedirects(true)
            .followSslRedirects(true)
            .build()
    }
}
