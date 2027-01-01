# AGENTS.md - FamilyFinAIApp

## Alcance y prioridad

Estas instrucciones aplican a todo el repositorio. Las instrucciones más
específicas dentro de subdirectorios tienen prioridad para sus archivos. Las
indicaciones explícitas del usuario tienen prioridad sobre este documento.

Antes de planificar, revisar o cambiar código, leer íntegramente
`docs/GENERIC_RULES.md` y las reglas móviles relevantes en
`docs/MOBILE_GUIDELINES.md`, además de la especificación o plan asociado si
existe. No inventar requisitos; consultar cuando una decisión afecte el
comportamiento observable, el alcance o la persistencia.

## Proyecto

- Es una aplicación Android llamada `FamilyFinAIApp`.
- El módulo principal es `app/`.
- El código de producción está escrito en Kotlin y usa Jetpack Compose con
  Material 3.
- La configuración de dependencias se centraliza en
  `gradle/libs.versions.toml`; usar el Gradle Wrapper (`./gradlew`) en lugar de
  una instalación global de Gradle.
- Mantener el `namespace` y el `applicationId`
  `com.rocioplata.familyfinaiapp`, salvo que exista un requisito explícito para
  cambiarlos.
- Respetar los SDK y versiones configurados en los archivos Gradle. No
  actualizar dependencias o herramientas sin una necesidad concreta.
- No asumir que una librería o una arquitectura descrita en documentación
  externa ya está configurada: verificar primero el código y
  `gradle/libs.versions.toml`.

## Entorno de desarrollo

Cada variante apunta a un backend distinto a través de `BuildConfig.BACKEND_BASE_URL`:

- **debug** (desarrollo y pruebas locales): `http://localhost:3000`, el valor por
  defecto (`DEV_TARGET=device`). Requiere `adb reverse tcp:3000 tcp:3000` en el
  emulador o dispositivo; `scripts/dev-reverse.sh` lo aplica a todos los
  conectados (repetir tras reiniciarlos). En `local.properties` (no versionado),
  `DEV_TARGET=emulator` usa `http://10.0.2.2:3000` y `BACKEND_BASE_URL`
  sobrescribe el destino. La tarea `checkDevProperties` (enganchada a
  `preDebugBuild`) falla si `DEV_TARGET` no es `emulator` ni `device` y no hay
  `BACKEND_BASE_URL`.
- **release** (producción): `https://familyfinai-backend.onrender.com`, definida en
  `app/build.gradle.kts`; `local.properties` no la modifica. Se firma con las
  propiedades `RELEASE_STORE_FILE`, `RELEASE_STORE_PASSWORD`, `RELEASE_KEY_ALIAS` y
  `RELEASE_KEY_PASSWORD` de `local.properties`: sin ninguna, el APK sale sin
  firmar; si falta alguna o el keystore no existe, `checkReleaseSigning` falla. El
  keystore y sus contraseñas nunca se versionan.

Las credenciales de desarrollo de `local.properties` nunca se escriben en código,
logs ni documentación.

minSdk 34, target/compileSdk 36, Java 11.

## Convenciones de implementación

- Seguir la estructura existente de paquetes bajo
  `app/src/main/java/com/rocioplata/familyfinaiapp/`.
- Preferir APIs de Compose, Material 3 y AndroidX ya configuradas antes de
  introducir nuevas dependencias.
- Mantener funciones pequeñas, estado explícito y tipos seguros. No ocultar
  errores con `catch` vacíos, valores ficticios o fallbacks silenciosos.
- Para nuevas pantallas o flujos, definir los estados de carga, contenido,
  vacío, error y éxito cuando correspondan.
- Considerar ciclo de vida, conservación de estado, conectividad, accesibilidad,
  tamaños de pantalla, permisos, privacidad y rendimiento según
  `docs/MOBILE_GUIDELINES.md`.
- No incluir secretos, credenciales ni datos personales innecesarios en código,
  logs, fixtures o documentación.
- Usar corrutinas estructuradas y `viewModelScope` cuando se incorporen
  ViewModels. No capturar ni ocultar `CancellationException`; si se captura
  una excepción amplia, relanzar la cancelación antes de manejar otros
  errores.

## Arquitectura y UI

- Mantener separadas las capas de presentación, dominio y datos cuando el
  tamaño de la funcionalidad lo justifique. El dominio no debe depender de
  Android, Compose, DTOs ni implementaciones de datos.
- Mantener el acceso a datos y la lógica de negocio fuera de los composables.
  Preferir una entrada de pantalla con estado y una función de contenido
  stateless que reciba estado y callbacks.
- Para pantallas con estado observable, usar `StateFlow` y
  `collectAsStateWithLifecycle()` cuando las dependencias configuradas lo
  permitan.
- Definir explícitamente los estados válidos de cada pantalla (por ejemplo,
  carga, contenido, vacío y error) y conservar el patrón establecido por la
  funcionalidad existente.
- Colocar colores y tipografías reutilizables en `app/src/main/.../ui/theme/`;
  evitar valores hexadecimales hardcodeados en las pantallas.
- En todos los calendarios la semana empieza el lunes (decisión del 2026-12-13): crear el estado de un
  `DatePicker` con `rememberMondayFirstDatePickerState` (`ui/common/MondayFirstCalendar.kt`), nunca con
  `rememberDatePickerState`. Usa el locale del dispositivo con la extensión Unicode `fw-mon`, así que el idioma y el
  formato de las fechas no cambian (verificado en Android en `MondayFirstCalendarTest`).
- Antes de agregar navegación, revisar la solución existente y no introducir
  dos stacks de navegación diferentes sin una decisión documentada.

## Arquitectura actual del código

Paquetes bajo `app/src/main/java/com/rocioplata/familyfinaiapp/`, organizados por capa y
luego por funcionalidad (`domain/header`, `data/header`, `ui/main`), no según la estructura
`core/` + `features/` propuesta en el README.

- **DI manual**: `FamilyFinApp` (Application) crea un `AppContainer` con el `HttpClient` de
  Ktor (OkHttp, kotlinx.serialization con `ignoreUnknownKeys`, timeouts), DataStore,
  `ConnectivityObserver`, `SessionManager` y los repositorios. Hay dos `HttpClient`: uno público
  (login, registro, renovación) y otro de API con el plugin `SessionAuth`. Los ViewModels se crean en la
  entrada de pantalla con `viewModelFactory { initializer { ... } }` leyendo el container
  desde `LocalContext.current.applicationContext`.
- **Sesión**: `SessionManager` (ámbito de aplicación, `session/`) es la única fuente de verdad:
  expone `StateFlow<SessionState>` (`Loading`, `SignedOut(motivo?)`, `SignedIn(userId, generación)`)
  y es el `SessionProvider` de los repositorios (`current()` lanza
  `SessionUnavailableException(SessionFailure)`). Lee la sesión guardada una vez por proceso, la
  guarda cifrada con AES-GCM y clave del Keystore (`EncryptedSessionStore`, excluida de las copias
  de seguridad) y, bajo un `Mutex`, hace una sola renovación ante varios 401 (el backend rota el
  refresh token y revoca todas las sesiones si se reutiliza uno). El plugin `SessionAuth`
  (`data/network`) añade el Bearer y, ante un 401, renueva una vez y reintenta, salvo si el cuerpo trae
  `IDENTITY.INVALID_CREDENTIALS` (contraseña actual incorrecta al cambiarla, BG-03 de la 011): ese 401 se devuelve tal cual,
  sin renovar. Si el backend
  rechaza la renovación, la sesión termina con motivo `Expired` o `Security` y se borran sesión y
  caché de cabecera (`onSessionEnded`); sin red la sesión se conserva. `endSession` no debe
  esperar al refresco de cabecera en curso: `HeaderRepositoryImpl.clear()` usa su propio candado y
  un contador de época (ver `SessionEndDuringHeaderRefreshTest`). Al terminar la sesión también se vacían las cachés de categorías, medios de pago,
  movimientos, miembros y presupuestos (`AppContainer.onSessionEnded`), cada una con el mismo esquema de época
  (`SessionEndDuring…RefreshTest`). `Session`, los DTOs de auth y
  `RefreshOutcome` sobrescriben `toString()` para no filtrar tokens.
