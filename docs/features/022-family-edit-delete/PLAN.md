# PLAN: Cambiar el nombre y eliminar una familia

**SPEC de referencia:** `docs/features/022-family-edit-delete/SPEC.md`
**Versión de la spec revisada:** aprobada el 2026-12-31
**Estado:** Aprobado <!-- Borrador | En revisión | Aprobado -->
<!-- 2026-12-31: aprobado por la persona, con la web incluida y los tres nombres de rama. -->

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

Rutas de la app bajo `app/src/main/java/com/rocioplata/familyfinaiapp/`; las del backend (`familyFinAI-backend`), bajo
`src/`. Revisado leyendo el código el 2026-12-31, sin ejecutarlo.

| Componente o archivo existente | Ruta verificada | Responsabilidad y uso previsto |
| --- | --- | --- |
| `Family`, `FamilyName` | backend: `contexts/family-access/domain/` | `FamilyName` ya valida de 1 a 60 y recorta. `Family` no tiene operación para renombrar ni eliminar |
| `DrizzleFamilyRepository.save` | backend: `contexts/family-access/infrastructure/persistence/` | Inserta la familia **o la actualiza**, y reescribe todos sus miembros. Un cambio simultáneo podría volver a crear una familia recién eliminada |
| Tablas con `family_id` | backend: `schema.ts` de cada contexto | Solo `members`, `invitations` y `notifications` tienen clave foránea a `families` con borrado en cascada. Las otras 11 no la tienen |
| `transfers`, `GetTransferLinksQuery` | backend: `contexts/financial-tracking/` | La consulta lanza `FamilyNotFoundError` si la otra familia no existe: rompería el listado de la que queda |
| `isLinked`, `TransferPartWriter` | backend: `contexts/financial-tracking/application/` | Una transferencia con `separatedAt` ya se trata como dos movimientos normales. Se reutiliza |
| `recheckSuggestedTransfer` | backend: `contexts/ai-assistance/domain/services/` | Si la otra familia ya no está, la sugerencia pide elegirla. Cumple la regla sin cambios |
| `UnitOfWork`, `requireFamilyMembership` | backend: `platform/` | Transacción y comprobación de rol en la ruta |
| `FamilyFinancialActivityPort` y su adaptador | backend: `contexts/family-access/` | Patrón para que Family & Access use datos de otros contextos sin depender de su infraestructura |
| `FamilyManagementViewModel`, `…Content`, `…UiState` | `ui/family/` | «Mi familia»: acciones con confirmación, una a la vez, y formulario de invitar como patrón |
| `FamilyNameRules` | `domain/family/` | Reglas del nombre al crear (longitud, emojis y repetidos). Se reutiliza |
| `FamilyManagementRepositoryImpl`, `FamilyAccessRemoteDataSource` | `data/family/` | Llamadas y aplicación a la cabecera |
| `HeaderRepository.updateFamily`, `removeFamily` | `domain/header/` | Aplican el cambio a memoria y caché. Quitar una familia ya borra lo guardado de ella |
| `MainViewModel`, `MainNotice` | `ui/main/` | Si la familia abierta desaparece, cierra la gestión, va a Inicio y avisa «Ya no perteneces a X» |
| `TransferLink`, `TransferLinkDto`, `transferLinkText` | `domain/movements/`, `data/movements/`, `ui/transfers/` | Texto y tarjeta de una transferencia, con caché de campos opcionales |

**Convenciones y patrón de referencia:** en el backend, casos de uso con dobles en memoria y TDD; en la app, resultados
tipados, contenido stateless y una operación a la vez. Referencias: 009 y 021.

## Solución propuesta

<!-- Explica el enfoque y sus motivos. Describe las responsabilidades y el
recorrido de datos y eventos hasta la interfaz. Usa un diagrama si aporta claridad. -->

```
«Mi familia» ─ nombre ───► PATCH /families/:id
             └ eliminar ─► GET  /families/:id/deletion-impact ─► riesgos ─► nombre escrito
                           POST /families/:id/deletion ─► una transacción:
                             bloquear familia → comprobar rol y nombre → transferencias → datos → familia
```

**1. Una sola transacción que empieza bloqueando la familia (RF-06, RF-07).** `DeleteFamilyUseCase` lee la familia con
bloqueo, comprueba el rol y el nombre sobre esa lectura y borra en orden. Cualquier fallo deshace todo. La ruta también
exige Propietario, pero la comprobación que decide es la de dentro.

