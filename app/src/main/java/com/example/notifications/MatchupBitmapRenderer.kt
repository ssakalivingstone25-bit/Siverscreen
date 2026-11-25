package com.example.notifications

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.io.FileOutputStream
import java.security.MessageDigest
import java.util.concurrent.TimeUnit
import kotlin.math.abs

object MatchupBitmapRenderer {

    private const val CREST_DIR = "team_crests"
    private const val CREST_SIZE_PX = 144

    private val client: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .connectTimeout(6, TimeUnit.SECONDS)
            .readTimeout(8, TimeUnit.SECONDS)
            .build()
    }

    fun precacheCrestsForEntries(context: Context, entries: List<MatchReminderEntry>) {
        val appContext = context.applicationContext
        entries.take(30).forEach { entry ->
            if (entry.homeLogoUrl.isNotBlank()) {
                fetchAndCacheCrest(appContext, entry.homeLogoUrl)
            }
            if (entry.awayLogoUrl.isNotBlank()) {
                fetchAndCacheCrest(appContext, entry.awayLogoUrl)
            }
        }
    }

    fun loadCrestBitmapOfflineSafe(
        context: Context,
        logoUrl: String,
        shortCode: String,
        allowNetwork: Boolean = false
    ): Bitmap {
        val cachedFile = crestFile(context.applicationContext, logoUrl)
        if (cachedFile != null && cachedFile.exists() && cachedFile.length() > 0L) {
            decodeBoundedBitmap(cachedFile)?.let { return it }
        }
        if (allowNetwork && logoUrl.isNotBlank()) {
            fetchAndCacheCrest(context.applicationContext, logoUrl)?.let { return it }
        }
        return createFallbackClubCrestBitmap(shortCode)
    }

    fun createDualCrestLargeIcon(homeBitmap: Bitmap, awayBitmap: Bitmap): Bitmap {
        val size = 192
        val out = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(out)

        val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#111722")
        }
        canvas.drawRoundRect(RectF(0f, 0f, size.toFloat(), size.toFloat()), 36f, 36f, bgPaint)

        val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = 3.5f
            color = Color.parseColor("#F5B400")
        }
        canvas.drawRoundRect(RectF(2f, 2f, size - 2f, size - 2f), 34f, 34f, borderPaint)

        val homeRect = RectF(14f, 44f, 92f, 122f)
        val awayRect = RectF(100f, 44f, 178f, 122f)
        canvas.drawBitmap(homeBitmap, null, homeRect, Paint(Paint.FILTER_BITMAP_FLAG or Paint.ANTI_ALIAS_FLAG))
        canvas.drawBitmap(awayBitmap, null, awayRect, Paint(Paint.FILTER_BITMAP_FLAG or Paint.ANTI_ALIAS_FLAG))

        val vsPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#00E5A0")
            textAlign = Paint.Align.CENTER
            textSize = 26f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        canvas.drawText("VS", size / 2f, 166f, vsPaint)
        return out
    }

    fun createFallbackClubCrestBitmap(shortCode: String): Bitmap {
        val size = CREST_SIZE_PX
        val bitmap = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        val code = shortCode.trim().ifBlank { "FC" }.take(3).uppercase()

        val palette = listOf(
            Color.parseColor("#034694"), // Chelsea blue
            Color.parseColor("#EF0107"), // Arsenal red
            Color.parseColor("#6CABDD"), // City sky
            Color.parseColor("#1D428A"), // UCL navy
            Color.parseColor("#C8102E"), // Liverpool crimson
            Color.parseColor("#512D6D")  // Premier purple
        )
        val fillColor = palette[abs(code.hashCode()) % palette.size]

        val circlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = fillColor
        }
        val ringPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = 6f
            color = Color.WHITE
        }
        val radius = size / 2f - 6f
        canvas.drawCircle(size / 2f, size / 2f, radius, circlePaint)
        canvas.drawCircle(size / 2f, size / 2f, radius, ringPaint)

        val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            textAlign = Paint.Align.CENTER
            textSize = if (code.length >= 3) 40f else 46f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        val yOffset = (textPaint.descent() + textPaint.ascent()) / 2f
        canvas.drawText(code, size / 2f, size / 2f - yOffset, textPaint)
        return bitmap
    }

    private fun fetchAndCacheCrest(context: Context, logoUrl: String): Bitmap? {
        val targetFile = crestFile(context, logoUrl) ?: return null
        if (targetFile.exists() && targetFile.length() > 0L) {
            decodeBoundedBitmap(targetFile)?.let { return it }
        }
        return runCatching {
            val req = Request.Builder()
                .url(logoUrl)
                .header("User-Agent", "SilverScreen-Android/1.0")
                .build()
            client.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) return null
                val bytes = resp.body?.bytes() ?: return null
                val raw = BitmapFactory.decodeByteArray(bytes, 0, bytes.size) ?: return null
                val scaled = Bitmap.createScaledBitmap(raw, CREST_SIZE_PX, CREST_SIZE_PX, true)
                if (scaled !== raw) raw.recycle()
                targetFile.parentFile?.mkdirs()
                FileOutputStream(targetFile).use { fos ->
                    scaled.compress(Bitmap.CompressFormat.PNG, 92, fos)
                }
                scaled
            }
        }.getOrNull()
    }

    private fun decodeBoundedBitmap(file: File): Bitmap? = runCatching {
        val opts = BitmapFactory.Options().apply {
            inPreferredConfig = Bitmap.Config.ARGB_8888
        }
        BitmapFactory.decodeFile(file.absolutePath, opts)
    }.getOrNull()

    private fun crestFile(context: Context, logoUrl: String): File? {
        val trimmed = logoUrl.trim()
        if (trimmed.isBlank()) return null
        val digest = MessageDigest.getInstance("SHA-256")
            .digest(trimmed.toByteArray())
            .joinToString("") { "%02x".format(it) }
            .take(24)
        return File(File(context.cacheDir, CREST_DIR), "$digest.png")
    }
}