- **Datos**: los data sources remotos devuelven `RemoteResult.Success/Failure` con fallos de
  dominio tipados (`HeaderFailure`) y nunca lanzan por red/servidor; sí relanzan
  `CancellationException`. Los repositorios exponen un `Flow` de datos y un `suspend refresh()`
  que devuelve un resultado por recurso (cada recurso se refresca de forma independiente).
- **Caché offline** (`HeaderLocalDataSource`): un JSON por recurso en DataStore Preferences con
  `schemaVersion`, `userId` y `savedAt`. El repositorio descarta caché de otro usuario o de
  ≥7 días y marca `isStale` a partir de 24 h. Versión desconocida o JSON ilegible = sin datos.
- **Categorías** (`domain/categories`, `data/categories`, `ui/categories`): misma separación por
  capas que la cabecera. `CategoriesRepositoryImpl` expone un `Flow` por familia y `refresh`,
  y las mutaciones (crear, editar, archivar, eliminar categorías; añadir, renombrar, quitar,
  archivar y reordenar tags) devuelven un resultado tipado (`CategoryFailure`). La caché es
  `categories_cache` (DataStore, excluida de las copias de seguridad en `backup_rules.xml` y
  `data_extraction_rules.xml`) y comparte con la cabecera la regla de `data/cache/CachePolicy`
  (descarta a los 7 días, `isStale` a partir de 24 h). El backend emite los errores de dominio
  como `FINANCIAL_TRACKING.*` aunque el contrato documente `FINANCIAL.*`: se aceptan ambos
  prefijos (`BACKEND_GAPS.md` de la 005, BG-06). Los cambios requieren conexión y no hay cola
  offline; lo escrito se conserva ante un fallo.
  **Reversible y con orden (010)**: `Category` lleva `displayOrder` y `deprecatedAt` (opcionales en la caché sin cambiar
  `schemaVersion`; una copia antigua se lee sin ellos) y `inDisplayOrder()` ordena de forma estable por `displayOrder`; el
  repositorio no manda las archivadas al final (la UI las separa), así que archivar no cambia los colores de respaldo, que siguen
  a la posición. Archivar fija `deprecatedAt` al reloj local; la UI muestra «Archivada en <mes año>» (`formatShortMonth`) o solo
  «Archivada» si no hay fecha. Reactivar una categoría o un tag es en **dos pasos** porque el backend conserva la posición:
  `reactivate` y después un `PUT` de orden para llevarla al final de las activas; `ReactivationResult.Partial(orderFailure)` es
  «reactivada, pero no se pudo mover al final». `reorderCategories(familia, tipo, idsActivosEnOrden)` envía solo los ids y
  aplica en local la misma regla que el backend (`withOrder`: enviados primero, resto del tipo después, otro tipo intacto).
  `CategoriesViewModel` ordena con un `pendingOrder` optimista y una sola operación a la vez (`getAndUpdate`/`compareAndSet`); el
  modo «Reordenar» (asa de arrastre con `ui/common/DragReorder.kt` y subir/bajar para accesibilidad, «Listo» para salir) solo
  existe para el Propietario, sin búsqueda ni otra operación en curso. Un rechazo por categoría borrada o por rol actualiza la
  lista y el rol (`onInsufficientRole`) y no deja un orden a medias.
- **Medios de pago** (`domain/paymentmethods`, `data/paymentmethods`, `ui/paymentmethods`): misma
  separación por capas que categorías, sin código compartido con ella (los fallos son tipos
  distintos por funcionalidad). `PaymentMethodsRepositoryImpl` expone un `Flow` por familia
  (`paymentMethods`) y `refresh`, y las mutaciones (crear, renombrar, archivar, reactivar y eliminar) devuelven
  `PaymentMethodResult` con un `PaymentMethodFailure` tipado; sin conexión devuelven `Offline` sin
  llamar al backend (los cambios no tienen cola offline). Un solo `GET …?includeDeprecated=true`
  trae activos y archivados y el orden es el del backend. La caché es `payment_methods_cache`
  (DataStore, una clave por familia, `schemaVersion = 1`, excluida de las copias de seguridad en
  `backup_rules.xml` y `data_extraction_rules.xml`) y sigue `data/cache/CachePolicy`. Los errores
  de dominio se aceptan con el prefijo `FINANCIAL_TRACKING.*` que emite el backend y con
  `FINANCIAL.*` del contrato (BG-04 de la 006, confirmado en ejecución). `PaymentMethodsViewModel`
  (clave `sesión-familia`) combina el repositorio con la sección de archivados, el refresco, el
  formulario de alta y renombrado (`PaymentMethodFormState`; nombre recortado, tope de 40, descarte
  con confirmación), la acción pendiente (`PaymentMethodPendingAction`: confirmar archivar o
  eliminar, y la oferta de archivar si eliminar falla por movimientos asociados) y un evento de
  aviso (`PaymentMethodsEvent`: un fallo o `Reactivated`) en un `StateFlow<PaymentMethodsUiState>`.
  **Reactivar (ampliación del 2026-12-14)**: «Reactivar» en el menú ⋮ de un archivado llama a `reactivate` sin
  confirmación (`POST …/:id/reactivate`, idempotente); el repositorio solo cambia el estado, así que el medio vuelve a
  su lugar del orden del backend. Un medio que ya no existe (`NotFound`) avisa y refresca. Una sola operación de
  cambio a la vez (`isBusy`); recibe `onInsufficientRole`. `PaymentMethodsContent` es stateless
  (`PaymentMethodFormDialog` y el menú ⋮ por fila); `PaymentMethodTexts` traduce los fallos y
  distingue el aviso sin conexión de una acción del menú del del formulario.
- **Dinero y moneda de la familia** (`domain/money`, `ui/movements/MoneyFormat.kt`): `Money(amountMinor: Long,
  currency)` es siempre un entero en la unidad menor (nunca `Double`); sumar o restar exige la misma moneda y
  usa aritmética exacta. `MoneyInput` decide qué se puede escribir en el campo de monto según los decimales de
  la moneda (`java.util.Currency`: CLP 0, USD 2) y convierte texto ↔ unidad menor; la parte entera admite 12
  dígitos. El campo admite sumas y restas (RF-18 de la 007): `filter` acepta montos separados por `+` y `-`, `evaluate` devuelve
  `AmountEvaluation` (`Empty`, `Value`, `TooLarge`) y `resolve` da el resultado como texto; el formulario tiene botones «+» y «−»
  (`onAmountOperator`), muestra el resultado (`amountPreview`) y reemplaza la expresión al salir del campo (`onAmountFocusLost`)
  y al guardar. `MoneyFormat` (`formatted`, `formattedFor` con `-` en gasto y `+` en ingreso, `formattedSigned`) da
  formato con la configuración regional del dispositivo. La moneda de la familia llega en `Family.currency`
  (`defaultCurrency` de `GET /me/families`), guardada como campo opcional de `header_cache` sin cambiar su
  `schemaVersion`: una copia antigua se lee sin moneda. Sin moneda válida no se puede registrar un movimiento;
  al editar se usa la del propio movimiento.
- **Miembros de la familia** (`domain/members`, `data/members`): `FamilyMembersRepositoryImpl` descarga
  `GET /families/:id/members` y solo lee `userId`, `displayName` y `role`; el correo no se lee ni se guarda. Caché
  `members_cache` (una clave `members_<familia>`, `schemaVersion = 1`, excluida de las copias de seguridad,
  `CachePolicy`). Solo lee: sin operaciones de cambio ni conectividad. `ui/movements/MemberLabel.kt` resuelve
  quién registró un movimiento contra la lista y el `userId` de la sesión: `You` (se reconoce aunque no haya
  lista), `Named`, `NoName`, `FormerMember` (no está en la lista) o `Unavailable` (sin lista; el listado lo omite
  y el detalle lo indica).
