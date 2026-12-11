# TASKS: Registro por recibo con IA

**SPEC:** `docs/features/017-ai-receipt-entry/SPEC.md` (Aprobada)
**PLAN:** `docs/features/017-ai-receipt-entry/PLAN.md` (Aprobado)

<!-- Tareas de máx. 20-30 min, en orden de dependencia. Marcar [x] solo tras
ejecutar la validación y registrar en "Evidencia" el resultado real. Si una
tarea queda bloqueada, anotar el motivo en "Evidencia". -->

Rutas relativas a `app/src/main/java/com/rocioplata/familyfinaiapp/` salvo
indicación. Los tests JVM van en `app/src/test/…` y los de UI e instrumentados en
`app/src/androidTest/…`, en el mismo paquete que lo que prueban. «Tests de X»
significa `./gradlew :app:testDebugUnitTest --tests "*X"`; los instrumentados, con
`:app:connectedDebugAndroidTest` filtrado por clase o paquete.

**Dependencias externas:** backend local en `main` (PR 175, `732c869`) con
`AI_RECEIPT_PROVIDER` real (ya configurado por la persona, 2026-12-11) para T-12; imágenes
de boletas en la galería del emulador (`adb push`); cuentas de prueba `DEV_TEST*` y
`DEV_TEST2*` de `local.properties` para CA-09.

**Estado (2026-12-11):** T-01 a T-07 hechas.

**Autorización:** este documento no autoriza a implementar. Cada tarea empieza cuando
la persona lo pide.

## Dominio y datos

- [x] **T-01 · Origen de la sugerencia**
  - **Cubre:** RF-05, RF-08 · CA-05, CA-08 · **Depende de:** —
  - **Alcance:** `domain/ai/AiSuggestion.kt`: `rawText` pasa a `input: SuggestionInput` (sellado: `Text(rawText)`, `Receipt(merchantName)`, sin datos de la persona en `toString`). `ui/movements/MovementPrefill.kt`: `SuggestionReview.rawText` pasa a `reference: ReviewReference` (`Text(rawText)`, `Receipt(merchantName, image: ReceiptImage?)`; `ReceiptImage` se crea aquí en `domain/ai/ReceiptImage.kt` con sus bytes y `toString` sin contenido). Adaptar `AiSuggestionsRemoteDataSource.toDomain`, `SuggestionHeader` (`ui/movements/MovementFormContent.kt`) y `PendingRow` (`ui/ai/AiTabContent.kt`) para que la 015 se vea igual, y los tests y fakes que usan `rawText`. Sin comportamiento nuevo.
  - **Validación:** suite JVM completa (`testDebugUnitTest`) y tests instrumentados de `ui.ai` y del formulario de movimientos sin cambios de comportamiento.
  - **Hecho cuando:** compila y todo lo anterior pasa igual.
  - **Evidencia:** 2026-12-11. `AiSuggestion.input: SuggestionInput` (`Text`, `Receipt`; `toString` sin texto ni comercio), `domain/ai/ReceiptImage.kt` (bytes, `toString` solo con el tamaño), `SuggestionReview.reference: ReviewReference` (`Text`, `Receipt(merchantName, image)`) y `MovementPrefill.fromSuggestion(…, receiptImage)`. `SuggestionHeader` y `PendingRow` muestran el texto como antes; para un recibo ya muestran «Recibo de» + comercio y «Recibo · <comercio>» (cadenas `ai_review_receipt_label` y `ai_tab_receipt_label`), que T-08 completa con la miniatura. Tests y fakes de la 015 adaptados solo en la construcción (`input = SuggestionInput.Text(…)`, `ReviewReference.Text(…)`), sin cambiar lo que comprueban: `AiReviewTest` 14, `AiTextViewModelTest` 33, `AiTabViewModelTest` 11 y `MovementFormSuggestionTest` 15, todos en verde; suite JVM tras T-01: 2045 tests, 0 fallos. Al cerrar la sección: `./gradlew :app:assembleDebug :app:testDebugUnitTest :app:lintDebug` correcto: 2055 tests JVM, 0 fallos, 0 errores, 0 omitidos; lint con 25 avisos, todos de tipos anteriores (versiones de dependencias, Gradle y `compileSdk`, `OldTargetApi`, `RedundantLabel`, `LockedOrientationActivity`, `DiscouragedApi`, `Typos` «momento» y `PluralsCandidate` de «meses»; uno más que en la 016 por otra versión nueva publicada), ninguno en archivos de la 017. Instrumentados de `ui.ai` y `ui.movements` en `Pixel_9` (API 37): 119 tests, 1 fallo, `MovementFormContentTest.backWithTheDiscardDialogOpenKeepsEditing` (la ventana no recupera el foco en 10 s, `RootViewWithoutFocusException`). Es intermitente y no usa lo cambiado (se dibuja sin sugerencia): con los cambios falló en 2 de 3 ejecuciones de la clase y pasó en la tercera (47 de 47) y ejecutado solo; sin los cambios pasó solo y en una ejecución de la clase. Queda anotado por si reaparece.

