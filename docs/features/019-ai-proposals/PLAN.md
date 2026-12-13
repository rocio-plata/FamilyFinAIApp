# PLAN: Bandeja de propuestas

**SPEC de referencia:** `docs/features/019-ai-proposals/SPEC.md`
**Versión de la spec revisada:** aprobada el 2026-12-13 (sin commit todavía; RF-01 a RF-17, CA-01 a CA-15)
**Estado:** Aprobado <!-- Borrador | En revisión | Aprobado -->
<!-- 2026-12-13: aprobado por la persona, con las cuatro decisiones técnicas de «Riesgos y decisiones
pendientes» (concepto en cualquier categoría, descarte por concepto y destino, día en que se alcanza el
límite y revisiones que parten de la propuesta del momento). -->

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
| `HighlightsCalculator`, `Highlight`, `HighlightsInput` | `domain/assistant/` | «Lo destacado» (018), orden fijo y máximo 5. Gana el hallazgo de proyección (RF-14, RF-15) |
| `HighlightsViewModel`, `HighlightsSection`, `HighlightsUiState` | `ui/ai/` | Patrón a seguir: combina repositorios con `flatMapLatest` sobre `today`, `launchOnce` para refrescar, cálculo en `Dispatchers.Default`, `onStart` relee el día |
| `BudgetCalculator.overview`, `BudgetStatus` | `domain/budgets/BudgetCalculator.kt` | Lo gastado por presupuesto y su estado; base de la proyección |
| `BudgetMonths.isEditable` | `domain/budgets/BudgetMonths.kt` | Meses editables (en curso y 12 siguientes); se comprueba al proponer y al crear |
| `BudgetsRepository` (`budgets`, `refresh`, `createBudget`), `BudgetFailure` | `domain/budgets/` | Presupuestos del mes en curso y del siguiente; alta uno por uno (no hay alta múltiple) |
| `MovementsRepository` (`movements(familia, mes)`, `refresh`, `editMovement`) | `domain/movements/MovementsRepository.kt` | Cuatro meses de movimientos; `editMovement` con solo `MovementChanges.category` usa `PATCH …/items/:id/category` y aplica el cambio a memoria y caché de los meses cargados |
| `MovementFormViewModel` (`prefill`, `initialFields`, `proposedPaymentMethod`), `MovementPrefill`, `SuggestionReview` | `ui/movements/` | Alta con valores puestos. Hoy `prefill` es solo de sugerencias de IA (`review` obligatoria y badge «Sugerido por IA») y no trae medio de pago |
| `MovementRoute.Create(categoryId, type)`, `MainViewModel.openMovementCreate`, montaje en `MainScreen` | `ui/main/MovementRoute.kt`, `MainViewModel.kt`, `MainScreen.kt` | El alta del recurrente amplía esta ruta |
| `ManagementRoute`, `MainViewModel.openRoute`/`managementBack`/`closeManagement`, `MainNotice` | `ui/main/` | Rutas en memoria ligadas a la familia y avisos de una sola vez al volver a la pestaña |
| `AiTabScreen`, `AiTabContent` (con `highlights` y `onOpenAssistant`) | `ui/ai/` | Recibe la sección «Propuestas» entre «Lo destacado» y «Preguntar al Asistente» (P-02) |
| `CategoriesRepository`, `PaymentMethodsRepository` | `domain/categories/`, `domain/paymentmethods/` | Estado activo o archivado de categorías, etiquetas y medios de pago |
| `MoneyInput`, `MoneyFormat`, `Money` | `domain/money/`, `ui/movements/MoneyFormat.kt` | Montos de la revisión de presupuestos (un solo número, como Presupuestos) y de las tarjetas |
| `MovementDates` | `domain/movements/MovementDates.kt` | `today()` con reloj y zona del dispositivo |
| `SessionProvider.current()` | `session/SessionProvider.kt` | `userId` para separar los descartes por persona |
| `AppContainer` (`preferencesDataStore`, `onSessionEnded`, `onFamiliesKnown`) | `AppContainer.kt` | Nuevo almacén de descartes, vaciado al terminar la sesión y al perder familias |
| `backup_rules.xml`, `data_extraction_rules.xml` | `app/src/main/res/xml/` | Excluir el almacén nuevo de las copias |
| `ReportsViewModel` (`Semaphore(MAX_PARALLEL_DOWNLOADS)`) | `ui/reports/ReportsViewModel.kt` | Patrón para descargar varios meses con un máximo de 3 a la vez |
| Tests | `app/src/test/…/domain/assistant/HighlightsCalculatorTest.kt`, `…/ui/ai/HighlightsViewModelTest.kt`, `…/data/paymentmethods/PaymentMethodsLocalDataSourceTest.kt` (DataStore en archivo temporal), `…/ui/movements/Fakes.kt`; `app/src/androidTest/…/ui/main/TestMainHost.kt` | Base de los tests nuevos y de la regresión |