- **Movimientos** (`domain/movements`, `data/movements`, `ui/movements`): misma separación por capas que
  categorías y medios de pago. `MovementsRepositoryImpl` expone `movements(familia, mes)` (Flow ya ordenado por
  día y `createdAt` descendentes), `movement(familia, id)` (busca solo en los meses cargados: el backend no tiene
  consulta individual, BG-06 de la 007), `refresh(familia, mes)` y las mutaciones `createMovement`, `editMovement` (primero
  los datos y después la categoría; `MovementEditResult` distingue `Success`, `Failure` y `Partial`) y
  `deleteMovement`. Sin conexión las mutaciones devuelven `Offline` sin llamar al backend (una edición sin
  cambios no llama). Cada cambio correcto se aplica a memoria y caché de los meses cargados conservando su
  `savedAt` (un movimiento que cambia de mes sale del mes actual); lo aplicado es lo que la app envió, no lo que
  responde el backend. La caché es `movements_cache` (clave `movements_<familia>_<yyyy-MM>` y
  `last_payment_method_<usuario>_<familia>`, `schemaVersion = 1`, excluida de las copias de seguridad,
  `CachePolicy`). El día se guarda como `LocalDate`: `MovementDates` (reloj y zona del dispositivo) envía el
  instante actual si es hoy y las 12:00 de ese día si es pasado, nunca futuro (BG-09 de la 007). Los errores de dominio se
  aceptan con los prefijos `FINANCIAL_TRACKING.*` y `FINANCIAL.*` (BG-07 de la 007). Presentación:
  `MovementsViewModel` (clave `sesión-familia`) combina el mes, el filtro de tipo y los repositorios de
  categorías, medios de pago y miembros en filas ya resueltas, con subtotal por día de lo visible y resumen del
  mes con todos; `MovementFormViewModel` es el formulario de alta y, con `movementId`, de edición (envía solo lo
  modificado, conserva lo archivado que el movimiento ya tenía y un resultado parcial deja el formulario abierto
  con lo pendiente); `MovementDetailViewModel` resuelve el detalle y elimina con confirmación (si el movimiento
  desaparece pasa al estado `Gone`, con "Volver al listado"). Los dos últimos tienen una clave de ViewModel por
  apertura de la ruta (`MainUiState.managementRouteInstance`), así que cada "+" empieza con un formulario nuevo.
  Todas las operaciones de cambio permiten una sola a la vez, con el indicador fijado antes de lanzar la corrutina.
- **Transferencias entre familias** (`domain/transfers`, `data/transfers`, `ui/transfers`; 021, entregas A y B): un gasto en el
  origen y un ingreso en el destino, entre dos familias de la persona con la misma moneda. Cada parte es un `Movement` normal
  con `transfer: TransferLink?` (sentido, nombre de la otra familia, su id solo si la persona está en ella, `linked` y
  `canManage`), así que listados, dashboard, presupuestos y reportes la suman sin código propio. `TransfersRepositoryImpl`
  (`createTransfer`, `transfer`, `editTransfer`, `deleteTransfer`) hace una sola llamada para las dos partes, no guarda nada y
  las aplica a los meses cargados con `MovementsRepository.applyExternal`/`removeTransfer`, con una `ChangeMark` tomada antes
  para descartar respuestas de otra sesión; no cambia el último medio de pago usado. **Alta**: «Transferencia» en el selector de tipo de `MovementFormContent`
  (solo si hay otra familia y no es edición, revisión de IA ni recurrente) pasa el `MovementDraft` a `TransferFormViewModel`,
  que vuelve con lo escrito al elegir otro tipo; el id lo genera el formulario y no cambia al reintentar. Las secciones comunes
  a los dos formularios están en `MovementFormSections.kt`. `TransferPaymentMethod.propose` elige el medio llamado
  «Transferencia» y, si no, el último usado. **Detalle**: vinculada y gestionable, edita (`MovementRoute.EditTransfer`, el mismo
  ViewModel con `editedMovementId`: familias y sentido fijos, envía solo lo modificado) y elimina en las dos; no gestionable,
  sin acciones y con el motivo; separada (`linked` falso, ya nadie está en las dos), como un movimiento normal. Usar
  `TransferLink?.canBeChanged()`, no `canManage` a secas. `ProposalsCalculator` las ignora como recurrentes y al ordenar
  categorías, pero cuentan en los presupuestos propuestos. Los fallos de una de las partes llegan como
  `TransferFailure.Side` y se muestran en el bloque de su familia.
  **Desde la IA (entrega B)**: con otra familia, `suggest` envía `supportsTransfers` y la sugerencia puede traer
  `AiSuggestion.transfer` (`SuggestedTransfer`: sentido, la otra familia o el motivo por el que no se eligió, `TransferIssue`).
  La revisión es el mismo formulario: `MovementFormViewModel` empieza en `state.transfer` con un `TransferPrefill`, el tipo se
  puede cambiar en los dos sentidos (en textos; no en recibos ni recurrentes) y el id de la transferencia es el de la
  sugerencia. Solo en la revisión, la categoría y la etiqueta de la otra familia se rellenan con las de la última igual
  (`latestTransfer`), sin pisar lo elegido ni contar como cambio al cerrar. Se confirma con
  `AiSuggestionsRepository.confirmTransfer`, que aplica las dos partes, y termina en la pestaña con `MainNotice.TransferSaved`.
  Las pendientes se ven como «Transferencia a/desde <familia>» (o «otra familia» si no está resuelta).
  **Frecuentes (entrega C)**: `Proposal.MissingTransfer` (`ProposalsCalculator.missingTransfers`) es una salida a otra familia
  repetida los 3 meses anteriores que falta este mes, agrupada por concepto y destino, con las reglas del recurrente de la 019
  (`overdue`, común a los dos); sin `counterpartFamilyId` no se propone. «Registrar» abre
  `MovementRoute.Create(frequentTransfer)`: `MovementFormViewModel` empieza en `state.transfer` con `TransferEntry.frequent` y
  `TransferFormViewModel` lee las dos partes de la última (`TransferLoad`, con «Reintentar») y empieza con sus datos y la fecha
  de hoy. Lo archivado queda vacío, también el medio (`SideFields.proposesPaymentMethod` falso: no se propone otro).
- **Dashboard** (`domain/dashboard`, `ui/dashboard`): se calcula **en la app** con los movimientos del mes
  (no usa `GET /families/:id/dashboard`, decisión del 2026-11-19), así coincide con «Movimientos», funciona con la
  copia local y se actualiza al instante. `DashboardCalculator` (puro, sin `Double`) da `monthTotals`,
  `categoryBreakdown` (porcentajes con `BigDecimal`, 1 decimal `HALF_UP`) y `comparison`: en el mes en curso compara
  del día 1 a hoy en ambos meses; en un mes pasado, meses completos; es nula (chip oculto) si el mes anterior es
  nulo, de otra moneda o suma 0, y una variación que redondea a 0,0 % es `UNCHANGED/NEUTRAL`. El color del chip
  sigue a `ChangeOutcome` (favorable: gastos que bajan o ingresos que suben = verde; desfavorable = rojo; sin
  cambio = gris), no al signo; usa `IncomeStrong`/`ExpenseStrong` (`ui/theme/Color.kt`) con texto blanco.
  `DashboardViewModel` combina los repositorios de movimientos y categorías con el mes y el tipo (solo en memoria)
  en `StateFlow<DashboardUiState>`; su clave de ViewModel es
  `main-<generación>-dashboard-<familia>-<activeFamilyInstance>`, de modo que cambiar de familia (también volver a la
  anterior) empieza con un dashboard nuevo. El mes del dashboard es independiente del de Movimientos.
  `DashboardContent` es stateless y `DonutChart` dibuja el gráfico. Ocupa el hueco `homeDashboardContent` de
  `MainScreen` (nulo en los tests de UI) dentro de `HomeContent`, que ya no tiene la sección «Categorías»: la gestión
  se abre con «Gestionar» en cada sección de categorías del dashboard.
  **Por medio de pago** (RF-16 a RF-18): bajo las categorías, `PaymentMethodsSection` muestra una tarjeta por medio con
  su monto del mes del tipo activo, calculada con `DashboardCalculator.paymentMethodBreakdown`
  (`PaymentMethodBreakdown`/`PaymentMethodAmount`): activos siempre (en $0 atenuados), archivados solo con monto y al
  final, y «Sin medio de pago» (`method == null`) al final si hay movimientos sin medio (el formulario de alta no lo
  permite; protege datos que no vengan de esta app). Un movimiento de un medio que no está en la lista cuenta en el
  total pero no tiene tarjeta, como con las categorías. `DashboardViewModel` recibe también `PaymentMethodsRepository`
  y la refresca con las categorías (su fallo no impide ver los totales); `Content.paymentMethods` es nulo mientras no
  haya datos. Las tarjetas (`AmountCard`, común con la de categoría, y `CardGrid`) no se pueden tocar y usan un único
  icono para los medios y otro para «Sin medio de pago». `HomeContent` solo dibuja su fila «Medios de pago» con
  «Gestionar» cuando no hay `dashboardContent`; con él, esa sección es del dashboard (`onManagePaymentMethods`).
