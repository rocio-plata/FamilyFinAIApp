# PLAN: Notificaciones en la app

**SPEC de referencia:** `docs/features/012-notifications/SPEC.md`
**Versión de la spec revisada:** aprobada el 2026-12-01 (aún sin commit)
**Estado:** Aprobado <!-- Borrador | En revisión | Aprobado -->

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

Rutas relativas a `app/src/main/java/com/rocioplata/familyfinaiapp/` salvo indicación.

| Componente o archivo existente | Ruta verificada | Responsabilidad y uso previsto |
| --- | --- | --- |
| `InvitationsRepository` / `InvitationsRepositoryImpl` | `domain/family/`, `data/family/` | `received()` (lista y fija el contador), `accept(invitation)` (añade la familia a la cabecera y refresca) y `decline(id)`. `accept` y `decline` se conservan; `received()` deja de hacer falta. |
| `FamilyAccessRemoteDataSource` | `data/family/` | Cliente de `me/invitations`, `accept` y `decline` con `FamilyAccessResult`/`FamilyAccessFailure` (incluye `InvitationNotFound/Expired/NotPending/NotForUser`). Se reutiliza para responder. |
| `InvitationsViewModel`, `InvitationsUiState`, `InvitationsScreen`, `InvitationsContent` | `ui/family/` | Pantalla «Invitaciones» (335 líneas de contenido): carga, `busyId` de una sola operación, confirmación de rechazo, aviso «Cambiar a esta familia», recarga ante invitación vencida (RF-21 de la 009), recarga al volver a primer plano y al recuperar la conexión. Es el patrón de referencia y gran parte de su lógica y de la tarjeta pasa a «Notificaciones». |
| `HeaderRepository` y su implementación | `domain/header/`, `data/header/` | Fuente del contador de la campana: `HeaderData.pendingInvitations` (`Timed<Int>`), guardado en `header_cache` con la clave `pending_invitations`, con versión por recurso para que un refresco antiguo no pise un cambio local, y `setPendingInvitations(count)`. `HeaderRemoteDataSource.pendingInvitations()` cuenta hoy `GET /me/invitations`. |
| `MainViewModel`, `MainUiState`, `ManagementRoute`/`InvitationsRoute` | `ui/main/` | `openInvitations()` abre `InvitationsRoute` (ruta en memoria sin familia) desde la campana y desde «Ver invitaciones» sin familias. `MainScreen` la dibuja con `InvitationsScreen` y la clave `…-invitations-<instancia>`. |
| `MainHeader` (`NotificationsIcon`) y `strings.xml` | `ui/main/MainHeader.kt`, `res/values/strings.xml` | La campana ya muestra el contador y tiene etiqueta accesible, pero la plural dice «n invitaciones pendientes» (`header_notifications_count_description`). |
| `NoFamiliesContent` | `ui/main/NoFamiliesContent.kt` | Botón «Ver invitaciones» (`no_families_invitations`) que abre la misma ruta. |
| `AppContainer` | `AppContainer.kt` | DI manual; `onSessionEnded` ya vacía la cabecera. Aquí se registra el repositorio nuevo. |
| Tests existentes | `app/src/test/.../ui/family/InvitationsViewModelTest.kt`, `…/data/family/InvitationsRepositoryImplTest.kt`, `…/data/header/*`, `…/ui/main/MainViewModelTest.kt`; `app/src/androidTest/.../ui/family/InvitationsContentTest.kt`, `…/ui/main/*` | Se adaptan o migran a «Notificaciones»; los fakes de datos están en `…/data/family/FamilyDataFakes.kt`. |

**Convenciones y patrón de referencia:** el de 009 (y el de «Perfil»): capas
`domain/<x>`, `data/<x>`, `ui/<x>`; resultado tipado sin lanzar por red; sin
conexión devuelve `Offline` sin llamar al backend; ViewModel con `StateFlow`, una
sola operación a la vez con el indicador fijado antes de lanzar la corrutina,
evento de una sola vez, clave de ViewModel por sesión y apertura de la ruta;
`XContent` stateless; rutas en memoria de `MainViewModel`.

## Solución propuesta

