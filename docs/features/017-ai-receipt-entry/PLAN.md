# PLAN: Registro por recibo con IA

**SPEC de referencia:** `docs/features/017-ai-receipt-entry/SPEC.md`
**Versión de la spec revisada:** aprobada el 2026-12-11 (sin commit todavía; RF-01 a RF-10, CA-01 a CA-14)
**Estado:** Aprobado <!-- Borrador | En revisión | Aprobado -->
<!-- 2026-12-11: aprobado por la persona. -->

<!-- PARA LA PERSONA
Copia esta plantilla como PLAN.md junto a la SPEC.md aprobada.
Este documento define la solución técnica. Una vez revisado, el agente puede
derivar TASKS.md con tareas, dependencias y comprobaciones.
-->

<!-- PARA EL AGENTE
- Lee la SPEC.md aprobada, las instrucciones del proyecto y MOBILE_GUIDELINES.md.
  Si falta un documento necesario o la spec no está aprobada, indícalo antes de avanzar.
- Inspecciona el repositorio. Referencia rutas verificadas y distingue las nuevas propuestas.
- Propón una solución proporcional al alcance y coherente con el proyecto.
  Reutiliza lo existente y justifica nuevas dependencias o cambios de arquitectura.
- Distingue hechos, decisiones confirmadas y propuestas. Consulta las decisiones
  no resueltas; haz pocas preguntas por vez y actualiza el plan con las respuestas.
- Referencia los requisitos y criterios por su ID, sin copiar toda la spec.
- Si una decisión cambia el comportamiento o alcance, vuelve a la spec y solicita
  confirmación. No resuelvas una duda de producto mediante una suposición técnica.
- Conserva estos comentarios. No implementes durante la planificación.
- Solicita aprobación antes de marcar el plan como Aprobado. La autorización
  para implementar debe ser explícita; no se deduce del estado de los documentos.
-->

## Contexto técnico verificado

<!-- Qué existe hoy y cómo participa en la funcionalidad. -->

Rutas bajo `app/src/main/java/com/rocioplata/familyfinaiapp/` salvo que se indique.

| Componente o archivo existente | Ruta verificada | Responsabilidad y uso previsto |
| --- | --- | --- |
| `AiSuggestion` | `domain/ai/AiSuggestion.kt` | Sugerencia de la IA; hoy `rawText: String` es obligatorio. Pasa a llevar su origen (texto o recibo) |
| `AiSuggestionFailure` | `domain/ai/AiSuggestionFailure.kt` | Fallos tipados; se añaden los de imagen |
| `AiSuggestionsRepository` / `…Impl` | `domain/ai/AiSuggestionsRepository.kt`, `data/ai/AiSuggestionsRepositoryImpl.kt` | Cuota y pendientes en memoria, `suggest`, `confirm`, `discard`; sin conexión `Offline` sin llamar. Se añade la sugerencia desde un recibo con el mismo tratamiento (cuota, pendientes, época) |
| `AiSuggestionsRemoteDataSource` | `data/ai/AiSuggestionsRemoteDataSource.kt` | Llamadas de §3.7. Hoy **omite las pendientes de recibo** (`source == "TEXT"`) y exige `rawInput`. Se añade el `POST …/suggestions/receipt` multipart |
| `AiReview` | `domain/ai/AiReview.kt` | Reglas puras: confianza baja < 0,7, fecha futura → hoy, otra moneda, vencida. Sirven igual para los recibos |
| `AiTextViewModel`, `AiTextUiState` | `ui/ai/AiTextViewModel.kt`, `ui/ai/AiTextUiState.kt` | «Escribir con IA»: texto, cuota, una sugerencia a la vez, revisión encima (`reviewing`, origen `TEXT`/`LIST`), atrás con confirmación. Se amplía con el recibo |
| `AiTextScreen`, `AiTextContent` | `ui/ai/AiTextScreen.kt`, `ui/ai/AiTextContent.kt` | Entrada con estado (lanzadores, capacidades en `ON_START`) y contenido stateless (`TextScreen`, `TextField` con «Dictar», aviso de privacidad, «Sugerir», «Registrar a mano») |
| `VoiceDictation.kt` | `ui/ai/VoiceDictation.kt` | Patrón de la 016 a repetir: contrato de resultado, consulta de disponibilidad con `<queries>`, `rememberLauncherForActivityResult`, `ActivityNotFoundException` |
| `MovementPrefill`, `SuggestionReview` | `ui/movements/MovementPrefill.kt` | Valores iniciales de la revisión; `SuggestionReview.rawText` lo muestra `SuggestionHeader` |
| `SuggestionHeader` | `ui/movements/MovementFormContent.kt` | Badge, texto original y avisos de la revisión; mostrará la referencia del recibo |
| `AiTabContent` (`PendingRow`) | `ui/ai/AiTabContent.kt` | Fila de pendiente con `rawText`; mostrará «Recibo · <comercio>» |
| `FamilyFinApp` / `AppContainer` | `FamilyFinApp.kt`, `AppContainer.kt` | Arranque y DI manual; aquí se limpian los archivos temporales que quedaran |
| `AndroidManifest.xml` | `app/src/main/AndroidManifest.xml` | Solo `INTERNET` y `ACCESS_NETWORK_STATE`; `<queries>` de voz; actividad solo vertical |
| Dependencias | `gradle/libs.versions.toml` | `activity-compose` 1.8.0 (`TakePicture`, `PickVisualMedia`), `core-ktx` 1.10.1 (`FileProvider`), `ktor-client-core` 3.3.3 (multipart), `material-icons-extended` |
| Tests | `app/src/test/…/{data,domain,ui}/ai/`, `app/src/androidTest/…/ui/ai/` | `AiSuggestionsRemoteDataSourceTest`, `AiSuggestionsRepositoryImplTest`, `AiReviewTest`, `AiTextViewModelTest`, `AiTabViewModelTest`; `AiTextContentTest`, `AiTabContentTest`, `AiTextLifecycleTest`, `RecognizeSpeechTest` |

