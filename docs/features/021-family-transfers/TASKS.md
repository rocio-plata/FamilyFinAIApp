# TASKS: Transferencias entre familias

**SPEC:** `docs/features/021-family-transfers/SPEC.md` (Aprobada)
**PLAN:** `docs/features/021-family-transfers/PLAN.md` (Aprobado)
**Contrato con el backend:** `docs/features/021-family-transfers/BACKEND_GAPS.md`

<!-- Tareas pequeñas, en orden de dependencia. Marcar [x] solo tras ejecutar la
validación y registrar en "Evidencia" el resultado real. Si una tarea queda
bloqueada, anotar el motivo en "Evidencia". -->

En las tareas de la app, las rutas son relativas a `app/src/main/java/com/rocioplata/familyfinaiapp/` salvo
indicación; los tests JVM van en `app/src/test/…` y los instrumentados en `app/src/androidTest/…`. En las del backend,
son relativas al repositorio `familyFinAI-backend`, y las del contexto financiero, a `src/contexts/financial-tracking/`.

**Dependencias externas:** PostgreSQL local para los tests de integración y e2e del backend; proveedor de IA configurado
para T-24 y T-28; cuentas `DEV_TEST*` y `DEV_TEST2*` de `local.properties`; un teléfono para el dictado con voz y
TalkBack, que prueba la persona. El backend de cada entrega se despliega antes de publicar la app que lo usa.

**Estado (2026-12-27):** entrega A terminada y fusionada en los dos repositorios (T-01 a T-20), a falta de probar TalkBack
con voz. Entrega B terminada (T-21 a T-28), con los pull requests abiertos, a falta del dictado con voz real. Entrega C
terminada (T-29 a T-31), solo app, en la rama `feature/021-frequent-transfers`, que parte de la de la entrega B.

**Autorización:** este documento no autoriza a implementar. Cada sección empieza cuando la persona lo pide. Al cerrar
cada sección se hace un commit en la rama del repositorio que corresponda, sin push.

## Entrega A · Backend: crear y leer

Repositorio `familyFinAI-backend`, rama `feat/family-transfers` desde `main`. TDD.

- [x] **T-01 · Validación común de categoría, etiqueta y medio**
  - **Cubre:** BG-09 · RF-03 · CA-03 · **Depende de:** —
  - **Alcance:** extraer de `CreateFinancialItemUseCase` y `ReclassifyFinancialItemUseCase` la comprobación de categoría, etiqueta y medio; la categoría debe ser de la familia (si no, `CATEGORY_NOT_FOUND`). Sin más cambios de comportamiento.
  - **Validación:** primero, tests que fallan con una categoría de otra familia al crear y al reclasificar; después, `npm test` completo.
  - **Evidencia:** 2026-12-26. `CategoryAssignmentService` y `PaymentMethodAssignmentService` (`domain/services/`), usados al crear, reclasificar y (medio) editar. Los dos tests nuevos fallaban antes del cambio: el fallo de BG-09 era real al crear y al reclasificar. `npm test`: 1227 tests, 0 fallos, sin modificar los existentes.

- [x] **T-02 · Modelo y persistencia de la transferencia**
  - **Cubre:** BG-01 · RF-05 · CA-07 · **Depende de:** T-01
  - **Alcance:** entidad `Transfer`; tabla `transfers`; `financial_items.transfer_id` con índice único `(transfer_id, type)`; migración; repositorio de transferencias; `FinancialItemRepository.save`/`delete` con transacción opcional; dobles en memoria.
  - **Validación:** tests de dominio; integración: guardar las dos partes, y un fallo en la segunda que no deja ninguna fila; `npm run db:migrate` sobre una base con datos.
  - **Evidencia:** 2026-12-26. Entidad `Transfer`, `TransferId`, `TransferDirection`, repositorios Drizzle y en memoria, `transferId` en `FinancialItem` y migración `0018_family_transfers.sql`, que solo añade. `add` no sobrescribe un id existente. `transfer.test.ts`: 6 tests. Integración `transfer.repository.test.ts`: 5 tests, con un fallo en la segunda parte que no deja ninguna fila y dos altas simultáneas que dejan una. Migración aplicada a una copia de la base local (112 movimientos conservados, ninguno con transferencia); **la base local original sigue sin migrar**.

- [x] **T-03 · Crear la transferencia**
  - **Cubre:** BG-01 · RF-02, RF-03, RF-05 · CA-02, CA-03, CA-06, CA-07, CA-08, CA-19 · **Depende de:** T-02
  - **Alcance:** `CreateTransferUseCase` (pertenencia a las dos familias, misma moneda, familias distintas, los dos lados válidos, idempotencia por id) y `POST …/transfers` con `details.side` en los errores.
  - **Validación:** unitarios por cada validación y lado; mismo id con igual y distinto contenido y de otra persona; eventos publicados tras la transacción; test de ruta con `403`, `409` y entradas inválidas.
  - **Evidencia:** 2026-12-26. `CreateTransferUseCase`, `GetFamilySummariesQuery` (varias familias en una consulta) y `POST …/transfers` (`transfer.routes.ts`). La repetición se comprueba antes que el resto, así que un reintento funciona aunque la categoría se haya archivado. Añadidos al contrato: `TRANSFER_CATEGORY_TYPE_MISMATCH`, `TRANSFER_BETWEEN_SAME_FAMILY` y `details.side` también en `SHARED.CURRENCY_MISMATCH`. `create-transfer.usecase.test.ts`: 15 tests; `transfers.route.test.ts`: 6 del alta.

