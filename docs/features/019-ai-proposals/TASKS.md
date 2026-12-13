# TASKS: Bandeja de propuestas

**SPEC:** `docs/features/019-ai-proposals/SPEC.md` (Aprobada)
**PLAN:** `docs/features/019-ai-proposals/PLAN.md` (Aprobado)

<!-- Tareas de máx. 20-30 min, en orden de dependencia. Marcar [x] solo tras
ejecutar la validación y registrar en "Evidencia" el resultado real. Si una
tarea queda bloqueada, anotar el motivo en "Evidencia". -->

Rutas relativas a `app/src/main/java/com/rocioplata/familyfinaiapp/` salvo
indicación. Los tests JVM van en `app/src/test/…` y los de UI e instrumentados en
`app/src/androidTest/…`, en el mismo paquete que lo que prueban. «Tests de X»
significa `./gradlew :app:testDebugUnitTest --tests "*X"`; los instrumentados, con
`:app:connectedDebugAndroidTest` filtrado por clase o paquete.

**Dependencias externas:** backend local en `main` para T-15 (sin endpoints nuevos); cuentas de prueba
`DEV_TEST*` y `DEV_TEST2*` de `local.properties` para CA-06 y CA-13; 4 meses de movimientos sembrados
desde la app o el backend local.

**Estado (2026-12-13):** sección «Cálculo» (T-01 a T-04) terminada (cierre: `assembleDebug`, `testDebugUnitTest` 2184 tests y 0 fallos, `lintDebug` sin avisos). Sin instrumentados en esta sección: la frase de la proyección se prueba en T-08. Sección «Descartes» (T-05, T-06) terminada (cierre: `assembleDebug`, `testDebugUnitTest` 2193 tests y 0 fallos, `lintDebug` sin avisos). Sección «Pestaña» (T-07, T-08) terminada (cierre: `assembleDebug`, `testDebugUnitTest` 2205 tests y 0 fallos, `lintDebug` sin avisos, `connectedDebugAndroidTest` del paquete `ui` en el emulador Pixel_9 728 tests y 0 fallos). Sección «Recurrente» (T-09) terminada (cierre: `assembleDebug`, `testDebugUnitTest` 2213 tests y 0 fallos, `lintDebug` sin avisos, `MovementFormContentTest` en el emulador 51 tests y 0 fallos). Sección «Revisión de presupuestos» (T-10, T-11) terminada (cierre: `assembleDebug`, `testDebugUnitTest` 2231 tests y 0 fallos, `lintDebug` sin avisos, `connectedDebugAndroidTest` del paquete `ui` en el emulador Pixel_9 736 tests y 0 fallos). Sección «Revisión de movimientos» (T-12, T-13) terminada (cierre: `assembleDebug`, `testDebugUnitTest` 2245 tests y 0 fallos, `lintDebug` sin avisos, `connectedDebugAndroidTest` del paquete `ui` en el emulador Pixel_9 741 tests y 0 fallos).

**Autorización:** este documento no autoriza a implementar. Cada tarea empieza cuando
la persona lo pide.

## Cálculo

- [x] **T-01 · Concepto normalizado y recurrente que falta**
  - **Cubre:** RF-07 · CA-02, CA-03 · **Depende de:** —
  - **Alcance:** `domain/proposals/ConceptKey.kt` (recorte, espacios colapsados, minúsculas `Locale.ROOT`, sin diacríticos con `Normalizer` NFD); `domain/proposals/Proposal.kt` (sellado, con `key` estable) con `MissingRecurring` (concepto original, categoría, etiqueta, medio, último monto, día habitual); `domain/proposals/ProposalsCalculator.kt` con la entrada (hoy, mes en curso y 3 anteriores, presupuestos del mes y del siguiente, categorías, medios, moneda, descartadas) y, por ahora, solo los recurrentes: (concepto, categoría) en cada uno de los 3 meses, montos a ±10 % del más reciente, día habitual = mayor día con tope en la longitud del mes, falta si no hay gasto con ese concepto este mes (en cualquier categoría) y `hoy > habitual + 3`; solo moneda de la familia; `null` si falta algún mes; orden por día habitual.
  - **Validación:** tests de `ConceptKeyTest` (mayúsculas, tildes, espacios) y `ProposalsCalculatorTest`: caso de CA-02 (día 9 sí, día 8 no); 2 de 3 meses; +15 % y justo 10 %; ya registrado en otra categoría; otra moneda ignorada; tope del día habitual en un mes corto; mes faltante → `null`; clave `recurring|…|<mes>`.
  - **Hecho cuando:** los tests pasan.
  - **Evidencia:** 2026-12-13. `domain/proposals/ConceptKey.kt` (recorte, espacios colapsados, NFD sin marcas, minúsculas `Locale.ROOT`), `Proposal.kt` (sellado con `key`: `MissingRecurring`, `BudgetPlan`, `Recategorize`; `ProposalsInput` con los 3 meses anteriores obligatorios) y `ProposalsCalculator.kt`. Recurrente: (concepto, categoría) en los 3 meses, montos a ±10 % del más reciente con aritmética entera, día habitual = mayor día con tope en el mes en curso, falta si este mes no hay gasto con ese concepto en ninguna categoría y `hoy > habitual + 3`; solo moneda de la familia (sin moneda de la familia, ninguna propuesta); categoría desconocida → sin propuesta. Cambio respecto al PLAN: la entrada no lleva los medios de pago, porque el formulario ya decide si el medio sigue activo (T-09); y el cálculo no devuelve `null` con meses faltantes: lo decide el ViewModel (T-07), que solo calcula con los 4 meses cargados. `ConceptKeyTest`: 3 tests, 0 fallos. `ProposalsCalculatorTest` (recurrente): 9 tests, 0 fallos (CA-02 día 8 no y día 9 sí; datos del último; 2 de 3 meses; +15 % y justo 10 %; ya registrado en otra categoría; otra moneda; tope en febrero; orden; sin moneda de la familia).

