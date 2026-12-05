package com.example.model

import androidx.compose.runtime.Immutable
import com.google.firebase.firestore.FieldValue
import java.util.Locale

enum class DiscoverTabMode(val id: String) {
    VJ_MOVIES("vj_movies"),
    LIVE_SESSIONS("live_sessions")
}

enum class LiveSessionFormat(
    val id: String,
    val label: String,
    val tagline: String
) {
    PODCAST_DESK(
        id = "podcast_desk",
        label = "Podcast Desk",
        tagline = "Studio mic spectrum + 1080p host camera & live lounge"
    ),
    HD_VIDEO_CAST(
        id = "hd_video_cast",
        label = "1080p Video",
        tagline = "Full HD studio broadcast with real-time agenda & MP4 takes"
    ),
    ROUNDTABLE(
        id = "roundtable",
        label = "Roundtable",
        tagline = "Orbital speaker podium with raised-hand stage moderation"
    ),
    MEETING_ROOM(
        id = "meeting_room",
        label = "Meeting Room",
        tagline = "Structured chapter briefing, live deck & audience Q&A"
    );

    companion object {
        fun fromId(raw: String?): LiveSessionFormat =
            entries.firstOrNull { it.id.equals(raw, ignoreCase = true) } ?: PODCAST_DESK
    }
}

enum class LiveQualityPreset(
    val id: String,
    val label: String,
    val specBadge: String
) {
    FHD_1080P("1080p_fhd", "1080p Studio FHD", "1080p FHD"),
    HD_720P("720p_hd", "720p Crisp HD", "720p HD"),
    AUDIO_STUDIO("audio_studio", "Studio Audio", "48kHz Audio");

    companion object {
        fun fromId(raw: String?): LiveQualityPreset =
            entries.firstOrNull { it.id.equals(raw, ignoreCase = true) } ?: FHD_1080P
    }
}

enum class LiveSessionStatus(
    val id: String,
    val badgeText: String
) {
    LIVE("live", "ON AIR"),
    SCHEDULED("scheduled", "SCHEDULED"),
    ENDED("ended", "ENDED");

    companion object {
        fun fromId(raw: String?): LiveSessionStatus =
            entries.firstOrNull { it.id.equals(raw, ignoreCase = true) } ?: LIVE
    }
}

enum class StageRole(
    val id: String,
    val label: String
) {
    HOST("host", "Host"),
    CO_HOST("co_host", "Speaker"),
    LISTENER("listener", "Audience");

    companion object {
        fun fromId(raw: String?): StageRole =
            entries.firstOrNull { it.id.equals(raw, ignoreCase = true) } ?: LISTENER
    }
}

@Immutable
data class LiveSession(
    val id: String = "",
    val hostId: String = "",
    val hostName: String = "",
    val hostPhotoUrl: String = "",
    val title: String = "",
    val description: String = "",
    val format: LiveSessionFormat = LiveSessionFormat.PODCAST_DESK,
    val qualityPreset: LiveQualityPreset = LiveQualityPreset.FHD_1080P,
    val streamUrl: String = "",
    val replayUrl: String = "",
    val agendaItems: List<String> = emptyList(),
    val activeAgendaIndex: Int = 0,
    val speakerIds: List<String> = emptyList(),
    val participantCount: Int = 1,
    val status: LiveSessionStatus = LiveSessionStatus.LIVE,
    val isPublic: Boolean = true,
    val isRecording: Boolean = false,
    val cameraActive: Boolean = false,
    val createdAtMs: Long = 0L,
    val updatedAtMs: Long = 0L
) {
    val kibandaChatRoomId: String
        get() = "live_stage_${id.trim().ifBlank { "main" }}"

    val playableVideoUrl: String
        get() = streamUrl.ifBlank { replayUrl }.trim()

    val hasPlayableBroadcastStream: Boolean
        get() = playableVideoUrl.startsWith("https://", ignoreCase = true)

    fun toFirestoreCreatePayload(): Map<String, Any> = mapOf(
        "hostId" to hostId,
        "hostName" to hostName,
        "hostPhotoUrl" to hostPhotoUrl,
        "title" to title,
        "description" to description,
        "format" to format.id,
        "qualityPreset" to qualityPreset.id,
        "streamUrl" to sanitizeHttpsOrEmpty(streamUrl),
        "replayUrl" to sanitizeHttpsOrEmpty(replayUrl),
        "agendaItems" to agendaItems,
        "activeAgendaIndex" to activeAgendaIndex.coerceIn(0, 11),
        "speakerIds" to speakerIds,
        "participantCount" to participantCount.coerceAtLeast(1),
        "status" to status.id,
        "isPublic" to isPublic,
        "isRecording" to isRecording,
        "cameraActive" to cameraActive,
        "createdAt" to FieldValue.serverTimestamp(),
        "updatedAt" to FieldValue.serverTimestamp()
    )

    companion object {
        fun sanitizeHttpsOrEmpty(raw: String): String {
            val trimmed = raw.trim()
            return if (trimmed.startsWith("https://", ignoreCase = true)) trimmed else ""
        }
    }
}