- [x] **T-04 · Identificar y leer transferencias**
  - **Cubre:** BG-02, BG-03 · RF-06, RF-11, RF-12 · CA-09, CA-15, CA-16, CA-21 · **Depende de:** T-03
  - **Alcance:** campo `transfer` en `GET …/items`, resuelto por lotes; `GET …/transfers/:transferId`.
  - **Validación:** tests de ruta con miembro de ambas, de una sola y sin miembros comunes: el id de la otra familia no aparece en la respuesta para quien no está en ella; nombre actual tras cambiar la familia; número de consultas constante con muchos movimientos.
  - **Evidencia:** 2026-12-26. `GetTransferLinksQuery` (una consulta de transferencias y una de familias, con 1 u 11 movimientos), `GetTransferQuery`, `transfer` en `GET …/items` y `GET …/transfers/:transferId`. Una transferencia ya separada responde `TRANSFER_NOT_MANAGEABLE` al leer las dos partes. `get-transfer-links.query.test.ts`: 7 tests; `transfers.route.test.ts`: 5 de lectura, uno comprueba que la respuesta a quien está en una sola familia no contiene ids de la otra. Cierre de la sección: `npm test` 1267, `test:integration` 35 y `test:e2e` 10 tests, 0 fallos y 0 omitidos; `build` y `lint` sin errores. Recorrido HTTP temporal con PostgreSQL: tres envíos simultáneos con el mismo id, una sola transferencia; el e2e permanente es T-07.

## Entrega A · Backend: editar, eliminar y proteger

Misma rama. Al cerrar: los cinco comandos obligatorios del backend.

- [x] **T-05 · Editar y eliminar las dos partes**
  - **Cubre:** BG-04 · RF-09, RF-10 · CA-12, CA-13, CA-14, CA-15 · **Depende de:** T-04
  - **Alcance:** `UpdateTransferUseCase` y `DeleteTransferUseCase` en una transacción, y sus rutas `PATCH` y `DELETE`.
  - **Validación:** unitarios: datos comunes en las dos partes, un solo lado, archivados conservados, sin permiso; integración con fallo intermedio que no cambia nada; tests de ruta.
  - **Evidencia:** 2026-12-26. `UpdateTransferUseCase`, `DeleteTransferUseCase` y rutas `PATCH` y `DELETE`. La transferencia se bloquea dentro de la transacción (`findByIdForUpdate`): una edición que coincide con una eliminación espera y responde `TRANSFER_NOT_FOUND`. La validación de cada lado (`TransferPartValidator`) es la misma que al crear. `update-transfer.usecase.test.ts`: 8 tests; `delete-transfer.usecase.test.ts`: 2; `transfers.route.test.ts`: 5 más (uno, de T-06); integración: 3 más (edición cortada a medias, edición que espera a una eliminación y separación guardada).

- [x] **T-06 · Proteger las rutas de movimientos y separar**
  - **Cubre:** BG-05 · RF-11, RF-12 · CA-15, CA-16 · **Depende de:** T-05
  - **Alcance:** `409 ITEM_BELONGS_TO_TRANSFER` en editar, reclasificar y eliminar una parte vinculada; sin miembros comunes funcionan como hoy y fijan `separated_at`.
  - **Validación:** unitarios de las tres operaciones en los dos casos; volver a tener un miembro común tras un cambio no une de nuevo las partes.
  - **Evidencia:** 2026-12-26. `TransferPartWriter`, dependencia obligatoria de los tres casos de uso, y `ItemBelongsToTransferError` (409). La separación y el cambio se guardan en la misma transacción. `change-transfer-part.test.ts`: 8 tests (las tres operaciones, unida y sin nadie en común; volver a tener a alguien en común une de nuevo las partes solo si no hubo cambios).

- [x] **T-07 · Recorrido e2e y documentación del backend**
  - **Cubre:** BG-01 a BG-05, BG-09 · CA-06, CA-08, CA-14, CA-16, CA-21 · **Depende de:** T-06
  - **Alcance:** `tests/e2e/transfer-flow.test.ts` (crear, listar en las dos, editar, eliminar, salir de una familia); contrato, `openapi.yaml`, casos de uso y pendientes.
  - **Validación:** `npm test`, `npm run test:integration`, `npm run test:e2e`, `npm run build` y `npm run lint`.
  - **Evidencia:** 2026-12-26. `transfer-flow.test.ts` con PostgreSQL: tres altas simultáneas con el mismo id dejan una transferencia; edición, `409` en las rutas de movimientos, eliminación, salida de la familia, separación y regreso, comprobando también los acumulados de Reporting. Contrato §3.4.4 y códigos de error, `openapi.yaml` (sin referencias rotas), casos de uso 35 a 38 y pendientes. `npm test` 1290, `test:integration` 38 y `test:e2e` 11 tests, 0 fallos y 0 omitidos; `build` y `lint` sin errores. Las pruebas con base de datos se hicieron en una copia, ya eliminada.

## Entrega A · App: datos

Rama `feature/021-family-transfers` de la app.

- [x] **T-08 · Contrato y movimientos con transferencia**
  - **Cubre:** RF-06, RF-11 · CA-09, CA-18 · **Depende de:** T-07
  - **Alcance:** sincronizar `docs/backend/`; `TransferLink` en `Movement`; lectura en `MovementJson.kt`; campo opcional en `MovementsLocalDataSource` sin subir `schemaVersion`; códigos nuevos antes que el `403` genérico.
  - **Validación:** `MovementsRemoteDataSourceTest` y `MovementsLocalDataSourceTest`: con y sin `transfer`, y una copia antigua legible; `403` normal sin cambios.
  - **Evidencia:** 2026-12-26. Contrato y `openapi.yaml` idénticos a los del backend. `TransferLink` y `TransferDirection` en `domain/movements/`; campo opcional en la caché, con `schemaVersion` 1. `ITEM_BELONGS_TO_TRANSFER` es `MovementFailure.BelongsToTransfer`, con su texto. Tests nuevos: 4 en `MovementsRemoteDataSourceTest` y 2 en `MovementsLocalDataSourceTest` (uno, con una copia escrita con el formato anterior); el test de `403` pasa sin modificarlo.