- [x] **T-02 · Propuesta de presupuestos**
  - **Cubre:** RF-09 · CA-05 · **Depende de:** T-01
  - **Alcance:** `BudgetPlan(month, items)` en `ProposalsCalculator`: mes destino (en curso cargado y vacío; si no, el siguiente cargado y vacío cuando faltan 7 días o menos; ambos con `BudgetMonths.isEditable`); categorías de gasto activas con gasto en al menos 2 de los 3 meses anteriores; límite `ceil(suma / 3)` redondeado hacia arriba a 2 cifras significativas en la unidad menor; sin categorías, sin propuesta; clave `budgets|<mes>`.
  - **Validación:** tests de `ProposalsCalculatorTest`: 300.000/310.000/345.000 → 320.000; un solo mes con gasto → fuera; categoría archivada fuera; mes en curso con presupuestos y día 23 de 31 (no) frente a día 25 (siguiente); presupuestos aún no cargados → sin propuesta; USD en centavos; montos menores de 100.
  - **Hecho cuando:** los tests pasan.
  - **Evidencia:** 2026-12-13. `BudgetPlan` en `ProposalsCalculator`: mes destino en curso si su lista está cargada y vacía; si no, el siguiente cargado y vacío cuando faltan 7 días o menos (ambos con `BudgetMonths.isEditable`); sin datos del mes en curso, ninguna. Categorías de gasto activas con gasto en al menos 2 de los 3 meses; `proposedLimit`: promedio con techo y `BigDecimal.round(MathContext(2, CEILING))`. `ProposalsCalculatorTest` (presupuestos): 6 tests, 0 fallos (300.000/310.000/345.000 → 320.000 y la de un solo mes fuera; mes sin gasto cuenta 0; archivada e ingresos fuera; día 23 no y 24 sí con 31 días; sin datos del mes en curso o del siguiente; redondeos: USD 318,45 → 320,00, montos pequeños y 995.334 → 1.000.000).

- [x] **T-03 · Ordenar categorías, orden y descartes**
  - **Cubre:** RF-03, RF-05, RF-12 · CA-07, CA-08, CA-09, CA-11 · **Depende de:** T-02
  - **Alcance:** `Recategorize(concept, type, target, targetTagId, movements, habitualCount)`: 4 meses agrupados por (concepto, tipo), al menos 4 movimientos, habitual con ≥ 75 % y activa, al menos 1 fuera; etiqueta destino la más frecuente de la habitual si está activa (empate: la del más reciente). Orden final: recurrentes, presupuestos, ordenar (más movimientos afectados primero). Se filtran las claves descartadas. Clave `recategorize|<concepto>|<tipo>|<destino>`.
  - **Validación:** tests de `ProposalsCalculatorTest`: 12 + 3 «Uber» (CA-07); 60/40 y habitual archivada (CA-08); etiqueta destino (activa, archivada, empate); orden de los tres tipos; una descartada no sale y otra de otro mes u otro concepto sí; sin propuestas → lista vacía.
  - **Hecho cuando:** los tests pasan.
  - **Evidencia:** 2026-12-13. `Recategorize` en `ProposalsCalculator`: los 4 meses por (concepto, tipo), al menos 4 movimientos, habitual con ≥ 75 % (comparación entera) y activa, al menos 1 fuera, ordenados del más reciente al más antiguo; etiqueta destino la más frecuente (contando «sin etiqueta») con empate por el más reciente y solo si está activa. Orden final recurrentes, presupuestos y ordenar por movimientos afectados; las descartadas se filtran. `ProposalsCalculatorTest` (ordenar, orden y descartes): 10 tests, 0 fallos (12 + 3 «Uber» con etiqueta y orden de los movidos; 60/40; justo 75 % sí y 3 movimientos no; habitual archivada; etiqueta archivada o mayoría sin etiqueta; empate de etiquetas; gastos e ingresos separados; orden de los tres tipos; descartada no sale y otra sí; lista vacía). Total de la clase: 25 tests, 0 fallos.

