# PLAN: Asistente

**SPEC de referencia:** `docs/features/018-assistant/SPEC.md`
**Versión de la spec revisada:** aprobada el 2026-12-12 (sin commit todavía; RF-01 a RF-14, CA-01 a CA-21)
**Estado:** Aprobado <!-- Borrador | En revisión | Aprobado -->
<!-- 2026-12-12: aprobado por la persona, con las tres propuestas técnicas de «Riesgos y decisiones
pendientes» (un solo hallazgo de gasto e ingreso, campo deshabilitado durante la espera y 45 s). -->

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
| `DashboardCalculator.comparison` | `domain/dashboard/DashboardCalculator.kt` | Comparación del total de un tipo con el mes anterior (día 1 a hoy en el mes en curso; nula sin datos, con otra moneda o base 0). Se reutiliza para «Gasto e ingreso del mes» (RF-02, CA-01) |
| `variationOf`, `ChangeOutcome` | `domain/money/Variation.kt` | Porcentaje con 1 decimal `HALF_UP`, dirección y si es favorable. Se reutiliza para la variación por categoría |
| `BudgetCalculator.overview`, `BudgetStatus` | `domain/budgets/BudgetCalculator.kt` | Filas de presupuesto con `EXCEEDED`/`NEAR` (desde 80 %); `MixedCurrencies` si hay más de una moneda. Se reutiliza para los hallazgos de presupuesto (CA-03) |
| `MovementsRepository` (`movements(familia, mes)`, `refresh`), `CategoriesRepository`, `BudgetsRepository` (`budgets(familia, mes)`, `refresh`) | `domain/movements/`, `domain/categories/`, `domain/budgets/` | Datos del mes en curso y del anterior, con copia local e `isStale`. Mismo uso que `DashboardViewModel` (`ui/dashboard/DashboardViewModel.kt`, que observa `shown` y `shown.minusMonths(1)`) |
| `MovementDates` | `domain/movements/MovementDates.kt` | `today()` con el reloj y la zona del dispositivo: mes de los hallazgos y `today` de la pregunta |
| `AiSuggestionsRepository` (`usage`, `refreshUsage`) / `AiSuggestionsRepositoryImpl` | `domain/ai/`, `data/ai/` | Cuota compartida en memoria, con `markExhausted` privado ante un 429. Se amplía para que el Asistente actualice la misma cuota (RF-09) |
| `AiSuggestionsRemoteDataSource` (`applyTimeouts`, mapeo de `AI_ASSISTANCE.*`, `USAGE_LIMIT_EXCEEDED` con `details.resetsAt`) | `data/ai/AiSuggestionsRemoteDataSource.kt` | Patrón y utilidades de la fuente remota nueva |
| `AiTabScreen`, `AiTabContent`, `AiTabViewModel`, `AiTexts.usageText` | `ui/ai/` | Pestaña «IA» (cuota y pendientes); recibe la sección de hallazgos y el acceso al chat |
| Dictado: `rememberDictateAction`, `isSpeechRecognitionAvailable`, `DictationResult`, `AiReview.appendDictation` | `ui/ai/VoiceDictation.kt`, `domain/ai/AiReview.kt` | Se reutilizan para RF-14; el contrato y `rememberDictateAction` aceptan un texto de ayuda propio («Di tu pregunta» en el chat, añadido en T-11) |
| `MainViewModel` (`openRoute`, `managementBack`, `closeManagement`, `openMovementDetail`, `onInsufficientRole`), `ManagementRoute`, `NotificationsRoute` | `ui/main/` | Rutas en memoria ligadas a familia; la nueva sigue el patrón de `NotificationsRoute` (`data object`) pero ligada a la familia como `MovementRoute.AiText` |
| `MainScreen` (`assistantContent`, montaje de rutas con clave `…-<managementRouteInstance>`) | `ui/main/MainScreen.kt` | Monta la ruta del chat y pasa el acceso desde la pestaña |
| `MoneyFormat` | `ui/movements/MoneyFormat.kt` | Formato de los montos de hallazgos y de las cifras del chat |
| `ConnectivityObserver` | `data/network/ConnectivityObserver.kt` | Sin conexión no se llama al backend |
| Contrato | `docs/backend/api-contract.md` §3.7, `openapi.yaml` (`AssistantAnswer`, `AssistantFact`) | Sincronizados con el backend `508804a` el 2026-12-12 |
| Tests | `app/src/test/…/ui/ai/`, `…/data/ai/`, `…/domain/dashboard/`, `…/domain/budgets/`, `…/ui/movements/Fakes.kt`; `app/src/androidTest/…/ui/ai/` (`AiTextLifecycleTest`), `…/ui/main/TestMainHost.kt` | Base de los nuevos y de la regresión |

