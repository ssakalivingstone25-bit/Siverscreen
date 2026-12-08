package com.example.model

import androidx.annotation.Keep
import androidx.compose.runtime.Immutable
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone

enum class FootballLeagueOption(
    val apiCode: String,
    val label: String,
    val supportsStandings: Boolean
) {
    TOP_MATCHES("all", "Top Matches", supportsStandings = false),
    UGANDA_PREMIER("uga.1", "Uganda PL", supportsStandings = true),
    PREMIER_LEAGUE("eng.1", "Premier League", supportsStandings = true),
    CHAMPIONS_LEAGUE("uefa.champions", "Champions League", supportsStandings = true),
    CAF_CHAMPIONS("caf.champions", "CAF Champions", supportsStandings = false),
    LA_LIGA("esp.1", "La Liga", supportsStandings = true),
    SERIE_A("ita.1", "Serie A", supportsStandings = true),
    BUNDESLIGA("ger.1", "Bundesliga", supportsStandings = true)
}

enum class MatchStatusPhase {
    LIVE,
    UPCOMING,
    FINISHED
}

@Immutable
data class FootballMatch(
    val id: String,
    val leagueCode: String,
    val leagueName: String,
    val homeName: String,
    val homeShort: String,
    val homeLogoUrl: String,
    val homeScore: String,
    val awayName: String,
    val awayShort: String,
    val awayLogoUrl: String,
    val awayScore: String,
    val statusLabel: String,
    val clockLabel: String,
    val phase: MatchStatusPhase,
    val venueName: String,
    val kickoffEpochMillis: Long,
    val broadcastLabel: String,
    val latestGoalText: String = "",
    val latestGoalTeamId: String = ""
)

@Immutable
data class FootballStandingRow(
    val rank: Int,
    val teamName: String,
    val teamShort: String,
    val teamLogoUrl: String,
    val played: Int,
    val won: Int,
    val drawn: Int,
    val lost: Int,
    val goalDiff: String,
    val points: Int
)

@Keep
@IgnoreExtraProperties
data class LiveMatchChannel(
    @DocumentId val id: String = "",
    val publisherId: String = "",
    val matchTitle: String = "",
    val competition: String = "",
    val homeTeam: String = "",
    val awayTeam: String = "",
    val streamUrl: String = "",
    val qualityLabel: String = "HD Live",
    val kickoffInfo: String = "LIVE NOW",
    val liveNow: Boolean = true,
    val active: Boolean = true,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    fun toPublishedMovie(): PublishedMovie = PublishedMovie(
        id = "match_$id",
        publisherId = publisherId,
        title = matchTitle.ifBlank {
            listOf(homeTeam, awayTeam).filter { it.isNotBlank() }.joinToString(" vs ")
        }.ifBlank { "Live Match" },
        overview = competition,
        streamUrl = streamUrl,
        releaseYear = kickoffInfo,
        vjName = competition.ifBlank { "Matchday Live" },
        isPublished = active
    )

    companion object {
        fun createPayload(
            publisherId: String,
            matchTitle: String,
            competition: String,
            homeTeam: String,
            awayTeam: String,
            streamUrl: String,
            qualityLabel: String,
            kickoffInfo: String,
            liveNow: Boolean,
            active: Boolean
        ): Map<String, Any> = mapOf(
            "publisherId" to publisherId,
            "matchTitle" to matchTitle.trim().take(160).ifBlank { "Live Match" },
            "competition" to competition.trim().take(100).ifBlank { "Football Live" },
            "homeTeam" to homeTeam.trim().take(80),
            "awayTeam" to awayTeam.trim().take(80),
            "streamUrl" to streamUrl.trim().take(1000),
            "qualityLabel" to qualityLabel.trim().take(40).ifBlank { "HD Live" },
            "kickoffInfo" to kickoffInfo.trim().take(80).ifBlank { if (liveNow) "LIVE NOW" else "Upcoming" },
            "liveNow" to liveNow,
            "active" to active,
            "createdAt" to FieldValue.serverTimestamp(),
            "updatedAt" to FieldValue.serverTimestamp()
        )

        fun updatePayload(
            matchTitle: String,
            competition: String,
            homeTeam: String,
            awayTeam: String,
            streamUrl: String,
            qualityLabel: String,
            kickoffInfo: String,
            liveNow: Boolean,
            active: Boolean
        ): Map<String, Any> = mapOf(
            "matchTitle" to matchTitle.trim().take(160).ifBlank { "Live Match" },
            "competition" to competition.trim().take(100).ifBlank { "Football Live" },
            "homeTeam" to homeTeam.trim().take(80),
            "awayTeam" to awayTeam.trim().take(80),
            "streamUrl" to streamUrl.trim().take(1000),
            "qualityLabel" to qualityLabel.trim().take(40).ifBlank { "HD Live" },
            "kickoffInfo" to kickoffInfo.trim().take(80).ifBlank { if (liveNow) "LIVE NOW" else "Upcoming" },
            "liveNow" to liveNow,
            "active" to active,
            "updatedAt" to FieldValue.serverTimestamp()
        )
    }
}