**Convenciones y patrón de referencia:** las de la 015 y la 016: contenido stateless con
acciones en `AiTextActions`, avisos de una sola vez en `AiTextNotice` con su texto en
`AiTexts`, reglas puras en `domain/ai`, capacidades del dispositivo consultadas en la
entrada con estado (no en el ViewModel), una sola operación a la vez fijando el indicador
antes de lanzar la corrutina, `toString` sin datos de la persona. Lo que toca `Intent`,
`Bitmap` o archivos se prueba en `androidTest`; la lógica, con tests JVM.

## Solución propuesta

<!-- Explica el enfoque y sus motivos. Describe las responsabilidades y el
recorrido de datos y eventos hasta la interfaz. Usa un diagrama si aporta claridad. -->

```
«Recibo» ─┬─ «Tomar foto» ──► TakePicture(uri de FileProvider en cache/receipts) ─┐
          └─ «Elegir de la galería» ──► PickVisualMedia(ImageOnly) ───────────────┤ Uri
                                                                                   ▼
                         AiTextViewModel.onReceiptPicked(uri) ──► ReceiptImagePreparer
                                 (Dispatchers.Default: decodifica, reduce, JPEG sin metadatos;
                                  borra el archivo de la cámara)
                                                                                   │ ReceiptImage (bytes)
                                                                                   ▼
                         AiTextUiState.receipt (vista previa) ── «Sugerir desde el recibo»
                                                                                   │
                                     AiSuggestionsRepository.suggestFromReceipt ──► POST …/suggestions/receipt
                                                                                   │ AiSuggestion(origin = Receipt)
                                                                                   ▼
                         reviewing (origen TEXT) ──► MovementFormScreen con prefill y miniatura
```

- **Obtener la imagen (RF-01, CA-01).** Dos contratos de `activity-compose`, sin
  permisos: `ActivityResultContracts.TakePicture` y `PickVisualMedia` (selector de
  fotos del sistema, disponible en API 34 sin permiso). La cámara escribe en un archivo
  nuevo de `cacheDir/receipts/` expuesto con un `FileProvider` propio (no exportado,
  `grantUriPermissions`). La app **no declara** el permiso `CAMERA`: con él declarado,
  `ACTION_IMAGE_CAPTURE` exigiría concederlo. «Tomar foto» solo se ofrece si alguna
  actividad atiende `MediaStore.ACTION_IMAGE_CAPTURE` (consulta en `<queries>`,
  recalculada en `ON_START`, como «Dictar»); `ActivityNotFoundException` al lanzar se
  trata como «no disponible». Cancelar cualquiera de los dos no cambia nada (CA-12).
  Todo vive en un `ReceiptCapture.kt` nuevo en `ui/ai`, con
  `rememberReceiptPickers(onPicked, onCameraUnavailable)`.
