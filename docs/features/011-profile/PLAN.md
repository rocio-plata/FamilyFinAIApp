# PLAN: Perfil (nombre visible, contraseña y cierre de sesión)

**SPEC de referencia:** `docs/features/011-profile/SPEC.md`
**Versión de la spec revisada:** aprobada el 2026-12-01 (sin commit todavía)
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

Rutas relativas a `app/src/main/java/com/rocioplata/familyfinaiapp/` salvo que se indique otra cosa.

| Componente o archivo existente | Ruta verificada | Responsabilidad y uso previsto |
| --- | --- | --- |
| `SessionManager.logout()` | `session/SessionManager.kt` | Cierre de sesión de la 003 (RF-08/RF-09): `POST /auth/logout`, `LogoutResult.Success/NoConnection/Unknown`; con éxito o `401` termina la sesión y `AppRoot` muestra el acceso. Se reutiliza sin cambios (RF-07). |
| `SessionAuth` | `data/network/SessionAuthPlugin.kt` | Añade el Bearer y, ante **cualquier** `401`, renueva y reintenta una vez. Se modifica para BG-03 (RF-06). |
| `AppContainer` | `AppContainer.kt` | DI manual: `apiClient` (con `SessionAuth`), `connectivityObserver`, `headerRepository`, `sessionManager`. Se añade el repositorio de perfil. |
| `HeaderRepository` / `HeaderRepositoryImpl` | `domain/header/HeaderRepository.kt`, `data/header/HeaderRepositoryImpl.kt` | Fuente del nombre visible de la cabecera (`HeaderData.displayName`, guardado en `header_cache`). Tiene cambios locales con versión por recurso (`familiesVersion`, `invitationsVersion`) para que un refresco antiguo no los pise. Se añade el cambio local del nombre (RF-04). |
| `HeaderRemoteDataSource.displayName()` | `data/header/HeaderRemoteDataSource.kt` | Ya hace `GET /me/profile`, pero solo lee `displayName`. Se mantiene para la cabecera. |
| `AuthValidation` y `FieldError` | `domain/auth/AuthValidation.kt` | Reglas del registro: `validateDisplayName` (1–60 recortado), `validateNewPassword` (≥ 8), `validatePasswordConfirmation`, `validateLoginPassword` (no vacía). Se reutilizan tal cual. |
| `AuthTexts` y cadenas `auth_*` | `ui/auth/AuthTexts.kt`, `res/values/strings.xml` | Mensajes de `FieldError`, «Sin conexión…», genérico y «Necesitas conexión para cerrar sesión.». Se reutilizan. |
| Rutas en memoria | `ui/main/ManagementRoute.kt`, `ui/main/FamilyRoute.kt`, `ui/main/MainViewModel.kt` (`openRoute`, `managementBack`), `ui/main/MainScreen.kt` (`managementContent`, `ManagementPlaceholder`) | `InvitationsRoute` y `FamilyRoute.Create` son rutas a pantalla completa que no dependen de ninguna familia. Se añade `ProfileRoute` con el mismo patrón (RF-01). |
| Avatar de la cabecera | `ui/main/MainHeader.kt` (`Avatar`) | Hoy sin acción y con `clearAndSetSemantics`. Pasa a ser un botón (RF-01, CA-16). La cabecera también se ve sin familias (`MainScreen.kt`, `NoFamiliesContent`). |
| Formulario con descarte | `ui/family/FamilyCreateViewModel.kt`, `ui/paymentmethods/PaymentMethodFormDialog.kt` | Patrón de referencia: `isSaving` fijado antes de lanzar la corrutina, `requestClose`/`confirmDiscard`/`dismissDiscard`, diálogo de formulario sobre la pantalla. |
| Tests | `app/src/test/.../data/network/SessionAuthPluginTest.kt`, `.../ui/main/MainViewModelTest.kt`, `app/src/androidTest/.../ui/main/TestMainHost.kt`, `MainScreenTest.kt` | Se amplían; los nuevos siguen el estilo de `FamilyCreateContentTest` y los tests de ViewModel con fakes. |

**Convenciones y patrón de referencia:** capas `domain/<feature>`, `data/<feature>`, `ui/<feature>`; el remoto
devuelve resultados tipados y nunca lanza por red o servidor (relanza `CancellationException`); el repositorio
comprueba la conectividad y devuelve `Offline` sin llamar al backend; ViewModel con `StateFlow<…UiState>` y
clave por apertura de la ruta; contenido stateless con estado y callbacks. Patrón más cercano: la 009
(`FamilyCreateViewModel`, `InvitationsRoute`).