<!-- Explica el enfoque y sus motivos. Describe las responsabilidades y el
recorrido de datos y eventos hasta la interfaz. Usa un diagrama si aporta claridad. -->

**Enfoque.** «Invitaciones» se convierte en «Notificaciones» reutilizando su
esqueleto en lugar de añadir una segunda pantalla. Un `NotificationsRepository`
nuevo (dominio + datos) lista, pagina y marca como leídas; no guarda nada en
disco. `InvitationsRepository` conserva solo aceptar y rechazar. El contador de
la campana sigue siendo del `HeaderRepository`, que pasa a obtenerlo del recurso
de no leídas (BG-02) en vez de contar `GET /me/invitations`; así se mantienen su
caché de un número, su versión por recurso y los refrescos al iniciar, en
`ON_START` y al recuperar la conexión (RF-06, RF-07).

```
Backend ──(lista paginada, no leídas, marcar leída/todas)──▶ NotificationsRepository
                                                                   │  Flow no: suspend list(page) / markRead / markAllRead
HeaderRepository ◀─ setUnreadNotifications(n) ─────────────────────┤
   ▲  refresh: GET no leídas (BG-02)                               ▼
   │                                              NotificationsViewModel (StateFlow<NotificationsUiState>)
InvitationsRepository.accept/decline ──────────────────────────────┘        │
                                                                  NotificationsContent (stateless)
```

**Modelo de lo mostrado (dominio, sin DTO):** `AppNotification` con
identificador, instante de creación y `isRead`, y un tipo sellado:
- `InvitationReceivedNotification(invitation: ReceivedInvitation, state)` con estado
  `Pending`, `Accepted`, `Declined`, `Revoked`, `Expired` (RF-03; solo `Pending`
  y vigente ofrece «Aceptar» y «Rechazar»);
- `InvitationRespondedNotification(familyName, responderName, accepted)`
  (RF-04).
El texto de cada una (por ejemplo «<nombre> aceptó tu invitación a <familia>»)
sale de recursos de la app y de esos datos, no del backend. Un tipo que la app
no conoce **no se muestra** (decisión propuesta, ver Riesgos).

**Lectura (RF-05, RF-06, RF-08).**
- Tocar una informativa la marca leída de forma **optimista** (se ve leída y el
  contador baja al instante con `setUnreadNotifications`) y se avisa al backend.
  Si falla, la lectura visible se conserva y el id queda en una lista en memoria
  del ViewModel que se reintenta al refrescar, volver a primer plano o recuperar
  la conexión; si el fallo persiste se informa con un aviso, sin revertir.
- «Marcar todas como leídas» es una operación del tipo una-a-la-vez: al
  confirmarla el backend, las informativas cargadas pasan a leídas (la lista no se
  recarga, para no perder las páginas ni la posición) y se refresca la cabecera para
  obtener el contador exacto (las invitaciones pendientes siguen no leídas, BG-03).
- El contador autoritativo es el del backend: tras cada carga o respuesta se
  vuelve a pedir y sustituye al local.

**Responder una invitación (RF-03, RF-05).** Se reutiliza
`InvitationsRepository.accept/decline` y la lógica de `InvitationsViewModel`
(una operación a la vez, confirmación de rechazo, aviso «Cambiar a esta
familia»). Tras éxito la fila pasa localmente a `Accepted` o `Declined` y a
leída, y el contador baja en 1 (lo hace `InvitationsRepository`); la lista **no se
recarga** para no perder las páginas ya cargadas ni la posición. Ante
`InvitationNotFound/Expired/NotPending/NotForUser` se informa y se recarga (CA-04),
como en RF-21 de la 009. Mientras se responde, las recargas se ignoran.

**Navegación (RF-01, CA-10).** `InvitationsRoute` pasa a `NotificationsRoute`
(misma regla: ruta en memoria, sin familia, solo si no hay otra abierta, atrás
vuelve a la pestaña de origen). `MainViewModel.openInvitations()` →
`openNotifications()`. «Ver invitaciones» en `NoFamiliesContent` pasa a «Ver
notificaciones» y abre la misma ruta (cambio de texto derivado de CA-10: ya no
existe «Invitaciones» como pantalla). Se eliminan `InvitationsScreen`,
`InvitationsViewModel`, `InvitationsUiState` e `InvitationsContent`, tras migrar
su contenido; no se deja código muerto.

