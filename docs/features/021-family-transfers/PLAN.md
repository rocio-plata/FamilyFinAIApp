# PLAN: Transferencias entre familias

**SPEC de referencia:** `docs/features/021-family-transfers/SPEC.md`
**Versión de la spec revisada:** aprobada el 2026-12-26 (sin commit todavía; RF-01 a RF-20, CA-01 a CA-30)
**Estado:** Aprobado <!-- Borrador | En revisión | Aprobado -->
<!-- 2026-12-26: aprobado por la persona, con las decisiones T-01 a T-04 de «Riesgos y decisiones pendientes»,
que aquí se citan como DT-01 a DT-04 para no confundirlas con las tareas de TASKS.md. -->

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

| Componente o archivo existente | Ruta verificada | Responsabilidad y uso previsto |
| --- | --- | --- |
| `MovementFormViewModel`, `MovementFormContent`, `MovementFormScreen` | `ui/movements/` | Alta, edición y revisión de IA de **un** movimiento de **una** familia (663 y 838 líneas). Se le añade el paso a transferencia; sus secciones privadas (monto, concepto, categoría, medio, fecha, notas) se extraen para reutilizarlas |
| `MovementPrefill`, `SuggestionReview`, `MovementSubmitResult` | `ui/movements/MovementPrefill.kt` | Valores iniciales y resultado del guardado por otra vía. Patrón del prellenado de transferencias |
| `Movement`, `MovementsRepository`, `MovementsRepositoryImpl` | `domain/movements/`, `data/movements/` | Meses cargados y su caché; `recordCreated` ya incorpora un movimiento creado por otra vía, pero siempre recuerda su medio de pago |
| `MovementDto`, `movementFailureOf` | `data/movements/MovementJson.kt` | Lectura de movimientos y traducción de errores; hoy todo `403` es `NotAllowed`, antes de mirar el código |
| `MovementsLocalDataSource` | `data/movements/` | Caché con `ignoreUnknownKeys` y campos opcionales: admite uno nuevo sin subir `schemaVersion` |
| `MovementRows`, `MovementDetailContent`, `MovementDetailViewModel` | `ui/movements/` | Filas (también las de Reportes) y detalle, con editar y eliminar |
| `MoneyInput`, `MovementValidation`, `MovementDates` | `domain/money/`, `domain/movements/` | Reglas de monto, textos y fecha: se reutilizan sin cambios |
| `CategoriesRepository`, `PaymentMethodsRepository` | `domain/` | Ya trabajan con cualquier `familyId`, no solo la activa: sirven para la otra familia |
| `Family` (`id`, `name`, `currency`) y la cabecera | `domain/header/`, `ui/main/MainViewModel.kt` | Fuente de verdad de las familias de la persona: opciones de la otra familia y su moneda |
| `AiSuggestion`, `AiSuggestionsRepository`, `AiTextViewModel`, `AiTabContent` | `domain/ai/`, `data/ai/`, `ui/ai/` | Sugerir, revisar, confirmar y pendientes. Dictar solo añade texto, así que la voz no necesita cambios propios |
| `ProposalsCalculator`, `Proposal`, `ProposalsViewModel`, `ProposalsSection` | `domain/proposals/`, `ui/ai/` | Recurrentes con los 4 meses ya descargados y descartes por clave |
| `MovementRoute`, `MainViewModel`, `MainNotice`, `MainScreen` | `ui/main/` | Rutas en memoria, avisos y montaje de pantallas |
| `CreateFinancialItemUseCase`, `UnitOfWork`, parser y `ConfirmSuggestionUseCase` | backend: `src/contexts/financial-tracking/`, `src/platform/db/`, `src/contexts/ai-assistance/` | Punto de partida de los cambios del backend; detalle en `BACKEND_GAPS.md` |

Rutas bajo `app/src/main/java/com/rocioplata/familyfinaiapp/` salvo que se indique.

