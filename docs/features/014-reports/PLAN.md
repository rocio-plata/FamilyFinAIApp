# PLAN: Reportes

**SPEC de referencia:** `docs/features/014-reports/SPEC.md`
**Versión de la spec revisada:** aprobada el 2026-12-04 (aún sin commit)
**Estado:** Aprobado (2026-12-04) <!-- Borrador | En revisión | Aprobado -->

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
| Pestaña «Reportes» | `ui/main/MainDestination.kt`, `MainScreen.kt` | Hoy muestra `TabPlaceholder`; se añade el hueco `reportsContent`, como `budgetsContent` |
| `MovementsRepository` | `domain/movements/`, `data/movements/` | `movements` y `refresh` por familia y mes, con caché y `CachePolicy`; sin cambios |
| `movement(familia, id)` | `MovementsRepositoryImpl` | El detalle busca en los meses cargados, así que sirve para un movimiento abierto desde Reportes |
| Categorías, medios de pago, miembros | sus repositorios | Nombres, iconos, colores, etiquetas, archivados y «quién registró»; sin cambios |
| `DashboardCalculator.comparison` | `domain/dashboard/` | Regla de variación, redondeo y favorable/desfavorable; se extrae lo común |
| `MonthSelector` | `ui/common/MonthSelector.kt` | Selector del mes del reporte y del comparado |
| Filas y grupos por día | `ui/movements/MovementsContent.kt`, `MovementsViewModel.kt` (privados) | Se extraen para la lista de un monto |
| Rutas de movimiento | `ui/main/MainViewModel.kt` | `openMovementDetail` abre el detalle desde cualquier pestaña |
| `DonutChart` | `ui/dashboard/DonutChart.kt` | Precedente de gráfico con `Canvas`, sin librería |

**Convenciones y patrón de referencia:** capas `domain`/`ui`, DI manual, `StateFlow`
con `collectAsStateWithLifecycle`, contenido stateless. Referencia: `DashboardViewModel`.

## Solución propuesta

<!-- Explica el enfoque y sus motivos. Describe las responsabilidades y el
recorrido de datos y eventos hasta la interfaz. Usa un diagrama si aporta claridad. -->

```
ReportsContent (stateless)
      ^ ReportsUiState        | acciones
ReportsViewModel  <---------- +
  |-- MovementsRepository   (mes elegido, comparado y 6 o 12 del gráfico)
  |-- Categories / PaymentMethods / FamilyMembers repositories
  `-- ReportCalculator      (puro: filtros, grupos, totales, comparación, serie)
