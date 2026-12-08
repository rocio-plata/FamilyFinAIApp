# TASKS: Dictado por voz en «Escribir con IA»

**SPEC:** `docs/features/016-ai-voice-dictation/SPEC.md` (Aprobada)
**PLAN:** `docs/features/016-ai-voice-dictation/PLAN.md` (Aprobado)

<!-- Tareas de máx. 20-30 min, en orden de dependencia. Marcar [x] solo tras
ejecutar la validación y registrar en "Evidencia" el resultado real. Si una
tarea queda bloqueada, anotar el motivo en "Evidencia". -->

Rutas relativas a `app/src/main/java/com/rocioplata/familyfinaiapp/` salvo
indicación. Los tests JVM van en `app/src/test/…` y los de UI en
`app/src/androidTest/…`, en el mismo paquete que lo que prueban. «Tests de X»
significa `./gradlew :app:testDebugUnitTest --tests "*X"`; los de UI, con
`:app:connectedDebugAndroidTest` filtrado por clase.

**Dependencias externas:** ninguna con el backend (lo dictado se envía como el texto
de la 015). Para las pruebas manuales, un emulador con Google Play y el micrófono del
host activado.

**Estado (2026-12-08):** T-01 a T-08 hechas. Sin verificar: el dictado con voz real (el micrófono del host no funcionó en el emulador), el reconocimiento en español y TalkBack con voz; los prueba la persona en un dispositivo.

**Autorización:** este documento no autoriza a implementar. Cada tarea empieza cuando
la persona lo pide.

## Lógica y estado

- [x] **T-01 · Unir lo dictado al texto**
  - **Cubre:** RF-03, RF-04 · CA-03, CA-05 · **Depende de:** —
  - **Alcance:** `domain/ai/AiReview.kt`: `appendDictation(actual, dictado)`: campo vacío o terminado en espacio o salto de línea → se concatena; si no, con un espacio; lo dictado se recorta y nunca se corta por el tope de 500.
  - **Validación:** tests de `AiReviewTest`: campo vacío, con texto, terminado en espacio y en salto de línea, dictado con espacios alrededor y resultado de más de 500 caracteres.
  - **Hecho cuando:** los tests pasan.
  - **Evidencia:** 2026-12-08. `AiReview.appendDictation` en `domain/ai/AiReview.kt`. `AiReviewTest`: 14 tests, 0 fallos (5 nuevos: campo vacío, separador con espacio, campo terminado en espacio y en salto de línea, dictado con espacios alrededor o en blanco, y un resultado de 504 caracteres que se añade entero y deja de ser válido). `./gradlew :app:assembleDebug :app:testDebugUnitTest :app:lintDebug` correcto: 2019 tests JVM, 0 fallos, 0 errores, 0 omitidos; lint con 24 avisos, todos anteriores (versiones de dependencias y AGP, `OldTargetApi`, `RedundantLabel`, `LockedOrientationActivity`, `DiscouragedApi`, `Typos` «momento» y `PluralsCandidate` de «meses»), ninguno en los archivos de la 016.

- [x] **T-02 · Resultado del reconocedor**
  - **Cubre:** RF-03, RF-07 · CA-07 · **Depende de:** —
  - **Alcance:** `ui/ai/VoiceDictation.kt` (nuevo): `DictationResult` (`Recognized(text)`, `Cancelled`, `NotRecognized`) y la función pura `dictationResultOf(resultCode, results)` según el PLAN (primera alternativa recortada; vacía o códigos de error de `RecognizerIntent` → `NotRecognized`; `RESULT_CANCELED` → `Cancelled`). Sin `Intent` en esta tarea.
  - **Validación:** tests de `VoiceDictationTest`: `RESULT_OK` con una y varias alternativas, con lista vacía o nula y con texto en blanco; `RESULT_CANCELED`; cada código de error.
  - **Hecho cuando:** los tests pasan.
  - **Evidencia:** 2026-12-08. `ui/ai/VoiceDictation.kt` con `DictationResult` (`Recognized` no muestra el texto en `toString`) y `dictationResultOf`. `VoiceDictationTest`: 6 tests, 0 fallos (una y varias alternativas, lista nula o vacía, primera en blanco, cancelado con y sin texto, los cinco códigos de error de `RecognizerIntent` y un código desconocido). `./gradlew :app:assembleDebug :app:testDebugUnitTest :app:lintDebug` correcto: 2019 tests JVM, 0 fallos, 0 errores, 0 omitidos; lint con 24 avisos, todos anteriores (versiones de dependencias y AGP, `OldTargetApi`, `RedundantLabel`, `LockedOrientationActivity`, `DiscouragedApi`, `Typos` «momento» y `PluralsCandidate` de «meses»), ninguno en los archivos de la 016.

