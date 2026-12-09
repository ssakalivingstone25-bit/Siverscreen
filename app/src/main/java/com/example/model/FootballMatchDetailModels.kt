package com.example.model

import androidx.compose.runtime.Immutable
import com.example.data.repository.FootballHighlightsParser
import org.json.JSONArray
import org.json.JSONObject
import java.util.Locale

enum class MatchDetailTab(val label: String) {
    SUMMARY("Summary / Live"),
    LINEUPS("Lineups"),
    HIGHLIGHTS("Highlights"),
    STANDINGS("Standings")
}

enum class MatchEventType {
    GOAL,
    OWN_GOAL,
    PENALTY_GOAL,
    YELLOW_CARD,
    RED_CARD,
    SUBSTITUTION,
    VAR,
    OTHER
}

@Immutable
data class MatchKeyEvent(
    val id: String,
    val minuteLabel: String,
    val minuteSortOrder: Int,
    val type: MatchEventType,
    val isHomeTeam: Boolean,
    val teamName: String,
    val primaryPlayer: String,
    val secondaryPlayer: String = "",
    val detailText: String = ""
)

@Immutable
data class MatchStatPair(
    val label: String,
    val homeValue: String,
    val awayValue: String
)

@Immutable
data class MatchPlayerSlot(
    val id: String,
    val name: String,
    val shortName: String,
    val jerseyNumber: String,
    val positionCode: String,
    val isStarter: Boolean,
    val isCaptain: Boolean = false,
    val formationPlace: Int = 0,
    val goalsCount: Int = 0,
    val yellowCard: Boolean = false,
    val redCard: Boolean = false,
    val subbedMinute: String = ""
)

@Immutable
data class TeamMatchLineup(
    val teamName: String,
    val teamShort: String,
    val teamLogoUrl: String,
    val formation: String,
    val starters: List<MatchPlayerSlot>,
    val bench: List<MatchPlayerSlot>,
    val coachName: String = ""
)

@Immutable
data class FootballMatchSummary(
    val match: FootballMatch,
    val referee: String = "",
    val attendance: String = "",
    val keyEvents: List<MatchKeyEvent> = emptyList(),
    val teamStats: List<MatchStatPair> = emptyList(),
    val homeLineup: TeamMatchLineup? = null,
    val awayLineup: TeamMatchLineup? = null,
    val standings: List<FootballStandingRow> = emptyList(),
    val relatedHighlights: List<FootballHighlight> = emptyList(),
    val isExactHighlightMatch: Boolean = false
)

@Immutable
data class MatchDetailUiState(
    val match: FootballMatch? = null,
    val summary: FootballMatchSummary? = null,
    val selectedTab: MatchDetailTab = MatchDetailTab.SUMMARY,
    val watchPartyMessages: List<WatchPartyMessage> = emptyList(),
    val isLoading: Boolean = false,
    val isRefreshing: Boolean = false,
    val errorMessage: String? = null
)

object FootballMatchDetailHelpers {

    const val LINEUP_AUTO_SELECT_WINDOW_MS = 60L * 60_000L

    fun visibleTabsForMatch(match: FootballMatch): List<MatchDetailTab> = buildList {
        add(MatchDetailTab.SUMMARY)
        add(MatchDetailTab.LINEUPS)
        if (match.phase == MatchStatusPhase.FINISHED) {
            add(MatchDetailTab.HIGHLIGHTS)
        }
        add(MatchDetailTab.STANDINGS)
    }

    /**
     * Auto-selects Lineups 45-60 mins before kickoff (0..60 mins pre-kickoff) so users
     * opening an upcoming fixture right before kickoff land immediately on confirmed XIs.
     */
    fun resolveInitialDetailTab(
        match: FootballMatch,
        nowMillis: Long = System.currentTimeMillis()
    ): MatchDetailTab {
        if (match.phase == MatchStatusPhase.UPCOMING && match.kickoffEpochMillis > 0L) {
            val msToKickoff = match.kickoffEpochMillis - nowMillis
            if (msToKickoff in 0L..LINEUP_AUTO_SELECT_WINDOW_MS) {
                return MatchDetailTab.LINEUPS
            }
        }
        return MatchDetailTab.SUMMARY
    }