```

- Sin endpoints, caché ni repositorios nuevos: cada mes sale de
  `MovementsRepository`, por lo que las cifras coinciden con «Movimientos» (CA-01,
  CA-09) y el modo sin conexión es el ya existente (CA-10).
- `ReportCalculator`, sin `Double`:
  - filtra por categorías, etiquetas y medios (O dentro de un filtro, Y entre ellos),
    con «Sin etiqueta» y «Sin medio de pago» como un valor más cada uno;
  - agrupa y ordena por monto descendente y nombre; porcentaje con 1 decimal
    `HALF_UP`;
  - incluye un grupo si tiene monto en el mes elegido completo o en el tramo
    comparado;
  - compara recortando ambos meses al día de hoy si alguno es el en curso;
  - da un valor por mes para el gráfico, o «sin datos».
- Un id que no está en su catálogo se agrupa como «No disponible» (categoría,
  etiqueta o medio), para que los grupos siempre sumen el total (CA-03).
- La lista de un monto es un estado dentro de la pestaña (no una ruta de
  `MainViewModel`): recibe el mismo filtro y grupo, con lo que suma lo mismo
  (CA-05). El detalle usa la ruta existente.
- El mes comparado «sigue» al anterior del elegido hasta que se escoge otro; si el
  escogido coincide con el mes elegido, vuelve a seguir al anterior.
- El gráfico es de barras, una por mes, dibujado con `Canvas`, con el valor de cada
  mes disponible como texto (CA-08).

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
| `domain/reports/ReportModels.kt`, `ReportCalculator.kt` | Crear | Filtros, grupos, comparación y serie | RF-01, RF-03 a RF-07 |
| `domain/money/Variation.kt` | Crear (extraer) | Porcentaje, dirección y resultado de una variación | RF-06 |
| `domain/dashboard/` | Modificar | Usar la variación extraída, sin cambiar su comportamiento | RF-06 |
| `ui/reports/` (`Screen`, `Content`, `ViewModel`, `UiState`, `Texts`, `FilterSheet`, `TrendChart`, `AmountMovements`) | Crear | Pantalla, filtros, gráfico y lista de un monto | RF-01 a RF-07 |
| `ui/movements/MovementRows.kt` | Crear (extraer) | Filas, grupos por día y su construcción, compartidos | RF-05 |
| `ui/movements/MovementsContent.kt`, `MovementsViewModel.kt` | Modificar | Usar lo extraído | RF-05 |
| `ui/main/MainScreen.kt` | Modificar | Hueco `reportsContent` | RF-01 |
| `res/values/strings.xml` | Modificar | Textos | RF-01 a RF-07 |
| `AGENTS.md`, `docs/ROADMAP.md`, `README.md` | Modificar | Documentación al cerrar | — |

`AppContainer`, las reglas de copia de seguridad y la capa de datos no cambian.

<!-- Distingue lo que se reutiliza, modifica o crea. Las rutas nuevas son propuestas.
Señala impacto sobre modelos, contratos o componentes compartidos. -->
## Datos y contratos

<!-- Completa solo lo aplicable. Si un punto no aplica, indica el motivo. -->

- **Modelos y contratos de entrada y salida:** `ReportQuery` (tipo, agrupación,
  filtros), `ReportGroup` (clave, monto, porcentaje, comparación), `TrendPoint`
  (mes, monto o sin datos, parcial). Sin contratos remotos nuevos.
- **Identificadores, relaciones y restricciones:** los grupos y filtros usan ids; una
  etiqueta pertenece a su categoría.
- **Origen de los datos mostrados y transformaciones:** movimientos por mes y
  catálogos de los repositorios; todo lo demás se deriva en memoria.
- **Persistencia, consultas y actualizaciones:** nada nuevo. Cada mes se pide con
  `GET …/items?from&to` y se guarda en `movements_cache` como hoy.
- **Convivencia entre datos locales y remotos:** la de `MovementsRepository`.
- **Compatibilidad y migraciones de datos existentes:** no aplica.

## Estado, operaciones y errores

<!-- Cómo se implementan los comportamientos aprobados en la spec.
Referencia RF/CA y aplica las consideraciones relevantes de MOBILE_GUIDELINES.md. -->

- **Gestión del estado de interfaz y navegación:** `ReportsViewModel` con clave
  `main-<generación>-reports-<familia>-<activeFamilyInstance>-<moneda>`. Desglose:
  `Loading`, `Content` (vacío o sin coincidencias incluidos), `Error`. Atrás cierra,
  por orden, el selector de filtros o la lista del monto.
- **Conservación y restauración del estado:** mes, tipo, agrupación, filtros, mes
  comparado, rango, monto abierto y posición de desplazamiento viven en el ViewModel:
  sobreviven a rotar, a cambiar de pestaña y a abrir un detalle (la pantalla sale de
  la composición, así que no basta `rememberSaveable`). No se guarda en disco.
- **Ejecución, concurrencia y cancelación de operaciones:** se refrescan el mes
  elegido, el comparado y los del gráfico al abrir la pestaña, en `ON_START`, al
  recuperar conexión y al cambiar de mes o rango. Un refresco por mes a la vez y como
  máximo 3 simultáneos, primero el elegido y el comparado.
  `CancellationException` se relanza.
- **Errores, reintentos y prevención de duplicados:**

  | Situación | Respuesta |
  | --- | --- |
  | Mes elegido sin datos y refresco fallido | Estado de error con «Reintentar» |
  | Mes comparado sin datos | El desglose se ve; se indica que no hay con qué comparar y «Reintentar» |
  | Mes del gráfico sin datos | Marcado «sin datos», no 0 |
  | Categorías o medios sin datos | Error con «Reintentar» (sin ellos no se puede agrupar) |
  | Miembros sin datos | La lista omite quién registró, como «Movimientos» |
  | Mes elegido con varias monedas | Error, como el dashboard |
  | Mes comparado o del gráfico en otra moneda | Ese dato se marca como no comparable |
  | Rechazo por pertenencia | `onInsufficientRole` |

  Solo hay lecturas: no hay envíos que duplicar.
- **Otras consideraciones mobile aplicables y su solución:** lista perezosa; cada fila
  fusiona su semántica (grupo, monto, porcentaje, variación); la variación lleva signo
  y texto además de color; filtros en una hoja inferior con casillas y «Quitar
  filtros»; los filtros activos se ven como fichas; el gráfico se desplaza en
  horizontal si 12 meses no caben.

## Dependencias y configuración

<!-- Librerías, servicios, permisos o configuración afectados. Verifica compatibilidad
con el proyecto y justifica las incorporaciones. No agregues dependencias por defecto. -->

- Sin librerías, permisos ni configuración nuevos.
- Prueba local: backend local y `scripts/dev-reverse.sh`.

## Estrategia de validación

<!-- Una fila por criterio de la spec. Selecciona el método capaz de demostrarlo:
test unitario, integración, UI o prueba manual. No todos requieren todos los métodos.
Identifica tests existentes y separa los nuevos propuestos. Incluye regresiones relevantes.
Una captura aislada no demuestra persistencia ni ausencia de peticiones de red. -->

| Criterio | Método y test existente o propuesto | Entorno y datos necesarios | Evidencia prevista |
| --- | --- | --- | --- |
| CA-01 | `ReportCalculatorTest`, `ReportsViewModelTest`; manual contra «Movimientos» | Emulador y backend local | Resultado registrado en `TASKS.md` |
| CA-02 | `ReportsViewModelTest` con reloj fijo; manual cambiando de pestaña | Emulador y backend local | Resultado registrado en `TASKS.md` |
| CA-03 | `ReportCalculatorTest` (suma = total, «Sin …», «No disponible») | JVM y emulador | Resultado registrado en `TASKS.md` |
| CA-04 | `ReportCalculatorTest`, `ReportsViewModelTest` (poda de filtros), `ReportsContentTest` | JVM y emulador | Resultado registrado en `TASKS.md` |
| CA-05 | `ReportsViewModelTest`, `ReportsContentTest`; manual con detalle y regreso | Emulador y backend local | Resultado registrado en `TASKS.md` |
| CA-06 | `ReportCalculatorTest` (grupos exclusivos, base 0, sin cambio) | JVM y emulador | Resultado registrado en `TASKS.md` |
| CA-07 | `ReportCalculatorTest` y `ReportsViewModelTest` con reloj fijo | JVM y emulador | Resultado registrado en `TASKS.md` |
| CA-08 | `ReportCalculatorTest`, `ReportsViewModelTest`, `ReportsContentTest` | JVM y emulador | Resultado registrado en `TASKS.md` |
| CA-09 | `ReportsViewModelTest` con repositorio falso; manual editando y eliminando | Emulador y backend local | Resultado registrado en `TASKS.md` |
| CA-10 | `ReportsViewModelTest` con fallos por mes; manual en modo avión | Emulador y backend local | Resultado registrado en `TASKS.md` |
| CA-11 | `ReportsViewModelTest`; manual rotando y cambiando de familia | Emulador y backend local | Resultado registrado en `TASKS.md` |
| CA-12 | `ReportsContentTest` (semántica); manual con TalkBack y fuente máxima | Emulador y backend local | Resultado registrado en `TASKS.md` |

**Comprobaciones de regresión:** `MovementsViewModelTest` y `MovementsContentTest`
(filas extraídas), `MonthComparisonTest` y `DashboardViewModelTest` (variación
extraída), `MainScreenTest` y `MainScreenBehaviorTest` (pestaña «Reportes»).

**Comandos verificados para compilar y ejecutar tests:** los de `AGENTS.md`:
`./gradlew :app:assembleDebug`, `:app:testDebugUnitTest`, `:app:lintDebug` y
`:app:connectedDebugAndroidTest`. No se han ejecutado en esta etapa.

**Pruebas en dispositivo, emulador o simulador:** emulador con backend local y datos
en varios meses. No hace falta hardware real.

**Limitaciones del entorno:** TalkBack con voz requiere comprobación de la persona.

<!-- Esta sección planifica la validación. Durante la implementación, registra
en TASKS.md o en el informe de validación acordado los resultados y evidencias
reales. Distingue pruebas ejecutadas, fallidas, no ejecutadas y bloqueadas.
Compilar o tener tests en verde no sustituye revisar los criterios de la spec. -->
## Orden de implementación

<!-- Etapas y dependencias principales. El desglose ejecutable se escribe en TASKS.md.
Incluye puntos de comprobación para avanzar con cambios pequeños. -->

1. Variación compartida y filas de movimientos extraídas; tests existentes en verde.
2. `ReportCalculator` y modelos, con tests JVM.
3. `ReportsViewModel`: mes, tipo, agrupación y carga de meses.
4. Pantalla del desglose y conexión con la pestaña.
5. Filtros.
6. Lista de un monto y detalle.
7. Comparación.
8. Gráfico.
9. Tests de UI, prueba de extremo a extremo y documentación.

## Riesgos y decisiones pendientes

<!-- Riesgos concretos de esta solución y cómo se resolverán, sin listas genéricas.
Escribe Ninguna en las decisiones pendientes cuando estén resueltas. -->

- **Riesgos y medidas acordadas:**
  - Hasta 14 meses por refresco (elegido, comparado y 12), repetido al volver a la
    pestaña: máximo 3 a la vez y el desglose no espera al gráfico. Si se nota en las
    pruebas, se revisará la frecuencia.
  - El listado de movimientos no pagina (I2 del contrato): meses muy grandes pesan
    más; límite aceptado.
  - La copia se descarta a los 7 días: sin conexión, el gráfico puede tener huecos.
  - Extraer filas y variación toca Movimientos e Inicio: etapa separada con sus tests.
- **Decisiones pendientes:** Ninguna. Se aprueban con el plan: gráfico de barras,
  desglose como lista con porcentajes (sin gráfico circular, que ya está en Inicio) y
  el grupo «No disponible».

<!-- ANTES DE SOLICITAR APROBACIÓN
Comprueba que el plan cubre los requisitos, respeta las exclusiones, reutiliza
componentes verificados y permite demostrar todos los criterios de aceptación.
Resuelve dudas y marcadores pendientes. Si la spec cambió, revisa su impacto.
Tras aprobar el plan, deriva TASKS.md con IDs, dependencias, referencias a RF/CA
y comprobaciones. No marques una tarea terminada sin realizar su validación;
si está bloqueada, registra el motivo.
-->
