package com.rocioplata.familyfinaiapp.data.ai

import android.content.Context
import androidx.core.content.FileProvider
import androidx.core.net.toUri
import com.rocioplata.familyfinaiapp.domain.ai.ReceiptCaptureFiles
import java.io.File

/**
 * Carpeta `cache/receipts/` para las fotos de la cámara (RF-10 de la 017), expuesta con el `FileProvider` de autoridad
 * `<paquete>.receipts` (ver `res/xml/receipt_file_paths.xml`). La caché no entra en las copias de seguridad. Lo que
 * quede tras terminarse el proceso se borra al arrancar con [clear].
 */
class ReceiptFiles(context: Context) : ReceiptCaptureFiles {
    private val appContext = context.applicationContext
    private val authority = "${appContext.packageName}$AUTHORITY_SUFFIX"
    private val directory = File(appContext.cacheDir, DIRECTORY)

    override fun newCaptureUri(): String {
        directory.mkdirs()
        val file = File.createTempFile(PREFIX, SUFFIX, directory)
        return FileProvider.getUriForFile(appContext, authority, file).toString()
    }

    override fun delete(uri: String) {
        val parsed = uri.toUri()
        if (parsed.scheme != "content" || parsed.authority != authority) return
        appContext.contentResolver.delete(parsed, null, null)
    }

    /** Vacía la carpeta; se llama al arrancar, fuera del hilo principal. */
    fun clear() {
        directory.listFiles()?.forEach { it.delete() }
    }

    private companion object {
        const val AUTHORITY_SUFFIX = ".receipts"
        const val DIRECTORY = "receipts"
        const val PREFIX = "capture-"
        const val SUFFIX = ".jpg"
    }
}