**Convenciones y patrón de referencia:** capas `domain`/`data`/`ui`, DI manual en `AppContainer`,
cálculo puro sin `Double`, `StateFlow` + `collectAsStateWithLifecycle`, contenido stateless, una
operación a la vez con el indicador fijado antes de lanzar la corrutina, rutas en memoria con clave
de ViewModel `…-<managementRouteInstance>`. Referencias: «Lo destacado» (018) para el cálculo y la
pestaña; Presupuestos (013) para montos y meses editables; el alta desde el dashboard (008) para abrir
el formulario con datos puestos.

## Solución propuesta

<!-- Explica el enfoque y sus motivos. Describe las responsabilidades y el
recorrido de datos y eventos hasta la interfaz. Usa un diagrama si aporta claridad. -->

```
Pestaña «IA» (AiTabScreen)
 ├─ HighlightsViewModel ─► HighlightsCalculator (+ BudgetProjected)          «Lo destacado»
 ├─ ProposalsViewModel ──► Movements (mes, −1, −2, −3) · Budgets (mes, +1) · Categories · PaymentMethods
 │       │                 · ProposalDismissalsRepository (DataStore)
 │       └─ ProposalsCalculator (puro) ─► «Propuestas»
 │              ├─ MissingRecurring ── «Registrar» ──► MovementRoute.Create(prefill)  ─► MovementFormViewModel
 │              ├─ BudgetPlan ──────── «Revisar y crear» ──► ProposalRoute.Budgets ─► BudgetProposalViewModel ─► createBudget × N
 │              └─ Recategorize ────── «Mover» ──► ProposalRoute.Recategorize ─► RecategorizeViewModel ─► editMovement × N
 └─ «Preguntar al Asistente», pendientes (sin cambios)
```

**Cálculo (RF-01 a RF-03, RF-07, RF-09, RF-12, RF-17).** `ProposalsCalculator` (dominio, puro) recibe
`today`, los movimientos del mes en curso y de los 3 anteriores, los presupuestos del mes en curso y
del siguiente, las categorías, los medios de pago, la moneda de la familia y el conjunto de claves
descartadas, y devuelve la lista ordenada (recurrentes por día habitual, presupuestos, ordenar por
movimientos afectados descendente). Si falta alguno de los 4 meses de movimientos devuelve `null`
(no se puede calcular); las propuestas de presupuestos necesitan además los del mes destino.

- **Concepto normalizado:** `trim`, espacios internos colapsados, minúsculas (`Locale.ROOT`) y sin
  marcas diacríticas (`Normalizer` NFD). Solo cuentan movimientos en la moneda de la familia.
- **Recurrente que falta (P-04):** agrupa los gastos de los 3 meses anteriores por (concepto,
  categoría). Es recurrente si cada mes tiene al menos uno y todos los montos están a ±10 % del más
  reciente (`|a − ref| × 10 ≤ ref`, enteros). Día habitual: el mayor día de esas apariciones, con tope
  en la longitud del mes en curso. Falta si el mes en curso no tiene ningún gasto con ese concepto y
  `hoy.día > habitual + 3`. La propuesta guarda el último movimiento (concepto original, categoría,
  etiqueta, medio y monto).