**Convenciones y patrón de referencia:** capas `domain`/`data`/`ui`, DI manual en `AppContainer`,
resultados tipados (los fallos de red no se lanzan; sí `CancellationException`), `StateFlow` +
`collectAsStateWithLifecycle`, contenido stateless, una operación a la vez con el indicador fijado
antes de lanzar la corrutina. Referencias: dashboard (008) para los cálculos del mes, «Escribir con
IA» (015/016) para la cuota, los datos solo en memoria y el dictado.

## Solución propuesta

<!-- Explica el enfoque y sus motivos. Describe las responsabilidades y el
recorrido de datos y eventos hasta la interfaz. Usa un diagrama si aporta claridad. -->

```
Pestaña «IA» (AiTabScreen)
 ├─ HighlightsViewModel ──► Movements/Categories/BudgetsRepository (copia local + refresh)
 │      └─ HighlightsCalculator (puro) ──► «Lo destacado del mes»  ──tocar mayor gasto──► MovementRoute.Detail
 ├─ AiTabViewModel (sin cambios: cuota y pendientes)
 └─ «Preguntar al Asistente» ──► AssistantRoute (ruta en memoria, ligada a la familia)
                                      │
                         AssistantChatScreen ── AssistantChatViewModel
                                      │   conversación en memoria, campo, dictado
                                      └─► AssistantRepository.ask ──► POST …/assistant/questions
                                                │ usage de la respuesta / 429
                                                └─► AiSuggestionsRepository (cuota compartida)
```

**Lo destacado del mes (RF-01 a RF-04).**

- `HighlightsCalculator` (dominio, puro, sin `Double`) recibe los movimientos del mes en curso y del
  anterior, los presupuestos del mes, las categorías, la moneda de la familia y `today`, y devuelve
  la lista ya ordenada y recortada a 5:
  1. `BudgetExceeded` y luego `BudgetNear`, de `BudgetCalculator.overview` (en su orden de
     categorías); con `MixedCurrencies` o `UnknownCurrency` no hay hallazgos de presupuesto.
  2. `MonthTotals`: gastos e ingresos del mes con `DashboardCalculator.comparison` de cada tipo
     (la comparación puede ser nula y entonces se muestra el total sin variación). Es **un**
     hallazgo con los dos tipos; aparece si hay movimientos este mes.
  3. `CategoryVariation`: por categoría de gasto activa o archivada, el total del día 1 a hoy en
     los dos meses (mismo corte que `comparison`); relevante si `|variación| ≥ 20 %` **y**
     `|diferencia| > 5 %` del total de gastos del mes anterior en ese tramo. Sin gasto anterior en
     la categoría no hay variación (base 0). Sin comparación válida del mes (otra moneda o sin
     datos) no hay variaciones. Orden: mayor diferencia absoluta primero.
  4. `LargestExpense`: el gasto de mayor monto del mes; empate, el de `createdAt` más reciente.
  Si el mes en curso no tiene movimientos y no hay presupuestos excedidos ni cerca, la lista va
  vacía (RF-04).
- `HighlightsViewModel` (clave `main-<generación>-highlights-<familia>-<activeFamilyInstance>-<moneda>`,
  como Presupuestos y Reportes) combina `movements(familia, mes)`, `movements(familia, mes − 1)`,
  `budgets(familia, mes)` y `categories(familia)`, calcula con `Dispatchers.Default` y expone
  `HighlightsUiState` (`Loading`, `Unavailable` —sin copia local y con la descarga fallida, añadido en T-04—, `Content(items, isStale)`, `Empty(isStale)`). El mes es
  `YearMonth.from(dates.today())`, recalculado en `onStart` (si cambió el día o el mes, se vuelve a
  combinar). Refresca categorías, los dos meses de movimientos y los presupuestos al iniciar, en
  `ON_START` y al recuperar conexión; los fallos de refresco no vacían lo que ya hay (la copia
  local manda). No llama a la IA ni a la cuota (CA-07).
