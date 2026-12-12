package com.rocioplata.familyfinaiapp.domain.ai

/**
 * La foto de un recibo ya preparada para enviar (RF-03 de la 017): JPEG reducido y sin metadatos. Vive solo en memoria;
 * [toString] no muestra su contenido.
 */
class ReceiptImage(val bytes: ByteArray) {
    override fun toString(): String = "ReceiptImage(size=${bytes.size})"
}

/**
 * Prepara la imagen elegida o tomada (RF-03 de la 017). [uri] es el texto de un URI `content://` o `file://`; la imagen
 * original nunca se modifica. Si no se puede abrir o preparar devuelve [AiSuggestionFailure.UnreadableImage].
 */
fun interface ReceiptImagePreparer {
    suspend fun prepare(uri: String): AiSuggestionResult<ReceiptImage>
}

/** Archivos temporales donde la cámara del sistema deja la foto (RF-10 de la 017); se borran tras usarlos. */
interface ReceiptCaptureFiles {
    /** Crea un archivo vacío nuevo y devuelve su URI `content://` para que la cámara escriba en él. */
    fun newCaptureUri(): String

    /** Borra el archivo de [uri] si es uno de estos temporales; si no existe, no hace nada. */
    fun delete(uri: String)
}
