# PLAN: Presupuestos

**SPEC de referencia:** `docs/features/013-budgets/SPEC.md`
**Versión de la spec revisada:** commit `39711f3` (aprobada el 2026-12-03), con la regla de moneda al copiar añadida al aprobar este plan
**Estado:** Aprobado (2026-12-03) <!-- Borrador | En revisión | Aprobado -->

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

Rutas bajo `app/src/main/java/com/rocioplata/familyfinaiapp/` salvo que se indique.

| Componente o archivo existente | Ruta verificada | Responsabilidad y uso previsto |
| --- | --- | --- |
| Pestaña «Presupuestos» | `ui/main/MainDestination.kt`, `MainScreen.kt` | Hoy muestra `TabPlaceholder`; se añade el hueco `budgetsContent`, como `movementsContent` |
| `MovementsRepository` | `domain/movements/`, `data/movements/` | Fuente del gasto por mes (`movements`, `refresh`); sin cambios |
| `CategoriesRepository`, `inDisplayOrder` | `domain/categories/` | Nombres, icono, color, archivadas y orden; sin cambios |
| `PaymentMethodsRepositoryImpl` | `data/paymentmethods/` | Patrón de repositorio con caché, época al borrar, `retainFamilies` y mutaciones sin cola |
| `CachePolicy` | `data/cache/CachePolicy.kt` | 24 h desactualizado, 7 días descartado; se reutiliza |
| `Money`, `MoneyInput`, `MoneyFormat` | `domain/money/`, `ui/movements/MoneyFormat.kt` | Monto entero, entrada y formato |
| `MovementDates` | `domain/movements/MovementDates.kt` | Mes en curso según la zona del dispositivo |
| `DashboardViewModel` | `ui/dashboard/` | Patrón para combinar repositorios por mes |
| `MonthSelector` | `ui/dashboard/DashboardContent.kt` (privado) | Selector de mes; se extrae para compartirlo |
| `AppContainer` | `AppContainer.kt` | Alta del repositorio, borrado al terminar la sesión y al perder familias |
| Exclusión de copias | `app/src/main/res/xml/backup_rules.xml`, `data_extraction_rules.xml` | Añadir la caché nueva |
| API de presupuestos | `familyFinAI-backend`, rama `feat/monthly-budgets` (`2da8479`), `docs/api-contract.md` §3.5 | Contrato que consume la app; sin merge ni prueba con la app |

**Convenciones y patrón de referencia:** capas `domain`/`data`/`ui` por funcionalidad,
DI manual, resultados tipados sin excepciones por red, `StateFlow` con
`collectAsStateWithLifecycle`, contenido stateless y una sola operación de cambio a
la vez. Referencias: medios de pago (006) para datos y dashboard (008) para cálculo.

## Solución propuesta

<!-- Explica el enfoque y sus motivos. Describe las responsabilidades y el
recorrido de datos y eventos hasta la interfaz. Usa un diagrama si aporta claridad. -->

```
BudgetsContent (stateless)
      ^ BudgetsUiState        | acciones
BudgetsViewModel  <---------- +
  |-- BudgetsRepository     (límites: backend + caché)
  |-- MovementsRepository   (gasto del mes)
  |-- CategoriesRepository  (nombre, color, orden, archivadas)
  `-- BudgetCalculator      (puro: filas, estados, resumen, «Sin presupuesto»)