## Solución propuesta

<!-- Explica el enfoque y sus motivos. Describe las responsabilidades y el
recorrido de datos y eventos hasta la interfaz. Usa un diagrama si aporta claridad. -->

1. **Entrada (RF-01).** `ProfileRoute` es una `ManagementRoute` más, no ligada a familia: `MainViewModel.openProfile()`
   la abre solo si no hay otra gestión abierta (también sin familias) y `managementBack()` la cierra y vuelve a la
   pestaña de origen, que no cambia. El avatar recibe `onClick` y se anuncia como botón.
2. **Datos del perfil (RF-02, RF-03).** Nuevo `ProfileRepository` en `domain/profile` con su implementación en
   `data/profile`, que habla con `GET /me/profile`, `PATCH /me/display-name` y `PATCH /me/password` por el `apiClient`.
   El correo vive solo en memoria del `ProfileViewModel`. El nombre que muestra «Perfil» es siempre el de la
   cabecera (`HeaderRepository.header`), así se ve de inmediato y sin conexión. Cuando `GET /me/profile` responde, el
   repositorio fija ese nombre en la cabecera, para que las dos coincidan.
3. **Editar nombre (RF-04).** Al guardar con éxito, el repositorio llama a un nuevo
   `HeaderRepository.setDisplayName(name)`. Este cambio local sube una versión del recurso `displayName` (como
   `familiesVersion`), así un refresco de la cabecera que empezó antes no vuelve a poner el nombre viejo. Lo guardado
   es lo que respondió el backend (`displayName` recortado). Un nombre igual al actual tras recortar no llama al backend.
4. **Cambiar contraseña (RF-05, RF-06).** Se envía tal cual. `IDENTITY.INVALID_CREDENTIALS` → fallo
   `WrongCurrentPassword`; `IDENTITY.WEAK_PASSWORD` → error junto a «Nueva contraseña». Para BG-03, `SessionAuth` deja de
   renovar ante un `401` cuyo `error` sea `IDENTITY.INVALID_CREDENTIALS`: devuelve la respuesta tal cual, sin renovar ni
   reintentar. Es la única respuesta `401` del backend que no indica un token inválido (`domain-error-http-status.ts`),
   así que el resto de casos sigue igual.
5. **Cerrar sesión (RF-07).** `ProfileViewModel` recibe la función `logout` de `SessionManager` y la llama tras la
   confirmación. Con éxito no hace nada más: la sesión termina y `AppRoot` cambia al acceso, como ya ocurre al expirar.
6. **Concurrencia (RF-09).** El `ProfileViewModel` tiene una sola operación de cambio (`busy`) fijada antes de lanzar la
   corrutina; mientras dura, las acciones, los formularios y el atrás no hacen nada.

Recorrido: avatar → `MainViewModel.openProfile()` → `MainScreen.managementContent(ProfileRoute)` → `ProfileScreen`
(crea el ViewModel con el container) → `ProfileViewModel` combina `header.header` (nombre), su estado local (correo,
carga, formulario, operación, aviso) → `ProfileContent` stateless.

## Módulos y componentes afectados

<!-- Si el proyecto está modularizado, identifica los módulos afectados, sus
responsabilidades y la dirección de sus dependencias. Respeta los límites
existentes y justifica cualquier módulo o dependencia nueva. Si no está
modularizado, describe las carpetas o componentes afectados sin introducir
modularización fuera del alcance; marca la tabla de módulos como No aplica. -->

| Módulo | Existe / nuevo | Responsabilidad y cambios | Dependencias afectadas |
| --- | --- | --- | --- |
| No aplica | — | Un solo módulo `app/`; se organiza por paquetes | — |

<!-- Distingue lo que se reutiliza, modifica o crea. Las rutas nuevas son propuestas.
Señala impacto sobre modelos, contratos o componentes compartidos. -->