**Convenciones y patrón de referencia:** capas `domain`/`data`/`ui`, DI manual en `AppContainer`, resultados tipados (los
fallos de red no se lanzan; sí `CancellationException`), época para descartar respuestas de otra sesión, contenido
stateless y una operación a la vez con el indicador fijado antes de lanzar la corrutina. Referencias: movimientos (007),
sugerencias (015) y propuestas (019).

## Solución propuesta

<!-- Explica el enfoque y sus motivos. Describe las responsabilidades y el
recorrido de datos y eventos hasta la interfaz. Usa un diagrama si aporta claridad. -->

```
«+» ─► MovementFormScreen ──«Transferencia»──► TransferFormViewModel ─► TransfersRepository ─► …/transfers
«IA» ─ texto/voz ─► AiTextViewModel ─ revisión ─┘        │                    │ dos partes o ninguna
«IA» ─ propuesta MissingTransfer ───────────────┘        │                    ▼
                                      categorías y medios de A y B   MovementsRepository (meses cargados de A y de B)
```

**1. El backend es quien garantiza «las dos partes o ninguna».** Con dos llamadas desde la app, un corte entre ambas
dejaría una familia descuadrada (RF-05). Las operaciones nuevas y su contrato están en `BACKEND_GAPS.md` (BG-01 a BG-08).

**2. Formulario propio, no más ramas en el actual.** `MovementFormViewModel` ya combina alta, edición, revisión y
recurrentes de una familia. Las transferencias tienen dos bloques de categoría y medio, sentido y otra familia, así que
van en `TransferFormViewModel` y `TransferFormContent`. Para no duplicar interfaz, las secciones del formulario actual
pasan a `MovementFormSections.kt` recibiendo valores en lugar de `MovementFormUiState`; ese paso no cambia el
comportamiento y se comprueba con los tests existentes antes de seguir.

- **Cambio de tipo (RF-01).** `MovementFormScreen` recibe las demás familias. Si hay alguna y no es una edición, un
  recibo ni un recurrente, el selector ofrece «Transferencia». Al elegirla, `MovementFormViewModel` entrega un
  `MovementDraft` (monto, concepto, fecha, notas y el lado propio) y pasa a mostrarse el formulario de transferencia. La
  vuelta aplica el borrador al formulario normal. «Gasto» equivale a la familia activa como origen e «Ingreso», como
  destino, y así se conserva su categoría.
- **`TransferFormViewModel`.** Estado: `direction`, `counterpartId`, campos comunes y dos `TransferSide` (categoría,
  etiqueta, medio, opciones, carga o error, avisos por campo). Las opciones de la otra familia se observan y refrescan al
  elegirla, y elegir otra cancela la carga anterior. «Invertir» quita categorías y etiquetas de los dos lados.
- **Medio de pago (P-10).** `TransferPaymentMethod.propose` (puro): el activo llamado «Transferencia», si no el último
  usado activo, si no ninguno. Las transferencias no actualizan el último usado.
- **Edición (RF-09).** `MovementRoute.EditTransfer(movementId, transferId)` abre el mismo formulario con las dos partes
  leídas del backend (BG-03), sin poder cambiar familias, sentido ni tipo. Envía solo lo modificado en una llamada.

**3. Los movimientos saben que son parte de una transferencia.** `Movement.transfer: TransferLink?` (id, sentido, nombre y,
si procede, id de la otra familia, `linked`, `canManage`). Las filas muestran «Transferencia a/desde <familia>» y el
detalle añade una tarjeta (RF-06). El detalle decide así: movimiento normal o separado (`linked` falso), acciones de hoy;
vinculado y gestionable, edición y eliminación de la transferencia nombrando las dos familias; no gestionable, sin
acciones y con el motivo (RF-10 a RF-12). Dashboard, presupuestos, reportes y lo destacado no cambian: siguen sumando los
movimientos de cada familia (RF-07).

