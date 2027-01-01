# TASKS: Cambiar el nombre y eliminar una familia

**SPEC:** `docs/features/022-family-edit-delete/SPEC.md` (Aprobada)
**PLAN:** `docs/features/022-family-edit-delete/PLAN.md` (Aprobado)
**Web:** `familyFinAI-web/docs/features/015-family-edit-delete/TASKS.md`

<!-- Tareas pequeñas, en orden de dependencia. Marcar [x] solo tras ejecutar la
validación y registrar en "Evidencia" el resultado real. Si una tarea queda
bloqueada, anotar el motivo en "Evidencia". -->

**Autorización:** la persona pidió empezar el 2026-12-31. Nunca se elimina una familia con datos de producción para probar.

## Backend

Repositorio `familyFinAI-backend`, rama `feat/family-rename-delete`. TDD.

- [x] **T-01 · Una familia eliminada no vuelve**
  - **Cubre:** RF-07 · CA-08 · **Depende de:** —
  - **Alcance:** `FamilyRepository`: `add` al crear, `save` solo actualiza, `findByIdForUpdate` y `delete`.
  - **Validación:** Integración: `save` de una familia borrada falla y no la crea; suites completas.
  - **Evidencia:** 2026-12-31. `add`, `save` (solo actualiza), `delete` y `findByIdForUpdate`. Dos pruebas de integración nuevas, vistas fallar antes. Suites en verde.

- [x] **T-02 · Claves foráneas de familia**
  - **Cubre:** RF-07 · CA-08 · **Depende de:** T-01
  - **Alcance:** Migración con las 11 claves; su violación responde `404 FAMILY_ACCESS.FAMILY_NOT_FOUND`; los tests de integración crean sus familias.
  - **Validación:** `db:migrate` sobre la base local con datos; integración y E2E.
  - **Evidencia:** 2026-12-31. Migración `0023_family_foreign_keys.sql` (también lleva la columna de la T-03) y `404` en `error-handler`. Las pruebas de integración crean sus familias (`test-families.ts`). Ensayada en una copia de la base local (69 familias, 113 movimientos): se detiene sin aplicar nada si hay filas de familias inexistentes (había 3 medios de pago, restos de pruebas) y, sin ellas, termina y conserva todo. No se aplicó a la base local ni a producción.

- [x] **T-03 · Transferencias con una familia eliminada**
  - **Cubre:** RF-08 · CA-10 · **Depende de:** T-02
  - **Alcance:** `deleted_family_name`, `counterpartFamilyDeleted` y separación.
  - **Validación:** Unitarios de `GetTransferLinksQuery` y `Transfer`; integración.
  - **Evidencia:** 2026-12-31. `Transfer.markFamilyDeleted`, `findByFamilyIdForUpdate` y `counterpartFamilyDeleted`. Unitarios vistos fallar antes; integración del nombre guardado.

- [x] **T-04 · Cambiar el nombre**
  - **Cubre:** RF-01, RF-02 · CA-01, CA-02 · **Depende de:** T-01
  - **Alcance:** `Family.rename`, `RenameFamilyUseCase` y `PATCH /families/:familyId`.
  - **Validación:** Dominio, caso de uso y ruta.
  - **Evidencia:** 2026-12-31. 7 pruebas nuevas de caso de uso y ruta, vistas fallar antes. Aceptar una invitación también bloquea la familia antes de escribir.

- [x] **T-05 · Impacto de eliminar**
  - **Cubre:** RF-04 · CA-04 · **Depende de:** T-02
  - **Alcance:** `GET …/deletion-impact`.
  - **Validación:** Unitarios, ruta e integración de las cantidades.
  - **Evidencia:** 2026-12-31. `GetFamilyDeletionImpactQuery`; ruta, integración y E2E, con las cantidades comparadas con las filas de la base. Cambio sobre el PLAN: un solo puerto, `FamilyDataStore`, cuenta y borra, en vez de dos.

- [x] **T-06 · Eliminar la familia**
  - **Cubre:** RF-03, RF-06, RF-07, RF-08 · CA-07 a CA-10 · **Depende de:** T-03, T-05
  - **Alcance:** `DeleteFamilyUseCase`, borrado por contexto y `POST …/deletion`.
  - **Validación:** Unitarios; integración con un fallo al final y con escrituras simultáneas; E2E con recuento por tabla.
  - **Evidencia:** 2026-12-31. Caso de uso, ruta y un `FamilyDataStore` por contexto. E2E: recorre todas las tablas con `family_id`, exige datos en cada una antes y cero después, y la otra familia queda igual. Integración: un fallo al final no borra nada; movimientos y cambio de rol simultáneos; dos eliminaciones a la vez. **Hallazgo:** guardar un movimiento a la vez que se elimina puede causar un interbloqueo y hacía fallar la eliminación; ahora se repite (`DeadlockRetryUnitOfWork`). 24 repeticiones sin fallos, con 30 interbloqueos registrados por PostgreSQL. Cambio sobre el PLAN: en ese cruce, el movimiento rechazado puede responder `500` en vez de `404`; no queda ningún dato suelto.

