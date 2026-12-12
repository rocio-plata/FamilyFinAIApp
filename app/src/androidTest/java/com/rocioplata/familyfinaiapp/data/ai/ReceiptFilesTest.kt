package com.rocioplata.familyfinaiapp.data.ai

import android.net.Uri
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.After
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File

/** Fotos temporales de la cámara y su `FileProvider` (T-04 de la 017, RF-10). */
@RunWith(AndroidJUnit4::class)
class ReceiptFilesTest {
    private val context = InstrumentationRegistry.getInstrumentation().targetContext
    private val files = ReceiptFiles(context)
    private val directory = File(context.cacheDir, "receipts")

    @After
    fun cleanUp() = files.clear()

    @Test
    fun nuevaFoto_esUnArchivoVacioDeLaCarpetaConUriDelProveedor() {
        val uri = Uri.parse(files.newCaptureUri())

        assertEquals("content", uri.scheme)
        assertEquals("${context.packageName}.receipts", uri.authority)
        val created = directory.listFiles().orEmpty().single()
        assertEquals(0L, created.length())
        assertTrue(created.name.startsWith("capture-"))
    }

    @Test
    fun laCamaraPuedeEscribirPorElUriYLaAppLeerlo() {
        val uri = Uri.parse(files.newCaptureUri())

        context.contentResolver.openOutputStream(uri)!!.use { it.write(byteArrayOf(1, 2, 3)) }

        val read = context.contentResolver.openInputStream(uri)!!.use { it.readBytes() }
        assertArrayEquals(byteArrayOf(1, 2, 3), read)
    }

    @Test
    fun borrar_quitaSoloEseArchivo() {
        val first = files.newCaptureUri()
        files.newCaptureUri()

        files.delete(first)

        assertEquals(1, directory.listFiles().orEmpty().size)
        files.delete(first)
    }

    @Test
    fun borrar_ignoraUrisQueNoSonDeLaCarpeta() {
        val outside = File(context.cacheDir, "outside.jpg").apply { writeBytes(byteArrayOf(1)) }

        files.delete(Uri.fromFile(outside).toString())
        files.delete("content://media/external/images/media/1")

        assertTrue(outside.exists())
        outside.delete()
    }

    @Test
    fun vaciar_borraTodasLasFotos() {
        repeat(3) { files.newCaptureUri() }

        files.clear()

        assertEquals(0, directory.listFiles().orEmpty().size)
    }
}