- **Presupuestos (P-05, P-06):** mes destino = el en curso si su lista está cargada y vacía; si no, el
  siguiente cuando faltan 7 días o menos para fin de mes y su lista está cargada y vacía; los dos se
  comprueban con `BudgetMonths.isEditable`. Por cada categoría de gasto **activa** con gasto en al menos
  2 de los 3 meses anteriores: `ceil(suma / 3)` y redondeo hacia arriba a dos cifras significativas
  en la unidad menor (`BigDecimal.round(MathContext(2, CEILING))`). Sin ninguna categoría, no hay
  propuesta.
- **Ordenar categorías (P-08):** agrupa los 4 meses por (concepto, tipo); con al menos 4 movimientos,
  la categoría con más movimientos es la habitual si reúne al menos el 75 % y está activa; los demás
  (al menos 1) son los que se mueven. La etiqueta destino es la más frecuente entre los de la habitual
  si está activa (empate: la del más reciente); si no, sin etiqueta.
- **Descartes (P-03):** cada propuesta tiene una clave estable: recurrente `recurring|<concepto>|<categoría>|<yyyy-MM del mes en curso>`,
  presupuestos `budgets|<yyyy-MM destino>` y ordenar `recategorize|<concepto>|<tipo>|<categoría destino>`.
  Las descartadas se filtran al final.

**Proyección (RF-14, RF-15, P-09).** `Highlight.BudgetProjected(category, spent, limit, projected,
reachDay)`: para filas de `BudgetCalculator.overview` con estado `WITHIN`, desde el día 7, `projected =
ceil(spent × díasDelMes / díaDeHoy)`; si `projected > limit`, `reachDay = ceil(limit × díaDeHoy / spent)`
(el día en que, a ese ritmo, se alcanza el límite: 25 en CA-10). Orden: excedidos, cerca, proyectados
(de menor `reachDay` a mayor) y el resto como hoy; máximo 5 sin cambios.

**Pestaña (RF-01 a RF-06).** `ProposalsViewModel` (clave `main-<generación>-proposals-<familia>-<activeFamilyInstance>-<moneda>`)
sigue el patrón de `HighlightsViewModel`: `today` en un `StateFlow` releído en `onStart`, `combine` de
los repositorios con `flatMapLatest`, cálculo en `Dispatchers.Default`, refresco al iniciar, en
`ON_START` y al recuperar conexión (4 meses con máximo 3 descargas a la vez, presupuestos de los dos
meses, categorías y medios). Estado `ProposalsUiState`: `Loading`, `Unavailable` (sin copia y la
descarga falló), `Empty(isStale)`, `Content(items, isStale)`. `dismiss(key)` escribe en el almacén
y la tarjeta se va por el flujo (sin esperar a la red). `ProposalsSection` (stateless) dibuja una
`Card` por propuesta con su frase, la acción principal y «Descartar».

**Recurrente (RF-08).** `MovementPrefill` gana `paymentMethodId: String?` y `review` pasa a ser
opcional (nula = sin badge «Sugerido por IA» ni avisos). `MovementRoute.Create` gana `prefill:
MovementPrefill? = null` y `MainScreen` lo pasa al formulario. En `MovementFormViewModel`, con un
`prefill` que trae medio, ese medio se propone si está activo; si no, el campo queda vacío (no se usa
el último usado ni el predeterminado). Las sugerencias de IA no cambian. Al guardar, el formulario se
cierra como el alta normal y la propuesta desaparece porque el mes ya tiene el concepto (RF-06).