- **Reportes** (`domain/reports`, `ui/reports`; 014): como el dashboard, **se calcula en la app** con
  `MovementsRepository` (no usa los endpoints de Reporting), sin datos ni caché propios. `ReportCalculator` (puro, sin
  `Double`) filtra (O dentro de un filtro, Y entre ellos; `null` es «Sin etiqueta» o «Sin medio de pago»), agrupa por
  categoría, etiqueta o medio de pago (un id que no está en su catálogo cae en «No disponible», para que los grupos
  sumen el total), compara con otro mes (si interviene el mes en curso, los dos se cortan en el día de hoy; el monto
  principal sigue siendo el del mes completo) y da la serie mes a mes (un mes sin datos no es cero). La variación y su
  signo favorable o desfavorable viven en `domain/money/Variation.kt`, compartidos con el dashboard.
  `ReportsViewModel` (clave
  `main-<generación>-reports-<familia>-<activeFamilyInstance>-<moneda>`) guarda en memoria mes, tipo,
  agrupación, filtros, mes comparado (sigue al anterior hasta elegir otro), rango del gráfico (6 o 12 meses), monto
  abierto y la posición de las listas; descarga el mes elegido, el comparado y los del gráfico con un máximo de 3 a la
  vez, y solo avisa `onInsufficientRole` por el elegido. La lista de movimientos de un monto es un estado de la pestaña
  (no una ruta), usa las filas de `ui/movements/MovementRows.kt` y abre el detalle con la ruta existente.
  `ReportsContent` es stateless y ocupa el hueco `reportsContent` de `MainScreen`; `TrendChart.kt` dibuja las barras
  con `Canvas`, con cada mes escrito y leído como texto.
- **Registro por texto con IA** (`domain/ai`, `data/ai`, `ui/ai`; 015): la persona escribe un movimiento con sus palabras,
  el backend propone tipo, monto, categoría, etiqueta, concepto y fecha, y nada se guarda sin «Confirmar». La app no tiene
  claves ni llamadas a proveedores de IA. `AiSuggestionsRepositoryImpl` (`usage`, `pending(familia)`, `refreshUsage`,
  `refreshPending`, `suggest`, `confirm`, `discard`) devuelve `AiSuggestionResult` con un `AiSuggestionFailure` tipado; sin
  conexión devuelve `Offline` sin llamar y **no guarda nada en disco**: la cuota y las pendientes viven en memoria (se vacían
  en `onSessionEnded`, con época como las cachés) y las comparten la pestaña y la pantalla del texto. La fuente remota
  (`AiSuggestionsRemoteDataSource`, §3.7) usa `ai-usage`, `suggestions`, `suggestions/text` (30 s de espera),
  `…/:id/confirm` y `DELETE …/:id`; un 429 `USAGE_LIMIT_EXCEEDED` trae `details.resetsAt` y deja la cuota en 0, un 503 es
  `ProviderUnavailable` y `SUGGESTION_EXPIRED`/`NOT_PENDING`/`NOT_FOUND` son `Gone`. `confirm` envía siempre todos los valores
  revisados (medio de pago incluido, `tagId` nulo explícito, `note` solo si no está vacía), es idempotente en el backend y el
  movimiento devuelto se aplica con `MovementsRepository.recordCreated` (mismo mapeo que los movimientos, `MovementJson.kt`).
  `AiReview` fija las reglas: texto de 1 a 500, confianza baja < 0,7, fecha futura recortada a hoy, vencida si `expiresAt` ≤
  ahora y pendientes visibles por `expiresAt` descendente. **El formulario de la 007 se reutiliza**: `MovementFormViewModel`
  acepta `prefill` (`MovementPrefill.fromSuggestion`: un monto en otra moneda se deja vacío), `submit` (devuelve
  `MovementSubmitResult`, con `Gone`), `onSaved` y `onGone`; con `prefill` dice «Revisar sugerencia»/«Confirmar», muestra el
  badge «Sugerido por IA», el texto original y los avisos, y si el último medio usado no sirve propone el predeterminado
  (`PaymentMethodsRepository.defaultPaymentMethodId`, `GET …/me/default-payment-method`). Presentación: la pestaña «IA»
  (`AiTabViewModel`, clave `main-<generación>-ai-tab-<familia>-<activeFamilyInstance>`) muestra la cuota y las pendientes
  (texto, monto y «Vence en …»; descartar con confirmación y `busyId`); `AiTextViewModel` (clave
  `main-<generación>-ai-text-<familia>-<apertura>`) es «Escribir con IA»: texto, cuota, una sugerencia a la vez y la revisión
  encima como estado (`reviewing` con origen `TEXT` o `LIST` y n.º de revisión en la clave del formulario). Con origen «texto»
  cerrar, descartar o `Gone` vuelven al texto; con origen «lista» terminan la ruta (`AiTextExit`). Límites del backend en
  `docs/features/015-ai-text-entry/BACKEND_GAPS.md`.
  **Dictado por voz (016)**: el botón «Dictar» del campo de «Escribir con IA» abre el diálogo de voz del sistema
  (`RecognizerIntent`, contrato `RecognizeSpeech` en `ui/ai/VoiceDictation.kt`): sin permiso `RECORD_AUDIO`, sin
  dependencias y sin audio en la app; sin `EXTRA_LANGUAGE` (idioma del dispositivo) y con `EXTRA_PREFER_OFFLINE`. Solo se
  muestra si alguna actividad atiende `RECOGNIZE_SPEECH` (`isSpeechRecognitionAvailable`, con `<queries>` en el manifiesto),
  y se vuelve a consultar en `ON_START`; una `ActivityNotFoundException` al lanzar cuenta como fallo y oculta el botón.
  `dictationResultOf` usa la primera alternativa; cancelar no hace nada y un error o una respuesta vacía avisan «No se
  entendió…». `AiTextViewModel.onDictationResult` añade lo dictado con `AiReview.appendDictation` (al final, con un
  espacio si hace falta y **sin recortar**: pasar de 500 lo marca el campo) y no pide sugerencia ni gasta cuota; se ignora
  durante una sugerencia o con una revisión abierta (`canDictate`). El lanzador (`rememberDictateAction`) entrega el
  resultado aunque la actividad se recree. Cuando el diálogo de Google muestra su propio error, devuelve `RESULT_CANCELED` y
  la app no avisa (visto en el emulador). Los tests del lanzador usan un `ActivityResultRegistry` de prueba
  (`AiTextLifecycleTest`).
  **Registro por recibo (017)**: en «Escribir con IA», «Recibo» abre un menú con «Tomar foto» (cámara del sistema,
  `TakePicture`; solo si alguna actividad atiende `ACTION_IMAGE_CAPTURE`, con `<queries>` y recalculado en `ON_START`) y
  «Elegir de la galería» (`PickVisualMedia(ImageOnly)`); la app **no declara `CAMERA`** (con él declarado, la cámara del
  sistema exigiría concederlo) ni permisos de almacenamiento (`ui/ai/ReceiptCapture.kt`). La cámara escribe en
  `cache/receipts/` mediante el `FileProvider` `<paquete>.receipts` (`data/ai/ReceiptFiles.kt`, `res/xml/receipt_file_paths.xml`);
  el URI se guarda en `AiTextUiState.pendingCaptureUri` **antes** de lanzar, porque el resultado solo dice si se tomó. Los
  archivos se borran al preparar la foto, al cancelar, en `onCleared` y al arrancar (`AppContainer`, corrutina de E/S).
  `AndroidReceiptImagePreparer` (`ReceiptImagePreparer` en `domain/ai`) decodifica con `ImageDecoder` (aplica la orientación
  EXIF), reduce el lado mayor a 2048 px y recodifica en JPEG 85, lo que quita los metadatos; si pasa de 9 MB repite con 1600 px y
  calidad 75; el original nunca se escribe. La foto preparada (`ReceiptImage`, solo bytes en memoria, `toString` sin
  contenido) queda en vista previa (`ReceiptDraft`) y nada se envía hasta «Sugerir desde el recibo»: `suggestFromReceipt` manda
  `multipart` (campo `file`, `receipt.jpg`, `image/jpeg`, 60 s) a `…/suggestions/receipt`, comparte cuota y operación única
  con el texto (`isSuggestingReceipt` solo decide dónde se ve el indicador) y un fallo de red o del servicio ofrece
  «Reintentar». El origen de una sugerencia es `AiSuggestion.input: SuggestionInput` (`Text(rawText)` o
  `Receipt(merchantName)`; `source` `RECEIPT` sin comercio es «Comercio desconocido») y la revisión muestra
  `ReviewReference` (`Text` o `Receipt(merchantName, image)`): con la foto aún en memoria, miniatura ampliable
  (`ui/common/ReceiptPhoto.kt`) y comercio; abierta desde la lista, solo el comercio. Las pendientes de recibo se ven como
  «Recibo · <comercio>». Descartar o cerrar la revisión vuelve con la foto en vista previa; salir con foto pide confirmar.
  El modelo de recibos del backend debe leer imágenes: uno solo de texto responde 500 (visto en T-12).