- [x] **T-03 · Dictado en el ViewModel**
  - **Cubre:** RF-03, RF-04, RF-06, RF-07 · CA-03 a CA-07 · **Depende de:** T-01, T-02
  - **Alcance:** `AiTextUiState.canDictate` (falso solo mientras `isSuggesting`), avisos `AiTextNotice.DictationAdded` y `DictationFailed` con sus textos en `AiTexts.kt` y `strings.xml`, y `AiTextViewModel.onDictationResult` (añade y avisa; `Cancelled` no hace nada; se ignora durante una sugerencia o con una revisión abierta).
  - **Validación:** tests de `AiTextViewModelTest`: dictar con campo vacío y con texto; no llama a `suggest` del repositorio ni cambia la cuota; texto de más de 500 añadido entero con `canSuggest` falso y verdadero tras recortar; `canDictate` durante la sugerencia y con la cuota agotada; aviso solo en `NotRecognized`; resultado ignorado durante una sugerencia. Regresión: el resto de `AiTextViewModelTest` sin cambios.
  - **Hecho cuando:** los tests pasan.
  - **Evidencia:** 2026-12-08. `AiTextUiState.canDictate`, avisos `DictationAdded` («Se añadió lo dictado.») y `DictationFailed` («No se entendió. Intenta de nuevo o escríbelo.») en `AiTexts.kt` y `strings.xml`, y `AiTextViewModel.onDictationResult`. `AiTextViewModelTest`: 33 tests, 0 fallos (8 nuevos: campo vacío, texto escrito, sin sugerencia ni cambio de cuota, más de 500 añadido entero y «Sugerir» de nuevo activo al recortar, no reconocido con aviso y cancelado sin aviso, dictar con la cuota agotada, ignorado durante una sugerencia e ignorado con una revisión abierta); los 25 anteriores sin cambios. `./gradlew :app:assembleDebug :app:testDebugUnitTest :app:lintDebug` correcto: 2019 tests JVM, 0 fallos, 0 errores, 0 omitidos; lint con 24 avisos, todos anteriores (versiones de dependencias y AGP, `OldTargetApi`, `RedundantLabel`, `LockedOrientationActivity`, `DiscouragedApi`, `Typos` «momento» y `PluralsCandidate` de «meses»), ninguno en los archivos de la 016.

## Pantalla y sistema

- [x] **T-04 · Contrato del diálogo de voz y disponibilidad**
  - **Cubre:** RF-01, RF-02, RF-05 · CA-01, CA-02, CA-07 · **Depende de:** T-02
  - **Alcance:** en `ui/ai/VoiceDictation.kt`, el contrato `RecognizeSpeech` (`ACTION_RECOGNIZE_SPEECH`, modelo libre, `EXTRA_PREFER_OFFLINE`, `EXTRA_MAX_RESULTS = 1`, indicación, sin `EXTRA_LANGUAGE`; `parseResult` delega en `dictationResultOf`) y la consulta de disponibilidad; `<queries>` con `android.speech.action.RECOGNIZE_SPEECH` en `AndroidManifest.xml`.
  - **Validación:** test instrumentado `RecognizeSpeechTest`: los extras del `Intent` creado y `parseResult` con `Intent` reales (con resultados, sin extra, cancelado). `assembleDebug` y el manifiesto fusionado sin `RECORD_AUDIO`.
  - **Hecho cuando:** los tests y la comprobación del manifiesto pasan.
  - **Evidencia:** 2026-12-08. En `ui/ai/VoiceDictation.kt`: contrato `RecognizeSpeech` y `isSpeechRecognitionAvailable`; `<queries>` en `AndroidManifest.xml`; cadena de la indicación del diálogo («Di el gasto o el ingreso»). `RecognizeSpeechTest` (nuevo, instrumentado): 4 tests, 0 fallos (extras del `Intent`, sin `EXTRA_LANGUAGE`, primera alternativa, sin extra o sin `Intent`, cancelado). Manifiesto fusionado (`merged_manifests/debug/…/AndroidManifest.xml`): solo `INTERNET`, `ACCESS_NETWORK_STATE` y el permiso interno de receptores de AndroidX; sin `RECORD_AUDIO`; incluye la consulta `RECOGNIZE_SPEECH`. En el emulador hay una actividad que la atiende (`cmd package query-activities` → `com.google.android.tts`). Al cerrar la sección: `./gradlew :app:assembleDebug :app:testDebugUnitTest :app:lintDebug` correcto (2019 tests JVM, 0 fallos; lint con los mismos 24 avisos anteriores, ninguno en archivos de la 016) y `./gradlew :app:connectedDebugAndroidTest -Pandroid.testInstrumentationRunnerArguments.package=com.rocioplata.familyfinaiapp.ui.ai` en `Pixel_9` (API 37) dos veces seguidas: 27 tests, 0 fallos (`AiTextContentTest` 13, `AiTabContentTest` 7, `RecognizeSpeechTest` 4, `AiTextLifecycleTest` 3).