**Revisión de presupuestos (RF-10, RF-11).** `ProposalRoute.Budgets(month, items)` (ruta en memoria
ligada a la familia; `items` = categoría y límite propuesto). `BudgetProposalViewModel` (clave
`…-proposal-budgets-<familia>-<managementRouteInstance>`) tiene una fila por categoría con casilla,
texto del monto (`MoneyInput` de un solo número, como Presupuestos) y error. Observa
`budgets(familia, mes)`: una categoría que ya tiene presupuesto se muestra «Ya tiene presupuesto» y no se
puede marcar. «Crear» (deshabilitado sin filas válidas marcadas) vuelve a comprobar
`BudgetMonths.isEditable` y crea las marcadas una tras otra; `Duplicate` se informa como omitida;
otro fallo la deja marcada como fallida para «Reintentar». Si todas quedan creadas u omitidas, cierra
la ruta con `MainNotice.ProposalBudgetsCreated(n, omitidas)`. Sin conexión, aviso y nada cambia.
Atrás con montos cambiados o casillas tocadas pide confirmar el descarte.

**Revisión de movimientos (RF-13).** `ProposalRoute.Recategorize(concept, targetCategoryId,
targetTagId, movements)`. `RecategorizeViewModel` muestra cada movimiento (día, monto, categoría
actual) con casilla, todos marcados; «Mover» aplica `editMovement(…, MovementChanges(category =
CategoryChange(destino, etiqueta)))` uno tras otro. `NotFound` del movimiento cuenta como ya resuelto;
`CategoryNotActive` o `CategoryNotFound` del destino detienen el resto y avisan; otros fallos quedan
para «Reintentar». Al terminar cierra con `MainNotice.ProposalMovementsMoved(n)`. Atrás sin aplicar
nada vuelve sin confirmación (no hay nada escrito).

**Descartes (RF-05).** `ProposalDismissalsRepository` (dominio) con `dismissed(familyId):
Flow<Set<String>>`, `dismiss(familyId, key)`, `clear()` y `retainFamilies(ids)`.
`ProposalDismissalsRepositoryImpl` (datos) usa un DataStore `proposal_dismissals`: una clave por
`<userId>_<familyId>` con un conjunto de entradas `<sha256(clave)>@<díaEpoch>`; así no se guardan
conceptos ni montos legibles. Al leer y al escribir se olvidan las de más de 183 días. `clear()` en
`onSessionEnded`; `retainFamilies` en `onFamiliesKnown`.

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
| `domain/proposals/Proposal.kt`, `ProposalsCalculator.kt`, `ConceptKey.kt` | Crear | Tipos de propuesta, claves, normalización y reglas puras | RF-01 a RF-03, RF-07, RF-09, RF-12 |
| `domain/proposals/ProposalDismissalsRepository.kt` | Crear | Contrato de los descartes | RF-05 |
| `data/proposals/ProposalDismissalsRepositoryImpl.kt` | Crear | DataStore con hash y caducidad | RF-05 |
| `domain/assistant/Highlight.kt`, `HighlightsCalculator.kt` | Modificar | `BudgetProjected` y su orden | RF-14, RF-15 |
| `ui/ai/HighlightsSection.kt` | Modificar | Frase de la proyección | RF-14 |
| `ui/ai/ProposalsViewModel.kt`, `ProposalsUiState.kt`, `ProposalsSection.kt` | Crear | Estado y sección «Propuestas» | RF-01 a RF-06 |
| `ui/ai/AiTabScreen.kt`, `AiTabContent.kt` | Modificar | Crear el ViewModel, colocar la sección y pasar las acciones | RF-01, RF-02 |
| `ui/movements/MovementPrefill.kt`, `MovementFormViewModel.kt`, `MovementFormScreen.kt`, `MovementFormContent.kt` | Modificar | `paymentMethodId` y `review` opcional en el prefill; sin badge si no hay revisión | RF-08 |
| `ui/proposals/BudgetProposalScreen.kt`, `BudgetProposalContent.kt`, `BudgetProposalViewModel.kt`, `RecategorizeScreen.kt`, `RecategorizeContent.kt`, `RecategorizeViewModel.kt`, `ProposalTexts.kt` | Crear | Las dos revisiones | RF-10, RF-11, RF-13 |
| `ui/main/MovementRoute.kt`, `ManagementRoute.kt` (`ProposalRoute`), `MainViewModel.kt`, `MainScreen.kt`, `MainUiState.kt` (`MainNotice`) | Modificar | `Create(prefill)`, rutas nuevas, montaje y avisos | RF-08, RF-10, RF-13 |
| `AppContainer.kt`, `res/xml/backup_rules.xml`, `res/xml/data_extraction_rules.xml` | Modificar | Almacén de descartes, vaciado y exclusión de copias | RF-05 |
| `res/values/strings.xml` | Modificar | Textos y plurales | Todos |
| `AGENTS.md`, `docs/ROADMAP.md`, `README.md` | Modificar | Documentación al cerrar | — |