- [x] **T-04 · Proyección en «Lo destacado»**
  - **Cubre:** RF-14, RF-15 · CA-10 · **Depende de:** —
  - **Alcance:** `Highlight.BudgetProjected(category, spent, limit, projected, reachDay)` en `domain/assistant/Highlight.kt`; en `HighlightsCalculator`, para filas `WITHIN` desde el día 7: `projected = ceil(spent × díasDelMes / hoy)` y, si supera el límite, `reachDay = ceil(limit × hoy / spent)`; orden tras «cerca», por `reachDay`; tope de 5 sin cambios.
  - **Validación:** tests de `HighlightsCalculatorTest`: CA-10 (día 10 → día 25 y 180.000; día 5 → nada; día 7 sí); «cerca» no se repite; gasto 0 sin proyección; orden con excedidos y cerca; recorte a 5. Regresión del resto de la clase.
  - **Hecho cuando:** los tests pasan.
  - **Evidencia:** 2026-12-13. `Highlight.BudgetProjected` y `HighlightsCalculator.projection`: filas `WITHIN` desde el día 7 con gasto, `projected = ceil(gastado × díasDelMes / hoy)` y, si supera el límite, `reachDay = ceil(límite × hoy / gastado)`; van tras «cerca», por `reachDay`, con el tope de 5. Adelantado de T-08 para que la pestaña compile (el `when` de `HighlightsSection` es exhaustivo): la frase «A este ritmo, «X» superará su presupuesto alrededor del día N» con lo proyectado, el límite y lo gastado (`strings.xml`); su test instrumentado sigue en T-08. `HighlightsCalculatorTest`: 29 tests, 0 fallos (6 nuevos: CA-10 día 10 → 180.000 y día 25; días 5 y 6 no, día 7 sí con 257.143 y día 18; alcanzar el límite sin superarlo no; «cerca» y excedido no se repiten; sin gasto no; orden excedido, cerca, proyecciones por día y recorte a 5). Regresión: `HighlightsViewModelTest` 8 tests, 0 fallos.

## Descartes

- [x] **T-05 · Repositorio de descartes**
  - **Cubre:** RF-05 · CA-09 · **Depende de:** —
  - **Alcance:** `domain/proposals/ProposalDismissalsRepository.kt` (`dismissed(familyId)`, `dismiss(familyId, key)`, `clear()`, `retainFamilies(ids)`) y `data/proposals/ProposalDismissalsRepositoryImpl.kt`: DataStore con una clave por `<userId>_<familyId>` (usuario de `SessionProvider`), entradas `<sha256(clave)>@<díaEpoch>`, se olvidan las de más de 183 días al leer y al escribir; entrada ilegible ignorada.
  - **Validación:** tests de `ProposalDismissalsRepositoryImplTest` (DataStore en archivo temporal, como `PaymentMethodsLocalDataSourceTest`): persistencia entre instancias; separación por usuario y familia; caducidad; el archivo no contiene la clave en claro; `clear`; `retainFamilies`; entrada ilegible.
  - **Hecho cuando:** los tests pasan.
  - **Evidencia:** 2026-12-13. `domain/proposals/ProposalDismissalsRepository.kt` (contrato y `DismissedProposals`: huellas SHA-256 en hexadecimal con `key in descartadas`; `ProposalsInput.dismissed` pasa a ser `DismissedProposals` en vez de un conjunto de claves, así el cálculo compara sin conocer las claves en claro) y `data/proposals/ProposalDismissalsRepositoryImpl.kt`: `stringSet` por `dismissed_<usuario>_<familia>` con `<huella>@<día epoch>`, usuario de `SessionProvider` (sin sesión: nada descartado y no guarda), vigencia de 183 días (se ignoran al leer y se borran al escribir), entradas mal formadas ignoradas, `retainFamilies` por el último segmento de la clave (ids UUID sin «_»). `ProposalDismissalsRepositoryImplTest`: 9 tests, 0 fallos (persistencia en otra instancia sobre el mismo archivo; separación por usuario y familia; sin sesión; día 183 sí y 184 no; borrado al escribir; el archivo no contiene «netflix» y sí la huella; `clear`; `retainFamilies`; entradas ilegibles). Regresión: `ProposalsCalculatorTest` 25 tests, 0 fallos.