- [x] **T-02 · Fallos de imagen y lectura de pendientes de recibo**
  - **Cubre:** RF-08 · CA-08, CA-11 · **Depende de:** T-01
  - **Alcance:** `AiSuggestionFailure`: `UnreadableReceipt`, `UnsupportedImage` y `UnreadableImage`. `AiSuggestionsRemoteDataSource`: `failureOf` mapea `AI_ASSISTANCE.UNREADABLE_RECEIPT`, `AI_ASSISTANCE.UNSUPPORTED_IMAGE_TYPE` y `413`; `pending` acepta `source` `TEXT` (con `rawInput`) y `RECEIPT` (`merchantName`, o `title`, o «Comercio desconocido»); otro `source` se omite. Los nuevos fallos se mapean en `AiTextViewModel.asMovementFailure` sin cambiar lo existente.
  - **Validación:** tests de `AiSuggestionsRemoteDataSourceTest`: lista con texto y recibo mezclados, recibo sin `merchantName` (con y sin `title`), `source` desconocido omitido; cada código y el `413`.
  - **Hecho cuando:** los tests pasan.
  - **Evidencia:** 2026-12-11. `AiSuggestionFailure.UnreadableReceipt`, `UnsupportedImage` y `UnreadableImage` con sus mensajes en `AiTexts`/`strings.xml` (T-07 los usa en la pantalla). `failureOf`: `UNREADABLE_RECEIPT`, `UNSUPPORTED_IMAGE_TYPE` y `413`. `pending` lee `TEXT` (con `rawInput`) y `RECEIPT` (`merchantName`, si no `title`, si no «Comercio desconocido»); otro `source` o un texto sin `rawInput` se omiten; `suggest` (texto) sigue rechazando una respuesta de recibo. `AiSuggestionsRemoteDataSourceTest`: 3 tests nuevos (lista mezclada con recibo, texto sin `rawInput` y `source` desconocido; recibo sin comercio con y sin concepto; respuesta de recibo al sugerir texto) y 3 casos nuevos en los códigos (`UNREADABLE_RECEIPT`, `UNSUPPORTED_IMAGE_TYPE`, `413`). Al cerrar la sección: `./gradlew :app:assembleDebug :app:testDebugUnitTest :app:lintDebug` correcto: 2055 tests JVM, 0 fallos, 0 errores, 0 omitidos; lint con 25 avisos, todos de tipos anteriores (versiones de dependencias, Gradle y `compileSdk`, `OldTargetApi`, `RedundantLabel`, `LockedOrientationActivity`, `DiscouragedApi`, `Typos` «momento» y `PluralsCandidate` de «meses»; uno más que en la 016 por otra versión nueva publicada), ninguno en archivos de la 017. Instrumentados de `ui.ai` y `ui.movements` en `Pixel_9` (API 37): 119 tests, 1 fallo, `MovementFormContentTest.backWithTheDiscardDialogOpenKeepsEditing` (la ventana no recupera el foco en 10 s, `RootViewWithoutFocusException`). Es intermitente y no usa lo cambiado (se dibuja sin sugerencia): con los cambios falló en 2 de 3 ejecuciones de la clase y pasó en la tercera (47 de 47) y ejecutado solo; sin los cambios pasó solo y en una ejecución de la clase. Queda anotado por si reaparece.