- [x] **T-09 · Aplicar cambios externos a los meses cargados**
  - **Cubre:** RF-05, RF-09, RF-10 · CA-06, CA-12, CA-14, CA-30 · **Depende de:** T-08
  - **Alcance:** en `MovementsRepository`, `recordCreated` con opción de no recordar el medio, `applyExternal` y `removeExternal`.
  - **Validación:** `MovementsRepositoryImplTest`: mes cargado y no cargado, cambio de mes, último medio intacto y fin de sesión durante la operación.
  - **Evidencia:** 2026-12-26. `applyExternal` aplica las dos partes a la vez, sin tocar el último medio, y sirve para el alta y la edición, así que `recordCreated` no necesitó la opción prevista. La eliminación es `removeTransfer`, por id de transferencia. Las dos reciben una `ChangeMark` tomada antes de la llamada, que descarta la respuesta si la sesión terminó. 4 tests nuevos en `MovementsRepositoryImplTest`: mes cargado y no cargado, cambio de mes, último medio intacto y otra sesión iniciada mientras tanto.

- [x] **T-10 · Repositorio de transferencias**
  - **Cubre:** RF-05, RF-09, RF-10 · CA-06, CA-08, CA-12, CA-14, CA-18, CA-19 · **Depende de:** T-09
  - **Alcance:** `domain/transfers/` y `data/transfers/`: crear, leer, editar y eliminar con `TransferFailure` tipado (incluido el lado); aplicar las dos partes a sus familias; `AppContainer`.
  - **Validación:** `TransfersRemoteDataSourceTest` y `TransfersRepositoryImplTest`: cuerpos exactos, cada código de error, sin conexión no llama, `CancellationException` se relanza y `toString()` sin datos.
  - **Evidencia:** 2026-12-26. `TransfersRepositoryImpl` y `TransfersRemoteDataSource`. `TransferFailure` distingue `AlreadyExists`, `CounterpartNotAccessible`, `NotManageable`, `NotFound`, `Side` (con la familia) y `Movement` (los demás, como en la 007). `TransfersRemoteDataSourceTest`: 12 tests; `TransfersRepositoryImplTest`: 8, con el repositorio de movimientos real. Probado con respuestas simuladas; con el backend en marcha se comprobará desde la pantalla (T-15).

- [x] **T-11 · Medio de pago propuesto**
  - **Cubre:** RF-03 · CA-30 · **Depende de:** —
  - **Alcance:** `TransferPaymentMethod.propose`: «Transferencia» activo, si no el último usado activo, si no ninguno.
  - **Validación:** `TransferPaymentMethodTest`: activo, mayúsculas, renombrado, archivado y sin último usado.
  - **Evidencia:** 2026-12-26. `TransferPaymentMethodTest`: 4 tests. Cierre de la sección: `testDebugUnitTest` 2302 tests, 0 fallos y 0 omitidos; `assembleDebug`, `lintDebug` (0 errores) y compilación de los tests instrumentados, correctos. Los instrumentados no se han ejecutado: esta sección no cambia pantallas.

## Entrega A · App: formulario

- [x] **T-12 · Extraer las secciones del formulario**
  - **Cubre:** RF-03 · CA-03 · **Depende de:** —
  - **Alcance:** mover a `MovementFormSections.kt` monto, concepto, categoría, medio, fecha y notas, recibiendo valores. **Sin cambios de comportamiento.**
  - **Validación:** los tests JVM e instrumentados del formulario pasan **sin modificarlos**.
  - **Evidencia:** 2026-12-26. Secciones en `MovementFormSections.kt`, con un prefijo de etiqueta de test para poder tener una por familia. Sin modificar ningún test: 230 JVM de `ui.movements` y 51 instrumentados de `MovementFormContentTest`, 0 fallos.

- [x] **T-13 · Estado del formulario de transferencia**
  - **Cubre:** RF-02 a RF-05 · CA-02, CA-03, CA-04, CA-06, CA-08, CA-19, CA-30 · **Depende de:** T-10, T-11
  - **Alcance:** `TransferFormUiState` y `TransferFormViewModel` para el alta: opciones por lado, otra familia, invertir, validación, guardado único, id estable, descarte y fallos por lado.
  - **Validación:** `TransferFormViewModelTest`: cada criterio; cambiar de familia durante una carga; doble pulsación; reintento con el mismo id; `TRANSFER_ALREADY_EXISTS` avisa, refresca y cierra (DT-02).
  - **Evidencia:** 2026-12-26. `TransferFormViewModelTest`: 26 tests, 0 fallos, con datos distintos por familia. Con `TRANSFER_ALREADY_EXISTS` se refrescan, en las dos familias, los meses de todos los intentos, porque lo registrado puede tener la fecha de uno anterior.

