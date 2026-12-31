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

- [ ] **T-01 · Una familia eliminada no vuelve**
  - **Cubre:** RF-07 · CA-08 · **Depende de:** —
  - **Alcance:** `FamilyRepository`: `add` al crear, `save` solo actualiza, `findByIdForUpdate` y `delete`.
  - **Validación:** Integración: `save` de una familia borrada falla y no la crea; suites completas.
  - **Evidencia:** pendiente.

- [ ] **T-02 · Claves foráneas de familia**
  - **Cubre:** RF-07 · CA-08 · **Depende de:** T-01
  - **Alcance:** Migración con las 11 claves; su violación responde `404 FAMILY_ACCESS.FAMILY_NOT_FOUND`; los tests de integración crean sus familias.
  - **Validación:** `db:migrate` sobre la base local con datos; integración y E2E.
  - **Evidencia:** pendiente.

- [ ] **T-03 · Transferencias con una familia eliminada**
  - **Cubre:** RF-08 · CA-10 · **Depende de:** T-02
  - **Alcance:** `deleted_family_name`, `counterpartFamilyDeleted` y separación.
  - **Validación:** Unitarios de `GetTransferLinksQuery` y `Transfer`; integración.
  - **Evidencia:** pendiente.

- [ ] **T-04 · Cambiar el nombre**
  - **Cubre:** RF-01, RF-02 · CA-01, CA-02 · **Depende de:** T-01
  - **Alcance:** `Family.rename`, `RenameFamilyUseCase` y `PATCH /families/:familyId`.
  - **Validación:** Dominio, caso de uso y ruta.
  - **Evidencia:** pendiente.

- [ ] **T-05 · Impacto de eliminar**
  - **Cubre:** RF-04 · CA-04 · **Depende de:** T-02
  - **Alcance:** `GET …/deletion-impact`.
  - **Validación:** Unitarios, ruta e integración de las cantidades.
  - **Evidencia:** pendiente.

- [ ] **T-06 · Eliminar la familia**
  - **Cubre:** RF-03, RF-06, RF-07, RF-08 · CA-07 a CA-10 · **Depende de:** T-03, T-05
  - **Alcance:** `DeleteFamilyUseCase`, borrado por contexto y `POST …/deletion`.
  - **Validación:** Unitarios; integración con un fallo al final y con escrituras simultáneas; E2E con recuento por tabla.
  - **Evidencia:** pendiente.

- [ ] **T-07 · Contrato y documentación**
  - **Cubre:** — · **Depende de:** T-06
  - **Alcance:** `api-contract.md`, `openapi.yaml`, casos de uso y pendientes. Consulta de solo lectura para buscar filas de familias inexistentes antes de migrar producción.
  - **Validación:** Las cinco comprobaciones de su `AGENTS.md`; pull request.
  - **Evidencia:** pendiente.

## App

Rama `feature/022-family-edit-delete`. Rutas bajo `app/src/main/java/com/rocioplata/familyfinaiapp/`.

- [ ] **T-08 · Datos: nombre, impacto y eliminación**
  - **Cubre:** RF-01, RF-04 a RF-06, RF-09, RF-12 · CA-01, CA-11, CA-14 · **Depende de:** T-07
  - **Alcance:** Fuente remota, repositorio y fallo nuevo.
  - **Validación:** Tests de la fuente remota y del repositorio.
  - **Evidencia:** pendiente.

- [ ] **T-09 · Cambiar el nombre en «Mi familia»**
  - **Cubre:** RF-01, RF-02, RF-12 · CA-01 a CA-03, CA-14 · **Depende de:** T-08
  - **Alcance:** Estado, diálogo y acción.
  - **Validación:** Tests del ViewModel y de UI.
  - **Evidencia:** pendiente.

- [ ] **T-10 · Transferencias con «(familia eliminada)»**
  - **Cubre:** RF-08 · CA-10 · **Depende de:** T-07
  - **Alcance:** `TransferLink`, caché, textos y `markCounterpartDeleted`.
  - **Validación:** Tests de lectura, caché, repositorio y texto.
  - **Evidencia:** pendiente.

- [ ] **T-11 · Eliminar: estado y aviso**
  - **Cubre:** RF-03 a RF-06, RF-09 a RF-12 · CA-05, CA-06, CA-11 a CA-16 · **Depende de:** T-08, T-10
  - **Alcance:** Pasos en el ViewModel, resultado incierto y `MainNotice.FamilyDeleted`.
  - **Validación:** Tests de los dos ViewModels.
  - **Evidencia:** pendiente.

- [ ] **T-12 · Eliminar: diálogo**
  - **Cubre:** RF-03 a RF-05, RF-11 · CA-03 a CA-06, CA-13 · **Depende de:** T-11
  - **Alcance:** `DeleteFamilyDialog` y sección final.
  - **Validación:** Tests de UI, fuente grande y teclado.
  - **Evidencia:** pendiente.

- [ ] **T-13 · Prueba de extremo a extremo y documentación**
  - **Cubre:** Todos · **Depende de:** T-09, T-12
  - **Alcance:** Emulador con el backend local y dos cuentas; `AGENTS.md`, `ROADMAP.md`, BG-02 de la 009 y contrato.
  - **Validación:** Suites completas, lint y capturas; pull request.
  - **Evidencia:** pendiente.
