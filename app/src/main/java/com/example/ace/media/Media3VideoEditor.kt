package com.example.ace.media

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Shader
import android.graphics.Typeface
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import androidx.media3.common.MediaItem
import androidx.media3.common.util.UnstableApi
import androidx.media3.effect.BitmapOverlay
import androidx.media3.effect.OverlayEffect
import androidx.media3.effect.Presentation
import androidx.media3.transformer.Composition
import androidx.media3.transformer.EditedMediaItem
import androidx.media3.transformer.EditedMediaItemSequence
import androidx.media3.transformer.Effects
import androidx.media3.transformer.ExportException
import androidx.media3.transformer.ExportResult
import androidx.media3.transformer.Transformer
import com.example.ace.data.model.VideoFormat
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

data class RenderSceneInput(
    val imageFile: File,
    val captionText: String,
    val durationMs: Long
)

data class RenderOutput(
    val outputFile: File,
    val durationMs: Long,
    val width: Int,
    val height: Int,
    val hasAudio: Boolean,
    val qaPassed: Boolean,
    val qaSummary: String
)

@UnstableApi
class Media3VideoEditor(private val context: Context) {

    /**
     * Generates a clean editorial graphic plate on-device when an external image model
     * is unavailable or as a base graphic for titles/thumbnails.
     */
    fun createGraphicPlate(
        outFile: File,
        width: Int,
        height: Int,
        headline: String,
        subLabel: String,
        accentHex: Int = Color.parseColor("#00E5FF")
    ): File {
        outFile.parentFile?.mkdirs()
        val bmp = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)

        val bgPaint = Paint().apply {
            shader = LinearGradient(
                0f, 0f, width.toFloat(), height.toFloat(),
                intArrayOf(Color.parseColor("#090B10"), Color.parseColor("#131A29"), Color.parseColor("#1A1330")),
                null,
                Shader.TileMode.CLAMP
            )
        }
        canvas.drawRect(0f, 0f, width.toFloat(), height.toFloat(), bgPaint)