**2. Cada contexto borra lo suyo.** Family & Access define el puerto `FamilyDataEraser` (`erase(familyId, tx)`) y cada
contexto aporta su adaptador, montado en `server.ts` como ya se hace con `FamilyFinancialActivityAdapter`. Así Family &
Access no conoce las tablas de los demás.

**3. Sin datos sueltos.** Se añade una clave foránea de `family_id` a `families` en las 11 tablas que no la tienen, sin
cascada: el borrado sigue siendo explícito y la base rechaza lo que se escriba después. Un movimiento que se estaba
guardando se borra o se rechaza con `404 FAMILY_ACCESS.FAMILY_NOT_FOUND`. Sin la clave habría que bloquear la familia en
cada escritura del backend, y sería fácil olvidar alguna.

**4. Una familia eliminada no vuelve.** El repositorio separa `add` (al crear) de `save`, que pasa a solo actualizar y
lanza `FamilyNotFoundError` si ya no existe. Cambiar el nombre también bloquea la familia, para no pisar un cambio de
rol simultáneo.

**5. Transferencias (RF-08).** `transfers` gana `deleted_family_name`, opcional. Al eliminar una familia:

- si la otra parte existe, la transferencia queda separada y guarda el nombre que tenía la eliminada;
- si ya no queda ninguna parte, se borra la transferencia.

`GetTransferLinksQuery` usa ese nombre cuando la familia no existe y añade `counterpartFamilyDeleted`. Las versiones
instaladas ignoran el campo nuevo y muestran el nombre sin la nota.

**6. App.** El nombre se edita en un diálogo. Eliminar abre un diálogo a pantalla completa con los dos pasos, como el de
cambiar la contraseña (011), para que quepa con teclado y fuente grande. Antes de enviar, `MainViewModel` recibe qué
familia se está eliminando y así avisa «Se eliminó «X»» en vez de «Ya no perteneces a X».

## Módulos y componentes afectados

<!-- Si el proyecto está modularizado, identifica los módulos afectados, sus
responsabilidades y la dirección de sus dependencias. Respeta los límites
existentes y justifica cualquier módulo o dependencia nueva. Si no está
modularizado, describe las carpetas o componentes afectados sin introducir
modularización fuera del alcance; marca la tabla de módulos como No aplica. -->

| Módulo | Existe / nuevo | Responsabilidad y cambios | Dependencias afectadas |
| --- | --- | --- | --- |
| Backend `family-access` | Existente | Renombrar, consultar el impacto y eliminar | Puertos nuevos; ninguna dependencia de infraestructura ajena |
| Backend `financial-tracking`, `budgeting`, `reporting`, `ai-assistance` | Existente | Adaptador que borra sus datos; claves foráneas | Sus tablas pasan a referenciar `families` |
| `app` | Existente | No modularizado: todos los cambios de la app van aquí | Sin dependencias nuevas |
| Web (`familyFinAI-web`) | Existente | Las mismas dos acciones, con el mismo contrato. Tiene su propio PLAN en `docs/features/015-family-edit-delete/` | Sin dependencias nuevas |

<!-- Distingue lo que se reutiliza, modifica o crea. Las rutas nuevas son propuestas.
Señala impacto sobre modelos, contratos o componentes compartidos. -->

