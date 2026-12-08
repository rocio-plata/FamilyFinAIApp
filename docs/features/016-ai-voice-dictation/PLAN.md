# PLAN: Dictado por voz en «Escribir con IA»

**SPEC de referencia:** `docs/features/016-ai-voice-dictation/SPEC.md`
**Versión de la spec revisada:** aprobada el 2026-12-08 (sin commit todavía; RF-01 a RF-08, CA-01 a CA-10)
**Estado:** Aprobado <!-- Borrador | En revisión | Aprobado -->
<!-- 2026-12-08: aprobado por la persona. -->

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
| `AiTextViewModel` | `ui/ai/AiTextViewModel.kt` | Estado de «Escribir con IA»: `onTextChange`, `suggest`, avisos de una sola vez (`notice`). Recibe el resultado del dictado |
| `AiTextUiState`, `AiTextNotice` | `ui/ai/AiTextUiState.kt` | `text`, `isSuggesting`, `isTooLong` y `canSuggest` (ya cubren el exceso de 500 que pide RF-04) y los avisos |
| `AiTextContent` (`TextScreen`, `TextField`, aviso `ai_text_privacy`) | `ui/ai/AiTextContent.kt` | Pantalla stateless: campo con contador, aviso de privacidad, «Sugerir», «Registrar a mano» y snackbar de avisos |
| `AiTextScreen` | `ui/ai/AiTextScreen.kt` | Entrada con estado: crea el ViewModel y conecta las acciones. Aquí se registra el lanzador del diálogo de voz |
| `AiTexts` | `ui/ai/AiTexts.kt` | Traduce cada `AiTextNotice` a su texto (`messageRes`) |
| `AiReview` | `domain/ai/AiReview.kt` | Reglas puras del texto (`MAX_TEXT_LENGTH = 500`, `isValidText`); se añade la regla de unir lo dictado |
| `AndroidManifest.xml` | `app/src/main/AndroidManifest.xml` | Solo `INTERNET` y `ACCESS_NETWORK_STATE`; la actividad es solo vertical (`screenOrientation="portrait"`) |
| `activity-compose` 1.8.0, `material-icons-extended` | `gradle/libs.versions.toml`, `app/build.gradle.kts` | `rememberLauncherForActivityResult` y `Icons.Filled.Mic` sin dependencias nuevas |
| Tests | `app/src/test/…/ui/ai/AiTextViewModelTest.kt`; `app/src/androidTest/…/ui/ai/AiTextContentTest.kt`, `AiTextLifecycleTest.kt` | Base para los nuevos y para la regresión de la 015 |

**Convenciones y patrón de referencia:** las de la 015: contenido stateless con
acciones en `AiTextActions`, avisos de una sola vez en `AiTextNotice` mostrados en el
snackbar, reglas puras en `domain/ai/AiReview`, cadenas en `res/values/strings.xml`.
No hay Robolectric ni `espresso-intents`: lo que toca `Intent` se prueba en
`androidTest` y la lógica, en funciones puras con tests JVM.

## Solución propuesta

<!-- Explica el enfoque y sus motivos. Describe las responsabilidades y el
recorrido de datos y eventos hasta la interfaz. Usa un diagrama si aporta claridad. -->

```
AiTextContent ──«Dictar»──► AiTextScreen: launcher.launch()
                                  │  RecognizeSpeech (ActivityResultContract)
                                  ▼
                     diálogo de voz del sistema (RecognizerIntent)
                                  │  resultCode + EXTRA_RESULTS
                                  ▼
               DictationResult (Recognized / Cancelled / NotRecognized)
                                  │
                                  ▼
             AiTextViewModel.onDictationResult ──► AiReview.appendDictation
                                  │                      (texto + lo dictado)
                                  ▼
                 AiTextUiState.text y aviso (añadido / no se entendió)
```

- **Lanzar el diálogo (RF-01, RF-05).** Un `ActivityResultContract` propio,
  `RecognizeSpeech`, crea el `Intent` `RecognizerIntent.ACTION_RECOGNIZE_SPEECH`
  con `EXTRA_LANGUAGE_MODEL = LANGUAGE_MODEL_FREE_FORM`, `EXTRA_PREFER_OFFLINE = true`,
  `EXTRA_MAX_RESULTS = 1` y un `EXTRA_PROMPT` («Di el gasto o el ingreso»). No se pasa
  `EXTRA_LANGUAGE`: el reconocedor usa entonces el idioma del dispositivo (RF-05).
  `AiTextScreen` lo registra con `rememberLauncherForActivityResult`, que conserva el
  registro al recrearse la actividad (CA-09). La app no recibe audio ni pide
  permisos.
