# TASKS: Perfil (nombre visible, contraseña y cierre de sesión)

**SPEC:** `docs/features/011-profile/SPEC.md` (Aprobada)
**PLAN:** `docs/features/011-profile/PLAN.md` (Aprobado)

<!-- Tareas de máx. 20-30 min, en orden de dependencia. Marcar [x] solo tras
ejecutar la validación y registrar en "Evidencia" el resultado real. Si una
tarea queda bloqueada, anotar el motivo en "Evidencia". -->

Rutas relativas a `app/src/main/java/com/rocioplata/familyfinaiapp/` salvo
indicación. Los tests JVM van en `app/src/test/…` y los de UI en
`app/src/androidTest/…`, en el mismo paquete que lo que prueban.

**Dependencia externa:** el backend local (`familyFinAI-backend`, rama `main`)
para las pruebas manuales (T-12). Lo que no coincida con lo documentado se anota
en `BACKEND_GAPS.md` de esta funcionalidad y se consulta antes de adaptar la app.
Las contraseñas de las cuentas de prueba nunca se escriben en este documento.

## Sesión y cabecera

- [x] **T-01 · No renovar ante una contraseña actual incorrecta**
  - **Cubre:** RF-06 (CA-09), BG-03 · **Depende de:** —
  - **Alcance:** Comprobar primero que `HttpClientCall.save()` existe en Ktor 3.3.3 y funciona con `ktor-client-mock`. `data/network/SessionAuthPlugin.kt`: ante un `401`, leer el `error` de la respuesta guardada; si es `IDENTITY.INVALID_CREDENTIALS`, devolverla sin renovar ni reintentar; en otro caso, como hasta ahora. Si `save()` no sirve, aplicar la alternativa del PLAN (atributo de petición) y actualizar el PLAN antes de seguir.
  - **Validación:** `./gradlew :app:testDebugUnitTest --tests "com.rocioplata.familyfinaiapp.data.network.SessionAuthPluginTest"`: `401 IDENTITY.INVALID_CREDENTIALS` → una sola petición, sin renovar, y el llamador sigue leyendo el `error`; `401 AUTH.INVALID_TOKEN` y `401` sin cuerpo → renueva y reintenta (tests existentes en verde). Regresión: `session.SessionManagerTest`.
  - **Hecho cuando:** los tests pasan.
  - **Evidencia:** 2026-12-01. `HttpClientCall.save()` existe en Ktor 3.3.3 (`io/ktor/client/call/SavedCall.kt` de `ktor-client-core-jvm-3.3.3-sources.jar`): es pública, guarda el cuerpo en memoria y la llamada guardada admite leerlo dos veces (`allowDoubleReceive = true`); funciona con `MockEngine`, así que no hizo falta la alternativa del PLAN. `SessionAuthPlugin.kt`: ante un `401` guarda la llamada, lee `error` con `Json.parseToJsonElement` (cuerpo vacío o ilegible = sin código) y, si es `IDENTITY.INVALID_CREDENTIALS`, la devuelve sin renovar; en otro caso renueva como antes y, si la renovación se rechaza, devuelve la llamada guardada. `./gradlew :app:testDebugUnitTest --tests "…data.network.SessionAuthPluginTest" --tests "…session.SessionManagerTest"` → BUILD SUCCESSFUL; `SessionAuthPluginTest` 16 (5 nuevos: `401 IDENTITY.INVALID_CREDENTIALS` → una sola petición, sin renovar, y el llamador lee el cuerpo completo; `401 AUTH.INVALID_TOKEN` con JSON → renueva y reintenta; `401` con cuerpo no JSON → renueva y reintenta; renovación rechazada → el llamador sigue leyendo el `error`; integración con `SessionManager` real: `PATCH /me/password` con contraseña incorrecta → `401`, el data source lee `error` con `ContentNegotiation`, 0 renovaciones, sesión `SignedIn` con el refresh token intacto), `SessionManagerTest` 24, 0 fallos (leído de `app/build/test-results/testDebugUnitTest`). Mutación: sin la comprobación del código fallan 2 tests (el unitario y el de integración de la contraseña incorrecta); restaurado. Suite JVM completa `./gradlew :app:testDebugUnitTest` → BUILD SUCCESSFUL, 1604 tests, 0 fallos, 0 errores, 0 omitidos.