- `AiTabScreen` crea los dos ViewModels y `AiTabContent` (stateless) dibuja, en este orden: cuota,
  «Lo destacado del mes», botón «Preguntar al Asistente» y pendientes. Cada hallazgo es una fila
  con texto, monto (`MoneyFormat`) y, si aplica, el chip de variación con icono de dirección y
  texto («sube», «baja», «sin cambio») además del color `IncomeStrong`/`ExpenseStrong` (RF-03).
  Solo el de mayor gasto es tocable: `onOpenMovement(id)` → `MainViewModel.openMovementDetail`;
  atrás vuelve a la pestaña «IA» como hoy con cualquier `Detail`.

**Preguntar al Asistente (RF-05 a RF-14).**

- **Datos.** `AssistantRepository.ask(familyId, question, today, history)` devuelve
  `AssistantResult<AssistantAnswer>`; sin conexión `Offline` sin llamar. No guarda nada (ni en
  memoria del repositorio). Con la respuesta, actualiza la cuota compartida
  (`AiSuggestionsRepository.updateUsage(usage)`); con un 429, `markUsageExhausted(familyId,
  resetsAt)` (hoy privado, se hace público en la interfaz).
- **Ruta.** `AssistantRoute` (`data object`, `ManagementRoute` ligada a la familia activa como
  las demás): `MainViewModel.openAssistant()`; `managementBack` la cierra (vuelve a la pestaña
  «IA»). Clave del ViewModel: `main-<generación>-assistant-<familia>-<managementRouteInstance>`, así
  que cada apertura empieza con la conversación vacía y salir la descarta sin confirmar (RF-10).
- **`AssistantChatViewModel`.** Estado: `messages` (`User(text)` y `Assistant(text, facts)`), `input`,
  `pending: String?` (pregunta en curso), `usage` (flujo compartido), `notice` de una sola vez
  (`Offline`, `ProviderUnavailable`, `Network`, `UsageLimit(resetsAt)`, `DictationFailed`,
  `DictationAdded`), y `canSend`/`canDictate` derivados.
  - `send()`: recorta; si está vacía, supera 500, hay `pending` o la cuota está agotada, no hace
    nada. Fija `pending` y añade la burbuja del usuario **antes** de lanzar la corrutina; vacía el
    campo (que queda deshabilitado mientras espera). Calcula el historial con
    `AssistantHistory.recent(messages)` y llama al repositorio con `today = dates.today()`.
  - Éxito: añade la respuesta y limpia `pending`. Fallo: quita la burbuja de la pregunta, la
    devuelve al campo y muestra el aviso (con «Reintentar» para `ProviderUnavailable`/`Network`,
    que vuelve a enviar). `InsufficientRole`/`NotAMember` → `onInsufficientRole()`.
  - `onExample(text)`: reemplaza el campo (no envía) (RF-11).
  - `onDictationResult`: como `AiTextViewModel` (`AiReview.appendDictation`, sin recortar), solo
    con `canDictate` (sin `pending`) (RF-14).
  - En `init` y `onStart`, `refreshUsage(familyId)`.
- **`AssistantHistory.recent`** (dominio, puro): recorre los pares pregunta-respuesta del más
  reciente al más antiguo y añade mientras quepan 10 turnos y 4.000 caracteres (contenido
  recortado, como lo cuenta el backend); devuelve del más antiguo al más reciente. Las preguntas
  fallidas nunca están en `messages`, así que no entran (RF-08, CA-11).
- **UI.** `AssistantChatScreen` (con estado: ViewModel, dictado, `ON_START`) y `AssistantChatContent`
  (stateless): barra superior con atrás y título, cuota (`usageText` con plurales propios: «usos de IA hoy (preguntas y sugerencias)», T-10), lista perezosa de mensajes
  (`LazyColumn`, se desplaza al último al llegar uno), bajo cada respuesta las cifras (etiqueta,
  `MoneyFormat` del `amount`, «de» `limit` si viene y porcentaje con 1 decimal en la configuración
  regional), y abajo el campo con contador, «Dictar» y «Enviar», con `imePadding`. Con la
  conversación vacía: explicación, 4 ejemplos y el aviso de servicio externo (RF-11, RF-12). El
  campo no pide el foco al abrir. El indicador de espera es una burbuja del Asistente con
  «Pensando…».