| Componente o ruta | Acción | Cambio y responsabilidad | Requisito relacionado |
| --- | --- | --- | --- |
| `domain/profile/UserProfile.kt` | Crear | `UserProfile(email, displayName)`. | RF-02 |
| `domain/profile/ProfileFailure.kt` | Crear | `Offline`, `Network`, `InvalidDisplayName`, `WrongCurrentPassword`, `WeakPassword`, `Unknown`; `ProfileResult<T>` (`Success`/`Failure`). | RF-03 a RF-08 |
| `domain/profile/ProfileRepository.kt` | Crear | `load()`, `updateDisplayName(name)`, `changePassword(current, new)`. | RF-02 a RF-06, RF-08 |
| `data/profile/ProfileRemoteDataSource.kt` | Crear | Las tres llamadas con los mismos timeouts que `HeaderRemoteDataSource`; traduce `error` sin leer `message`. | RF-03 a RF-06 |
| `data/profile/ProfileRepositoryImpl.kt` | Crear | Conectividad → `Offline` sin llamar; tras `load` o renombrar con éxito, `header.setDisplayName`. No guarda nada en disco. | RF-03, RF-04, RF-08 |
| `domain/header/HeaderRepository.kt`, `data/header/HeaderRepositoryImpl.kt` | Modificar | `setDisplayName(name)` con `displayNameVersion`; `fetch` descarta el nombre si la versión cambió. | RF-04 |
| `data/network/SessionAuthPlugin.kt` | Modificar | No renovar ante `401` con `error = IDENTITY.INVALID_CREDENTIALS` (BG-03). | RF-06 |
| `AppContainer.kt` | Modificar | `profileRepository` con `apiClient`, `connectivityObserver` y `headerRepository`. | RF-02 |
| `ui/main/ManagementRoute.kt` (o `ProfileRoute.kt`) | Crear | `data object ProfileRoute : ManagementRoute`. | RF-01 |
| `ui/main/MainViewModel.kt` | Modificar | `openProfile()`; `openRoute` y `managementBack` contemplan `ProfileRoute` sin familia. | RF-01 |
| `ui/main/MainHeader.kt`, `MainScreen.kt` | Modificar | Avatar con `onClick`, rol botón y etiqueta «Abrir perfil»; `onProfileClick`; rama `ProfileRoute` en `managementContent` y en `ManagementPlaceholder`. | RF-01 |
| `ui/main/ProfilePlaceholder.kt` | Crear | Pantalla provisional para los tests de UI sin ViewModel (como `FamilyRoutePlaceholder`). | RF-01 |
| `ui/profile/ProfileUiState.kt`, `ProfileViewModel.kt` | Crear | Estado de carga del correo, formulario abierto (`EditName` o `ChangePassword` con sus campos y errores), confirmación de descarte, confirmación de cierre, operación en curso y aviso de una sola vez. | RF-02 a RF-09 |
| `ui/profile/ProfileScreen.kt`, `ProfileContent.kt` | Crear | Entrada con estado (container, ON_START, conectividad) y contenido stateless. | RF-02, RF-03 |
| `ui/profile/EditNameDialog.kt`, `ChangePasswordDialog.kt` | Crear | Formularios: nombre como diálogo (igual que `PaymentMethodFormDialog`); contraseña como diálogo a pantalla completa por sus tres campos y el teclado. Control mostrar/ocultar como en `AuthContent`. | RF-04, RF-05 |
| `ui/profile/ProfileTexts.kt`, `res/values/strings.xml` | Crear/modificar | Textos nuevos («Perfil», «Editar nombre», «Cambiar contraseña», «Cerrar sesión», «Contraseña actualizada.», «La contraseña actual no es correcta.», aviso del correo sin conexión, «Se cerrará tu sesión en todos tus dispositivos.», «Abrir perfil»); los de validación, sin conexión, genérico y cierre sin conexión se reutilizan de `auth_*`. | RF-02 a RF-08 |

## Datos y contratos

<!-- Completa solo lo aplicable. Si un punto no aplica, indica el motivo. -->

- **Modelos y contratos de entrada y salida:** `GET /me/profile` → se leen `email` y `displayName` (`ignoreUnknownKeys`).
  `PATCH /me/display-name {displayName}` → `200 {displayName}`. `PATCH /me/password {currentPassword, newPassword}` →
  `204`. Errores: `400 IDENTITY.INVALID_DISPLAY_NAME`, `401 IDENTITY.INVALID_CREDENTIALS`, `400 IDENTITY.WEAK_PASSWORD`,
  `404 IDENTITY.USER_NOT_FOUND` (BG-04, → `Unknown`). Los DTO con contraseñas sobrescriben `toString()` para no
  mostrarlas, como los de auth.