- [x] **T-02 · Cambio local del nombre en la cabecera**
  - **Cubre:** RF-04 (CA-04) · **Depende de:** —
  - **Alcance:** `HeaderRepository.setDisplayName(name)` e implementación en `HeaderRepositoryImpl` bajo `storageLock`: guarda en memoria y en `header_cache` con el `userId` de la sesión y sube `displayNameVersion`; `fetch` descarta el nombre si la versión cambió desde que empezó. Sin sesión no hace nada. Actualizar los fakes de `HeaderRepository` de los tests.
  - **Validación:** `./gradlew :app:testDebugUnitTest --tests "com.rocioplata.familyfinaiapp.data.header.HeaderRepositoryImplTest"`: memoria y caché con el nombre nuevo; un refresco que empezó antes no lo pisa; uno posterior sí aplica lo del backend; sin sesión no cambia nada. Regresión: `session.SessionEndDuringHeaderRefreshTest`. `./gradlew :app:testDebugUnitTest` (compilan los fakes).
  - **Hecho cuando:** los tests pasan.
  - **Evidencia:** 2026-12-01. `HeaderRepository.setDisplayName(name)`; en `HeaderRepositoryImpl`, bajo `storageLock`, guarda en memoria y en `header_cache` con el `userId` de la sesión y el reloj del cambio como `savedAt`, y sube `displayNameVersion`; `fetch` solo aplica el nombre del backend si la versión no cambió desde que empezó (como familias e invitaciones). Sin sesión no hace nada. Fakes actualizados: `ui/main/MainViewModelTest.kt` (sin efecto) y `data/family/FamilyDataFakes.kt` (fija el nombre). No hay fakes de `HeaderRepository` en `androidTest`. `./gradlew :app:testDebugUnitTest --tests "…data.header.HeaderRepositoryImplTest" --tests "…session.SessionEndDuringHeaderRefreshTest"` → BUILD SUCCESSFUL; `HeaderRepositoryImplTest` 40 (4 nuevos: memoria y caché con el nombre, el `userId` y la hora del cambio, sin tocar los demás recursos ni su alerta de desactualizados; sin sesión no cambia nada; un refresco en curso no deshace el nombre pero sí actualiza familias e invitaciones; un refresco posterior trae el nombre del backend), `SessionEndDuringHeaderRefreshTest` 1, 0 fallos. Mutación: sin la comprobación de versión falla 1 test (el del refresco en curso); restaurado. Suite JVM completa `./gradlew :app:testDebugUnitTest` → BUILD SUCCESSFUL, 1608 tests, 0 fallos, 0 errores, 0 omitidos (leído de `app/build/test-results/testDebugUnitTest`).

## Datos de perfil