object FootballScoreParser {

    fun parseScoreboard(
        rawJson: String,
        leagueCode: String,
        fallbackLeagueName: String,
        nowMillis: Long = System.currentTimeMillis()
    ): List<FootballMatch> {
        if (rawJson.isBlank()) return emptyList()
        val root = runCatching { JSONObject(rawJson) }.getOrNull() ?: return emptyList()
        val topLeagueName = root.optJSONArray("leagues")
            ?.optJSONObject(0)
            ?.optString("name")
            ?.takeIf { it.isNotBlank() }
            ?: fallbackLeagueName

        val events = root.optJSONArray("events") ?: return emptyList()
        val parsed = ArrayList<FootballMatch>(events.length())

        for (i in 0 until events.length()) {
            val ev = events.optJSONObject(i) ?: continue
            val id = ev.optString("id").trim().ifBlank { "ev_$i" }
            val comp = ev.optJSONArray("competitions")?.optJSONObject(0) ?: continue
            val competitors = comp.optJSONArray("competitors") ?: continue
            if (competitors.length() < 2) continue

            var homeObj = competitors.optJSONObject(0)
            var awayObj = competitors.optJSONObject(1)
            for (c in 0 until competitors.length()) {
                val cand = competitors.optJSONObject(c) ?: continue
                when (cand.optString("homeAway").lowercase(Locale.US)) {
                    "home" -> homeObj = cand
                    "away" -> awayObj = cand
                }
            }
            if (homeObj == null || awayObj == null) continue

            val homeTeam = homeObj.optJSONObject("team")
            val awayTeam = awayObj.optJSONObject("team")

            val homeName = homeTeam?.optString("displayName").orEmpty().ifBlank { "Home" }
            val awayName = awayTeam?.optString("displayName").orEmpty().ifBlank { "Away" }
            val homeShort = homeTeam?.optString("abbreviation").orEmpty()
                .ifBlank { homeName.take(3).uppercase(Locale.US) }
            val awayShort = awayTeam?.optString("abbreviation").orEmpty()
                .ifBlank { awayName.take(3).uppercase(Locale.US) }

            val statusObj = comp.optJSONObject("status") ?: ev.optJSONObject("status")
            val statusType = statusObj?.optJSONObject("type")
            val stateRaw = statusType?.optString("state").orEmpty().lowercase(Locale.US)
            val phase = when (stateRaw) {
                "in" -> MatchStatusPhase.LIVE
                "post" -> MatchStatusPhase.FINISHED
                else -> MatchStatusPhase.UPCOMING
            }

            val dateIso = ev.optString("date").trim()
            val kickoffEpoch = parseIsoUtcMillis(dateIso)

            val shortDetail = statusType?.optString("shortDetail").orEmpty().trim()
            val displayClock = statusObj?.optString("displayClock").orEmpty().trim()
            val statusLabel = when (phase) {
                MatchStatusPhase.LIVE -> shortDetail.ifBlank { "LIVE" }
                MatchStatusPhase.FINISHED -> shortDetail.ifBlank { "FT" }
                MatchStatusPhase.UPCOMING -> {
                    if (kickoffEpoch > 0L) formatKickoffLabel(kickoffEpoch, nowMillis)
                    else shortDetail.ifBlank { "Scheduled" }
                }
            }

            val homeScore = if (phase == MatchStatusPhase.UPCOMING) "-" else homeObj.optString("score", "0")
            val awayScore = if (phase == MatchStatusPhase.UPCOMING) "-" else awayObj.optString("score", "0")

            val compLeagueName = ev.optJSONObject("season")?.optString("slug")
                ?.takeIf { false } // prefer real league name
                ?: comp.optJSONObject("league")?.optString("name")?.takeIf { it.isNotBlank() }
                ?: ev.optString("leagueName").takeIf { it.isNotBlank() }
                ?: topLeagueName

            val venueName = comp.optJSONObject("venue")?.optString("fullName")
                ?.takeIf { it.isNotBlank() }
                ?: ev.optJSONObject("venue")?.optString("fullName").orEmpty()

            val broadcasts = comp.optJSONArray("broadcasts")
            val broadcastLabel = if (broadcasts != null && broadcasts.length() > 0) {
                val names = broadcasts.optJSONObject(0)?.optJSONArray("names")
                if (names != null && names.length() > 0) names.optString(0) else ""
            } else {
                ""
            }

            val detailsArr = comp.optJSONArray("details")
            var latestGoalText = ""
            var latestGoalTeamId = ""
            if (detailsArr != null && detailsArr.length() > 0) {
                for (d in detailsArr.length() - 1 downTo 0) {
                    val detailObj = detailsArr.optJSONObject(d) ?: continue
                    val isScoring = detailObj.optBoolean("scoringPlay", false)
                    val typeText = detailObj.optJSONObject("type")?.optString("text").orEmpty().lowercase(Locale.US)
                    if (isScoring || "goal" in typeText) {
                        val minLabel = detailObj.optJSONObject("clock")?.optString("displayValue").orEmpty().trim()
                        val athleteName = detailObj.optJSONArray("athletesInvolved")
                            ?.optJSONObject(0)
                            ?.optString("displayName")
                            .orEmpty()
                            .trim()
                        latestGoalTeamId = detailObj.optJSONObject("team")?.optString("id").orEmpty().trim()
                        latestGoalText = listOf(minLabel, athleteName)
                            .filter { it.isNotBlank() }
                            .joinToString(" • ")
                        break
                    }
                }
            }

            parsed.add(
                FootballMatch(
                    id = id,
                    leagueCode = leagueCode,
                    leagueName = compLeagueName,
                    homeName = homeName,
                    homeShort = homeShort,
                    homeLogoUrl = homeTeam?.optString("logo").orEmpty(),
                    homeScore = homeScore,
                    awayName = awayName,
                    awayShort = awayShort,
                    awayLogoUrl = awayTeam?.optString("logo").orEmpty(),
                    awayScore = awayScore,
                    statusLabel = statusLabel,
                    clockLabel = if (phase == MatchStatusPhase.LIVE) displayClock else "",
                    phase = phase,
                    venueName = venueName,
                    kickoffEpochMillis = kickoffEpoch,
                    broadcastLabel = broadcastLabel,
                    latestGoalText = latestGoalText,
                    latestGoalTeamId = latestGoalTeamId
                )
            )
        }

        return parsed.sortedWith(
            compareBy<FootballMatch> {
                when (it.phase) {
                    MatchStatusPhase.LIVE -> 0
                    MatchStatusPhase.UPCOMING -> 1
                    MatchStatusPhase.FINISHED -> 2
                }
            }.thenBy {
                if (it.phase == MatchStatusPhase.FINISHED) -it.kickoffEpochMillis else it.kickoffEpochMillis
            }
        )
    }

