# TASKS: Asistente

**SPEC:** `docs/features/018-assistant/SPEC.md` (Aprobada)
**PLAN:** `docs/features/018-assistant/PLAN.md` (Aprobado)

<!-- Tareas de máx. 20-30 min, en orden de dependencia. Marcar [x] solo tras
ejecutar la validación y registrar en "Evidencia" el resultado real. Si una
tarea queda bloqueada, anotar el motivo en "Evidencia". -->

Rutas relativas a `app/src/main/java/com/rocioplata/familyfinaiapp/` salvo
indicación. Los tests JVM van en `app/src/test/…` y los de UI e instrumentados en
`app/src/androidTest/…`, en el mismo paquete que lo que prueban. «Tests de X»
significa `./gradlew :app:testDebugUnitTest --tests "*X"`; los instrumentados, con
`:app:connectedDebugAndroidTest` filtrado por clase o paquete.

**Dependencias externas:** backend local en `main` (PR 177, `508804a`) con
`AI_ASSISTANT_PROVIDER=fake` (predeterminado) para T-13; `groq` o `gemini` si la persona lo
configura para las preguntas reales; cuentas de prueba `DEV_TEST*` y `DEV_TEST2*` de
`local.properties` para CA-18 y CA-19.

**Estado (2026-12-12):** secciones «Lo destacado del mes» (T-01 a T-05) (cierre: `assembleDebug`, `testDebugUnitTest` 2109 tests y 0 fallos, `lintDebug` sin avisos nuevos, `connectedDebugAndroidTest` del paquete `ui` en el emulador Pixel_9 708 tests y 0 fallos) y «Datos del Asistente» (T-06, T-07; cierre: `assembleDebug`, `testDebugUnitTest` 2128 tests y 0 fallos, `lintDebug` sin avisos nuevos, `connectedDebugAndroidTest` del paquete `ui.ai` en el emulador Pixel_9 52 tests y 0 fallos) y «Chat» (T-08 a T-12; cierre: `assembleDebug`, `testDebugUnitTest` 2150 tests y 0 fallos, `lintDebug` sin avisos nuevos, `connectedDebugAndroidTest` del paquete `ui` en el emulador Pixel_9 722 tests con 1 fallo intermitente de `MovementFormContentTest.backWithTheDiscardDialogOpenKeepsEditing` —la ventana no recibió el foco en 10 s—, que pasa solo y al repetir la clase completa, 50 de 50) terminadas; sigue «Prueba en el emulador y cierre» (T-13, T-14).

**Autorización:** este documento no autoriza a implementar. Cada tarea empieza cuando
la persona lo pide.

## Lo destacado del mes

- [x] **T-01 · Tipos de hallazgo y totales del mes**
  - **Cubre:** RF-02, RF-04 · CA-01, CA-06 · **Depende de:** —
  - **Alcance:** `domain/assistant/Highlight.kt` (sellado: `BudgetExceeded`, `BudgetNear`, `MonthTotals`, `CategoryVariation`, `LargestExpense`) y `domain/assistant/HighlightsCalculator.kt` con la entrada (movimientos del mes y del anterior —este puede ser nulo—, presupuestos, categorías, moneda, `today`) y, por ahora, solo `MonthTotals` (gastos e ingresos del mes con `DashboardCalculator.comparison` de cada tipo; comparación nula si corresponde) y la lista vacía sin movimientos del mes.
  - **Validación:** tests de `HighlightsCalculatorTest`: mismos porcentajes que `DashboardCalculator.comparison` en el mes en curso (corte por día, incluido el 31 tras un mes de 30); sin mes anterior, con otra moneda o base 0 hay totales sin comparación; mes sin movimientos → lista vacía.
  - **Hecho cuando:** los tests pasan.
  - **Evidencia:** 2026-12-12. `domain/assistant/Highlight.kt` (sellado con los cinco tipos y `HighlightsInput`) y `HighlightsCalculator.highlights` con `MonthTotals`: solo si hay movimientos en el mes, con `DashboardCalculator.monthTotals` (monedas mezcladas → sin totales) y `DashboardCalculator.comparison` de cada tipo. `HighlightsCalculatorTest`: 5 tests, 0 fallos (mismas comparaciones que el dashboard con un gasto del anterior fuera del tramo; el 31 contra un mes de 30; sin mes anterior, otra moneda o base 0 sin comparación; mes vacío sin hallazgos; monedas mezcladas).

