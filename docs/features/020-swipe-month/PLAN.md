# PLAN: Cambiar de mes deslizando

**SPEC de referencia:** [SPEC.md](SPEC.md)
**Versión de la spec revisada:** aprobada el 2026-12-15 (RF-01 a RF-08, CA-01 a CA-11), sobre `main` en `4aafa46`
**Estado:** Aprobado <!-- Borrador | En revisión | Aprobado -->
<!-- 2026-12-15: aprobado por la persona. -->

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

Rutas bajo `app/src/main/java/com/rocioplata/familyfinaiapp/ui/`.

| Componente o archivo existente | Ruta verificada | Responsabilidad y uso previsto |
| --- | --- | --- |
| `MonthSelector` común | `common/MonthSelector.kt` | Selector de Inicio, Presupuestos y Reportes (flechas, «Mes actual», `canGoNext`). No cambia: recibe los callbacks ya envueltos. |
| `DashboardContent` | `dashboard/DashboardContent.kt` | `Column` con el selector y debajo el `when` de carga, error o contenido. Lo muestra `DashboardScreen` dentro de Inicio. |
| `MovementsContent` | `movements/MovementsContent.kt` | `Column` con su propio `MonthSelector` privado (sin «Mes actual»), `FilterRow` con `horizontalScroll` y la lista (`LazyColumn` en `ContentState`). |
| `BudgetsContent` / `BudgetsList` | `budgets/BudgetsContent.kt` | `LazyColumn` cuyo primer `item("month")` es el selector; el resto son ítems por estado. El formulario es un diálogo (`BudgetFormDialog`). |
| `ReportsContent` | `reports/ReportsContent.kt` | `LazyColumn` con `item("month")` y el resto de ítems; con `amountList` no nulo muestra `AmountMovements` sin selector. El panel de filtros es una hoja (`ReportsFilterSheet`). |
| `TrendChart` | `reports/TrendChart.kt` | Gráfico con `horizontalScroll`: debe conservar su desplazamiento (RF-05). |
| ViewModels | `dashboard/DashboardViewModel.kt`, `movements/MovementsViewModel.kt`, `budgets/BudgetsViewModel.kt`, `reports/ReportsViewModel.kt` | `previousMonth`, `nextMonth` (ignorado más allá del límite) y `goToCurrentMonth`. No cambian. |
| UI states | `BudgetsUiState.isPast`, `isCurrentMonth`, `canGoNext` en los cuatro | Bastan para decidir el sentido de «Mes actual» y el límite del gesto. |
| `DragReorder.kt` | `common/DragReorder.kt` | Precedente de gesto propio con `pointerInput` en `ui/common`. |
| Tests de UI | `androidTest/…/ui/{dashboard/DashboardContentTest, movements/MovementsContentTest, budgets/BudgetsContentTest, reports/ReportsContentTest}.kt` | Se amplían con gestos (`performTouchInput { swipeLeft() }`). |

**Convenciones y patrón de referencia:** contenido stateless que recibe estado y callbacks; el estado de UI puramente
visual (animación) vive en `remember` dentro del composable, como el desplazamiento de las listas. Compose BOM
`2026.02.01` (Animatable, `pointerInput`, `VelocityTracker` y `graphicsLayer` ya disponibles).

## Solución propuesta

<!-- Explica el enfoque y sus motivos. Describe las responsabilidades y el
recorrido de datos y eventos hasta la interfaz. Usa un diagrama si aporta claridad. -->

Todo se resuelve en la capa de presentación, sin tocar ViewModels ni datos: el gesto y la transición son un
**envoltorio de los callbacks de mes** que ya reciben los cuatro contenidos.

1. **Decisión del gesto (pura, RF-01 a RF-03):** una función sin Android que, con el desplazamiento horizontal total, la
   velocidad al soltar, la densidad, la dirección de lectura y `canGoPrevious`/`canGoNext`, devuelve `Previous`, `Next`
   o nada. Umbral propuesto: al menos 64 dp, o al menos 24 dp con una velocidad de 1.000 dp/s o más en el mismo sentido.
   Izquierda = siguiente en LTR; en RTL se invierte.