- **Asistente** (`domain/assistant`, `data/assistant`, `ui/assistant`, `ui/ai/Highlights*`; 018): dos piezas en la pestaña «IA».
  **Lo destacado del mes** se calcula **en la app**, sin IA ni cuota (D-02): `HighlightsCalculator` (puro, sin `Double`) reutiliza
  `DashboardCalculator` y `BudgetCalculator` para que las cifras coincidan con el dashboard y Presupuestos y da como mucho 5
  `Highlight` en orden fijo: presupuestos excedidos, cerca (80 %), totales del mes (con la comparación del chip del dashboard),
  variaciones por categoría (desde el 20 % y si la diferencia supera el 5 % del gasto anterior en el mismo tramo) y mayor gasto
  (toca y abre su detalle). `HighlightsViewModel` (clave `main-<generación>-highlights-<familia>-<activeFamilyInstance>-<moneda>`)
  combina movimientos del mes y del anterior, presupuestos y categorías, refresca al iniciar, en `ON_START` (vuelve a leer el día)
  y al recuperar la conexión, y funciona con la copia local. **El chat** «Preguntar al Asistente» es la ruta en memoria
  `AssistantRoute` (`MainViewModel.openAssistant()`, ligada a la familia activa, atrás descarta la conversación sin preguntar).
  `AssistantRepositoryImpl.ask` llama a `POST …/families/:id/assistant/questions` (45 s) con la pregunta, el día local y el
  historial de `AssistantHistory.recent` (pares pregunta-respuesta más recientes, 10 turnos y 4.000 caracteres como mucho); sin
  conexión devuelve `Offline` sin llamar. La respuesta (`AssistantAnswer`: texto y `AssistantFact` con monto, límite y porcentaje
  en `BigDecimal`) trae la cuota, que **es la misma que la de las sugerencias**: se aplica con
  `AiSuggestionsRepository.updateUsage(usage, mark)` y un 429 con `markUsageExhausted`, ambos con la `UsageMark` tomada antes de
  la llamada para que una respuesta de la sesión anterior no pise la cuota. Nada se guarda en disco: la conversación vive en
  `AssistantChatViewModel` (clave `…-assistant-<familia>-<apertura>`), que permite una pregunta a la vez (`compareAndSet`) y, si
  falla, devuelve la pregunta al campo y no la cuenta en el historial; red y servicio caído ofrecen «Reintentar». «Dictar» reutiliza
  `ui/ai/VoiceDictation.kt` con su propio texto de ayuda (`RecognizeSpeech(prompt)`). `FollowLatest` sigue la conversación
  contando cada mensaje dos veces más la espera (la respuesta sustituye a «Pensando…» sin cambiar el número de elementos) y lo
  guarda con `rememberSaveable` para no saltar al recrear. Cada burbuja se lee como «Tú: …»/«Asistente: …» con sus cifras y la
  última respuesta es región viva. Límites del backend en `docs/features/018-assistant/BACKEND_GAPS.md`.
- **Bandeja de propuestas** (`domain/proposals`, `data/proposals`, `ui/ai/Proposals*`, `ui/proposals`; 019): propuestas
  accionables en la pestaña «IA», bajo «Lo destacado», **calculadas en la app** sin IA, sin cuota y sin backend nuevo (P-01).
  `ProposalsCalculator` (puro, sin `Double`, solo movimientos en la moneda de la familia) mira el mes en curso y los 3
  anteriores y da, en este orden, `Proposal.MissingRecurring` (un gasto con el mismo concepto normalizado, `ConceptKey`, y la
  misma categoría en los 3 meses, montos dentro del 10 % del más reciente, que no está este mes pasados 3 días del día
  habitual), `Proposal.BudgetPlan` (el mes en curso sin presupuestos, o el siguiente en los últimos 7 días: un límite por
  categoría de gasto con gasto en 2 de los 3 meses, promedio redondeado hacia arriba a 2 cifras) y `Proposal.Recategorize` (un
  concepto con 4 o más movimientos y el 75 % o más en una categoría activa: los demás se proponen ahí, con su etiqueta habitual).
  Cada propuesta tiene una `key` (las del recurrente y los presupuestos llevan el mes, así que en otro mes vuelven a salir).
  **Descartar** guarda solo la huella SHA-256 de la clave (`DismissedProposals`) con el día, por persona y familia, en
  `proposal_dismissals` (DataStore excluido de las copias de seguridad); caducan a los 183 días, se borran al terminar la
  sesión y con `retainFamilies`. `ProposalsViewModel` (clave `main-<generación>-proposals-<familia>-<activeFamilyInstance>-<moneda>`)
  combina movimientos de los 4 meses (como mucho 3 descargas a la vez), presupuestos, categorías y descartes; refresca al
  iniciar, en `ON_START` y al recuperar la conexión, y funciona con la copia local. **Aplicar** siempre pasa por una revisión:
  el recurrente abre `MovementRoute.Create(…, recurring)` con `MovementPrefill.fromRecurring` (monto, concepto, categoría y
  medio de pago del último, fecha de hoy, sin marcas de IA; con `paymentMethodFromHistory = false` no se propone el
  predeterminado); los presupuestos y el ordenar son rutas en memoria `ProposalRoute.Budgets(plan)` y
  `ProposalRoute.Recategorize(proposal)` (`ManagementRoute.kt`), con `BudgetProposalViewModel` (casilla y monto por fila; crea
  en secuencia, un duplicado queda omitido y `Offline`, rol o moneda paran el resto, con «Reintentar» solo lo que falta) y
  `RecategorizeViewModel` (edita la categoría y la etiqueta con `editMovement`; un movimiento borrado queda «ya no existe» y un
  destino archivado para todo y vuelve a leer las categorías). Ambas terminan en «IA» con `MainNotice.ProposalBudgetsCreated`
  o `ProposalMovementsMoved`. Sus avisos usan el patrón de `MainScreen`: el texto se guarda aparte antes de confirmar el aviso,
  porque confirmarlo cancelaría el efecto que muestra el `Snackbar`. **Proyección** (RF-14): `HighlightsCalculator` añade
  `Highlight.BudgetProjected` para un presupuesto aún por debajo del 80 % cuando, desde el día 7, lo gastado × días del mes ÷ día
  de hoy supera el límite («A este ritmo, «X» superará su presupuesto alrededor del día N»).
- **Color de categoría** (`ui/categories/CategoryColors.kt`, `ui/theme/Color.kt`): el backend guarda una clave de
  paleta en `color` (1 a 40 caracteres, `null` para quitarla; BG-01 de la 008). La paleta tiene 16 claves con valores
  claro/oscuro. Una clave nula o desconocida usa un color de respaldo estable por posición entre las categorías del
  mismo tipo (las archivadas cuentan). `ColorUpdate` (`Unchanged`/`Remove`/`Set`) distingue no tocar, quitar y fijar en
  `updateCategory`. El color se guarda en `categories_cache` y se aplica a memoria y caché tras un cambio correcto.