- **Interpretar el resultado (RF-03, RF-07).** `RecognizeSpeech.parseResult` lee
  `EXTRA_RESULTS` y delega en una función pura `dictationResultOf(resultCode, results)`:
  `RESULT_OK` con una primera alternativa no vacía (recortada) → `Recognized(texto)`;
  `RESULT_CANCELED` → `Cancelled`; `RESULT_OK` sin alternativas o cualquier código de
  error del reconocedor (`RESULT_NO_MATCH`, `RESULT_AUDIO_ERROR`, `RESULT_CLIENT_ERROR`,
  `RESULT_NETWORK_ERROR`, `RESULT_SERVER_ERROR`) → `NotRecognized`.
- **Unir el texto (RF-03, RF-04).** `AiReview.appendDictation(actual, dictado)`:
  si el campo está vacío o termina en espacio o salto de línea, se concatena tal cual;
  si no, con un espacio. No recorta nada: si pasa de 500, `isTooLong` y `canSuggest`
  de la 015 ya muestran el error y desactivan «Sugerir» (RF-04, CA-05).
- **ViewModel.** `AiTextViewModel.onDictationResult(result)`:
  `Recognized` → `text = appendDictation(text, …)` y aviso `DictationAdded`;
  `NotRecognized` → aviso `DictationFailed` sin tocar el texto; `Cancelled` → nada.
  Si llega un resultado mientras `isSuggesting` o con una revisión abierta (no debería,
  porque el botón no está disponible), se ignora para no cambiar un texto ya enviado.
  `AiTextUiState.canDictate = !isSuggesting` (RF-06); no depende de la cuota.
- **Disponibilidad (RF-02).** `AiTextScreen` consulta si alguna actividad atiende
  `ACTION_RECOGNIZE_SPEECH` (`PackageManager.queryIntentActivities`), con la consulta
  declarada en `<queries>` del manifiesto (visibilidad de paquetes, API 30+). Se
  recalcula en `ON_START` porque el servicio se puede desactivar con la app en
  segundo plano. El resultado se pasa a `AiTextContent` como `dictationAvailable`;
  no vive en el ViewModel porque es una capacidad del dispositivo, no estado de la
  pantalla. Si al lanzar salta `ActivityNotFoundException` (el servicio desapareció
  entre la consulta y el toque), se trata como `NotRecognized` y se vuelve a consultar.
- **Interfaz (RF-01, RF-08).** El campo de `TextField` lleva como `trailingIcon` un
  `IconButton` con `Icons.Filled.Mic`, descripción «Dictar», área de 48 dp y
  `enabled = canDictate`; solo se dibuja con `dictationAvailable`. El aviso de privacidad
  usa una cadena nueva (`ai_text_privacy_with_voice`) cuando hay dictado y la actual
  cuando no. Los dos avisos nuevos usan el snackbar existente, que TalkBack anuncia
  (CA-10). Tras volver del diálogo se pide de nuevo el foco del campo.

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
| `domain/ai/AiReview.kt` | Modificar | `appendDictation` | RF-03, RF-04 |
| `ui/ai/VoiceDictation.kt` | Crear | `DictationResult`, `dictationResultOf`, contrato `RecognizeSpeech` y la consulta de disponibilidad | RF-01, RF-02, RF-05, RF-07 |
| `ui/ai/AiTextUiState.kt` | Modificar | `canDictate`; avisos `DictationAdded` y `DictationFailed` | RF-06, RF-07 |
| `ui/ai/AiTextViewModel.kt` | Modificar | `onDictationResult` | RF-03, RF-07 |
| `ui/ai/AiTextScreen.kt` | Modificar | Lanzador, disponibilidad en `ON_START`, `ActivityNotFoundException` | RF-01, RF-02 |
| `ui/ai/AiTextContent.kt` | Modificar | `dictationAvailable`, acción `onDictate`, botón en el campo, aviso de privacidad según disponibilidad | RF-01, RF-02, RF-08 |
| `ui/ai/AiTexts.kt` | Modificar | Textos de los avisos nuevos | RF-07 |
| `res/values/strings.xml` | Modificar | «Dictar», indicación del diálogo, avisos y aviso de privacidad ampliado | RF-01, RF-07, RF-08 |
| `AndroidManifest.xml` | Modificar | `<queries>` con `android.speech.action.RECOGNIZE_SPEECH` | RF-02 |
| `AGENTS.md`, `docs/ROADMAP.md`, `README.md` | Modificar | Arquitectura (registro por texto) y estado al cerrar | — |