    fun isPreMatchLineupWindow(
        match: FootballMatch,
        nowMillis: Long = System.currentTimeMillis()
    ): Boolean {
        if (match.phase != MatchStatusPhase.UPCOMING || match.kickoffEpochMillis <= 0L) return false
        val msToKickoff = match.kickoffEpochMillis - nowMillis
        return msToKickoff in 0L..LINEUP_AUTO_SELECT_WINDOW_MS
    }

    fun minutesUntilKickoff(
        match: FootballMatch,
        nowMillis: Long = System.currentTimeMillis()
    ): Long? {
        if (match.phase != MatchStatusPhase.UPCOMING || match.kickoffEpochMillis <= 0L) return null
        val diff = match.kickoffEpochMillis - nowMillis
        return if (diff >= 0L) (diff + 59_999L) / 60_000L else null
    }

    fun resolveLeagueCodeForMatch(match: FootballMatch): String {
        val rawCode = match.leagueCode.trim().lowercase(Locale.US)
        if (rawCode.isNotBlank() && rawCode != "all") return rawCode
        val name = match.leagueName.lowercase(Locale.US)
        return when {
            "uganda" in name -> FootballLeagueOption.UGANDA_PREMIER.apiCode
            "champions league" in name && "caf" in name -> FootballLeagueOption.CAF_CHAMPIONS.apiCode
            "champions league" in name || "uefa" in name -> FootballLeagueOption.CHAMPIONS_LEAGUE.apiCode
            "premier league" in name || "english" in name -> FootballLeagueOption.PREMIER_LEAGUE.apiCode
            "la liga" in name || "laliga" in name || "spanish" in name -> FootballLeagueOption.LA_LIGA.apiCode
            "serie a" in name || "italian" in name -> FootballLeagueOption.SERIE_A.apiCode
            "bundesliga" in name || "german" in name -> FootballLeagueOption.BUNDESLIGA.apiCode
            else -> "all"
        }
    }

    fun resolveStandingsLeagueOption(match: FootballMatch): FootballLeagueOption? {
        val code = resolveLeagueCodeForMatch(match)
        return FootballLeagueOption.entries.firstOrNull {
            it.apiCode.equals(code, ignoreCase = true) && it.supportsStandings
        }
    }

    fun matchHighlightsForFixture(
        match: FootballMatch,
        allHighlights: List<FootballHighlight>
    ): Pair<List<FootballHighlight>, Boolean> {
        if (allHighlights.isEmpty()) return emptyList<FootballHighlight>() to false

        val homeTokens = clubSearchTokens(match.homeName, match.homeShort)
        val awayTokens = clubSearchTokens(match.awayName, match.awayShort)

        val bothTeams = allHighlights.filter { h ->
            val hay = "${h.title} ${h.sourceName}".lowercase(Locale.US)
            homeTokens.any { it in hay } && awayTokens.any { it in hay }
        }
        if (bothTeams.isNotEmpty()) {
            return bothTeams.distinctBy { it.id } to true
        }

        val oneTeam = allHighlights.filter { h ->
            val hay = "${h.title} ${h.sourceName}".lowercase(Locale.US)
            (homeTokens.any { it in hay } || awayTokens.any { it in hay })
        }
        if (oneTeam.isNotEmpty()) {
            return oneTeam.distinctBy { it.id } to true
        }

        val filter = when (resolveLeagueCodeForMatch(match)) {
            FootballLeagueOption.CHAMPIONS_LEAGUE.apiCode -> HighlightFilter.UCL_EURO
            FootballLeagueOption.PREMIER_LEAGUE.apiCode -> HighlightFilter.PREMIER_LEAGUE
            FootballLeagueOption.LA_LIGA.apiCode -> HighlightFilter.LA_LIGA
            FootballLeagueOption.SERIE_A.apiCode,
            FootballLeagueOption.BUNDESLIGA.apiCode -> HighlightFilter.SERIE_A_BUNDESLIGA
            else -> HighlightFilter.ALL
        }
        val leagueMatches = allHighlights.filter { h ->
            filter == HighlightFilter.ALL ||
                h.competition.contains(match.leagueName, ignoreCase = true) ||
                FootballHighlightsParser.matchesFilter(h, filter)
        }.distinctBy { it.id }

        return leagueMatches to false
    }

