# PLAN: Registro por texto con IA

**SPEC de referencia:** `docs/features/015-ai-text-entry/SPEC.md`
**Versión de la spec revisada:** aprobada de nuevo el 2026-12-08 con el acceso desde la pestaña «IA» (sin commit todavía; RF-01 a RF-11, CA-01 a CA-19)
**Estado:** Aprobado <!-- Borrador | En revisión | Aprobado -->
<!-- 2026-12-08: aprobado y reabierto el mismo día: la hoja inferior del «+» se sustituye por la pestaña «IA» con su
propio «+» (cambio de RF-01 en la SPEC).
2026-12-08: aprobado de nuevo por la persona junto con la SPEC. -->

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
| `MovementFormViewModel`, `MovementFormUiState`, `MovementFormContent`, `MovementFormScreen` | `ui/movements/` | Alta y edición (007). Se reutiliza para revisar la sugerencia: valores iniciales y forma de guardar nuevas, mismas reglas |
| `MovementsRepository` / `MovementsRepositoryImpl` | `domain/movements/`, `data/movements/` | `createMovement` aplica el alta a los meses cargados y guarda el último medio usado; `lastUsedPaymentMethodId`. Se añade una operación para registrar un movimiento creado por otra vía |
| `MovementDates` | `domain/movements/MovementDates.kt` | Día ↔ instante (hoy: instante actual; pasado: 12:00); se reutiliza para `occurredOn` al confirmar |
| `MoneyInput`, `Money` | `domain/money/` | Monto en unidad menor y texto del campo; se reutiliza para rellenar el monto |
| `PaymentMethodsRepository` / `PaymentMethodsRemoteDataSource` | `domain/paymentmethods/`, `data/paymentmethods/` | Lista de medios. Se añade la lectura del medio predeterminado (`GET …/me/default-payment-method`) |
| `MainViewModel`, `MovementRoute`, `ManagementRoute` | `ui/main/` | Rutas en memoria, `managementRouteInstance`, `managementBack`, `closeManagement`, `MainNotice` |
| `MainScreen` (`floatingActionButton`, `managementContent`, huecos de pestaña) | `ui/main/MainScreen.kt` | El «+» (`HomeFab`, hoy solo en Inicio y Movimientos), el montaje de cada ruta con su clave de ViewModel y los huecos `movementsContent`/`budgetsContent`/`reportsContent` |
| `MainDestination`, `MainBottomBar`, `TabPlaceholder` | `ui/main/` | Quinta pestaña `Assistant` (etiqueta `tab_assistant` = «Asistente»), hoy con `TabPlaceholder`; las etiquetas crecen con la fuente solo hasta donde caben las cinco |
| `ConnectivityObserver` | `data/network/ConnectivityObserver.kt` | `isOnline`; sin conexión no se llama al backend |
| `NotificationsRepositoryImpl` / `NotificationsViewModel` | `data/notifications/`, `ui/notifications/` | Patrón de datos solo remotos (sin disco), recarga en `ON_START` y al recuperar conexión, `busyId` |
| `AppContainer` | `AppContainer.kt` | DI manual (`apiClient` con `SessionAuth`), `onSessionEnded` |
| Contrato | `docs/backend/api-contract.md` §3.7 y §3.4, `openapi.yaml` | Sincronizados con el backend `87fa7ef` el 2026-12-08 |
| Tests | `app/src/test/…/ui/movements/MovementFormViewModelTest.kt`, `Fakes.kt`; `…/data/movements/*Test.kt`; `app/src/androidTest/…/ui/main/TestMainHost.kt` | Base para los nuevos y para la regresión del formulario |

**Convenciones y patrón de referencia:** capas `domain`/`data`/`ui` por funcionalidad,
DI manual, resultados tipados (los fallos de red nunca se lanzan, sí
`CancellationException`), `StateFlow` + `collectAsStateWithLifecycle`, contenido
stateless, una sola operación a la vez con el indicador fijado antes de lanzar la
corrutina. Referencias: notificaciones (012) para datos solo remotos y movimientos
(007) para el formulario.