## Datos y contratos

<!-- Completa solo lo aplicable. Si un punto no aplica, indica el motivo. -->

- **Modelos y contratos de entrada y salida:** `DictationResult` (sellado:
  `Recognized(text)`, `Cancelled`, `NotRecognized`) entre el contrato y el ViewModel.
  Ningún contrato con el backend cambia: «Sugerir» envía el texto como en la 015.
- **Identificadores, relaciones y restricciones:** no aplica.
- **Origen de los datos mostrados y transformaciones:** el texto sale del
  reconocedor del sistema; se usa la primera alternativa, recortada.
- **Persistencia, consultas y actualizaciones:** no aplica; nada se guarda.
- **Convivencia entre datos locales y remotos:** no aplica.
- **Compatibilidad y migraciones de datos existentes:** no aplica.

## Estado, operaciones y errores

<!-- Cómo se implementan los comportamientos aprobados en la spec.
Referencia RF/CA y aplica las consideraciones relevantes de MOBILE_GUIDELINES.md. -->

- **Gestión del estado de interfaz y navegación:** el texto sigue en
  `AiTextUiState`; la disponibilidad, en la entrada con estado. No hay rutas nuevas.
- **Conservación y restauración del estado:** el ViewModel ya sobrevive a recrear la
  actividad; `rememberLauncherForActivityResult` vuelve a registrar el lanzador con la
  misma clave y entrega el resultado pendiente (CA-09). Tras terminarse el proceso la
  ruta no existe y el resultado se pierde, como acepta la SPEC.
- **Ejecución, concurrencia y cancelación de operaciones:** no hay corrutinas nuevas:
  el resultado llega en el hilo principal y solo actualiza el estado.
- **Errores, reintentos y prevención de duplicados:** cada resultado se aplica una sola
  vez (lo entrega el registro de resultados); reintentar es volver a tocar «Dictar».
- **Otras consideraciones mobile aplicables y su solución:** privacidad (el texto
  dictado no se registra en logs; `AiTextUiState.toString` ya solo muestra la
  longitud), accesibilidad (descripción «Dictar», 48 dp, avisos en el snackbar) y
  fuente máxima (el icono va dentro del campo, que ya se adapta).

## Dependencias y configuración

<!-- Librerías, servicios, permisos o configuración afectados. Verifica compatibilidad
con el proyecto y justifica las incorporaciones. No agregues dependencias por defecto. -->

- Sin dependencias nuevas ni el permiso `RECORD_AUDIO` (restricción de la SPEC).
- Manifiesto: solo el bloque `<queries>` para poder ver el servicio de voz.

## Estrategia de validación

<!-- Una fila por criterio de la spec. Selecciona el método capaz de demostrarlo:
test unitario, integración, UI o prueba manual. No todos requieren todos los métodos.
Identifica tests existentes y separa los nuevos propuestos. Incluye regresiones relevantes.
Una captura aislada no demuestra persistencia ni ausencia de peticiones de red. -->

| Criterio | Método y test existente o propuesto | Entorno y datos necesarios | Evidencia prevista |
| --- | --- | --- | --- |
| CA-01 | UI: `AiTextContentTest` (botón visible y acción). Manual: tocar «Dictar» | Emulador con Google Play | Test en verde; captura del diálogo y del manifiesto sin permiso de micrófono |
| CA-02 | UI: `AiTextContentTest` con `dictationAvailable = false`. Manual: desactivar el servicio de voz del emulador | Emulador | Test en verde; captura sin botón |
| CA-03 | JVM: `AiReviewTest` (`appendDictation`) y `AiTextViewModelTest` (`Recognized`). Manual | Emulador con micrófono del host | Tests en verde; captura |
| CA-04 | JVM: `AiTextViewModelTest` (dictar no llama a `suggest` del repositorio falso) | — | Test en verde |
| CA-05 | JVM: `AiTextViewModelTest` (texto que pasa de 500 se añade entero, `canSuggest` falso, vuelve al recortar). UI: contador en error | — | Tests en verde |
| CA-06 | JVM: `canDictate` durante la sugerencia y con cuota agotada. UI: botón desactivado | — | Tests en verde |
| CA-07 | JVM: `dictationResultOf` para cada código y `onDictationResult` (`Cancelled` sin aviso, `NotRecognized` con aviso). Instrumentado: `RecognizeSpeech.parseResult` con `Intent` reales. Manual: cancelar y hablar en silencio | Emulador | Tests en verde; captura del aviso |
| CA-08 | UI: aviso de privacidad según `dictationAvailable` | — | Test en verde |
| CA-09 | Instrumentado: `AiTextLifecycleTest` con un `ActivityResultRegistry` de prueba que entrega el resultado tras `scenario.recreate()`. Manual: con el diálogo abierto, cambiar el tema del sistema (la app es solo vertical) | Emulador | Test en verde; nota manual |
| CA-10 | UI: descripción «Dictar» y área táctil. Manual: TalkBack con voz y fuente máxima | Emulador o dispositivo | Test en verde; nota de la persona sobre TalkBack |