- [x] **T-03 · Dominio y remoto de perfil**
  - **Cubre:** RF-02 a RF-06 (CA-02, CA-07, CA-09) · **Depende de:** T-01
  - **Alcance:** `domain/profile/`: `UserProfile`, `ProfileFailure`, `ProfileResult`, `ProfileRepository`. `data/profile/ProfileRemoteDataSource.kt`: `GET /me/profile` (lee `email` y `displayName`), `PATCH /me/display-name` (`200`, lee `displayName`) y `PATCH /me/password` (`204`), con los timeouts de `HeaderRemoteDataSource`; traduce `IDENTITY.INVALID_DISPLAY_NAME`, `IDENTITY.INVALID_CREDENTIALS`, `IDENTITY.WEAK_PASSWORD`; `404 IDENTITY.USER_NOT_FOUND` y otros → `Unknown`; red → `Network`; espera excesiva → `Unknown`; relanza la cancelación. Los cuerpos con contraseñas sobrescriben `toString()`.
  - **Validación:** `./gradlew :app:testDebugUnitTest --tests "com.rocioplata.familyfinaiapp.data.profile.ProfileRemoteDataSourceTest"`: ruta, método y cuerpo (nombre recortado tal como llega, contraseñas sin recortar); cada código; campos desconocidos ignorados; `toString()` sin contraseñas; cancelación relanzada.
  - **Hecho cuando:** los tests pasan.
  - **Evidencia:** 2026-12-01. `domain/profile/`: `UserProfile` (su `toString()` no muestra el correo), `ProfileFailure` (`Offline`, `Network`, `InvalidDisplayName`, `WrongCurrentPassword`, `WeakPassword`, `Unknown`) con `ProfileResult`, y `ProfileRepository`. `data/profile/ProfileRemoteDataSource.kt` con el patrón de `FamilyAccessRemoteDataSource` (10 s de conexión, 15 s de petición); las esperas excesivas se distinguen de la falta de red como en `AuthRemoteDataSource`. `PasswordRequest` es `internal` para poder comprobar su `toString()`. `./gradlew :app:testDebugUnitTest --tests "…data.profile.ProfileRemoteDataSourceTest"` → BUILD SUCCESSFUL; 14 tests, 0 fallos: `GET /me/profile` con Bearer lee correo y nombre e ignora el resto; sin correo → `Unknown`; `404 IDENTITY.USER_NOT_FOUND` → `Unknown`; `PATCH /me/display-name` envía lo recibido y devuelve el nombre del backend; `INVALID_DISPLAY_NAME`; `PATCH /me/password` envía las contraseñas sin recortar y `204` es éxito; contraseña actual incorrecta → `WrongCurrentPassword` con una sola petición (con `SessionAuth` real); `WEAK_PASSWORD`; `200` en vez de `204` → `Unknown`; `toString()` sin contraseñas; `500` sin código → `Unknown`; red → `Network`; espera excesiva → `Unknown`; cancelación relanzada en las tres operaciones.
- [x] **T-04 · Repositorio de perfil y container**
  - **Cubre:** RF-03, RF-04, RF-08 (CA-03, CA-04, CA-13) · **Depende de:** T-02, T-03
  - **Alcance:** `data/profile/ProfileRepositoryImpl.kt`: sin conexión (`ConnectivityObserver`) las tres operaciones devuelven `Offline` sin llamar; `load` y `updateDisplayName` con éxito llaman a `header.setDisplayName` con el nombre del backend; nada se guarda en disco. `AppContainer.profileRepository` con `apiClient`, `connectivityObserver` y `headerRepository`.
  - **Validación:** `./gradlew :app:testDebugUnitTest --tests "com.rocioplata.familyfinaiapp.data.profile.ProfileRepositoryImplTest"`: sin conexión no hay petición (`MockEngine` que falla si se llama) en las tres; éxito de `load` y de renombrar fija el nombre en la cabecera; fallo no lo toca; cambiar la contraseña no toca la cabecera. `./gradlew :app:assembleDebug`.
  - **Hecho cuando:** los tests pasan y la app compila.
  - **Evidencia:** 2026-12-01. `data/profile/ProfileRepositoryImpl.kt` (comprueba `connectivity.isOnline` antes de cada operación, como `FamilyManagementRepositoryImpl`) y `AppContainer.profileRepository` (`apiClient`, `headerRepository`, `connectivityObserver`). Los tests reutilizan `FakeHeaderRepository` y `FakeConnectivity` de `data/family/FamilyDataFakes.kt`. `./gradlew :app:assembleDebug :app:testDebugUnitTest` → BUILD SUCCESSFUL; `ProfileRepositoryImplTest` 7, 0 fallos: sin conexión las tres operaciones devuelven `Offline` sin ninguna petición y sin tocar la cabecera; `load` con éxito fija el nombre en la cabecera y con fallo no; renombrar con éxito fija el nombre del backend y rechazado no; cambiar la contraseña no toca la cabecera; contraseña actual incorrecta → `WrongCurrentPassword`. Mutación: sin la comprobación de conexión falla 1 test; restaurado. Suite JVM completa: 1629 tests, 0 fallos, 0 errores, 0 omitidos (leído de `app/build/test-results/testDebugUnitTest`). No se ejecutó `lintDebug` ni la suite instrumentada en esta sección.