- **URI pendiente de la cámara.** El resultado de `TakePicture` es solo un `Boolean`:
  el URI de destino se guarda en el estado del ViewModel antes de lanzar
  (`pendingCaptureUri`), que sobrevive a recrear la actividad (CA-13). Al volver con
  `true` se prepara ese archivo; con `false`, se borra.
- **Preparar la imagen (RF-03, CA-03).** `ReceiptImagePreparer` (interfaz en
  `domain/ai`, implementación Android en `data/ai`) recibe el `Uri` y devuelve
  `ReceiptImage(bytes: ByteArray)` o un fallo: decodifica con `ImageDecoder` (aplica la
  orientación EXIF) reduciendo el lado mayor a **2048 px** sin ampliar, y vuelve a
  codificar como **JPEG de calidad 85**. Recodificar desde el `Bitmap` descarta todos
  los metadatos (ubicación, dispositivo); el original de la galería nunca se escribe.
  Si el resultado pasara de 9 MB (margen sobre los 10 MB del backend) se repite con
  1600 px y calidad 75; si sigue pasando o no se puede decodificar, fallo
  `UnreadableImage` sin envío. Corre en `Dispatchers.Default` y es cancelable. Tras
  preparar una foto de la cámara se borra su archivo: desde ahí solo hay bytes en
  memoria (una foto preparada pesa del orden de cientos de KB).
- **Enviar (RF-02, RF-04).** `AiSuggestionsRepository.suggestFromReceipt(familyId,
  image)` sigue el camino de `suggest`: sin conexión `Offline` sin llamar; con éxito
  añade la sugerencia a pendientes y actualiza la cuota; `UsageLimit` deja la cuota en
  0. La fuente remota envía `multipart/form-data` con un único campo `file`, nombre
  `receipt.jpg` y `Content-Type: image/jpeg` (`MultiPartFormDataContent` de
  ktor-client-core), con un tiempo máximo de **60 s** (el backend espera al proveedor
  de recibos hasta 30 s y la subida añade tiempo).
- **Origen de la sugerencia (RF-05, RF-08).** `AiSuggestion.rawText` se sustituye por
  `input: SuggestionInput`, sellado: `Text(rawText)` o `Receipt(merchantName)`. La
  fuente remota acepta `source` `TEXT` (con `rawInput`) y `RECEIPT` (con
  `merchantName`, o `title`, o «Comercio desconocido» si faltan los dos); otro `source`
  se omite en la lista y es `InvalidData` en una respuesta directa, como hasta ahora.
- **Estado de la pantalla (RF-02, RF-07).** `AiTextUiState` gana `receipt:
  ReceiptDraft?` (bytes preparados e identificador para la clave de la miniatura),
  `isPreparingReceipt` y `pendingCaptureUri`. `isSuggesting` cubre las dos sugerencias
  (una sola operación a la vez) y se añade `canSuggestReceipt = receipt != null &&
  !isSuggesting && !usage.isExhausted`. «Recibo» y «Dictar» se desactivan mientras se
  prepara o se sugiere. `suggestReceipt()` abre la revisión con origen `TEXT`, así que
  descartar o cerrar vuelve a la pantalla con la foto en vista previa (RF-07) y
  confirmar termina la ruta con `AiTextExit.Saved` como en la 015. `requestClose` pide
  confirmar si hay texto **o** foto. «Cambiar foto» vuelve a abrir el menú; «Quitar»
  vacía `receipt`.
