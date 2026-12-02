# TASKS: Notificaciones en la app

**SPEC:** `docs/features/012-notifications/SPEC.md` (Aprobada)
**PLAN:** `docs/features/012-notifications/PLAN.md` (Aprobado)

<!-- Tareas de máx. 20-30 min, en orden de dependencia. Marcar [x] solo tras
ejecutar la validación y registrar en "Evidencia" el resultado real. Si una
tarea queda bloqueada, anotar el motivo en "Evidencia". -->

Rutas relativas a `app/src/main/java/com/rocioplata/familyfinaiapp/` salvo
indicación. Los tests JVM van en `app/src/test/…` y los de UI en
`app/src/androidTest/…`, en el mismo paquete que lo que prueban.

**Dependencia externa:** la rama `feat/notifications` del backend
(`familyFinAI-backend`, ya mergeada a `main` en `6ea0531` el 2026-12-01, sin probar en
ejecución) para las pruebas manuales (T-15). Lo que no coincida con lo documentado
se anota en `BACKEND_GAPS.md` de esta funcionalidad y se consulta antes de adaptar
la app. Las contraseñas de las cuentas de prueba nunca se escriben en este documento.

**Autorización:** este documento no autoriza a implementar. Cada tarea empieza cuando
la persona lo pide.

## Contrato