## Navegación

- [x] **T-05 · Ruta «Perfil» en `MainViewModel`**
  - **Cubre:** RF-01 (CA-01) · **Depende de:** —
  - **Alcance:** `data object ProfileRoute : ManagementRoute`. `MainViewModel.openProfile()`: se abre sin familia (como `InvitationsRoute`) y solo sin otra gestión abierta; `managementBack()` la cierra sin cambiar la pestaña; no se cierra al desaparecer la familia activa. Rama en `ManagementPlaceholder` con un `ProfilePlaceholder` nuevo.
  - **Validación:** `./gradlew :app:testDebugUnitTest --tests "com.rocioplata.familyfinaiapp.ui.main.MainViewModelTest"`: abre con y sin familias y desde cualquier pestaña; no se abre sobre otra gestión; atrás vuelve a la misma pestaña; perder la familia activa no la cierra.
  - **Hecho cuando:** los tests pasan.
  - **Evidencia:** 2026-12-01. `ProfileRoute` en `ui/main/ManagementRoute.kt`; `MainViewModel.openProfile()`; en `openRoute`, `ProfileRoute` no está ligada a familia y solo se abre sin otra gestión (como `InvitationsRoute`); `managementBack()` la cierra. Al no llevar familia, la vigilancia de la familia activa no la cierra ni avisa. `ui/main/ProfilePlaceholder.kt` (etiqueta `profile_screen`, flecha `profile_back`, cadenas `profile_title` y `profile_back_description`) y rama en `ManagementPlaceholder`; mientras no llegue T-09, `MainScreen.managementContent` también muestra el placeholder para `ProfileRoute`. `./gradlew :app:testDebugUnitTest --tests "…ui.main.MainViewModelTest"` → BUILD SUCCESSFUL; 101 tests (5 nuevos: se abre desde cada pestaña y atrás vuelve a la misma; se abre sin familias y con las familias sin cargar; no se abre sobre otra gestión ni otra sobre ella; no se cierra ni avisa si cambian o se pierden las familias; abrirlo desde el selector lo cierra), 0 fallos. Mutación: ligada a la familia fallan 2 tests (sin familias y familias perdidas); restaurado.
