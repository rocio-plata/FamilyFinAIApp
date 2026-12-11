package com.rocioplata.familyfinaiapp.domain.ai

/**
 * La foto de un recibo ya preparada para enviar (RF-03 de la 017): JPEG reducido y sin metadatos. Vive solo en memoria;
 * [toString] no muestra su contenido.
 */
class ReceiptImage(val bytes: ByteArray) {
    override fun toString(): String = "ReceiptImage(size=${bytes.size})"
}
