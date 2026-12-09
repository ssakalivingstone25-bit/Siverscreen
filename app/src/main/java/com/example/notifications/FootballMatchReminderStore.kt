package com.example.notifications

import android.content.Context
import com.example.model.FootballLeagueOption
import com.example.model.FootballMatch
import com.example.model.MatchStatusPhase
import org.json.JSONArray
import org.json.JSONObject

enum class MatchReminderStage(val code: String, val leadMillis: Long) {
    ONE_HOUR("60m", 60L * 60L * 1000L),
    FIFTEEN_MINUTES("15m", 15L * 60L * 1000L),
    KICKOFF_LIVE("kickoff", 0L);

    companion object {
        fun fromCode(raw: String?): MatchReminderStage =
            entries.firstOrNull { it.code == raw } ?: KICKOFF_LIVE
    }
}

data class MatchReminderEntry(
    val matchKey: String,
    val matchId: String,
    val leagueCode: String,
    val leagueName: String,
    val homeName: String,
    val homeShort: String,
    val homeLogoUrl: String,
    val awayName: String,
    val awayShort: String,
    val awayLogoUrl: String,
    val kickoffEpochMillis: Long,
    val venueName: String,
    val broadcastLabel: String,
    val sent60m: Boolean = false,
    val sent15m: Boolean = false,
    val sentKickoff: Boolean = false,
    val lastHomeScore: String = "",
    val lastAwayScore: String = "",
    val lastNotifiedScore: String = ""
) {
    fun hasSent(stage: MatchReminderStage): Boolean = when (stage) {
        MatchReminderStage.ONE_HOUR -> sent60m
        MatchReminderStage.FIFTEEN_MINUTES -> sent15m
        MatchReminderStage.KICKOFF_LIVE -> sentKickoff
    }

    fun markSent(stage: MatchReminderStage): MatchReminderEntry = when (stage) {
        MatchReminderStage.ONE_HOUR -> copy(sent60m = true)
        MatchReminderStage.FIFTEEN_MINUTES -> copy(sent15m = true)
        MatchReminderStage.KICKOFF_LIVE -> copy(sentKickoff = true)
    }

    fun toJson(): JSONObject = JSONObject().apply {
        put("matchKey", matchKey)
        put("matchId", matchId)
        put("leagueCode", leagueCode)
        put("leagueName", leagueName)
        put("homeName", homeName)
        put("homeShort", homeShort)
        put("homeLogoUrl", homeLogoUrl)
        put("awayName", awayName)
        put("awayShort", awayShort)
        put("awayLogoUrl", awayLogoUrl)
        put("kickoffEpochMillis", kickoffEpochMillis)
        put("venueName", venueName)
        put("broadcastLabel", broadcastLabel)
        put("sent60m", sent60m)
        put("sent15m", sent15m)
        put("sentKickoff", sentKickoff)
        put("lastHomeScore", lastHomeScore)
        put("lastAwayScore", lastAwayScore)
        put("lastNotifiedScore", lastNotifiedScore)
    }

    companion object {
        fun fromJson(obj: JSONObject): MatchReminderEntry? {
            val key = obj.optString("matchKey").trim()
            val kickoff = obj.optLong("kickoffEpochMillis", 0L)
            if (key.isBlank() || kickoff <= 0L) return null
            return MatchReminderEntry(
                matchKey = key,
                matchId = obj.optString("matchId"),
                leagueCode = obj.optString("leagueCode"),
                leagueName = obj.optString("leagueName"),
                homeName = obj.optString("homeName").ifBlank { "Home" },
                homeShort = obj.optString("homeShort").ifBlank { "HOM" },
                homeLogoUrl = obj.optString("homeLogoUrl"),
                awayName = obj.optString("awayName").ifBlank { "Away" },
                awayShort = obj.optString("awayShort").ifBlank { "AWY" },
                awayLogoUrl = obj.optString("awayLogoUrl"),
                kickoffEpochMillis = kickoff,
                venueName = obj.optString("venueName"),
                broadcastLabel = obj.optString("broadcastLabel"),
                sent60m = obj.optBoolean("sent60m", false),
                sent15m = obj.optBoolean("sent15m", false),
                sentKickoff = obj.optBoolean("sentKickoff", false),
                lastHomeScore = obj.optString("lastHomeScore"),
                lastAwayScore = obj.optString("lastAwayScore"),
                lastNotifiedScore = obj.optString("lastNotifiedScore")
            )
        }
    }
}

class FootballMatchReminderStore(context: Context) {

    private val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    @Synchronized
    fun isAutoLeagueAlertsEnabled(): Boolean =
        prefs.getBoolean(KEY_AUTO_LEAGUE_ALERTS, true)