- [x] **T-07 · Contrato y documentación**
  - **Cubre:** — · **Depende de:** T-06
  - **Alcance:** `api-contract.md`, `openapi.yaml`, casos de uso y pendientes. Consulta de solo lectura para buscar filas de familias inexistentes antes de migrar producción.
  - **Validación:** Las cinco comprobaciones de su `AGENTS.md`; pull request.
  - **Evidencia:** documentos actualizados y las cinco comprobaciones en verde (2026-12-31): 1421 unitarias, 53 de integración, 14 E2E, `build` y `lint`. PR #198 integrado. La persona migró producción y desplegó el 2027-01-01.

## App

Rama `feature/022-family-edit-delete`. Rutas bajo `app/src/main/java/com/rocioplata/familyfinaiapp/`.

- [x] **T-08 · Datos: nombre, impacto y eliminación**
  - **Cubre:** RF-01, RF-04 a RF-06, RF-09, RF-12 · CA-01, CA-11, CA-14 · **Depende de:** T-07
  - **Alcance:** Fuente remota, repositorio y fallo nuevo.
  - **Validación:** Tests de la fuente remota y del repositorio.
  - **Evidencia:** 2027-01-01. `renameFamily`, `deletionImpact` y `deleteFamily`, con `ConfirmationMismatch`. Pruebas de rutas, cuerpos, datos incompletos, códigos de error, cabecera tras éxito y fallo, y sin conexión.

- [x] **T-09 · Cambiar el nombre en «Mi familia»**
  - **Cubre:** RF-01, RF-02, RF-12 · CA-01 a CA-03, CA-14 · **Depende de:** T-08
  - **Alcance:** Estado, diálogo y acción.
  - **Validación:** Tests del ViewModel y de UI.
  - **Evidencia:** 2027-01-01. `FamilyNameDialog`. 10 pruebas del ViewModel (reglas, sin cambios, sin conexión, pérdida del rol, doble toque y descarte) y de UI.

- [x] **T-10 · Transferencias con «(familia eliminada)»**
  - **Cubre:** RF-08 · CA-10 · **Depende de:** T-07
  - **Alcance:** `TransferLink`, caché, textos y `markCounterpartDeleted`.
  - **Validación:** Tests de lectura, caché, repositorio y texto.
  - **Evidencia:** 2027-01-01. Pruebas de lectura, caché (también una copia antigua), `markCounterpartDeleted` en memoria y disco, sesión terminada y texto de la fila.

- [x] **T-11 · Eliminar: estado y aviso**
  - **Cubre:** RF-03 a RF-06, RF-09 a RF-12 · CA-05, CA-06, CA-11 a CA-16 · **Depende de:** T-08, T-10
  - **Alcance:** Pasos en el ViewModel, resultado incierto y `MainNotice.FamilyDeleted`.
  - **Validación:** Tests de los dos ViewModels.
  - **Evidencia:** 2027-01-01. 15 pruebas del ViewModel y 4 de `MainViewModel`, con cortes de red en los tres casos. **Hallazgo:** al perder el rol con el diálogo abierto, la confirmación seguía activa aunque no se viera; ahora se cierra y no reaparece.

- [x] **T-12 · Eliminar: diálogo**
  - **Cubre:** RF-03 a RF-05, RF-11 · CA-03 a CA-06, CA-13 · **Depende de:** T-11
  - **Alcance:** `DeleteFamilyDialog` y sección final.
  - **Validación:** Tests de UI, fuente grande y teclado.
  - **Evidencia:** 2027-01-01. `DeleteFamilyDialogTest` (9) y 3 pruebas en `FamilyManagementContentTest`, con fuente al 200 % y teclado. Las 170 pruebas de UI de las clases afectadas, en verde.

- [ ] **T-13 · Prueba de extremo a extremo y documentación**
  - **Cubre:** Todos · **Depende de:** T-09, T-12
  - **Alcance:** Emulador con el backend local y dos cuentas; `AGENTS.md`, `ROADMAP.md`, BG-02 de la 009 y contrato.
  - **Validación:** Suites completas, lint y capturas; pull request.
  - **Evidencia:** 2027-01-01. 2452 pruebas unitarias, `lintDebug` y `assembleDebug` en verde. Suite de UI completa: 845 de 846; la
    del color del icono (`BrandIdentityTest`) falló una vez y pasa al repetirla sola (14 de 14). Tras el último cambio se
    repitieron `MainScreenTest`, `MainScreenBehaviorTest` y `AppRootTest` (63, en verde), no la suite completa.
    A mano, con dos emuladores, dos cuentas y el backend local: CA-01 (en la cuenta que lo cambia), CA-02 (nombre repetido), CA-03 a CA-07 y CA-10 a CA-15; CA-08 y CA-09, por las pruebas del
    backend. CA-16 (corte a mitad de la petición) solo por pruebas del ViewModel. TalkBack con voz lo prueba la persona.
    **Hallazgo:** si la familia activa desaparecía sin una gestión abierta, la app cambiaba a otra sin avisar (CA-12); ahora
    avisa siempre, y con «Perfil», «Notificaciones» o «Crear familia» abiertos, al volver. Falta el pull request.