- **Accesibilidad (CA-20).** Cada mensaje agrupa su contenido con una descripción que empieza por
  «Tú:» o «Asistente:»; la última respuesta usa `liveRegion = Polite` para anunciarse; las cifras
  forman parte del mismo nodo; botones con etiqueta y 48 dp.

## Módulos y componentes afectados

<!-- Si el proyecto está modularizado, identifica los módulos afectados, sus
responsabilidades y la dirección de sus dependencias. Respeta los límites
existentes y justifica cualquier módulo o dependencia nueva. Si no está
modularizado, describe las carpetas o componentes afectados sin introducir
modularización fuera del alcance; marca la tabla de módulos como No aplica. -->

| Módulo | Existe / nuevo | Responsabilidad y cambios | Dependencias afectadas |
| --- | --- | --- | --- |
| `app` | Existente | No modularizado; todos los cambios van aquí | Sin dependencias nuevas |

<!-- Distingue lo que se reutiliza, modifica o crea. Las rutas nuevas son propuestas.
Señala impacto sobre modelos, contratos o componentes compartidos. -->

| Componente o ruta | Acción | Cambio y responsabilidad | Requisito relacionado |
| --- | --- | --- | --- |
| `domain/assistant/Highlight.kt`, `HighlightsCalculator.kt` | Crear | Tipos de hallazgo y reglas puras (umbral, orden, máximo, vacío) | RF-01 a RF-04 |
| `domain/assistant/AssistantAnswer.kt` (`AssistantAnswer`, `AssistantFact`, `AssistantTurn`), `AssistantFailure.kt`, `AssistantRepository.kt`, `AssistantHistory.kt` | Crear | Modelo de la respuesta, fallos tipados, contrato y recorte del historial | RF-06 a RF-09 |
| `data/assistant/AssistantRemoteDataSource.kt` | Crear | `POST …/assistant/questions` con espera de 45 s; mapeo de `facts`, `usage` y errores | RF-06, RF-07, RF-09 |
| `data/assistant/AssistantRepositoryImpl.kt` | Crear | `Offline` sin llamar; actualiza la cuota compartida | RF-06, RF-09 |
| `domain/ai/AiSuggestionsRepository.kt`, `data/ai/AiSuggestionsRepositoryImpl.kt` | Modificar | `updateUsage(usage, mark)` y `markUsageExhausted(familyId, resetsAt, mark)` públicos, con la misma época: quien llama toma `usageMark()` antes de su petición (precisado en T-07) | RF-09 |
| `ui/ai/HighlightsViewModel.kt`, `HighlightsUiState.kt`, `HighlightsSection.kt` | Crear | Estado y sección de «Lo destacado del mes» (los textos van en `strings.xml` con los formatos de `MoneyFormat` y del dashboard; no hizo falta `HighlightsTexts.kt`) | RF-01 a RF-04 |
| `ui/ai/AiTabScreen.kt`, `AiTabContent.kt` | Modificar | Sección de hallazgos, botón «Preguntar al Asistente», `onOpenMovement` y `onOpenAssistant` | RF-01 a RF-05 |
| `ui/assistant/AssistantChatScreen.kt`, `AssistantChatContent.kt`, `AssistantChatViewModel.kt`, `AssistantChatUiState.kt`, `AssistantTexts.kt` | Crear | Chat, cifras, ejemplos, aviso, cuota y dictado | RF-05 a RF-14 |
| `ui/main/ManagementRoute.kt` (`AssistantRoute`), `AssistantPlaceholder.kt`, `MainViewModel.kt`, `MainScreen.kt` | Crear / modificar | Ruta (junto a las demás en `ManagementRoute.kt`), pantalla de respaldo para los tests de UI, `openAssistant()`, `managementBack`/`closeManagement`, montaje con clave y paso de `onOpenAssistant`/`onOpenMovement` a la pestaña | RF-05, RF-10 |
| `AppContainer.kt` | Modificar | Fuente y repositorio del Asistente (nada que vaciar en `onSessionEnded`) | RF-10 |
| `res/values/strings.xml` | Modificar | Textos de hallazgos y chat | Todos |
| `AGENTS.md`, `docs/ROADMAP.md`, `README.md` | Modificar | Documentación al cerrar | — |

## Datos y contratos

<!-- Completa solo lo aplicable. Si un punto no aplica, indica el motivo. -->