```

- El backend solo aporta presupuestos; lo gastado se calcula con los movimientos del
  mes (RF-10), así que registrar, editar o eliminar un gasto se refleja al instante.
- `BudgetCalculator` devuelve, con aritmética entera:
  - una fila por presupuesto (gastado, restante, fracción de la barra y estado:
    excedido si gastado > límite; cerca si gastado × 100 ≥ límite × 80; si no, dentro);
  - el bloque «Sin presupuesto» (RF-12);
  - el resumen (RF-07).
- Un presupuesto cuya categoría no está en la lista no se muestra ni suma (el backend
  lo elimina al borrar la categoría). Un gasto de una categoría desconocida cuenta en
  los totales sin fila, como en el dashboard.
- Reglas de mes (RF-08, RF-11), en dominio: editable si el mes ≥ mes en curso;
  navegable hasta mes en curso + 12. Se comprueban también al guardar, no solo al
  mostrar, porque el backend no las impone.
- Copiar (RF-04) se ofrece si el mes es editable, está vacío y el anterior tiene
  presupuestos; por eso se cargan el mes mostrado y el anterior.
- Crear y cambiar se hacen en un diálogo; «Quitar» está en el de cambio, con
  confirmación. El campo de monto admite un solo número (sin sumas ni restas).

## Módulos y componentes afectados

<!-- Si el proyecto está modularizado, identifica los módulos afectados, sus
responsabilidades y la dirección de sus dependencias. Respeta los límites
existentes y justifica cualquier módulo o dependencia nueva. Si no está
modularizado, describe las carpetas o componentes afectados sin introducir
modularización fuera del alcance; marca la tabla de módulos como No aplica. -->

| Módulo | Existe / nuevo | Responsabilidad y cambios | Dependencias afectadas |
| --- | --- | --- | --- |
| `app` | Existente | No modularizado; todos los cambios van aquí | Sin dependencias nuevas |

| Componente o ruta | Acción | Cambio y responsabilidad | Requisito relacionado |
| --- | --- | --- | --- |
| `domain/budgets/Budget.kt`, `BudgetFailure.kt`, `BudgetsRepository.kt` | Crear | Modelo, fallos tipados y contrato | RF-01 a RF-05 |
| `domain/budgets/BudgetCalculator.kt`, `BudgetMonths.kt` | Crear | Cálculo y reglas de mes | RF-06 a RF-08, RF-10 a RF-12 |
| `data/budgets/BudgetsRemoteDataSource.kt`, `BudgetsLocalDataSource.kt`, `BudgetsRepositoryImpl.kt` | Crear | API, caché y repositorio | RF-02 a RF-05 |
| `ui/budgets/` (`Screen`, `Content`, `ViewModel`, `UiState`, `Texts`, `BudgetFormDialog`) | Crear | Pantalla, estados y formulario | RF-01 a RF-12 |
| `ui/common/MonthSelector.kt` | Crear (extraer) | Selector compartido; el dashboard conserva textos y `testTag` | RF-08 |
| `ui/dashboard/DashboardContent.kt` | Modificar | Usar el selector extraído | RF-08 |
| `ui/main/MainScreen.kt` | Modificar | Hueco `budgetsContent` | RF-01 |
| `AppContainer.kt` | Modificar | Repositorio, `clear`, `retainFamilies`, `budgets_cache` | Sesión |
| `res/xml/backup_rules.xml`, `data_extraction_rules.xml` | Modificar | Excluir `budgets_cache` | Privacidad |
| `res/values/strings.xml` | Modificar | Textos | RF-01 a RF-12 |
| `docs/backend/api-contract.md`, `openapi.yaml` | Modificar | Copiar la sección de presupuestos nueva | Contrato |
| `AGENTS.md`, `docs/ROADMAP.md`, `README.md` | Modificar | Documentación al cerrar | — |

## Datos y contratos

<!-- Completa solo lo aplicable. Si un punto no aplica, indica el motivo. -->

- **Modelos y contratos de entrada y salida:** `Budget(id, categoryId, month: YearMonth,
  limit: Money)`. Rutas bajo `/families/:familyId`:

  | Operación | Ruta | Cuerpo | Respuesta |
  | --- | --- | --- | --- |
  | Listar | `GET /budgets?period=YYYY-MM` (siempre con `period`) | — | lista |
  | Crear | `POST /budgets` | `categoryId`, `period`, `amount`, `currency` | 201 |
  | Cambiar | `PATCH /budgets/:id` | `amount`, `currency` | 200 |
  | Quitar | `DELETE /budgets/:id` (sin `Content-Type`) | — | 204 |
  | Copiar | `POST /budgets/copy-previous` | `period` | 201: `budgets`, `omittedArchivedCount` |

- **Identificadores, relaciones y restricciones:** un presupuesto por familia,
  categoría y mes; monto ≥ 1; la moneda enviada es la de la familia.
- **Origen de los datos mostrados y transformaciones:** límites del repositorio nuevo;
  gasto de `MovementsRepository`; categorías de `CategoriesRepository`.
- **Persistencia, consultas y actualizaciones:** `budgets_cache` (DataStore), una clave
  `budgets_<familia>_<yyyy-MM>`, `schemaVersion = 1`, con `userId` y `savedAt`. Cada
  cambio correcto se aplica a memoria y caché conservando `savedAt`.
- **Convivencia entre datos locales y remotos:** el backend manda; la caché solo sirve
  para leer, con `CachePolicy`.
- **Compatibilidad y migraciones de datos existentes:** la app no tenía datos de
  presupuestos. En el backend, la migración `0016` convierte las configuraciones
  anteriores.

## Estado, operaciones y errores

<!-- Cómo se implementan los comportamientos aprobados en la spec.
Referencia RF/CA y aplica las consideraciones relevantes de MOBILE_GUIDELINES.md. -->

- **Gestión del estado de interfaz y navegación:** `BudgetsViewModel` con clave
  `main-<generación>-budgets-<familia>-<activeFamilyInstance>-<moneda>`. Lista:
  `Loading`, `Content` (también vacía), `Error`. Sin rutas nuevas.
- **Conservación y restauración del estado:** mes, diálogo, texto escrito y
  confirmación viven en el ViewModel (sobreviven a recrear la pantalla y a cambiar de
  pestaña); nada se guarda al terminar el proceso. El mes es independiente de
  Movimientos y del dashboard.
- **Ejecución, concurrencia y cancelación de operaciones:** una sola operación de
  cambio a la vez, con el indicador fijado antes de lanzar la corrutina; un refresco
  por familia y mes; `CancellationException` se relanza. Se refresca al abrir, en
  `ON_START` y al recuperar la conexión.
- **Errores, reintentos y prevención de duplicados:**

  | Código o situación | Respuesta de la app |
  | --- | --- |
  | Sin conexión | `Offline` sin llamar al backend; se conserva lo escrito |
  | `BUDGETING.DUPLICATE_BUDGET`, `BUDGET_PERIOD_NOT_EMPTY`, `NO_BUDGETS_TO_COPY` | Avisar, cerrar y refrescar (cubre el reintento tras una red incierta) |
  | `BUDGETING.BUDGET_NOT_FOUND` | «Ese presupuesto ya no existe» y refrescar |
  | `FINANCIAL_TRACKING.CATEGORY_NOT_ACTIVE`, `CATEGORY_NOT_FOUND` (también `FINANCIAL.*`) | Avisar y refrescar categorías |
  | `SHARED.CURRENCY_MISMATCH` al crear o cambiar | Avisar y volver a consultar la cabecera |
  | `SHARED.CURRENCY_MISMATCH` al copiar | «No se puede copiar: el mes anterior usa otra moneda» |
  | Rechazo por pertenencia o rol | `onInsufficientRole` |
  | Mes que pasó a ser pasado con el diálogo abierto | No se envía; aviso |
  | Copia con `omittedArchivedCount` > 0 (incluida lista vacía) | Aviso con la cantidad omitida |

- **Otras consideraciones mobile aplicables y su solución:** cada fila fusiona su
  semántica (categoría, límite, gastado, restante, estado); el estado lleva texto además
  de color (`DESIGN.md`: ámbar de aviso); áreas de 48 dp; diálogo con `imePadding`;
  lista perezosa. Moneda nula: sin crear, copiar ni cambiar. Si en un mes los montos
  de movimientos y presupuestos tienen monedas distintas, se muestra error, como el
  dashboard con monedas mezcladas.

## Dependencias y configuración

<!-- Librerías, servicios, permisos o configuración afectados. Verifica compatibilidad
con el proyecto y justifica las incorporaciones. No agregues dependencias por defecto. -->

- Sin librerías, permisos ni configuración nuevos.
- Para probar en local: backend en `feat/monthly-budgets`, migración `0016` aplicada
  (`npm run db:migrate`) y `scripts/dev-reverse.sh`.
- No publicar la app antes de que esa rama del backend esté en `main` y desplegada.

## Estrategia de validación

<!-- Una fila por criterio de la spec. Selecciona el método capaz de demostrarlo:
test unitario, integración, UI o prueba manual. No todos requieren todos los métodos.
Identifica tests existentes y separa los nuevos propuestos. Incluye regresiones relevantes.
Una captura aislada no demuestra persistencia ni ausencia de peticiones de red. -->

| Criterio | Método y test existente o propuesto | Entorno y datos necesarios | Evidencia prevista |
| --- | --- | --- | --- |
| CA-01 | `BudgetCalculatorTest`, `BudgetsViewModelTest`, `BudgetsContentTest` | Emulador | Resultado registrado en `TASKS.md` |
| CA-02 | `BudgetsRemoteDataSourceTest`, `BudgetsRepositoryImplTest`, `BudgetsViewModelTest`; manual | Emulador y backend local | Resultado registrado en `TASKS.md` |
| CA-03 | `BudgetsRepositoryImplTest`, `BudgetsViewModelTest`; manual revisando meses vecinos | Emulador y backend local | Resultado registrado en `TASKS.md` |
| CA-04 | `BudgetsViewModelTest` (cuándo se ofrece, omitidas), data source; manual | Emulador y backend local | Resultado registrado en `TASKS.md` |
| CA-05 | `BudgetsViewModelTest`, `BudgetsContentTest` (confirmación); manual recreando | Emulador y backend local | Resultado registrado en `TASKS.md` |
| CA-06 | `BudgetCalculatorTest` (79, 80, 100 y >100 %); `BudgetsContentTest` (texto) | Emulador | Resultado registrado en `TASKS.md` |
| CA-07 | `BudgetCalculatorTest` con el ejemplo de la SPEC | JVM | Resultado registrado en `TASKS.md` |
| CA-08 | `BudgetMonthsTest`, `BudgetsViewModelTest` con reloj fijo; manual | Emulador y backend local | Resultado registrado en `TASKS.md` |
| CA-09 | Manual con una cuenta Integrante (`DEV_TEST2*`) | Emulador y backend local | Resultado registrado en `TASKS.md` |
| CA-10 | `BudgetsViewModelTest` con el repositorio falso de movimientos; manual moviendo la fecha de mes | Emulador y backend local | Resultado registrado en `TASKS.md` |
| CA-11 | `BudgetsViewModelTest`, `BudgetsContentTest` | Emulador | Resultado registrado en `TASKS.md` |
| CA-12 | `BudgetCalculatorTest`, `BudgetsContentTest`; manual | Emulador y backend local | Resultado registrado en `TASKS.md` |
| CA-13 | `BudgetsRepositoryImplTest`; manual en modo avión | Emulador y backend local | Resultado registrado en `TASKS.md` |
| CA-14 | `BudgetsContentTest` (semántica); manual con TalkBack y fuente máxima | Emulador y backend local | Resultado registrado en `TASKS.md` |

**Comprobaciones de regresión:** dashboard (selector de mes extraído: `DashboardContent`
y sus tests), `MainScreenTest` (pestañas), fin de sesión y pérdida de familia, y
eliminar un movimiento de una categoría con presupuesto (BG-02).

**Comandos verificados para compilar y ejecutar tests:** los de `AGENTS.md`:
`./gradlew :app:assembleDebug`, `:app:testDebugUnitTest`, `:app:lintDebug` y
`:app:connectedDebugAndroidTest`. No se han ejecutado en esta etapa.

**Pruebas en dispositivo, emulador o simulador:** emulador con backend local y dos
cuentas (Propietario e Integrante). No hace falta hardware real.

**Limitaciones del entorno:** los meses pasados con presupuestos no se pueden crear
desde la app; habrá que prepararlos con peticiones al backend local. TalkBack con voz
requiere comprobación manual de la persona.

## Orden de implementación

<!-- Etapas y dependencias principales. El desglose ejecutable se escribe en TASKS.md.
Incluye puntos de comprobación para avanzar con cambios pequeños. -->

1. Dominio (modelo, reglas de mes y calculadora) con tests JVM.
2. Datos (API, caché, repositorio) y alta en `AppContainer`, con tests.
3. Selector de mes compartido; verificar que el dashboard no cambia.
4. Pantalla de consulta: lista, resumen, «Sin presupuesto», meses y estados.
5. Crear, cambiar y quitar.
6. Copiar el mes anterior.
7. Tests de UI, prueba de extremo a extremo con el backend local y documentación.

## Riesgos y decisiones pendientes

<!-- Riesgos concretos de esta solución y cómo se resolverán, sin listas genéricas.
Escribe Ninguna en las decisiones pendientes cuando estén resueltas. -->

- **Riesgos y medidas acordadas:**
  - El backend nuevo no está en `main` ni probado con la app: probar la capa de datos
    contra el backend local al terminar la etapa 2.
  - Extraer el selector toca el dashboard: etapa separada con sus tests.
  - Meses pasados editables por otros clientes: la regla solo la impone la app
    (aceptado como límite; se anota en `BACKEND_GAPS.md` si se quiere cambiar).
  - Un Propietario puede cambiar la moneda con presupuestos pasados en la anterior:
    se muestran en su moneda original.
  - El aviso de moneda bloqueada de «Mi familia» dice «presupuestos activos»; ahora
    se refiere a los del mes en curso y futuros. No se cambia el texto.
- **Decisiones pendientes:** Ninguna. Copiar desde un mes en otra moneda: se ofrece
  el botón y al fallar se avisa (confirmado el 2026-12-03; está en la SPEC).