| Componente o ruta | Acción | Cambio y responsabilidad | Requisito relacionado |
| --- | --- | --- | --- |
| backend: `Family` | Modificar | `rename(nombre, quién)` y `assertCanBeDeleted(nombre, quién)` | RF-01, RF-03, RF-06 |
| backend: `FamilyRepository` y sus implementaciones | Modificar | `add`, `save` solo actualiza, `findByIdForUpdate`, `delete` | RF-02, RF-07 |
| backend: `RenameFamilyUseCase`, `DeleteFamilyUseCase`, `GetFamilyDeletionImpactQuery` | Crear | Casos de uso | RF-01, RF-04, RF-06, RF-07 |
| backend: `FamilyDataEraser`, `FamilyDeletionImpactPort` | Crear | Puertos; un adaptador de borrado por contexto y uno que cuenta | RF-04, RF-07 |
| backend: `Transfer`, `DrizzleTransferRepository`, `GetTransferLinksQuery` | Modificar | Nombre de la familia eliminada y `counterpartFamilyDeleted` | RF-08 |
| backend: `family.routes.ts`, `financial-item.dto.ts`, `error-handler.ts`, `domain-error-http-status.ts` | Modificar | Tres rutas, campo nuevo, y la clave foránea de familia traducida a `404` | RF-01, RF-04, RF-06, RF-08 |
| `domain/family/`, `data/family/` | Modificar | `renameFamily`, `deletionImpact`, `deleteFamily`, modelo `DeletionImpact` y fallo `ConfirmationMismatch` | RF-01, RF-04 a RF-06 |
| `ui/family/FamilyNameDialog.kt` | Crear | Editar el nombre, con contador y descarte | RF-01 |
| `ui/family/DeleteFamilyDialog.kt` | Crear | Los dos pasos de la eliminación | RF-04, RF-05 |
| `FamilyManagementViewModel`, `…UiState`, `…Content` | Modificar | Estado de las dos acciones, `DeleteState` y sección al final | RF-01 a RF-05, RF-11, RF-12 |
| `MainViewModel`, `MainNotice` | Modificar | `FamilyDeleted(nombre)` y familia en eliminación | RF-09 |
| `TransferLink`, `TransferLinkDto`, `transferLinkText`, `TransferCard` | Modificar | `counterpartFamilyDeleted` y «(familia eliminada)» | RF-08 |
| `MovementsRepository` | Modificar | `markCounterpartDeleted(familyId)`: separa al momento las transferencias de los meses cargados | RF-08 |

## Datos y contratos

<!-- Completa solo lo aplicable. Si un punto no aplica, indica el motivo. -->

- **Modelos y contratos de entrada y salida:**

  | Operación | Entrada | Respuesta | Errores propios |
  | --- | --- | --- | --- |
  | `PATCH /families/:familyId` | `{ name }` | `204` | `400 FAMILY_ACCESS.INVALID_FAMILY_NAME` |
  | `GET /families/:familyId/deletion-impact` | — | `200 { items, budgets, categories, paymentMethods, members, transfers }` | — |
  | `POST /families/:familyId/deletion` | `{ confirmationName }` | `204` | `409 FAMILY_ACCESS.DELETION_NAME_MISMATCH` |

  Las tres son solo para `OWNER` y comparten `403 FAMILY.INSUFFICIENT_ROLE` y `403 FAMILY.NOT_A_MEMBER`. Eliminar es un
  `POST` porque algunos intermediarios descartan el cuerpo de un `DELETE`, y el nombre no debe ir en la URL.
  `members` incluye a quien consulta. `transfers` cuenta las que conservan la parte de la otra familia.
- **Identificadores, relaciones y restricciones:** las 11 claves foráneas nuevas son de `categories`, `payment_methods`,
  `user_payment_method_preferences`, `financial_items`, `budgets`, `budget_configurations`, `budget_period_statuses`,
  `category_period_aggregates`, `payment_method_period_aggregates`, `suggestions` y `merchant_category_history`. `transfers` no la lleva,
  porque conserva el id de la familia eliminada.
- **Origen de los datos mostrados y transformaciones:** las cantidades vienen siempre del backend; la app solo tiene los
  meses cargados. El nombre se compara recortado y distinguiendo mayúsculas y tildes, igual en los dos lados.
- **Persistencia, consultas y actualizaciones:** orden de borrado: transferencias (bloqueadas por id), movimientos,
  predeterminados, medios de pago, etiquetas y categorías; presupuestos (también las dos tablas del modelo anterior);
  acumulados; sugerencias e historial de comercios; y la familia, que arrastra miembros, invitaciones y notificaciones.
- **Convivencia entre datos locales y remotos:** el impacto y la confirmación no se guardan. Con éxito,
  `HeaderRepository` se actualiza y borra lo guardado de la familia.
- **Compatibilidad y migraciones de datos existentes:** una migración con la columna opcional y las claves foráneas.
  Falla si ya hay filas de familias inexistentes, así que antes se cuentan con una consulta de solo lectura. En la app,
  `counterpartFamilyDeleted` es opcional en la caché y no cambia `schemaVersion`.

## Estado, operaciones y errores

<!-- Cómo se implementan los comportamientos aprobados en la spec.
Referencia RF/CA y aplica las consideraciones relevantes de MOBILE_GUIDELINES.md. -->