        // Subtle geometric accent lines
        val linePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = accentHex
            alpha = 70
            strokeWidth = 4f
        }
        canvas.drawLine(width * 0.08f, height * 0.16f, width * 0.92f, height * 0.16f, linePaint)
        canvas.drawLine(width * 0.08f, height * 0.84f, width * 0.92f, height * 0.84f, linePaint)

        val labelPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = accentHex
            textSize = (width * 0.036f).coerceAtLeast(24f)
            typeface = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
        }
        canvas.drawText(subLabel.uppercase().take(48), width * 0.08f, height * 0.13f, labelPaint)

        val titlePaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            textSize = (width * 0.068f).coerceAtLeast(40f)
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
        }
        val textWidth = (width * 0.84f).toInt().coerceAtLeast(100)
        val staticLayout = StaticLayout.Builder
            .obtain(headline.take(140), 0, headline.take(140).length, titlePaint, textWidth)
            .setAlignment(Layout.Alignment.ALIGN_NORMAL)
            .setLineSpacing(10f, 1.1f)
            .build()
        canvas.save()
        canvas.translate(width * 0.08f, height * 0.34f)
        staticLayout.draw(canvas)
        canvas.restore()

        FileOutputStream(outFile).use { fos ->
            bmp.compress(Bitmap.CompressFormat.PNG, 95, fos)
        }
        bmp.recycle()
        return outFile
    }

    private fun createOverlayBitmap(
        width: Int,
        height: Int,
        captionText: String,
        watermarkText: String
    ): Bitmap {
        val bmp = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)
        canvas.drawColor(Color.TRANSPARENT)

        if (watermarkText.isNotBlank()) {
            val wmPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.argb(170, 0, 229, 255)
                textSize = (width * 0.028f).coerceAtLeast(20f)
                typeface = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
            }
            canvas.drawText(watermarkText.take(28), width * 0.06f, height * 0.07f, wmPaint)
        }

        if (captionText.isNotBlank()) {
            val boxPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.argb(190, 9, 11, 16)
            }
            val captionPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.WHITE
                textSize = (width * 0.044f).coerceAtLeast(28f)
                typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
            }
            val maxW = (width * 0.84f).toInt().coerceAtLeast(120)
            val cleanCaption = captionText.take(120)
            val layout = StaticLayout.Builder
                .obtain(cleanCaption, 0, cleanCaption.length, captionPaint, maxW)
                .setAlignment(Layout.Alignment.ALIGN_CENTER)
                .build()
            val topY = height * 0.72f
            val pad = 24f
            canvas.drawRoundRect(
                width * 0.06f,
                topY - pad,
                width * 0.94f,
                topY + layout.height + pad,
                20f,
                20f,
                boxPaint
            )
            canvas.save()
            canvas.translate(width * 0.08f, topY)
            layout.draw(canvas)
            canvas.restore()
        }
        return bmp
    }

    suspend fun renderVideo(
        scenes: List<RenderSceneInput>,
        audioFile: File?,
        outputFile: File,
        format: VideoFormat,
        watermarkText: String,
        onProgress: (Int) -> Unit = {}
    ): Result<RenderOutput> = withContext(Dispatchers.Main) {
        try {
            require(scenes.isNotEmpty()) { "At least one visual scene is required to render." }
            outputFile.parentFile?.mkdirs()
            if (outputFile.exists()) outputFile.delete()

            val presentation = Presentation.createForWidthAndHeight(
                format.width,
                format.height,
                Presentation.LAYOUT_SCALE_TO_FIT_WITH_CROP
            )

            val videoEditedItems = scenes.map { scene ->
                val overlayBmp = createOverlayBitmap(
                    format.width,
                    format.height,
                    scene.captionText,
                    watermarkText
                )
                val bitmapOverlay = BitmapOverlay.createStaticBitmapOverlay(overlayBmp)
                val overlayEffect = OverlayEffect(listOf(bitmapOverlay))
                val mediaItem = MediaItem.fromUri(Uri.fromFile(scene.imageFile))
                EditedMediaItem.Builder(mediaItem)
                    .setDurationUs(scene.durationMs.coerceAtLeast(1500L) * 1000L)
                    .setFrameRate(30)
                    .setEffects(Effects(emptyList(), listOf(presentation, overlayEffect)))
                    .build()
            }

            val sequences = mutableListOf<EditedMediaItemSequence>()
            sequences.add(EditedMediaItemSequence.Builder(videoEditedItems).build())

            if (audioFile != null && audioFile.exists() && audioFile.length() > 0L) {
                val audioItem = EditedMediaItem.Builder(MediaItem.fromUri(Uri.fromFile(audioFile))).build()
                sequences.add(EditedMediaItemSequence.Builder(listOf(audioItem)).build())
            }

            val composition = Composition.Builder(sequences).build()
            val handler = Handler(Looper.getMainLooper())

            suspendCancellableCoroutine { cont ->
                val transformer = Transformer.Builder(context)
                    .addListener(object : Transformer.Listener {
                        override fun onCompleted(composition: Composition, exportResult: ExportResult) {
                            onProgress(100)
                            if (cont.isActive) cont.resume(Unit)
                        }

                        override fun onError(
                            composition: Composition,
                            exportResult: ExportResult,
                            exportException: ExportException
                        ) {
                            if (cont.isActive) cont.resumeWithException(exportException)
                        }
                    })
                    .build()

                cont.invokeOnCancellation {
                    handler.post { runCatching { transformer.cancel() } }
                }

                onProgress(15)
                transformer.start(composition, outputFile.absolutePath)
            }

            val validated = withContext(Dispatchers.IO) {
                validateExport(outputFile, format)
            }
            Result.success(validated)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    fun validateExport(file: File, expectedFormat: VideoFormat): RenderOutput {
        if (!file.exists() || file.length() < 1024L) {
            return RenderOutput(
                outputFile = file,
                durationMs = 0L,
                width = 0,
                height = 0,
                hasAudio = false,
                qaPassed = false,
                qaSummary = "Exported file missing or empty"
            )
        }
        val retriever = MediaMetadataRetriever()
        return try {
            retriever.setDataSource(file.absolutePath)
            val durMs = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull() ?: 0L
            val w = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_WIDTH)?.toIntOrNull() ?: 0
            val h = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_HEIGHT)?.toIntOrNull() ?: 0
            val hasAudio = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_HAS_AUDIO) == "yes"
            val hasVideo = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_HAS_VIDEO) == "yes"
            val passed = hasVideo && durMs > 1000L && w > 0 && h > 0
            val summary = buildString {
                append("MP4 verified (${w}x${h}, ${durMs / 1000.0}s, ")
                append(if (hasAudio) "audio present" else "silent visual")
                append(", target=${expectedFormat.resolutionTag})")
            }
            RenderOutput(file, durMs, w, h, hasAudio, passed, summary)
        } catch (e: Exception) {
            RenderOutput(file, 0L, 0, 0, false, false, "QA inspection failed: ${e.message}")
        } finally {
            runCatching { retriever.release() }
        }
    }
}