- [x] **T-02 · Variación por categoría**
  - **Cubre:** RF-02 · CA-02 · **Depende de:** T-01
  - **Alcance:** `CategoryVariation` en `HighlightsCalculator`: por categoría de gasto (activa o archivada) del día 1 a hoy en ambos meses con `variationOf`; relevante si `|variación| ≥ 20 %` y `|diferencia| > 5 %` del gasto del mes anterior en el mismo tramo; sin gasto anterior en la categoría o sin comparación válida del mes, no hay variación. Orden por mayor diferencia absoluta.
  - **Validación:** tests de `HighlightsCalculatorTest`: justo en 20 % y en 19,9 %; diferencia justo en el 5 % (no entra) y por encima; base 0; categoría archivada; otra moneda; dirección y `ChangeOutcome` (gasto que baja = favorable); orden.
  - **Hecho cuando:** los tests pasan.
  - **Evidencia:** 2026-12-12. `HighlightsCalculator.categoryVariations`: categorías de gasto (activas o archivadas) del día 1 a hoy en ambos meses con `variationOf` (gasto: bajar es favorable); relevante si el porcentaje redondeado es ≥ 20 en valor absoluto y la diferencia supera el 5 % del gasto anterior del tramo (comparación entera exacta); sin gasto anterior en la categoría, sin totales del mes o con el anterior en otra moneda, ninguna; orden por mayor diferencia. `HighlightsCalculatorTest`: 13 tests, 0 fallos (8 nuevos: 20,0 % entra y 19,9 % no; diferencia justo en el 5 % no entra y 1 más sí; base 0; archivada que baja a 0 = −100 % favorable; solo del día 1 a hoy; sin anterior u otra moneda; orden; ingresos fuera).

- [x] **T-03 · Presupuestos, mayor gasto, orden y máximo**
  - **Cubre:** RF-02, RF-03, RF-04 · CA-03, CA-04, CA-05, CA-06 · **Depende de:** T-02
  - **Alcance:** `BudgetExceeded`/`BudgetNear` desde `BudgetCalculator.overview` (con `MixedCurrencies` o `UnknownCurrency`, ninguno); `LargestExpense` (mayor monto; empate, `createdAt` más reciente; con título, categoría y día); orden fijo (excedidos, cerca, totales, variaciones, mayor gasto) y tope de 5; vacío si no hay movimientos del mes ni presupuestos excedidos o cerca.
  - **Validación:** tests de `HighlightsCalculatorTest`: excedido y 80 % exacto (cerca) con lo que queda o se excede; monedas mezcladas; mayor gasto y empate; más de 5 candidatos (orden y recorte); presupuesto excedido sin movimientos del mes no deja la lista vacía.
  - **Hecho cuando:** los tests pasan.
  - **Evidencia:** 2026-12-12. `budgetHighlights` con `BudgetCalculator.overview` (excedidos y cerca en el orden de las categorías; monedas mezcladas o sin presupuestos, ninguno), `largestExpense` (mayor monto, empate por `createdAt` más reciente, categoría nula si no está en la lista; solo con totales del mes), orden fijo y `MAX_HIGHLIGHTS = 5`. `HighlightsCalculatorTest`: 23 tests, 0 fallos (10 nuevos: excedido y 80 % con lo excedido y lo que queda; límite exacto = cerca; otra moneda y sin presupuestos; mayor gasto, empate, categoría desconocida y sin gastos; orden con recorte a 5; orden con pocos; mes vacío con presupuestos). Cambio respecto a la validación prevista: «presupuesto excedido sin movimientos del mes» no puede darse (sin gasto no hay excedido), así que se comprueba lo contrario: mes sin movimientos y con presupuestos → lista vacía (RF-04).