- **Revisión (RF-05, RF-06).** `SuggestionReview.rawText` pasa a `reference:
  ReviewReference` (`Text(rawText)` o `Receipt(merchantName, image: ReceiptImage?)`).
  Con el recibo recién enviado, `AiTextViewModel` pasa la imagen en memoria; abierta
  desde la lista, `image` es nula (la imagen no existe en el backend). `SuggestionHeader`
  muestra, en lugar del texto original, el comercio y, si hay imagen, una miniatura que
  al tocarla abre un diálogo a pantalla completa. Concepto, tipo gasto, categoría,
  etiqueta, fecha, confianza y otra moneda ya los resuelven `MovementPrefill` y
  `AiReview` sin cambios.
- **Pendientes (RF-08).** `PendingRow` muestra `Recibo · <comercio>` (cadena con
  formato) para `SuggestionInput.Receipt` y el texto para `Text`; la descripción de
  «Descartar» usa lo mismo.
- **Privacidad y limpieza (RF-10).** Bajo «Recibo» se muestra el aviso de que la imagen
  se envía a un servicio externo. Los archivos de `cacheDir/receipts/` se borran al
  preparar la foto, al cancelar la cámara, en `AiTextViewModel.onCleared` (por si quedó
  un `pendingCaptureUri`) y al arrancar la app (`AppContainer`, en una corrutina de
  E/S), lo que cubre el proceso terminado con la cámara abierta. `cacheDir` no entra en
  las copias de seguridad. Ningún `toString` incluye bytes, URI ni comercio.
- **Interfaz.** Debajo del campo, junto a «Registrar a mano», un `OutlinedButton`
  «Recibo» (icono `ReceiptLong`) abre un `DropdownMenu` con «Tomar foto» (si hay
  cámara) y «Elegir de la galería». Con foto, una tarjeta de vista previa con la
  miniatura («Foto del recibo»), «Sugerir desde el recibo» (botón principal mientras
  haya foto), «Cambiar foto» y «Quitar». La miniatura se decodifica a tamaño reducido
  con `remember(id)` en el contenido, no a tamaño completo. Los resultados y errores
  usan el snackbar de avisos existente.

## Módulos y componentes afectados

<!-- Si el proyecto está modularizado, identifica los módulos afectados, sus
responsabilidades y la dirección de sus dependencias. Respeta los límites
existentes y justifica cualquier módulo o dependencia nueva. Si no está
modularizado, describe las carpetas o componentes afectados sin introducir
modularización fuera del alcance; marca la tabla de módulos como No aplica. -->

| Módulo | Existe / nuevo | Responsabilidad y cambios | Dependencias afectadas |
| --- | --- | --- | --- |
| No aplica | — | El proyecto tiene un solo módulo (`app/`) | — |

<!-- Distingue lo que se reutiliza, modifica o crea. Las rutas nuevas son propuestas.
Señala impacto sobre modelos, contratos o componentes compartidos. -->