- [x] **T-14 · Pantalla del formulario de transferencia**
  - **Cubre:** RF-02 a RF-04 · CA-02, CA-04, CA-05, CA-20 · **Depende de:** T-12, T-13
  - **Alcance:** `TransferFormContent` y `TransferTexts`: los dos bloques con el nombre de su familia, selector con motivos, «Invertir», aviso de privacidad y carga o error por bloque.
  - **Validación:** instrumentado `TransferFormContentTest`: contenido, avisos por lado, semántica de los bloques y fuente al 200 %.
  - **Evidencia:** 2026-12-26. `TransferFormContentTest`: 12 instrumentados, 0 fallos, incluida la fuente al 200 % con nombres largos. En el emulador se vio que una caja con margen partía «Restaurantes»: los bloques ocupan todo el ancho y se separan con una línea. TalkBack no se ha probado a mano, solo la semántica (encabezados con la familia, motivo leído con la familia deshabilitada); queda para la validación final.

- [x] **T-15 · Pasar de «Nuevo movimiento» a «Transferencia»**
  - **Cubre:** RF-01, RF-05 · CA-01, CA-06, CA-17 · **Depende de:** T-14
  - **Alcance:** opción en el selector, `MovementDraft` en los dos sentidos, familias desde `MainScreen`, aviso «Transferencia registrada en…» y clave del ViewModel.
  - **Validación:** `MovementFormViewModelTest` (qué se conserva en cada cambio de tipo y cuándo se ofrece), `MainViewModelTest` e instrumentado `TransferFormLifecycleTest` con `scenario.recreate()`.
  - **Evidencia:** 2026-12-26. `MovementFormTransferTest` (7 tests, en archivo propio en lugar de `MovementFormViewModelTest`), 3 en `MainViewModelTest`, 1 en `MovementFormContentTest` y `TransferFormLifecycleTest` (3 instrumentados: recrear, segundo plano y recrear durante el guardado). Con «Transferencia», el selector usa chips, porque tres segmentos cortarían la palabra. Recorrido en el emulador con el backend local: alta real de $12.345, comprobada por API (gasto en una familia e ingreso en la otra, con el mismo monto y fecha), aviso con las dos familias y total de Inicio al instante; avisos por familia al faltar las categorías; invertir; «Ingreso» y vuelta; sin conexión, aviso y datos conservados. La transferencia de prueba se eliminó. Cierre de la sección: 2338 tests JVM y 67 instrumentados del formulario, 0 fallos; `lintDebug` sin errores. La suite instrumentada completa queda para el cierre de la entrega.

## Entrega A · App: consulta y corrección

- [x] **T-16 · Filas y detalle**
  - **Cubre:** RF-06, RF-10 a RF-12 · CA-09, CA-14, CA-15, CA-16, CA-21 · **Depende de:** T-08, T-10
  - **Alcance:** texto de transferencia en `MovementRows` (también en Reportes); en el detalle, tarjeta, motivo si no se puede gestionar y eliminación nombrando las dos familias.
  - **Validación:** `MovementDetailViewModelTest`, y los instrumentados `MovementsContentTest` y `MovementDetailContentTest`: vinculada, no gestionable, separada y «Ex-miembro».
  - **Evidencia:** 2026-12-26. `transferLinkText` da el mismo texto en filas (también en Reportes) y detalle. `MovementDetailViewModelTest` (6 casos nuevos) y los instrumentados `MovementsContentTest` (1) y `MovementDetailContentTest` (5): vinculada, no gestionable, separada, «Ex-miembro» y pérdida del permiso con la confirmación abierta. 0 fallos.

- [x] **T-17 · Editar una transferencia**
  - **Cubre:** RF-09 · CA-12, CA-13, CA-18 · **Depende de:** T-13, T-16
  - **Alcance:** `MovementRoute.EditTransfer`; carga de las dos partes; envío solo de lo modificado; familias, sentido y tipo fijos; cambio de mes.
  - **Validación:** `TransferFormViewModelTest` (edición) y `MainViewModelTest`: desde cada parte, un solo lado, archivados conservados, sin cambios no llama y transferencia ya eliminada.
  - **Evidencia:** 2026-12-26. La edición es el mismo `TransferFormViewModel` con `editedMovementId`: lee las dos partes, ofrece lo archivado que ya tenían y envía solo lo modificado. Si la transferencia ya no existe o no se puede gestionar, lo explica, refresca el mes y no pide confirmar el descarte. `TransferFormViewModelTest` (12 casos nuevos), `MainViewModelTest` (1) y `TransferFormContentTest` (2 instrumentados). 0 fallos.

- [x] **T-18 · Propuestas que ignoran las transferencias y totales**
  - **Cubre:** RF-07, RF-08 · CA-10, CA-11 · **Depende de:** T-08
  - **Alcance:** excluir las transferencias de `missingRecurring` y `recategorize`; siguen contando en `budgetPlan`.
  - **Validación:** `ProposalsCalculatorTest`, y casos con transferencias en los tests de las calculadoras de dashboard, presupuestos y reportes.
  - **Evidencia:** 2026-12-26. Las transferencias no forman recurrentes ni cuentan u ordenan en «ordenar categorías»; siguen contando para los presupuestos propuestos. Si un recurrente ya se registró este mes como transferencia con el mismo concepto, no se propone, para no duplicarlo. `ProposalsCalculatorTest` (2), y uno en cada test de dashboard, presupuestos y reportes. 0 fallos.

## Entrega A · Prueba y cierre