- **Gestión de familias** (`domain/family`, `data/family`, `ui/family`; 009): `FamilyManagementRepositoryImpl` (crear,
  reordenar, ajustes y moneda, rol, quitar, salir, invitaciones enviadas) e `InvitationsRepositoryImpl` (recibidas, aceptar,
  rechazar; sin listar) devuelven `FamilyAccessResult` con un `FamilyAccessFailure` tipado; sin conexión devuelven `Offline` sin llamar al
  backend y no hay cola offline. Las invitaciones no se guardan en disco y ya no hay `received()`: la lista de recibidas vive en «Notificaciones» (012) y
  cada respuesta baja en 1 el contador de la campana. La fuente remota es `FamilyAccessRemoteDataSource` (errores `FAMILY.*`). **La cabecera es la fuente
  de verdad de las familias**: `HeaderRepository` ganó cambios locales (`addFamily`, `removeFamily`, `setFamilyOrder`,
  `updateFamily`, `setPendingInvitations`) y un refresco que llega con datos anteriores no los pisa (versión por recurso en
  `HeaderRepositoryImpl`). `Family` lleva `memberCount` (opcional, de `GET /me/families`). **Familias perdidas (RF-23)**: tras
  cada lista de familias vigente, la cabecera llama a `onFamiliesKnown` y `AppContainer` lo reenvía a `retainFamilies` de los
  repositorios de categorías, medios de pago, movimientos, miembros y presupuestos, que borran de memoria y disco lo de las familias que ya no
  están; cada uno recuerda el último conjunto vigente (`knownFamilyIds`) para que una descarga en curso de una perdida no se
  guarde (en vez de una época por familia, ver PLAN de la 009). Los correos de los miembros solo los ve un Propietario y viven
  en memoria del ViewModel (`refreshWithEmails`; `members_cache` nunca los guarda). Un fallo de red al crear una familia o
  invitar es incierto: antes de reintentar se comprueba si ya existe para no duplicarla. Las claves de los ViewModels de
  Movimientos y Dashboard incluyen `Family.currency`, así que cambiar la moneda los reinicia. Presentación:
  `FamilyCreateViewModel` (crear), `FamilyManagementViewModel` («Mi familia»: miembros, rol, quitar, salir, moneda,
  medio de pago predeterminado propio e invitaciones enviadas con su formulario `InviteMemberDialog`) (las invitaciones recibidas se ven y responden desde `NotificationsViewModel`, 012). Todos permiten una sola operación a la vez, con el indicador fijado antes de lanzar la corrutina, y sus claves
  llevan la sesión y la apertura de la ruta. Límites del backend vigentes (BG-01 a BG-09 en
  `docs/features/009-family-management/BACKEND_GAPS.md`): el backend ya permite salir a un Integrante (BG-01, 2026-11-24, ya en `main` del backend; verificado en ejecución en T-30),
  `FAMILY_ACCESS.INVITATION_ALREADY_PENDING` (BG-04, resuelta en el backend) se muestra como «ya invitado» y recarga la lista enviada, las invitaciones vencidas siguen `PENDING` (BG-05) y no se envía ningún correo (BG-08).
  **Medio de pago predeterminado (ampliación del 2026-12-08, RF-26 a RF-29)**: solo el propio, en la tarjeta con «Tú» y para
  cualquier rol, porque el backend solo ofrece `GET`/`PUT …/me/default-payment-method` (BG-11). `FamilyManagementViewModel` recibe
  `PaymentMethodsRepository` y guarda el predeterminado como una sección más (`DefaultPaymentMethodSection`): solo en memoria y
  solo con conexión (comprueba el observador, no `online`); en cada `refresh()` pide a la vez el predeterminado y el refresco de
  medios (nombres y opciones activas); al perder la conexión lo olvida. `onDefaultPaymentMethodSelected` guarda sin
  confirmación con `PaymentMethodsRepository.setDefaultPaymentMethod` (`PUT`, sin conexión `Offline` sin llamar, sin caché), con
  `opState` como el resto de operaciones; `NotFound`/`NotActive` (nuevo, `PAYMENT_METHOD_NOT_ACTIVE`) y `Network` vuelven a leer.
  `DefaultPaymentMethodField` es un `ExposedDropdownMenuBox` con la etiqueta fija encima (la flotante se montaba sobre el
  separador con fuente grande).
  **Cambiar el nombre y eliminar (022)**: solo el Propietario, desde «Mi familia». `renameFamily` y `deleteFamily` aplican el
  cambio a la cabecera y `deleteFamily` llama antes a `MovementsRepository.markCounterpartDeleted` (con una `ChangeMark`
  previa): las transferencias con esa familia quedan separadas y con `TransferLink.counterpartFamilyDeleted`, que se lee como
  «<nombre> (familia eliminada)». El nombre usa las reglas del alta (`FamilyNameFormState`, `FamilyNameDialog`).
  `FamilyDeletion` son los pasos de `DeleteFamilyDialog` (pantalla completa): contar lo que se pierde (`deletionImpact`;
  sin las cantidades no se continúa), `Risks` y `Confirm`, que exige escribir el nombre tal cual (sin los espacios del
  borde, pero con mayúsculas y tildes). Con una sola familia está deshabilitado (`DeleteState.OnlyFamily`). Un corte al
  eliminar es incierto: se refresca la cabecera, que dice si la familia sigue (`DeletionError.NotDeleted`), ya no está o no se
  sabe (`Unknown`, se comprueba otra vez al volver la conexión). `ConfirmationMismatch` (otra persona cambió el nombre) vuelve
  a los riesgos. `onDeletionStarted`/`onDeletionRejected` avisan a `MainViewModel`, que al desaparecer esa familia muestra
  `MainNotice.FamilyDeleted` en vez de `NoLongerMember`, aunque la gestión ya esté cerrada. Dejar de ser Propietario cierra los
  dos diálogos.
- **Perfil** (`domain/profile`, `data/profile`, `ui/profile`; 011): se abre tocando el avatar de la cabecera.
  `ProfileRepositoryImpl` (`load`, `updateDisplayName`, `changePassword`) devuelve `ProfileResult` con un `ProfileFailure`
  tipado; sin conexión devuelve `Offline` sin llamar al backend y no hay cola offline. El correo (`GET /me/profile`) solo vive
  en memoria del ViewModel: no se guarda en disco. **El nombre visible es el de la cabecera**: una carga o un cambio de nombre
  correctos llaman a `HeaderRepository.setDisplayName`, que lo guarda en `header_cache` y sube una versión para que un refresco
  de la cabecera ya en curso no lo pise. Cambiar la contraseña no cierra ninguna sesión (BG-01 de la 011); cerrar sesión usa
  `SessionManager.logout` (cierra todas las sesiones en el backend) tras una confirmación y necesita conexión.
  `ProfileViewModel` combina el nombre de la cabecera, el correo, el formulario abierto (`ProfileForm.EditName`, diálogo
  `EditNameDialog`, o `ProfileForm.ChangePassword`, `ChangePasswordDialog` a pantalla completa con `imePadding`), el descarte
  con confirmación, la confirmación de cierre y un aviso de una sola vez en `StateFlow<ProfileUiState>`; una sola operación a
  la vez, con el indicador fijado antes de lanzar la corrutina. Las reglas de los campos son las de `AuthValidation` (nombre
  de 1 a 60, contraseña nueva de 8 o más) y el error de contraseña actual incorrecta va a su campo. `ProfileContent` es
  stateless. Los campos de «Perfil» y del acceso solo avisan al salir del campo si la pantalla sigue activa
  (`ui/common/UserBlur.kt`): al recrearse la actividad el campo pierde el foco sin que la persona haya salido de él.
  Límites del backend en `docs/features/011-profile/BACKEND_GAPS.md` (BG-01 a BG-04).