    private fun clubSearchTokens(name: String, shortCode: String): List<String> {
        val stopWords = setOf("fc", "sc", "cf", "ac", "afc", "united", "utd", "city", "club", "de", "real", "sv", "as", "fk")
        val words = name.lowercase(Locale.US)
            .replace(Regex("[^a-z0-9 ]"), " ")
            .split(Regex("\\s+"))
            .filter { it.length >= 4 && it !in stopWords }
        val fullClean = name.trim().lowercase(Locale.US).takeIf { it.length >= 4 }
        return buildList {
            if (fullClean != null) add(fullClean)
            addAll(words)
            if (words.isEmpty() && shortCode.trim().length >= 3) {
                add(shortCode.trim().lowercase(Locale.US))
            }
        }.distinct()
    }

    fun matchStandingSide(row: FootballStandingRow, match: FootballMatch): StandingTeamSide {
        val rowName = row.teamName.trim().lowercase(Locale.US)
        val rowShort = row.teamShort.trim().lowercase(Locale.US)
        val homeName = match.homeName.trim().lowercase(Locale.US)
        val homeShort = match.homeShort.trim().lowercase(Locale.US)
        val awayName = match.awayName.trim().lowercase(Locale.US)
        val awayShort = match.awayShort.trim().lowercase(Locale.US)

        if (namesMatch(rowName, rowShort, homeName, homeShort)) return StandingTeamSide.HOME
        if (namesMatch(rowName, rowShort, awayName, awayShort)) return StandingTeamSide.AWAY
        return StandingTeamSide.NONE
    }

    private fun namesMatch(aName: String, aShort: String, bName: String, bShort: String): Boolean {
        if (aName.isNotBlank() && bName.isNotBlank()) {
            if (aName == bName || aName.contains(bName) || bName.contains(aName)) return true
        }
        return aShort.length >= 3 && bShort.length >= 3 && aShort == bShort
    }

    /**
     * Arranges 11 starting players into horizontal pitch rows from GK (index 0) up to forwards.
     */
    fun arrangeFormationRows(
        formation: String,
        starters: List<MatchPlayerSlot>
    ): List<List<MatchPlayerSlot>> {
        if (starters.isEmpty()) return emptyList()
        val ordered = starters.sortedWith(
            compareBy<MatchPlayerSlot> {
                if (it.formationPlace > 0) it.formationPlace else positionOrder(it.positionCode)
            }.thenBy { it.jerseyNumber.toIntOrNull() ?: 99 }
        )

        val parsedCounts = formation.split("-", " ")
            .mapNotNull { it.trim().toIntOrNull() }
            .filter { it in 1..6 }

        val targetRows = if (parsedCounts.isNotEmpty() && parsedCounts.sum() + 1 == ordered.size) {
            listOf(1) + parsedCounts
        } else if (ordered.size == 11) {
            listOf(1, 4, 3, 3)
        } else {
            val gkCount = ordered.count { it.positionCode.equals("GK", ignoreCase = true) || it.formationPlace == 1 }
                .coerceAtLeast(1)
            val outfield = (ordered.size - gkCount).coerceAtLeast(0)
            if (outfield == 0) listOf(ordered.size)
            else listOf(gkCount) + listOf((outfield + 1) / 2, outfield - (outfield + 1) / 2).filter { it > 0 }
        }

        val rows = ArrayList<List<MatchPlayerSlot>>(targetRows.size)
        var cursor = 0
        for (count in targetRows) {
            if (cursor >= ordered.size) break
            val end = (cursor + count).coerceAtMost(ordered.size)
            rows.add(ordered.subList(cursor, end))
            cursor = end
        }
        if (cursor < ordered.size) {
            rows.add(ordered.subList(cursor, ordered.size))
        }
        return rows
    }

    private fun positionOrder(code: String): Int = when (code.uppercase(Locale.US)) {
        "G", "GK" -> 1
        "D", "DF", "DEF", "CB", "LB", "RB", "WB", "LWB", "RWB" -> 2
        "M", "MF", "MID", "CM", "CDM", "CAM", "LM", "RM", "DM", "AM" -> 3
        "F", "FW", "FWD", "ST", "CF", "LW", "RW" -> 4
        else -> 5
    }
}

enum class StandingTeamSide {
    HOME,
    AWAY,
    NONE
}

object FootballMatchSummaryParser {