## Solución propuesta

<!-- Explica el enfoque y sus motivos. Describe las responsabilidades y el
recorrido de datos y eventos hasta la interfaz. Usa un diagrama si aporta claridad. -->

```
Pestaña «IA» (AiTabContent ── AiTabViewModel: cuota y pendientes)
   │ «+»                         │ tocar una pendiente
   ▼                             ▼
MovementRoute.AiText(null)    MovementRoute.AiText(suggestionId)   (ruta en memoria, ligada a la familia)
                      │
             AiTextScreen ── AiTextViewModel ──► AiSuggestionsRepository ──► backend §3.7
               │  texto, cuota, revisión abierta          (pendientes en memoria,
               │  y su origen (texto o lista)              compartidas por ambos ViewModels)
               └─ revisión = MovementFormScreen(modo sugerencia)
                      │ guardar = confirmar sugerencia
                      └─► AiSuggestionsRepository.confirm ──► MovementsRepository.recordCreated
```

- **Pestaña «IA» (RF-01, RF-03, RF-09).** La quinta pestaña (`MainDestination.Assistant`,
  que conserva su nombre interno porque el asistente de la 017 vivirá en ella) cambia
  su etiqueta a «IA» y deja `TabPlaceholder` por un hueco `assistantContent`, como
  Movimientos o Presupuestos. Muestra la cuota y las pendientes de la familia activa
  (`AiTabViewModel`, clave `main-<generación>-ai-tab-<familia>-<activeFamilyInstance>`)
  y el «+» de `MainScreen` aparece también en ella, pero llama a `openAiText()` en
  lugar de al alta manual. El «+» de Inicio y Movimientos no cambia.
- **Una ruta, dos vistas.** `MovementRoute.AiText(suggestionId)` muestra la pantalla
  del texto (RF-02, RF-03) y, cuando hay una sugerencia en revisión, el formulario de
  la 007 encima. La revisión es estado del `AiTextViewModel` (`reviewing`, con su
  origen), no otra ruta: el texto y la cuota sobreviven mientras se revisa. Con
  `suggestionId` (tocada en la lista de la pestaña) la ruta empieza ya en la revisión
  y con origen «lista»: cerrarla, descartarla o perderla (`Gone`) cierra la ruta y
  vuelve a la pestaña; con origen «texto» se vuelve al texto (RF-08, RF-10).
- **El formulario se reutiliza, no se copia.** `MovementFormViewModel` gana dos
  parámetros opcionales:
  - `prefill`: valores iniciales de la sugerencia (tipo, monto en texto o vacío,
    concepto, categoría, etiqueta, fecha) y avisos de la revisión (confianza baja,
    monto en otra moneda). El filtro actual del formulario ya descarta una categoría
    o etiqueta no activa (CA-05); la fecha futura se recorta a hoy al preparar el
    `prefill`.
  - `submit`: cómo se guarda un alta. Por defecto `movements.createMovement` (007 sin
    cambios); en la revisión, `confirm` de la sugerencia. Devuelve un resultado que
    además de éxito y `MovementFailure` puede decir «la sugerencia ya no está»
    (vencida, descartada o inexistente), que cierra la revisión y avisa en el texto.
  Con `prefill`, «sin cambios» para el descarte es lo propuesto, y el título y el
  botón dicen «Revisar sugerencia» / «Confirmar» con el badge «Sugerido por IA» y el
  texto original (RF-04, RF-06).
- **Medio de pago (RF-05, CA-18):** en modo sugerencia, si el último usado no existe
  o no está activo, el formulario pide el predeterminado a
  `PaymentMethodsRepository.defaultPaymentMethodId` y lo propone si está activo. El
  alta manual no lo pide (la 007 no cambia).