- **Notificaciones** (`domain/notifications`, `data/notifications`, `ui/notifications`; 012): centro de notificaciones dentro de
  la app, sin push ni avisos del sistema; sustituye a la pantalla «Invitaciones». `NotificationsRepositoryImpl` (`list(offset)`,
  `markRead`, `markAllRead`) devuelve `NotificationsResult` con un `NotificationsFailure` tipado; sin conexión devuelve
  `Offline` sin llamar al backend y **no guarda nada en disco** (la lista siempre sale del backend). La fuente remota
  (`NotificationsRemoteDataSource`) lee `GET /me/notifications?limit=20&offset=` (`items,total,limit,offset`), `GET
  /me/notifications/unread-count` y `POST …/:id/read` y `/read-all` (204, idempotentes, sin cuerpo ni `Content-Type`); los
  tipos o estados desconocidos se omiten (`NotificationsPage.nextOffset` cuenta lo que devolvió el backend) y un tipo conocido
  mal formado es `InvalidData`. Dominio: `AppNotification` sellado con `InvitationReceivedNotification` (su id es el de la
  invitación; `InvitationState` `PENDING/ACCEPTED/DECLINED/REVOKED/EXPIRED`, solo `PENDING` permite responder) e
  `InvitationRespondedNotification` (solo para quien invitó). Errores `FAMILY_ACCESS.NOTIFICATION_NOT_FOUND` y
  `INVALID_NOTIFICATION_ID`; retención de 90 días y páginas de 20 (máx. 50) las fija el backend. **El contador de la campana**
  es `HeaderData.unreadNotifications` (clave de caché heredada `pending_invitations`; `HeaderRepository.setUnreadNotifications`,
  con versión por recurso para que un refresco antiguo no lo pise) y viene de `unread-count`; una invitación pendiente cuenta
  como no leída y verla no la marca. `NotificationsViewModel` (clave `main-<generación>-notifications-<instancia>`) carga
  la primera página, `loadMore`/`retryLoadMore` añaden sin repetir ids, recarga al iniciar, en `ON_START` y al recuperar la
  conexión (la primera emisión se ignora). Marcar leída es optimista (`markRead` solo sobre respuestas: baja el contador al
  instante, conserva lo visible si el backend falla y reintenta las lecturas sin confirmar antes de cada recarga;
  `markAllRead` no recarga la lista y refresca la cabecera para el contador exacto). Aceptar y rechazar reutilizan
  `InvitationsRepository` (confirmación de rechazo, aviso «Cambiar a esta familia», una sola operación a la vez con `busyId`
  fijado antes de lanzar la corrutina) y actualizan la fila sin recargar; ante `InvitationNotFound/Expired/NotPending/NotForUser`
  informan y recargan. `NotificationsContent` es stateless; tocar una respuesta no leída solo la marca leída (no navega); el
  estado leída/no leída se muestra con el texto «Sin leer» y un punto, no solo con color. `NotificationsRoute` es una ruta en
  memoria de `MainViewModel` (`openNotifications()`), sin familia, que abren la campana y «Ver notificaciones» sin familias.
  Backend probado en ejecución el 2026-12-01; límites y pendientes en `docs/features/012-notifications/`.
- **Presupuestos** (`domain/budgets`, `data/budgets`, `ui/budgets`; 013): cada mes tiene sus propios presupuestos (familia,
  categoría de gasto, mes y límite); no hay monto genérico ni se repiten solos. **El backend solo aporta los límites**: lo
  gastado se calcula en la app con `MovementsRepository`, así que coincide con «Movimientos» y se actualiza al instante.
  `BudgetCalculator` (puro) da una fila por presupuesto en el orden de las categorías (`BudgetStatus`: excedido si lo gastado
  supera el límite, cerca desde el 80 %, incluido gastar el límite exacto), el bloque «Sin presupuesto» y un resumen sin estado;
  montos en más de una moneda no se suman (estado de error). `BudgetMonths` (la regla solo la impone la app): editables el mes
  en curso y los 12 siguientes, los pasados son de solo consulta; se comprueba al mostrar y **otra vez al guardar, quitar y
  copiar**. `BudgetsRepositoryImpl` (`budgets(familia, mes)`, `refresh`, `createBudget`, `changeLimit`, `deleteBudget`,
  `copyPreviousMonth`) devuelve `BudgetResult` con un `BudgetFailure` tipado; sin conexión devuelve `Offline` sin llamar y no
  hay cola offline; un cambio correcto se aplica a memoria y caché solo si ese mes está cargado, y se descarta una descarga
  pedida antes del cambio. Rutas `…/families/:id/budgets` (listar siempre con `period=YYYY-MM`, `POST`, `PATCH`, `DELETE` y
  `POST …/copy-previous`). La caché es `budgets_cache` (clave `budgets_<familia>_<yyyy-MM>`, `schemaVersion = 1`, excluida de
  las copias de seguridad, `CachePolicy`). `BudgetsViewModel` (clave
  `main-<generación>-budgets-<familia>-<activeFamilyInstance>-<moneda>`) guarda el mes mostrado (independiente de Movimientos y
  del dashboard), el diálogo de alta o cambio (`BudgetFormState`, con confirmación de descarte y de quitar) y la copia: una sola
  operación a la vez; `Duplicate` y `NotFound` cierran el diálogo, avisan y vuelven a descargar; un rechazo por moneda o rol
  vuelve a consultar la cabecera (al copiar, otra moneda solo avisa). El monto admite un solo número (sin las sumas de
  movimientos). Cualquier miembro puede gestionar. La copia se ofrece solo en un mes editable y vacío con el anterior no vacío
  y avisa de las categorías archivadas omitidas. `BudgetsContent` es stateless y ocupa el hueco `budgetsContent` de
  `MainScreen`; `MonthSelector` (`ui/common`) lo comparte con el dashboard. Límites en
  `docs/features/013-budgets/BACKEND_GAPS.md`.
- **Cambiar de mes deslizando** (`ui/common/MonthSwipe.kt`; 020): Inicio, Movimientos, Presupuestos y Reportes cambian de
  mes deslizando hacia un lado sobre el contenido (izquierda = siguiente, invertido en RTL), con los límites de las flechas.
  Solo es presentación: los ViewModels no cambian. Cada contenido crea `rememberMonthNavigation(canGoNext, onPrevious, onNext)`
  y pasa a sus flechas y a «Mes actual» `navigation::previous`, `navigation::next` o `navigation.change(sentido, callback)`
  (en Presupuestos, «Mes actual» retrocede desde un mes futuro); `Modifier.monthSwipe` va en el contenedor y
  `Modifier.monthTransition` (o `monthItem`/`monthItems` en una `LazyColumn`) en lo que va bajo el selector. La decisión del gesto es
  pura (`monthSwipeDirection`: 64 dp, o 24 dp a 1.000 dp/s o más). Cada cambio, también con las flechas, anima la salida (100 ms),
  llama al callback y anima la entrada (200 ms), así que **el callback llega tras la salida**: los tests de UI que tocan las flechas
  esperan con `waitForIdle()`. Un cambio durante otro ejecuta antes el pendiente y uno cancelado (recrear, cambiar de pestaña) se
  ejecuta igual (la transición arranca `UNDISPATCHED` para que su `finally` corra aunque la pantalla se vaya antes del primer
  despacho); con la escala de animación del sistema a 0 se aplica sin salida, para no dejar fotogramas en blanco. Lo que ya se
  desplaza hacia los lados (filtros de Movimientos, gráfico de Reportes) toma el arrastre antes; diálogos y hojas son ventanas
  aparte; la lista de un monto de Reportes no lleva gesto.
- **Presentación**: `MainViewModel` combina el flujo del repositorio con estado local
  (familia activa solo en memoria, selector abierto, refresco en curso) en un
  `StateFlow<MainUiState>`; `FamiliesState` es un sealed interface
  (Loading/NoData/Content/Error). Se refresca al iniciar, en `ON_START` y al recuperar
  conectividad. La pestaña inferior seleccionada también vive en `MainViewModel` (`MainUiState.selectedTab`,
  solo en memoria: sobrevive a recrear la pantalla y tras terminar el proceso se vuelve a Inicio). Las etiquetas de la barra inferior
  (`MainBottomBar`) crecen con la fuente del sistema solo hasta donde caben las cinco completas, todas del mismo tamaño
  (decisión del 2026-12-03). `MainScreen` tiene una sobrecarga con estado (ViewModel) y otra stateless.
  `AuthViewModel` (`ui/auth`) gestiona login y registro con las reglas de `AuthValidation` y los
  mensajes de `AuthTexts`; `AuthContent` es la parte stateless.