**Carga y paginación (RF-02, RF-07).** El backend pagina con `limit`/`offset` y
devuelve `total` (BG-01, BG-07): se pide `limit=20` y `offset` creciente, y hay
más mientras `offset + items < total`. El ViewModel pide la primera página al
abrir, en `ON_START` y al recuperar la conexión (con la misma guarda de
«ignorar si hay una carga u operación en curso» y la primera emisión de
conectividad ignorada). Una recarga **sustituye** la lista por la primera página
y reinicia el `offset`; hacer scroll hasta el final pide la siguiente y la añade al
final (sin duplicar por id). Con una lista a la vista, un fallo de carga la
conserva y avisa; sin lista, error con «Reintentar».

## Módulos y componentes afectados

<!-- Si el proyecto está modularizado, identifica los módulos afectados, sus
responsabilidades y la dirección de sus dependencias. Respeta los límites
existentes y justifica cualquier módulo o dependencia nueva. Si no está
modularizado, describe las carpetas o componentes afectados sin introducir
modularización fuera del alcance; marca la tabla de módulos como No aplica. -->

**Módulos: No aplica.** El proyecto tiene un único módulo `app/`; no se introduce modularización.

<!-- Distingue lo que se reutiliza, modifica o crea. Las rutas nuevas son propuestas.
Señala impacto sobre modelos, contratos o componentes compartidos. -->

| Componente o ruta | Acción | Cambio y responsabilidad | Requisito relacionado |
| --- | --- | --- | --- |
| `domain/notifications/AppNotification.kt` | Crear | Modelo sellado de las notificaciones y estado de una invitación recibida. | RF-02 a RF-04 |
| `domain/notifications/NotificationsRepository.kt` | Crear | `list(offset)` → página (`items`, `nextOffset`), `markRead(id)`, `markAllRead()`, con `NotificationsResult`/`NotificationsFailure` tipados (`Offline`, `Network`, `NotFound`, `Unauthorized`, `InvalidData`, `Unknown`). | RF-02, RF-05, RF-07 |
| `data/notifications/NotificationsRemoteDataSource.kt`, `NotificationsRepositoryImpl.kt` (+ DTOs) | Crear | Cliente Ktor sobre el `HttpClient` de API; mapea DTO → dominio con tipos desconocidos descartados y falla con `InvalidData` si un campo obligatorio falta; `Offline` sin llamar al backend; relanza `CancellationException`. Sin caché en disco. | RF-02 a RF-05, RF-08 |
| `domain/header/HeaderRepository.kt`, `HeaderData.kt`, `data/header/*` | Modificar | `pendingInvitations` → `unreadNotifications` y `setPendingInvitations` → `setUnreadNotifications`; `HeaderRemoteDataSource` lee `GET /me/notifications/unread-count` (`{ count }`, BG-02). Se **conserva** la clave `pending_invitations` y el esquema de `header_cache` para no invalidar copias existentes: un valor guardado es un entero y se corrige en el primer refresco. | RF-06 |
| `domain/family/InvitationsRepository.kt`, `data/family/InvitationsRepositoryImpl.kt`, `FamilyAccessRemoteDataSource.kt` | Modificar | Quitar `received()` (y su `receivedInvitations`/DTO si nada más los usa) y el ajuste del contador por `decrementCount` pasa a `setUnreadNotifications`; `accept`/`decline` se mantienen. | RF-03 |
| `ui/notifications/NotificationsViewModel.kt`, `NotificationsUiState.kt`, `NotificationsScreen.kt`, `NotificationsContent.kt` | Crear (migrando de `ui/family/Invitations*`) | Estado, entrada con estado y contenido stateless: carga/vacío/error/contenido, paginación, filas por tipo, «Marcar todas», confirmación de rechazo y avisos. | RF-01 a RF-07 |
| `ui/family/Invitations*.kt` | Eliminar | Sustituidos por los anteriores. | RF-01, CA-10 |
| `ui/main/FamilyRoute.kt`, `MainViewModel.kt`, `MainScreen.kt`, `NoFamiliesContent.kt`, `MainHeader.kt` | Modificar | `InvitationsRoute` → `NotificationsRoute`; `openInvitations` → `openNotifications`; clave `…-notifications-<instancia>`; texto del botón sin familias; `MainUiState.pendingInvitations` → `unreadNotifications`. | RF-01, RF-06 |
| `res/values/strings.xml` | Modificar | Textos de «Notificaciones» (título, vacío, cada tipo, «Marcar todas como leídas», estados leída/no leída, fallos) y plural de la campana «n sin leer». Se retiran los textos `invitations_*` que queden sin uso. | RF-02, RF-06 |
| `AppContainer.kt` | Modificar | Registrar `notificationsRepository` (con el `HttpClient` de API, conectividad y cabecera). Nada que vaciar en `onSessionEnded` (no hay estado propio). | RF-08 |
| `docs/backend/*`, `docs/ROADMAP.md`, `AGENTS.md` | Modificar | Documentar el contrato real cuando exista; estado del roadmap; actualizar «Arquitectura actual» (Notificaciones y navegación). | — |

