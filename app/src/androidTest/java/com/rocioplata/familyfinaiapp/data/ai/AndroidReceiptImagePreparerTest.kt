package com.rocioplata.familyfinaiapp.data.ai

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.media.ExifInterface
import android.net.Uri
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.rocioplata.familyfinaiapp.domain.ai.AiSuggestionFailure
import com.rocioplata.familyfinaiapp.domain.ai.AiSuggestionResult
import com.rocioplata.familyfinaiapp.domain.ai.ReceiptImage
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File
import kotlin.random.Random

/** Preparación de la foto del recibo con imágenes generadas (T-05 de la 017, RF-03, CA-03). */
@RunWith(AndroidJUnit4::class)
class AndroidReceiptImagePreparerTest {
    private val context = InstrumentationRegistry.getInstrumentation().targetContext
    private val directory = File(context.cacheDir, "preparer-test").apply { mkdirs() }
    private val preparer = AndroidReceiptImagePreparer(context)

    @After
    fun cleanUp() {
        directory.deleteRecursively()
    }

    /** Mitad superior roja e inferior azul: tras girarla 90° a la derecha, la izquierda es azul y la derecha roja. */
    private fun halves(width: Int, height: Int): Bitmap =
        Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888).apply {
            val canvas = Canvas(this)
            val paint = Paint()
            paint.color = Color.RED
            canvas.drawRect(0f, 0f, width.toFloat(), height / 2f, paint)
            paint.color = Color.BLUE
            canvas.drawRect(0f, height / 2f, width.toFloat(), height.toFloat(), paint)
        }

    private fun noise(width: Int, height: Int): Bitmap {
        val random = Random(17)
        val pixels = IntArray(width * height) { random.nextInt() or 0xFF000000.toInt() }
        return Bitmap.createBitmap(pixels, width, height, Bitmap.Config.ARGB_8888)
    }

    private fun file(name: String, bitmap: Bitmap, format: Bitmap.CompressFormat = Bitmap.CompressFormat.JPEG): File =
        File(directory, name).apply {
            outputStream().use { bitmap.compress(format, 95, it) }
            bitmap.recycle()
        }

    private fun prepare(file: File, preparer: AndroidReceiptImagePreparer = this.preparer) =
        runBlocking { preparer.prepare(Uri.fromFile(file).toString()) }

    private fun AiSuggestionResult<ReceiptImage>.bytes() = (this as AiSuggestionResult.Success).value.bytes

    private fun bounds(bytes: ByteArray): Pair<Int, Int> {
        val options = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size, options)
        return options.outWidth to options.outHeight
    }

    private fun isJpeg(bytes: ByteArray) = bytes[0] == 0xFF.toByte() && bytes[1] == 0xD8.toByte()

    @Test
    fun fotoGrandeGiradaYConUbicacion_seOrientaReduceYLimpia() {
        val photo = file("photo.jpg", halves(4000, 3000))
        ExifInterface(photo.absolutePath).apply {
            setAttribute(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_ROTATE_90.toString())
            setAttribute(ExifInterface.TAG_GPS_LATITUDE, "33/1,26/1,0/1")
            setAttribute(ExifInterface.TAG_GPS_LATITUDE_REF, "S")
            setAttribute(ExifInterface.TAG_GPS_LONGITUDE, "70/1,39/1,0/1")
            setAttribute(ExifInterface.TAG_GPS_LONGITUDE_REF, "W")
            setAttribute(ExifInterface.TAG_MAKE, "Fabricante")
            setAttribute(ExifInterface.TAG_MODEL, "Modelo")
            saveAttributes()
        }
        val original = photo.readBytes()

        val bytes = prepare(photo).bytes()

        assertTrue(isJpeg(bytes))
        assertTrue("${bytes.size} bytes", bytes.size < 10 * 1024 * 1024)
        assertEquals(1536 to 2048, bounds(bytes))
        val decoded = BitmapFactory.decodeByteArray(bytes, 0, bytes.size)
        assertEquals(Color.BLUE, nearest(decoded.getPixel(100, 1024)))
        assertEquals(Color.RED, nearest(decoded.getPixel(1436, 1024)))
        val prepared = File(directory, "prepared.jpg").apply { writeBytes(bytes) }
        ExifInterface(prepared.absolutePath).let { exif ->
            assertNull(exif.getAttribute(ExifInterface.TAG_GPS_LATITUDE))
            assertNull(exif.getAttribute(ExifInterface.TAG_GPS_LONGITUDE))
            assertNull(exif.getAttribute(ExifInterface.TAG_MAKE))
            assertNull(exif.getAttribute(ExifInterface.TAG_MODEL))
            val orientation = exif.getAttributeInt(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_UNDEFINED)
            assertTrue(
                "$orientation",
                orientation == ExifInterface.ORIENTATION_UNDEFINED || orientation == ExifInterface.ORIENTATION_NORMAL,
            )
        }
        assertArrayEquals(original, photo.readBytes())
    }

    @Test
    fun fotoPequena_noSeAmplia() {
        val bytes = prepare(file("small.jpg", halves(800, 600))).bytes()

        assertEquals(800 to 600, bounds(bytes))
    }

    @Test
    fun pngYWebp_seAceptanYSalenComoJpeg() {
        val png = prepare(file("receipt.png", halves(1000, 500), Bitmap.CompressFormat.PNG)).bytes()
        val webp = prepare(file("receipt.webp", halves(1000, 500), Bitmap.CompressFormat.WEBP_LOSSY)).bytes()

        assertTrue(isJpeg(png))
        assertTrue(isJpeg(webp))
        assertEquals(1000 to 500, bounds(webp))
    }

    @Test
    fun siPasaDelLimite_seReintentaConMenosResolucion() {
        val photo = file("noise.jpg", noise(3000, 2000))
        val first = prepare(photo).bytes()

        val limited = AndroidReceiptImagePreparer(context, maxBytes = first.size - 1)
        val bytes = prepare(photo, limited).bytes()

        assertEquals(1600 to 1067, bounds(bytes))
        assertTrue(bytes.size < first.size)
    }

    @Test
    fun siTampocoCabeConMenosResolucion_esIlegible() {
        val photo = file("noise.jpg", noise(3000, 2000))

        val result = prepare(photo, AndroidReceiptImagePreparer(context, maxBytes = 1))

        assertEquals(AiSuggestionResult.Failure(AiSuggestionFailure.UnreadableImage), result)
    }

    @Test
    fun archivoVacioBasuraOInexistente_esIlegible() {
        val empty = File(directory, "empty.jpg").apply { writeBytes(ByteArray(0)) }
        val garbage = File(directory, "garbage.jpg").apply { writeBytes(Random(3).nextBytes(2048)) }
        val missing = File(directory, "missing.jpg")
        val unreadable = AiSuggestionResult.Failure(AiSuggestionFailure.UnreadableImage)

        assertEquals(unreadable, prepare(empty))
        assertEquals(unreadable, prepare(garbage))
        assertEquals(unreadable, prepare(missing))
    }

    /** El JPEG cambia un poco los colores: se compara con el más cercano de los dos usados. */
    private fun nearest(pixel: Int): Int =
        if (Color.red(pixel) > Color.blue(pixel)) Color.RED else Color.BLUE
}