    @Synchronized
    fun setAutoLeagueAlertsEnabled(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_AUTO_LEAGUE_ALERTS, enabled).apply()
    }

    @Synchronized
    fun getAutoAlertLeagueCodes(): Set<String> {
        val stored = prefs.getStringSet(KEY_AUTO_LEAGUE_CODES, null)
        return stored?.toSet() ?: DEFAULT_AUTO_LEAGUE_CODES
    }

    @Synchronized
    fun setAutoAlertLeagueCodes(codes: Set<String>) {
        prefs.edit().putStringSet(KEY_AUTO_LEAGUE_CODES, codes.toSet()).apply()
    }

    @Synchronized
    fun toggleAutoAlertLeague(leagueCode: String): Set<String> {
        val next = getAutoAlertLeagueCodes().toMutableSet()
        if (!next.add(leagueCode)) {
            next.remove(leagueCode)
        }
        setAutoAlertLeagueCodes(next)
        return next
    }

    @Synchronized
    fun enableAllTopLeagues(): Set<String> {
        val allCodes = FootballLeagueOption.entries.map { it.apiCode }.toSet()
        setAutoAlertLeagueCodes(allCodes)
        setAutoLeagueAlertsEnabled(true)
        return allCodes
    }

    @Synchronized
    fun isGoalSoundEnabled(): Boolean = prefs.getBoolean(KEY_GOAL_SOUND_ENABLED, true)

    @Synchronized
    fun setGoalSoundEnabled(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_GOAL_SOUND_ENABLED, enabled).apply()
    }

    @Synchronized
    fun isGoalVibrationEnabled(): Boolean = prefs.getBoolean(KEY_GOAL_VIBRATION_ENABLED, true)

    @Synchronized
    fun setGoalVibrationEnabled(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_GOAL_VIBRATION_ENABLED, enabled).apply()
    }

    @Synchronized
    fun isInAppGoalPopupEnabled(): Boolean = prefs.getBoolean(KEY_IN_APP_POPUP_ENABLED, true)

    @Synchronized
    fun setInAppGoalPopupEnabled(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_IN_APP_POPUP_ENABLED, enabled).apply()
    }

    @Synchronized
    fun getFollowedMatchIds(): Set<String> =
        prefs.getStringSet(KEY_FOLLOWED_IDS, emptySet()).orEmpty().toSet()

    @Synchronized
    fun getMutedMatchIds(): Set<String> =
        prefs.getStringSet(KEY_MUTED_IDS, emptySet()).orEmpty().toSet()

    @Synchronized
    fun isAutoTrackedCompetition(match: FootballMatch): Boolean {
        val codes = getAutoAlertLeagueCodes()
        if (match.leagueCode in codes) return true
        val league = match.leagueName.lowercase()
        return FootballLeagueOption.entries.any { opt ->
            opt.apiCode in codes && when (opt) {
                FootballLeagueOption.CHAMPIONS_LEAGUE ->
                    league.contains("uefa champions") || league == "champions league"
                FootballLeagueOption.PREMIER_LEAGUE ->
                    league == "premier league" || league == "english premier league"
                FootballLeagueOption.UGANDA_PREMIER ->
                    league.contains("uganda premier")
                FootballLeagueOption.LA_LIGA ->
                    league.contains("la liga") || league.contains("laliga")
                FootballLeagueOption.SERIE_A ->
                    league.contains("serie a")
                FootballLeagueOption.BUNDESLIGA ->
                    league.contains("bundesliga")
                FootballLeagueOption.CAF_CHAMPIONS ->
                    league.contains("caf champions")
                FootballLeagueOption.TOP_MATCHES -> false
            }
        }
    }

    @Synchronized
    fun isMatchReminderActive(match: FootballMatch): Boolean {
        val key = stableMatchKey(match)
        if (key in getMutedMatchIds()) return false
        if (key in getFollowedMatchIds()) return true
        return isAutoLeagueAlertsEnabled() && isAutoTrackedCompetition(match)
    }

    @Synchronized
    fun toggleMatchReminder(match: FootballMatch): Boolean {
        val key = stableMatchKey(match)
        val followed = getFollowedMatchIds().toMutableSet()
        val muted = getMutedMatchIds().toMutableSet()
        val currentlyActive = isMatchReminderActive(match)

        val nextActive = if (currentlyActive) {
            followed.remove(key)
            if (isAutoTrackedCompetition(match)) {
                muted.add(key)
            }
            false
        } else {
            muted.remove(key)
            followed.add(key)
            true
        }

        prefs.edit()
            .putStringSet(KEY_FOLLOWED_IDS, followed)
            .putStringSet(KEY_MUTED_IDS, muted)
            .apply()

        if (nextActive && match.kickoffEpochMillis > 0L) {
            upsertMatches(listOf(match))
        }
        return nextActive
    }

    @Synchronized
    fun upsertMatches(
        matches: List<FootballMatch>,
        nowMillis: Long = System.currentTimeMillis()
    ): List<MatchReminderEntry> {
        val existingByKey = getSavedMatches(nowMillis).associateBy { it.matchKey }.toMutableMap()
        val horizonEnd = nowMillis + LOOKAHEAD_MS
        val recentCutoff = nowMillis - RECENT_KICKOFF_GRACE_MS

        matches.forEach { match ->
            val key = stableMatchKey(match)
            val prev = existingByKey[key]
            if (match.phase == MatchStatusPhase.FINISHED) {
                // Keep snapshot briefly if recently finished so stoppage-time goals still record lastNotifiedScore cleanly
                if (prev != null) {
                    if (prev.kickoffEpochMillis < nowMillis - FINISHED_PRUNE_AFTER_MS) {
                        existingByKey.remove(key)
                    } else {
                        val h = match.homeScore.trim().ifBlank { prev.lastHomeScore }
                        val a = match.awayScore.trim().ifBlank { prev.lastAwayScore }
                        existingByKey[key] = prev.copy(
                            lastHomeScore = h,
                            lastAwayScore = a
                        )
                    }
                }
                return@forEach
            }
            val effectiveKickoff = if (match.kickoffEpochMillis > 0L) {
                match.kickoffEpochMillis
            } else if (match.phase == MatchStatusPhase.LIVE) {
                nowMillis
            } else {
                0L
            }
            if (effectiveKickoff <= 0L) return@forEach
            if (match.phase != MatchStatusPhase.LIVE &&
                (effectiveKickoff < recentCutoff || effectiveKickoff > horizonEnd)
            ) {
                return@forEach
            }
            if (!isMatchReminderActive(match)) return@forEach

            val normalizedHomeScore = match.homeScore.trim()
            val normalizedAwayScore = match.awayScore.trim()
            val resolvedHome = if (normalizedHomeScore.isNotBlank() && normalizedHomeScore != "-") {
                normalizedHomeScore
            } else {
                prev?.lastHomeScore.orEmpty()
            }
            val resolvedAway = if (normalizedAwayScore.isNotBlank() && normalizedAwayScore != "-") {
                normalizedAwayScore
            } else {
                prev?.lastAwayScore.orEmpty()
            }

            existingByKey[key] = MatchReminderEntry(
                matchKey = key,
                matchId = match.id,
                leagueCode = match.leagueCode,
                leagueName = match.leagueName,
                homeName = match.homeName,
                homeShort = match.homeShort,
                homeLogoUrl = match.homeLogoUrl,
                awayName = match.awayName,
                awayShort = match.awayShort,
                awayLogoUrl = match.awayLogoUrl,
                kickoffEpochMillis = effectiveKickoff,
                venueName = match.venueName,
                broadcastLabel = match.broadcastLabel,
                sent60m = prev?.sent60m ?: false,
                sent15m = prev?.sent15m ?: false,
                sentKickoff = prev?.sentKickoff ?: false,
                lastHomeScore = resolvedHome,
                lastAwayScore = resolvedAway,
                lastNotifiedScore = prev?.lastNotifiedScore.orEmpty()
            )
        }

        val pruned = existingByKey.values
            .filter { it.kickoffEpochMillis >= recentCutoff && it.kickoffEpochMillis <= horizonEnd }
            .sortedBy { it.kickoffEpochMillis }
            .take(MAX_STORED_MATCHES)

        saveEntries(pruned)
        return pruned
    }

    @Synchronized
    fun getActiveMonitoredLeagues(nowMillis: Long = System.currentTimeMillis()): Set<String> {
        val codes = linkedSetOf(
            FootballLeagueOption.TOP_MATCHES.apiCode
        )
        codes.addAll(getAutoAlertLeagueCodes())
        getSavedMatches(nowMillis).forEach { entry ->
            val code = entry.leagueCode.trim()
            if (code.isNotBlank()) codes.add(code)
        }
        return codes
    }

    @Synchronized
    fun hasLiveOrImminentMatchWindow(nowMillis: Long = System.currentTimeMillis()): Boolean {
        return getSavedMatches(nowMillis).any { entry ->
            val windowStart = entry.kickoffEpochMillis - LIVE_WINDOW_LEAD_MS
            val windowEnd = entry.kickoffEpochMillis + RECENT_KICKOFF_GRACE_MS
            nowMillis in windowStart..windowEnd
        }
    }

    @Synchronized
    fun updateLastNotifiedScore(matchKey: String, scoreKey: String, nowMillis: Long = System.currentTimeMillis()) {
        val list = getSavedMatches(nowMillis).toMutableList()
        val idx = list.indexOfFirst { it.matchKey == matchKey }
        if (idx < 0) return
        val current = list[idx]
        list[idx] = current.copy(lastNotifiedScore = scoreKey)
        saveEntries(list)
    }

    @Synchronized
    fun getSavedMatches(nowMillis: Long = System.currentTimeMillis()): List<MatchReminderEntry> {
        val raw = prefs.getString(KEY_SAVED_MATCHES, null) ?: return emptyList()
        val recentCutoff = nowMillis - RECENT_KICKOFF_GRACE_MS
        val arr = runCatching { JSONArray(raw) }.getOrNull() ?: return emptyList()
        val entries = ArrayList<MatchReminderEntry>(arr.length())
        for (i in 0 until arr.length()) {
            val obj = arr.optJSONObject(i) ?: continue
            val entry = MatchReminderEntry.fromJson(obj) ?: continue
            if (entry.kickoffEpochMillis >= recentCutoff) {
                entries.add(entry)
            }
        }
        return entries.sortedBy { it.kickoffEpochMillis }
    }

    @Synchronized
    fun getMatch(
        matchKey: String,
        nowMillis: Long = System.currentTimeMillis()
    ): MatchReminderEntry? =
        getSavedMatches(nowMillis).firstOrNull { it.matchKey == matchKey }

    @Synchronized
    fun markStageSent(
        matchKey: String,
        stage: MatchReminderStage,
        nowMillis: Long = System.currentTimeMillis()
    ): MatchReminderEntry? {
        val list = getSavedMatches(nowMillis).toMutableList()
        val idx = list.indexOfFirst { it.matchKey == matchKey }
        if (idx < 0) return null
        val updated = list[idx].markSent(stage)
        list[idx] = updated
        saveEntries(list)
        return updated
    }

    private fun saveEntries(entries: List<MatchReminderEntry>) {
        val arr = JSONArray()
        entries.forEach { arr.put(it.toJson()) }
        prefs.edit().putString(KEY_SAVED_MATCHES, arr.toString()).apply()
    }

    companion object {
        private const val PREFS_NAME = "silverscreen_football_reminders"
        private const val KEY_AUTO_LEAGUE_ALERTS = "auto_ucl_epl_alerts"
        private const val KEY_AUTO_LEAGUE_CODES = "auto_alert_league_codes"
        private const val KEY_GOAL_SOUND_ENABLED = "goal_sound_enabled"
        private const val KEY_GOAL_VIBRATION_ENABLED = "goal_vibration_enabled"
        private const val KEY_IN_APP_POPUP_ENABLED = "in_app_goal_popup_enabled"
        private const val KEY_FOLLOWED_IDS = "followed_match_keys"
        private const val KEY_MUTED_IDS = "muted_match_keys"
        private const val KEY_SAVED_MATCHES = "saved_match_reminders_json"

        val DEFAULT_AUTO_LEAGUE_CODES: Set<String> = setOf(
            FootballLeagueOption.CHAMPIONS_LEAGUE.apiCode,
            FootballLeagueOption.PREMIER_LEAGUE.apiCode,
            FootballLeagueOption.UGANDA_PREMIER.apiCode
        )

        private const val LOOKAHEAD_MS = 72L * 60L * 60L * 1000L
        private const val LIVE_WINDOW_LEAD_MS = 10L * 60L * 1000L
        private const val RECENT_KICKOFF_GRACE_MS = 220L * 60L * 1000L
        private const val FINISHED_PRUNE_AFTER_MS = 195L * 60L * 1000L
        private const val MAX_STORED_MATCHES = 80

        fun stableMatchKey(match: FootballMatch): String =
            match.id.trim().ifBlank { "${match.homeShort}_${match.awayShort}_${match.kickoffEpochMillis}" }

        fun isPriorityTournament(match: FootballMatch): Boolean {
            if (match.leagueCode == FootballLeagueOption.CHAMPIONS_LEAGUE.apiCode ||
                match.leagueCode == FootballLeagueOption.PREMIER_LEAGUE.apiCode ||
                match.leagueCode == FootballLeagueOption.UGANDA_PREMIER.apiCode
            ) {
                return true
            }
            val league = match.leagueName.lowercase()
            return league.contains("uefa champions") ||
                league == "champions league" ||
                league == "premier league" ||
                league == "english premier league" ||
                league.contains("uganda premier")
        }
    }
}