| Componente o ruta | Acción | Cambio y responsabilidad | Requisito relacionado |
| --- | --- | --- | --- |
| `domain/ai/AiSuggestion.kt` | Modificar | `input: SuggestionInput` (`Text`/`Receipt`) en lugar de `rawText` | RF-05, RF-08 |
| `domain/ai/ReceiptImage.kt` | Crear | `ReceiptImage` (bytes, `toString` sin contenido) e interfaz `ReceiptImagePreparer` | RF-03 |
| `domain/ai/AiSuggestionFailure.kt` | Modificar | `UnreadableReceipt` (400 del backend), `UnsupportedImage` (400 `UNSUPPORTED_IMAGE_TYPE` o 413) y `UnreadableImage` (no se pudo preparar en el dispositivo) | RF-03, CA-11 |
| `domain/ai/AiSuggestionsRepository.kt`, `data/ai/AiSuggestionsRepositoryImpl.kt` | Modificar | `suggestFromReceipt` | RF-02, RF-04 |
| `data/ai/AiSuggestionsRemoteDataSource.kt` | Modificar | `POST …/suggestions/receipt` multipart (60 s), lectura de `RECEIPT` en pendientes y respuestas, errores nuevos | RF-02, RF-08 |
| `data/ai/AndroidReceiptImagePreparer.kt` | Crear | Decodificar, reducir, orientar y recodificar sin metadatos | RF-03 |
| `data/ai/ReceiptFiles.kt` | Crear | Carpeta `cacheDir/receipts`, archivo nuevo para la cámara, URI del `FileProvider` y limpieza | RF-10 |
| `AppContainer.kt` | Modificar | Crear el preparador y limpiar `receipts/` al arrancar | RF-03, RF-10 |
| `ui/ai/ReceiptCapture.kt` | Crear | Lanzadores de cámara y galería, disponibilidad de cámara, `ActivityNotFoundException` | RF-01 |
| `ui/ai/AiTextUiState.kt`, `ui/ai/AiTextViewModel.kt` | Modificar | `receipt`, `isPreparingReceipt`, `pendingCaptureUri`, `canSuggestReceipt`; `onReceiptPicked`, `onCaptureResult`, `removeReceipt`, `suggestReceipt`; avisos; `requestClose` con foto; limpieza en `onCleared` | RF-02, RF-04, RF-07 |
| `ui/ai/AiTextScreen.kt`, `ui/ai/AiTextContent.kt`, `ui/ai/AiTexts.kt` | Modificar | Acción «Recibo», menú, vista previa, aviso de privacidad, textos de los fallos nuevos | RF-01, RF-02, RF-10 |
| `ui/movements/MovementPrefill.kt`, `ui/movements/MovementFormContent.kt` | Modificar | `ReviewReference`; `SuggestionHeader` con comercio, miniatura y vista ampliada | RF-05 |
| `ui/ai/AiTabContent.kt` | Modificar | Fila «Recibo · <comercio>» | RF-08 |
| `res/values/strings.xml` | Modificar | Textos de «Recibo», menú, vista previa, avisos, privacidad, «Recibo · %s», descripción «Foto del recibo» | RF-01 a RF-10 |
| `AndroidManifest.xml`, `res/xml/receipt_file_paths.xml` | Modificar / crear | `<queries>` con `android.media.action.IMAGE_CAPTURE`; `<provider>` `FileProvider` con autoridad `${applicationId}.receipts` limitado a `cache/receipts/` | RF-01, RF-10 |
| `AGENTS.md`, `docs/ROADMAP.md`, `README.md` | Modificar | Arquitectura (registro por recibo) y estado al cerrar | — |

## Datos y contratos

<!-- Completa solo lo aplicable. Si un punto no aplica, indica el motivo. -->

- **Modelos y contratos de entrada y salida:** `POST /families/:familyId/suggestions/receipt`
  (contrato §3.7, `docs/backend/openapi.yaml`): `multipart/form-data`, campo `file`
  (JPEG, PNG o WebP, ≤ 10 MB, uno). La app siempre envía JPEG. Respuesta `201` con
  `Suggestion` (`source: "RECEIPT"`, `type: "EXPENSE"`, `merchantName`, `title`, sin
  `rawInput`). Errores: `400 HTTP.INVALID_REQUEST_BODY` (→ `InvalidData`),
  `400 AI_ASSISTANCE.UNSUPPORTED_IMAGE_TYPE` (→ `UnsupportedImage`; también un `413` por
  tamaño), `400 AI_ASSISTANCE.UNREADABLE_RECEIPT` (→ `UnreadableReceipt`), `429` y `503`
  como en texto. `confirm`, `DELETE` y `GET …/suggestions` no cambian.
- **Identificadores, relaciones y restricciones:** la sugerencia de recibo comparte
  id, cuota y vencimiento con las de texto. `receiptImageRef` no se lee (BG-05).
- **Origen de los datos mostrados y transformaciones:** el comercio sale de
  `merchantName`; el concepto propuesto, de `title` (igual al comercio). La miniatura,
  de los bytes preparados en memoria.
- **Persistencia, consultas y actualizaciones:** nada se guarda en DataStore. Solo el
  archivo temporal de la cámara en `cacheDir/receipts/`, borrado como se describe.
- **Convivencia entre datos locales y remotos:** no aplica; la sugerencia vive en el
  backend y en memoria como en la 015.
- **Compatibilidad y migraciones de datos existentes:** no hay datos guardados que
  migrar (las pendientes no se guardan en disco). Cambiar `rawText` por `input` afecta
  solo al código y a los tests de la 015.