**4. Texto y voz (RF-13 a RF-17).** `suggest` envía `supportsTransfers` si la persona tiene otra familia.
`AiSuggestion.transfer` trae sentido, otra familia y motivo si no se resolvió. `AiTextViewModel` abre la revisión con el
formulario de transferencia y su cabecera de sugerencia. Al fijarse la otra familia, si el lado contrario está vacío, se
rellena con la última transferencia igual (BG-06). `confirm` admite un alta normal o una transferencia, porque el tipo se
puede cambiar durante la revisión.

**5. Frecuentes (RF-08, RF-18 a RF-20).** `ProposalsCalculator` separa las transferencias: `missingRecurring` y
`recategorize` las ignoran, y `missingTransfers` agrupa las `OUT` por concepto y otra familia, con las mismas constantes de
la 019. Solo cuentan las que traen `counterpartFamilyId`, es decir, las de quien está en las dos familias. La propuesta
lleva el id de la última y «Registrar» lee sus dos partes (BG-03) para rellenar el formulario. Los presupuestos propuestos
sí las cuentan como gasto.

## Módulos y componentes afectados

<!-- Si el proyecto está modularizado, identifica los módulos afectados, sus
responsabilidades y la dirección de sus dependencias. Respeta los límites
existentes y justifica cualquier módulo o dependencia nueva. Si no está
modularizado, describe las carpetas o componentes afectados sin introducir
modularización fuera del alcance; marca la tabla de módulos como No aplica. -->

| Módulo | Existe / nuevo | Responsabilidad y cambios | Dependencias afectadas |
| --- | --- | --- | --- |
| `app` | Existente | No modularizado: todos los cambios de la app van aquí | Sin dependencias nuevas |
| Backend `financial-tracking` | Existente | Transferencias: crear, leer, editar, eliminar y proteger las rutas actuales | Consulta la pertenencia, el nombre y la moneda de las familias a `family-access` |
| Backend `ai-assistance` | Existente | Reconocer y confirmar transferencias | Consulta las familias de la persona a `family-access`; crea a través de `financial-tracking`, nunca directamente |

<!-- Distingue lo que se reutiliza, modifica o crea. Las rutas nuevas son propuestas.
Señala impacto sobre modelos, contratos o componentes compartidos. -->

| Componente o ruta | Acción | Cambio y responsabilidad | Requisito relacionado |
| --- | --- | --- | --- |
| `domain/transfers/` (`Transfer`, `NewTransfer`, `TransferChanges`, `TransferFailure`, `TransfersRepository`, `TransferPaymentMethod`) | Crear | Modelo, resultados tipados y medio propuesto | RF-03, RF-05, RF-09, RF-10 |
| `data/transfers/` (fuente remota y repositorio) | Crear | Llamadas a `…/transfers` y aplicación a los meses cargados de las dos familias | RF-05, RF-09, RF-10 |
| `domain/movements/Movement.kt` | Modificar | `transfer: TransferLink?`, nulo por defecto | RF-06, RF-11 |
| `data/movements/MovementJson.kt`, `MovementsLocalDataSource.kt` | Modificar | Leer y guardar `transfer`; códigos nuevos antes que el `403` genérico | RF-06, RF-11 |
| `MovementsRepository` | Modificar | `applyExternal` para las partes de un alta o una edición, sin recordar el medio, y `removeTransfer` para una eliminación; `changeMark` descarta respuestas de otra sesión | RF-05, RF-09, RF-10 |
| `ui/movements/MovementFormSections.kt` | Crear (extraer) | Secciones comunes a los dos formularios | RF-03 |
| `MovementFormViewModel`, `MovementFormScreen` | Modificar | «Transferencia» y paso del borrador | RF-01 |
| `ui/transfers/` (`TransferFormViewModel`, `TransferFormUiState`, `TransferFormContent`, `TransferPrefill`, `TransferTexts`) | Crear | Formulario de alta, edición, revisión y frecuente | RF-01 a RF-05, RF-09, RF-14 a RF-16, RF-20 |
| `MovementRows`, `MovementDetailContent`, `MovementDetailViewModel` | Modificar | Texto de transferencia, tarjeta, motivo y confirmación | RF-06, RF-10 a RF-12 |
| `ui/main/` (`MovementRoute`, `MainViewModel`, `MainNotice`, `MainScreen`) | Modificar | `EditTransfer`, alta desde la propuesta, aviso «Transferencia registrada en…» y familias para el formulario | RF-01, RF-05, RF-20 |
| `domain/ai/`, `data/ai/`, `AiTextViewModel`, `AiTabContent` | Modificar | Sugerencia de transferencia, confirmación y pendientes | RF-13 a RF-17 |
| `ProposalsCalculator`, `Proposal`, `ProposalsSection` | Modificar | `MissingTransfer` y exclusiones | RF-08, RF-18 a RF-20 |
| `AppContainer` | Modificar | Crear `TransfersRepository` | — |