2. **Detección (`Modifier.monthSwipe`):** `pointerInput` con `detectHorizontalDragGestures` y `VelocityTracker` sobre
   el contenedor de la pestaña. Como el detector solo arranca tras superar el umbral táctil horizontal, un
   desplazamiento vertical lo toma antes la lista (`LazyColumn`/`verticalScroll`) y el mes no cambia (RF-03). Los hijos
   con `horizontalScroll` (filtros, gráfico) consumen antes el arrastre en el paso principal y el detector se cancela
   (RF-05). Diálogos, menús y hojas son ventanas aparte, así que no le llegan los toques (RF-07); la lista de un monto en
   Reportes simplemente no lleva el modificador.
3. **Transición (`MonthTransition`, RF-04, RF-06, RF-08):** estado recordado con un `Animatable` de desplazamiento
   (fracción del ancho) y opacidad. `change(direction, action)`: anima la salida (hasta ±25 % del ancho y opacidad 0,
   100 ms), llama a `action` (el callback real del ViewModel), salta al lado contrario y anima la entrada (200 ms). Si
   llega otro cambio durante una transición, el `action` pendiente se ejecuta al instante y empieza la nueva, así que
   ningún gesto se pierde (RF-06). Si la corrutina se cancela (recreación o cambio de pestaña), un `finally` ejecuta el
   `action` pendiente: un gesto completado siempre cambia el mes, y el contenido nuevo se dibuja sin desplazar (CA-10).
   Las animaciones de Compose respetan la escala de animación del sistema: con 0 la transición es inmediata (RF-04).
4. **`Modifier.monthTransition(transition)`:** `graphicsLayer` con la traslación y opacidad; se aplica solo a lo que
   está debajo del selector.
5. **Uso en cada pestaña:** cada contenido crea su `MonthTransition`, envuelve sus tres callbacks de mes (flechas, «Mes
   actual» y gesto) con `transition.change(...)` y aplica los dos modificadores:
   - **Inicio:** `monthSwipe` en la `Column` de `DashboardContent`; `monthTransition` en una `Column` que agrupa lo que
     va bajo el selector.
   - **Movimientos:** `monthSwipe` en la `Column` raíz; `monthTransition` en una `Column` con los filtros y la lista.
   - **Presupuestos y Reportes:** `monthSwipe` en la `LazyColumn`; `monthTransition` en cada ítem salvo `"month"`, con
     dos pequeños ayudantes `LazyListScope` en el archivo común para no repetirlo.
   - **Sentido de «Mes actual»:** siempre hacia delante en Inicio, Movimientos (no tiene) y Reportes, que no pasan del
     mes en curso; en Presupuestos, hacia delante si `isPast` y hacia atrás si es un mes futuro.

```
gesto / flecha / «Mes actual» → MonthTransition.change(sentido, callback)
    salida (100 ms) → callback del ViewModel → nuevo UiState → entrada (200 ms)
```

## Módulos y componentes afectados

<!-- Si el proyecto está modularizado, identifica los módulos afectados, sus
responsabilidades y la dirección de sus dependencias. Respeta los límites
existentes y justifica cualquier módulo o dependencia nueva. Si no está
modularizado, describe las carpetas o componentes afectados sin introducir
modularización fuera del alcance; marca la tabla de módulos como No aplica. -->

| Módulo | Existe / nuevo | Responsabilidad y cambios | Dependencias afectadas |
| --- | --- | --- | --- |
| No aplica | — | Un único módulo `app/`; los cambios son de `ui/`. | Ninguna |

<!-- Distingue lo que se reutiliza, modifica o crea. Las rutas nuevas son propuestas.
Señala impacto sobre modelos, contratos o componentes compartidos. -->

| Componente o ruta | Acción | Cambio y responsabilidad | Requisito relacionado |
| --- | --- | --- | --- |
| `ui/common/MonthSwipe.kt` | Crear (propuesto) | `MonthChangeDirection`, decisión pura del gesto, `Modifier.monthSwipe`, `MonthTransition` + `rememberMonthTransition`, `Modifier.monthTransition` y ayudantes `LazyListScope`. | RF-01 a RF-08 |
| `dashboard/DashboardContent.kt` | Modificar | Gesto y transición; callbacks envueltos. | RF-01 a RF-04, RF-08 |
| `movements/MovementsContent.kt` | Modificar | Ídem; los filtros quedan dentro de la zona animada y conservan su desplazamiento. | RF-01 a RF-05, RF-08 |
| `budgets/BudgetsContent.kt` | Modificar | Ídem en `BudgetsList`; sentido de «Mes actual» según `isPast`. | RF-01 a RF-04, RF-08 |
| `reports/ReportsContent.kt` | Modificar | Ídem en la lista principal; `AmountMovements` sin gesto. | RF-01 a RF-05, RF-07, RF-08 |
| `MonthSelector`, ViewModels, UI states | Reutilizar | Sin cambios. | — |
| `AGENTS.md`, `docs/ROADMAP.md` | Modificar | Describir el gesto y su archivo común; estado de la 020. | — |