- [x] **T-04 · `HighlightsViewModel`**
  - **Cubre:** RF-01, RF-04 · CA-07 · **Depende de:** T-03
  - **Alcance:** `ui/ai/HighlightsViewModel.kt` y `HighlightsUiState.kt` (`Loading`, `Content(items, isStale)`, `Empty(isStale)`): combina movimientos del mes y del anterior, presupuestos del mes y categorías; calcula en `Dispatchers.Default`; mes desde `MovementDates.today()` y recalculado en `onStart`; refresca categorías, los dos meses y los presupuestos al iniciar, en `ON_START` y al recuperar conexión, sin vaciar lo que hay si falla. No toca `AiSuggestionsRepository`.
  - **Validación:** tests de `HighlightsViewModelTest` con los fakes de `ui/movements/Fakes.kt` (y uno de presupuestos): contenido desde la copia local sin conexión; `isStale`; vacío; un refresco fallido conserva el contenido; cambio de mes en `onStart`; ninguna llamada a IA ni a la cuota.
  - **Hecho cuando:** los tests pasan.
  - **Evidencia:** 2026-12-12. `ui/ai/HighlightsViewModel.kt` y `HighlightsUiState.kt`: combina movimientos del mes y del anterior, presupuestos del mes, categorías y los meses con descarga fallida con `flatMapLatest` sobre un `today` que se vuelve a leer en `onStart`; calcula con un `calculationDispatcher` (`Dispatchers.Default`; el de prueba en los tests); refresca los dos meses, los presupuestos y las categorías al iniciar, en `onStart` y al recuperar conexión, sin repetir una carga en curso; `NotAllowed` en movimientos → `onInsufficientRole`. El constructor no recibe el repositorio de IA, así que no puede gastar cuota (CA-07). Añadido respecto al PLAN: el estado `Unavailable` (sin copia local y con la descarga fallida, p. ej. el primer uso sin conexión), para no quedarse en «cargando». `HighlightsViewModelTest`: 8 tests, 0 fallos (copia local y refrescos de los dos meses, presupuestos y categorías; sin conexión con copia y `isStale`; vacío; cargando y no disponible; cambios de los repositorios sin recargar; `onStart` en otro mes; recuperar la conexión; sin permiso).

- [x] **T-05 · Sección en la pestaña «IA»**
  - **Cubre:** RF-01 a RF-05 · CA-04, CA-05, CA-06, CA-08 · **Depende de:** T-04
  - **Alcance:** `ui/ai/HighlightsTexts.kt` y `strings.xml` (frases y montos con `MoneyFormat`, texto de dirección «sube/baja/sin cambio» además del color `IncomeStrong`/`ExpenseStrong`, «Aún no hay nada destacado este mes», aviso de datos antiguos). `AiTabContent`: cuota, «Lo destacado del mes», botón «Preguntar al Asistente» (`onOpenAssistant`, sin ruta todavía: se conecta en T-09) y pendientes; el mayor gasto llama a `onOpenMovement(id)`. `AiTabScreen` crea `HighlightsViewModel` (clave `main-<generación>-highlights-<familia>-<activeFamilyInstance>-<moneda>`) y `MainScreen` pasa `openMovementDetail`.
  - **Validación:** instrumentado `AiTabContentTest` (nuevos casos): sección con hallazgos y orden; texto de dirección presente; vacío; tocar el mayor gasto llama al callback; el botón existe. Regresión de los casos existentes de la pestaña. Comprobación visual en el emulador.
  - **Hecho cuando:** los tests pasan y la sección se ve en el emulador.
  - **Evidencia:** 2026-12-12. `ui/ai/HighlightsSection.kt` (sección de la lista con título, cargando, no disponible, vacío, aviso de datos antiguos con `header_stale_data_banner` y una fila por hallazgo; las variaciones usan `VariationChip` del dashboard, ahora `internal`, con flecha, signo y descripción «Subió/Bajó … respecto del mes anterior»; solo el mayor gasto es tocable, con la acción «Ver movimiento»). `AiTabContent` pasa a una sola `LazyColumn` (cuota, lo destacado, «Preguntar al Asistente» si hay `onOpenAssistant`, pendientes); `AiTabScreen` crea `HighlightsViewModel` con la clave `main-<gen>-highlights-<familia>-<activeFamilyInstance>-<moneda>` y llama a su `onStart` en `ON_START`; `MainScreen` pasa `openMovementDetail`. El botón del Asistente aún no se muestra: se conecta en T-09. Textos en los recursos (no hay `HighlightsTexts.kt`: los formatos son los de `MoneyFormat` y del dashboard). `AiTabContentTest` en el emulador Pixel_9 (API 37): 13 tests, 0 fallos (8 anteriores y 5 nuevos: orden y textos con la dirección leída, solo el mayor gasto tocable y lo abre, vacío/cargando/no disponible/datos antiguos, botón del Asistente con y sin acción). Prueba en el emulador con el backend local y la cuenta de prueba: la pestaña «IA» muestra la cuota, «Lo destacado del mes» (gastos e ingresos del mes y el mayor gasto) y las pendientes; tocar el mayor gasto abre su detalle y atrás vuelve a la pestaña.