- **Confirmar (RF-07).** Se envían siempre todos los valores del formulario: `amount`,
  `currency` (la de la familia), `categoryId`, `tagId` (con `null` explícito),
  `occurredOn` (con `MovementDates`), `title`, `paymentMethodId` y `note` (solo si no
  está vacía). La respuesta es el movimiento completo; se convierte con el mismo
  mapeo que los movimientos y se entrega a `MovementsRepository.recordCreated`, que lo
  añade a los meses cargados y guarda el medio como último usado, igual que un alta.
  Al terminar se cierra la ruta (`closeManagement`) y `MainNotice` avisa del guardado.
- **Pendientes (RF-09, RF-10).** El repositorio guarda en memoria, por familia, la
  lista que dio el backend más las sugerencias creadas en esta sesión; quita las
  confirmadas, descartadas o «ya no está», y la pestaña oculta las vencidas
  (`expiresAt` ≤ ahora). Como la pestaña y la ruta leen el mismo flujo, lo que pasa en
  la revisión se ve en la lista al volver sin recargar.
  Orden: `expiresAt` descendente (equivale a la creación, porque vencen a las 24 h;
  el backend no da `createdAt`).
- **Cuota (RF-03).** El repositorio la expone como flujo en memoria para la pestaña y la
  pantalla; `GET …/ai-usage` al abrir cualquiera de las dos, en `ON_START`, al
  recuperar conexión y tras cada «Sugerir». Un 429 `USAGE_LIMIT_EXCEEDED` trae `details.resetsAt` y deja la
  cuota en 0 sin esperar otra consulta.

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
| `domain/ai/AiSuggestion.kt`, `AiUsage.kt`, `AiSuggestionFailure.kt`, `AiSuggestionsRepository.kt` | Crear | Modelo (id, tipo, monto, categoría, etiqueta, fecha, concepto, confianza, `expiresAt`, texto), cuota, fallos tipados y contrato | RF-02 a RF-11 |
| `domain/ai/AiReview.kt` | Crear | Reglas puras: confianza baja (< 0,7), monto en otra moneda, fecha futura → hoy, texto válido (1–500 tras recortar) | RF-02, RF-04 a RF-06, CA-19 |
| `data/ai/AiSuggestionsRemoteDataSource.kt` | Crear | `GET …/ai-usage`, `GET …/suggestions`, `POST …/suggestions/text`, `POST …/:id/confirm`, `DELETE …/:id`; mapeo de `AI_ASSISTANCE.*` y de los fallos de movimientos de `confirm` | RF-02 a RF-09 |
| `data/ai/AiSuggestionsRepositoryImpl.kt` | Crear | Pendientes en memoria, sin conexión → `Offline` sin llamar, `confirm` + `recordCreated`, `clear()` al terminar la sesión | RF-07, RF-09 a RF-11 |
| `domain/movements/MovementsRepository.kt`, `data/movements/MovementsRepositoryImpl.kt` | Modificar | `recordCreated(familyId, movement)`: aplica a meses cargados y guarda el último medio (lo que hoy hace `createMovement` tras la red) | RF-07 |
| `data/movements/MovementsRemoteDataSource.kt` | Modificar | Exponer el mapeo del movimiento (DTO → `Movement`) para reutilizarlo con la respuesta de `confirm` | RF-07 |
| `domain/paymentmethods/PaymentMethodsRepository.kt`, `data/paymentmethods/*` | Modificar | `defaultPaymentMethodId(familyId)` (sin caché; sin conexión, `Offline`) | RF-05, CA-18 |
| `ui/movements/MovementFormViewModel.kt`, `MovementFormUiState.kt`, `MovementFormContent.kt`, `MovementFormScreen.kt` | Modificar | `prefill` y `submit` opcionales; badge, texto original, avisos de confianza y de moneda, títulos de revisión | RF-04 a RF-07, CA-06, CA-19 |
| `ui/ai/AiTabScreen.kt`, `AiTabContent.kt`, `AiTabViewModel.kt`, `AiTabUiState.kt` | Crear | Pestaña «IA»: cuota, lista de pendientes con descartar, estado vacío con invitación al «+», recarga en `ON_START` y al recuperar conexión | RF-01, RF-03, RF-09 |
| `ui/ai/AiTextScreen.kt`, `AiTextContent.kt`, `AiTextViewModel.kt`, `AiTextUiState.kt`, `AiTexts.kt` | Crear | Campo y contador, cuota, aviso de privacidad, revisión abierta con su origen, avisos de error | RF-02, RF-03, RF-08, RF-10 |
| `ui/main/MainDestination.kt`, `res/values/strings.xml` (`tab_assistant`) | Modificar | Etiqueta «IA» de la quinta pestaña (el enum `Assistant` no cambia) | RF-01 |
| `ui/main/MovementRoute.kt`, `MainViewModel.kt`, `MainUiState.kt`, `MainScreen.kt` | Modificar | `MovementRoute.AiText(suggestionId)`, `openAiText(suggestionId)`, `MainNotice.AiMovementSaved`; «+» también en la pestaña «IA» (abre la IA); hueco `assistantContent` | RF-01, RF-07 |
| `AppContainer.kt` | Modificar | Repositorio nuevo y su `clear()` en `onSessionEnded` | RF-11 |
| `res/values/strings.xml` | Modificar | Textos | Todos |
| `AGENTS.md`, `docs/ROADMAP.md`, `README.md` | Modificar | Documentación al cerrar | — |