- [x] **T-19 · Prueba manual de la entrega A**
  - **Cubre:** RF-01 a RF-12 · CA-01 a CA-21, CA-30 · **Depende de:** T-15, T-17, T-18
  - **Alcance:** emulador con el backend local, dos cuentas y tres familias (una en USD): alta en los dos sentidos, corrección, permisos, salida de una familia, modo avión, corte al guardar, recreación y fuente grande.
  - **Validación:** resultado de cada criterio anotado aquí; lo que no se pueda probar, con su motivo. TalkBack con voz: la persona.
  - **Evidencia:** 2026-12-26, emulador `Medium_Phone_API_37.0` con el backend local y las dos cuentas de prueba, en una familia creada para esto («Prueba 021»). Comprobado en la app y en la respuesta del backend:
    - **CA-01, CA-02:** opción visible con varias familias; con la familia en USD, no se puede elegir y dice el motivo; invertir.
    - **CA-04, CA-05, CA-06, CA-18:** avisos por familia, aviso de privacidad y alta en las dos. Sin conexión no se registra nada y se conserva lo escrito; al volver, guardar la registra una sola vez.
    - **CA-09, CA-15:** quien solo está en una familia, también si es Propietario, lee el nombre de la otra, sin su id en la respuesta, y no tiene acciones; el backend le rechaza editar y eliminar (403 y 409).
    - **CA-10:** la transferencia suma en Inicio, Reportes y el presupuesto de su categoría («Cerca del límite»).
    - **CA-12, CA-13:** editada desde el destino, el monto cambió en las dos y la categoría, solo en la suya. Al recrear la pantalla a mitad se conservó lo escrito (CA-17).
    - **CA-14:** cancelar no cambia nada; confirmar la elimina en las dos.
    - **CA-16, CA-21:** al quitar de la familia a quien estaba en las dos, la parte se lee «Ex-miembro», se gestiona como un movimiento normal y al eliminarla la otra sigue.
    - **CA-30:** el siguiente gasto normal no propone el medio de la transferencia.
    - **Fuera de la prueba manual, con tests:** CA-03 (archivados), CA-07 y CA-08 (fallo a mitad y mismo id, en el backend), CA-11 y CA-19. TalkBack con voz (CA-20): pendiente de la persona; la semántica y la fuente al 200 % tienen tests.
    - **Hallazgo previo, ajeno a la 021:** el backend rechaza como futura la fecha «Hoy» si el reloj del dispositivo va adelantado, aunque sean milisegundos (visto con 0,23 s). Afecta a cualquier movimiento. **Corregido el 2026-12-27** en la rama `feat/family-transfers`: el backend admite hasta 5 minutos de adelanto (comprobado con 0,25 s y 30 s; 6 minutos y un día siguen dando 400).
    - **Limpieza:** transferencias y presupuesto de prueba eliminados. Queda la familia vacía «Prueba 021» (USD) en la base local, porque no hay operación para borrar familias.

- [x] **T-20 · Documentación y regresión de la entrega A**
  - **Cubre:** — · **Depende de:** T-19
  - **Alcance:** `AGENTS.md`, `README.md`, `ROADMAP.md` y estado de `BACKEND_GAPS.md`.
  - **Validación:** `:app:assembleDebug`, `:app:testDebugUnitTest`, `:app:lintDebug` y `:app:connectedDebugAndroidTest` completos.
  - **Evidencia:** 2026-12-27. 2361 tests JVM y 826 instrumentados, 0 fallos; `assembleDebug` y `lintDebug` sin errores. Los instrumentados se ejecutaron completos con `am instrument`, en dos mitades y en dos instancias temporales del emulador, en lugar de `connectedDebugAndroidTest`, que desinstala la app del dispositivo al terminar. `AGENTS.md`, `README.md` y `ROADMAP.md` actualizados; `BACKEND_GAPS.md` no cambia: BG-01 a BG-05 y BG-09 siguen en la rama del backend, sin publicar.

## Entrega B · Backend

Rama `feat/ai-transfers`, desde `main` con la entrega A integrada. TDD.

- [x] **T-21 · Última transferencia entre dos familias**
  - **Cubre:** BG-06 · RF-15 · CA-25 · **Depende de:** T-07
  - **Alcance:** `GET …/transfers/latest` para quien consulta.
  - **Validación:** unitarios y ruta: sentido, orden, otra persona, sin resultados (`204`) y sin acceso.
  - **Evidencia:** 2026-12-27. `GetLatestTransferQuery` y su ruta: 4 tests de ruta (sentido desde las dos familias, orden por fecha y registro, otra persona, separadas, `204`, `403` y `400`) y 1 de integración del orden y los filtros en PostgreSQL.

- [x] **T-22 · Reconocer transferencias en el texto**
  - **Cubre:** BG-07 · RF-13, RF-16 · CA-22, CA-23, CA-24, CA-26 · **Depende de:** T-07
  - **Alcance:** `supportsTransfers`; nombres de las demás familias en el prompt; resolución y motivos; columnas en `suggestions`; migración; acceso recomprobado al listar.
  - **Validación:** parser con modelo falso: ninguna, una, varias, nombre repetido, otra moneda, nombre con instrucciones; sin el indicador la petición al modelo no cambia; solo se envían nombres.
  - **Evidencia:** 2026-12-27. 8 tests del parser con modelo falso: todos los casos de la validación; sin otras familias la petición es idéntica y ningún id ni moneda sale en ella. 3 de `GetPendingSuggestionsQuery` (acceso perdido, moneda cambiada, sin consultas de más), 1 de integración de las columnas y rutas con y sin `supportsTransfers`. Migración `0019`, solo aditiva.