- [x] **T-01 · Copiar el contrato del backend a la app**
  - **Cubre:** todos los RF (base del contrato) · **Depende de:** —
  - **Alcance:** copiar la sección «Notificaciones» y los errores `FAMILY_ACCESS.NOTIFICATION_NOT_FOUND` e `INVALID_NOTIFICATION_ID` de `docs/api-contract.md` y `docs/openapi.yaml` de la rama `feat/notifications` del backend a `docs/backend/api-contract.md` y `docs/backend/openapi.yaml`. Anotar en `BACKEND_GAPS.md` el commit del backend cuando exista. Sin tocar código.
  - **Validación:** comparar ambos documentos con los del backend (rutas, campos, `status`, códigos de error) y comprobar que coinciden con lo descrito en «Datos y contratos» del PLAN; si algo difiere, corregir el PLAN.
  - **Hecho cuando:** los documentos coinciden con el backend y el PLAN.
  - **Evidencia:** 2026-12-01. Backend en `/Users/rocio/workspace/sources/proyectos-master/familyFinAI-backend`, rama `main` en `6ea0531` (PR #166, commit `c1c0276`). Se copiaron literalmente de su `docs/api-contract.md` la sección «Notificaciones» (cuatro rutas, tipos, lectura, retención y paginación) y las dos filas de error (`FAMILY_ACCESS.NOTIFICATION_NOT_FOUND` 404 e `INVALID_NOTIFICATION_ID` 400), y de su `docs/openapi.yaml` las cuatro rutas `/me/notifications…` y los esquemas `NotificationsPage` y `Notification`. Comprobado con `diff` contra el backend: ya no quedan diferencias relacionadas con notificaciones (la única coincidencia de «notif» restante es la palabra «Notificar» de otra fila); `openapi.yaml` se carga como YAML válido (Ruby). Contrastado con «Datos y contratos» del PLAN: rutas, campos (`items/total/limit/offset`, `family`, `actor.displayName` nulo, `invitation.{id,role,status,expiresAt}`), `status` (`PENDING/ACCEPTED/DECLINED/REVOKED/EXPIRED`), `limit` 1–50 y errores coinciden; el PLAN solo se corrigió en el estado del backend (ya mergeado). **Sincronización adicional pedida por la persona (2026-12-01), fuera de la 012:** se trajo del backend, de forma selectiva, lo que la app no tenía: salir de la familia con `DELETE …/members/:id` (y `FAMILY.NOT_A_MEMBER`), `INVITATION_ALREADY_PENDING` y `SHARED.INVALID_EMAIL` en invitar, `CANNOT_REMOVE_LAST_OWNER` al salir, `deprecatedAt`/`displayOrder` y el duplicado «del mismo tipo» al crear una categoría, `INVALID_CATEGORY_ORDER` en la tabla de errores y el esquema `FamilySettings` en `openapi.yaml`. **No se copió** lo que en la app está más actualizado: `POST /auth/refresh` y `/auth/logout` ya implementados, las notas verificadas en ejecución de la 011 (`IDENTITY.USER_NOT_FOUND`, contraseña, nombre) y el texto de reordenar y reactivar categorías (010). Las diferencias que quedan en `diff` son esas. Nada probado en ejecución.

## Dominio y datos

- [x] **T-02 · Modelo y contrato del repositorio**
  - **Cubre:** RF-02 a RF-05 · **Depende de:** T-01
  - **Alcance:** `domain/notifications/AppNotification.kt` (sellado: `InvitationReceived(invitation: ReceivedInvitation, state)`, `InvitationAccepted`, `InvitationDeclined`; estado `Pending/Accepted/Declined/Revoked/Expired`, uno por cada `status` del contrato; `toString()` sin nombres), `NotificationsPage(items, total)`, `NotificationsRepository` (`list(offset)`, `markRead(id)`, `markAllRead()`) y `NotificationsResult`/`NotificationsFailure` (`Offline`, `Network`, `NotFound`, `Unauthorized`, `InvalidData`, `Unknown`).
  - **Validación:** `./gradlew :app:assembleDebug` compila; revisión de que el dominio no depende de Android ni de DTOs.
  - **Hecho cuando:** compila y no hay dependencias de capa incorrectas.
  - **Evidencia:** 2026-12-01. `domain/notifications/AppNotification.kt` (`AppNotification` sellado con `InvitationReceivedNotification(invitation: ReceivedInvitation, state)` e `InvitationRespondedNotification(accepted)`; `InvitationState` con los cinco `status` del contrato; `asRead()`; `toString()` sin nombres) y `NotificationsRepository.kt` (`list(offset)`, `markRead`, `markAllRead`, `NotificationsPage(items, nextOffset)`, `NotificationsFailure` y `NotificationsResult`). Dos ajustes respecto al PLAN, ya reflejados en él: las respuestas son un solo tipo con `accepted` en vez de dos clases, y la página lleva `nextOffset` (calculado con lo que mandó el backend, no con lo que se muestra) en lugar de `total`. El dominio solo importa `domain.family.ReceivedInvitation` y `java.time`; sin Android ni DTOs. `./gradlew :app:compileDebugKotlin` → BUILD SUCCESSFUL.
- [x] **T-03 · Fuente remota y mapeo**
  - **Cubre:** RF-02 a RF-05, CA-05 · **Depende de:** T-02
  - **Alcance:** `data/notifications/NotificationsRemoteDataSource.kt` y DTOs (`GET /me/notifications?limit=20&offset`, `POST …/:id/read`, `POST …/read-all`) sobre el `HttpClient` de API; tipos desconocidos descartados; campo obligatorio ausente → `InvalidData`; `displayName` nulo permitido; errores de dominio mapeados (`NOTIFICATION_NOT_FOUND` → `NotFound`); sin cuerpo ni `Content-Type` en los `POST` (como en 009); relanza `CancellationException`; nunca lee correos.
  - **Validación:** `./gradlew :app:testDebugUnitTest --tests "com.rocioplata.familyfinaiapp.data.notifications.NotificationsRemoteDataSourceTest"` con `ktor-client-mock`: los tres tipos, `status` de la invitación, tipo desconocido ignorado, campos faltantes, `limit`/`offset` enviados, `404`/`400`/`401`, fallo de red.
  - **Hecho cuando:** los tests pasan.
  - **Evidencia:** 2026-12-01. `data/notifications/NotificationsRemoteDataSource.kt` (cliente Ktor sobre `apiClient`; `GET /me/notifications?limit=20&offset`, `POST …/:id/read` y `POST …/read-all` sin cuerpo ni `Content-Type`; relanza `CancellationException`; solo lee `error` de los fallos; los DTO no tienen campo de correo). `family`, `actor` e `invitation` son opcionales en el DTO: un tipo futuro sin ellos no rompe la lista. Tipo desconocido y estado de invitación desconocido se omiten; un tipo conocido malformado (sin `family`, sin `invitation`, fecha o rol inválidos) → `InvalidData` para toda la página. `./gradlew :app:testDebugUnitTest --tests "com.rocioplata.familyfinaiapp.data.notifications.*"` → BUILD SUCCESSFUL; `NotificationsRemoteDataSourceTest` 21 tests, 0 fallos (leído de `app/build/test-results/testDebugUnitTest`): petición (método, ruta, `limit`/`offset`, Bearer), los tres tipos, los cinco estados, orden conservado, nombre nulo, tipo y estado desconocidos, malformadas, cuerpo ilegible, paginación (siguiente, fin y página vacía), `POST` sin cuerpo, `NOT_FOUND`/`INVALID_NOTIFICATION_ID`/`401`/`500`, red, cancelación y `toString()` sin nombres. Mutación: contar lo mostrado en vez de lo recibido para `nextOffset` y no filtrar tipos desconocidos hacen fallar 2 tests; restaurado.
- [x] **T-04 · Repositorio y DI**
  - **Cubre:** RF-07, RF-08, CA-11 · **Depende de:** T-03
  - **Alcance:** `data/notifications/NotificationsRepositoryImpl.kt`: sin conexión devuelve `Offline` sin llamar al backend; sin guardar nada en disco. Registrar `notificationsRepository` en `AppContainer`.
  - **Validación:** `./gradlew :app:testDebugUnitTest --tests "com.rocioplata.familyfinaiapp.data.notifications.NotificationsRepositoryImplTest"`: `Offline` sin petición para las tres operaciones, éxito y fallo propagados. `./gradlew :app:assembleDebug`.
  - **Hecho cuando:** los tests pasan y compila.
  - **Evidencia:** 2026-12-01. `data/notifications/NotificationsRepositoryImpl.kt`: sin conexión devuelve `Offline` sin llamar al backend en las tres operaciones; no guarda nada en disco. `AppContainer.notificationsRepository` registrado con `apiClient` y `connectivityObserver` (nada que vaciar en `onSessionEnded`). `NotificationsRepositoryImplTest` 3 tests, 0 fallos (sin conexión: 0 peticiones; con conexión: `GET`/`POST` esperados; fallo `401` propagado como `Unauthorized`). `./gradlew :app:assembleDebug :app:testDebugUnitTest` → BUILD SUCCESSFUL; suite JVM completa 1725 tests, 0 fallos, 0 errores, 0 omitidos (suma de los XML de `app/build/test-results/testDebugUnitTest`). No se ejecutó `lintDebug` en esta sección.

## Cabecera y campana

- [x] **T-05 · Contador de no leídas en la cabecera**
  - **Cubre:** RF-06, RF-07 (CA-07, CA-08) · **Depende de:** T-01
  - **Alcance:** `HeaderData.pendingInvitations` → `unreadNotifications`, `HeaderRepository.setPendingInvitations` → `setUnreadNotifications` y `HeaderRepositoryImpl`; `HeaderRemoteDataSource` lee `GET /me/notifications/unread-count` (`{ count }`). Se conserva la clave `pending_invitations` y el esquema de `header_cache`. Renombrar `MainUiState.pendingInvitations` y los fakes de los tests.
  - **Validación:** `./gradlew :app:testDebugUnitTest --tests "…data.header.HeaderRemoteDataSourceTest" --tests "…data.header.HeaderRepositoryImplTest" --tests "…data.header.HeaderLocalDataSourceTest" --tests "…session.SessionEndDuringHeaderRefreshTest"`: lee `count`; una copia guardada con el nombre antiguo se lee; un refresco antiguo no pisa un cambio local; fallo de un recurso no afecta a los otros. `./gradlew :app:testDebugUnitTest` (compilan los fakes).
  - **Hecho cuando:** los tests pasan.
  - **Evidencia:** 2026-12-01. Renombrado en main, test y androidTest: `HeaderData.pendingInvitations` → `unreadNotifications`, `HeaderRefreshResult.pendingInvitations` → `unreadNotifications`, `HeaderRepository.setPendingInvitations` → `setUnreadNotifications`, `MainUiState.pendingInvitations` → `unreadNotifications` y los métodos del local data source; la clave guardada sigue siendo `pending_invitations` (copias anteriores se leen: ya lo comprobaba `HeaderLocalDataSourceTest`). `HeaderRemoteDataSource.unreadNotifications()` ahora pide `GET /me/notifications/unread-count` y lee `count` (cuerpo sin `count` → `InvalidData`). Tests adaptados a la ruta nueva (`HeaderRepositoryImplTest`, `FamilyDataRetentionWiringTest`) y 3 en `HeaderRemoteDataSourceTest` (contador, ruta, cuerpo sin contador). `./gradlew :app:testDebugUnitTest` → BUILD SUCCESSFUL; `HeaderRemoteDataSourceTest` 15, `HeaderRepositoryImplTest` 40, `HeaderLocalDataSourceTest` 11, 0 fallos; suite JVM completa 1727 tests, 0 fallos, 0 errores, 0 omitidos. `InvitationsRepositoryImpl` aún fija el contador con `received()`: lo cambia T-07.
- [x] **T-06 · Campana: etiqueta «n sin leer»**
  - **Cubre:** RF-06, CA-07, CA-12 · **Depende de:** T-05
  - **Alcance:** `res/values/strings.xml`: plural `header_notifications_count_description` pasa a «Notificaciones, %d sin leer» (singular y plural); `MainHeader` sin más cambios. Actualizar los tests de UI que busquen el texto antiguo.
  - **Validación:** `./gradlew :app:connectedDebugAndroidTest -Pandroid.testInstrumentationRunnerArguments.class=com.rocioplata.familyfinaiapp.ui.main.MainScreenTest`: con 0 no hay contador, con 1 y 100 se muestra el número y la etiqueta lo anuncia.
  - **Hecho cuando:** los tests pasan.
  - **Evidencia:** 2026-12-01. `strings.xml`: `header_notifications_count_description` ahora es «Notificaciones, %d sin leer» (singular y plural). `MainScreenTest` actualizado a la etiqueta nueva y con un test nuevo (100 sin leer, sin límite superior; el número dibujado queda fuera de la semántica por `clearAndSetSemantics`, así que se comprueba la etiqueta). `ANDROID_SERIAL=emulator-5554 ./gradlew :app:connectedDebugAndroidTest -P…class=…MainScreenTest,…MainScreenBehaviorTest,…AppRootTest` → BUILD SUCCESSFUL en el emulador «Medium_Phone_API_37.0»: `MainScreenTest` 49, `MainScreenBehaviorTest` 7 y `AppRootTest` 4, 0 fallos (leído de `app/build/outputs/androidTest-results/connected/debug`). La primera ejecución falló en mi test nuevo por buscar el texto «100» (no está en el árbol de semántica); corregido el test, no el código. Con 0 no hay contador (ya cubierto por `noInvitationsShowsNoCounter`).
- [x] **T-07 · `InvitationsRepository` solo responde**
  - **Cubre:** RF-03 (CA-03) · **Depende de:** T-05
  - **Alcance:** `accept` y `decline` bajan el contador en 1 con `setUnreadNotifications` (y `accept` mantiene `addFamily` + `refresh`); `received()` deja de fijar el contador con el tamaño de la lista (ya no cuenta invitaciones sino no leídas). **Cambio respecto a lo previsto:** `received()`, `receivedInvitations` y su DTO no se pueden quitar aquí porque `InvitationsViewModel` aún los usa y el código dejaría de compilar; se retiran en T-12 junto con la pantalla «Invitaciones». Adaptar `InvitationsRepositoryImplTest`.
  - **Validación:** `./gradlew :app:testDebugUnitTest --tests "…data.family.InvitationsRepositoryImplTest" --tests "…data.family.FamilyAccessRemoteDataSourceTest"`: aceptar añade la familia y baja el contador; rechazar baja el contador; `Offline` sin llamar; fallos tipados.
  - **Hecho cuando:** los tests pasan.
  - **Evidencia:** 2026-12-01. `InvitationsRepositoryImpl.received()` solo devuelve la lista, sin tocar el contador; `accept` y `decline` ya bajaban el contador con `setUnreadNotifications` desde T-05 (nunca por debajo de 0; sin contador conocido no lo inventan) y `accept` sigue añadiendo la familia y refrescando la cabecera. Textos de `InvitationsRepository` e `InvitationsRepositoryImpl` actualizados. `./gradlew :app:testDebugUnitTest --tests "*data.family.*" --tests "*ui.family.InvitationsViewModelTest"` → BUILD SUCCESSFUL; `InvitationsRepositoryImplTest` 11 tests, 0 fallos (2 adaptados: `recibidas_*` ya no tocan el contador); `./gradlew :app:assembleDebug :app:testDebugUnitTest` → suite JVM completa 1727 tests, 0 fallos, 0 errores, 0 omitidos. No se ejecutó `lintDebug` en esta sección.

## «Notificaciones»: ViewModel

- [x] **T-08 · Estado y carga con paginación**
  - **Cubre:** RF-01, RF-02, RF-07 (CA-01, CA-02, CA-08) · **Depende de:** T-04, T-05
  - **Alcance:** `ui/notifications/NotificationsUiState.kt` y `NotificationsViewModel.kt`: sección `Loading/Error/Empty/Content(rows, hasMore, isLoadingMore)`, `isRefreshing`; carga inicial, `onStart()` (ON_START), reconexión (ignorando la primera emisión), «Reintentar» y «cargar más» (`offset + items < total`, sin ids repetidos); una recarga sustituye la lista y reinicia el `offset`; con lista a la vista, un fallo la conserva y avisa. Filas con tipo, texto, fecha y estado leída/no leída.
  - **Validación:** `./gradlew :app:testDebugUnitTest --tests "…ui.notifications.NotificationsViewModelTest"` con repositorios falsos: orden, vacío, error sin lista y con lista, paginación sin duplicados, recargas ignoradas si hay una en curso, reconexión y vuelta a primer plano.
  - **Hecho cuando:** los tests pasan.
  - **Evidencia:** 2026-12-01. `ui/notifications/NotificationsUiState.kt` (filas `InvitationRow` con `canRespond` solo en `PENDING` y `ResponseRow`; sección `Loading/Error/Empty/Content(rows, nextOffset, isLoadingMore, loadMoreFailure)`; `isRefreshing`; `event`) y `NotificationsViewModel.kt` (carga inicial, `onStart()`, `retry()`, reconexión ignorando la primera emisión, `loadMore()`/`retryLoadMore()`). Una recarga sustituye la lista y reinicia el `nextOffset`, cancela una página extra en curso y libera su indicador; si una página trae solo tipos ocultos pero hay más, sigue con la siguiente (sin esto se vería «vacío» con notificaciones detrás); un fallo de «cargar más» conserva la lista y deja «Reintentar» sin volver a pedir solo. El mensaje de cada tipo y el formato de fechas quedan para T-11. `./gradlew :app:testDebugUnitTest --tests "*ui.notifications.*"` → BUILD SUCCESSFUL; `NotificationsViewModelTest` 23 tests, 0 fallos (orden del backend, datos y estado por fila, `canRespond` por estado, vacío, error y reintento, offline, recarga al volver a primer plano y al reconectar, `isRefreshing`, una recarga en curso ignora las siguientes, fallo con lista conservado y aviso sin pisar otro, paginación sin duplicados ni llamadas de más, recarga que descarta página extra, tipos ocultos). Mutación: sin filtrar ids repetidos y sin cancelar la página extra fallan 2 tests; restaurado. `./gradlew :app:assembleDebug :app:testDebugUnitTest` → suite JVM completa 1750 tests, 0 fallos, 0 errores, 0 omitidos (suma de los XML). No se ejecutó `lintDebug` en esta sección.
- [x] **T-09 · Responder invitaciones**
  - **Cubre:** RF-03 (CA-03, CA-04, CA-11) · **Depende de:** T-07, T-08
  - **Alcance:** migrar de `InvitationsViewModel`: `accept(id)`, `requestDecline`/`confirmDecline`/`dismissDecline`, `busyId` fijado antes de lanzar la corrutina, aviso «Cambiar a esta familia», y recarga ante `InvitationNotFound/Expired/NotPending/NotForUser` con aviso del motivo. Tras éxito la fila pasa a respondida y deja de ofrecer acciones; se recarga contador y lista.
  - **Validación:** `NotificationsViewModelTest` ampliado (con la migración de los casos de `InvitationsViewModelTest`): aceptar, rechazar con confirmación y cancelación, doble pulsación → una llamada, fallos por motivo, `Offline` sin llamar al backend.
  - **Hecho cuando:** los tests pasan.
  - **Evidencia:** 2026-12-01. `NotificationsViewModel` recibe `InvitationsRepository` y añade `accept`, `requestDecline`/`confirmDecline`/`dismissDecline` con `busyId` fijado antes de lanzar la corrutina; eventos `Accepted(familyId, familyName)`, `Declined` y `RespondFailed(FamilyAccessFailure)`; solo se responde una fila `InvitationRow` en `PENDING`. Tras éxito la fila pasa a `ACCEPTED`/`DECLINED` y a leída **sin recargar la lista** (cambio respecto al PLAN, ya corregido en él: recargar perdería las páginas cargadas y la posición); el contador lo baja `InvitationsRepository`. Ante `InvitationNotFound/Expired/NotPending/NotForUser` informa y recarga la lista (CA-04); un fallo de red, sin conexión o desconocido solo informa. Mientras se responde, las recargas se ignoran. `./gradlew :app:testDebugUnitTest --tests "*ui.notifications.*"` → BUILD SUCCESSFUL; `NotificationsViewModelTest` 43 tests (20 nuevos de aceptar y rechazar, migrando los casos de `InvitationsViewModelTest`), 0 fallos: aceptar y rechazar con su aviso, doble toque → una llamada, mientras se responde no se acepta, rechaza ni recarga otra, informativas y otros estados no llaman al backend, `Offline` sin llamar, los cuatro motivos recargan y quitan las acciones, si la recarga también falla se conserva el motivo, rechazo con confirmación, cancelación, doble confirmación y rechazo ya respondido en otro dispositivo. Mutación (sin recarga por motivo, sin ignorar recargas en curso y sin una sola operación a la vez): fallan 6 tests; restaurado. `./gradlew :app:assembleDebug :app:testDebugUnitTest` → suite JVM completa 1770 tests, 0 fallos, 0 errores, 0 omitidos. `InvitationsViewModel` sigue existiendo hasta T-12. No se ejecutó `lintDebug` en esta sección.
- [x] **T-10 · Marcar como leída y «Marcar todas»**
  - **Cubre:** RF-05, RF-06, RF-08 (CA-06, CA-09) · **Depende de:** T-08
  - **Alcance:** tocar una informativa la marca leída de forma optimista (contador −1 con `setUnreadNotifications`, sin navegar); una `InvitationReceived` pendiente no hace nada al tocarla; fallo → se conserva lo visible, el id queda pendiente y se reintenta al refrescar, volver a primer plano o recuperar la conexión, avisando si persiste; «Marcar todas como leídas» como operación única (`isMarkingAll` fijado antes de lanzar) que recarga lista y contador; la recarga se reconcilia con los ids marcados localmente.
  - **Validación:** `NotificationsViewModelTest` ampliado: optimista y contador, reintento tras fallo, `NotFound` no es error visible, «Marcar todas» no toca pendientes, doble pulsación, carrera con una carga en curso.
  - **Hecho cuando:** los tests pasan.
  - **Evidencia:** 2026-12-01. `NotificationsViewModel` recibe ahora `HeaderRepository`. `markRead(id)`: solo una `ResponseRow` no leída; se ve leída y el contador baja en 1 (sin inventarlo si no se conoce ni bajar de 0) antes de que responda el backend, sin navegar; el id queda como lectura sin confirmar y, si el backend falla, la lectura visible se conserva sin avisar. Las lecturas sin confirmar se reintentan antes de cada recarga (abrir, volver a primer plano, reconectar): confirmada o `NotFound` → se descarta; `Offline` → se deja sin avisar; otro fallo persistente → un aviso `Failed`. Una lista descargada se reconcilia: una respuesta marcada aquí se muestra leída aunque el backend aún la dé por no leída. `markAllRead()`: una sola operación (`isMarkingAll` fijado antes de lanzar; bloquea aceptar, rechazar y marcar una, y no arranca mientras se responde); al confirmarse deja leídas las respuestas cargadas (las invitaciones pendientes no se tocan) y refresca la cabecera para el contador exacto; si falla, avisa y no cambia nada. Cambio respecto al PLAN, ya corregido en él: «Marcar todas» no recarga la lista (perdería páginas y posición). `./gradlew :app:testDebugUnitTest --tests "*ui.notifications.*"` → BUILD SUCCESSFUL; `NotificationsViewModelTest` 58 tests (15 nuevos), 0 fallos (optimista y contador, doble toque, invitaciones y leídas ignoradas, contador nulo y en 0, fallo conservado, reintento y reconciliación, aviso al persistir, offline silencioso, `NotFound`, marcar todas con éxito, sin recargar, con fallo, offline, doble toque y bloqueos). Mutación: sin la reconciliación de la lista fallan 3 tests y sin bajar el contador fallan otros 3 (restaurado); un test encontró además que `requestDecline` no respetaba `isMarkingAll` (corregido). `./gradlew :app:assembleDebug :app:testDebugUnitTest` → suite JVM completa 1785 tests, 0 fallos, 0 errores, 0 omitidos. No se ejecutó `lintDebug` en esta sección.

## «Notificaciones»: pantalla y navegación

- [x] **T-11 · Contenido stateless**
  - **Cubre:** RF-02 a RF-05, CA-02, CA-12 · **Depende de:** T-08
  - **Alcance:** `ui/notifications/NotificationsContent.kt` (migrando y adaptando `InvitationsContent`): filas por tipo con estado leída/no leída por texto o icono, tarjeta de invitación con «Aceptar»/«Rechazar», diálogo de confirmación de rechazo, «Marcar todas como leídas», pie de carga y «Reintentar», estados de carga, vacío («No tienes notificaciones») y error; `semantics` por fila (tipo, texto, fecha, leída o no); áreas de 48 dp; textos en `strings.xml` (se retiran los `invitations_*` sin uso); `@Preview`.
  - **Validación:** `./gradlew :app:connectedDebugAndroidTest -Pandroid.testInstrumentationRunnerArguments.class=com.rocioplata.familyfinaiapp.ui.notifications.NotificationsContentTest`: orden y estado visibles sin depender del color, acciones solo en la invitación pendiente, vacío, error con «Reintentar», diálogo de rechazo, fuente grande sin texto cortado; migrar los casos de `InvitationsContentTest`.
  - **Hecho cuando:** los tests pasan.
  - **Evidencia:** 2026-12-01. `ui/notifications/NotificationsContent.kt` (stateless; `NotificationsActions`), `NotificationsTexts.kt` (`NotificationsFailure.messageRes()`) y 36 textos `notifications_*` en `strings.xml`. Filas: `InvitationCard` (familia, quién invita o texto genérico, rol, vencimiento, «Aceptar»/«Rechazar» solo si `canRespond`; si ya no está pendiente dice cómo terminó: aceptada, rechazada, cancelada o vencida) y `ResponseCard` (icono, «<persona> aceptó/rechazó tu invitación a <familia>», fecha; sin persona, «Alguien»). Leída/no leída con el texto «Sin leer» más un punto (no solo color) y `stateDescription` («Leída»/«Sin leer») en la semántica fusionada de cada fila; solo una respuesta no leída es pulsable (`onRowClick`). «Marcar todas como leídas» solo aparece con respuestas sin leer y se deshabilita con un indicador mientras se ejecuta. Pie: pide la página siguiente una vez al aparecer si hay `nextOffset`, muestra el indicador al cargar y, si falla, «Reintentar» sin volver a pedir solo. Estados de carga, vacío «No tienes notificaciones», error con «Reintentar» (mensaje propio sin conexión), diálogo de confirmación de rechazo y avisos (aceptada con «Cambiar a esta familia», rechazada, fallos). `@Preview` incluido. `./gradlew :app:connectedDebugAndroidTest -Pandroid.testInstrumentationRunnerArguments.class=…ui.notifications.NotificationsContentTest` en `Medium_Phone_API_37.0` → BUILD SUCCESSFUL, 36 tests, 0 fallos (el primer intento falló 1: `markAllCallsBack` buscaba el texto en el nodo del botón; corregido en el test). Cubre: orden, datos de la tarjeta, nombre genérico, respuestas, «Sin leer» por texto, resultados de invitaciones no pendientes sin acciones, pulsar leída/no leída, «Marcar todas», pie (pide, cargando, fallo con reintento, sin pie), carga, vacío, errores, refresco, aceptar, rechazar con confirmación y cancelación, avisos, 48 dp, atrás, fuente 2× y recreación de estado. `./gradlew :app:assembleDebug :app:testDebugUnitTest` → suite JVM 1785 tests, 0 fallos, 0 errores. Los `invitations_*` y `InvitationsContent(Test)` siguen hasta T-12, que los elimina cuando la pantalla nueva sustituya a la vieja (aún se usan). La voz de TalkBack no se verificó. No se ejecutó `lintDebug` en esta sección.
- [ ] **T-12 · Entrada con estado, ruta y navegación**
  - **Cubre:** RF-01 (CA-01, CA-10) · **Depende de:** T-09, T-10, T-11
  - **Alcance:** `ui/notifications/NotificationsScreen.kt` (clave `…-notifications-<instancia>`, `ON_START`); `InvitationsRoute` → `NotificationsRoute` en `ui/main/FamilyRoute.kt` y `MainViewModel` (`openNotifications()`, misma regla: sin familia y solo sin otra gestión); `MainScreen`, `MainHeader` y `TestMainHost` conectan la campana; `NoFamiliesContent` con «Ver notificaciones» (`no_families_invitations`); eliminar `ui/family/Invitations*.kt` y sus tests migrados, y `received()` de `InvitationsRepository`/`InvitationsRepositoryImpl` con `receivedInvitations`, su DTO y sus tests en `data/family`; nota en `009-family-management/SPEC.md` (RF-18 modificado por la 012) y en la 002 (RF-04).
  - **Validación:** `./gradlew :app:testDebugUnitTest --tests "…ui.main.MainViewModelTest"`: se abre desde cada pestaña, con y sin familias, atrás vuelve; no se abre sobre otra gestión. `./gradlew :app:connectedDebugAndroidTest -P…class=…ui.main.MainScreenTest,…ui.main.MainScreenBehaviorTest`. Búsqueda de `InvitationsRoute`/`InvitationsScreen` sin resultados (CA-10).
  - **Hecho cuando:** los tests pasan y no quedan referencias a «Invitaciones» como pantalla.
  - **Evidencia:** —

## Validación y cierre

- [ ] **T-13 · Regresión completa**
  - **Cubre:** regresión · **Depende de:** T-12
  - **Alcance:** ejecutar la suite completa y el lint; corregir lo que rompa por esta funcionalidad.
  - **Validación:** `./gradlew :app:testDebugUnitTest`, `./gradlew :app:lintDebug`, `./gradlew :app:assembleDebug` y, con emulador, `./gradlew :app:connectedDebugAndroidTest`; registrar totales y fallos reales.
  - **Hecho cuando:** pasan, o los fallos preexistentes están documentados con su evidencia.
  - **Evidencia:** —
- [ ] **T-14 · Recrear, segundo plano y accesibilidad**
  - **Cubre:** CA-12, comportamiento mobile · **Depende de:** T-12
  - **Alcance:** test instrumentado con `createAndroidComposeRule<ComponentActivity>()` y `scenario.recreate()` (diálogo de rechazo y desplazamiento conservados); comprobaciones de semántica de las filas y de la campana.
  - **Validación:** `connectedDebugAndroidTest` de la clase nueva; manual con TalkBack y fuente máxima.
  - **Hecho cuando:** los tests pasan; lo que el emulador no permita (voz de TalkBack) queda anotado como sin verificar.
  - **Evidencia:** —
- [ ] **T-15 · Prueba de extremo a extremo en emulador**
  - **Cubre:** CA-01 a CA-12 · **Depende de:** T-13, backend `feat/notifications` en ejecución
  - **Alcance:** con `scripts/dev-reverse.sh` y dos cuentas de prueba (`local.properties`): A invita a B; B ve la invitación, acepta y, otra vez, rechaza; A ve la respuesta; leída individual y «Marcar todas»; modo avión y recuperación; segundo plano y regreso; leída en un dispositivo y vista en el otro; cerrar sesión y entrar con otra cuenta; invitación revocada o vencida.
  - **Validación:** cada CA con resultado observado, capturas donde aporten y pasos reproducibles; lo no comprobable queda marcado «sin verificar».
  - **Hecho cuando:** cada CA tiene evidencia o una limitación documentada.
  - **Evidencia:** —
- [ ] **T-16 · Cierre documental**
  - **Cubre:** consistencia de documentos · **Depende de:** T-15
  - **Alcance:** `BACKEND_GAPS.md` (commit del backend y diferencias halladas), tabla de CA con su evidencia en este documento, `docs/ROADMAP.md` (estado y notas), y `AGENTS.md` («Arquitectura actual»: Notificaciones, contador de la cabecera y navegación; retirar lo de «Invitaciones»).
  - **Validación:** revisar que cada requisito, decisión y estado coinciden con lo implementado; sin referencias obsoletas.
  - **Hecho cuando:** los documentos son coherentes con el código.
  - **Evidencia:** —

## Cobertura de criterios

| Criterio | Tareas | Evidencia |
| --- | --- | --- |
| CA-01 | T-08, T-12, T-15 | — |
| CA-02 | T-08, T-11, T-15 | — |
| CA-03 | T-07, T-09, T-15 | — |
| CA-04 | T-09, T-15 | — |
| CA-05 | T-03, T-11, T-15 | — |
| CA-06 | T-10, T-15 | — |
| CA-07 | T-05, T-06, T-15 | — |
| CA-08 | T-05, T-08, T-15 | — |
| CA-09 | T-04, T-10, T-15 | — |
| CA-10 | T-12 | — |
| CA-11 | T-04, T-09, T-15 | — |
| CA-12 | T-06, T-11, T-14, T-15 | — |