@Immutable
data class LiveSessionParticipant(
    val id: String = "",
    val sessionId: String = "",
    val userId: String = "",
    val displayName: String = "",
    val photoUrl: String = "",
    val role: StageRole = StageRole.LISTENER,
    val handRaised: Boolean = false,
    val muted: Boolean = true,
    val speaking: Boolean = false,
    val cameraOn: Boolean = false,
    val joinedAtMs: Long = 0L,
    val updatedAtMs: Long = 0L
) {
    fun toFirestoreCreatePayload(): Map<String, Any> = mapOf(
        "sessionId" to sessionId,
        "userId" to userId,
        "displayName" to displayName,
        "photoUrl" to photoUrl,
        "role" to role.id,
        "handRaised" to handRaised,
        "muted" to muted,
        "speaking" to speaking,
        "cameraOn" to cameraOn,
        "joinedAt" to FieldValue.serverTimestamp(),
        "updatedAt" to FieldValue.serverTimestamp()
    )
}

@Immutable
data class LocalStudioRecording(
    val id: String,
    val title: String,
    val contentUri: String,
    val durationMs: Long,
    val sizeBytes: Long,
    val qualityLabel: String,
    val createdAtMs: Long,
    val isPhoto: Boolean = false,
    val filterName: String = "Natural"
) {
    val formattedDuration: String
        get() {
            if (isPhoto) return "HD Photo"
            val totalSecs = (durationMs / 1000L).coerceAtLeast(0L)
            val mins = totalSecs / 60L
            val secs = totalSecs % 60L
            return String.format(Locale.US, "%02d:%02d", mins, secs)
        }

    val formattedSize: String
        get() {
            val mb = sizeBytes / (1024.0 * 1024.0)
            return if (mb >= 1.0) String.format(Locale.US, "%.1f MB", mb)
            else "${(sizeBytes / 1024L).coerceAtLeast(1L)} KB"
        }
}

enum class CameraBoothCaptureMode(
    val id: String,
    val label: String,
    val maxDurationSeconds: Long?
) {
    PHOTO("photo", "Photo Booth", null),
    REEL_15S("reel_15s", "15s Reel", 15L),
    STUDIO_60S("studio_60s", "60s Studio", 60L)
}