- [x] **T-23 · Confirmar y proteger sugerencias**
  - **Cubre:** BG-08, BG-10 · RF-14, RF-17 · CA-22, CA-27 · **Depende de:** T-21, T-22
  - **Alcance:** `confirm` con `transfer`, usando el id de la sugerencia; rechazo en recibos; confirmar y descartar solo quien la pidió.
  - **Validación:** unitarios: normal ↔ transferencia, dos confirmaciones, fallo al guardar la sugerencia y reintento, sugerencia ajena; e2e del flujo.
  - **Evidencia:** 2026-12-27. 6 tests de `ConfirmSuggestionUseCase` con transferencias: dos partes con el id de la sugerencia, cambio de tipo en los dos sentidos, dos confirmaciones a la vez, reintento tras fallar el guardado, error en una parte sin registrar nada, y rechazo de la ajena y del recibo. Rutas: `400` del cuerpo y `404` a otra persona al confirmar y descartar. E2E `ai-transfer-flow`: tres confirmaciones a la vez y un reintento dejan una sola transferencia y una sugerencia de la cuota.

- [x] **T-24 · Frases con IA real y documentación del backend**
  - **Cubre:** BG-06 a BG-08, BG-10 · CA-22, CA-23, CA-24, CA-26 · **Depende de:** T-23
  - **Alcance:** lista de al menos 20 frases, con «compré cosas para la casa» y una familia «Casa»; contrato, `openapi.yaml` y casos de uso.
  - **Validación:** resultado de cada frase anotado aquí con el modelo usado; los cinco comandos del backend.
  - **Evidencia:** 2026-12-27. Contrato, `openapi.yaml` y casos de uso actualizados. 1321 unitarios, 40 de integración y 12 e2e, 0 fallos; build y lint correctos. Con IA real, 30 frases y familias ficticias («Casa», «Mis Papás» y «Cabaña del Sur» en CLP, «Viaje» en USD): **29 de 30** con Groq `openai/gpt-oss-20b` y 29 de 30 con Gemini `gemini-3.5-flash-lite`. Las 6 últimas se añadieron después del último ajuste de las instrucciones. Falla la misma con los dos: el nombre de la familia aparece como motivo y no como origen; al revisarla se puede cambiar el tipo. En otra ronda el resultado de Groq puede variar (22 y 23 de 24 antes del último ajuste).

    | Frase | Esperado | Groq | Gemini |
    | --- | --- | --- | --- |
    | pasé 50 mil a Casa para el arriendo | a Casa | ✓ | ✓ |
    | recibí 50 mil de Casa | desde Casa | ✓ | ✓ |
    | transferí 20 mil a Juan | normal | ✓ | ✓ |
    | compré cosas para la casa por 15 mil | normal | ✓ | ✓ |
    | le mandé 30 lucas a mis papás | a Mis Papás | ✓ | ✓ |
    | Casa me pasó 80 mil ayer | desde Casa | ✓ | ✓ |
    | aporté 100 mil a la cabaña del sur | a Cabaña del Sur | ✓ | ✓ |
    | pagué el viaje a Lima, 200 mil | normal | ✓ | ✓ |
    | transferí 40 mil a Viaje | a sin elegir (otra moneda) | ✓ | ✓ |
    | gasté 12 mil en el super | normal | ✓ | ✓ |
    | me depositaron el sueldo, 900 mil | normal | ✓ | ✓ |
    | pasé 60 mil de Casa a esta cuenta | desde Casa | ✓ | ✓ |
    | mandé 25 mil a Casa y a Mis Papás | a sin elegir (ambigua) | ✓ | ✓ |
    | arreglé la llave de la casa, 35 mil | normal | ✓ | ✓ |
    | le pasé 10 mil a María para la casa | normal | ✓ | ✓ |
    | transferencia a Casa 45.000 arriendo diciembre | a Casa | ✓ | ✓ |
    | Mis Papás me devolvieron 15 mil | desde Mis Papás | ✓ | ✓ |
    | pagué 70 mil de luz de la casa | normal | ✓ | ✓ |
    | moví 90 mil a casa | a Casa | ✓ | ✓ |
    | compré un regalo para mis papás, 22 mil | normal | ✓ | ✓ |
    | pasé 50 mil a Casa | a sin elegir (ambigua) | ✓ | ✓ |
    | gasté 18 mil en la farmacia | normal | ✓ | ✓ |
    | recibí 120 mil de la Cabaña del Sur por la leña | desde Cabaña del Sur | ✓ | ✓ |
    | saqué 30 mil del cajero para la casa | normal | ✓ | ✓ |
    | invité a comer a mis papás, 45 mil | normal | ✓ | ✓ |
    | compré pintura para la cabaña del sur, 28 mil | normal | ✓ | ✓ |
    | le di 40 mil a Casa para las compras | a Casa | ✓ | ✓ |
    | deposité 75 mil a mis papás para los remedios | a Mis Papás | ✓ | ✓ |
    | Pedro me pasó 20 mil por la casa | normal | desde Casa | desde Casa |
    | Casa me devolvió 33 mil del supermercado | desde Casa | ✓ | ✓ |

    «pasé 50 mil a Casa», sin más, se probó con dos familias llamadas «Casa», y «gasté 18 mil en la farmacia», con una familia cuyo nombre contiene instrucciones.

## Entrega B · App

- [x] **T-25 · Datos de la sugerencia de transferencia**
  - **Cubre:** RF-13, RF-15, RF-17 · CA-25, CA-27 · **Depende de:** T-20, T-24
  - **Alcance:** sincronizar el contrato; `AiSuggestion.transfer`; `supportsTransfers`; `confirm` con transferencia; `latest` en `TransfersRepository`.
  - **Validación:** `AiSuggestionsRemoteDataSourceTest` y `AiSuggestionsRepositoryImplTest`: lectura, cuerpos, dos partes aplicadas, `Gone` y sin conexión.
  - **Evidencia:** 2026-12-27. `SuggestedTransfer` (un motivo desconocido se lee como `AMBIGUOUS_FAMILY`; una sugerencia con un sentido desconocido se omite), `supportsTransfers` solo si hay otra familia, `confirmTransfer` (aplica las dos partes a los meses cargados y quita la pendiente, también con `Gone`) y `latestTransfer` (`204` = ninguna). Tests nuevos: 5 y 3 en `AiSuggestionsRemoteDataSourceTest` y `AiSuggestionsRepositoryImplTest`, 3 en `TransfersRemoteDataSourceTest`. 0 fallos.

