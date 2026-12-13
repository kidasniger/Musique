package com.example.util

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import android.net.Uri
import android.os.Build
import androidx.core.content.FileProvider
import com.example.BuildConfig
import com.example.data.model.Track
import com.example.data.preferences.UserPreferences
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.util.Locale

object TimeFormatter {
    fun formatDuration(ms: Long): String {
        val totalSec = (ms.coerceAtLeast(0L) / 1000L)
        val hours = totalSec / 3600L
        val mins = (totalSec % 3600L) / 60L
        val secs = totalSec % 60L
        return if (hours > 0L) {
            String.format(Locale.US, "%d:%02d:%02d", hours, mins, secs)
        } else {
            String.format(Locale.US, "%d:%02d", mins, secs)
        }
    }

    fun formatListeningTime(ms: Long): String {
        val totalMin = (ms.coerceAtLeast(0L) / 60_000L)
        val hours = totalMin / 60L
        val mins = totalMin % 60L
        return if (hours > 0L) "${hours}h ${mins}m" else "${mins}m"
    }
}

object DiagnosticHelper {
    fun buildAnonymousDiagnostic(
        prefs: UserPreferences,
        trackCount: Int,
        isOnline: Boolean
    ): String {
        return buildString {
            appendLine("MusicPro Diagnostic (Anonymous)")
            appendLine("App Version: ${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE})")
            appendLine("Android SDK: ${Build.VERSION.SDK_INT} (Release ${Build.VERSION.RELEASE})")
            appendLine("Supported ABIs: ${Build.SUPPORTED_ABIS.joinToString()}")
            appendLine("Language Setting: ${prefs.appLanguage.name}")
            appendLine("Theme Mode: ${prefs.themeMode.name}")
            appendLine("Glass Style: ${prefs.glassStyle.name} | Blur: ${prefs.glassBlurDp}dp | Refraction: ${prefs.glassRefractionEnabled} | Lite: ${prefs.glassLiteMode}")
            appendLine("Accessibility: ReduceTransparency=${prefs.reduceTransparency} | HighContrast=${prefs.highContrastText}")
            appendLine("Library Tracks: $trackCount")
            appendLine("Equalizer: Enabled=${prefs.equalizerEnabled} | Preset=${prefs.equalizerPreset}")
            appendLine("Groq Key Configured: ${prefs.groqApiKey.isNotBlank()}")
            appendLine("Groq Text Model: ${prefs.groqTextModel} | Whisper Model: ${prefs.groqWhisperModel}")
            appendLine("Lyrics Language: ${prefs.lyricsLanguage} | Translation: ${prefs.translationLanguage}")
            appendLine("Network Online: $isOnline")
        }.trim()
    }

    fun copyToClipboard(context: Context, label: String, text: String) {
        val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        clipboard.setPrimaryClip(ClipData.newPlainText(label, text))
    }
}

object TrackCardShareHelper {
    suspend fun shareTrackCard(context: Context, track: Track, shareChooserTitle: String) {
        val uri = withContext(Dispatchers.IO) {
            val bitmap = renderTrackCardBitmap(context, track)
            val dir = File(context.cacheDir, "shared_cards").apply { mkdirs() }
            val file = File(dir, "musicpro_card_${track.id}.png")
            FileOutputStream(file).use { out ->
                bitmap.compress(Bitmap.CompressFormat.PNG, 95, out)
            }
            bitmap.recycle()
            FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
        }
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = "image/png"
            putExtra(Intent.EXTRA_STREAM, uri)
            putExtra(Intent.EXTRA_TEXT, "${track.title} — ${track.artist} (${track.album})")
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        val chooser = Intent.createChooser(intent, shareChooserTitle).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(chooser)
    }

    private fun renderTrackCardBitmap(context: Context, track: Track): Bitmap {
        val width = 1080
        val height = 1350
        val bmp = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)

        val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = LinearGradient(
                0f, 0f, width.toFloat(), height.toFloat(),
                intArrayOf(0xFFF5F6FA.toInt(), 0xFFE9EEFB.toInt(), 0xFFDCE6FF.toInt()),
                floatArrayOf(0f, 0.55f, 1f),
                Shader.TileMode.CLAMP
            )
        }
        canvas.drawRect(0f, 0f, width.toFloat(), height.toFloat(), bgPaint)

        // Subtle glass card container
        val cardRect = RectF(72f, 88f, width - 72f, height - 88f)
        val cardPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = 0xE6FFFFFF.toInt()
        }
        canvas.drawRoundRect(cardRect, 56f, 56f, cardPaint)

        val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = 3f
            color = 0x332F6BFF
        }
        canvas.drawRoundRect(cardRect, 56f, 56f, borderPaint)

        // Artwork
        val artRect = RectF(132f, 152f, width - 132f, 152f + (width - 264f))
        val artwork = track.artworkUri?.let { uriStr ->
            runCatching {
                context.contentResolver.openInputStream(Uri.parse(uriStr))?.use {
                    BitmapFactory.decodeStream(it)
                }
            }.getOrNull()
        }
        if (artwork != null) {
            val saveCount = canvas.save()
            val clipPath = android.graphics.Path().apply {
                addRoundRect(artRect, 40f, 40f, android.graphics.Path.Direction.CW)
            }
            canvas.clipPath(clipPath)
            canvas.drawBitmap(artwork, null, artRect, Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG))
            canvas.restoreToCount(saveCount)
            artwork.recycle()
        } else {
            val artFallbackPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                shader = LinearGradient(
                    artRect.left, artRect.top, artRect.right, artRect.bottom,
                    0xFF2F6BFF.toInt(), 0xFF14161C.toInt(),
                    Shader.TileMode.CLAMP
                )
            }
            canvas.drawRoundRect(artRect, 40f, 40f, artFallbackPaint)
            val notePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = 0xFFF5F6FA.toInt()
                textSize = 180f
                textAlign = Paint.Align.CENTER
                typeface = Typeface.SERIF
            }
            canvas.drawText("M", artRect.centerX(), artRect.centerY() + 64f, notePaint)
        }

        // Title
        val titlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = 0xFF14161C.toInt()
            textSize = 56f
            typeface = Typeface.create(Typeface.SERIF, Typeface.BOLD)
        }
        val titleText = ellipsizeText(track.title, titlePaint, width - 264f)
        canvas.drawText(titleText, 132f, artRect.bottom + 96f, titlePaint)

        // Artist
        val artistPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = 0xFF5A6072.toInt()
            textSize = 40f
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.NORMAL)
        }
        val artistText = ellipsizeText(track.artist, artistPaint, width - 264f)
        canvas.drawText(artistText, 132f, artRect.bottom + 162f, artistPaint)

        // Album + duration
        val metaPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = 0xFF275EE8.toInt()
            textSize = 30f
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
        }
        val metaText = ellipsizeText("${track.album} • ${TimeFormatter.formatDuration(track.durationMs)}", metaPaint, width - 264f)
        canvas.drawText(metaText, 132f, artRect.bottom + 224f, metaPaint)

        // Brand footer
        val brandPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = 0xFF2F6BFF.toInt()
            textSize = 32f
            letterSpacing = 0.14f
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
        }
        canvas.drawText("MUSICPRO", 132f, cardRect.bottom - 52f, brandPaint)

        return bmp
    }

    private fun ellipsizeText(text: String, paint: Paint, maxWidth: Float): String {
        if (paint.measureText(text) <= maxWidth) return text
        var end = text.length
        while (end > 1 && paint.measureText(text.substring(0, end) + "…") > maxWidth) {
            end--
        }
        return text.substring(0, end) + "…"
    }
}