- [x] **T-06 · El avatar abre «Perfil»**
  - **Cubre:** RF-01 (CA-01, CA-16) · **Depende de:** T-05
  - **Alcance:** `MainHeader`: `Avatar` con `onClick`, `Role.Button` y etiqueta «Abrir perfil» (con la inicial si la hay), sin cambiar su aspecto ni su área táctil. `MainScreen` (ambas sobrecargas) recibe `onProfileClick` y lo conecta a `openProfile`. `TestMainHost` reproduce la apertura. Nota en `002-main-header/SPEC.md`: RF-06 sustituido por RF-01 de la 011.
  - **Validación:** `./gradlew :app:connectedDebugAndroidTest -Pandroid.testInstrumentationRunnerArguments.class=com.rocioplata.familyfinaiapp.ui.main.MainScreenTest`: el avatar se anuncia como botón con su etiqueta; tocarlo desde cada pestaña y sin familias muestra «Perfil» sin cabecera ni barra; atrás vuelve a la pestaña. (Ningún test de UI comprobaba el avatar inactivo de CA-08 de la 002; no hay test que retirar.)
  - **Hecho cuando:** los tests pasan.
  - **Evidencia:** 2026-12-01. `MainHeader`: `Avatar` con `clip(CircleShape)` y `clickable(role = Role.Button)` sobre los 48 dp antes del relleno, sin cambiar su aspecto; etiqueta «Abrir perfil» o «Abrir perfil, inicial X» (cadenas `header_avatar_*`, antes «Perfil de usuario…»). `onProfileClick` en `MainHeader`, en las dos sobrecargas de `MainScreen` y en `MainScreenContent`; la entrada con estado lo conecta a `openProfile`. `TestMainHost` abre `ProfileRoute` y muestra `ProfilePlaceholder`. `MainScreenTest` y `MainScreenBehaviorTest` usan la etiqueta nueva. Nota en `002-main-header/SPEC.md` (RF-06 y CA-08 modificados por la 011). `ANDROID_SERIAL=emulator-5554 ./gradlew :app:connectedDebugAndroidTest -P…class=…MainScreenTest,…MainScreenBehaviorTest` → BUILD SUCCESSFUL; emulador «Medium_Phone_API_37.0»: `MainScreenTest` 48 (4 nuevos: el avatar tiene acción, rol botón y área táctil de 48 × 48 dp; sin nombre se etiqueta «Abrir perfil»; desde cada pestaña abre «Perfil» sin cabecera, pestañas ni «+» y la flecha vuelve a esa pestaña; sin familias se abre y el atrás del sistema vuelve) y `MainScreenBehaviorTest` 7, 0 fallos (leído de `app/build/outputs/androidTest-results/connected/debug`, de esta ejecución). App reinstalada después (`installDebug`). Suite JVM completa: 1634 tests, 0 fallos, 0 errores, 0 omitidos. No se ejecutó `lintDebug` en esta sección.

## Pantalla de perfil

- [ ] **T-07 · `ProfileViewModel`: carga y nombre**
  - **Cubre:** RF-02 a RF-04, RF-08, RF-09 (CA-02 a CA-06, CA-13 a CA-15) · **Depende de:** T-04
  - **Alcance:** `ui/profile/ProfileUiState.kt` y `ProfileViewModel.kt`: nombre desde `header.header`; correo `Loading`/`Loaded`/`Unavailable`; `reload()` (ignorado si hay una carga en curso) para el inicio, `ON_START`, la reconexión y «Reintentar». Formulario `EditName`: texto con tope de 60, validación con `AuthValidation` al perder el foco y al guardar, mismo nombre recortado → cierra sin llamar, `busy` fijado antes de lanzar, errores del backend al campo, `Offline`/`Network` → aviso sin conexión, lo escrito se conserva. `requestClose`/`confirmDiscard`/`dismissDiscard` como en `FamilyCreateViewModel`.
  - **Validación:** `./gradlew :app:testDebugUnitTest --tests "com.rocioplata.familyfinaiapp.ui.profile.ProfileViewModelTest"` con un repositorio falso: carga con y sin conexión y reintento; nombre válido → se cierra y se ve el nuevo; mismo nombre → sin llamada; vacío → `REQUIRED`; 61 caracteres no entran; sin conexión → aviso y texto conservado; doble `save` → una llamada; atrás con cambios pide descarte y sin cambios cierra.
  - **Hecho cuando:** los tests pasan.
  - **Evidencia:**