- [x] **T-03 · Envío del recibo al backend**
  - **Cubre:** RF-02, RF-03, RF-04 · CA-03, CA-11 · **Depende de:** T-02
  - **Alcance:** `AiSuggestionsRemoteDataSource.suggestFromReceipt(familyId, image)`: `POST …/suggestions/receipt` `multipart/form-data` con un único campo `file`, nombre `receipt.jpg`, `Content-Type: image/jpeg`, 60 s de espera; respuesta `RECEIPT` a dominio (otra cosa es `InvalidData`). `AiSuggestionsRepository`/`…Impl.suggestFromReceipt`: como `suggest` (sin conexión `Offline` sin llamar; éxito añade a pendientes y actualiza la cuota; `UsageLimit` deja la cuota en 0; época de sesión).
  - **Validación:** tests de `AiSuggestionsRemoteDataSourceTest` con `ktor-client-mock` (ruta, método, campo, nombre y tipo del archivo, bytes enviados; 201, 400, 429 con `resetsAt`, 503 y error de red) y de `AiSuggestionsRepositoryImplTest` (sin conexión no llama; éxito en pendientes y cuota; cuota agotada; sesión terminada durante la llamada no deja la pendiente).
  - **Hecho cuando:** los tests pasan.
  - **Evidencia:** 2026-12-11. `AiSuggestionsRemoteDataSource.suggestFromReceipt`: `multipart/form-data` con un solo campo `file`, `filename="receipt.jpg"`, `image/jpeg` y 60 s de espera; respuesta que no sea `RECEIPT` → `InvalidData`. `AiSuggestionsRepository.suggestFromReceipt` comparte con `suggest` el tratamiento (`recordSuggestion`: pendientes, cuota, 429 y época). `AiSuggestionsRemoteDataSourceTest`: 21 tests, 0 fallos (4 nuevos: envío con campo, nombre, tipo, Bearer, una sola `Content-Disposition` y los bytes; **reenvío íntegro tras un 401 y la renovación de `SessionAuth`**; respuesta de texto rechazada; `UNREADABLE_RECEIPT`, `UNSUPPORTED_IMAGE_TYPE`, `413`, `429` con `resetsAt`, `503` y red). `AiSuggestionsRepositoryImplTest`: 18 tests, 0 fallos (4 nuevos: recibo añadido a la lista cargada y cuota consultada; cuota agotada; recibo ilegible sin tocar la lista; respuesta tras terminar la sesión descartada; y sin conexión no llama). Al cerrar la sección: `./gradlew :app:assembleDebug :app:testDebugUnitTest :app:lintDebug` correcto: 2055 tests JVM, 0 fallos, 0 errores, 0 omitidos; lint con 25 avisos, todos de tipos anteriores (versiones de dependencias, Gradle y `compileSdk`, `OldTargetApi`, `RedundantLabel`, `LockedOrientationActivity`, `DiscouragedApi`, `Typos` «momento» y `PluralsCandidate` de «meses»; uno más que en la 016 por otra versión nueva publicada), ninguno en archivos de la 017. Instrumentados de `ui.ai` y `ui.movements` en `Pixel_9` (API 37): 119 tests, 1 fallo, `MovementFormContentTest.backWithTheDiscardDialogOpenKeepsEditing` (la ventana no recupera el foco en 10 s, `RootViewWithoutFocusException`). Es intermitente y no usa lo cambiado (se dibuja sin sugerencia): con los cambios falló en 2 de 3 ejecuciones de la clase y pasó en la tercera (47 de 47) y ejecutado solo; sin los cambios pasó solo y en una ejecución de la clase. Queda anotado por si reaparece.

## Imagen en el dispositivo

