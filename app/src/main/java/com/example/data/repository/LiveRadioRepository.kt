package com.example.data.repository

import com.example.model.RadioCategory
import com.example.model.RadioStation
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.util.Locale
import java.util.concurrent.TimeUnit

object RadioStationParser {

    fun parseRadioBrowserJson(
        rawJson: String,
        defaultCountry: String = "Uganda",
        isUgandanDefault: Boolean = true
    ): List<RadioStation> {
        val parsed = runCatching { SimpleJsonParser.parse(rawJson) }.getOrNull()
        val array = SimpleJsonParser.asArray(parsed) ?: return emptyList()
        val stations = ArrayList<RadioStation>(array.size)

        array.forEachIndexed { index, item ->
            val obj = SimpleJsonParser.asObject(item) ?: return@forEachIndexed
            val name = SimpleJsonParser.asString(obj["name"]).trim()
            if (name.isBlank()) return@forEachIndexed

            val sslError = SimpleJsonParser.asInt(obj["ssl_error"], default = 0)
            if (sslError != 0) return@forEachIndexed

            val lastCheckOk = SimpleJsonParser.asInt(obj["lastcheckok"], default = 1)
            if (lastCheckOk == 0) return@forEachIndexed

            val resolvedUrl = SimpleJsonParser.asString(obj["url_resolved"]).trim()
                .ifBlank { SimpleJsonParser.asString(obj["url"]).trim() }
            if (!isPlayableHttpsAudioUrl(resolvedUrl)) return@forEachIndexed

            val tags = SimpleJsonParser.asString(obj["tags"]).trim()
            val country = SimpleJsonParser.asString(obj["country"]).trim().ifBlank { defaultCountry }
            val bitrate = SimpleJsonParser.asInt(obj["bitrate"], default = 96).let {
                if (it in 24..320) it else 96
            }
            val uuid = SimpleJsonParser.asString(obj["stationuuid"]).trim()
                .ifBlank { "rb_${name.hashCode()}_$index" }
            val favicon = SimpleJsonParser.asString(obj["favicon"]).trim()
                .takeIf { it.startsWith("https://", ignoreCase = true) }
                .orEmpty()

            val category = classifyCategory(name = name, tags = tags, isUgandan = isUgandanDefault)
            val freqMatch = Regex("""(\d{2,3}\.\d)\s*(?:fm|mhz)?""", RegexOption.IGNORE_CASE).find(name)
            val frequency = freqMatch?.groupValues?.getOrNull(1)?.let { "$it FM" }
                ?: if (isUgandanDefault) "Uganda Live" else "World FM"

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
                    country = country,
                    logoUrl = favicon,
                    isUgandan = isUgandanDefault || country.equals("Uganda", ignoreCase = true)
                )
            )
        }
        return stations
    }

    fun isPlayableHttpsAudioUrl(url: String): Boolean {
        val trimmed = url.trim()
        if (!trimmed.startsWith("https://", ignoreCase = true)) return false
        val lower = trimmed.lowercase(Locale.US)
        if (lower.endsWith(".pls") || lower.endsWith(".asx") || lower.endsWith(".xspf")) return false
        return true
    }

    fun mergeStations(
        seeds: List<RadioStation>,
        remote: List<RadioStation>
    ): List<RadioStation> {
        val seenUrls = HashSet<String>()
        val seenNames = HashSet<String>()
        val merged = ArrayList<RadioStation>(seeds.size + remote.size)

        (seeds + remote).forEach { station ->
            val cleanUrl = station.streamUrl.trim().lowercase(Locale.US)
            val cleanName = station.name.trim().lowercase(Locale.US).replace(Regex("[^a-z0-9]"), "")
            if (cleanUrl.isNotBlank() && seenUrls.add(cleanUrl) && seenNames.add(cleanName)) {
                merged.add(station)
            }
        }
        return merged.sortedWith(
            compareByDescending<RadioStation> { it.isUgandan }
                .thenBy { it.name.lowercase(Locale.US) }
        )
    }

    private fun classifyCategory(name: String, tags: String, isUgandan: Boolean): RadioCategory {
        val hay = "$name $tags".lowercase(Locale.US)
        return when {
            hay.contains("news") || hay.contains("sport") || hay.contains("talk") ||
                hay.contains("bbc") || hay.contains("rfi") || hay.contains("parliament") ->
                RadioCategory.TALK_NEWS
            hay.contains("music") || hay.contains("hits") || hay.contains("afrobeat") ||
                hay.contains("gospel") || hay.contains("hiphop") || hay.contains("pop") ||
                hay.contains("reggae") ->
                RadioCategory.MUSIC
            isUgandan -> RadioCategory.UGANDA_FM
            else -> RadioCategory.TALK_NEWS
        }
    }
}

class LiveRadioRepository(
    private val httpClient: OkHttpClient = defaultRadioHttpClient()
) {
    private val cacheMutex = Mutex()
    private var cachedStations: List<RadioStation> = builtInStations()
    private var lastSyncedAtMillis: Long = 0L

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
            fetchUgandanDirectoryStations()
        }
        val merged = RadioStationParser.mergeStations(
            seeds = builtInStations(),
            remote = remote
        )
        cacheMutex.withLock {
            cachedStations = merged
            lastSyncedAtMillis = System.currentTimeMillis()
        }
        return merged
    }

    private fun fetchUgandanDirectoryStations(): List<RadioStation> {
        val endpoints = listOf(
            "https://de1.api.radio-browser.info/json/stations/bycountrycodeexact/UG?hidebroken=true&order=votes&reverse=true&limit=60",
            "https://nl1.api.radio-browser.info/json/stations/bycountrycodeexact/UG?hidebroken=true&order=votes&reverse=true&limit=60"
        )
        for (url in endpoints) {
            val raw = runCatching {
                val req = Request.Builder()
                    .url(url)
                    .header("User-Agent", "SilverScreen-Android/1.1")
                    .header("Accept", "application/json")
                    .get()
                    .build()
                httpClient.newCall(req).execute().use { resp ->
                    if (resp.isSuccessful) resp.body?.string().orEmpty() else ""
                }
            }.getOrDefault("")
            if (raw.isNotBlank()) {
                val parsed = RadioStationParser.parseRadioBrowserJson(raw, defaultCountry = "Uganda", isUgandanDefault = true)
                if (parsed.isNotEmpty()) return parsed
            }
        }
        return emptyList()
    }

    companion object {
        private const val SYNC_TTL_MS = 10 * 60_000L

        fun builtInStations(): List<RadioStation> = listOf(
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
            .connectTimeout(8, TimeUnit.SECONDS)
            .readTimeout(12, TimeUnit.SECONDS)
            .build()
    }
}