- [x] **T-06 · Contenedor y copias de seguridad**
  - **Cubre:** RF-05 · CA-09 · **Depende de:** T-05
  - **Alcance:** `AppContainer`: DataStore `proposal_dismissals`, `proposalDismissalsRepository`, `clear()` en `onSessionEnded` y `retainFamilies` en `onFamiliesKnown`. Exclusión en `res/xml/backup_rules.xml` y `res/xml/data_extraction_rules.xml`.
  - **Validación:** `./gradlew :app:assembleDebug` y `:app:lintDebug`; revisión de los dos XML.
  - **Hecho cuando:** compila, lint sin avisos nuevos y el almacén está excluido.
  - **Evidencia:** 2026-12-13. `AppContainer`: DataStore `proposal_dismissals` (`PROPOSAL_DISMISSALS_NAME`), `proposalDismissalsRepository` con `sessionManager` y `movementDates::today`, `clear()` en `onSessionEnded` y `retainFamilies` en `onFamiliesKnown`. `datastore/proposal_dismissals.preferences_pb` excluido en `backup_rules.xml` y en `cloud-backup` y `device-transfer` de `data_extraction_rules.xml`. `assembleDebug` correcto y `lintDebug` sin avisos.

## Pestaña

- [x] **T-07 · `ProposalsViewModel`**
  - **Cubre:** RF-01, RF-04, RF-05, RF-06, RF-17 · CA-01, CA-09, CA-11 · **Depende de:** T-03, T-06
  - **Alcance:** `ui/ai/ProposalsViewModel.kt` y `ProposalsUiState.kt` (`Loading`, `Unavailable`, `Empty(isStale)`, `Content(items, isStale)`), como `HighlightsViewModel`: `today` releído en `onStart`, `flatMapLatest`, cálculo en `Dispatchers.Default`, refresco al iniciar, en `ON_START` y al recuperar conexión (4 meses con `Semaphore(3)`, presupuestos del mes y del siguiente, categorías y medios); `dismiss(key)`; `NotAllowed` → `onInsufficientRole`. No recibe el repositorio de IA.
  - **Validación:** tests de `ProposalsViewModelTest` con los fakes de `ui/movements/Fakes.kt` y uno de descartes: contenido desde la copia sin conexión; `isStale`; vacío; no disponible; descartar quita la tarjeta; un cambio en los movimientos la hace desaparecer (RF-06); `onStart` en otro mes; máximo 3 descargas a la vez.
  - **Hecho cuando:** los tests pasan.
  - **Evidencia:** 2026-12-13. `ui/ai/ProposalsViewModel.kt` y `ProposalsUiState.kt`: `today` releído en `onStart`, `flatMapLatest` sobre los 4 meses de movimientos, los presupuestos del mes y del siguiente, categorías, descartes y meses fallidos; cálculo en `calculationDispatcher`; refresco al iniciar, en `onStart` y al recuperar conexión con `Semaphore(3)` para los movimientos y sin repetir cargas en curso; `Loading` mientras falta un mes, `Unavailable` si ese mes falló; `isStale` si algún mes es antiguo; `dismiss(key)`; `NotAllowed` → `onInsufficientRole`. No recibe el repositorio de IA (RF-17). Cambio respecto al PLAN: no refresca los medios de pago, porque el cálculo no los usa (T-01). Fakes compartidos nuevos en `app/src/test/…/ui/proposals/ProposalFakes.kt` (`FakeBudgets` con altas configurables para T-10 y `FakeDismissals`). `ProposalsViewModelTest`: 12 tests, 0 fallos (copia y refrescos de 4 meses, presupuestos de dos meses; sin conexión con copia antigua; vacío; cargando y no disponible; descartar; registrar el recurrente lo quita (RF-06); presupuestos que aparecen quitan la propuesta; `onStart` en enero; máximo 3 descargas; reconexión; sin permiso; no pide el mes de hace 4).