    fun parseMatchSummary(
        rawJson: String,
        fallbackMatch: FootballMatch,
        standings: List<FootballStandingRow> = emptyList(),
        relatedHighlights: List<FootballHighlight> = emptyList(),
        isExactHighlightMatch: Boolean = false
    ): FootballMatchSummary {
        if (rawJson.isBlank()) {
            return FootballMatchSummary(
                match = fallbackMatch,
                standings = standings,
                relatedHighlights = relatedHighlights,
                isExactHighlightMatch = isExactHighlightMatch
            )
        }
        val root = runCatching { JSONObject(rawJson) }.getOrNull()
            ?: return FootballMatchSummary(
                match = fallbackMatch,
                standings = standings,
                relatedHighlights = relatedHighlights,
                isExactHighlightMatch = isExactHighlightMatch
            )

        val headerComp = root.optJSONObject("header")
            ?.optJSONArray("competitions")
            ?.optJSONObject(0)

        var homeTeamId = ""
        var awayTeamId = ""
        var resolvedMatch = fallbackMatch

        if (headerComp != null) {
            val competitors = headerComp.optJSONArray("competitors")
            var homeObj: JSONObject? = null
            var awayObj: JSONObject? = null
            if (competitors != null) {
                for (i in 0 until competitors.length()) {
                    val comp = competitors.optJSONObject(i) ?: continue
                    when (comp.optSafeString("homeAway").lowercase(Locale.US)) {
                        "home" -> homeObj = comp
                        "away" -> awayObj = comp
                    }
                }
            }
            homeTeamId = homeObj?.optJSONObject("team")?.optSafeString("id").orEmpty()
                .ifBlank { homeObj?.optSafeString("id").orEmpty() }
            awayTeamId = awayObj?.optJSONObject("team")?.optSafeString("id").orEmpty()
                .ifBlank { awayObj?.optSafeString("id").orEmpty() }

            val statusObj = headerComp.optJSONObject("status")
            val statusType = statusObj?.optJSONObject("type")
            val stateRaw = statusType?.optSafeString("state").orEmpty().lowercase(Locale.US)
            val updatedPhase = when (stateRaw) {
                "in" -> MatchStatusPhase.LIVE
                "post" -> MatchStatusPhase.FINISHED
                "pre" -> MatchStatusPhase.UPCOMING
                else -> fallbackMatch.phase
            }
            val clock = statusObj?.optSafeString("displayClock").orEmpty()
                .ifBlank { fallbackMatch.clockLabel }
            val shortDetail = statusType?.optSafeString("shortDetail").orEmpty()
            val updatedStatus = when (updatedPhase) {
                MatchStatusPhase.LIVE -> shortDetail.ifBlank { fallbackMatch.statusLabel }
                MatchStatusPhase.FINISHED -> shortDetail.ifBlank { "FT" }
                MatchStatusPhase.UPCOMING -> fallbackMatch.statusLabel
            }

            val homeScore = if (updatedPhase == MatchStatusPhase.UPCOMING) {
                "-"
            } else {
                homeObj?.optSafeString("score").orEmpty().ifBlank { fallbackMatch.homeScore }
            }
            val awayScore = if (updatedPhase == MatchStatusPhase.UPCOMING) {
                "-"
            } else {
                awayObj?.optSafeString("score").orEmpty().ifBlank { fallbackMatch.awayScore }
            }

            resolvedMatch = fallbackMatch.copy(
                phase = updatedPhase,
                clockLabel = if (updatedPhase == MatchStatusPhase.LIVE) clock else "",
                statusLabel = updatedStatus,
                homeScore = homeScore,
                awayScore = awayScore
            )
        }

        val gameInfo = root.optJSONObject("gameInfo")
        val referee = gameInfo?.optJSONArray("officials")
            ?.optJSONObject(0)
            ?.optSafeString("displayName")
            .orEmpty()
        val venueFromGameInfo = gameInfo?.optJSONObject("venue")?.optSafeString("fullName").orEmpty()
        if (venueFromGameInfo.isNotBlank() && resolvedMatch.venueName.isBlank()) {
            resolvedMatch = resolvedMatch.copy(venueName = venueFromGameInfo)
        }
        val attendanceInt = gameInfo?.optInt("attendance", 0) ?: 0
        val attendance = if (attendanceInt > 0) "%,d".format(Locale.US, attendanceInt) else ""

        val keyEvents = parseKeyEvents(
            root = root,
            headerComp = headerComp,
            homeTeamId = homeTeamId,
            awayTeamId = awayTeamId,
            homeName = resolvedMatch.homeName,
            awayName = resolvedMatch.awayName
        )

        val latestGoalEvent = keyEvents.lastOrNull {
            it.type == MatchEventType.GOAL ||
                it.type == MatchEventType.PENALTY_GOAL ||
                it.type == MatchEventType.OWN_GOAL
        }
        val latestSummaryGoalText = latestGoalEvent?.let { ev ->
            val teamTag = when (ev.type) {
                MatchEventType.PENALTY_GOAL -> " (P)"
                MatchEventType.OWN_GOAL -> " (OG)"
                else -> ""
            }
            listOf(ev.minuteLabel, "${ev.primaryPlayer}$teamTag")
                .filter { it.isNotBlank() && it != "•" }
                .joinToString(" • ")
        }.orEmpty()
        if (latestSummaryGoalText.isNotBlank()) {
            resolvedMatch = resolvedMatch.copy(
                latestGoalText = latestSummaryGoalText,
                latestGoalTeamId = if (latestGoalEvent?.isHomeTeam == true) homeTeamId else awayTeamId
            )
        }

        val teamStats = parseTeamStats(
            root = root,
            homeTeamId = homeTeamId,
            awayTeamId = awayTeamId,
            homeName = resolvedMatch.homeName,
            awayName = resolvedMatch.awayName
        )

        val (homeLineup, awayLineup) = parseRosters(
            root = root,
            homeTeamId = homeTeamId,
            awayTeamId = awayTeamId,
            match = resolvedMatch,
            keyEvents = keyEvents
        )

        return FootballMatchSummary(
            match = resolvedMatch,
            referee = referee,
            attendance = attendance,
            keyEvents = keyEvents,
            teamStats = teamStats,
            homeLineup = homeLineup,
            awayLineup = awayLineup,
            standings = standings,
            relatedHighlights = relatedHighlights,
            isExactHighlightMatch = isExactHighlightMatch
        )
    }