## Datos y contratos

<!-- Completa solo lo aplicable. Si un punto no aplica, indica el motivo. -->

- **Modelos y contratos de entrada y salida:** los de `BACKEND_GAPS.md`. `NewTransfer` lleva id, sentido, otra familia, datos comunes y un `TransferSideInput` por familia. Los `toString()` no incluyen nombres de familia, conceptos ni montos.
- **Identificadores, relaciones y restricciones:** la app genera el UUID de la transferencia al abrir el formulario; al confirmar una sugerencia es el id de esta. Cada parte es un movimiento con su propio id y un `transfer_id` común.
- **Origen de los datos mostrados y transformaciones:** listados y detalle, de `MovementsRepository`. El nombre de la otra familia lo envía el backend, porque quien solo está en una no la tiene en su cabecera.
- **Persistencia, consultas y actualizaciones:** la app no guarda nada propio de las transferencias. Tras crear, editar o eliminar se aplican las dos partes que devuelve el backend a los meses cargados de cada familia; un mes sin cargar se descarga al abrirlo.
- **Convivencia entre datos locales y remotos:** igual que en movimientos: el backend manda, los cambios requieren conexión y no hay cola. `retainFamilies` y el fin de sesión ya borran lo guardado de cada familia.
- **Compatibilidad y migraciones de datos existentes:** `transfer` es opcional en `movements_cache` sin cambiar `schemaVersion`; una copia antigua se lee como movimiento normal hasta el siguiente refresco. En el backend las migraciones solo añaden. Una app anterior ve cada parte como un movimiento normal, no puede cambiarla (BG-05) y no recibe sugerencias de transferencia (BG-07).

## Estado, operaciones y errores

<!-- Cómo se implementan los comportamientos aprobados en la spec.
Referencia RF/CA y aplica las consideraciones relevantes de MOBILE_GUIDELINES.md. -->

- **Gestión del estado de interfaz y navegación:** el tipo elegido y el borrador viven en `MovementFormViewModel`; el resto, en `TransferFormViewModel`, con la clave del formulario más `-transfer-<paso>`, para que cada paso a «Transferencia» empiece desde lo ya escrito; el id de la transferencia es del formulario y no cambia. Guardar cierra la ruta con un aviso; una edición que cambia de mes cierra también el detalle, como en la 007.
- **Conservación y restauración del estado:** en los ViewModels: sobrevive a recrear y a segundo plano (CA-17). Al terminar el proceso se pierde, como en la 007.
- **Ejecución, concurrencia y cancelación de operaciones:** `compareAndSet` del indicador antes de lanzar el guardado. Mientras se guarda, el formulario no cambia. Una respuesta de otra sesión se descarta por época.
- **Errores, reintentos y prevención de duplicados:** el id se conserva mientras el formulario siga abierto, así que reintentar lo mismo devuelve la misma transferencia (CA-08).
  - Si tras un corte la persona **cambia datos** y reintenta, el backend responde `TRANSFER_ALREADY_EXISTS`: la app avisa de que ya se había registrado con los datos anteriores, refresca y cierra, para que se corrija desde el detalle.
  - Los fallos de categoría, etiqueta o medio traen `details.side` y se muestran en el bloque de esa familia, refrescando sus opciones.
  - `COUNTERPART_FAMILY_NOT_ACCESSIBLE`, `TRANSFER_NOT_MANAGEABLE` y `403` vuelven a consultar la cabecera (CA-19).
  - `TRANSFER_NOT_FOUND` informa, refresca el mes y vuelve al detalle, que ya dice que no existe y ofrece volver al listado.