## Datos y contratos

<!-- Completa solo lo aplicable. Si un punto no aplica, indica el motivo. -->

- **Modelos y contratos de entrada y salida:** los de la rama `feat/notifications`
  del backend (commit `c1c0276`, mergeada a `main` en `6ea0531`; leídos del
  código y del contrato el 2026-12-01, sin probar en ejecución; ver `BACKEND_GAPS.md`):
  - `GET /me/notifications?limit&offset` → `{ items, total, limit, offset }`; cada
    ítem: `id`, `type` (`INVITATION_RECEIVED`, `INVITATION_ACCEPTED`,
    `INVITATION_DECLINED`), `createdAt`, `isRead`, `family { id, name }`,
    `actor { displayName | null }` y, solo en la recibida, `invitation { id, role,
    status, expiresAt }` (`PENDING`, `ACCEPTED`, `DECLINED`, `REVOKED`, `EXPIRED`).
  - `GET /me/notifications/unread-count` → `{ count }`.
  - `POST /me/notifications/:id/read` y `POST /me/notifications/read-all` → `204`,
    idempotentes; errores `FAMILY_ACCESS.NOTIFICATION_NOT_FOUND` (404) e
    `INVALID_NOTIFICATION_ID` (400), que se mapean a `NotificationsFailure`.
  - `actor.displayName` nulo: la interfaz usa un texto genérico (como
    `invitedByName` en 009). La app no lee correos y `toString()` de los modelos no
    incluye nombres.
  - Una `INVITATION_RECEIVED` pasa sola a `isRead: true` al responderse, vencer o
    revocarse; marcarla leída es un no-op en el backend, por lo que la interfaz no
    la ofrece (RF-05) y tocarla no hace nada.
- **Identificadores, relaciones y restricciones:** cada notificación tiene un id
  propio; en una `InvitationReceived` ese id **coincide** con el de la invitación
  (`invitation.id`), que es el que usan `accept` y `decline`. Una lista no repite
  ids.
- **Origen de los datos mostrados y transformaciones:** backend → DTO → dominio
  en `data/notifications`; el ViewModel convierte a filas con textos y formato de
  fecha según la configuración regional (como `MoneyFormat`/`expiryFormatter`).
  El contador de la campana no se deriva de la lista: viene de `unread-count` (BG-02).
- **Persistencia, consultas y actualizaciones:** la lista **no se guarda**
  (RF-08, decisión del 2026-12-01). Solo persiste el número de la campana en
  `header_cache`, ya cubierto por la regla de 7 días y 24 h y excluido de las
  copias de seguridad.
- **Convivencia entre datos locales y remotos:** el backend manda. Los cambios
  optimistas (leída, respondida, contador) viven en memoria del ViewModel y se
  corrigen con la siguiente carga; la versión por recurso de la cabecera evita que
  un refresco en curso pise un cambio local.
- **Compatibilidad y migraciones de datos existentes:** la clave y el esquema de
  `header_cache` no cambian; solo se renombra el campo de dominio. Una copia con
  el contador antiguo se lee igual.

## Estado, operaciones y errores

<!-- Cómo se implementan los comportamientos aprobados en la spec.
Referencia RF/CA y aplica las consideraciones relevantes de MOBILE_GUIDELINES.md. -->