    fun parseStandings(rawJson: String): List<FootballStandingRow> {
        if (rawJson.isBlank()) return emptyList()
        val root = runCatching { JSONObject(rawJson) }.getOrNull() ?: return emptyList()
        val children = root.optJSONArray("children") ?: return emptyList()
        val entries = children.optJSONObject(0)
            ?.optJSONObject("standings")
            ?.optJSONArray("entries")
            ?: return emptyList()

        val rows = ArrayList<FootballStandingRow>(entries.length())
        for (i in 0 until entries.length()) {
            val entry = entries.optJSONObject(i) ?: continue
            val team = entry.optJSONObject("team") ?: continue
            val stats = entry.optJSONArray("stats") ?: continue

            val statValues = HashMap<String, String>()
            for (s in 0 until stats.length()) {
                val st = stats.optJSONObject(s) ?: continue
                val key = st.optString("name").trim()
                val valStr = st.optString("displayValue").ifBlank { st.optString("value") }
                if (key.isNotBlank()) statValues[key] = valStr
            }

            val rank = statValues["rank"]?.toIntOrNull() ?: (i + 1)
            val played = statValues["gamesPlayed"]?.toIntOrNull() ?: 0
            val won = statValues["wins"]?.toIntOrNull() ?: 0
            val drawn = statValues["ties"]?.toIntOrNull() ?: 0
            val lost = statValues["losses"]?.toIntOrNull() ?: 0
            val gd = statValues["pointDifferential"].orEmpty().ifBlank { "0" }
            val pts = statValues["points"]?.toIntOrNull() ?: 0

            val logoUrl = team.optJSONArray("logos")?.optJSONObject(0)?.optString("href")
                ?: team.optString("logo")

            rows.add(
                FootballStandingRow(
                    rank = rank,
                    teamName = team.optString("displayName").ifBlank { team.optString("name", "Club") },
                    teamShort = team.optString("abbreviation").ifBlank { "FC" },
                    teamLogoUrl = logoUrl,
                    played = played,
                    won = won,
                    drawn = drawn,
                    lost = lost,
                    goalDiff = gd,
                    points = pts
                )
            )
        }
        return rows.sortedBy { it.rank }
    }

