package com.example.data.local

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import com.example.model.VideoQualityPreset
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.Calendar
import java.util.TimeZone
import kotlin.math.roundToInt

enum class DownloadScheduleMode(
    val code: String,
    val shortLabel: String,
    val description: String
) {
    ANY_NETWORK(
        code = "any_network",
        shortLabel = "Anytime",
        description = "Download immediately over Wi-Fi or mobile data"
    ),
    WIFI_ONLY(
        code = "wifi_only",
        shortLabel = "Wi-Fi Only",
        description = "Wait for unmetered Wi-Fi before downloading"
    ),
    NIGHT_BUNDLE_OR_WIFI(
        code = "night_bundle_or_wifi",
        shortLabel = "Night Bundle (12–6 AM)",
        description = "Auto-start between 12:00 AM–6:00 AM or on Wi-Fi"
    );

    companion object {
        fun fromCode(raw: String?): DownloadScheduleMode =
            entries.firstOrNull { it.code == raw } ?: ANY_NETWORK
    }
}

object DataUsageEstimator {
    private const val AUDIO_ONLY_KBPS = 64
    private const val PRESET_360P_KBPS = 520
    private const val PRESET_480P_KBPS = 950
    private const val PRESET_AUTO_720P_KBPS = 1650
    private const val PRESET_1080P_KBPS = 3500

    fun bitrateKbps(preset: VideoQualityPreset, isAudioOnly: Boolean): Int {
        if (isAudioOnly) return AUDIO_ONLY_KBPS
        return when (preset) {
            VideoQualityPreset.DATA_SAVER_360P -> PRESET_360P_KBPS
            VideoQualityPreset.SD_480P -> PRESET_480P_KBPS
            VideoQualityPreset.AUTO_HD,
            VideoQualityPreset.HD_720P -> PRESET_AUTO_720P_KBPS
            VideoQualityPreset.HIGH_1080P -> PRESET_1080P_KBPS
        }
    }

    /**
     * Converts kbps -> megabytes per hour: (kbps * 3600) / 8 / 1000.
     */
    fun estimateHourlyMb(preset: VideoQualityPreset, isAudioOnly: Boolean): Int {
        val kbps = bitrateKbps(preset, isAudioOnly)
        return ((kbps * 3600.0) / 8000.0).roundToInt().coerceAtLeast(10)
    }

    /**
     * Estimates offline/stream size in MB for a given film duration in minutes.
     */
    fun estimateMovieMb(
        runtimeMinutes: Long,
        preset: VideoQualityPreset = VideoQualityPreset.SD_480P,
        isAudioOnly: Boolean = false
    ): Int {
        val safeMinutes = runtimeMinutes.takeIf { it > 0L } ?: 95L
        val hourlyMb = estimateHourlyMb(preset, isAudioOnly)
        return ((hourlyMb * safeMinutes) / 60.0).roundToInt().coerceAtLeast(15)
    }

    fun formatHourlyEstimate(preset: VideoQualityPreset, isAudioOnly: Boolean): String {
        val mb = estimateHourlyMb(preset, isAudioOnly)
        return if (isAudioOnly) "Audio ~${mb} MB/hr" else "~${mb} MB/hr"
    }

    fun formatMovieEstimate(
        runtimeMinutes: Long,
        preset: VideoQualityPreset = VideoQualityPreset.SD_480P
    ): String {
        val mb = estimateMovieMb(runtimeMinutes, preset, isAudioOnly = false)
        return if (mb >= 1000) {
            val gb = mb / 1000.0
            String.format(java.util.Locale.US, "~%.1f GB", gb)
        } else {
            "~$mb MB"
        }
    }
}

object NightBundleScheduleCalculator {
    const val NIGHT_START_HOUR = 0
    const val NIGHT_END_HOUR_EXCLUSIVE = 6
    const val NIGHT_CUTOFF_MINUTE = 55