**Comprobaciones de regresión:** `AiTextViewModelTest`, `AiTextContentTest` y
`AiTextLifecycleTest` de la 015 sin cambios de comportamiento; sin dictado disponible
la pantalla es la de la 015.

**Comandos verificados para compilar y ejecutar tests:**
`./gradlew :app:assembleDebug`, `./gradlew :app:testDebugUnitTest`,
`./gradlew :app:lintDebug` y
`./gradlew :app:connectedDebugAndroidTest -Pandroid.testInstrumentationRunnerArguments.package=com.rocioplata.familyfinaiapp.ui.ai`.

**Pruebas en dispositivo, emulador o simulador:** emulador con Google Play y el
micrófono del host activado para dictar de verdad (CA-01, CA-03, CA-07, CA-09); TalkBack
con voz lo prueba la persona, como en la 015.

**Limitaciones del entorno:** el reconocimiento sin conexión depende de que el
emulador tenga el modelo de idioma descargado; si no lo tiene, el caso «sin red» de
CA-07 queda comprobado solo por tests. El micrófono del host puede no estar
disponible: entonces lo dictado real queda sin verificar y se registra en `TASKS.md`.

<!-- Esta sección planifica la validación. Durante la implementación, registra
en TASKS.md o en el informe de validación acordado los resultados y evidencias
reales. Distingue pruebas ejecutadas, fallidas, no ejecutadas y bloqueadas.
Compilar o tener tests en verde no sustituye revisar los criterios de la spec. -->

## Orden de implementación

<!-- Etapas y dependencias principales. El desglose ejecutable se escribe en TASKS.md.
Incluye puntos de comprobación para avanzar con cambios pequeños. -->

1. **Lógica pura y ViewModel:** `appendDictation`, `DictationResult` y
   `dictationResultOf`, `canDictate`, `onDictationResult` y los avisos, con sus tests
   JVM. Comprobación: `testDebugUnitTest`.
2. **Pantalla y sistema:** contrato `RecognizeSpeech`, `<queries>`, disponibilidad,
   botón, aviso de privacidad y cadenas, con los tests de UI e instrumentados.
   Comprobación: `assembleDebug`, `lintDebug` y los tests de `ui/ai`.
3. **Prueba en el emulador y cierre:** CA-01 a CA-10 a mano donde se puede,
   evidencia en `TASKS.md`, AGENTS.md, ROADMAP y README.

## Riesgos y decisiones pendientes

<!-- Riesgos concretos de esta solución y cómo se resolverán, sin listas genéricas.
Escribe Ninguna en las decisiones pendientes cuando estén resueltas. -->

- **Riesgos y medidas acordadas:**
  - El diálogo de Google suele mostrar él mismo los errores («No se ha podido
    conectar», «No te he entendido») y devolver después `RESULT_CANCELED`, que la app
    no puede distinguir de cancelar. En ese caso la persona ve el error del sistema y
    la app no añade el suyo (RF-07 se cumple con el aviso del sistema); la app solo
    avisa cuando recibe un código de error o una respuesta vacía. Se comprobará en el
    emulador qué devuelve realmente.
  - `EXTRA_PREFER_OFFLINE` es una preferencia: si el modelo sin conexión no está, el
    servicio puede usar la red o fallar. Es lo que acepta la SPEC (RF-05).
  - La ventana de voz no se puede automatizar en los tests; por eso el lanzamiento se
    separa del resultado y este se prueba con un registro de resultados de prueba.
- **Decisiones pendientes:** Ninguna.

<!-- ANTES DE SOLICITAR APROBACIÓN
Comprueba que el plan cubre los requisitos, respeta las exclusiones, reutiliza
componentes verificados y permite demostrar todos los criterios de aceptación.
Resuelve dudas y marcadores pendientes. Si la spec cambió, revisa su impacto.
Tras aprobar el plan, deriva TASKS.md con IDs, dependencias, referencias a RF/CA
y comprobaciones. No marques una tarea terminada sin realizar su validación;
si está bloqueada, registra el motivo.
-->
