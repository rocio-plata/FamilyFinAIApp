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

**Estado (2026-12-08):** derivado del PLAN aprobado.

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

- [ ] **T-04 · Contrato del diálogo de voz y disponibilidad**
  - **Cubre:** RF-01, RF-02, RF-05 · CA-01, CA-02, CA-07 · **Depende de:** T-02
  - **Alcance:** en `ui/ai/VoiceDictation.kt`, el contrato `RecognizeSpeech` (`ACTION_RECOGNIZE_SPEECH`, modelo libre, `EXTRA_PREFER_OFFLINE`, `EXTRA_MAX_RESULTS = 1`, indicación, sin `EXTRA_LANGUAGE`; `parseResult` delega en `dictationResultOf`) y la consulta de disponibilidad; `<queries>` con `android.speech.action.RECOGNIZE_SPEECH` en `AndroidManifest.xml`.
  - **Validación:** test instrumentado `RecognizeSpeechTest`: los extras del `Intent` creado y `parseResult` con `Intent` reales (con resultados, sin extra, cancelado). `assembleDebug` y el manifiesto fusionado sin `RECORD_AUDIO`.
  - **Hecho cuando:** los tests y la comprobación del manifiesto pasan.
  - **Evidencia:** —

- [ ] **T-05 · Botón «Dictar» y aviso de privacidad**
  - **Cubre:** RF-01, RF-02, RF-06, RF-08 · CA-01, CA-02, CA-06, CA-08, CA-10 · **Depende de:** T-03
  - **Alcance:** `AiTextContent`: parámetro `dictationAvailable`, acción `onDictate` en `AiTextActions`, `IconButton` con `Icons.Filled.Mic` como `trailingIcon` del campo (descripción «Dictar», 48 dp, `enabled = canDictate`, solo con dictado disponible) y aviso `ai_text_privacy_with_voice` cuando lo hay; cadenas nuevas.
  - **Validación:** tests de `AiTextContentTest`: botón visible y que llama a `onDictate`; sin dictado, sin botón y con el aviso de la 015; desactivado durante la sugerencia; descripción y área táctil. Regresión: el resto de `AiTextContentTest`.
  - **Hecho cuando:** los tests pasan.
  - **Evidencia:** —

- [ ] **T-06 · Conectar el lanzador en la pantalla**
  - **Cubre:** RF-01, RF-02, RF-07 · CA-01, CA-03, CA-09 · **Depende de:** T-04, T-05
  - **Alcance:** `AiTextScreen`: `rememberLauncherForActivityResult(RecognizeSpeech)` que entrega el resultado a `onDictationResult`, disponibilidad recalculada en `ON_START`, `ActivityNotFoundException` tratada como `NotRecognized` (y nueva consulta) y foco de vuelta al campo tras el diálogo.
  - **Validación:** `AiTextLifecycleTest` con un `ActivityResultRegistry` de prueba: el resultado se añade al campo, también si se entrega después de `scenario.recreate()`. Después, `./gradlew :app:assembleDebug :app:testDebugUnitTest :app:lintDebug` y los tests instrumentados de `ui.ai`.
  - **Hecho cuando:** todo pasa sin avisos nuevos de lint.
  - **Evidencia:** —

## Prueba en el emulador y cierre

- [ ] **T-07 · Prueba manual en el emulador**
  - **Cubre:** CA-01 a CA-10 · **Depende de:** T-06
  - **Alcance:** emulador con Google Play, backend local y micrófono del host: dictar con el campo vacío y con texto, pasar de 500 y recortar, cancelar, hablar en silencio, modo avión (con y sin modelo sin conexión), cambiar el tema con el diálogo abierto, servicio de voz desactivado, fuente máxima. Anotar qué devuelve el diálogo ante sus propios errores (riesgo del PLAN). TalkBack con voz lo prueba la persona.
  - **Validación:** tabla por criterio con resultado y captura, o «no verificado» con su motivo.
  - **Hecho cuando:** cada criterio está verificado o marcado como no verificado con su motivo.
  - **Evidencia:** —

- [ ] **T-08 · Regresión completa y documentación final**
  - **Cubre:** — · **Depende de:** T-07
  - **Alcance:** suite JVM e instrumentada completas y lint; `AGENTS.md` (dictado en el apartado del registro por texto con IA), `docs/ROADMAP.md` y `README.md`. `CLAUDE.md` no se toca.
  - **Validación:** `./gradlew :app:assembleDebug :app:testDebugUnitTest :app:lintDebug` y `./gradlew :app:connectedDebugAndroidTest`; revisar que cada CA apunte a su evidencia.
  - **Hecho cuando:** todo pasa y los documentos coinciden con lo implementado.
  - **Evidencia:** —