## Datos del Asistente

- [x] **T-06 · Dominio y fuente remota**
  - **Cubre:** RF-06, RF-07, RF-09 · CA-09, CA-10, CA-12, CA-13 · **Depende de:** —
  - **Alcance:** `domain/assistant/AssistantAnswer.kt` (`AssistantAnswer`, `AssistantFact`, `AssistantTurn`; `toString` sin texto), `AssistantFailure.kt`, `AssistantResult`. `data/assistant/AssistantRemoteDataSource.kt`: `POST …/assistant/questions` (cuerpo `question`, `today`, `history` omitido si vacío; 45 s de espera); `facts` con `Money` y `percentage` a `BigDecimal`; `usage`; errores `INVALID_QUESTION`, 403, 429 con `details.resetsAt`, 503, red y espera agotada; respuesta mal formada → `InvalidData`.
  - **Validación:** tests de `AssistantRemoteDataSourceTest` con `ktor-client-mock`: ruta, método y cuerpo (con y sin historial); respuesta con y sin `facts` (con `limit`, `percentage` negativo y nulos); cada error; reintento tras 401 de `SessionAuth`.
  - **Hecho cuando:** los tests pasan.
  - **Evidencia:** 2026-12-12. `domain/assistant/AssistantAnswer.kt` (`AssistantAnswer`, `AssistantFact`, `AssistantRole`, `AssistantTurn`; los `toString` no incluyen texto) y `AssistantFailure.kt` (`AssistantFailure` y `AssistantResult`). `data/assistant/AssistantRemoteDataSource.kt`: `POST …/families/:id/assistant/questions` con `question`, `today` y `history` solo si no está vacío; espera de 45 s; `percentage` se lee del texto del número JSON a `BigDecimal` (nunca `Double`); un `type` desconocido queda nulo sin invalidar la cifra; una cifra con moneda, fecha o porcentaje inválidos, `answer` vacío o `usage` mal formado → `InvalidData`; 400 → `InvalidQuestion`, 403 → `InsufficientRole`, 429 → `UsageLimit(resetsAt)`, 503 → `ProviderUnavailable`, red y espera agotada → `Network`; relanza la cancelación. `AssistantRemoteDataSourceTest`: 10 tests, 0 fallos (ruta, método, Bearer y cuerpo sin historial; historial en orden; sin cifras y sin el campo `facts`; cifras con `limit`, porcentaje positivo, negativo y nulo y tipo nulo; 7 respuestas mal formadas; cada error, red y espera agotada; cancelación; renovación tras 401 con el mismo cuerpo; `toString` sin texto).

