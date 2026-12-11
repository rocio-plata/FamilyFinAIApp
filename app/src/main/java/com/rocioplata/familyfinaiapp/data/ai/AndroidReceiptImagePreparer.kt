package com.rocioplata.familyfinaiapp.data.ai

import android.content.ContentResolver
import android.content.Context
import android.graphics.Bitmap
import android.graphics.ImageDecoder
import androidx.core.net.toUri
import com.rocioplata.familyfinaiapp.domain.ai.AiSuggestionFailure
import com.rocioplata.familyfinaiapp.domain.ai.AiSuggestionResult
import com.rocioplata.familyfinaiapp.domain.ai.ReceiptImage
import com.rocioplata.familyfinaiapp.domain.ai.ReceiptImagePreparer
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.IOException
import kotlin.math.max
import kotlin.math.roundToInt

/**
 * Prepara la foto del recibo para enviarla (RF-03 de la 017): `ImageDecoder` aplica la orientación EXIF, se reduce el
 * lado mayor sin ampliar y se vuelve a codificar como JPEG. Recodificar desde el `Bitmap` descarta todos los metadatos
 * (ubicación, dispositivo) y la imagen original no se toca. Si pasa de [maxBytes], se intenta con menos resolución y
 * calidad; si aún pasa o no se puede decodificar, es [AiSuggestionFailure.UnreadableImage].
 */
class AndroidReceiptImagePreparer(
    context: Context,
    private val dispatcher: CoroutineDispatcher = Dispatchers.Default,
    /** Margen bajo los 10 MB del backend. */
    private val maxBytes: Int = MAX_BYTES,
) : ReceiptImagePreparer {
    private val resolver: ContentResolver = context.applicationContext.contentResolver

    override suspend fun prepare(uri: String): AiSuggestionResult<ReceiptImage> = withContext(dispatcher) {
        val source = ImageDecoder.createSource(resolver, uri.toUri())
        for (attempt in ATTEMPTS) {
            val bytes = try {
                encode(source, attempt)
            } catch (_: IOException) {
                // Incluye `ImageDecoder.DecodeException` y un archivo que no existe o está vacío.
                return@withContext unreadable()
            } catch (_: SecurityException) {
                return@withContext unreadable()
            } catch (_: IllegalArgumentException) {
                return@withContext unreadable()
            }
            ensureActive()
            if (bytes.size <= maxBytes) return@withContext AiSuggestionResult.Success(ReceiptImage(bytes))
        }
        unreadable()
    }

    private fun encode(source: ImageDecoder.Source, attempt: Attempt): ByteArray {
        val bitmap = ImageDecoder.decodeBitmap(source) { decoder, info, _ ->
            // `info.size` ya viene orientado: escalar igual ambos lados conserva la proporción.
            val width = info.size.width
            val height = info.size.height
            val scale = attempt.maxSide.toFloat() / max(width, height)
            if (scale < 1f) decoder.setTargetSize((width * scale).roundToInt(), (height * scale).roundToInt())
            // Un bitmap por hardware no se puede comprimir.
            decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
        }
        return try {
            ByteArrayOutputStream().use { out ->
                bitmap.compress(Bitmap.CompressFormat.JPEG, attempt.quality, out)
                out.toByteArray()
            }
        } finally {
            bitmap.recycle()
        }
    }

    private fun unreadable() = AiSuggestionResult.Failure(AiSuggestionFailure.UnreadableImage)

    private data class Attempt(val maxSide: Int, val quality: Int)

    private companion object {
        const val MAX_BYTES = 9 * 1024 * 1024
        val ATTEMPTS = listOf(Attempt(maxSide = 2048, quality = 85), Attempt(maxSide = 1600, quality = 75))
    }
}