- [x] **T-08 · Sección «Propuestas» y frase de la proyección**
  - **Cubre:** RF-01 a RF-04, RF-14 · CA-01, CA-10, CA-11, CA-15 · **Depende de:** T-04, T-07
  - **Alcance:** `ui/ai/ProposalsSection.kt` (una tarjeta por propuesta con su frase, acción principal y «Descartar»; cargando, no disponible, vacío y datos antiguos; tarjeta como una unidad para el lector de pantalla). `AiTabContent`: sección entre «Lo destacado» y «Preguntar al Asistente»; acciones `onRegisterRecurring`, `onReviewBudgets`, `onReviewRecategorize` (sin ruta todavía). `AiTabScreen` crea el ViewModel con la clave `main-<generación>-proposals-<familia>-<activeFamilyInstance>-<moneda>`. `HighlightsSection`: frase de `BudgetProjected`. Textos y plurales en `strings.xml`.
  - **Validación:** instrumentado `AiTabContentTest` (nuevos casos): orden de las secciones; tarjetas de los tres tipos con sus textos; vacío y datos antiguos; «Descartar» y acciones llaman a sus callbacks; frase de la proyección. Regresión de la clase.
  - **Hecho cuando:** los tests pasan.
  - **Evidencia:** 2026-12-13. `ui/ai/ProposalsSection.kt` (título, cargando, no disponible, vacío «No hay propuestas por ahora», aviso de datos antiguos y una `OutlinedCard` por propuesta con frase combinada para el lector de pantalla, «Descartar» y la acción principal en `FlowRow`, botones de 48 dp) con `ProposalsActions`; `AiTabContent` la coloca entre «Lo destacado» y «Preguntar al Asistente»; `AiTabScreen` crea `ProposalsViewModel` (clave `main-<gen>-proposals-<familia>-<activeFamilyInstance>-<moneda>` desde `MainScreen`) y llama a su `onStart`; las acciones de las tarjetas aún no abren rutas (T-09, T-11, T-13). Textos y plurales en `strings.xml`; la frase del recurrente se escribió «Suele registrarse por X en «Y» cerca del día N» para que lint no la tome por un plural. `AiTabContentTest` en el emulador Pixel_9: 18 tests, 0 fallos (5 nuevos: orden de las secciones; textos y acciones de los tres tipos y «Descartar»; frase como una unidad; vacío/datos antiguos/cargando/no disponible; frase de la proyección no tocable). Regresión `connectedDebugAndroidTest` del paquete `ui`: 728 tests, 0 fallos (antes del cambio de redacción, tras el cual se repitió `AiTabContentTest`).

## Recurrente

- [x] **T-09 · Alta prellenada del recurrente**
  - **Cubre:** RF-08 · CA-02 · **Depende de:** T-08
  - **Alcance:** `MovementPrefill` gana `paymentMethodId` y `review` opcional (con una fábrica para el recurrente: concepto, categoría, etiqueta, medio, monto y hoy); `MovementFormViewModel`: con medio en el prefill, ese si está activo y, si no, vacío (sin último usado ni predeterminado); sin `review`, sin badge ni avisos. `MovementRoute.Create(…, prefill)`, `MainViewModel.openMovementCreate(prefill)` y montaje en `MainScreen`; la tarjeta llama a la ruta.
  - **Validación:** tests de `MovementFormViewModelTest`: prefill del recurrente con medio activo, archivado y categoría o etiqueta archivadas; descarte sin cambios; regresión de la revisión de sugerencias (badge, predeterminado). `MainViewModelTest`: la ruta lleva el prefill. Instrumentado del formulario sin badge.
  - **Hecho cuando:** los tests pasan.
  - **Evidencia:** 2026-12-13. `MovementPrefill` gana `paymentMethodId`, `paymentMethodFromHistory` y `review` opcional, con la fábrica `fromRecurring(propuesta, hoy)` (gasto, concepto, categoría, etiqueta, medio, último monto con los decimales de su moneda y la fecha de hoy). `MovementFormViewModel`: con `paymentMethodFromHistory = false` propone solo su medio si está activo, si no lo deja vacío, y no pide el predeterminado; sin `review`, sin badge ni avisos. Cambios respecto al PLAN: la ruta lleva la propuesta y no el prefill (`MovementRoute.Create(recurring = …)`, abierta con `MainViewModel.openRecurringCreate`) y `MainScreen` arma el prefill al montarla con `movementDates.today()`, para que la fecha sea la del momento de abrir; los tests del formulario van en un archivo propio, `MovementFormRecurringTest` (7: datos y fecha de hoy sin marcas de IA; su medio y no el último usado ni el predeterminado; medio archivado o nulo vacío; categoría o etiqueta archivadas vacías; decimales en USD; descarte sin cambios y con cambios; guardar crea el movimiento propuesto). `MainViewModelTest`: la ruta lleva la propuesta, dos pulsaciones abren una sola y atrás vuelve. Regresión de `MovementFormSuggestionTest` y `AiTextViewModelTest` (ajustado a `review` nulable), 188 tests de las cuatro clases sin fallos. Instrumentado `MovementFormContentTest` en el emulador Pixel_9: 51 tests, 0 fallos (nuevo: el alta del recurrente dice «Nuevo movimiento» y «Guardar movimiento», sin badge, cabecera de revisión ni «Descartar»). Cierre: `assembleDebug`, `testDebugUnitTest` 2213 tests y 0 fallos, `lintDebug` sin avisos.