## Datos y contratos

<!-- Completa solo lo aplicable. Si un punto no aplica, indica el motivo. -->

- **Modelos y contratos de entrada y salida:** no aplica; no hay datos ni llamadas nuevas.
- **Identificadores, relaciones y restricciones:** no aplica.
- **Origen de los datos mostrados y transformaciones:** los mismos UiState de hoy.
- **Persistencia, consultas y actualizaciones:** no aplica; el mes sigue viviendo en cada ViewModel.
- **Convivencia entre datos locales y remotos:** sin cambios: el mes nuevo se carga igual que con las flechas.
- **Compatibilidad y migraciones de datos existentes:** no aplica.

## Estado, operaciones y errores

<!-- Cómo se implementan los comportamientos aprobados en la spec.
Referencia RF/CA y aplica las consideraciones relevantes de MOBILE_GUIDELINES.md. -->

- **Gestión del estado de interfaz y navegación:** el mes sigue en el ViewModel; la transición es estado visual en
  `remember`. El límite del gesto se lee del UiState (`canGoNext`; anterior siempre permitido) y el ViewModel lo vuelve
  a comprobar (RF-02).
- **Conservación y restauración del estado:** al recrear, la transición vuelve a reposo (sin desplazamiento) y el
  `finally` asegura que un cambio ya iniciado llega al ViewModel (CA-10). No se guarda nada nuevo.
- **Ejecución, concurrencia y cancelación de operaciones:** la transición corre en el `rememberCoroutineScope` del
  contenido; los cambios encadenados ejecutan el pendiente antes de empezar el siguiente (RF-06). Las descargas las
  sigue lanzando el ViewModel.
- **Errores, reintentos y prevención de duplicados:** sin errores nuevos; cada gesto llama una vez al callback.
- **Otras consideraciones mobile aplicables y su solución:** accesibilidad sin cambios (las flechas siguen siendo la vía
  accesible y TalkBack usa el deslizamiento de un dedo); RTL invertido en la decisión; rendimiento: solo `graphicsLayer`,
  sin recomposición por fotograma de la animación.

## Dependencias y configuración

<!-- Librerías, servicios, permisos o configuración afectados. Verifica compatibilidad
con el proyecto y justifica las incorporaciones. No agregues dependencias por defecto. -->

- Ninguna nueva: Compose Foundation y UI del BOM actual.

## Estrategia de validación

<!-- Una fila por criterio de la spec. Selecciona el método capaz de demostrarlo:
test unitario, integración, UI o prueba manual. No todos requieren todos los métodos.
Identifica tests existentes y separa los nuevos propuestos. Incluye regresiones relevantes.
Una captura aislada no demuestra persistencia ni ausencia de peticiones de red. -->

| Criterio | Método y test existente o propuesto | Entorno y datos necesarios | Evidencia prevista |
| --- | --- | --- | --- |
| CA-01 | UI: `DashboardContentTest` (nuevo caso) desliza a la derecha y comprueba una llamada a `onPreviousMonth`; manual en emulador. | Emulador; backend local con datos en dos meses | Tests en verde; captura del mes anterior |
| CA-02 | UI: casos nuevos en `MovementsContentTest`, `BudgetsContentTest` y `ReportsContentTest` (izquierda → `onNextMonth`, derecha → `onPreviousMonth`); unitario JVM `MonthSwipeTest` de la decisión. | Emulador / JVM | Tests en verde |
| CA-03 | Sin test nuevo: el gesto llama al mismo `previousMonth`/`nextMonth` que ya cubre `ReportsViewModelTest`; manual en Reportes. | Emulador | Nota en TASKS |
| CA-04 | UI: con `canGoNext = false`, deslizar a la izquierda no llama a `onNextMonth` (las cuatro pestañas); `MonthSwipeTest`. | Emulador / JVM | Tests en verde |
| CA-05 | UI: `swipeUp` y un gesto corto no llaman a ningún callback; toque en una fila sigue abriendo su detalle; `MonthSwipeTest` para umbral y velocidad. | Emulador / JVM | Tests en verde |
| CA-06 | Manual: gesto con animaciones normales y con «Escala de animación» a 0 en opciones de desarrollador. | Emulador | Grabación o capturas a mitad de transición |
| CA-07 | UI: deslizar sobre la fila de filtros (Movimientos, con fuente grande para que desborde) y sobre el gráfico (Reportes) no llama a los callbacks. | Emulador | Tests en verde |
| CA-08 | UI: dos `swipeRight` seguidos llaman dos veces a `onPreviousMonth`. | Emulador | Test en verde |
| CA-09 | UI: Reportes con `amountList` y Presupuestos con el formulario abierto: deslizar no llama a los callbacks. | Emulador | Tests en verde |
| CA-10 | UI con `createAndroidComposeRule` y `scenario.recreate()` tras un gesto (el callback llega una vez); manual: segundo plano y vuelta. | Emulador | Test en verde; nota manual |
| CA-11 | Manual: flechas y «Mes actual» (también en un mes futuro de Presupuestos, hacia atrás); los tests existentes de flechas siguen en verde. | Emulador | Grabación; tests en verde |