    /**
     * Night-bundle window runs 00:00 through 05:55 local time so queued downloads finish
     * safely before 6:00 AM operator bundle cutoff.
     */
    fun isWithinNightWindow(
        nowMillis: Long = System.currentTimeMillis(),
        timeZone: TimeZone = TimeZone.getDefault()
    ): Boolean {
        val cal = Calendar.getInstance(timeZone).apply { timeInMillis = nowMillis }
        val hour = cal.get(Calendar.HOUR_OF_DAY)
        val minute = cal.get(Calendar.MINUTE)
        return hour in NIGHT_START_HOUR until (NIGHT_END_HOUR_EXCLUSIVE - 1) ||
            (hour == NIGHT_END_HOUR_EXCLUSIVE - 1 && minute <= NIGHT_CUTOFF_MINUTE)
    }

    /**
     * Returns epoch millis for the next 00:05 AM local time if outside the night window,
     * or `nowMillis + 5_000L` if already inside the window.
     */
    fun nextNightWindowTriggerMillis(
        nowMillis: Long = System.currentTimeMillis(),
        timeZone: TimeZone = TimeZone.getDefault()
    ): Long {
        if (isWithinNightWindow(nowMillis, timeZone)) {
            return nowMillis + 5_000L
        }
        val cal = Calendar.getInstance(timeZone).apply {
            timeInMillis = nowMillis
            add(Calendar.DAY_OF_YEAR, 1)
            set(Calendar.HOUR_OF_DAY, 0)
            set(Calendar.MINUTE, 5)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }
        return cal.timeInMillis
    }
}

class DataSaverStore(context: Context) {
    private val appContext = context.applicationContext
    private val prefs = appContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    private val connectivityManager =
        appContext.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager

    private val _autoDataSaverOnMobileData = MutableStateFlow(
        prefs.getBoolean(KEY_AUTO_DATA_SAVER_MOBILE, true)
    )
    val autoDataSaverOnMobileData: StateFlow<Boolean> = _autoDataSaverOnMobileData.asStateFlow()

    private val _downloadScheduleMode = MutableStateFlow(
        DownloadScheduleMode.fromCode(prefs.getString(KEY_DOWNLOAD_SCHEDULE_MODE, null))
    )
    val downloadScheduleMode: StateFlow<DownloadScheduleMode> = _downloadScheduleMode.asStateFlow()

    fun isAutoDataSaverOnMobileData(): Boolean =
        prefs.getBoolean(KEY_AUTO_DATA_SAVER_MOBILE, true)

    fun setAutoDataSaverOnMobileData(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_AUTO_DATA_SAVER_MOBILE, enabled).apply()
        _autoDataSaverOnMobileData.value = enabled
    }

    fun getDownloadScheduleMode(): DownloadScheduleMode =
        DownloadScheduleMode.fromCode(prefs.getString(KEY_DOWNLOAD_SCHEDULE_MODE, null))

    fun setDownloadScheduleMode(mode: DownloadScheduleMode) {
        prefs.edit().putString(KEY_DOWNLOAD_SCHEDULE_MODE, mode.code).apply()
        _downloadScheduleMode.value = mode
    }

    fun refreshFromPrefs() {
        _autoDataSaverOnMobileData.value = isAutoDataSaverOnMobileData()
        _downloadScheduleMode.value = getDownloadScheduleMode()
    }

    fun isOnMeteredMobileData(): Boolean {
        val cm = connectivityManager ?: return false
        val network = cm.activeNetwork ?: return false
        val caps = cm.getNetworkCapabilities(network) ?: return cm.isActiveNetworkMetered
        val hasInternet = caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
        val isUnmetered = caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_NOT_METERED)
        val isCellular = caps.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR)
        return hasInternet && (!isUnmetered || isCellular && cm.isActiveNetworkMetered)
    }

    fun isOnUnmeteredWifi(): Boolean {
        val cm = connectivityManager ?: return false
        val network = cm.activeNetwork ?: return false
        val caps = cm.getNetworkCapabilities(network) ?: return false
        val hasInternet = caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
        val notMetered = caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_NOT_METERED)
        val isWifiOrEthernet = caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) ||
            caps.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET)
        return hasInternet && notMetered && isWifiOrEthernet
    }

    private companion object {
        const val PREFS_NAME = "silverscreen_data_saver"
        const val KEY_AUTO_DATA_SAVER_MOBILE = "auto_data_saver_mobile"
        const val KEY_DOWNLOAD_SCHEDULE_MODE = "download_schedule_mode"
    }
}