## Datos y contratos

<!-- Completa solo lo aplicable. Si un punto no aplica, indica el motivo. -->

- **Modelos y contratos de entrada y salida:** sin endpoints nuevos. Se usan `GET …/items` por mes,
  `GET …/budgets?period=`, `POST …/budgets`, `PATCH …/items/:id/category`, categorías y medios de pago,
  todos ya implementados.
- **Identificadores, relaciones y restricciones:** las claves de descarte se forman con el concepto
  normalizado, ids de categoría y meses (ver «Solución propuesta»); se guardan solo como hash.
- **Origen de los datos mostrados y transformaciones:** todo sale de los repositorios existentes (copia
  local + backend). Montos enteros en la unidad menor; promedio, redondeo y proyección con `Long` y
  `BigDecimal`, sin `Double`.
- **Persistencia, consultas y actualizaciones:** solo los descartes, en `proposal_dismissals`
  (DataStore Preferences), excluido de las copias de seguridad. Lo aplicado se guarda con los
  repositorios existentes (que ya actualizan memoria y caché).
- **Convivencia entre datos locales y remotos:** las propuestas se recalculan con cada emisión de los
  repositorios, así que lo que cambie otro miembro las actualiza al refrescar (RF-06, RF-11).
- **Compatibilidad y migraciones de datos existentes:** almacén nuevo, sin migración. Una entrada
  ilegible se ignora.

## Estado, operaciones y errores

<!-- Cómo se implementan los comportamientos aprobados en la spec.
Referencia RF/CA y aplica las consideraciones relevantes de MOBILE_GUIDELINES.md. -->

- **Gestión del estado de interfaz y navegación:** `ProposalsUiState` en la pestaña; las dos revisiones
  son rutas en memoria (`ProposalRoute`) ligadas a la familia activa, que impiden cambiar de familia y
  se cierran si la familia desaparece; el recurrente reutiliza `MovementRoute.Create`. Al terminar,
  `MainNotice` informa en la pestaña.
- **Conservación y restauración del estado:** los ViewModels de las revisiones conservan casillas y
  montos al recrear (CA-14); tras terminar el proceso se vuelve a Inicio (rutas en memoria) y los
  descartes persisten (CA-09).
- **Ejecución, concurrencia y cancelación de operaciones:** una aplicación a la vez por revisión
  (`compareAndSet` del indicador antes de lanzar); las altas y cambios van en secuencia en
  `viewModelScope`; salir con una aplicación en curso la cancela entre pasos y lo ya aplicado queda.
  `CancellationException` se relanza.
- **Errores, reintentos y prevención de duplicados:** cada fila guarda su resultado (`Pending`,
  `Done`, `Skipped`, `Failed`); «Reintentar» solo envía las `Failed`. `Offline` se comprueba antes de
  empezar y no cambia nada; un corte a mitad deja las demás como `Failed`. `NotAllowed`/rol llama a
  `onInsufficientRole` (CA-13 cubre que el Integrante sí puede).
- **Otras consideraciones mobile aplicables y su solución:** textos y montos con varias líneas y
  fuente grande; cada tarjeta con `semantics(mergeDescendants)` y acciones etiquetadas; el resultado
  se anuncia con el aviso (snackbar) de la pestaña; casillas con la categoría en su etiqueta; nada
  depende solo del color (CA-15).