## Datos y contratos

<!-- Completa solo lo aplicable. Si un punto no aplica, indica el motivo. -->

- **Modelos y contratos de entrada y salida:** rutas bajo `/families/:familyId`
  (contrato §3.7, `87fa7ef`):

  | Operación | Ruta | Cuerpo | Respuesta |
  | --- | --- | --- | --- |
  | Cuota | `GET /ai-usage` | — | `limit`, `used`, `remaining`, `resetsAt` |
  | Pendientes | `GET /suggestions` | — | lista de `Suggestion` |
  | Sugerir | `POST /suggestions/text` | `rawText` (1–500) | 201 `Suggestion` |
  | Confirmar | `POST /suggestions/:id/confirm` | `amount`, `currency`, `categoryId`, `tagId`, `occurredOn`, `title`, `paymentMethodId`, `note`? | 201 movimiento completo |
  | Descartar | `DELETE /suggestions/:id` (sin `Content-Type`) | — | 204 |
  | Medio predeterminado | `GET /me/default-payment-method` | — | `paymentMethodId` o `null` |

  `Suggestion`: `id`, `type`, `amount` (`Money`), `categoryId?`, `tagId?`,
  `occurredOn`, `title?`, `confidence`, `expiresAt`, `rawInput`. Se ignoran las de
  `source = RECEIPT` (016). Una sugerencia mal formada se omite de la lista; la
  respuesta de «Sugerir» mal formada es `InvalidData`.
- **Fallos (`AiSuggestionFailure`):** `Offline`, `Network`, `Unparseable`
  (`UNPARSEABLE_TEXT`), `UsageLimit(resetsAt)` (429), `ProviderUnavailable` (503),
  `Gone` (`SUGGESTION_EXPIRED`, `SUGGESTION_NOT_PENDING`, `SUGGESTION_NOT_FOUND`),
  `CategoryRequired`, `Movement(MovementFailure)` para los de `confirm` que ya
  traduce la 007 (medio no activo o inexistente, sin predeterminado, categoría,
  etiqueta, moneda, 403), `InvalidData`, `Unauthorized`, `Unknown`.
- **Identificadores, relaciones y restricciones:** las sugerencias son de la persona
  y la familia; `confirm` solo crea movimientos de la familia de la ruta.