- [x] **T-07 · Repositorio y cuota compartida**
  - **Cubre:** RF-06, RF-09 · CA-12, CA-14 · **Depende de:** T-06
  - **Alcance:** `domain/assistant/AssistantRepository.kt` y `data/assistant/AssistantRepositoryImpl.kt` (sin conexión `Offline` sin llamar; nada guardado). `AiSuggestionsRepository`/`…Impl`: `updateUsage(usage)` y `markUsageExhausted(familyId, resetsAt)` públicos, con la época de sesión. El repositorio del Asistente los llama tras un `200` y un 429. `AppContainer` los crea.
  - **Validación:** tests de `AssistantRepositoryImplTest` (sin conexión no llama; `200` actualiza la cuota compartida; 429 la deja en 0 con `resetsAt`; 503 no la toca) y de `AiSuggestionsRepositoryImplTest` (las dos operaciones nuevas y que una sesión terminada no las aplique).
  - **Hecho cuando:** los tests pasan.
  - **Evidencia:** 2026-12-12. `domain/assistant/AssistantRepository.kt` y `data/assistant/AssistantRepositoryImpl.kt`: sin conexión `Offline` sin llamar; no guarda nada; tras un `200` fija la cuota compartida y tras un 429 la deja agotada. `AiSuggestionsRepository` gana `usageMark()`, `updateUsage(usage, mark)` y `markUsageExhausted(familyId, resetsAt, mark)`: la marca es la época de sesión tomada antes de la petición, así que lo que llega tras `clear()` se descarta (precisión sobre el PLAN, anotada en él). `AppContainer.assistantRepository` lo crea (nada que vaciar en `onSessionEnded`). Los fakes de `AiTabViewModelTest`, `AiTextViewModelTest` y `AiTextLifecycleTest` implementan las tres operaciones. `AssistantRepositoryImplTest` (con el repositorio real de la IA sobre un backend simulado): 5 tests, 0 fallos (sin conexión no llama; `200` actualiza la cuota compartida; 429 la deja en 0 con `resetsAt`; 503 no la toca; respuesta tras terminar la sesión no la fija). `AiSuggestionsRepositoryImplTest`: 22 tests, 0 fallos (4 nuevos: `updateUsage` sin llamar; agotar con cuota conocida sin llamar; sin hora conserva la conocida y sin cuota la consulta; con la marca de una sesión terminada no se aplica).

## Chat

- [x] **T-08 · Historial y ViewModel del chat**
  - **Cubre:** RF-06 a RF-11, RF-14 · CA-09 a CA-17, CA-21 · **Depende de:** T-07
  - **Alcance:** `domain/assistant/AssistantHistory.kt` (`recent`: pares más recientes que quepan en 10 turnos y 4.000 caracteres, en orden cronológico). `ui/assistant/AssistantChatViewModel.kt` y `AssistantChatUiState.kt`: `messages`, `input`, `pending` fijado antes de lanzar, campo vaciado y deshabilitado durante la espera, éxito añade la respuesta, fallo devuelve la pregunta al campo con aviso y «Reintentar» (`Network`/`ProviderUnavailable`), `UsageLimit`, `Offline`, rol → `onInsufficientRole`; `onExample` reemplaza el campo; `onDictationResult` como en `AiTextViewModel`; `refreshUsage` en `init` y `onStart`; `canSend`/`canDictate`.
  - **Validación:** tests de `AssistantHistoryTest` (límites exactos, orden, conversación vacía) y de `AssistantChatViewModelTest`: envío único con pulsaciones repetidas; vacío y 501 caracteres no envían; respuesta sin `facts`; cada fallo (pregunta de vuelta al campo y fuera del historial); reintento; cuota 0 bloquea; dictado añade sin enviar y se ignora con `pending`; ejemplo al campo.
  - **Hecho cuando:** los tests pasan.
  - **Evidencia:** 2026-12-12. `domain/assistant/AssistantHistory.kt` (`recent`: pares enteros pregunta-respuesta del más reciente hacia atrás mientras quepan 10 turnos y 4.000 caracteres contados y enviados recortados; corta en el primer par que no cabe; orden cronológico). `ui/assistant/AssistantChatUiState.kt` (`ChatMessage` `User`/`Assistant` con id estable, `AssistantChatNotice` con `canRetry` para red y servicio, `canSend`/`canDictate`; `toString` sin texto) y `AssistantChatViewModel.kt`: `send` fija `pending`, añade la pregunta y vacía el campo con `compareAndSet` antes de lanzar; el historial se calcula antes de añadir la pregunta; éxito añade la respuesta; fallo quita la pregunta y la devuelve al campo con su aviso (también si la corrutina se cancela); `InsufficientRole` → `onInsufficientRole`; `retry` vuelve a enviar el campo; el campo no cambia con una pregunta en curso; `onExample` reemplaza; `onDictationResult` como `AiTextViewModel`; cuota del flujo compartido, recargada en `init`, `onStart` y al recuperar la conexión (desconocida no bloquea, como en «Escribir con IA»). Fakes compartidos en `test/…/ui/assistant/AssistantFakes.kt`. `AssistantHistoryTest`: 6 tests y `AssistantChatViewModelTest`: 12 tests, 0 fallos (vacía, entera, más de 10 turnos, 4.000 justos y 4.001, recorte, corte sin saltar; envío único con pulsaciones repetidas y campo bloqueado; vacío y 501 no envían, 500 sí; contexto del par anterior; 8 fallos con la pregunta de vuelta y fuera del historial; reintento; rol; cuota 0 y 429; cuota desconocida; ejemplo; dictado y su bloqueo; `onStart` y reconexión).