## Estado, operaciones y errores

<!-- Cómo se implementan los comportamientos aprobados en la spec.
Referencia RF/CA y aplica las consideraciones relevantes de MOBILE_GUIDELINES.md. -->

- **Gestión del estado de interfaz y navegación:** todo en `AiTextUiState`; la
  disponibilidad de la cámara, en `AiTextScreen` como la del dictado. No hay rutas
  nuevas: la revisión sigue siendo el estado `reviewing` encima del texto.
- **Conservación y restauración del estado:** el ViewModel sobrevive a recrear la
  actividad con el texto, `receipt`, `pendingCaptureUri` y la revisión;
  `rememberLauncherForActivityResult` entrega el resultado tras recrear (CA-13). Tras
  terminarse el proceso la ruta no existe (se vuelve a Inicio, como acepta la SPEC) y la
  limpieza del arranque borra el archivo que quedara.
- **Ejecución, concurrencia y cancelación de operaciones:** preparar y sugerir son
  corrutinas de `viewModelScope`; `isPreparingReceipt` e `isSuggesting` se fijan con
  `compareAndSet` antes de lanzarlas. Elegir otra foto mientras se prepara cancela la
  preparación anterior. La cancelación se relanza tras soltar los indicadores (patrón
  `guarded`).
- **Errores, reintentos y prevención de duplicados:** cada fallo deja la foto en vista
  previa y avisa (CA-11): `Offline`, `Network` y `ProviderUnavailable` con
  «Reintentar» (vuelve a enviar la misma foto); `UnreadableReceipt` con el consejo de
  luz y encuadre; `UnsupportedImage` y `UnreadableImage` con «Prueba con otra foto»;
  `UsageLimit` con la hora de renovación. Un corte tras enviar es incierto: si el
  backend sí la creó, aparecerá en pendientes al refrescar la pestaña «IA» (SPEC). Un
  toque repetido en «Sugerir desde el recibo» no envía dos veces por `isSuggesting`.
- **Otras consideraciones mobile aplicables y su solución:** rendimiento (preparar en
  `Dispatchers.Default`, miniatura reducida, envío de cientos de KB en vez de varios
  MB); accesibilidad (descripciones «Recibo», «Tomar foto», «Elegir de la galería»,
  «Foto del recibo», «Cambiar foto», «Quitar», 48 dp, avisos en el snackbar); fuente
  máxima (la vista previa va en la columna desplazable de la pantalla); privacidad (sin
  metadatos, nombre genérico, sin archivos persistentes, sin logs).

## Dependencias y configuración

<!-- Librerías, servicios, permisos o configuración afectados. Verifica compatibilidad
con el proyecto y justifica las incorporaciones. No agregues dependencias por defecto. -->

- Sin dependencias nuevas: `ActivityResultContracts` (activity-compose 1.8.0),
  `FileProvider` (core-ktx 1.10.1), `ImageDecoder` y `Bitmap.compress` (framework,
  API 28+), multipart de ktor-client-core 3.3.3. Para comprobar en los tests que no
  quedan metadatos se usa `android.media.ExifInterface` del framework.
- Sin permisos nuevos (restricción de la SPEC); en particular, no se declara `CAMERA`.
- Manifiesto: `<queries>` para la cámara y el `<provider>` con su `res/xml`.
- Backend local: `AI_RECEIPT_PROVIDER` ya configurado por la persona (2026-12-11).

## Estrategia de validación

<!-- Una fila por criterio de la spec. Selecciona el método capaz de demostrarlo:
test unitario, integración, UI o prueba manual. No todos requieren todos los métodos.
Identifica tests existentes y separa los nuevos propuestos. Incluye regresiones relevantes.
Una captura aislada no demuestra persistencia ni ausencia de peticiones de red. -->