- **Gestión del estado de interfaz y navegación:** `StateFlow<NotificationsUiState>`
  con sección `Loading | Error(failure) | Empty | Content(rows, hasMore,
  isLoadingMore)`, `isRefreshing`, `busyId`, `isMarkingAll`, `pendingDecline`,
  `event`. Ruta en memoria `NotificationsRoute`; atrás vuelve a la pestaña de
  origen (RF-01, CA-01). Se consulta `collectAsStateWithLifecycle()`.
- **Conservación y restauración del estado:** el ViewModel (clave por sesión y
  apertura) sobrevive a recrear la actividad; la posición de desplazamiento y el
  diálogo de rechazo se conservan con el estado de Compose/ViewModel (CA de
  «recrear la pantalla»). Tras terminarse el proceso la ruta se pierde y se vuelve
  a Inicio; el contador se recupera con el refresco de cabecera.
- **Ejecución, concurrencia y cancelación de operaciones:** corrutinas en
  `viewModelScope`; una sola operación de cambio a la vez (`busyId` o
  `isMarkingAll` fijados **antes** de lanzar la corrutina, `getAndUpdate`/
  `compareAndSet` donde haga falta, como en 009); las cargas se descartan si hay
  otra en curso. `CancellationException` nunca se captura. Marcar leída sí puede
  solaparse con una carga: la lista recibida se reconcilia con los ids ya
  marcados localmente y pendientes de confirmar.
- **Errores, reintentos y prevención de duplicados:** `Offline`/`Network` con
  «Reintentar» sin lista, o aviso conservando la lista; fallos de responder →
  mensajes de `FamilyAccessFailure.messageRes()` ya existentes; marcar leída
  reintenta en el siguiente refresco y avisa si persiste; la paginación no añade
  ids repetidos; un doble toque no repite la operación (CA de pulsaciones
  repetidas, 009 CA-30).
- **Otras consideraciones mobile aplicables y su solución:** accesibilidad
  (descripción por fila con tipo, texto, fecha y «leída/no leída»; estado también
  por texto/icono; botones con etiqueta; áreas de 48 dp; fuente grande sin cortar);
  privacidad (sin correos, `toString` sin nombres, nada en logs, sin caché de la
  lista); idiomas y formatos (fechas relativas o absolutas con la configuración
  regional del dispositivo; plural de la campana); rendimiento (`LazyColumn`
  con claves estables y paginación bajo demanda).

## Dependencias y configuración

<!-- Librerías, servicios, permisos o configuración afectados. Verifica compatibilidad
con el proyecto y justifica las incorporaciones. No agregues dependencias por defecto. -->

- **Sin dependencias nuevas, sin permisos nuevos y sin cambios de Gradle** (la SPEC
  excluye push y `POST_NOTIFICATIONS`). Se reutilizan Ktor, kotlinx.serialization,
  DataStore, Compose Material 3 y el `ConnectivityObserver` ya configurados.
- **Backend:** BG-01 a BG-07 de `BACKEND_GAPS.md` están resueltas en la rama
  `feat/notifications` del backend (ya en `main`, `6ea0531`). Las pruebas contra
  el backend local requieren esa rama en ejecución; mientras, la app se construye y
  prueba con fakes y `ktor-client-mock`.

## Estrategia de validación

<!-- Una fila por criterio de la spec. Selecciona el método capaz de demostrarlo:
test unitario, integración, UI o prueba manual. No todos requieren todos los métodos.
Identifica tests existentes y separa los nuevos propuestos. Incluye regresiones relevantes.
Una captura aislada no demuestra persistencia ni ausencia de peticiones de red. -->

Tests nuevos propuestos salvo los marcados «existente (adaptar)».