## Revisión de presupuestos

- [x] **T-10 · `BudgetProposalViewModel`**
  - **Cubre:** RF-10, RF-11, RF-17 · CA-04, CA-06, CA-12 · **Depende de:** T-02
  - **Alcance:** `ui/proposals/BudgetProposalViewModel.kt` y su estado: filas (categoría, casilla, texto con `MoneyInput` de un solo número, error, resultado `Pending/Done/Skipped/Failed`); observa `budgets(familia, mes)` y marca «Ya tiene presupuesto»; «Crear» con el indicador fijado antes de lanzar, `BudgetMonths.isEditable` otra vez, `Offline` sin llamar, altas en secuencia, `Duplicate` → omitida, otro fallo → `Failed` y «Reintentar» solo esas; al terminar, `onDone(creados, omitidos)`; `hasChanges` para el descarte; rol → `onInsufficientRole`.
  - **Validación:** tests de `BudgetProposalViewModelTest`: crear solo marcadas con los montos editados; monto vacío, 0 o inválido; sin conexión no llama; duplicado y fallo de red con reintento parcial; categoría que recibe presupuesto mientras se revisa; mes que deja de ser editable; pulsaciones repetidas.
  - **Hecho cuando:** los tests pasan.
  - **Evidencia:** 2026-12-13. `ui/proposals/BudgetProposalViewModel.kt` y `BudgetProposalUiState.kt`: una fila por categoría con casilla, monto (un solo número, `MoneyInput`), error y resultado (`BudgetRowResult` `Created`/`Skipped`/`Failed`); observa `budgets(familia, mes)` y lo refresca al abrir, y marca «Ya tiene presupuesto» (`alreadyBudgeted`, no se puede marcar ni se envía); «Crear» vuelve a comprobar `BudgetMonths.isEditable`, valida solo las marcadas, fija `isCreating` con `compareAndSet` antes de lanzar y crea en secuencia; `Duplicate` → omitida, `Offline`/`NotAllowed`/`CurrencyMismatch` detienen el resto con aviso (y `onInsufficientRole`/`onCurrencyMismatch`), otro fallo → `Failed` para «Reintentar» solo esas; sin fallos pendientes llama a `onDone(creados, omitidos)`. Atrás: con cambios sin crear pide confirmar; con algo ya creado, cerrar informa con `onDone`. Cambio de diseño: el estado es un único `MutableStateFlow` actualizado en el acto (una primera versión con `combine` dejaba que una acción leyera el estado anterior). `BudgetProposalViewModelTest`: 15 tests, 0 fallos (límites iniciales y refresco; solo las marcadas con montos editados; un solo número; vacío y 0; desmarcada inválida no bloquea; sin conexión se detiene sin cambios; duplicado omitido y reintento parcial tras `Network`; filas resueltas no se editan; categoría que recibe presupuesto mientras se revisa; mes que deja de ser editable; pulsaciones repetidas; sin permiso; atrás con y sin cambios; atrás tras crear una parte; límite en otra moneda vacío).