- **Modelos y contratos de entrada y salida:** `POST /families/:familyId/assistant/questions`
  (contrato §3.7, `508804a`). Cuerpo: `question` (recortada), `today` (`yyyy-MM-dd`) y `history`
  (`role` `USER`/`ASSISTANT`, `content`); se omite `history` si va vacío. Respuesta `200`:
  `answer`, `facts[]` (`label`, `amount` `Money`, `limit?`, `percentage?`, `from`, `to`, `type?`,
  `categoryId?`, `tagId?`, `paymentMethodId?`, `memberId?`) y `usage` (`limit`, `used`,
  `remaining`, `resetsAt`). Los ids se leen pero esta versión no los usa (las cifras no navegan).
  `percentage` se lee como texto decimal a `BigDecimal` (nunca `Double`).
- **Fallos (`AssistantFailure`):** `Offline`, `Network` (incluida la espera agotada), `ProviderUnavailable`
  (503), `UsageLimit(resetsAt)` (429), `InvalidQuestion` (400; no debería ocurrir porque la app
  valida y recorta), `InsufficientRole` (403 `FAMILY.NOT_A_MEMBER`/`INSUFFICIENT_ROLE`),
  `Unauthorized`, `InvalidData` (respuesta mal formada o `facts` con un `Money` inválido),
  `Unknown`.
- **Identificadores, relaciones y restricciones:** la pregunta es de la familia de la ruta; la
  cuota es de la persona (compartida entre familias, como hoy).
- **Origen de los datos mostrados y transformaciones:** hallazgos de los repositorios locales
  (movimientos, categorías, presupuestos) y la moneda de la cabecera; chat del backend. La app no
  recalcula cifras del chat; solo da formato.
- **Persistencia, consultas y actualizaciones:** nada nuevo en disco. La conversación vive en el
  ViewModel; la cuota en el flujo en memoria existente.
- **Convivencia entre datos locales y remotos:** los hallazgos usan la copia local con `isStale`
  como el dashboard; el chat siempre es remoto.
- **Compatibilidad y migraciones de datos existentes:** no aplica: no hay datos guardados nuevos.

## Estado, operaciones y errores

<!-- Cómo se implementan los comportamientos aprobados en la spec.
Referencia RF/CA y aplica las consideraciones relevantes de MOBILE_GUIDELINES.md. -->

- **Gestión del estado de interfaz y navegación:** `HighlightsUiState` y `AssistantChatUiState`
  en `StateFlow`; ruta `AssistantRoute` en memoria de `MainViewModel` (no se cambia de familia con
  ella abierta; se cierra si la familia desaparece, por el mecanismo existente).
- **Conservación y restauración del estado:** el ViewModel del chat sobrevive a la recreación
  (CA-15, CA-16); la posición de la lista con `rememberLazyListState` guardable; el resultado del
  dictado llega aunque la actividad se recree (lanzador de la 016). Tras terminar el proceso la
  ruta no existe y se vuelve a Inicio (como las demás).
- **Ejecución, concurrencia y cancelación de operaciones:** una pregunta a la vez (`pending`
  fijado antes de lanzar). Salir de la ruta limpia el ViewModel y cancela la petición; la
  respuesta no se aplica (CA de «cancelar»). Pasar a segundo plano no cancela.
- **Errores, reintentos y prevención de duplicados:** «Enviar» y los reintentos ignoran pulsaciones
  con `pending`; el reintento reenvía la última pregunta fallida con el historial actual. Un 429
  deja la cuota en 0 con `resetsAt` y bloquea el envío hasta la renovación (o hasta que
  `refreshUsage` diga otra cosa).
- **Otras consideraciones mobile aplicables y su solución:** teclado con `imePadding` y acción
  «Enviar» del teclado; texto grande: burbujas y cifras con varias líneas, campo con altura máxima
  y desplazamiento propio; privacidad: ni preguntas ni respuestas en logs (el `toString` de
  `AssistantAnswer` y `AssistantTurn` no incluye el texto).

## Dependencias y configuración

<!-- Librerías, servicios, permisos o configuración afectados. Verifica compatibilidad
con el proyecto y justifica las incorporaciones. No agregues dependencias por defecto. -->

- Sin dependencias ni permisos nuevos. El dictado reutiliza `RecognizerIntent` y las `<queries>`
  del manifiesto de la 016.
- Backend local con `AI_ASSISTANT_PROVIDER=fake` (predeterminado) para el desarrollo y las pruebas
  manuales; con `groq` o `gemini` para la prueba con IA real si la persona lo configura.