    private fun parseKeyEvents(
        root: JSONObject,
        headerComp: JSONObject?,
        homeTeamId: String,
        awayTeamId: String,
        homeName: String,
        awayName: String
    ): List<MatchKeyEvent> {
        val events = ArrayList<MatchKeyEvent>()
        val seenKeys = HashSet<String>()

        fun addEvent(ev: MatchKeyEvent) {
            val dedupKey = "${ev.minuteLabel}_${ev.type.name}_${ev.primaryPlayer.lowercase(Locale.US)}_${ev.isHomeTeam}"
            if (seenKeys.add(dedupKey)) {
                events.add(ev)
            }
        }

        val keyEventsArray = root.optJSONArray("keyEvents")
        if (keyEventsArray != null) {
            for (i in 0 until keyEventsArray.length()) {
                val obj = keyEventsArray.optJSONObject(i) ?: continue
                val typeObj = obj.optJSONObject("type")
                val typeText = typeObj?.optSafeString("text").orEmpty()
                val text = obj.optSafeString("text")
                val shortText = obj.optSafeString("shortText")
                val clockDisplay = obj.optJSONObject("clock")?.optSafeString("displayValue").orEmpty()
                    .ifBlank { extractMinuteFromText(text) }

                val teamObj = obj.optJSONObject("team")
                val teamId = teamObj?.optSafeString("id").orEmpty()
                val teamDisplay = teamObj?.optSafeString("displayName").orEmpty()
                val isHome = resolveIsHomeTeam(teamId, teamDisplay, homeTeamId, awayTeamId, homeName, awayName)

                val participants = obj.optJSONArray("participants")
                val p1 = participants?.optJSONObject(0)?.optJSONObject("athlete")?.optSafeString("displayName").orEmpty()
                    .ifBlank { participants?.optJSONObject(0)?.optSafeString("displayName").orEmpty() }
                val p2 = participants?.optJSONObject(1)?.optJSONObject("athlete")?.optSafeString("displayName").orEmpty()
                    .ifBlank { participants?.optJSONObject(1)?.optSafeString("displayName").orEmpty() }

                val eventType = classifyEventType(
                    typeText = typeText,
                    text = "$shortText $text",
                    isScoring = obj.optBoolean("scoringPlay", false),
                    isOwnGoal = obj.optBoolean("ownGoal", false),
                    isPenalty = obj.optBoolean("penaltyKick", false),
                    isYellow = obj.optBoolean("yellowCard", false),
                    isRed = obj.optBoolean("redCard", false)
                )

                if (p1.isBlank() && text.isBlank() && typeText.isBlank()) continue
                addEvent(
                    MatchKeyEvent(
                        id = obj.optSafeString("id").ifBlank { "ke_$i" },
                        minuteLabel = clockDisplay.ifBlank { "•" },
                        minuteSortOrder = parseMinuteSortOrder(clockDisplay),
                        type = eventType,
                        isHomeTeam = isHome,
                        teamName = teamDisplay.ifBlank { if (isHome) homeName else awayName },
                        primaryPlayer = p1.ifBlank { shortText.ifBlank { typeText.ifBlank { "Match Event" } } },
                        secondaryPlayer = p2,
                        detailText = shortText.ifBlank { text }
                    )
                )
            }
        }

        val detailsArray = headerComp?.optJSONArray("details")
        if (detailsArray != null) {
            for (i in 0 until detailsArray.length()) {
                val obj = detailsArray.optJSONObject(i) ?: continue
                val typeText = obj.optJSONObject("type")?.optSafeString("text").orEmpty()
                val clockDisplay = obj.optJSONObject("clock")?.optSafeString("displayValue").orEmpty()
                val teamObj = obj.optJSONObject("team")
                val teamId = teamObj?.optSafeString("id").orEmpty()
                val teamDisplay = teamObj?.optSafeString("displayName").orEmpty()
                val isHome = resolveIsHomeTeam(teamId, teamDisplay, homeTeamId, awayTeamId, homeName, awayName)

                val athletes = obj.optJSONArray("athletesInvolved")
                val p1 = athletes?.optJSONObject(0)?.optSafeString("displayName").orEmpty()
                val p2 = athletes?.optJSONObject(1)?.optSafeString("displayName").orEmpty()

                val eventType = classifyEventType(
                    typeText = typeText,
                    text = typeText,
                    isScoring = obj.optBoolean("scoringPlay", false),
                    isOwnGoal = obj.optBoolean("ownGoal", false),
                    isPenalty = obj.optBoolean("penaltyKick", false),
                    isYellow = obj.optBoolean("yellowCard", false),
                    isRed = obj.optBoolean("redCard", false)
                )

                if (p1.isBlank() && typeText.isBlank()) continue
                addEvent(
                    MatchKeyEvent(
                        id = "det_$i",
                        minuteLabel = clockDisplay.ifBlank { "•" },
                        minuteSortOrder = parseMinuteSortOrder(clockDisplay),
                        type = eventType,
                        isHomeTeam = isHome,
                        teamName = teamDisplay.ifBlank { if (isHome) homeName else awayName },
                        primaryPlayer = p1.ifBlank { typeText },
                        secondaryPlayer = p2,
                        detailText = typeText
                    )
                )
            }
        }

        return events.sortedBy { it.minuteSortOrder }
    }