- **Identificadores, relaciones y restricciones:** sin identificadores propios; el usuario es el de la sesión.
- **Origen de los datos mostrados y transformaciones:** nombre desde la cabecera (memoria y `header_cache`); correo
  desde `GET /me/profile`, solo en memoria del ViewModel. El nombre se envía recortado; las contraseñas tal cual.
- **Persistencia, consultas y actualizaciones:** solo cambia el nombre en `header_cache` mediante `setDisplayName`
  (misma clave `profile`, conservando el `userId`; el `savedAt` pasa a ser el del cambio, porque el valor lo acaba de
  confirmar el backend). El correo y las contraseñas no se guardan.
- **Convivencia entre datos locales y remotos:** `displayNameVersion` evita que un refresco de cabecera anterior al
  cambio deshaga el nombre nuevo; un refresco posterior trae el valor del backend, que es el mismo.
- **Compatibilidad y migraciones de datos existentes:** no aplica; `header_cache` no cambia de formato ni de
  `schemaVersion`.

## Estado, operaciones y errores

<!-- Cómo se implementan los comportamientos aprobados en la spec.
Referencia RF/CA y aplica las consideraciones relevantes de MOBILE_GUIDELINES.md. -->

- **Gestión del estado de interfaz y navegación:** `ProfileUiState` con `displayName` (de la cabecera), `email`
  (`Loading`, `Loaded`, `Unavailable(offline|error)`), `form` (nulo, `EditName`, `ChangePassword`), `confirmingDiscard`,
  `confirmingLogout`, `busy` (nulo, `SavingName`, `SavingPassword`, `LoggingOut`) y `event` de una sola vez
  («Contraseña actualizada.», «Necesitas conexión…», genérico). Atrás en «Perfil»: con formulario abierto lo trata
  el formulario (descarte); con la confirmación de cierre abierta la cancela; si no, `managementBack()`.
- **Conservación y restauración del estado:** todo en el ViewModel, que sobrevive a la rotación (CA-15). Las
  contraseñas no van a `SavedStateHandle` ni a disco; tras terminar el proceso se vuelve a Inicio (comportamiento de
  todas las rutas en memoria).
- **Ejecución, concurrencia y cancelación de operaciones:** `busy` se fija antes de `viewModelScope.launch` (CA-14).
  La carga se repite en `ON_START` y al recuperar la conexión, ignorándose si ya hay una en curso; no compite con las
  operaciones de cambio. Salir de «Perfil» durante una carga la cancela con el ViewModel; durante un cambio el atrás
  está bloqueado.
- **Errores, reintentos y prevención de duplicados:** errores de validación por campo con las reglas de
  `AuthValidation` al perder el foco y al guardar; los del backend al campo correspondiente
  (`WrongCurrentPassword` → «Contraseña actual», `WeakPassword` → «Nueva contraseña», `InvalidDisplayName` → nombre);
  `Offline` y `Network` → «Sin conexión…»; el resto → genérico. Lo escrito se conserva siempre y se reintenta con
  «Guardar». Cerrar sesión: `NoConnection` → «Necesitas conexión para cerrar sesión.», `Unknown` → genérico.
  Renombrar y cambiar la contraseña son idempotentes, así que un fallo incierto no necesita comprobación previa.
- **Otras consideraciones mobile aplicables y su solución:** avatar con `Role.Button` y etiqueta «Abrir perfil» con
  la inicial; área táctil de 48 dp (ya la tiene). Campos con `imePadding` y desplazamiento; nombres y correos largos con
  ajuste o elipsis; mostrar/ocultar reutiliza el control de `AuthContent`, cuya etiqueta cambia entre «Mostrar contraseña» y «Ocultar contraseña». Correo y contraseñas fuera de logs.

## Dependencias y configuración

<!-- Librerías, servicios, permisos o configuración afectados. Verifica compatibilidad
con el proyecto y justifica las incorporaciones. No agregues dependencias por defecto. -->

- Ninguna dependencia nueva. Ktor 3.3.3 (`gradle/libs.versions.toml`) ya está configurado. Para leer el `error` de un
  `401` en `SessionAuth` sin consumir la respuesta que recibe el data source, se usa `HttpClientCall.save()` de Ktor;
  la primera tarea comprueba que la API existe en esa versión y cómo se comporta con `ktor-client-mock`.
- Sin permisos nuevos ni cambios en `backup_rules.xml` / `data_extraction_rules.xml` (no hay caché nueva).

## Estrategia de validación