- **Origen de los datos mostrados y transformaciones:** sugerencias, cuota y
  predeterminado del backend; categorías, medios y moneda de sus repositorios y de la
  cabecera. Monto del `prefill`: `MoneyInput.format` si la moneda coincide con la de
  la familia; si no, vacío y aviso (CA-19).
- **Persistencia, consultas y actualizaciones:** nada nuevo en disco (SPEC). El
  movimiento confirmado entra en `movements_cache` por `recordCreated`, como un alta.
- **Convivencia entre datos locales y remotos:** el backend manda; la lista en memoria
  se reemplaza en cada recarga correcta.
- **Compatibilidad y migraciones de datos existentes:** no aplica (sin datos nuevos
  guardados).

## Estado, operaciones y errores

<!-- Cómo se implementan los comportamientos aprobados en la spec.
Referencia RF/CA y aplica las consideraciones relevantes de MOBILE_GUIDELINES.md. -->

- **Gestión del estado de interfaz y navegación:** `AiTabUiState` con `usage`
  (`Loading`/`Available`/`Exhausted(resetsAt)`/`Unknown`), `pending`
  (`Loading`/`Empty`/`Content`/`Error`), `busyId` (descartar), confirmación de
  descarte y un aviso de una sola vez. `AiTextUiState` con `text`, `usage`,
  `isSuggesting`, `reviewing` (sugerencia, origen y n.º de apertura), confirmación de
  salir con texto y un aviso de una sola vez. La pestaña cambia con la familia activa
  como las demás. La ruta `AiText` es `ManagementRoute`: oculta cabecera y barra,
  impide cambiar de familia y se cierra si la familia desaparece; al cerrarla se
  vuelve a la pestaña «IA». Atrás: en la revisión lo gestiona el formulario
  (`requestClose`), que al cerrarse vuelve al texto o, con origen «lista», cierra la
  ruta; en el texto, con algo escrito pide confirmar y, si no, `managementBack`.
- **Conservación y restauración del estado:** el `AiTextViewModel` (clave
  `main-<generación>-ai-text-<familia>-<apertura>`), el de la pestaña y el formulario de revisión
  (clave `…-ai-review-<apertura>-<sugerencia>-<n.º de revisión>`) sobreviven a la
  recreación; al terminar el proceso se vuelve a Inicio (rutas en memoria) y la
  sugerencia sigue en el backend (CA-16). Como las demás rutas de movimientos, la
  ruta se cierra si su familia desaparece o termina la sesión; un cambio de moneda
  se detecta al confirmar (`SHARED.CURRENCY_MISMATCH` → `onCurrencyMismatch` vuelve
  a consultar la cabecera) y al abrir una sugerencia en otra moneda (CA-19).
- **Ejecución, concurrencia y cancelación de operaciones:** una sola operación a la
  vez por pantalla (`isSuggesting`, `busyId`, `isSaving`), fijada antes de lanzar la
  corrutina (CA-08). Las recargas de cuota y pendientes no bloquean el campo ni el «+»
  de la pestaña. En
  `viewModelScope`; `CancellationException` se relanza.
- **Errores, reintentos y prevención de duplicados:** `confirm` es idempotente en el
  backend: «Confirmar» de nuevo tras un fallo de red devuelve el mismo movimiento y
  `recordCreated` lo reemplaza por id si ya estaba (CA-15). `Gone` cierra la revisión,
  quita la sugerencia y avisa en el texto (CA-14). `Movement(f)` usa los avisos y la
  limpieza de campos de la 007. `UsageLimit` deja la cuota agotada (CA-13). Ningún
  fallo borra el texto ni lo editado.
- **Otras consideraciones mobile aplicables y su solución:** recarga en `ON_START` y
  al recuperar conexión (primera emisión ignorada, como la 012); foco al campo al
  abrir y «Sugerir» visible con `imePadding`; badge y avisos como texto con
  `liveRegion` para TalkBack; contador anunciado; aviso fijo de privacidad; el texto no
  se registra en logs ni en `toString()` de los modelos.

## Dependencias y configuración