    private fun parseTeamStats(
        root: JSONObject,
        homeTeamId: String,
        awayTeamId: String,
        homeName: String,
        awayName: String
    ): List<MatchStatPair> {
        val teams = root.optJSONObject("boxscore")?.optJSONArray("teams") ?: return emptyList()
        if (teams.length() < 2) return emptyList()

        var homeStatsArr: JSONArray? = null
        var awayStatsArr: JSONArray? = null
        for (i in 0 until teams.length()) {
            val t = teams.optJSONObject(i) ?: continue
            val teamObj = t.optJSONObject("team")
            val tId = teamObj?.optSafeString("id").orEmpty()
            val tName = teamObj?.optSafeString("displayName").orEmpty()
            val homeAway = t.optSafeString("homeAway").lowercase(Locale.US)
            val isHome = when {
                homeAway == "home" -> true
                homeAway == "away" -> false
                else -> resolveIsHomeTeam(tId, tName, homeTeamId, awayTeamId, homeName, awayName)
            }
            if (isHome) homeStatsArr = t.optJSONArray("statistics")
            else awayStatsArr = t.optJSONArray("statistics")
        }
        if (homeStatsArr == null || awayStatsArr == null) return emptyList()

        val homeMap = HashMap<String, String>()
        val awayMap = HashMap<String, String>()
        for (i in 0 until homeStatsArr.length()) {
            val st = homeStatsArr.optJSONObject(i) ?: continue
            val name = st.optSafeString("name")
            val valStr = st.optSafeString("displayValue")
            if (name.isNotBlank() && valStr.isNotBlank()) homeMap[name] = valStr
        }
        for (i in 0 until awayStatsArr.length()) {
            val st = awayStatsArr.optJSONObject(i) ?: continue
            val name = st.optSafeString("name")
            val valStr = st.optSafeString("displayValue")
            if (name.isNotBlank() && valStr.isNotBlank()) awayMap[name] = valStr
        }

        val desiredStats = listOf(
            "possessionPct" to "Possession",
            "totalShots" to "Total Shots",
            "shotsOnTarget" to "Shots on Target",
            "wonCorners" to "Corners",
            "foulsCommitted" to "Fouls",
            "yellowCards" to "Yellow Cards",
            "redCards" to "Red Cards"
        )

        return desiredStats.mapNotNull { (key, label) ->
            val h = homeMap[key]
            val a = awayMap[key]
            if (h != null && a != null) {
                val hDisplay = if (key == "possessionPct" && !h.endsWith("%")) "$h%" else h
                val aDisplay = if (key == "possessionPct" && !a.endsWith("%")) "$a%" else a
                MatchStatPair(label = label, homeValue = hDisplay, awayValue = aDisplay)
            } else {
                null
            }
        }
    }