<!-- Una fila por criterio de la spec. Selecciona el método capaz de demostrarlo:
test unitario, integración, UI o prueba manual. No todos requieren todos los métodos.
Identifica tests existentes y separa los nuevos propuestos. Incluye regresiones relevantes.
Una captura aislada no demuestra persistencia ni ausencia de peticiones de red. -->

| Criterio | Método y test existente o propuesto | Entorno y datos necesarios | Evidencia prevista |
| --- | --- | --- | --- |
| CA-01 | Unitario `MainViewModelTest` (abrir sin familias, no sobre otra gestión, atrás conserva la pestaña); UI `MainScreenTest` (tocar el avatar abre el placeholder sin cabecera ni barra) | JVM; emulador | Tests en verde |
| CA-02 | UI nuevo `ProfileContentTest` (nombre, correo no editable, tres acciones); manual contra el backend local | Emulador + backend local, cuenta DEV_TEST | Tests y captura |
| CA-03 | Unitario `ProfileViewModelTest` (offline → `Unavailable`, reconexión → `Loaded`); `ProfileRepositoryImplTest` (offline sin llamada); manual en modo avión | JVM; emulador | Tests; pasos manuales en `TASKS.md` |
| CA-04 | Unitario `HeaderRepositoryImplTest` (`setDisplayName` en memoria y caché; refresco previo no lo pisa); `ProfileRepositoryImplTest`; manual reabriendo en modo avión | JVM; emulador + backend | Tests y pasos manuales |
| CA-05 | Unitario `ProfileViewModelTest` (mismo nombre recortado → sin llamada) | JVM | Test |
| CA-06 | Unitario `ProfileViewModelTest`; UI `ProfileContentTest` (tope de 60) | JVM; emulador | Tests |
| CA-07 | Unitario `ProfileRemoteDataSourceTest` (`204`) y `ProfileViewModelTest`; manual: cambiar, cerrar sesión, entrar con la antigua y la nueva | Backend local con cuenta de prueba (se restaura la contraseña al final) | Tests; pasos manuales |
| CA-08 | Unitario `ProfileViewModelTest` | JVM | Test |
| CA-09 | Unitario `SessionAuthPluginTest` (`401 IDENTITY.INVALID_CREDENTIALS` no renueva ni reintenta; `401 AUTH.INVALID_TOKEN` sigue renovando); `ProfileRemoteDataSourceTest`; manual con dos dispositivos o emulador + `curl` | JVM; backend local | Tests; pasos manuales |
| CA-10 | Unitario `ProfileViewModelTest` (llama a `logout` tras confirmar); regresión `SessionManagerTest`; manual reabriendo la app | JVM; emulador + backend | Tests; pasos manuales |
| CA-11 | Unitario `ProfileViewModelTest` (cancelar no llama) | JVM | Test |
| CA-12 | Unitario `ProfileViewModelTest` (`NoConnection` → aviso, sigue en «Perfil»); manual en modo avión | JVM; emulador | Tests; pasos manuales |
| CA-13 | Unitario `ProfileRepositoryImplTest` (offline → `Offline` sin petición, con `MockEngine` que falla si se llama) | JVM | Test |
| CA-14 | Unitario `ProfileViewModelTest` (doble `save`/`confirmLogout` → una llamada); UI (controles deshabilitados) | JVM; emulador | Tests |
| CA-15 | Unitario `ProfileViewModelTest` (descarte); UI `ProfileContentTest` con `StateRestorationTester` o manual rotando | JVM; emulador | Tests o pasos manuales |
| CA-16 | UI `MainScreenTest` (avatar con rol botón y etiqueta); manual con TalkBack y fuente máxima | Emulador | Test; capturas y notas en `TASKS.md` |

**Comprobaciones de regresión:** `SessionAuthPluginTest` completo, `SessionManagerTest`, `HeaderRepositoryImplTest`,
`SessionEndDuringHeaderRefreshTest`, `MainViewModelTest`, `MainScreenTest`, `MainScreenBehaviorTest`, `AppRootTest`.
Antes de cerrar se ejecuta la suite unitaria completa y `lintDebug`.

**Comandos verificados para compilar y ejecutar tests:** `./gradlew :app:assembleDebug`,
`./gradlew :app:testDebugUnitTest`, `./gradlew :app:lintDebug` y `./gradlew :app:connectedDebugAndroidTest`
(de `AGENTS.md`).