- **Gestión del estado de interfaz y navegación:** `nameForm` (como `InviteFormState`) y `deletion`, nulo o en uno de
  estos pasos: `LoadingImpact`, `ImpactError`, `Risks(impacto)` y `Confirm(impacto, texto)`. `DeleteState` es `Allowed` u
  `OnlyFamily`. No hay rutas nuevas.
- **Conservación y restauración del estado:** en el ViewModel; sobrevive a recrear la pantalla, no al fin del proceso.
- **Ejecución, concurrencia y cancelación de operaciones:** comparten el indicador `busy` de la pantalla, fijado antes
  de lanzar la corrutina. Durante la eliminación no se puede cerrar el diálogo. Su espera máxima es de 60 s.
- **Errores, reintentos y prevención de duplicados:**
  - Fallo de red al eliminar: se consulta la cabecera. Si la familia ya no está, cuenta como eliminada; si sigue, se
    puede reintentar; si tampoco se puede consultar, se dice que no se sabe y se vuelve a consultar al reconectar.
  - `DELETION_NAME_MISMATCH`: otra persona cambió el nombre. Se actualiza la cabecera y se vuelve al primer paso.
  - Rol insuficiente o ya no es miembro: `onInsufficientRole`, como el resto de la pantalla.
  - Cambiar el nombre es idempotente: se puede reintentar sin comprobar antes.
- **Otras consideraciones mobile aplicables y su solución:** los riesgos son un texto con encabezado; el botón
  deshabilitado explica el motivo al lector; el diálogo usa `imePadding` y desplazamiento.

## Dependencias y configuración

<!-- Librerías, servicios, permisos o configuración afectados. Verifica compatibilidad
con el proyecto y justifica las incorporaciones. No agregues dependencias por defecto. -->

- Sin librerías, permisos ni variables de entorno nuevas en ninguno de los dos repositorios.
- Una migración de base de datos en el backend, que se aplica antes de desplegar su código.

## Estrategia de validación

<!-- Una fila por criterio de la spec. Selecciona el método capaz de demostrarlo:
test unitario, integración, UI o prueba manual. No todos requieren todos los métodos.
Identifica tests existentes y separa los nuevos propuestos. Incluye regresiones relevantes.
Una captura aislada no demuestra persistencia ni ausencia de peticiones de red. -->

| Criterio | Método y test existente o propuesto | Entorno y datos necesarios | Evidencia prevista |
| --- | --- | --- | --- |
| CA-01 | Unitarios de `RenameFamilyUseCase` y ruta; `FamilyManagementRepositoryImplTest` y ViewModel; manual | Backend local, dos cuentas | Tests y captura |
| CA-02 | `FamilyNameRulesTest`, ViewModel y ruta | JVM | Tests |
| CA-03 | `FamilyManagementContentTest`; manual | Emulador, cuenta Integrante | Tests y captura |
| CA-04 | Integración del impacto; ViewModel; `DeleteFamilyDialogTest`; manual | PostgreSQL y emulador | Cantidades comparadas con la base |
| CA-05 | ViewModel y `DeleteFamilyDialogTest` | JVM y emulador | Tests |
| CA-06 | `DeleteFamilyDialogTest`: cancelar y atrás en cada paso | Emulador | Tests |
| CA-07 | Unitarios del caso de uso y rutas; E2E | PostgreSQL | Tests: datos intactos |
| CA-08 | E2E `family-deletion-flow.test.ts`: datos de todos los tipos y recuento por tabla | PostgreSQL | Cero filas de la familia; las demás, iguales |
| CA-09 | Integración con un `FamilyDataEraser` que falla al final | PostgreSQL | Todas las filas siguen |
| CA-10 | E2E con transferencia: listar, editar y eliminar la parte de B; tests de `transferLinkText`; manual | PostgreSQL y emulador | Tests y captura |
| CA-11 | `MainViewModelTest` y repositorio; manual con las cachés | Emulador | Tests y revisión de las cachés |
| CA-12 | `MainViewModelTest`; manual con dos cuentas | Emulador | Captura |
| CA-13 | ViewModel y `FamilyManagementContentTest` | JVM y emulador | Tests |
| CA-14 | `FamilyManagementRepositoryImplTest`: no se llama al backend; manual | JVM y emulador | Tests |
| CA-15 | Unitario del caso de uso; ViewModel; manual | Dos sesiones | Tests y captura |
| CA-16 | ViewModel: fallo de red con la familia presente, ausente y sin poder consultar; manual | JVM y emulador | Tests |