## Dependencias y configuración

<!-- Librerías, servicios, permisos o configuración afectados. Verifica compatibilidad
con el proyecto y justifica las incorporaciones. No agregues dependencias por defecto. -->

- Ninguna dependencia nueva: DataStore Preferences, `java.text.Normalizer` y
  `java.security.MessageDigest` ya están disponibles. Sin permisos.

## Estrategia de validación

<!-- Una fila por criterio de la spec. Selecciona el método capaz de demostrarlo:
test unitario, integración, UI o prueba manual. No todos requieren todos los métodos.
Identifica tests existentes y separa los nuevos propuestos. Incluye regresiones relevantes.
Una captura aislada no demuestra persistencia ni ausencia de peticiones de red. -->

| Criterio | Método y test existente o propuesto | Entorno y datos necesarios | Evidencia prevista |
| --- | --- | --- | --- |
| CA-01 | `ProposalsViewModelTest` (repositorios falsos sin conexión, cuota intacta) + emulador en modo avión | Copia local con datos | Test en verde y captura |
| CA-02 | `ProposalsCalculatorTest` (recurrente) + `MovementFormViewModelTest` (prefill con medio) + emulador | 3 meses con «Netflix» | Tests y captura del alta prellenada |
| CA-03 | `ProposalsCalculatorTest` (2 de 3 meses, +15 %, ya registrado) | — | Tests |
| CA-04 | `BudgetProposalViewModelTest` + emulador | Mes sin presupuestos | Tests y captura en Presupuestos |
| CA-05 | `ProposalsCalculatorTest` (300.000/310.000/345.000 → 320.000; un solo mes) | — | Test |
| CA-06 | `BudgetProposalViewModelTest` (`Duplicate`, `Network` y reintento) + emulador con dos cuentas | Dos cuentas | Tests y captura |
| CA-07 | `ProposalsCalculatorTest` + `RecategorizeViewModelTest` + emulador | 12 + 3 «Uber» | Tests y captura |
| CA-08 | `ProposalsCalculatorTest` (60/40, habitual archivada) | — | Test |
| CA-09 | `ProposalDismissalsRepositoryImplTest` (DataStore en archivo temporal: persistencia, otra clave, caducidad, `clear`, `retainFamilies`) + emulador matando el proceso | — | Tests y pasos manuales |
| CA-10 | `HighlightsCalculatorTest` (día 10 y día 5; «cerca» no se repite) | — | Test |
| CA-11 | `ProposalsCalculatorTest` + `ProposalsViewModelTest` (`Empty`) | — | Tests |
| CA-12 | `BudgetProposalViewModelTest` y `RecategorizeViewModelTest` (`Offline` sin llamadas) | — | Tests |
| CA-13 | Emulador con cuenta Integrante | Dos cuentas | Pasos manuales |
| CA-14 | `androidTest` de la revisión con `StateRestorationTester` y atrás con confirmación | Emulador | Test instrumentado |
| CA-15 | TalkBack | Dispositivo | Lo prueba la persona |

**Comprobaciones de regresión:** `HighlightsCalculatorTest`, `HighlightsViewModelTest`,
`MovementFormViewModelTest` (sugerencias de IA con badge y predeterminado), `AiTabViewModelTest`,
`MainViewModelTest` (rutas) y los `androidTest` de la pestaña «IA» y del formulario.

**Comandos verificados para compilar y ejecutar tests:** `./gradlew :app:assembleDebug`,
`./gradlew :app:testDebugUnitTest`, `./gradlew :app:lintDebug` y
`./gradlew :app:connectedDebugAndroidTest` con el emulador.

**Pruebas en dispositivo, emulador o simulador:** emulador contra el backend local
(`scripts/dev-reverse.sh`) con los usuarios de prueba: datos sembrados de 4 meses para generar las
tres propuestas, aplicar cada una, descartar y reabrir, modo avión y Integrante.