- [x] **T-09 · Ruta del chat**
  - **Cubre:** RF-05, RF-10 · CA-08, CA-15, CA-19 · **Depende de:** T-08
  - **Alcance:** `ui/main/AssistantRoute.kt` (`data object`, ligada a la familia activa). `MainViewModel`: `openAssistant()`, `managementBack`/`closeManagement` la cierran y vuelven a la pestaña «IA». `MainScreen`: montaje con clave `main-<generación>-assistant-<familia>-<managementRouteInstance>` y `onOpenAssistant` de la pestaña.
  - **Validación:** tests de `MainViewModelTest`: abrir, no cambiar de familia con ella abierta, atrás a la pestaña «IA», cierre si la familia desaparece, clave nueva en cada apertura y con otra generación de sesión.
  - **Hecho cuando:** los tests pasan.
  - **Evidencia:** 2026-12-12. `ui/main/ManagementRoute.kt`: `AssistantRoute` (`data object`, ligada a la familia activa como las demás). `MainViewModel.openAssistant()` (solo sin otra ruta abierta y con familias); `managementBack` y `closeManagement` la cierran y la pestaña seleccionada («IA») no cambia. `MainScreen` pasa `onOpenAssistant` a la pestaña y monta `AssistantPlaceholder` (barra con atrás y título) hasta que T-10 monte la pantalla real. La clave del ViewModel del chat será `main-<generación>-assistant-<familia>-<managementRouteInstance>`: la instancia sube en cada apertura y el prefijo `main-<generación>` lo pone `AppRoot`, que además rehace `MainScreen` con cada sesión. `MainViewModelTest`: 109 tests, 0 fallos (4 nuevos: abrir ligado a la familia activa, sin cambiar de familia ni abrir otra ruta encima y atrás a la pestaña «IA»; otra instancia en cada apertura; cierre si la familia desaparece; sin familias no se abre).