- **Otras consideraciones mobile aplicables y su solución:** cada bloque es un grupo con encabezado accesible que nombra la familia; una familia deshabilitada incluye el motivo en su descripción; textos con plurales y formatos del dispositivo; áreas de 48 dp e `imePadding`, como en el formulario actual.

## Dependencias y configuración

<!-- Librerías, servicios, permisos o configuración afectados. Verifica compatibilidad
con el proyecto y justifica las incorporaciones. No agregues dependencias por defecto. -->

- Sin librerías, permisos ni configuración nuevos, en la app ni en el backend.
- El backend debe estar desplegado antes de publicar cada entrega de la app que lo usa.
- `docs/backend/api-contract.md` y `openapi.yaml` se sincronizan con el backend en cada entrega.

## Estrategia de validación

<!-- Una fila por criterio de la spec. Selecciona el método capaz de demostrarlo:
test unitario, integración, UI o prueba manual. No todos requieren todos los métodos.
Identifica tests existentes y separa los nuevos propuestos. Incluye regresiones relevantes.
Una captura aislada no demuestra persistencia ni ausencia de peticiones de red. -->

| Criterio | Método y test existente o propuesto | Entorno y datos necesarios | Evidencia prevista |
| --- | --- | --- | --- |
| CA-01 | VM: `MovementFormViewModelTest`; UI: `MovementFormContentTest` | Una y varias familias; edición, recibo y recurrente | Opción visible solo cuando corresponde |
| CA-02 | VM: `TransferFormViewModelTest`*; UI: `TransferFormContentTest`* | Familias en CLP y USD | Motivo visible e inversión correcta |
| CA-03 | VM: `TransferFormViewModelTest`* | Categorías, etiquetas y medios distintos y archivados por familia | Opciones de cada bloque |
| CA-04 | VM y UI de transferencia* | Cada campo vacío en cada lado | Aviso en su bloque y ninguna llamada |
| CA-05 | UI: `TransferFormContentTest`* | Destino elegido | Aviso presente |
| CA-06 | Backend: unitario y e2e*; app: `TransfersRepositoryImplTest`*; manual | PostgreSQL local y dos familias | Dos movimientos iguales y los dos listados actualizados |
| CA-07 | Backend: integración con fallo en la segunda parte* | PostgreSQL | Ninguna fila guardada |
| CA-08 | Backend: e2e con el mismo id, igual y distinto*; VM: doble pulsación y reintento* | PostgreSQL; `ktor-client-mock` | Una sola transferencia |
| CA-09 | Backend: ruta de listado con miembro de una sola familia*; UI de filas y detalle | Dos cuentas | Sin id ni datos de la otra familia en la respuesta |
| CA-10 | JVM: calculadoras existentes con movimientos `transfer`*; manual | Mes con presupuesto | Totales con la diferencia exacta |
| CA-11 | JVM: `ProposalsCalculatorTest` | 3 meses de transferencias | Sin recurrente ni cambio de categoría |
| CA-12 | Backend: integración con fallo intermedio*; VM y repositorio* | PostgreSQL | Las dos partes iguales siempre |
| CA-13 | Backend: unitario*; VM* | Cambio de un solo lado | El otro lado intacto |
| CA-14 | Backend: e2e*; `MovementDetailViewModelTest`, `MovementDetailContentTest` | Dos familias | Eliminadas las dos; cancelar no llama |
| CA-15 | Backend: rutas nuevas y actuales con miembro de una familia*; UI del detalle | Dos cuentas | `403`/`409` y sin acciones en la app |
| CA-16 | Backend: e2e quitando al miembro común, y volviendo a entrar tras un cambio*; VM del detalle | Dos cuentas | Solo desaparece una parte |
| CA-17 | UI: `TransferFormLifecycleTest`* con `scenario.recreate()` | Emulador | Datos conservados y confirmación |
| CA-18 | Repositorio sin conexión*; caché*; manual en modo avión | Emulador | Sin llamadas y transferencias identificadas |
| CA-19 | Backend: caso de uso*; VM* | Pertenencia retirada | Nada guardado y cabecera consultada |
| CA-20 | UI: semántica y fuente 2.0*; TalkBack manual | Emulador y teléfono | Bloques anunciados y nada cortado |
| CA-21 | Backend: listado*; UI: `MovementDetailContentTest` | Dos cuentas | Nombre y rol; «Ex-miembro» solo en la que dejó |
| CA-22 | Backend: parser con modelo falso*; `AiTextViewModelTest`; manual con IA real y dictado | Proveedor configurado; teléfono para la voz | Formulario relleno y dos partes al confirmar |
| CA-23 | Backend: parser*; manual con IA real | Frases de entrada y salida | Sentido correcto |
| CA-24 | Backend: parser, con y sin otras familias*; manual con IA real | Lista de frases de control | Gasto normal |
| CA-25 | Backend: `latest`*; VM* | Con previa, sin ella y archivada | Relleno o vacío |
| CA-26 | Backend: parser*; VM y UI* | Nombre repetido, dos familias y otra moneda | Sin elegir y con motivo |
| CA-27 | `AiSuggestionsRepositoryImplTest`, `AiTabContentTest`; backend: confirmar dos veces* | Sugerencia pendiente | Cuota, texto y una sola transferencia |
| CA-28 | JVM: `ProposalsCalculatorTest`, `ProposalsViewModelTest` | Límites: 10 %, día 8 y día 9, ya registrada, sin id de la otra familia | Propuesta solo cuando corresponde |
| CA-29 | VM*; UI: `ProposalsSection`; manual | 3 meses preparados | Formulario relleno y descarte recordado |
| CA-30 | JVM: `TransferPaymentMethodTest`*; repositorio* | Activo, renombrado, archivado | Propuesta correcta y último usado sin cambios |

