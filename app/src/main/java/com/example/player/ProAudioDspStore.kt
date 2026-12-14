package com.example.player

import android.content.Context
import com.example.model.AudioEqPreset
import com.example.model.ProAudioDspSettings
import org.json.JSONArray
import org.json.JSONObject

object ProAudioDspStore {
    private const val PREFS_NAME = "silverscreen_audio_dsp_prefs"
    private const val KEY_DSP_JSON = "pro_audio_dsp_settings_v2"

    fun load(context: Context): ProAudioDspSettings {
        val raw = context.applicationContext
            .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .getString(KEY_DSP_JSON, null)
            ?.takeIf { it.isNotBlank() }
            ?: return ProAudioDspSettings()

        return runCatching {
            val obj = JSONObject(raw)
            val presetName = obj.optString("preset", AudioEqPreset.FLAT.name)
            val preset = runCatching { AudioEqPreset.valueOf(presetName) }
                .getOrDefault(AudioEqPreset.FLAT)
            val bandsArr = obj.optJSONArray("bandGainsDb")
            val bands = List(10) { idx ->
                bandsArr?.optDouble(idx, 0.0)?.toFloat() ?: 0f
            }
            ProAudioDspSettings(
                dspEnabled = obj.optBoolean("dspEnabled", true),
                preset = preset,
                bandGainsDb = bands,
                subBassDb = obj.optDouble("subBassDb", 0.0).toFloat(),
                subHarmonicSynth = obj.optDouble("subHarmonicSynth", 0.0).toFloat(),
                bassPunch = obj.optDouble("bassPunch", 0.0).toFloat(),
                multibandAmount = obj.optDouble("multibandAmount", 0.0).toFloat(),
                mudCutDb = obj.optDouble("mudCutDb", 0.0).toFloat(),
                clarityExciter = obj.optDouble("clarityExciter", 0.0).toFloat(),
                stereoWidth = obj.optDouble("stereoWidth", 1.0).toFloat(),
                djLowTrimDb = obj.optDouble("djLowTrimDb", 0.0).toFloat(),
                djMidTrimDb = obj.optDouble("djMidTrimDb", 0.0).toFloat(),
                djHighTrimDb = obj.optDouble("djHighTrimDb", 0.0).toFloat(),
                // Always start live performance switches safe on relaunch
                djLowKill = false,
                djMidKill = false,
                djHighKill = false,
                colorFilter = 0f,
                echoMix = 0f,
                echoTimeMs = obj.optDouble("echoTimeMs", 375.0).toFloat(),
                echoFeedback = obj.optDouble("echoFeedback", 0.42).toFloat(),
                reverbMix = 0f,
                flangerMix = 0f,
                talkoverDucking = false,
                preampDb = obj.optDouble("preampDb", 0.0).toFloat(),
                limiterEnabled = obj.optBoolean("limiterEnabled", true),
                subsonicFilterEnabled = obj.optBoolean("subsonicFilterEnabled", true),
                monoSafeMode = obj.optBoolean("monoSafeMode", false)
            ).normalized()
        }.getOrDefault(ProAudioDspSettings())
    }

    fun save(context: Context, settings: ProAudioDspSettings) {
        val clean = settings.normalized()
        val bandsArr = JSONArray().apply {
            clean.bandGainsDb.forEach { put(it.toDouble()) }
        }
        val json = JSONObject().apply {
            put("dspEnabled", clean.dspEnabled)
            put("preset", clean.preset.name)
            put("bandGainsDb", bandsArr)
            put("subBassDb", clean.subBassDb.toDouble())
            put("subHarmonicSynth", clean.subHarmonicSynth.toDouble())
            put("bassPunch", clean.bassPunch.toDouble())
            put("multibandAmount", clean.multibandAmount.toDouble())
            put("mudCutDb", clean.mudCutDb.toDouble())
            put("clarityExciter", clean.clarityExciter.toDouble())
            put("stereoWidth", clean.stereoWidth.toDouble())
            put("djLowTrimDb", clean.djLowTrimDb.toDouble())
            put("djMidTrimDb", clean.djMidTrimDb.toDouble())
            put("djHighTrimDb", clean.djHighTrimDb.toDouble())
            put("echoTimeMs", clean.echoTimeMs.toDouble())
            put("echoFeedback", clean.echoFeedback.toDouble())
            put("preampDb", clean.preampDb.toDouble())
            put("limiterEnabled", clean.limiterEnabled)
            put("subsonicFilterEnabled", clean.subsonicFilterEnabled)
            put("monoSafeMode", clean.monoSafeMode)
        }.toString()

        context.applicationContext
            .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY_DSP_JSON, json)
            .apply()
    }

    internal fun clearForTests(context: Context) {
        context.applicationContext
            .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .clear()
            .commit()
    }
}