- [x] **T-26 · Revisar una sugerencia de transferencia**
  - **Cubre:** RF-14 a RF-16 · CA-22, CA-23, CA-25, CA-26, CA-27 · **Depende de:** T-25
  - **Alcance:** `TransferPrefill.fromSuggestion`; revisión en `AiTextViewModel`/`AiTextScreen`; relleno con la última igual sin pisar lo elegido; cambio de tipo en la revisión, salvo recibos; descartar.
  - **Validación:** `AiTextViewModelTest`, `TransferFormViewModelTest` e instrumentado `AiTextContentTest`: origen texto y lista, motivo visible y recreación.
  - **Evidencia:** 2026-12-27. La revisión empieza en `TransferFormViewModel` con `TransferPrefill`; el id de la transferencia es el de la sugerencia. Lo que se rellena con la última no cuenta como cambio al cerrar. `TransferFormViewModelTest` (10 casos nuevos), `MovementFormSuggestionTest` (3), `AiTextViewModelTest` (3) y `MainViewModelTest` (1). Los instrumentados están en `TransferFormContentTest` (3) y `TransferFormLifecycleTest` (1, recrear con la categoría rellena y un cambio) en lugar de `AiTextContentTest`, porque la revisión es ese formulario. 0 fallos.

- [x] **T-27 · Pendientes de transferencia en la pestaña «IA»**
  - **Cubre:** RF-17 · CA-27 · **Depende de:** T-25
  - **Alcance:** texto «Transferencia a/desde <familia>» en `AiTabContent`.
  - **Validación:** instrumentado `AiTabContentTest`: los dos sentidos y sin familia resuelta.
  - **Evidencia:** 2026-12-27. `AiTabContentTest`: los dos sentidos, sin familia resuelta («Transferencia a otra familia»), descartar y abrir. 0 fallos.

- [x] **T-28 · Prueba, documentación y regresión de la entrega B**
  - **Cubre:** RF-13 a RF-17 · CA-22 a CA-27 · **Depende de:** T-26, T-27
  - **Alcance:** emulador con IA real y dos cuentas; `AGENTS.md`, `README.md` y `ROADMAP.md`.
  - **Validación:** resultado de cada criterio anotado aquí; suites completas y lint. Dictado con voz real: la persona, en un teléfono.
  - **Evidencia:** 2026-12-27, emulador `Medium_Phone_API_37.0` con el backend local e IA real (Groq). Comprobado en la app y en la respuesta del backend:
    - **CA-22:** frase escrita con otra familia en CLP: formulario relleno con el badge y el texto original; al confirmar, un gasto y un ingreso de $50.000 con el id de la sugerencia. **Falta el dictado con voz real**, en un teléfono.
    - **CA-23:** «recibí 20 mil de …»: sale de la otra familia y entra en la activa.
    - **CA-24:** «transferí 20 mil a Juan»: gasto normal; se pudo pasar a «Transferencia», y una de transferencia a «Ingreso». Sin `supportsTransfers`, que es lo que envía una cuenta con una sola familia, la respuesta no trae transferencia (comprobado por API, no en la app).
    - **CA-25:** sin una anterior, categoría vacía; con ella, rellena; con la categoría archivada, vacía.
    - **CA-26:** una familia en USD y un nombre que encaja con dos («finanzas»): sin elegir y con el motivo. La primera vez, el nombre ambiguo **falló**: el modelo elegía una. Se corrigió en el backend (`resolveSuggestedTransfer`, 5 tests nuevos) y se repitió en la app.
    - **CA-27:** cerrar deja la pendiente y descuenta una; se retoma, se descarta, y un doble toque en «Confirmar» registra una sola transferencia.
    - **Segunda cuenta:** su sugerencia propone su propia familia, la primera cuenta no la ve ni la puede descartar (`404`), y de la transferencia ajena solo recibe el nombre de la otra familia.
    - **IA real tras la corrección:** 29 de 30 frases con Gemini, con el mismo fallo de T-24. Con Groq no se pudo repetir entera: se agotó su cuota diaria de 100 peticiones tras 7 frases, todas correctas.
    - **Suites:** 2389 tests JVM, 0 fallos; `assembleDebug` y `lintDebug` sin errores. 831 instrumentados en tres partes: 829 a la primera y 2 repetidos en verde (`receiptPhotoClosesWithBack`, sin foco de ventana con el equipo sobrecargado; y el de recrear la revisión, que recreaba antes de que lo escrito llegara a la app: ahora lo comprueba antes, 10 de 10). Backend: 1326 unitarios, 40 de integración y 12 e2e, 0 fallos; build y lint correctos.
    - Los datos de prueba se eliminaron.

## Entrega C · Frecuentes

Solo app.

