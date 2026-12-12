package com.rocioplata.familyfinaiapp.ui.ai

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.MediaStore
import androidx.core.net.toUri
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.rocioplata.familyfinaiapp.data.ai.ReceiptFiles
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

/** Contratos de cámara y galería con `Intent` reales, y permisos del manifiesto fusionado (T-09 de la 017, RF-01, CA-01). */
@RunWith(AndroidJUnit4::class)
class ReceiptCaptureTest {
    private val context = InstrumentationRegistry.getInstrumentation().targetContext
    private val files = ReceiptFiles(context)

    @After
    fun tearDown() = files.clear()

    @Test
    fun laCamaraEscribeEnElUriDelFileProvider() {
        val uri = files.newCaptureUri()
        val intent = receiptCameraContract().createIntent(context, uri.toUri())
        assertEquals(MediaStore.ACTION_IMAGE_CAPTURE, intent.action)
        @Suppress("DEPRECATION")
        val output = intent.getParcelableExtra<Uri>(MediaStore.EXTRA_OUTPUT)
        assertEquals(uri.toUri(), output)
        assertEquals("content", output?.scheme)
        assertEquals("${context.packageName}.receipts", output?.authority)
    }

    @Test
    fun laGaleriaUsaElSelectorDeFotosSoloConImagenes() {
        val intent = receiptGalleryContract().createIntent(context, receiptGalleryRequest())
        assertEquals(MediaStore.ACTION_PICK_IMAGES, intent.action)
        assertEquals("image/*", intent.type)
    }

    @Test
    fun laGaleriaDevuelveElUriElegidoYCancelarNoDevuelveNada() {
        val picked = "content://media/picker/0/1".toUri()
        val contract = receiptGalleryContract()
        assertEquals(picked, contract.parseResult(android.app.Activity.RESULT_OK, Intent().setData(picked)))
        assertEquals(null, contract.parseResult(android.app.Activity.RESULT_CANCELED, null))
    }

    @Test
    fun elEmuladorTieneCamara() {
        assertTrue(isCameraAvailable(context))
    }

    @Test
    fun noSePidenPermisosDeCamaraNiDeAlmacenamiento() {
        val info = context.packageManager.getPackageInfo(
            context.packageName,
            PackageManager.PackageInfoFlags.of(PackageManager.GET_PERMISSIONS.toLong()),
        )
        val requested = info.requestedPermissions.orEmpty().toSet()
        listOf(
            Manifest.permission.CAMERA,
            Manifest.permission.READ_EXTERNAL_STORAGE,
            Manifest.permission.WRITE_EXTERNAL_STORAGE,
            Manifest.permission.READ_MEDIA_IMAGES,
            Manifest.permission.READ_MEDIA_VISUAL_USER_SELECTED,
        ).forEach { assertFalse("No debe pedir $it", it in requested) }
    }
}
