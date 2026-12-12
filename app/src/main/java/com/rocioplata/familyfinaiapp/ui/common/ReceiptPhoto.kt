package com.rocioplata.familyfinaiapp.ui.common

import android.graphics.BitmapFactory
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.rocioplata.familyfinaiapp.R
import com.rocioplata.familyfinaiapp.domain.ai.ReceiptImage
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlin.math.max

/**
 * La foto del recibo decodificada fuera del hilo principal y reducida a [maxSidePx] (submuestreo en potencias de 2):
 * una miniatura no ocupa la memoria de la foto entera. Es nula mientras se decodifica o si no se puede.
 */
@Composable
fun rememberReceiptBitmap(image: ReceiptImage, maxSidePx: Int): ImageBitmap? {
    val bitmap by produceState<ImageBitmap?>(initialValue = null, image, maxSidePx) {
        value = withContext(Dispatchers.Default) { decodeReduced(image.bytes, maxSidePx) }
    }
    return bitmap
}

private fun decodeReduced(bytes: ByteArray, maxSidePx: Int): ImageBitmap? {
    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
    if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null
    var sample = 1
    while (max(bounds.outWidth, bounds.outHeight) / (sample * 2) >= maxSidePx) sample *= 2
    val options = BitmapFactory.Options().apply { inSampleSize = sample }
    return BitmapFactory.decodeByteArray(bytes, 0, bytes.size, options)?.asImageBitmap()
}

/**
 * Miniatura de [size] que abre la foto ampliada (RF-05 de la 017). TalkBack la lee como «Foto del recibo» con la acción
 * «Ampliar»; el área táctil es de al menos 48 dp.
 */
@Composable
fun ReceiptThumbnail(image: ReceiptImage, onClick: () -> Unit, modifier: Modifier = Modifier, size: Dp = 48.dp) {
    val sidePx = with(LocalDensity.current) { size.roundToPx() } * 2
    val bitmap = rememberReceiptBitmap(image, sidePx)
    val description = stringResource(R.string.receipt_photo_description)
    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier
            .size(max(size.value, 48f).dp)
            .clip(RoundedCornerShape(8.dp))
            .clickable(onClickLabel = stringResource(R.string.receipt_photo_enlarge), role = Role.Button, onClick = onClick)
            .background(MaterialTheme.colorScheme.surfaceVariant),
    ) {
        if (bitmap != null) {
            Image(
                bitmap = bitmap,
                contentDescription = description,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
            )
        } else {
            CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp)
        }
    }
}

/** La foto del recibo a pantalla completa, entera y con «Cerrar» (RF-05 de la 017); atrás también la cierra. */
@Composable
fun ReceiptPhotoDialog(image: ReceiptImage, onDismiss: () -> Unit) {
    val window = LocalWindowInfo.current.containerSize
    val sidePx = max(window.width, window.height)
    val bitmap = rememberReceiptBitmap(image, sidePx)
    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(MaterialTheme.colorScheme.scrim)
                .systemBarsPadding()
                .testTag("receipt_photo_dialog"),
        ) {
            if (bitmap != null) {
                Image(
                    bitmap = bitmap,
                    contentDescription = stringResource(R.string.receipt_photo_description),
                    contentScale = ContentScale.Fit,
                    modifier = Modifier.fillMaxSize().padding(16.dp),
                )
            } else {
                CircularProgressIndicator(modifier = Modifier.align(Alignment.Center))
            }
            IconButton(
                onClick = onDismiss,
                colors = IconButtonDefaults.filledIconButtonColors(),
                modifier = Modifier.align(Alignment.TopEnd).padding(8.dp).testTag("receipt_photo_close"),
            ) {
                Icon(Icons.Filled.Close, contentDescription = stringResource(R.string.receipt_photo_close))
            }
        }
    }
}