- [x] **T-11 · Pantalla y ruta de la revisión de presupuestos**
  - **Cubre:** RF-10 · CA-04, CA-14, CA-15 · **Depende de:** T-08, T-10
  - **Alcance:** `ProposalRoute.Budgets(month, items)` en `ManagementRoute.kt`; `MainViewModel.openBudgetProposal` y cierre con `MainNotice.ProposalBudgetsCreated(n, omitidas)`; `ui/proposals/BudgetProposalScreen.kt` y `BudgetProposalContent.kt` (lista con casillas y montos etiquetados con la categoría, «Crear», resultado por fila, «Reintentar», confirmación de descarte en atrás); montaje en `MainScreen` con clave `…-proposal-budgets-<familia>-<managementRouteInstance>`; la tarjeta llama a la ruta; texto del aviso en la pestaña.
  - **Validación:** instrumentado `BudgetProposalContentTest`: casillas y montos; `StateRestorationTester` conserva lo editado (CA-14); atrás con cambios pide confirmar. `MainViewModelTest`: abrir, cerrar con aviso y familia perdida.
  - **Hecho cuando:** los tests pasan.
  - **Evidencia:** 2026-12-13. `ProposalRoute.Budgets(plan)` en `ManagementRoute.kt` (lleva la propuesta entera: mes y filas); `MainViewModel.openBudgetProposal` (solo sin otra ruta abierta) y `onBudgetProposalDone` → `MainNotice.ProposalBudgetsCreated(creados, omitidos)` con su texto en `MainScreen` («Se crearon N presupuestos.» y, si hubo, «M categorías ya tenían presupuesto.»); atrás vuelve sin aviso. `ui/proposals/BudgetProposalScreen.kt` y `BudgetProposalContent.kt` (texto de introducción; fila con casilla `toggleable` de 48 dp y nombre; campo «Límite de «Categoría»»; estado por fila como región viva; botón «Crear N presupuestos»/«Reintentar N presupuestos» con indicador; diálogo de descarte; avisos en `Snackbar`; `imePadding`). Montada en `MainScreen` con clave `…-proposal-budgets-<familia>-<managementRouteInstance>` y sin moneda va al respaldo `ProposalRoutePlaceholder` (también en `TestMainHost`); la tarjeta llama a la ruta. Cambio respecto al PLAN: CA-14 se prueba recreando la actividad con el ViewModel fuera de la composición (como `AiTextLifecycleTest`), no con `StateRestorationTester`, porque lo editado vive en el ViewModel. `MainViewModelTest`: 3 nuevos (abrir una sola vez y terminar con aviso en la pestaña «IA»; atrás sin aviso y terminar sin ruta no hace nada; familia perdida cierra con `NoLongerMember`). Instrumentado `BudgetProposalContentTest` en el emulador Pixel_9: 7 tests, 0 fallos (filas, etiquetas y recuento; editar, desmarcar y crear solo las marcadas; resultado por fila anunciado y reintento parcial; ya con presupuesto; conservar lo editado al recrear la actividad; atrás con cambios pide confirmar; sin cambios cierra). Cierre: `assembleDebug`, `testDebugUnitTest` 2231 tests y 0 fallos, `lintDebug` sin avisos, `connectedDebugAndroidTest` del paquete `ui` 736 tests y 0 fallos.

## Revisión de movimientos

- [x] **T-12 · `RecategorizeViewModel`**
  - **Cubre:** RF-13, RF-17 · CA-07, CA-12 · **Depende de:** T-03
  - **Alcance:** `ui/proposals/RecategorizeViewModel.kt` y su estado: filas (movimiento, casilla, resultado); «Mover» con el indicador fijado antes de lanzar, `Offline` sin llamar, `editMovement` con solo `CategoryChange` en secuencia; movimiento inexistente → resuelto; categoría destino no activa o inexistente → detiene y avisa; otro fallo → `Failed` y «Reintentar»; al terminar, `onDone(movidos)`; rol → `onInsufficientRole`.
  - **Validación:** tests de `RecategorizeViewModelTest`: mueve solo los marcados con destino y etiqueta; sin conexión no llama; fallo parcial y reintento; destino archivado mientras se revisa; movimiento borrado; pulsaciones repetidas.
  - **Hecho cuando:** los tests pasan.
  - **Evidencia:** 2026-12-13. `ui/proposals/RecategorizeViewModel.kt` y `RecategorizeUiState.kt`: una fila por movimiento (todos marcados) con su categoría actual, leída de `CategoriesRepository` (nula si ya no está), y resultado `MoveResult` `Moved`/`Gone`/`Failed`; observa las categorías y, si la habitual deja de estar activa, no deja mover (`targetAvailable`). «Mover» fija `isMoving` con `compareAndSet` antes de lanzar y aplica en secuencia `editMovement(…, MovementChanges(category = CategoryChange(destino, etiqueta)))`; `NotFound` → resuelto; `Offline`, `NotAllowed` (con `onInsufficientRole`), `CategoryUnavailable` y `TagUnavailable` (aviso y nueva lectura de categorías) detienen el resto; otro fallo → `Failed` para «Reintentar» solo esos; sin fallos pendientes llama a `onDone(movidos)` o, si no se movió ninguno, cierra. Atrás no pide confirmar (no hay nada escrito) y con algo ya movido lo informa. `FakeMovements` (compartido) gana `editFailures` por movimiento. `RecategorizeViewModelTest`: 12 tests, 0 fallos (todos marcados y categoría actual; solo los marcados con destino y etiqueta y solo la categoría; sin conexión se detiene; fallo parcial y reintento; movidos no se desmarcan; destino archivado mientras se revisa; destino rechazado por el backend; movimiento borrado; todos borrados cierran sin aviso; pulsaciones repetidas; sin permiso; atrás con y sin movidos).