    private fun parseRosters(
        root: JSONObject,
        homeTeamId: String,
        awayTeamId: String,
        match: FootballMatch,
        keyEvents: List<MatchKeyEvent>
    ): Pair<TeamMatchLineup?, TeamMatchLineup?> {
        val rostersArr = root.optJSONArray("rosters") ?: return null to null
        var homeLineup: TeamMatchLineup? = null
        var awayLineup: TeamMatchLineup? = null

        for (i in 0 until rostersArr.length()) {
            val rObj = rostersArr.optJSONObject(i) ?: continue
            val teamObj = rObj.optJSONObject("team")
            val tId = teamObj?.optSafeString("id").orEmpty()
            val tName = teamObj?.optSafeString("displayName").orEmpty()
            val homeAway = rObj.optSafeString("homeAway").lowercase(Locale.US)
            val isHome = when {
                homeAway == "home" -> true
                homeAway == "away" -> false
                else -> resolveIsHomeTeam(tId, tName, homeTeamId, awayTeamId, match.homeName, match.awayName)
            }

            val formation = rObj.optSafeString("formation").ifBlank { "4-3-3" }
            val teamEvents = keyEvents.filter { it.isHomeTeam == isHome }
            val rosterEntries = rObj.optJSONArray("roster") ?: continue

            val starters = ArrayList<MatchPlayerSlot>()
            val bench = ArrayList<MatchPlayerSlot>()

            for (pIdx in 0 until rosterEntries.length()) {
                val pObj = rosterEntries.optJSONObject(pIdx) ?: continue
                val athlete = pObj.optJSONObject("athlete") ?: continue
                val fullName = athlete.optSafeString("displayName").ifBlank { athlete.optSafeString("fullName") }
                if (fullName.isBlank()) continue
                val shortName = athlete.optSafeString("shortName")
                    .ifBlank { fullName.substringAfterLast(' ') }
                val jersey = pObj.optSafeString("jersey")
                val posAbbr = pObj.optJSONObject("position")?.optSafeString("abbreviation").orEmpty()
                    .ifBlank { "MF" }
                val isStarter = pObj.optBoolean("starter", false)
                val isCaptain = pObj.optBoolean("captain", false)
                val formationPlace = pObj.optInt("formationPlace", 0)

                val playerEvents = teamEvents.filter { ev ->
                    namesRoughlyEqual(ev.primaryPlayer, fullName, shortName) ||
                        namesRoughlyEqual(ev.secondaryPlayer, fullName, shortName)
                }
                val goalsCount = playerEvents.count { ev ->
                    (ev.type == MatchEventType.GOAL || ev.type == MatchEventType.PENALTY_GOAL) &&
                        namesRoughlyEqual(ev.primaryPlayer, fullName, shortName)
                }
                val hasYellow = playerEvents.any {
                    it.type == MatchEventType.YELLOW_CARD && namesRoughlyEqual(it.primaryPlayer, fullName, shortName)
                }
                val hasRed = playerEvents.any {
                    it.type == MatchEventType.RED_CARD && namesRoughlyEqual(it.primaryPlayer, fullName, shortName)
                }
                val subMinute = playerEvents.firstOrNull { it.type == MatchEventType.SUBSTITUTION }
                    ?.minuteLabel.orEmpty()

                val slot = MatchPlayerSlot(
                    id = athlete.optSafeString("id").ifBlank { "p_${i}_$pIdx" },
                    name = fullName,
                    shortName = shortName,
                    jerseyNumber = jersey,
                    positionCode = posAbbr,
                    isStarter = isStarter,
                    isCaptain = isCaptain,
                    formationPlace = formationPlace,
                    goalsCount = goalsCount,
                    yellowCard = hasYellow,
                    redCard = hasRed,
                    subbedMinute = subMinute
                )
                if (isStarter) starters.add(slot) else bench.add(slot)
            }

            if (starters.isEmpty() && bench.isEmpty()) continue
            val lineup = TeamMatchLineup(
                teamName = tName.ifBlank { if (isHome) match.homeName else match.awayName },
                teamShort = teamObj?.optSafeString("abbreviation").orEmpty()
                    .ifBlank { if (isHome) match.homeShort else match.awayShort },
                teamLogoUrl = teamObj?.optSafeString("logo").orEmpty()
                    .ifBlank { if (isHome) match.homeLogoUrl else match.awayLogoUrl },
                formation = formation,
                starters = starters,
                bench = bench,
                coachName = rObj.optJSONObject("coach")?.optSafeString("displayName").orEmpty()
            )
            if (isHome) homeLineup = lineup else awayLineup = lineup
        }

        return homeLineup to awayLineup
    }