- [x] **T-04 · Archivos temporales y `FileProvider`**
  - **Cubre:** RF-10 · CA-10, CA-13 · **Depende de:** —
  - **Alcance:** `data/ai/ReceiptFiles.kt`: carpeta `cacheDir/receipts/`, archivo nuevo para la cámara, su URI con el `FileProvider`, borrar un archivo y vaciar la carpeta. `AndroidManifest.xml`: `<provider>` `androidx.core.content.FileProvider` con autoridad `${applicationId}.receipts`, no exportado, `grantUriPermissions`; `res/xml/receipt_file_paths.xml` limitado a `cache/receipts/`. `AppContainer`: vaciar la carpeta al arrancar en una corrutina de E/S.
  - **Validación:** instrumentado nuevo `ReceiptFilesTest`: el archivo se crea dentro de `receipts/`, el URI es `content://…receipts/…` y se puede abrir con `ContentResolver`, borrar y vaciar funcionan. `assembleDebug` y manifiesto fusionado sin permisos nuevos.
  - **Hecho cuando:** los tests y la comprobación del manifiesto pasan.
  - **Evidencia:** 2026-12-11. `ReceiptCaptureFiles` (dominio, `newCaptureUri`/`delete`) y `data/ai/ReceiptFiles.kt` (además `clear`); `delete` ignora URIs que no sean del proveedor. `<provider>` con autoridad `${applicationId}.receipts`, no exportado y con `grantUriPermissions`; `receipt_file_paths.xml` solo con `cache-path` `receipts/`. `AppContainer` crea `receiptFiles` y lo vacía al arrancar en una corrutina de `Dispatchers.IO`. `ReceiptFilesTest`: 5 tests, 0 fallos (archivo vacío `capture-*` en `receipts/` con URI `content://com.rocioplata.familyfinaiapp.receipts/…`; escribir y leer por el URI con `ContentResolver`; borrar solo ese; ignorar un `file://` y un URI de otra autoridad; vaciar). Manifiesto fusionado de debug: solo `INTERNET`, `ACCESS_NETWORK_STATE` y el permiso interno de AndroidX, sin `CAMERA` ni de almacenamiento. Al cerrar la sección: `./gradlew :app:assembleDebug :app:testDebugUnitTest :app:lintDebug` correcto: 2055 tests JVM, 0 fallos; lint con 25 avisos, los mismos que en T-01 a T-03 y ninguno en archivos de la 017 (dos `UseKtx` de `Uri.parse` en los archivos nuevos se corrigieron con `toUri()`). Instrumentados del paquete `data.ai` en `Pixel_9` (API 37): 11 tests, 0 fallos.

- [x] **T-05 · Preparar la imagen**
  - **Cubre:** RF-03 · CA-03, CA-11 · **Depende de:** T-01
  - **Alcance:** interfaz `ReceiptImagePreparer` en `domain/ai/ReceiptImage.kt` (`prepare(uri)` → `ReceiptImage` o `UnreadableImage`) y `data/ai/AndroidReceiptImagePreparer.kt`: `ImageDecoder` con la orientación aplicada, lado mayor a 2048 px sin ampliar, JPEG calidad 85; si pasa de 9 MB, 1600 px y calidad 75; si sigue o no se decodifica (incluido un archivo vacío de la cámara), `UnreadableImage`. En `Dispatchers.Default` y cancelable. Se crea en `AppContainer`.
  - **Validación:** instrumentado nuevo `AndroidReceiptImagePreparerTest` con imágenes generadas en el test: JPEG de 4000×3000 con EXIF de rotación 90° y GPS → JPEG < 10 MB, lado mayor 2048, ancho y alto intercambiados según la rotación, sin etiquetas GPS ni de dispositivo (`android.media.ExifInterface`); imagen pequeña no se amplía; PNG y WebP se aceptan; archivo vacío y bytes basura → `UnreadableImage`; el archivo original no cambia.
  - **Hecho cuando:** los tests pasan.
  - **Evidencia:** 2026-12-11. `ReceiptImagePreparer` (dominio, `fun interface`) y `AndroidReceiptImagePreparer` (`ImageDecoder` con asignador por software, `setTargetSize` sin ampliar sobre el tamaño ya orientado, recodificación JPEG desde el `Bitmap`, `withContext(Dispatchers.Default)` y `ensureActive` entre intentos; `IOException`, `SecurityException` e `IllegalArgumentException` → `UnreadableImage`); `AppContainer.receiptImagePreparer`. `AndroidReceiptImagePreparerTest`: 6 tests, 0 fallos (4000×3000 con rotación 90°, GPS, fabricante y modelo → JPEG de 1536×2048 < 10 MB con los colores girados, sin GPS ni dispositivo y orientación normal, original intacto; 800×600 no se amplía; PNG y WebP salen como JPEG; sobre el límite se reintenta a 1600 px; sin caber tampoco → `UnreadableImage`; vacío, basura e inexistente → `UnreadableImage`). Al cerrar la sección: `./gradlew :app:assembleDebug :app:testDebugUnitTest :app:lintDebug` correcto: 2055 tests JVM, 0 fallos; lint con 25 avisos, los mismos que en T-01 a T-03 y ninguno en archivos de la 017 (dos `UseKtx` de `Uri.parse` en los archivos nuevos se corrigieron con `toUri()`). Instrumentados del paquete `data.ai` en `Pixel_9` (API 37): 11 tests, 0 fallos.