- [x] **T-05 · Botón «Dictar» y aviso de privacidad**
  - **Cubre:** RF-01, RF-02, RF-06, RF-08 · CA-01, CA-02, CA-06, CA-08, CA-10 · **Depende de:** T-03
  - **Alcance:** `AiTextContent`: parámetro `dictationAvailable`, acción `onDictate` en `AiTextActions`, `IconButton` con `Icons.Filled.Mic` como `trailingIcon` del campo (descripción «Dictar», 48 dp, `enabled = canDictate`, solo con dictado disponible) y aviso `ai_text_privacy_with_voice` cuando lo hay; cadenas nuevas.
  - **Validación:** tests de `AiTextContentTest`: botón visible y que llama a `onDictate`; sin dictado, sin botón y con el aviso de la 015; desactivado durante la sugerencia; descripción y área táctil. Regresión: el resto de `AiTextContentTest`.
  - **Hecho cuando:** los tests pasan.
  - **Evidencia:** 2026-12-08. `AiTextContent`: parámetro `dictationAvailable`, `AiTextActions.onDictate`, `IconButton` con `Icons.Filled.Mic` como `trailingIcon` (descripción «Dictar», `enabled = canDictate`, `sizeIn` de 48 dp porque el `IconButton` de Material 3 mide 40, como mostró el primer intento del test) y aviso `ai_text_privacy_with_voice` cuando hay dictado. `AiTextContentTest`: 4 tests nuevos (botón visible, descripción en el árbol combinado, 48×48 dp y llamada a `onDictate` con el aviso de la voz; sin dictado, sin botón y con el aviso exacto de la 015; desactivado durante la sugerencia y activo con la cuota agotada; avisos «Se añadió lo dictado.» y «No se entendió…»). **Test previo corregido:** `contadorYSugerir_soloConDe1A500Caracteres` (015) fallaba también en el commit anterior (`28216e9`, sin cambios de interfaz), ejecutado solo: con 500 caracteres el campo crece y el teclado tapa «Sugerir», así que el toque no llegaba. Se cierra el teclado antes del clic, como en los demás tests; pasa en las dos ejecuciones. Al cerrar la sección: `./gradlew :app:assembleDebug :app:testDebugUnitTest :app:lintDebug` correcto (2019 tests JVM, 0 fallos; lint con los mismos 24 avisos anteriores, ninguno en archivos de la 016) y `./gradlew :app:connectedDebugAndroidTest -Pandroid.testInstrumentationRunnerArguments.package=com.rocioplata.familyfinaiapp.ui.ai` en `Pixel_9` (API 37) dos veces seguidas: 27 tests, 0 fallos (`AiTextContentTest` 13, `AiTabContentTest` 7, `RecognizeSpeechTest` 4, `AiTextLifecycleTest` 3).