| Criterio | Método y test existente o propuesto | Entorno y datos necesarios | Evidencia prevista |
| --- | --- | --- | --- |
| CA-01 | UI: `AiTextContentTest` (menú con dos opciones y solo galería sin cámara). Manual: tocar cada opción | Emulador con cámara virtual y fotos en la galería | Tests en verde; capturas sin diálogo de permisos y manifiesto sin `CAMERA` |
| CA-02 | JVM: `AiTextViewModelTest` (elegir foto no llama al repositorio, texto conservado, quitar). UI: vista previa, «Cambiar foto», «Quitar» | Repositorio falso | Tests en verde |
| CA-03 | Instrumentado nuevo: `AndroidReceiptImagePreparerTest` con una JPEG de prueba grande, girada (EXIF) y con GPS: tamaño < 10 MB, lado mayor ≤ 2048, orientación aplicada, sin GPS. JVM: `AiSuggestionsRemoteDataSourceTest` (campo `file`, `receipt.jpg`, `image/jpeg`). Manual contra el backend local | Emulador; imagen generada en el test | Tests en verde; nota de la prueba manual |
| CA-04 | JVM: `canSuggestReceipt` con la cuota agotada. UI: botón desactivado con el motivo | — | Tests en verde |
| CA-05 | JVM: `AiTextViewModelTest` (`suggestReceipt` abre la revisión con `ReviewReference.Receipt` e imagen); `MovementPrefill` con concepto = comercio. UI: `SuggestionHeader` con comercio y miniatura. Manual con IA real | Backend local con `AI_RECEIPT_PROVIDER` real y una boleta | Tests en verde; captura |
| CA-06 | Manual: corregir y confirmar; comprobar en Movimientos. Regresión: tests de `confirm` de la 015 | Backend local | Captura y nota |
| CA-07 | JVM: descartar y cerrar con origen `TEXT` conservan `receipt` | — | Tests en verde |
| CA-08 | JVM: `AiSuggestionsRemoteDataSourceTest` (pendientes con `RECEIPT` y `TEXT`; `RECEIPT` sin `merchantName`). UI: `AiTabContentTest` («Recibo · comercio»). JVM: abrir desde la lista da `image` nula | — | Tests en verde |
| CA-09 | Manual con dos cuentas en la misma familia | Backend local, cuentas `DEV_TEST*`/`DEV_TEST2*` | Nota en `TASKS.md` |
| CA-10 | UI: aviso de privacidad. Instrumentado: `ReceiptFilesTest` (archivo creado y borrado; limpieza del arranque). Manual: galería sin la foto tras usar la cámara | Emulador | Tests en verde; nota manual |
| CA-11 | JVM: fuente remota (400 `UNREADABLE_RECEIPT`, 400 `UNSUPPORTED_IMAGE_TYPE`, 413, 429, 503, red) y ViewModel (cada fallo conserva la foto y avisa; `Offline` sin llamar). Manual: modo avión e imagen sin texto | Emulador y backend local | Tests en verde; capturas |
| CA-12 | JVM: resultado de cámara `false` y galería sin selección no cambian nada; `requestClose` con foto pide confirmar | — | Tests en verde |
| CA-13 | Instrumentado: `AiTextLifecycleTest` con un `ActivityResultRegistry` de prueba que entrega la foto tras `scenario.recreate()`. Manual: cambiar el tema con la cámara abierta; terminar el proceso con la cámara abierta (`adb shell am kill`) y comprobar Inicio y `cache/receipts` vacío | Emulador | Test en verde; nota manual |
| CA-14 | UI: descripciones y áreas táctiles. Manual: TalkBack con voz y fuente máxima | Emulador o dispositivo | Tests en verde; nota de la persona sobre TalkBack |

**Comprobaciones de regresión:** los tests de `ui/ai`, `data/ai` y `domain/ai` de la 015
y la 016 (adaptados a `SuggestionInput`/`ReviewReference` sin cambiar su
comportamiento), `MovementFormViewModelTest` y los de UI del formulario.

**Comandos verificados para compilar y ejecutar tests:**
`./gradlew :app:assembleDebug`, `./gradlew :app:testDebugUnitTest`,
`./gradlew :app:lintDebug` y
`./gradlew :app:connectedDebugAndroidTest -Pandroid.testInstrumentationRunnerArguments.package=com.rocioplata.familyfinaiapp.ui.ai`
(más el paquete `data.ai` para los instrumentados nuevos).