- [x] **T-10 · Pantalla del chat**
  - **Cubre:** RF-05 a RF-12 · CA-09, CA-10, CA-12, CA-13, CA-17, CA-20 · **Depende de:** T-09
  - **Alcance:** `ui/assistant/AssistantTexts.kt`, `strings.xml`, `AssistantChatContent.kt` (stateless: barra con atrás, cuota con `usageText`, `LazyColumn` de mensajes con desplazamiento al último, cifras bajo cada respuesta, burbuja «Pensando…», vacío con explicación, 4 ejemplos y aviso de servicio externo, campo con contador, «Enviar» e `imePadding`, sin foco automático; accesibilidad «Tú:»/«Asistente:» y `liveRegion` en la última respuesta) y `AssistantChatScreen.kt` (ViewModel, `ON_START`, avisos).
  - **Validación:** instrumentado `AssistantChatContentTest`: vacío (explicación, ejemplos, aviso; ejemplo al campo sin envío); conversación con cifras (monto, límite y porcentaje formateados); indicador y campo deshabilitado con `pending`; envío bloqueado con cuota 0; descripciones de accesibilidad. Comprobación visual con fuente máxima.
  - **Hecho cuando:** los tests pasan.
  - **Evidencia:** 2026-12-12. `ui/assistant/AssistantTexts.kt` (los 4 ejemplos, mensajes de los fallos y `factValueText`: monto, «de» el límite y porcentaje con `formatPercent` y su signo «−»), textos en `strings.xml` (la cuota del chat dice «usos de IA hoy (preguntas y sugerencias)»: `usageText` acepta ahora sus plurales), `AssistantChatContent.kt` (stateless: barra con atrás, cuota con `liveRegion`, `LazyColumn` que sigue al último mensaje solo cuando llega uno nuevo —el número ya seguido se guarda, así que al recrear no salta—, vacío con explicación, ejemplos y aviso de servicio externo, burbujas «Tú:»/«Asistente:» con las cifras en el mismo nodo y `liveRegion` en la última respuesta, «Pensando…», campo con contador, envío por botón o teclado, `imePadding`, sin foco automático) y `AssistantChatScreen.kt` (ViewModel con la clave de la ruta y `onStart`). `MainScreen` monta la pantalla en `AssistantRoute`; `TestMainHost` usa `AssistantPlaceholder`. `AssistantChatContentTest` en el emulador Pixel_9: 9 tests, 0 fallos (vacío con ejemplos y aviso, campo sin foco y ejemplo sin enviar; cifras con monto, límite y porcentaje; respuesta sin cifras; espera con indicador y campo, enviar y dictar deshabilitados; cuota 0 con la renovación; enviar con botón y teclado y contador; dictar solo si está disponible; aviso con «Reintentar»; atrás). En el emulador, con el backend local y la cuenta de prueba: «Preguntar al Asistente» abre el chat vacío; un ejemplo pasa al campo y al enviarlo llega la respuesta con su cifra y la cuota baja de 25 a 24; con fuente al 200 % la conversación se lee completa. De esa prueba salieron dos correcciones: la burbuja propia pasó a `primary`/`onPrimary` por contraste y la descripción para TalkBack ya no lee «..» tras una respuesta que acaba en punto.

- [x] **T-11 · Dictar en el chat**
  - **Cubre:** RF-14 · CA-21 · **Depende de:** T-10
  - **Alcance:** `AssistantChatScreen`: `rememberDictateAction` e `isSpeechRecognitionAvailable` (recalculado en `ON_START`) de `ui/ai/VoiceDictation.kt`; botón «Dictar» en el campo solo si está disponible y sin `pending`; avisos «No se entendió…».
  - **Validación:** instrumentado nuevo `AssistantChatLifecycleTest` con un `ActivityResultRegistry` de prueba (como `AiTextLifecycleTest`): el resultado se añade al campo sin enviar, también tras recrear la actividad; botón oculto sin reconocimiento de voz.
  - **Hecho cuando:** los tests pasan.
  - **Evidencia:** 2026-12-12. `AssistantChatScreen`: `isSpeechRecognitionAvailable` (recalculado en `ON_START`) y `rememberDictateAction` de `ui/ai/VoiceDictation.kt`, que ahora aceptan un texto de ayuda propio (`RecognizeSpeech(prompt)`; «Escribir con IA» conserva «Di el gasto o el ingreso» y el chat usa «Di tu pregunta»). El botón «Dictar» está en el campo solo si hay reconocimiento de voz y se deshabilita con una pregunta en curso; con él, el aviso de privacidad habla de la voz. Avisos «Se añadió lo dictado.» y «No se entendió…» como en la 016. Nuevo `AssistantChatLifecycleTest` con un `ActivityResultRegistry` de prueba (3 casos de dictado: se añade al campo sin enviar; con el diálogo abierto, recrear y terminar de dictar lo añade; sin reconocimiento no hay botón) y `AssistantChatContentTest` (`dictar_soloSiEstaDisponible` y botón deshabilitado con pregunta en curso): en verde. En el emulador con el backend local: el chat muestra «Dictar», abre el diálogo de voz del sistema con «Di tu pregunta» y cancelarlo no cambia nada (el emulador no tiene micrófono para dictar de verdad).