- [x] **T-06 · Conectar el lanzador en la pantalla**
  - **Cubre:** RF-01, RF-02, RF-07 · CA-01, CA-03, CA-09 · **Depende de:** T-04, T-05
  - **Alcance:** `AiTextScreen`: `rememberLauncherForActivityResult(RecognizeSpeech)` que entrega el resultado a `onDictationResult`, disponibilidad recalculada en `ON_START`, `ActivityNotFoundException` tratada como `NotRecognized` (y nueva consulta) y foco de vuelta al campo tras el diálogo.
  - **Validación:** `AiTextLifecycleTest` con un `ActivityResultRegistry` de prueba: el resultado se añade al campo, también si se entrega después de `scenario.recreate()`. Después, `./gradlew :app:assembleDebug :app:testDebugUnitTest :app:lintDebug` y los tests instrumentados de `ui.ai`.
  - **Hecho cuando:** todo pasa sin avisos nuevos de lint.
  - **Evidencia:** 2026-12-08. `rememberDictateAction` en `VoiceDictation.kt` (lanzador con `rememberLauncherForActivityResult`; `ActivityNotFoundException` → `NotRecognized` y nueva consulta) y `AiTextScreen`: disponibilidad recordada y recalculada en `ON_START`. `AiTextLifecycleTest` con un `ActivityResultRegistry` de prueba: 2 tests nuevos (lo dictado se añade al campo y el contador pasa a 26/500 sin pedir sugerencia; con el diálogo «abierto», `scenario.recreate()` y el resultado entregado después se añade igual, CA-09); el test de la 015 sigue pasando. El foco de vuelta al campo tras el diálogo real no se pidió de forma explícita: se comprueba en T-07 y se añade solo si hace falta. Al cerrar la sección: `./gradlew :app:assembleDebug :app:testDebugUnitTest :app:lintDebug` correcto (2019 tests JVM, 0 fallos; lint con los mismos 24 avisos anteriores, ninguno en archivos de la 016) y `./gradlew :app:connectedDebugAndroidTest -Pandroid.testInstrumentationRunnerArguments.package=com.rocioplata.familyfinaiapp.ui.ai` en `Pixel_9` (API 37) dos veces seguidas: 27 tests, 0 fallos (`AiTextContentTest` 13, `AiTabContentTest` 7, `RecognizeSpeechTest` 4, `AiTextLifecycleTest` 3).

## Prueba en el emulador y cierre