Con `*`, tests nuevos; los demás archivos existen y se amplían.

**Comprobaciones de regresión:** suites completas JVM e instrumentada de la app, en especial formulario, revisión de IA, recurrentes y detalle tras extraer las secciones; en el backend, las cinco comprobaciones de su `AGENTS.md`.

**Comandos verificados para compilar y ejecutar tests:** son los que definen los dos repositorios; no se han ejecutado al planificar.

- App: `./gradlew :app:testDebugUnitTest`, `:app:assembleDebug`, `:app:lintDebug` y `:app:connectedDebugAndroidTest`.
- Backend: `npm test`, `npm run test:integration`, `npm run test:e2e`, `npm run build` y `npm run lint`.

**Pruebas en dispositivo, emulador o simulador:** emulador con el backend local, dos cuentas (`DEV_TEST*` y `DEV_TEST2*`) y tres familias, una en USD. Hace falta un teléfono real para dictar con voz y TalkBack.

**Limitaciones del entorno:** el dictado con voz real y TalkBack con voz los prueba la persona. El acierto de la IA depende del modelo: se mide con una lista de frases, no con un test automático. Los 3 meses de una frecuente se preparan registrando transferencias con fechas pasadas.

<!-- Esta sección planifica la validación. Durante la implementación, registra
en TASKS.md o en el informe de validación acordado los resultados y evidencias
reales. Distingue pruebas ejecutadas, fallidas, no ejecutadas y bloqueadas.
Compilar o tener tests en verde no sustituye revisar los criterios de la spec. -->