- [x] **T-12 · Recreación y pregunta en curso**
  - **Cubre:** RF-10 · CA-15, CA-16 · **Depende de:** T-10
  - **Alcance:** comprobar (y corregir si falla) que la conversación, el campo, la posición de la lista y la pregunta en curso sobreviven a `activityRule.scenario.recreate()`, y que la respuesta llega una sola vez.
  - **Validación:** casos en `AssistantChatLifecycleTest` con un repositorio falso que responde con retraso.
  - **Hecho cuando:** los tests pasan.
  - **Evidencia:** 2026-12-12. Comprobado con `AssistantChatLifecycleTest` (ViewModel real y repositorios falsos, `activityRule.scenario.recreate()`): con 12 mensajes que no caben en la pantalla, lo escrito en el campo y la lista subida al primer mensaje, al recrear se conservan la conversación, el campo y la posición (la lista no salta al final porque `FollowLatest` guarda con `rememberSaveable` cuántos mensajes ya siguió); con una pregunta en curso que responde con retraso, el indicador sigue tras recrear y la respuesta llega una sola vez, con una sola llamada al backend. Correcciones que salieron de estos casos: las etiquetas de prueba de las burbujas iban después de `clearAndSetSemantics` y se perdían (ahora van antes, como en el dashboard), y el `@After` cierra el teclado con el controlador de inserciones de la ventana actual porque `Espresso.closeSoftKeyboard()` busca la raíz de la actividad anterior tras recrear. Paquete `ui.assistant` en el emulador Pixel_9: 14 tests, 0 fallos (9 de `AssistantChatContentTest` y 5 de `AssistantChatLifecycleTest`).

## Prueba en el emulador y cierre

- [ ] **T-13 · Prueba manual de extremo a extremo**
  - **Cubre:** todos los RF · CA-01, CA-04, CA-07 a CA-19, CA-21 · **Depende de:** T-05, T-11, T-12
  - **Alcance:** emulador con el backend local (`scripts/dev-reverse.sh`) y `AI_ASSISTANT_PROVIDER=fake`: hallazgos frente al dashboard y Presupuestos; abrir el mayor gasto; sin conexión; chat con preguntas del `fake` (con y sin cifras), cuota que baja, modo avión, giro y segundo plano con una pregunta en curso, salir y volver (vacío), cuenta Integrante, cerrar sesión y entrar con otra cuenta, fuente máxima, dictado (sin voz real). Si la persona configura `groq`/`gemini`: preguntas encadenadas, por miembro y una que no se puede responder.
  - **Validación:** pasos y resultado de cada criterio anotados aquí, con capturas.
  - **Hecho cuando:** cada criterio tiene su resultado anotado (verificado o con el motivo por el que no).
  - **Evidencia:** —

- [ ] **T-14 · Documentación y regresión completa**
  - **Cubre:** — · **Depende de:** T-13
  - **Alcance:** `AGENTS.md` (arquitectura del Asistente y de los hallazgos), `docs/ROADMAP.md` (estado de la 18), `README.md` si describe las funcionalidades; estado final de este documento.
  - **Validación:** `./gradlew :app:assembleDebug :app:testDebugUnitTest :app:lintDebug` y `./gradlew :app:connectedDebugAndroidTest` en el emulador.
  - **Hecho cuando:** todo pasa (o los fallos quedan anotados con su análisis) y la documentación coincide con lo implementado.
  - **Evidencia:** —

## Criterios y tareas

| Criterio | Tareas |
| --- | --- |
| CA-01 | T-01, T-13 |
| CA-02 | T-02 |
| CA-03 | T-03 |
| CA-04 | T-03, T-05, T-13 |
| CA-05 | T-03, T-05 |
| CA-06 | T-01, T-03, T-05 |
| CA-07 | T-04, T-13 |
| CA-08 | T-05, T-09, T-13 |
| CA-09 | T-06, T-08, T-10, T-13 |
| CA-10 | T-06, T-08, T-10, T-13 |
| CA-11 | T-08, T-13 |
| CA-12 | T-06, T-07, T-08, T-10 |
| CA-13 | T-06, T-08, T-10 |
| CA-14 | T-07, T-08, T-13 |
| CA-15 | T-09, T-12, T-13 |
| CA-16 | T-12 |
| CA-17 | T-08, T-10 |
| CA-18 | T-13 |
| CA-19 | T-09, T-13 |
| CA-20 | T-10 (TalkBack con voz: la persona) |
| CA-21 | T-08, T-11, T-13 (voz real: la persona) |