**Pruebas en dispositivo, emulador o simulador:** emulador con `scripts/dev-reverse.sh` y el backend local
(`familyFinAI-backend`, `main`), cuentas DEV_TEST/DEV_TEST2 de `local.properties`: abrir «Perfil» desde cada pestaña y
sin familias, editar el nombre, cambiar la contraseña (y volver a la original), contraseña actual incorrecta, cerrar
sesión con y sin red, rotación con formulario abierto, TalkBack y fuente máxima.

**Limitaciones del entorno:** CA-09 «la otra sesión sigue iniciada» necesita dos clientes; si no hay un segundo
emulador se comprueba con `curl` contra el backend local usando la otra sesión. TalkBack con voz se comprueba a mano y
puede quedar pendiente como en funcionalidades anteriores; se registrará en `TASKS.md`.

<!-- Esta sección planifica la validación. Durante la implementación, registra
en TASKS.md o en el informe de validación acordado los resultados y evidencias
reales. Distingue pruebas ejecutadas, fallidas, no ejecutadas y bloqueadas.
Compilar o tener tests en verde no sustituye revisar los criterios de la spec. -->

## Orden de implementación

<!-- Etapas y dependencias principales. El desglose ejecutable se escribe en TASKS.md.
Incluye puntos de comprobación para avanzar con cambios pequeños. -->

1. **`SessionAuth` y BG-03:** comprobar `HttpClientCall.save()` en Ktor 3.3.3, no renovar ante
   `IDENTITY.INVALID_CREDENTIALS`. Comprobación: `SessionAuthPluginTest` en verde.
2. **Cabecera:** `setDisplayName` con versión. Comprobación: `HeaderRepositoryImplTest` y
   `SessionEndDuringHeaderRefreshTest`.
3. **Dominio y datos de perfil:** modelos, remoto, repositorio y `AppContainer`. Comprobación: tests de remoto y
   repositorio con `MockEngine`.
4. **Navegación:** `ProfileRoute`, `openProfile`, avatar como botón y placeholder. Comprobación: `MainViewModelTest`
   y `MainScreenTest`.
5. **ViewModel de perfil:** carga, formularios, descarte, cierre de sesión y operación única. Comprobación:
   `ProfileViewModelTest`.
6. **UI de perfil:** `ProfileScreen`, `ProfileContent` y los dos diálogos; textos. Comprobación: `ProfileContentTest`,
   `assembleDebug` y `lintDebug`.
7. **Pruebas manuales y documentación:** criterios en el emulador contra el backend local, evidencias en `TASKS.md`,
   `AGENTS.md` (arquitectura: perfil, `ProfileRoute`, BG-03 en `SessionAuth`), `ROADMAP.md` y nota en la 002 (RF-06
   sustituido).

## Riesgos y decisiones pendientes

<!-- Riesgos concretos de esta solución y cómo se resolverán, sin listas genéricas.
Escribe Ninguna en las decisiones pendientes cuando estén resueltas. -->

- **Riesgos y medidas acordadas:**
  - *Leer el cuerpo del `401` en el plugin consume la respuesta:* se usa la llamada guardada (`save()`) y se devuelve
    esa al data source; los tests cubren que el data source sigue leyendo el `error`. Si `save()` no sirve con
    `ktor-client-mock`, la alternativa es marcar la petición con un atributo propio y leer el código en el data source;
    se decidiría en la tarea 1 y se reflejaría aquí.
  - *Un refresco de cabecera en curso pisa el nombre nuevo:* `displayNameVersion` (cubierto por test).
  - *La sesión termina durante una operación de perfil:* `AppRoot` cambia al acceso y el ViewModel de perfil se
    descarta con la generación de sesión; no hace falta tratamiento propio.
  - *Cambiar la contraseña de la cuenta de prueba en las pruebas manuales:* se vuelve a la original al terminar y no se
    escribe en ningún documento.
- **Decisiones pendientes:** Ninguna.

<!-- ANTES DE SOLICITAR APROBACIÓN
Comprueba que el plan cubre los requisitos, respeta las exclusiones, reutiliza
componentes verificados y permite demostrar todos los criterios de aceptación.
Resuelve dudas y marcadores pendientes. Si la spec cambió, revisa su impacto.
Tras aprobar el plan, deriva TASKS.md con IDs, dependencias, referencias a RF/CA
y comprobaciones. No marques una tarea terminada sin realizar su validación;
si está bloqueada, registra el motivo.
-->