**Comprobaciones de regresión:** crear familia, salir, quitar, cambiar rol y moneda, ordenar y aceptar invitación (cambia
`save`); alta, edición y eliminación de transferencias; registro de usuario. Además, un cambio de rol y un movimiento
enviados a la vez que la eliminación no dejan la familia ni datos sueltos (integración).

**Comandos verificados para compilar y ejecutar tests:** definidos en `package.json` y `AGENTS.md`, no ejecutados en esta
etapa. Backend: `npm test`, `npm run test:integration`, `npm run test:e2e`, `npm run build` y `npm run lint`. App:
`./gradlew :app:testDebugUnitTest`, `:app:lintDebug`, `:app:assembleDebug` y `:app:connectedDebugAndroidTest`.

**Pruebas en dispositivo, emulador o simulador:** emulador con el backend local y dos cuentas: los dos flujos, modo avión,
recrear la pantalla en cada paso, fuente máxima con teclado y una versión anterior de la app con una transferencia de una
familia eliminada.

**Limitaciones del entorno:** TalkBack con voz lo prueba la persona. Nunca se prueba la eliminación con datos de producción.

<!-- Esta sección planifica la validación. Durante la implementación, registra
en TASKS.md o en el informe de validación acordado los resultados y evidencias
reales. Distingue pruebas ejecutadas, fallidas, no ejecutadas y bloqueadas.
Compilar o tener tests en verde no sustituye revisar los criterios de la spec. -->

## Orden de implementación

<!-- Etapas y dependencias principales. El desglose ejecutable se escribe en TASKS.md.
Incluye puntos de comprobación para avanzar con cambios pequeños. -->

1. **Backend, base:** `add`/`save`, bloqueo, migración y claves foráneas. Los tests de integración que usan familias
   inventadas pasan a crearlas. Comprobación: todas las suites en verde, sin cambios de comportamiento.
2. **Backend, transferencias:** nombre conservado y `counterpartFamilyDeleted`. Va antes que eliminar, porque sin esto
   el listado de la otra familia fallaría.
3. **Backend, cambiar el nombre.**
4. **Backend, impacto y eliminación**, con E2E, contrato, `openapi.yaml` y casos de uso.
5. **App, cambiar el nombre.**
6. **App, transferencias de una familia eliminada.**
7. **App, eliminar:** datos, ViewModel, diálogo y aviso.
8. **Prueba de extremo a extremo** y documentación: `AGENTS.md`, `ROADMAP.md`, BG-02 de la 009 y copia del contrato.

Se entrega en tres pull requests, uno por repositorio: `feat/family-rename-delete` en el backend,
`feature/022-family-edit-delete` en la app y `feat/family-edit-delete` en la web. El backend se despliega primero; la app y la
web no dependen una de otra.

## Riesgos y decisiones pendientes

<!-- Riesgos concretos de esta solución y cómo se resolverán, sin listas genéricas.
Escribe Ninguna en las decisiones pendientes cuando estén resueltas. -->

- **Riesgos y medidas acordadas:**
  - *La migración falla en producción por filas de familias inexistentes.* Se cuentan antes de desplegar. Si las hay, se
    decide con la persona qué hacer con ellas; no se borran por cuenta propia.
  - *Una tabla futura con `family_id` se olvida en la eliminación.* La clave foránea hace fallar el borrado en vez de
    dejar restos, y un test compara las tablas con `family_id` con las que se borran.
  - *Eliminación por error.* Dos pasos, nombre escrito y comprobación en el backend. No hay forma de deshacerla (P-06).
  - *Dos familias unidas por transferencias se eliminan a la vez.* Las transferencias se bloquean siempre en el mismo
    orden; si aun así chocan, una falla entera y se puede reintentar.
- **Decisiones pendientes:** Ninguna.

<!-- ANTES DE SOLICITAR APROBACIÓN
Comprueba que el plan cubre los requisitos, respeta las exclusiones, reutiliza
componentes verificados y permite demostrar todos los criterios de aceptación.
Resuelve dudas y marcadores pendientes. Si la spec cambió, revisa su impacto.
Tras aprobar el plan, deriva TASKS.md con IDs, dependencias, referencias a RF/CA
y comprobaciones. No marques una tarea terminada sin realizar su validación;
si está bloqueada, registra el motivo.
-->