| Criterio | Método y test existente o propuesto | Entorno y datos necesarios | Evidencia prevista |
| --- | --- | --- | --- |
| CA-01 | UI `NotificationsContentTest` (vacío/contenido) + `MainViewModelTest` (abrir desde cada pestaña, con y sin familias, atrás); manual en emulador | JVM, instrumentado y emulador con backend local | Salida de tests y captura de la campana → pantalla |
| CA-02 | UI `NotificationsContentTest` (orden y estado leída/no leída con texto/icono); unitario del ViewModel (orden) | Instrumentado con filas de varios tipos | Salida de tests |
| CA-03 | Unitario `NotificationsViewModelTest` (aceptar, rechazar con confirmación, aviso) migrando `InvitationsViewModelTest`; `InvitationsRepositoryImplTest` (adaptar) | JVM con fakes | Salida de tests; manual con 2 cuentas |
| CA-04 | Unitario: `InvitationNotFound/Expired/NotPending/NotForUser` → aviso, recarga y sin acciones | JVM con fakes | Salida de tests |
| CA-05 | Unitario de mapeo `NotificationsRemoteDataSourceTest` (aceptada/rechazada) + UI de la fila informativa; manual A invita y B responde | Mock engine; emulador + backend con BG-04 | Tests y captura |
| CA-06 | Unitario: marcar leída optimista, no navega, contador −1, «Marcar todas» (no toca pendientes); reintento tras fallo | JVM con fakes | Salida de tests |
| CA-07 | `HeaderRepositoryImplTest`/`HeaderRemoteDataSourceTest` (adaptar) para el contador; UI de `MainHeader` (0, 1, 100 y etiqueta accesible) | JVM e instrumentado | Salida de tests |
| CA-08 | `NotificationsViewModelTest` (recarga al volver a primer plano y al recuperar la conexión, ignorando la primera emisión) | JVM con conectividad falsa | Salida de tests; manual cortando la red |
| CA-09 | Unitario: al terminar la sesión no queda nada (`AppContainer.onSessionEnded`, cabecera vacía); manual con dos dispositivos o una segunda sesión | JVM; dos instancias de emulador | Test y observación manual |
| CA-10 | Unitario/UI: no existe `InvitationsRoute`; `NoFamiliesContent` abre «Notificaciones»; búsqueda de referencias en el código | JVM e instrumentado | Salida de tests y búsqueda sin resultados |
| CA-11 | Unitario: `NotificationsRepositoryImpl` y `InvitationsRepositoryImpl` devuelven `Offline` sin llamar al backend; ViewModel muestra error con «Reintentar» | JVM con `ktor-client-mock` | Salida de tests; manual en modo avión |
| CA-12 | Instrumentado con semántica de accesibilidad + manual con TalkBack y fuente máxima | Emulador | Salida de tests y capturas; **TalkBack con voz queda sin verificar si el emulador no la deja leer (como en 011)** |

**Comprobaciones de regresión:** aceptar y rechazar siguen igual que en 009 (CA-23
y CA-24 de la 009); cabecera (caché, versión por recurso, refresco al iniciar);
`MainScreenBehaviorTest`, `MainViewModelTest`, `HeaderRepositoryImplTest`,
`HeaderLocalDataSourceTest`; rutas de «Mi familia», «Perfil» y movimientos no
cambian.

**Comandos verificados para compilar y ejecutar tests:** los de AGENTS.md:
`./gradlew :app:assembleDebug`, `./gradlew :app:testDebugUnitTest`,
`./gradlew :app:lintDebug` y, con emulador, `./gradlew :app:connectedDebugAndroidTest`;
para uno concreto, `--tests "…NotificationsViewModelTest"`. (Los verifica la
implementación; aquí no se ejecutaron.)

**Pruebas en dispositivo, emulador o simulador:** emulador con el backend local
(`scripts/dev-reverse.sh`) y la rama `feat/notifications` del backend (BG-01 a BG-07): invitar con una cuenta y
responder con otra; marcar leída y «Marcar todas»; modo avión y recuperación;
recrear la actividad (`scenario.recreate()`); segundo plano y regreso; TalkBack y
fuente máxima. No hace falta hardware real.

**Limitaciones del entorno:** mientras la rama `feat/notifications` del backend no esté
levantada y probada, los CA que dependen de él (CA-03 a CA-09 de extremo a extremo)
solo se verifican con fakes y `ktor-client-mock`; quedarán anotados como «sin verificar de extremo a
extremo» en `TASKS.md`.