## Estado y revisión

- [x] **T-06 · Recibo en el estado de «Escribir con IA»**
  - **Cubre:** RF-02, RF-03, RF-04 · CA-02, CA-04, CA-11, CA-12 · **Depende de:** T-03, T-05
  - **Alcance:** `AiTextUiState`: `receipt` (bytes preparados e identificador), `isPreparingReceipt`, `pendingCaptureUri`, `canSuggestReceipt`; «Recibo» y «Dictar» desactivados al preparar o sugerir. `AiTextViewModel` (recibe `ReceiptImagePreparer` y `ReceiptFiles`): `onCaptureRequested(uri)`, `onCaptureResult(ok)` (borra el archivo si es `false` o tras preparar), `onReceiptPicked(uri?)` (nulo no hace nada), preparación cancelable que reemplaza la anterior, `removeReceipt`, `requestClose` que pide confirmar con texto o foto, limpieza de `pendingCaptureUri` en `onCleared`. Avisos de `UnreadableImage`.
  - **Validación:** tests de `AiTextViewModelTest` con un preparador y archivos falsos: elegir foto no llama al repositorio ni cambia la cuota y conserva el texto; cámara cancelada no cambia nada y borra el archivo; galería sin selección no cambia nada; elegir otra durante la preparación cancela la anterior; quitar; imagen ilegible avisa sin `receipt`; atrás con foto y sin texto pide confirmar; `canSuggestReceipt` con la cuota agotada. Regresión: el resto de `AiTextViewModelTest`.
  - **Hecho cuando:** los tests pasan.
  - **Evidencia:** 2026-12-11. `AiTextUiState`: `receipt: ReceiptDraft?` (`id` por foto e imagen; `toString` sin bytes), `isPreparingReceipt`, `pendingCaptureUri`, `canChooseReceipt`, `canSuggestReceipt`; `canDictate` también se bloquea al preparar. `AiTextViewModel` recibe `receiptPreparer` y `receiptFiles` (`AiTextScreen` los toma del `AppContainer`): `onCaptureRequested` (una captura pedida antes de volver borra el archivo anterior), `onCaptureResult`, `onReceiptPicked`, `removeReceipt`, `requestClose` con foto o preparándose, `onCleared` borra el archivo pendiente. La preparación arranca perezosa para que el indicador lo suelte solo la vigente; una foto ilegible avisa `UnreadableImage` y conserva la anterior; una foto que llega con una sugerencia en curso o una revisión abierta se ignora (y se borra si es de la cámara). `AiTextViewModelTest`: 15 tests nuevos (elegir sin llamar ni cambiar la cuota y con el texto conservado; galería sin selección; cámara con foto, borrado tras preparar; cámara cancelada; segunda captura pedida; otra foto durante la preparación cancela la anterior; identificador por foto; quitar; ilegible sin y con foto anterior; dictar, elegir y sugerir desactivados al preparar; cerrar con foto y preparándose pide confirmar; cuota agotada; fin de la ruta con `ViewModelStore.clear()` borra el archivo pendiente). Al cerrar la sección: `./gradlew :app:assembleDebug :app:testDebugUnitTest :app:lintDebug` correcto: 2078 tests JVM, 0 fallos; lint con 24 avisos, todos de tipos anteriores y ninguno en archivos de la 017. Instrumentado `AiTextLifecycleTest` (constructor ampliado) en `Pixel_9` (API 37): 3 tests, 0 fallos.