- [ ] **T-08 · `ProfileViewModel`: contraseña y cierre de sesión**
  - **Cubre:** RF-05 a RF-09 (CA-07 a CA-15) · **Depende de:** T-07
  - **Alcance:** Formulario `ChangePassword` (actual, nueva, repetir; visibilidad por campo): reglas de `AuthValidation`; éxito → cierra y evento «Contraseña actualizada.»; `WrongCurrentPassword` → error en «Contraseña actual»; `WeakPassword` → en «Nueva contraseña»; sin conexión y genérico como en T-07. Cierre: `requestLogout` abre la confirmación, `dismissLogout` la cierra sin llamar, `confirmLogout` llama a la función `logout` recibida; `NoConnection` → evento «Necesitas conexión para cerrar sesión.», `Unknown` → genérico. Una sola operación a la vez entre nombre, contraseña y cierre; atrás bloqueado durante cualquiera.
  - **Validación:** `./gradlew :app:testDebugUnitTest --tests "com.rocioplata.familyfinaiapp.ui.profile.ProfileViewModelTest"`: cada caso anterior; cancelar el cierre no llama; doble `confirmLogout` → una llamada; con un cambio en curso no se abre otro ni se cierra sesión.
  - **Hecho cuando:** los tests pasan.
  - **Evidencia:**
- [ ] **T-09 · Pantalla «Perfil»**
  - **Cubre:** RF-02, RF-03, RF-07, RF-09 (CA-02, CA-03, CA-10 a CA-12, CA-14, CA-16) · **Depende de:** T-06, T-08
  - **Alcance:** `ui/profile/ProfileContent.kt` stateless (barra con atrás y «Perfil», avatar, nombre, correo o aviso sin conexión con «Reintentar», tres acciones, confirmación de cierre, avisos de una sola vez, progreso y controles deshabilitados) y `ProfileScreen.kt` (ViewModel con clave `…-profile-<instancia>`, `ON_START`, reconexión, `BackHandler`). `MainScreen.managementContent` muestra `ProfileScreen` para `ProfileRoute`. `ProfileTexts.kt` y cadenas nuevas.
  - **Validación:** `./gradlew :app:connectedDebugAndroidTest -Pandroid.testInstrumentationRunnerArguments.class=com.rocioplata.familyfinaiapp.ui.profile.ProfileContentTest`: nombre, correo sin edición y tres acciones; aviso sin conexión con «Reintentar»; confirmación de cierre con su texto, cancelar y confirmar; controles deshabilitados en curso; nombre y correo largos con fuente grande no cortan las acciones. `./gradlew :app:assembleDebug`.
  - **Hecho cuando:** los tests pasan y la app compila.
  - **Evidencia:**
- [ ] **T-10 · Formularios de nombre y contraseña**
  - **Cubre:** RF-04, RF-05, RF-06, RF-08 (CA-04 a CA-09, CA-13, CA-15, CA-16) · **Depende de:** T-09
  - **Alcance:** `ui/profile/EditNameDialog.kt` (como `PaymentMethodFormDialog`) y `ChangePasswordDialog.kt` (diálogo a pantalla completa, campos ocultos con el control mostrar/ocultar de `AuthContent`, `imePadding` y desplazamiento); errores por campo, confirmación de descarte, foco al primer campo con error al guardar. Los tests de UI cierran el teclado en `@After`.
  - **Validación:** `./gradlew :app:connectedDebugAndroidTest -Pandroid.testInstrumentationRunnerArguments.class=com.rocioplata.familyfinaiapp.ui.profile.ProfileContentTest`: errores por campo y tope de 60; mostrar/ocultar cambia su etiqueta; atrás con cambios pide descarte; con `StateRestorationTester`, el formulario abierto y lo escrito se conservan.
  - **Hecho cuando:** los tests pasan.
  - **Evidencia:**

## Cierre

- [ ] **T-11 · Comprobaciones automáticas completas**
  - **Cubre:** Regresión · **Depende de:** T-10
  - **Alcance:** Suite JVM e instrumentada completas y lint; corregir lo que falle. No dejar la app desinstalada del emulador.
  - **Validación:** `./gradlew :app:assembleDebug :app:testDebugUnitTest :app:lintDebug` y `./gradlew :app:connectedDebugAndroidTest`.
  - **Hecho cuando:** todo pasa sin avisos nuevos de lint, o cada fallo previo está identificado.
  - **Evidencia:**