<!-- Esta sección planifica la validación. Durante la implementación, registra
en TASKS.md o en el informe de validación acordado los resultados y evidencias
reales. Distingue pruebas ejecutadas, fallidas, no ejecutadas y bloqueadas.
Compilar o tener tests en verde no sustituye revisar los criterios de la spec. -->

## Orden de implementación

<!-- Etapas y dependencias principales. El desglose ejecutable se escribe en TASKS.md.
Incluye puntos de comprobación para avanzar con cambios pequeños. -->

1. **Contrato del backend** (externo): copiar a `docs/backend/api-contract.md` y
   `openapi.yaml` de la app la sección «Notificaciones» de la rama del backend
   (hoy solo está allí). *Comprobación:* ambos documentos coinciden con el backend.
2. **Dominio y datos de notificaciones** (`AppNotification`, repositorio, remoto,
   DTO, `AppContainer`) con fakes y tests de mapeo, `Offline` y errores. *Comprobación:*
   `testDebugUnitTest` de datos.
3. **Contador de la campana**: renombrar el campo en cabecera, nuevo origen (BG-02),
   plural «n sin leer» y tests. *Comprobación:* tests de cabecera y de `MainHeader`.
4. **ViewModel de «Notificaciones»**: migrar la lógica de `InvitationsViewModel`,
   paginación, marcar leída y «Marcar todas». *Comprobación:* `NotificationsViewModelTest`.
5. **Pantalla y navegación**: `NotificationsContent/Screen`, `NotificationsRoute`,
   `NoFamiliesContent`, textos y retirada de `Invitations*` y de `received()`.
   *Comprobación:* tests de UI y `assembleDebug` + `lintDebug`.
6. **Verificación en emulador** con el backend local y registro de evidencias.
7. **Cierre documental**: `TASKS.md`, `ROADMAP.md`, `AGENTS.md` («Arquitectura actual»).

## Riesgos y decisiones pendientes

<!-- Riesgos concretos de esta solución y cómo se resolverán, sin listas genéricas.
Escribe Ninguna en las decisiones pendientes cuando estén resueltas. -->

- **Riesgos y medidas acordadas:**
  - *Desfase entre el contador y la lista*: el contador viene del backend y la lista
    puede ocultar tipos que la app no conoce, mostrando un número sin fila. Medida
    propuesta: pedir al backend que solo emita los tipos de esta versión y recargar
    contador y lista juntos; si se detecta, se registra como brecha.
  - *Condiciones de carrera al marcar leída durante una carga*: la lista recibida
    puede traer la notificación como no leída. Medida: reconciliar con los ids
    marcados localmente hasta que el backend los confirme.
  - *Marcar leída perdida si muere el proceso antes del reintento*: es aceptable
    (queda no leída en el backend); se documenta, no se persiste.
  - *Backend sin probar en ejecución*: el contrato está
    leído del código, no verificado. Medida: tests con `ktor-client-mock` según ese
    contrato y comprobación de extremo a extremo antes de cerrar (CA-03 a CA-09).
  - *Tipos futuros*: el backend pide tolerar tipos desconocidos; si agrega uno que
    cuente como no leído, el contador mostraría un número sin fila (ver el riesgo
    de desfase).
  - *Retirar «Invitaciones» toca navegación y tests ya verdes de la 009*: se migra
    en una sola etapa (5) y se corre la regresión completa.
- **Decisiones pendientes:**
  - Rutas, campos, paginación (`limit`/`offset`), retención (90 días) y tamaño de
    página (20, máximo 50): resueltos el 2026-12-01 con el contrato del backend.
  - Confirmadas el 2026-12-01: **ocultar los tipos desconocidos** y el cambio de
    texto «Ver invitaciones» → «Ver notificaciones» sin familias (derivado de CA-10).
  - Ninguna otra.

<!-- ANTES DE SOLICITAR APROBACIÓN
Comprueba que el plan cubre los requisitos, respeta las exclusiones, reutiliza
componentes verificados y permite demostrar todos los criterios de aceptación.
Resuelve dudas y marcadores pendientes. Si la spec cambió, revisa su impacto.
Tras aprobar el plan, deriva TASKS.md con IDs, dependencias, referencias a RF/CA
y comprobaciones. No marques una tarea terminada sin realizar su validación;
si está bloqueada, registra el motivo.
-->