- [x] **T-07 · Sugerir desde el recibo y revisión**
  - **Cubre:** RF-04 a RF-07 · CA-05, CA-07, CA-11 · **Depende de:** T-06
  - **Alcance:** `AiTextViewModel.suggestReceipt()`: una sola operación a la vez (`isSuggesting` con `compareAndSet`), abre la revisión con origen `TEXT` y `ReviewReference.Receipt` con la imagen en memoria; desde la lista, imagen nula. Cada fallo conserva `receipt` y avisa (`Offline`, `Network`, `ProviderUnavailable` con «Reintentar»; `UnreadableReceipt` con el consejo de luz y encuadre; `UnsupportedImage`; `UsageLimit`). Textos en `AiTexts` y `strings.xml`.
  - **Validación:** tests de `AiTextViewModelTest`: éxito abre la revisión con comercio, imagen y concepto = comercio; dos toques seguidos envían una vez; descartar y cerrar vuelven con la foto en vista previa; confirmar termina con `Saved`; cada fallo conserva la foto con su aviso; abrir desde la lista una pendiente de recibo da imagen nula.
  - **Hecho cuando:** los tests pasan.
  - **Evidencia:** 2026-12-11. `AiTextViewModel.suggestReceipt()`: misma operación única que `suggest` (`isSuggesting` con `compareAndSet`), revisión con origen `TEXT` y `ReviewReference.Receipt(comercio, imagen)`; desde la lista la imagen es nula. Un fallo conserva la foto y avisa con `AiTextNotice.Failure(failure, canRetryReceipt)`: `true` para `Offline`, `Network` y `ProviderUnavailable` (el botón «Reintentar» lo dibuja T-10); los mensajes ya existían desde T-02. `AiTextViewModelTest`: 8 tests nuevos (revisión con comercio, imagen, concepto «Lider» y gasto; sin foto no envía; dos toques y «Sugerir» de texto a la vez envían una vez; cerrar y descartar vuelven con la misma foto; confirmar termina con `Saved`; seis fallos conservan la foto, avisan y reintentar envía la misma imagen; pendiente de recibo desde la lista sin imagen; foto con revisión abierta ignorada). El archivo pasa a 56 tests, 0 fallos. Al cerrar la sección: `./gradlew :app:assembleDebug :app:testDebugUnitTest :app:lintDebug` correcto: 2078 tests JVM, 0 fallos; lint con 24 avisos, todos de tipos anteriores y ninguno en archivos de la 017. Instrumentado `AiTextLifecycleTest` (constructor ampliado) en `Pixel_9` (API 37): 3 tests, 0 fallos.

- [ ] **T-08 · Referencia del recibo en la revisión y en pendientes**
  - **Cubre:** RF-05, RF-08 · CA-05, CA-08, CA-14 · **Depende de:** T-01
  - **Alcance:** `SuggestionHeader`: para `ReviewReference.Receipt`, el comercio como texto y, si hay imagen, miniatura decodificada a tamaño reducido («Foto del recibo», 48 dp) que abre un diálogo a pantalla completa con cerrar. `PendingRow`: «Recibo · <comercio>» y la descripción de «Descartar» con lo mismo. Cadenas nuevas.
  - **Validación:** tests de UI del formulario (cabecera con comercio y miniatura, con comercio sin imagen, vista ampliada y cierre, descripción) y de `AiTabContentTest` (fila de recibo junto a una de texto). Regresión: cabecera de texto de la 015.
  - **Hecho cuando:** los tests pasan.
  - **Evidencia:** —

## Pantalla y sistema

- [ ] **T-09 · Cámara y galería**
  - **Cubre:** RF-01 · CA-01, CA-12, CA-13 · **Depende de:** T-04
  - **Alcance:** `ui/ai/ReceiptCapture.kt` (nuevo): `rememberReceiptPickers(onCaptureRequested, onCaptureResult, onPicked, onCameraUnavailable)` con `TakePicture` (URI de `ReceiptFiles`, guardado antes de lanzar) y `PickVisualMedia(ImageOnly)`; `isCameraAvailable(context)` sobre `MediaStore.ACTION_IMAGE_CAPTURE`; `ActivityNotFoundException` → cámara no disponible. `<queries>` con `android.media.action.IMAGE_CAPTURE` en el manifiesto.
  - **Validación:** instrumentado: el `Intent` de cada contrato (acción, `EXTRA_OUTPUT` con el URI del `FileProvider`, solo imágenes) y `isCameraAvailable` en el emulador. Manifiesto fusionado sin `CAMERA` ni permisos de almacenamiento.
  - **Hecho cuando:** los tests y la comprobación del manifiesto pasan.
  - **Evidencia:** —