    private fun resolveIsHomeTeam(
        teamId: String,
        teamDisplay: String,
        homeTeamId: String,
        awayTeamId: String,
        homeName: String,
        awayName: String
    ): Boolean {
        if (teamId.isNotBlank()) {
            if (teamId == homeTeamId) return true
            if (teamId == awayTeamId) return false
        }
        val clean = teamDisplay.lowercase(Locale.US)
        val homeClean = homeName.lowercase(Locale.US)
        val awayClean = awayName.lowercase(Locale.US)
        return when {
            clean.isNotBlank() && (clean == homeClean || homeClean.contains(clean) || clean.contains(homeClean)) -> true
            clean.isNotBlank() && (clean == awayClean || awayClean.contains(clean) || clean.contains(awayClean)) -> false
            else -> true
        }
    }

    private fun classifyEventType(
        typeText: String,
        text: String,
        isScoring: Boolean,
        isOwnGoal: Boolean,
        isPenalty: Boolean,
        isYellow: Boolean,
        isRed: Boolean
    ): MatchEventType {
        val hay = "$typeText $text".lowercase(Locale.US)
        return when {
            isOwnGoal || "own goal" in hay -> MatchEventType.OWN_GOAL
            isPenalty || ("penalty" in hay && ("goal" in hay || isScoring || "scored" in hay)) -> MatchEventType.PENALTY_GOAL
            isScoring || "goal" in hay -> MatchEventType.GOAL
            isRed || "red card" in hay -> MatchEventType.RED_CARD
            isYellow || "yellow card" in hay -> MatchEventType.YELLOW_CARD
            "substitution" in hay || "sub" == typeText.lowercase(Locale.US) -> MatchEventType.SUBSTITUTION
            "var" in hay -> MatchEventType.VAR
            else -> MatchEventType.OTHER
        }
    }

    private fun namesRoughlyEqual(eventName: String, fullName: String, shortName: String): Boolean {
        val ev = eventName.trim().lowercase(Locale.US)
        if (ev.isBlank()) return false
        val full = fullName.trim().lowercase(Locale.US)
        val sh = shortName.trim().lowercase(Locale.US)
        if (ev == full || ev == sh) return true
        val evLast = ev.substringAfterLast(' ')
        val fullLast = full.substringAfterLast(' ')
        return evLast.length >= 3 && evLast == fullLast
    }

    private fun parseMinuteSortOrder(clock: String): Int {
        val cleaned = clock.replace("'", "").trim()
        if (cleaned.isBlank()) return 999
        val parts = cleaned.split("+")
        val base = parts.getOrNull(0)?.trim()?.toIntOrNull() ?: return 999
        val added = parts.getOrNull(1)?.trim()?.toIntOrNull() ?: 0
        return base * 100 + added
    }

    private fun extractMinuteFromText(text: String): String {
        val match = Regex("(\\d{1,3}(?:\\+\\d{1,2})?)'").find(text)
        return match?.value.orEmpty()
    }

    private fun JSONObject.optSafeString(key: String): String {
        if (isNull(key)) return ""
        val raw = optString(key, "").trim()
        return if (raw.equals("null", ignoreCase = true)) "" else raw
    }
}