## Estrategia de validación

<!-- Una fila por criterio de la spec. Selecciona el método capaz de demostrarlo:
test unitario, integración, UI o prueba manual. No todos requieren todos los métodos.
Identifica tests existentes y separa los nuevos propuestos. Incluye regresiones relevantes.
Una captura aislada no demuestra persistencia ni ausencia de peticiones de red. -->

| Criterio | Método y test existente o propuesto | Entorno y datos necesarios | Evidencia prevista |
| --- | --- | --- | --- |
| CA-01 | Unitario `HighlightsCalculatorTest` (igual que `DashboardCalculator.comparison`) + manual | JVM; emulador con backend local | Test en verde; captura junto al dashboard |
| CA-02 | Unitario `HighlightsCalculatorTest` (umbral 20 %/5 %, base 0, otra moneda) | JVM | Test en verde |
| CA-03 | Unitario `HighlightsCalculatorTest` (excedido, 80 % exacto, monedas mezcladas) | JVM | Test en verde |
| CA-04 | Unitario (mayor y empate) + UI `AiTabContentTest` (tocar abre) + `MainViewModelTest` | JVM; instrumentado | Tests en verde |
| CA-05 | Unitario (orden y tope de 5) + UI (texto de dirección presente) | JVM; instrumentado | Tests en verde |
| CA-06 | Unitario (vacío) + UI (mensaje de vacío) | JVM; instrumentado | Tests en verde |
| CA-07 | Unitario `HighlightsViewModelTest` (sin conexión, sin llamadas a IA ni cuota) + manual en modo avión | JVM; emulador | Test en verde; nota manual |
| CA-08 | `MainViewModelTest` (ruta, bloqueo de familia, atrás) + UI | JVM; instrumentado | Tests en verde |
| CA-09 | `AssistantChatViewModelTest` (envío único con pulsaciones repetidas) + `AssistantRemoteDataSourceTest` (`ktor-client-mock`) + manual con `fake` | JVM; emulador y backend local | Tests en verde; captura |
| CA-10 | Remote/VM test con respuesta sin `facts` + manual | JVM; emulador | Tests en verde; captura y cuota −1 |
| CA-11 | `AssistantHistoryTest` (10 turnos, 4.000 caracteres, orden) + VM (fallidas fuera) + manual «¿y el mes pasado?» con IA real si está configurada | JVM; emulador | Tests en verde; nota manual |
| CA-12 | VM (cuota 0 bloquea; 429 devuelve la pregunta) + repositorio (cuota compartida a 0) | JVM | Tests en verde |
| CA-13 | VM y remote (503 sin gastar, reintento) | JVM | Tests en verde |
| CA-14 | Repositorio (`Offline` sin llamar, `MockEngine` sin peticiones) + VM | JVM | Tests en verde |
| CA-15 | UI instrumentado con `activityRule.scenario.recreate()` + VM (clave por apertura) + manual (segundo plano) | Instrumentado; emulador | Tests en verde; nota manual |
| CA-16 | VM con respuesta diferida y recreación (instrumentado) | Instrumentado | Test en verde |
| CA-17 | UI `AssistantChatContentTest` (explicación, ejemplos, aviso, ejemplo al campo sin envío) | Instrumentado | Test en verde |
| CA-18 | Manual con cuenta Integrante (`DEV_TEST2*`) | Emulador y backend local | Nota en `TASKS.md` |
| CA-19 | `MainViewModelTest`/`AppRootTest` (generación nueva → chat vacío) + manual | JVM; emulador | Tests en verde; nota |
| CA-20 | UI (descripciones «Tú»/«Asistente», `liveRegion`) + TalkBack con voz por la persona | Instrumentado; dispositivo | Test en verde; verificación de la persona |
| CA-21 | VM (dictado añade sin enviar, bloqueado con `pending`) + UI con `ActivityResultRegistry` de prueba (como `AiTextLifecycleTest`) + manual en el emulador | JVM; instrumentado; emulador | Tests en verde; nota (sin voz real: el micrófono del host no funcionó en la 016) |

**Comprobaciones de regresión:** suite JVM completa; instrumentados de `ui/ai` (pestaña, «Escribir
con IA», dictado, recibo), `ui/main` (rutas, barra inferior) y dashboard; `lintDebug`.