enum class CameraBoothFilter(
    val id: String,
    val displayName: String,
    val emoji: String,
    val badgeTag: String,
    val swatchHex: Long,
    val vignetteAlpha: Float
) {
    NATURAL("natural", "Natural", "✨", "RAW", 0xFF94A3B8, 0f),
    LUXE_2025("luxe_2025", "Luxe 2025", "💎", "PRO", 0xFFF59E0B, 0.14f),
    TEAL_ORANGE("teal_orange", "Teal Orange", "🎬", "CINE", 0xFF14B8A6, 0.22f),
    SEOUL_GLOW("seoul_glow", "Seoul Glow", "🌸", "GLOW", 0xFFF472B6, 0.10f),
    CYBER_NEON("cyber_neon", "Cyber Neon", "⚡", "NEON", 0xFF8B5CF6, 0.26f),
    GOLDEN_HOUR("golden_hour", "Golden Hour", "🌅", "SUN", 0xFFFB923C, 0.18f),
    KODAK_35MM("kodak_35mm", "Kodak 35mm", "🎞️", "FILM", 0xFFD97706, 0.28f),
    SILVER_NOIR("silver_noir", "Silver Noir", "🖤", "NOIR", 0xFFCBD5E1, 0.34f),
    MATCHDAY_VIVID("match_vivid", "Vivid Pop", "🔥", "HDR", 0xFF10B981, 0.12f),
    RETRO_VHS("retro_vhs", "Retro VHS", "📼", "Y2K", 0xFF22D3EE, 0.25f);

    /**
     * Returns an exact 20-element row-major Android ColorMatrix float array scaled by [intensity] (0..1).
     */
    fun buildColorMatrixArray(intensity: Float = 1f): FloatArray {
        val t = intensity.coerceIn(0f, 1f)
        val identity = floatArrayOf(
            1f, 0f, 0f, 0f, 0f,
            0f, 1f, 0f, 0f, 0f,
            0f, 0f, 1f, 0f, 0f,
            0f, 0f, 0f, 1f, 0f
        )
        if (this == NATURAL || t <= 0.01f) return identity

        val target = when (this) {
            NATURAL -> identity
            LUXE_2025 -> floatArrayOf(
                1.14f, 0.02f, -0.02f, 0f, 8f,
                0.01f, 1.10f, 0.01f, 0f, 6f,
                -0.02f, 0.02f, 1.08f, 0f, 4f,
                0f, 0f, 0f, 1f, 0f
            )
            TEAL_ORANGE -> floatArrayOf(
                1.24f, 0.04f, -0.14f, 0f, 6f,
                -0.02f, 1.04f, 0.08f, 0f, 2f,
                -0.12f, 0.14f, 1.18f, 0f, 8f,
                0f, 0f, 0f, 1f, 0f
            )
            SEOUL_GLOW -> floatArrayOf(
                1.12f, 0.06f, 0.04f, 0f, 16f,
                0.02f, 1.04f, 0.05f, 0f, 14f,
                0.06f, 0.04f, 1.14f, 0f, 18f,
                0f, 0f, 0f, 1f, 0f
            )
            CYBER_NEON -> floatArrayOf(
                1.10f, -0.08f, 0.20f, 0f, -6f,
                -0.04f, 1.02f, 0.16f, 0f, -4f,
                0.18f, 0.08f, 1.32f, 0f, 14f,
                0f, 0f, 0f, 1f, 0f
            )
            GOLDEN_HOUR -> floatArrayOf(
                1.26f, 0.10f, -0.06f, 0f, 14f,
                0.04f, 1.08f, -0.04f, 0f, 6f,
                -0.06f, -0.02f, 0.84f, 0f, -8f,
                0f, 0f, 0f, 1f, 0f
            )
            KODAK_35MM -> floatArrayOf(
                1.12f, 0.08f, 0.02f, 0f, 14f,
                0.04f, 1.02f, 0.03f, 0f, 10f,
                -0.04f, 0.05f, 0.86f, 0f, 14f,
                0f, 0f, 0f, 1f, 0f
            )
            SILVER_NOIR -> floatArrayOf(
                0.38f, 0.72f, 0.12f, 0f, -24f,
                0.38f, 0.72f, 0.12f, 0f, -24f,
                0.38f, 0.72f, 0.12f, 0f, -24f,
                0f, 0f, 0f, 1f, 0f
            )
            MATCHDAY_VIVID -> floatArrayOf(
                1.30f, -0.10f, -0.10f, 0f, -4f,
                -0.08f, 1.28f, -0.08f, 0f, -2f,
                -0.08f, -0.08f, 1.28f, 0f, -4f,
                0f, 0f, 0f, 1f, 0f
            )
            RETRO_VHS -> floatArrayOf(
                1.02f, 0.12f, 0.04f, 0f, 10f,
                0.06f, 1.12f, 0.08f, 0f, 12f,
                0.04f, 0.10f, 1.06f, 0f, 18f,
                0f, 0f, 0f, 1f, 0f
            )
        }

        return FloatArray(20) { i -> identity[i] + (target[i] - identity[i]) * t }
    }

    /**
     * Converts the 4x5 ColorMatrix into a column-major 4x4 RGBA OpenGL matrix for Media3 RgbMatrix.
     */
    fun buildGlMatrix4x4(intensity: Float = 1f): FloatArray {
        val m = buildColorMatrixArray(intensity)
        return floatArrayOf(
            // Column 0 (R)
            m[0], m[5], m[10], 0f,
            // Column 1 (G)
            m[1], m[6], m[11], 0f,
            // Column 2 (B)
            m[2], m[7], m[12], 0f,
            // Column 3 (Translation / Offset in normalized 0..1 space)
            m[4] / 255f, m[9] / 255f, m[14] / 255f, 1f
        )
    }
}

enum class CameraEmojiLens(
    val id: String,
    val label: String,
    val iconEmoji: String,
    val needsFaceTracking: Boolean
) {
    NONE("none", "Clean", "⭕", false),
    SHADES_COOL("shades", "2025 Shades", "😎", true),
    ROYAL_CROWN("crown", "VIP Crown", "👑", true),
    SPARK_SMILE("spark", "Smile Spark", "✨", true),
    HEART_POP("heart", "Heart Pop", "🫶", true),
    FIRE_AURA("fire", "Fire Aura", "🔥", true),
    STARSTRUCK("star", "Starstruck", "🤩", true),
    STUDIO_HOST("host", "Host Mic", "🎙️", true),
    PARTY_2025("party", "Party Pop", "🥳", false)
}

@Immutable
data class TrackedFaceOverlay(
    val trackingId: Int,
    val left: Float,
    val top: Float,
    val right: Float,
    val bottom: Float,
    val leftEyeX: Float? = null,
    val leftEyeY: Float? = null,
    val rightEyeX: Float? = null,
    val rightEyeY: Float? = null,
    val noseX: Float? = null,
    val noseY: Float? = null,
    val mouthX: Float? = null,
    val mouthY: Float? = null,
    val headTiltZ: Float = 0f,
    val smilingProbability: Float = 0f
) {
    val centerX: Float get() = (left + right) / 2f
    val width: Float get() = (right - left).coerceAtLeast(1f)
    val height: Float get() = (bottom - top).coerceAtLeast(1f)
}

@Immutable
data class FloatingEmojiBurst(
    val id: Long,
    val emoji: String,
    val laneFraction: Float,
    val createdAtMs: Long
)