- [ ] **T-10 · «Recibo», vista previa y aviso de privacidad**
  - **Cubre:** RF-01, RF-02, RF-04, RF-10 · CA-01, CA-02, CA-04, CA-10, CA-14 · **Depende de:** T-07, T-08
  - **Alcance:** `AiTextContent`: `OutlinedButton` «Recibo» (icono `ReceiptLong`) con `DropdownMenu` («Tomar foto» solo con `cameraAvailable`, «Elegir de la galería»); tarjeta de vista previa con miniatura reducida, «Sugerir desde el recibo» (desactivado con el motivo sin cuota), «Cambiar foto» y «Quitar»; indicador al preparar y al sugerir; aviso de privacidad de la imagen; acciones nuevas en `AiTextActions`. Cadenas nuevas.
  - **Validación:** tests de `AiTextContentTest`: menú con dos opciones y solo galería sin cámara; vista previa y sus acciones; botones desactivados al preparar y al sugerir y con la cuota agotada; aviso de privacidad; descripciones y áreas de 48 dp. Regresión: el resto de `AiTextContentTest` y «Dictar».
  - **Hecho cuando:** los tests pasan.
  - **Evidencia:** —

- [ ] **T-11 · Conectar en la pantalla**
  - **Cubre:** RF-01, RF-02 · CA-01, CA-13 · **Depende de:** T-09, T-10
  - **Alcance:** `AiTextScreen`: lanzadores de `ReceiptCapture` conectados al ViewModel; disponibilidad de la cámara recordada y recalculada en `ON_START`; el ViewModel recibe el preparador y `ReceiptFiles` del container.
  - **Validación:** `AiTextLifecycleTest` con un `ActivityResultRegistry` de prueba: foto de la galería llega a la vista previa; con la cámara «abierta», `scenario.recreate()` y resultado `true` después prepara el archivo guardado en `pendingCaptureUri`; cancelar no cambia nada. Después, `./gradlew :app:assembleDebug :app:testDebugUnitTest :app:lintDebug` y los instrumentados de `ui.ai` y `data.ai`.
  - **Hecho cuando:** todo pasa sin avisos nuevos de lint.
  - **Evidencia:** —

## Prueba en el emulador y cierre

- [ ] **T-12 · Prueba manual en el emulador**
  - **Cubre:** CA-01 a CA-14 · **Depende de:** T-11
  - **Alcance:** emulador con la app debug, backend local en `main` con `AI_RECEIPT_PROVIDER` real (anotar proveedor y modelo) y boletas en la galería: elegir y fotografiar (cámara virtual), cambiar y quitar, sugerir y confirmar (comprobar en Movimientos), descartar y cerrar, pendiente de recibo en la lista, cuota agotada, modo avión, imagen sin texto, cancelar cámara y selector, atrás con foto, cambiar el tema con la cámara abierta, `adb shell am kill` con la cámara abierta (Inicio y `cache/receipts` vacío), galería sin la foto tomada, fuente máxima. CA-09 con dos cuentas. Revisar si la lectura empeora por la reducción (riesgo del PLAN). TalkBack con voz y una boleta real con la cámara de un teléfono los prueba la persona.
  - **Validación:** tabla por criterio con resultado y captura, o «no verificado» con su motivo.
  - **Hecho cuando:** cada criterio está verificado o marcado como no verificado con su motivo.
  - **Evidencia:** —

- [ ] **T-13 · Regresión completa y documentación final**
  - **Cubre:** — · **Depende de:** T-12
  - **Alcance:** suite JVM e instrumentada completas y lint; `AGENTS.md` (registro por recibo en la arquitectura, `SuggestionInput`, `ReviewReference`, archivos temporales y `FileProvider`), `docs/ROADMAP.md` y `README.md`. `CLAUDE.md` no se toca.
  - **Validación:** `./gradlew :app:assembleDebug :app:testDebugUnitTest :app:lintDebug` y `./gradlew :app:connectedDebugAndroidTest`; revisar que cada CA apunte a su evidencia.
  - **Hecho cuando:** todo pasa (o los fallos previos ajenos quedan identificados) y los documentos coinciden con lo implementado.
  - **Evidencia:** —