## Orden de implementación

<!-- Etapas y dependencias principales. El desglose ejecutable se escribe en TASKS.md.
Incluye puntos de comprobación para avanzar con cambios pequeños. -->

Tres entregas, cada una útil por sí sola y con su PR en la app; las dos primeras empiezan por el backend.

**Entrega A · A mano**

1. Backend: BG-01 a BG-05 y BG-09, con TDD, migración y documentación. Comprobación: sus cinco comandos y un recorrido e2e.
2. App, datos: contrato, `TransferLink` en movimientos y caché, `TransfersRepository`. Comprobación: tests JVM.
3. App, extracción de `MovementFormSections.kt`. Comprobación: los tests del formulario pasan **sin modificarlos**.
4. App, formulario de transferencia y paso desde «Nuevo movimiento». Comprobación: tests y alta real en el emulador.
5. App, filas, detalle, edición y eliminación. Comprobación: recorrido con dos cuentas (CA-01 a CA-21 y CA-30).

**Entrega B · Texto y voz**

6. Backend: BG-06 a BG-08 y BG-10. Comprobación: parser con modelo falso y lista de frases con la IA real.
7. App: sugerencia, revisión, confirmación y pendientes. Comprobación: CA-22 a CA-27 en el emulador.

**Entrega C · Frecuentes**

8. App: calculadora, tarjeta y alta rellena; sin backend nuevo. Comprobación: CA-11, CA-28 y CA-29.

**Cierre de cada entrega:** suites completas, `AGENTS.md`, `ROADMAP.md`, `README.md` y evidencia en `TASKS.md`. En la
entrega A, `missingRecurring` y `recategorize` ya ignoran las transferencias (RF-08), para no proponer cambios que el
backend rechazaría.

## Riesgos y decisiones pendientes

<!-- Riesgos concretos de esta solución y cómo se resolverán, sin listas genéricas.
Escribe Ninguna en las decisiones pendientes cuando estén resueltas. -->

- **Riesgos y medidas acordadas:**
  - **Una familia con nombre común** («Casa»): «compré cosas para la casa» podría parecer una transferencia. El modelo solo debe nombrar familias entre las que se mueve dinero; hay frases de control (CA-24) y el tipo se puede corregir en la revisión.
  - **Extraer las secciones del formulario** toca la pantalla más usada. Va en un paso propio, sin cambios de comportamiento.
  - **Privacidad entre familias:** el id de la otra familia solo se envía a quien está en las dos, con un test de la respuesta y no solo de la pantalla.
  - **Los eventos se publican tras la transacción**, como hoy: si falla un acumulado de Reporting, los movimientos siguen bien. La app no usa esos acumulados.
- **Decisiones pendientes:** ninguna. La persona confirmó el 2026-12-26:
  - **DT-01:** Tres entregas (a mano, texto y voz, frecuentes), en lugar de una sola al final.
  - **DT-02:** Si tras un corte de conexión se cambian los datos y se reintenta, se avisa de que ya se registró con los anteriores y se corrige desde el detalle.
  - **DT-03:** Corregir en el backend los dos hallazgos previos (BG-09, categorías de otra familia; BG-10, sugerencias ajenas), porque están en el código que se modifica.
  - **DT-04:** Ramas del backend `feat/family-transfers` (entrega A) y `feat/ai-transfers` (entrega B); su `AGENTS.md` pide que la persona confirme el nombre.

<!-- ANTES DE SOLICITAR APROBACIÓN
Comprueba que el plan cubre los requisitos, respeta las exclusiones, reutiliza
componentes verificados y permite demostrar todos los criterios de aceptación.
Resuelve dudas y marcadores pendientes. Si la spec cambió, revisa su impacto.
Tras aprobar el plan, deriva TASKS.md con IDs, dependencias, referencias a RF/CA
y comprobaciones. No marques una tarea terminada sin realizar su validación;
si está bloqueada, registra el motivo.
-->