- [ ] **T-12 · Pruebas manuales contra el backend local**
  - **Cubre:** CA-01 a CA-15 · **Depende de:** T-11
  - **Alcance:** Emulador con `scripts/dev-reverse.sh` y backend local (`main`), cuentas DEV_TEST/DEV_TEST2 de `local.properties`. Abrir «Perfil» desde cada pestaña y sin familias; correo con y sin conexión; editar el nombre (cabecera y reapertura en modo avión); cambiar la contraseña, cerrar sesión, entrar con la antigua (falla) y la nueva, y **volver a la contraseña original**; contraseña actual incorrecta con otra sesión abierta (segundo emulador o `curl`) que sigue válida; cerrar sesión con y sin red y cancelando; pulsaciones repetidas con red lenta; rotación con formulario abierto.
  - **Validación:** tabla por criterio con resultado y captura cuando aporte.
  - **Hecho cuando:** cada criterio está verificado o marcado como no verificado con su motivo, y la cuenta de prueba tiene su contraseña original.
  - **Evidencia:**
- [ ] **T-13 · Accesibilidad manual**
  - **Cubre:** CA-16 · **Depende de:** T-11
  - **Alcance:** TalkBack, fuente al 200 % y modo oscuro en el avatar, «Perfil», los dos formularios (con teclado abierto) y la confirmación de cierre. Restaurar los ajustes del emulador al terminar.
  - **Validación:** lista de pantallas con resultado.
  - **Hecho cuando:** el resultado está registrado, incluido lo que el entorno no permita.
  - **Evidencia:**
- [ ] **T-14 · Documentación final**
  - **Cubre:** — · **Depende de:** T-12, T-13
  - **Alcance:** `AGENTS.md` (arquitectura: perfil, `ProfileRoute`, `setDisplayName`, excepción de `SessionAuth` por BG-03; navegación: el avatar abre «Perfil»), `docs/ROADMAP.md` (fila 11 y su estado), `BACKEND_GAPS.md` de la 011 con lo observado en ejecución, nota en `003-auth/SPEC.md` (el botón de cierre de RF-08 ya existe) y copia del contrato si difiere (`docs/backend/api-contract.md` §3.2: `IDENTITY.USER_NOT_FOUND`, que cambiar la contraseña no cierra sesiones). `CLAUDE.md` no se toca.
  - **Validación:** revisar referencias y que cada CA apunte a su evidencia.
  - **Hecho cuando:** los documentos coinciden con lo implementado.
  - **Evidencia:**

## Criterios y evidencia

| Criterio | Tareas | Estado |
| --- | --- | --- |
| CA-01 | T-05, T-06, T-12 | Pendiente |
| CA-02 | T-03, T-07, T-09, T-12 | Pendiente |
| CA-03 | T-04, T-07, T-09, T-12 | Pendiente |
| CA-04 | T-02, T-04, T-07, T-10, T-12 | Pendiente |
| CA-05 | T-07, T-10, T-12 | Pendiente |
| CA-06 | T-07, T-10, T-12 | Pendiente |
| CA-07 | T-03, T-08, T-10, T-12 | Pendiente |
| CA-08 | T-08, T-10, T-12 | Pendiente |
| CA-09 | T-01, T-03, T-08, T-10, T-12 | Pendiente |
| CA-10 | T-08, T-09, T-12 | Pendiente |
| CA-11 | T-08, T-09, T-12 | Pendiente |
| CA-12 | T-08, T-09, T-12 | Pendiente |
| CA-13 | T-04, T-07, T-08, T-10, T-12 | Pendiente |
| CA-14 | T-07, T-08, T-09, T-12 | Pendiente |
| CA-15 | T-07, T-10, T-12 | Pendiente |
| CA-16 | T-06, T-09, T-10, T-13 | Pendiente |
