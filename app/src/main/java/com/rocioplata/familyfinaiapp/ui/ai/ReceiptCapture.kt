package com.rocioplata.familyfinaiapp.ui.ai

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.provider.MediaStore
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.core.net.toUri

/** Las dos formas de conseguir la foto del recibo (RF-01 de la 017). */
class ReceiptPickers(val takePhoto: () -> Unit, val pickFromGallery: () -> Unit)

/** Cámara del sistema: escribe la foto en el URI del `FileProvider` y devuelve si la tomó. No requiere `CAMERA`. */
internal fun receiptCameraContract() = ActivityResultContracts.TakePicture()

/** Selector de fotos del sistema, solo imágenes: en API 34 no requiere permisos de almacenamiento. */
internal fun receiptGalleryContract() = ActivityResultContracts.PickVisualMedia()

internal fun receiptGalleryRequest() =
    PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)

/**
 * Hay alguna app de cámara que atienda `ACTION_IMAGE_CAPTURE` (RF-01). Requiere la consulta `<queries>` del manifiesto; se
 * vuelve a consultar al volver a primer plano, como «Dictar».
 */
fun isCameraAvailable(context: Context): Boolean = context.packageManager
    .queryIntentActivities(
        Intent(MediaStore.ACTION_IMAGE_CAPTURE),
        PackageManager.ResolveInfoFlags.of(PackageManager.MATCH_DEFAULT_ONLY.toLong()),
    )
    .isNotEmpty()

/**
 * Lanzadores de «Tomar foto» y «Elegir de la galería». El URI de la cámara se crea con [newCaptureUri] y se entrega a
 * [onCaptureRequested] **antes** de lanzar, para que sobreviva a recrear la actividad: el resultado de la cámara solo dice
 * si se tomó (CA-13). Si la cámara desapareció entre la consulta y el toque, se da por cancelada (borra el archivo) y se
 * llama a [onCameraUnavailable] para volver a consultar. El selector de fotos es parte del sistema desde API 33.
 */
@Composable
fun rememberReceiptPickers(
    newCaptureUri: () -> String,
    onCaptureRequested: (String) -> Unit,
    onCaptureResult: (Boolean) -> Unit,
    onPicked: (String?) -> Unit,
    onCameraUnavailable: () -> Unit,
): ReceiptPickers {
    val camera = rememberLauncherForActivityResult(receiptCameraContract(), onCaptureResult)
    val gallery = rememberLauncherForActivityResult(receiptGalleryContract()) { uri -> onPicked(uri?.toString()) }
    val currentNewUri = rememberUpdatedState(newCaptureUri)
    val currentRequested = rememberUpdatedState(onCaptureRequested)
    val currentResult = rememberUpdatedState(onCaptureResult)
    val currentUnavailable = rememberUpdatedState(onCameraUnavailable)
    return remember(camera, gallery) {
        ReceiptPickers(
            takePhoto = {
                val uri = currentNewUri.value()
                currentRequested.value(uri)
                try {
                    camera.launch(uri.toUri())
                } catch (_: ActivityNotFoundException) {
                    currentResult.value(false)
                    currentUnavailable.value()
                }
            },
            pickFromGallery = { gallery.launch(receiptGalleryRequest()) },
        )
    }
}