- [x] **T-07 · Prueba manual en el emulador**
  - **Cubre:** CA-01 a CA-10 · **Depende de:** T-06
  - **Alcance:** emulador con Google Play, backend local y micrófono del host: dictar con el campo vacío y con texto, pasar de 500 y recortar, cancelar, hablar en silencio, modo avión (con y sin modelo sin conexión), cambiar el tema con el diálogo abierto, servicio de voz desactivado, fuente máxima. Anotar qué devuelve el diálogo ante sus propios errores (riesgo del PLAN). TalkBack con voz lo prueba la persona.
  - **Validación:** tabla por criterio con resultado y captura, o «no verificado» con su motivo.
  - **Hecho cuando:** cada criterio está verificado o marcado como no verificado con su motivo.
  - **Evidencia:** 2026-12-08. Emulador `Pixel_9` (API 37, en inglés de EE. UU.) con la app debug, el backend local (`adb reverse`) y una cuenta de prueba; diálogo de voz de Speech Services de Google (`com.google.android.tts`). Al terminar se dejaron restaurados la fuente (1.0), el tema claro, el modo avión desactivado y Speech Services activado.
    - CA-01: verificado. «Dictar» aparece dentro del campo y abre el diálogo del sistema con la indicación «Di el gasto o el ingreso», sin pedir permisos (el manifiesto fusionado no tiene `RECORD_AUDIO`, T-04). El diálogo usa el idioma del dispositivo (inglés de EE. UU.), como pide RF-05.
    - CA-02: verificado. Con Speech Services desactivado con la app en segundo plano, al volver no hay botón y el aviso de privacidad es el de la 015; al reactivarlo y volver, el botón reaparece. Si se desactiva con la app en primer plano, el botón sigue hasta tocarlo: entonces aparece «No se entendió. Intenta de nuevo o escríbelo.» y el botón desaparece (camino de `ActivityNotFoundException`; `START … result code=-91` en logcat).
    - CA-03 y CA-05 con voz real: **no verificados**. El micrófono del host no funcionó en el emulador aunque la persona activó «Virtual microphone uses host audio input»; quedan para una prueba de la persona en un dispositivo. Cubiertos por tests: `AiReviewTest`, `AiTextViewModelTest` y `AiTextLifecycleTest.loDictadoSeAnadeAlCampo`.
    - CA-04: cubierto por tests (`AiTextViewModelTest`); sin voz real no se pudo ver en el emulador.
    - CA-06: cubierto por tests de UI (`AiTextContentTest`); no se forzó una sugerencia lenta a mano.
    - CA-07: verificado en parte. Cancelar con atrás no cambia el campo ni avisa. Sin audio, el diálogo muestra su propio error («Didn't catch that. Try speaking again.») y al cerrarlo la app recibe `RESULT_CANCELED`, sin aviso propio: se confirma el riesgo del PLAN (el aviso es el del sistema). En modo avión el diálogo se abre y escucha (hay modelo sin conexión en inglés) y al cerrarlo no hay aviso. El aviso de la app ante un código de error se vio en el caso de CA-02 y está cubierto por `VoiceDictationTest`.
    - CA-08: verificado. Aviso ampliado con «Dictar» disponible y el de la 015 sin él.
    - CA-09: verificado en parte. Con «almuerzo» escrito y el diálogo abierto, al cambiar el tema del sistema la app se recrea (ventana nueva, tema oscuro) y al volver conserva «almuerzo» y el contador 8/500, sin errores. Que lo dictado se añada tras recrear no se pudo ver sin voz real; lo cubre `AiTextLifecycleTest.conElDialogoAbierto_recrearYTerminarDeDictar_anadeElTexto`.
    - CA-10: verificado en parte. Con la fuente al 200 % el botón sigue dentro del campo y el contador y el aviso de privacidad se ven completos (la pantalla se desplaza). El nodo se anuncia como «Dictar». **No verificado: TalkBack con voz** (lo prueba la persona).
    - Foco: el campo conserva el foco al volver del diálogo, así que no hizo falta pedirlo de nuevo (PLAN, T-06).
    - Incidencias de la prueba, no de la app: una vez apareció en el campo un texto que no se escribió («Compra en El supermercado por »), insertado por el teclado al tocar una sugerencia; y con el campo vacío y sin teclado, el «atrás» del script cerró la pantalla, como corresponde.

- [x] **T-08 · Regresión completa y documentación final**
  - **Cubre:** — · **Depende de:** T-07
  - **Alcance:** suite JVM e instrumentada completas y lint; `AGENTS.md` (dictado en el apartado del registro por texto con IA), `docs/ROADMAP.md` y `README.md`. `CLAUDE.md` no se toca.
  - **Validación:** `./gradlew :app:assembleDebug :app:testDebugUnitTest :app:lintDebug` y `./gradlew :app:connectedDebugAndroidTest`; revisar que cada CA apunte a su evidencia.
  - **Hecho cuando:** todo pasa y los documentos coinciden con lo implementado.
  - **Evidencia:** 2026-12-08. `./gradlew :app:assembleDebug :app:testDebugUnitTest :app:lintDebug` correcto: 2019 tests JVM, 0 fallos, 0 errores, 0 omitidos; lint con 24 avisos, todos anteriores a la 016. `./gradlew :app:connectedDebugAndroidTest` en `Pixel_9` (API 37), 51 min: 695 tests, 5 fallos, 0 errores, 1 omitido (`AuthWiringTest.login_cabeceraConBearer_sesionPersisteYSeBorra`, ya omitido antes). Todos los de `ui.ai` pasan. **Fallos previos, no de la 016:** `InviteMemberDialogTest.theTypedEmailTheRoleTheErrorAndTheDiscardDialogSurviveRecreation` y `theDiscardDialogOffersToLeaveOrKeepEditing` (la ventana no recupera el foco), `NotificationsContentTest.ignoringTheNoticeDoesNotSwitchTheFamily` y `aRespondFailureShowsItsMessageAndIsConsumed` y `ProfileContentTest.losAvisosSeMuestranUnaVez` (esperas agotadas a que desaparezca un aviso). Fallan igual ejecutando solo esas tres clases y también en `main` antes de la 016 (`8a6b9fb`), en este emulador; la 016 no toca esos archivos. Quedan pendientes como tarea aparte. Documentación: `AGENTS.md` (párrafo «Dictado por voz (016)» en el registro por texto con IA), `docs/ROADMAP.md` (la 016 pasa a «Hecha» con lo no verificado) y `README.md` (✅ y resumen de lo que hace la app). `CLAUDE.md` no se tocó. Cada CA apunta a su evidencia en T-01 a T-07. La app quedó instalada en el emulador (`installDebug`), porque la suite instrumentada la desinstala.