**Comandos verificados para compilar y ejecutar tests:** `./gradlew :app:assembleDebug`,
`./gradlew :app:testDebugUnitTest`, `./gradlew :app:lintDebug` y
`./gradlew :app:connectedDebugAndroidTest` (con emulador), como en `AGENTS.md`.

**Pruebas en dispositivo, emulador o simulador:** emulador con el backend local (`adb reverse`),
`AI_ASSISTANT_PROVIDER=fake` para el flujo completo y, si la persona lo configura, `groq`/`gemini`
para preguntas reales en español, encadenadas y por miembro; modo avión; giro y segundo plano con
una pregunta en curso; fuente máxima.

**Limitaciones del entorno:** el dictado con voz real y TalkBack con voz los prueba la persona en un
dispositivo (como en la 016 y la 017). La calidad de las respuestas con IA real depende del
proveedor que se configure; con `fake` solo se reconocen unas pocas preguntas.

<!-- Esta sección planifica la validación. Durante la implementación, registra
en TASKS.md o en el informe de validación acordado los resultados y evidencias
reales. Distingue pruebas ejecutadas, fallidas, no ejecutadas y bloqueadas.
Compilar o tener tests en verde no sustituye revisar los criterios de la spec. -->

## Orden de implementación

<!-- Etapas y dependencias principales. El desglose ejecutable se escribe en TASKS.md.
Incluye puntos de comprobación para avanzar con cambios pequeños. -->

1. **Hallazgos en el dominio:** `Highlight` y `HighlightsCalculator` con sus tests (CA-01 a CA-06).
2. **Hallazgos en la pestaña:** `HighlightsViewModel`, cambios en `AiTabScreen`/`AiTabContent` y
   apertura del detalle; tests de VM y UI. Comprobación: verlo en el emulador.
3. **Datos del Asistente:** dominio, fuente remota, repositorio y cuota compartida
   (`updateUsage`, `markUsageExhausted`); tests con `ktor-client-mock`.
4. **Ruta y ViewModel del chat:** `AssistantRoute`, `MainViewModel`, `AssistantHistory` y
   `AssistantChatViewModel` con sus tests.
5. **Pantalla del chat y dictado:** `AssistantChatScreen`/`Content`, montaje en `MainScreen`,
   accesibilidad; tests de UI y de recreación.
6. **Prueba manual de extremo a extremo** en el emulador con el backend local.
7. **Documentación y regresión completa:** `AGENTS.md`, `ROADMAP.md`, `README.md`; suites JVM e
   instrumentadas y lint.

## Riesgos y decisiones pendientes

<!-- Riesgos concretos de esta solución y cómo se resolverán, sin listas genéricas.
Escribe Ninguna en las decisiones pendientes cuando estén resueltas. -->

- **Riesgos y medidas acordadas:**
  - *Espera larga (~30 s) y espera del cliente:* el backend hace dos llamadas de hasta 15 s; la
    app espera 45 s para no cortar antes que el backend y trata la espera agotada como `Network`
    con «Reintentar».
  - *Cuota gastada sin ver la respuesta:* salir durante la espera puede gastar 1 en el backend
    (aceptado en la SPEC); al volver a la pestaña la cuota se refresca.
  - *Falsos `503` del filtro de cifras del backend* (títulos con números largos): se verá en la
    prueba con IA real; la app solo muestra el aviso con «Reintentar».
  - *Cálculo de hallazgos en cada cambio:* las listas del mes son pequeñas; se calcula fuera del
    hilo principal y solo al cambiar los datos.
  - *Zona horaria* distinta entre backend y dispositivo (nota de `BACKEND_GAPS.md`): informativa.
- **Decisiones pendientes:** ninguna. Confirmadas con la aprobación del plan (2026-12-12): «Gasto e ingreso del mes» como un solo hallazgo con los dos tipos; el campo
  deshabilitado mientras hay una pregunta en curso; espera del cliente de 45 s.

<!-- ANTES DE SOLICITAR APROBACIÓN
Comprueba que el plan cubre los requisitos, respeta las exclusiones, reutiliza
componentes verificados y permite demostrar todos los criterios de aceptación.
Resuelve dudas y marcadores pendientes. Si la spec cambió, revisa su impacto.
Tras aprobar el plan, deriva TASKS.md con IDs, dependencias, referencias a RF/CA
y comprobaciones. No marques una tarea terminada sin realizar su validación;
si está bloqueada, registra el motivo.
-->