<!-- Librerías, servicios, permisos o configuración afectados. Verifica compatibilidad
con el proyecto y justifica las incorporaciones. No agregues dependencias por defecto. -->

- Ninguna dependencia ni permiso nuevo. Ktor, kotlinx.serialization, Compose
  Material 3 y Lifecycle ya están en `gradle/libs.versions.toml`.
- Para probar con IA real, el backend local necesita `AI_PROVIDER=groq` o `gemini` y
  su clave en su `.env` (fuera de este repositorio). Con `fake` el flujo funciona, pero
  sin categoría ni concepto.

## Estrategia de validación

<!-- Una fila por criterio de la spec. Selecciona el método capaz de demostrarlo:
test unitario, integración, UI o prueba manual. No todos requieren todos los métodos.
Identifica tests existentes y separa los nuevos propuestos. Incluye regresiones relevantes.
Una captura aislada no demuestra persistencia ni ausencia de peticiones de red. -->

| Criterio | Método y test existente o propuesto | Entorno y datos necesarios | Evidencia prevista |
| --- | --- | --- | --- |
| CA-01 | UI: `MainBottomBarTest` (etiqueta «IA») y `MainScreenBehaviorTest` («+» en la pestaña «IA» abre la IA; en Inicio y Movimientos, el alta manual) + regresión del alta desde el dashboard | `TestMainHost` | Test en verde |
| CA-02 | Unit `AiReviewTest` (longitudes); UI `AiTextContentTest` | JVM / emulador | Tests en verde |
| CA-03 | Unit `AiTabViewModelTest` y `AiTextViewModelTest` (cuota disponible y agotada); UI `AiTabContentTest` y `AiTextContentTest` | Repositorio falso | Tests en verde |
| CA-04 | Unit `MovementFormViewModelTest` (prefill, tipo de ingreso sin categoría); manual con IA real | Backend local con `groq`/`gemini` | Tests + captura |
| CA-05 | Unit `MovementFormViewModelTest` (categoría archivada, fecha futura) | Fakes | Tests en verde |
| CA-06 | Unit `AiReviewTest` (0,69/0,7); UI del aviso | JVM / emulador | Tests en verde |
| CA-07 | Unit `AiSuggestionsRemoteDataSourceTest` (cuerpo completo con `MockEngine`) y `AiSuggestionsRepositoryImplTest` (`recordCreated`); manual | Backend local | Tests + movimiento en el listado |
| CA-08 | Unit `MovementFormViewModelTest` (doble «Confirmar» → una llamada) | Fakes | Test en verde |
| CA-09 | Unit `AiTextViewModelTest` (descartar con origen «texto» y con origen «lista») | Fakes | Test en verde |
| CA-10 | Unit `AiTextViewModelTest` y `AiTabViewModelTest` (cerrar → sigue en la lista, se reabre con origen «lista» y al cerrar vuelve) | Fakes | Test en verde |
| CA-11 | Unit `AiTabViewModelTest`; UI `AiTabContentTest` (confirmación y estado vacío) | Fakes | Tests en verde |
| CA-12 | Manual con dos cuentas en la misma familia | Backend local, usuarios `DEV_TEST*`/`DEV_TEST2*` | Registro en `TASKS.md` |
| CA-13 | Unit remoto (400, 429 con `details`, 503) y `AiTextViewModelTest` (sin conexión no llama) | `MockEngine`, conectividad falsa | Tests en verde |
| CA-14 | Unit remoto (`Gone`) y ViewModels (cierra y quita) | `MockEngine`, fakes | Tests en verde |
| CA-15 | Unit repositorio (reintento con el mismo id → un solo movimiento); manual cortando la red | Fakes; emulador en modo avión | Tests + registro |
| CA-16 | UI con `activityRule.scenario.recreate()` (texto y revisión conservados); manual de proceso terminado | Emulador | Test + registro |
| CA-17 | UI: descripciones y `liveRegion`; manual con TalkBack y fuente máxima | Emulador | Test + registro de la persona |
| CA-18 | Unit `MovementFormViewModelTest` (último usado / predeterminado / ninguno) | Fakes | Tests en verde |
| CA-19 | Unit `AiReviewTest` y `MovementFormViewModelTest` (otra moneda → monto vacío y aviso) | Fakes | Tests en verde |