**Pruebas en dispositivo, emulador o simulador:** emulador con cámara virtual (escena
del emulador o una imagen de boleta cargada en la galería con `adb push`) contra el
backend local con `AI_RECEIPT_PROVIDER` real; una boleta real fotografiada con un
dispositivo la prueba la persona, igual que TalkBack con voz.

**Limitaciones del entorno:** la cámara virtual del emulador no fotografía una boleta
real: la lectura con IA se probará con imágenes de boletas puestas en la galería, y la
foto real con la cámara queda para la persona en un dispositivo. Que el sistema termine
la app mientras la cámara está abierta se simula con `am kill`, no con presión de
memoria real.

<!-- Esta sección planifica la validación. Durante la implementación, registra
en TASKS.md o en el informe de validación acordado los resultados y evidencias
reales. Distingue pruebas ejecutadas, fallidas, no ejecutadas y bloqueadas.
Compilar o tener tests en verde no sustituye revisar los criterios de la spec. -->

## Orden de implementación

<!-- Etapas y dependencias principales. El desglose ejecutable se escribe en TASKS.md.
Incluye puntos de comprobación para avanzar con cambios pequeños. -->

1. **Dominio y datos:** `SuggestionInput` (adaptando la 015 sin cambiar su
   comportamiento), fallos nuevos, `ReceiptImage`, fuente remota multipart y lectura de
   `RECEIPT`, `suggestFromReceipt` en el repositorio. Comprobación: `testDebugUnitTest`.
2. **Imagen en el dispositivo:** `AndroidReceiptImagePreparer`, `ReceiptFiles`,
   `FileProvider`, limpieza al arrancar, con sus tests instrumentados. Comprobación:
   `assembleDebug` y los instrumentados de `data.ai`.
3. **ViewModel y revisión:** estado del recibo, preparar y sugerir, avisos,
   `ReviewReference`, `SuggestionHeader` y la fila de pendientes, con tests JVM y de UI.
4. **Pantalla y sistema:** lanzadores de cámara y galería, menú «Recibo», vista previa,
   aviso de privacidad, cadenas y `<queries>`. Comprobación: `lintDebug` y los tests de
   `ui.ai`.
5. **Prueba en el emulador y cierre:** CA-01 a CA-14 contra el backend local con IA
   real donde se pueda, evidencia en `TASKS.md`, AGENTS.md, ROADMAP y README.

## Riesgos y decisiones pendientes

<!-- Riesgos concretos de esta solución y cómo se resolverán, sin listas genéricas.
Escribe Ninguna en las decisiones pendientes cuando estén resueltas. -->

- **Riesgos y medidas acordadas:**
  - Algunas apps de cámara ignoran `EXTRA_OUTPUT` o devuelven `RESULT_OK` sin escribir
    el archivo: se trata como `UnreadableImage` (aviso y sin envío) y se borra el
    archivo vacío.
  - Mientras la cámara está abierta, el sistema puede terminar la app en dispositivos
    con poca memoria: se vuelve a Inicio y se pierde la foto (aceptado en la SPEC); la
    limpieza del arranque evita archivos huérfanos.
  - 2048 px y calidad 85 son una propuesta para equilibrar legibilidad y peso; si en la
    prueba con boletas reales la IA lee peor que con el original, se ajustan aquí antes
    de cerrar (sin cambiar la SPEC).
  - El modelo de visión por defecto de Groq está en *preview* y producción aún no fija
    `AI_RECEIPT_PROVIDER`: la prueba de extremo a extremo vale para el proveedor
    configurado en local y se registra cuál fue.
  - Cambiar `rawText` por `input` toca código y tests de la 015: se hace en el primer
    paso, con la suite de la 015 en verde antes de seguir.
- **Decisiones pendientes:** Ninguna.

<!-- ANTES DE SOLICITAR APROBACIÓN
Comprueba que el plan cubre los requisitos, respeta las exclusiones, reutiliza
componentes verificados y permite demostrar todos los criterios de aceptación.
Resuelve dudas y marcadores pendientes. Si la spec cambió, revisa su impacto.
Tras aprobar el plan, deriva TASKS.md con IDs, dependencias, referencias a RF/CA
y comprobaciones. No marques una tarea terminada sin realizar su validación;
si está bloqueada, registra el motivo.
-->