**Comprobaciones de regresión:** tests existentes de las cuatro pestañas (las flechas ahora llaman al callback tras
la salida de 100 ms; el reloj de prueba la avanza solo), `ReportsContentTest` del gráfico, `MovementsContentTest` de
filtros y los de `MainScreen`.

**Comandos verificados para compilar y ejecutar tests:** `./gradlew :app:assembleDebug`,
`./gradlew :app:testDebugUnitTest`, `./gradlew :app:lintDebug` y
`./gradlew :app:connectedDebugAndroidTest -Pandroid.testInstrumentationRunnerArguments.class=…` para las clases
afectadas, más la suite completa al final.

**Pruebas en dispositivo, emulador o simulador:** las cuatro pestañas con datos reales del backend local (usuarios de
prueba de `local.properties`), con animaciones normales y desactivadas, y fuente grande.

**Limitaciones del entorno:** la sensación del gesto en un teléfono real (umbral y velocidad) y TalkBack con voz
quedan para la persona.

<!-- Esta sección planifica la validación. Durante la implementación, registra
en TASKS.md o en el informe de validación acordado los resultados y evidencias
reales. Distingue pruebas ejecutadas, fallidas, no ejecutadas y bloqueadas.
Compilar o tener tests en verde no sustituye revisar los criterios de la spec. -->

## Orden de implementación

<!-- Etapas y dependencias principales. El desglose ejecutable se escribe en TASKS.md.
Incluye puntos de comprobación para avanzar con cambios pequeños. -->

1. `MonthSwipe.kt` con la decisión pura y su test JVM; después modificador, transición y ayudantes. Comprobación:
   tests JVM y compilación.
2. Inicio (`DashboardContent`) con sus tests de UI; comprobación en el emulador antes de seguir, para ajustar umbral y
   duraciones una sola vez.
3. Movimientos, Presupuestos y Reportes, cada uno con sus tests de UI.
4. Prueba manual completa (CA-03, CA-06, CA-10, CA-11), suite completa, lint, y `AGENTS.md`/`ROADMAP.md`.

## Riesgos y decisiones pendientes

<!-- Riesgos concretos de esta solución y cómo se resolverán, sin listas genéricas.
Escribe Ninguna en las decisiones pendientes cuando estén resueltas. -->

- **Riesgos y medidas acordadas:**
  - *Conflicto con el gesto «atrás» del sistema desde el borde:* el sistema lo intercepta antes que la app, así que un
    deslizamiento desde el borde hace «atrás» como hoy; se comprueba a mano y no se añaden exclusiones salvo que moleste.
  - *Fila de filtros que no desborda:* `horizontalScroll` podría consumir el arrastre igualmente y no cambiar el mes
    sobre ella; es aceptable (RF-05) y se anota lo observado.
  - *Retraso de 100 ms al tocar las flechas:* es el precio de RF-08; si resultara molesto en el emulador, se acortará la
    salida, sin cambiar el comportamiento.
  - *Cambio encadenado en el límite:* si un segundo gesto llega antes de recomponer, el ViewModel ignora el mes no
    permitido; como mucho se ve una transición sin cambio.
- **Decisiones pendientes:** ninguna.