**Limitaciones del entorno:** TalkBack con voz (CA-15) lo prueba la persona. Crear meses de historia
exige registrar movimientos con fechas pasadas desde la app o el backend local.

<!-- Esta sección planifica la validación. Durante la implementación, registra
en TASKS.md o en el informe de validación acordado los resultados y evidencias
reales. Distingue pruebas ejecutadas, fallidas, no ejecutadas y bloqueadas.
Compilar o tener tests en verde no sustituye revisar los criterios de la spec. -->

## Orden de implementación

<!-- Etapas y dependencias principales. El desglose ejecutable se escribe en TASKS.md.
Incluye puntos de comprobación para avanzar con cambios pequeños. -->

1. **Dominio:** normalización, `ProposalsCalculator` y proyección en `HighlightsCalculator`, con sus
   tests (CA-03, CA-05, CA-08, CA-10). Comprobación: tests JVM.
2. **Descartes:** repositorio con DataStore, `AppContainer` y reglas de copia (CA-09). Comprobación:
   tests JVM.
3. **Pestaña:** `ProposalsViewModel`, sección y frase de la proyección (CA-01, CA-11). Comprobación:
   tests JVM y de UI de la pestaña.
4. **Recurrente:** prefill con medio y sin revisión, `MovementRoute.Create(prefill)` (CA-02).
   Comprobación: tests del formulario (regresión de la 015).
5. **Revisión de presupuestos** (CA-04, CA-06, CA-12, CA-14). Comprobación: tests JVM e instrumentado.
6. **Revisión de movimientos** (CA-07, CA-12). Comprobación: tests JVM.
7. **Prueba en el emulador y cierre:** criterios de extremo a extremo, lint, documentación (AGENTS.md,
   ROADMAP, README).

## Riesgos y decisiones pendientes

<!-- Riesgos concretos de esta solución y cómo se resolverán, sin listas genéricas.
Escribe Ninguna en las decisiones pendientes cuando estén resueltas. -->

- **Riesgos y medidas acordadas:**
  - *Descarga de 4 meses al abrir la pestaña:* más tráfico que la 018. Medida: máximo 3 a la vez,
    `launchOnce` y copia local; los meses ya cargados por otras pantallas no se repiten.
  - *Muchas llamadas al aplicar* (una por presupuesto o movimiento): se hacen en secuencia y con
    resultado por fila, así que un fallo no pierde lo aplicado.
  - *Cambiar `MovementPrefill`* afecta a la revisión de la 015: `review` nula solo en el recurrente, y la
    regresión de `MovementFormViewModelTest` lo cubre.
- **Decisiones pendientes:** Ninguna. Resueltas el 2026-12-13 con las propuestas del agente:
  1. **«Ya registrado este mes»** cuenta un gasto con el mismo concepto **en cualquier categoría** (si
     se registró en otra, el recurrente no falta; ordenar categorías se encargará de él).
  2. **Descartar «ordenar categorías»** es por concepto y destino: no vuelve aunque aparezcan más
     movimientos de ese concepto en otra categoría.
  3. **Día de la proyección:** el día en que, a ese ritmo, se **alcanza** el límite (`ceil`), que da
     el 25 de CA-10.
  4. **Las revisiones parten de la propuesta del momento** en que se abren; lo que cambie después (un
     presupuesto creado por otro miembro) se marca en la fila en vez de recalcular la lista.

<!-- ANTES DE SOLICITAR APROBACIÓN
Comprueba que el plan cubre los requisitos, respeta las exclusiones, reutiliza
componentes verificados y permite demostrar todos los criterios de aceptación.
Resuelve dudas y marcadores pendientes. Si la spec cambió, revisa su impacto.
Tras aprobar el plan, deriva TASKS.md con IDs, dependencias, referencias a RF/CA
y comprobaciones. No marques una tarea terminada sin realizar su validación;
si está bloqueada, registra el motivo.
-->