- **Navegación**: aún no hay librería. `AppRoot`/`RootViewModel` eligen la pantalla según
  `SessionState`: nada en `Loading`, `AuthScreen` en `SignedOut` y `MainScreen` en `SignedIn`; la
  generación de la sesión reinicia el estado de los ViewModels al cambiar de usuario. Las pestañas
  inferiores son el enum `MainDestination` (su orden es el de la barra); la pestaña Movimientos muestra
  `MovementsScreen` mediante el hueco `movementsContent` de `MainScreen` (nulo en los tests de UI, que usan
  `TabPlaceholder`) y la pestaña Presupuestos, `BudgetsScreen` mediante `budgetsContent`
  y la pestaña Reportes, `ReportsScreen` mediante `reportsContent`; la quinta pestaña (`MainDestination.Assistant`, rotulada
  «IA») muestra `AiTabScreen` (lo destacado del mes, propuestas, cuota, acceso al Asistente y pendientes) mediante `assistantContent`. La gestión de categorías
  (`CategoriesRoute`: listado, alta o edición) y la de medios de pago (`PaymentMethodsRoute`) son
  rutas **en memoria** de `MainViewModel` (`managementRoute`, ligada a la familia con la que se
  abrió), no pestañas ni una librería de navegación: se abren desde «Gestionar» en Inicio, ocultan
  la cabecera y la barra inferior, impiden cambiar de familia mientras están abiertas, se cierran
  si esa familia desaparece de la cabecera y se pierden si el proceso muere (se vuelve a Inicio).
  Las pantallas de un movimiento son también rutas en memoria (`MovementRoute.Create`, `Detail(id)`,
  `Edit(id)` y `EditTransfer(id, transferId)`, que se abre y vuelve como `Edit`): el "+" de Inicio y de Movimientos abre `Create` y tocar una fila abre `Detail`; `Create(categoryId, type)` también se abre desde una categoría del dashboard
  (alta con categoría y tipo ya elegidos, solo si está activa); `Edit` solo se abre
  desde su `Detail` y atrás desde ella vuelve al detalle, mientras que `Create` y `Detail` vuelven a la pestaña de
  origen. Una edición que mueve el movimiento a otro mes cierra todo de una vez (`closeManagement()`), porque el
  detalle ya no lo encontraría. `MovementRoute.AiText(suggestionId)` es «Escribir con IA» (015): la abren el «+» de
  la pestaña «IA» (vacía, `openAiText()`) y tocar una pendiente de su lista (`openAiText(id)`, ya en la revisión); el «+» de Inicio
  y Movimientos sigue abriendo el alta manual. `MainViewModel.onAiTextExit` vuelve a la pestaña con `MainNotice.AiMovementSaved`,
  `AiSuggestionDiscarded` o `AiSuggestionGone`, y «Registrar a mano» cambia la ruta por `Create`. `MainViewModel.onInsufficientRole()` vuelve a consultar la cabecera cuando el
  backend rechaza una acción por rol: si el usuario ya no es miembro, la familia desaparece y la ruta se cierra sola.
  Las gestiones de familias son rutas en memoria del mismo estilo (`FamilyRoute.Manage`, `FamilyRoute.Create` y
  `NotificationsRoute`): «Mi familia» está ligada a la familia activa con la que se abrió, mientras que crear familia y
  notificaciones no dependen de ninguna y se abren también sin familias (`NoFamiliesContent`). El selector de familias se abre
  siempre (también con una sola), permite reordenar arrastrando (`ui/common/DragReorder.kt`) y abre «Mi familia» y
  «Crear familia»; la campana abre «Notificaciones» desde cualquier pestaña. Tras crear una familia se activa y se abre su gestión
  (`MainViewModel.onFamilyCreated`); tras aceptar una invitación la activa no cambia salvo con «Cambiar a esta familia»
  (`switchToFamily`, que lleva a Inicio). Si la familia activa desaparece, `MainUiState.notice` (`MainNotice.NoLongerMember`)
  avisa con un aviso de una sola vez, también sin ninguna gestión abierta (desde la 022); con una pantalla ajena a la familia
  («Perfil», «Notificaciones», «Crear familia») el aviso espera a volver a las pestañas. «Perfil» es otra ruta en memoria (`ProfileRoute`), no ligada a ninguna familia: el
  avatar de la cabecera (botón «Abrir perfil») la abre desde cualquier pestaña, también sin familias, solo si no hay otra
  ruta abierta, y atrás vuelve a la pestaña de origen.
- **Tests**: unitarios JVM con `kotlinx-coroutines-test` y `ktor-client-mock`; los de UI
  (`androidTest`) usan `TestMainHost`, que reproduce lo mínimo del ViewModel sobre la
  sobrecarga stateless de `MainScreen`, sin red ni caché; los de acceso (`AuthScreenTest`,
  `AppRootTest`) usan `AuthContent` y `AppRootContent` con repositorios falsos; los de «Perfil» (`ProfileFormsTest`) usan el
  `ProfileViewModel` real con repositorios falsos. Para comprobar algo que solo pasa al destruirse la actividad (no basta
  `StateRestorationTester`), usar `createAndroidComposeRule<ComponentActivity>()` y `activityRule.scenario.recreate()`. Los repositorios falsos de los tests de movimientos (movimientos, categorías, medios de pago y
  miembros) están compartidos en `app/src/test/…/ui/movements/Fakes.kt`. Los tests de UI cuyos campos toman el foco cierran el teclado en un `@After` (`closeSoftKeyboard()`): si no, el siguiente test de la suite lo encuentra abierto y `pressBack` no llega a su diálogo.

## Documentación y especificaciones

- Leer las instrucciones incluidas en cada plantilla y preservar su estructura
  y comentarios al crear documentos derivados.
- Usar `docs/SPEC_TEMPLATE.md` para especificaciones funcionales y
  `docs/PLAN_TEMPLATE.md` para planes de trabajo.
- Mantener los documentos de cada funcionalidad juntos en
  `docs/features/<feature-name>/`: `SPEC.md`, `PLAN.md` y `TASKS.md`.
- Seguir esta secuencia: completar la especificación, esperar la aprobación
  explícita del usuario, crear el plan, esperar su aprobación, derivar las
  tareas y recién entonces implementar. El agente no cambia por sí solo el
  estado de aprobación.
- `TASKS.md` debe contener tareas pequeñas, ordenadas y verificables, con
  identificador, objetivo, alcance, dependencias, criterios de aceptación que
  resuelve y método de validación. Actualizar su estado durante el trabajo y
  registrar allí la evidencia de validación.
- Mantener requisitos, decisiones, criterios de aceptación y estado del trabajo
  consistentes con la implementación.
- Actualizar la documentación directamente relacionada cuando cambie el
  comportamiento o una decisión técnica.

## Referencias

- `docs/ROADMAP.md` — orden de implementación y estado de cada funcionalidad; actualizarlo
  cuando una funcionalidad cambie de estado.
- `docs/features/<NNN-nombre>/` — SPEC/PLAN/TASKS por funcionalidad. Los requisitos se citan en
  el código como `RF-xx`.
- `docs/backend/api-contract.md` y `docs/backend/openapi.yaml` — contrato con el backend
  (`familyFinAI-backend`). Dinero como entero en la unidad menor (`Money {amount, currency}`),
  nunca `Double`; los errores llegan con un `code` de dominio.
- `docs/DESIGN.md` — sistema visual (colores, tipografía, componentes).
- La app nunca contiene secretos de BD ni API keys de IA; lo que propone la IA nunca se guarda
  sin confirmación del usuario.

## Validación

Ejecutar desde la raíz el conjunto más pequeño de comprobaciones que cubra el
cambio:

```bash
./gradlew :app:assembleDebug
./gradlew :app:testDebugUnitTest
./gradlew :app:lintDebug
```

Para una prueba local concreta, usar:

```bash
./gradlew :app:testDebugUnitTest --tests "com.rocioplata.familyfinaiapp.ui.main.MainViewModelTest"
```

Para cambios que requieran pruebas instrumentadas, ejecutar
`./gradlew :app:connectedDebugAndroidTest` con un dispositivo o emulador
disponible.

No hay configuración separada de ktlint o detekt en el repositorio base; no
introducir una herramienta de calidad como cambio no relacionado. Para cambios
solo documentales, verificar el contenido y sus referencias sin exigir una
compilación Android.

Si cambia la configuración de variantes, inspeccionar las tareas Gradle
disponibles y usar la variante correspondiente.

## Informe de finalización

Resumir el comportamiento implementado, los documentos de funcionalidad
afectados y los resultados de validación. Vincular los criterios de aceptación
con la evidencia registrada en `TASKS.md` e identificar claramente cualquier
parte incompleta o no verificada.
Informar claramente qué comprobaciones se ejecutaron, cuáles fallaron y cuáles
no pudieron ejecutarse por limitaciones del entorno.

## Cambios y control de versiones

- Este archivo es la única fuente de instrucciones del proyecto. `CLAUDE.md` solo enlaza a él y
  no debe contener información propia: cualquier regla, comando, decisión o contexto nuevo se
  añade aquí, nunca en `CLAUDE.md`.
- Revisar el estado del repositorio antes de editar y preservar cambios ajenos.
- Mantener los cambios enfocados; no hacer refactors o actualizaciones
  no relacionados.
- No modificar ni eliminar archivos generados o cambios existentes sin
  autorización explícita.
- Usar formato Kotlin/Gradle consistente con los archivos existentes y evitar
  comentarios que solo repitan el código.