- [x] **T-13 · Pantalla y ruta de la revisión de movimientos**
  - **Cubre:** RF-13 · CA-07, CA-15 · **Depende de:** T-08, T-12
  - **Alcance:** `ProposalRoute.Recategorize(concept, target, targetTagId, movements)`; `MainViewModel.openRecategorize` y cierre con `MainNotice.ProposalMovementsMoved(n)`; `ui/proposals/RecategorizeScreen.kt` y `RecategorizeContent.kt` (día, monto, categoría actual, casilla etiquetada, «Mover», resultado y «Reintentar»); montaje en `MainScreen`; la tarjeta llama a la ruta.
  - **Validación:** instrumentado `RecategorizeContentTest`: filas, casillas y acción; estado con fallos. `MainViewModelTest`: abrir y cerrar con aviso.
  - **Hecho cuando:** los tests pasan.
  - **Evidencia:** 2026-12-13. `ProposalRoute.Recategorize(proposal)` (lleva la propuesta entera); `MainViewModel.openRecategorize` y `onRecategorizeDone` → `MainNotice.ProposalMovementsMoved(n)` («Se movieron N movimientos.»). `ui/proposals/RecategorizeScreen.kt` y `RecategorizeContent.kt` (título «Ordenar «concepto»», introducción con la categoría habitual y, si la hay, la etiqueta; fila `toggleable` de 48 dp que se lee «día · monto · en «categoría actual»»; aviso si la habitual ya no está activa; estado por fila como región viva; «Mover N movimientos»/«Reintentar N movimientos» con indicador; avisos en `Snackbar`). Montada en `MainScreen` con clave `…-proposal-recategorize-<familia>-<managementRouteInstance>` y título en `ProposalRoutePlaceholder`; la tarjeta llama a la ruta. `MainViewModelTest`: 2 nuevos (abrir sin otra encima, el aviso de otra revisión no la cierra, terminar con aviso en la pestaña «IA»; atrás sin aviso). Instrumentado `RecategorizeContentTest` en el emulador Pixel_9: 5 tests, 0 fallos (filas, casillas y acciones; etiqueta en la introducción; resultados anunciados y reintento; destino no disponible y moviendo; desmarcada). Cierre: `assembleDebug`, `testDebugUnitTest` 2245 tests y 0 fallos, `lintDebug` sin avisos, `connectedDebugAndroidTest` del paquete `ui` 741 tests y 0 fallos.

## Prueba en el emulador y cierre

- [ ] **T-14 · Prueba manual de extremo a extremo**
  - **Cubre:** todos los RF · CA-01, CA-02, CA-04, CA-06, CA-07, CA-09, CA-12, CA-13 · **Depende de:** T-09, T-11, T-13
  - **Alcance:** emulador con el backend local (`scripts/dev-reverse.sh`) y 4 meses sembrados: ver las tres propuestas y la proyección; registrar el recurrente; crear presupuestos (con un duplicado creado desde la otra cuenta); mover movimientos; descartar, matar el proceso y reabrir; modo avión; cuenta Integrante.
  - **Validación:** pasos y resultado de cada criterio anotados aquí, con capturas.
  - **Hecho cuando:** cada criterio tiene su resultado anotado (verificado o con el motivo por el que no).
  - **Evidencia:** —

- [ ] **T-15 · Documentación y regresión completa**
  - **Cubre:** — · **Depende de:** T-14
  - **Alcance:** `AGENTS.md` (bloque de propuestas, descartes y proyección; pestaña «IA»), `docs/ROADMAP.md` (estado de la 19), `README.md` si describe las funcionalidades; estado final de este documento.
  - **Validación:** `./gradlew :app:assembleDebug :app:testDebugUnitTest :app:lintDebug` y `./gradlew :app:connectedDebugAndroidTest` en el emulador.
  - **Hecho cuando:** todo pasa (o los fallos quedan anotados con su análisis) y la documentación coincide con lo implementado.
  - **Evidencia:** —

## Criterios y tareas

| Criterio | Tareas |
| --- | --- |
| CA-01 | T-07, T-08, T-14 |
| CA-02 | T-01, T-09, T-14 |
| CA-03 | T-01 |
| CA-04 | T-10, T-11, T-14 |
| CA-05 | T-02 |
| CA-06 | T-10, T-14 |
| CA-07 | T-03, T-12, T-13, T-14 |
| CA-08 | T-03 |
| CA-09 | T-03, T-05, T-06, T-07, T-14 |
| CA-10 | T-04, T-08 |
| CA-11 | T-03, T-07, T-08 |
| CA-12 | T-10, T-12, T-14 |
| CA-13 | T-14 |
| CA-14 | T-11 |
| CA-15 | T-08, T-11, T-13 (TalkBack con voz: la persona) |