- [x] **T-29 · Detectar la transferencia frecuente que falta**
  - **Cubre:** RF-18, RF-19 · CA-11, CA-28 · **Depende de:** T-18
  - **Alcance:** `Proposal.MissingTransfer` y `missingTransfers` en `ProposalsCalculator`: solo salidas con la otra familia accesible, mismas constantes de la 019 y clave con el mes.
  - **Validación:** `ProposalsCalculatorTest`: día 8 y día 9, 10 % justo y más, 2 de 3 meses, ya registrada, entrada, sin id de la otra familia y descartada.
  - **Evidencia:** 2026-12-27. 7 tests nuevos en `ProposalsCalculatorTest`: día 8 y 9, 10 % justo y más, meses que faltan, ya registrada, entrada, sin id de la otra familia, separada, por destino y descartada. Las reglas comunes con el recurrente pasaron a `overdue`; los tests de la 019 siguen en verde.

- [x] **T-30 · Tarjeta y registro**
  - **Cubre:** RF-19, RF-20 · CA-28, CA-29 · **Depende de:** T-29, T-15
  - **Alcance:** tarjeta en `ProposalsSection`; alta desde la propuesta leyendo la última transferencia; `TransferPrefill.fromFrequent` con la fecha de hoy.
  - **Validación:** `TransferFormViewModelTest` (relleno, archivados vacíos, fallo de carga con «Reintentar»), `ProposalsViewModelTest`, `MainViewModelTest` e instrumentado de la sección.
  - **Evidencia:** 2026-12-27. Tests nuevos: `TransferFormViewModelTest` (6: relleno con la fecha de hoy, archivados vacíos, fallo con «Reintentar», última ya eliminada, otra familia no elegible, descarte), `MovementFormTransferTest`, `ProposalsViewModelTest`, `MainViewModelTest` y `AiTabContentTest`. **Cambio respecto al alcance:** los datos se leen del backend al abrir, así que no hay `TransferPrefill.fromFrequent`: los rellena `TransferFormViewModel` desde `TransferEntry.frequent`. Se copian también las observaciones de la última (RF-20).

- [x] **T-31 · Prueba, documentación y regresión final**
  - **Cubre:** RF-08, RF-18 a RF-20 · CA-11, CA-28, CA-29 · **Depende de:** T-30
  - **Alcance:** 3 meses de transferencias registradas con fechas pasadas; registrar una y descartar otra; revisar desde la otra familia y la otra cuenta; `AGENTS.md`, `README.md` y `ROADMAP.md`.
  - **Validación:** resultado de cada criterio anotado aquí; suites completas y lint.
  - **Evidencia:** 2026-12-27, emulador `Medium_Phone_API_37.0` con el backend local, 9 transferencias de septiembre a noviembre y dos cuentas:
    - **CA-11:** ninguna se propuso como gasto recurrente ni para cambiar de categoría.
    - **CA-28:** el día 27 se proponen «Arriendo C» ($50.000, día 5) y «Mesada C» en la familia de origen; no la que varió un 50 %. Nada en la de destino, ni en la segunda cuenta, que solo está en el destino (el backend le envía la otra familia sin id). La cuota no cambió (15 de 30). Los días 8 y 9 y el 10 % justo, solo en los tests.
    - **CA-29:** «Registrar» abre todo relleno con la fecha de hoy; atrás sin cambios no registra nada; al guardar quedan el gasto y el ingreso de $50.000, sale el aviso y la propuesta desaparece. La descartada no vuelve al reiniciar la app. En modo avión se ofrece «Reintentar», que funciona al recuperar la conexión. Lo archivado, solo en los tests.
    - Suites: 2405 tests JVM sin fallos; `assembleDebug` y `lintDebug` correctos. Instrumentados: 832 en tres partes. Una parte se repitió entera porque su emulador dejó de responder (fallo de «System UI») y pasó (280); en otra falló una vez `goingToTheBackgroundAndBackKeepsEverything`, por un toque simulado que no se registró, y su clase pasó después 5 de 5 veces.
    - Los datos de la prueba se eliminaron.

## Criterios y tareas

| Criterio | Tareas |
| --- | --- |
| CA-01 | T-15, T-19 |
| CA-02 | T-03, T-13, T-14, T-19 |
| CA-03 | T-01, T-03, T-12, T-13, T-19 |
| CA-04 | T-13, T-14, T-19 |
| CA-05 | T-14, T-19 |
| CA-06 | T-03, T-07, T-09, T-10, T-13, T-15, T-19 |
| CA-07 | T-02, T-03, T-19 |
| CA-08 | T-03, T-07, T-10, T-13, T-19 |
| CA-09 | T-04, T-08, T-16, T-19 |
| CA-10 | T-18, T-19 |
| CA-11 | T-18, T-19, T-29, T-31 |
| CA-12 | T-05, T-09, T-10, T-17, T-19 |
| CA-13 | T-05, T-17, T-19 |
| CA-14 | T-05, T-07, T-09, T-10, T-16, T-19 |
| CA-15 | T-04, T-05, T-06, T-16, T-19 |
| CA-16 | T-04, T-06, T-07, T-16, T-19 |
| CA-17 | T-15, T-19 |
| CA-18 | T-08, T-10, T-17, T-19 |
| CA-19 | T-03, T-10, T-13, T-19 |
| CA-20 | T-14, T-19 |
| CA-21 | T-04, T-07, T-16, T-19 |
| CA-22 | T-22, T-23, T-24, T-26, T-28 |
| CA-23 | T-22, T-24, T-26, T-28 |
| CA-24 | T-22, T-24, T-28 |
| CA-25 | T-21, T-25, T-26, T-28 |
| CA-26 | T-22, T-24, T-26, T-28 |
| CA-27 | T-23, T-25, T-26, T-27, T-28 |
| CA-28 | T-29, T-30, T-31 |
| CA-29 | T-30, T-31 |
| CA-30 | T-09, T-11, T-13, T-19 |