**Comprobaciones de regresión:** `MovementFormViewModelTest`, `MovementsRepositoryImplTest`
y los tests de UI de movimientos y de `MainScreen` siguen en verde: el alta manual, la
edición y el alta desde el dashboard no cambian.

**Comandos verificados para compilar y ejecutar tests:** los de `AGENTS.md`:
`./gradlew :app:assembleDebug`, `./gradlew :app:testDebugUnitTest`,
`./gradlew :app:lintDebug` y `./gradlew :app:connectedDebugAndroidTest`.

**Pruebas en dispositivo, emulador o simulador:** emulador con el backend local
(`adb reverse tcp:3000 tcp:3000`) y `AI_PROVIDER=groq` o `gemini`: flujo completo,
pendientes, cuota, corte de red al confirmar, dos cuentas, TalkBack y fuente máxima.

**Limitaciones del entorno:** la voz de TalkBack no se puede leer desde el emulador
(la prueba la hace la persona); agotar la cuota real exige 30 sugerencias o bajar
`AI_DAILY_LIMIT` en el backend local; no se sabe qué `AI_PROVIDER` usa producción.

## Orden de implementación

<!-- Etapas y dependencias principales. El desglose ejecutable se escribe en TASKS.md.
Incluye puntos de comprobación para avanzar con cambios pequeños. -->

1. **Dominio:** modelos, fallos, contrato y `AiReview`. Comprobación: tests unitarios.
2. **Datos:** data source remoto, repositorio, `recordCreated`, predeterminado de
   medios de pago y cableado en `AppContainer`. Comprobación: tests con `MockEngine`
   y regresión de movimientos.
3. **Formulario:** `prefill` y `submit` en el formulario de la 007, sin cambiar el
   alta manual. Comprobación: `MovementFormViewModelTest` completo en verde.
4. **Pantalla del texto:** ViewModel, contenido y revisión con su origen.
   Comprobación: tests de ViewModel y de UI.
5. **Pestaña «IA» y navegación:** pestaña con cuota y pendientes, etiqueta «IA», «+»
   en la pestaña, ruta `AiText` y aviso de guardado. Comprobación: tests de la pestaña
   y de `MainScreen`.
6. **Prueba de extremo a extremo y documentación:** emulador con backend local e IA
   real, `TASKS.md`, `AGENTS.md`, `ROADMAP.md`.

## Riesgos y decisiones pendientes

<!-- Riesgos concretos de esta solución y cómo se resolverán, sin listas genéricas.
Escribe Ninguna en las decisiones pendientes cuando estén resueltas. -->

- **Riesgos y medidas acordadas:**
  - Tocar `MovementFormViewModel` puede romper el alta o la edición: los dos
    parámetros son opcionales con el comportamiento actual por defecto y la suite
    existente es la red de seguridad.
  - Dos confirmaciones simultáneas no están protegidas en el backend: la app permite
    una sola a la vez.
  - La latencia del proveedor (hasta ~5,6 s medidos por el backend): indicador
    mientras dura y el mismo timeout de petición que el resto de la app (15 s); el
    503 y el timeout muestran «Reintentar».
  - Las sugerencias del recibo (016) llegarán por la misma lista: se ignoran por
    `source` hasta esa spec.
- **Decisiones pendientes:** Ninguna. El 2026-12-08 se decidió primero una hoja
  inferior en el «+» y luego, el mismo día, sustituirla por la pestaña «IA» con su
  propio «+» (RF-01 de la SPEC); el «+» de Inicio y Movimientos no cambia.