    fun parseIsoUtcMillis(iso: String): Long {
        if (iso.isBlank()) return 0L
        val patterns = listOf(
            "yyyy-MM-dd'T'HH:mm:ss'Z'",
            "yyyy-MM-dd'T'HH:mm'Z'"
        )
        for (pattern in patterns) {
            val fmt = SimpleDateFormat(pattern, Locale.US).apply {
                timeZone = TimeZone.getTimeZone("UTC")
            }
            val parsed = runCatching { fmt.parse(iso)?.time }.getOrNull()
            if (parsed != null) return parsed
        }
        return 0L
    }

    private fun formatKickoffLabel(epochMillis: Long, nowMillis: Long): String {
        val dayFmt = SimpleDateFormat("yyyyMMdd", Locale.getDefault())
        val timeFmt = SimpleDateFormat("HH:mm", Locale.getDefault())
        val kickoffDate = Date(epochMillis)
        val todayKey = dayFmt.format(Date(nowMillis))
        val tomorrowKey = dayFmt.format(Date(nowMillis + 86_400_000L))
        val matchDayKey = dayFmt.format(kickoffDate)
        val timeStr = timeFmt.format(kickoffDate)
        return when (matchDayKey) {
            todayKey -> "Today • $timeStr"
            tomorrowKey -> "Tomorrow • $timeStr"
            else -> SimpleDateFormat("MMM d • HH:mm", Locale.getDefault()).format(kickoffDate)
        }
    }
}
