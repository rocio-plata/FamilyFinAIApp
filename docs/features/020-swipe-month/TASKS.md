# TASKS: Cambiar de mes deslizando

**SPEC:** `docs/features/020-swipe-month/SPEC.md` (Aprobada)
**PLAN:** `docs/features/020-swipe-month/PLAN.md` (Aprobado)

<!-- Tareas de máx. 20-30 min, en orden de dependencia. Marcar [x] solo tras
ejecutar la validación y registrar en "Evidencia" el resultado real. Si una
tarea queda bloqueada, anotar el motivo en "Evidencia". -->

Rutas relativas a `app/src/main/java/com/rocioplata/familyfinaiapp/` salvo
indicación. Los tests JVM van en `app/src/test/…` y los de UI en
`app/src/androidTest/…`, en el mismo paquete que lo que prueban. «Tests de X»
significa `./gradlew :app:testDebugUnitTest --tests "*X"`; los de UI, con
`:app:connectedDebugAndroidTest` filtrado por clase.

**Dependencias externas:** ninguna con el backend. Para las pruebas manuales, un emulador y el backend local con
movimientos y presupuestos en al menos dos meses (usuarios de prueba de `local.properties`).

**Estado (2026-12-15):** T-01 y T-02 hechas.

**Autorización:** este documento no autoriza a implementar. Cada tarea empieza cuando
la persona lo pide.

## Gesto y transición comunes

- [x] **T-01 · Decisión del gesto**
  - **Cubre:** RF-01 a RF-03 · CA-02, CA-04, CA-05 · **Depende de:** —
  - **Alcance:** `ui/common/MonthSwipe.kt` (nuevo): `MonthChangeDirection` (`Previous`, `Next`) y la función pura que,
    con desplazamiento horizontal total (px), velocidad al soltar (px/s), densidad, dirección de lectura y
    `canGoPrevious`/`canGoNext`, devuelve el sentido o nulo. Umbrales del PLAN: ≥ 64 dp, o ≥ 24 dp con ≥ 1.000 dp/s en el
    mismo sentido. Izquierda = `Next` en LTR; invertido en RTL.
  - **Validación:** tests de `MonthSwipeTest`: justo por debajo y por encima de 64 dp en ambos sentidos; gesto corto
    rápido y lento; velocidad en sentido contrario al desplazamiento; RTL; límite con `canGoNext = false`.
  - **Hecho cuando:** los tests pasan.
  - **Evidencia:** 2026-12-15. `monthSwipeDirection` y `MonthChangeDirection` en `ui/common/MonthSwipe.kt`. `MonthSwipeTest`: 7 tests, 0 fallos (sentidos, por debajo de 64 dp, gesto rápido desde 24 dp y por debajo, velocidad en sentido contrario, sin desplazamiento, RTL y límites).

- [x] **T-02 · Modificador del gesto y transición**
  - **Cubre:** RF-03 a RF-06, RF-08 · CA-05, CA-06, CA-08, CA-10 · **Depende de:** T-01
  - **Alcance:** en `ui/common/MonthSwipe.kt`: `Modifier.monthSwipe` (`pointerInput` + `detectHorizontalDragGestures` +
    `VelocityTracker`, usa T-01 y `LocalLayoutDirection`); `MonthTransition` con `rememberMonthTransition()`
    (`Animatable` de fracción y opacidad; salida 100 ms a ±25 %, `action`, entrada 200 ms; un cambio durante otro
    ejecuta el pendiente al instante; `finally` ejecuta el pendiente si se cancela); `Modifier.monthTransition`
    (`graphicsLayer`); ayudantes `LazyListScope` para ítems animados.
  - **Validación:** `assembleDebug`; los comportamientos se prueban con las pantallas (T-03 a T-06).
  - **Hecho cuando:** compila y lint no añade avisos en el archivo.
  - **Evidencia:** 2026-12-15. En `ui/common/MonthSwipe.kt`: `MonthNavigation` y `rememberMonthNavigation` (en lugar de un `MonthTransition` suelto: el mismo objeto guarda los límites y los callbacks actualizados para el gesto), `Modifier.monthSwipe`, `Modifier.monthTransition`, `monthItem` y `monthItems`. Un cambio pendiente es un objeto propio que se ejecuta una sola vez, para que el `finally` de una transición cancelada no ejecute el de la siguiente. Al cerrar la sección: `./gradlew :app:assembleDebug :app:testDebugUnitTest :app:lintDebug` correcto: 2252 tests JVM, 0 fallos, 0 errores, 0 omitidos; lint «No issues found».  - **Evidencia:** —

## Pestañas

- [ ] **T-03 · Inicio**
  - **Cubre:** RF-01 a RF-04, RF-08 · CA-01, CA-04, CA-05, CA-08, CA-10 · **Depende de:** T-02
  - **Alcance:** `dashboard/DashboardContent.kt`: `monthSwipe` en la `Column`, `monthTransition` en lo que va bajo el
    selector y callbacks de flechas y «Mes actual» envueltos (siempre hacia delante). Actualizar el KDoc.
  - **Validación:** casos nuevos en `DashboardContentTest`: `swipeRight` → una llamada a `onPreviousMonth`; `swipeLeft`
    con `canGoNext` → `onNextMonth`, sin él → nada; `swipeUp` y gesto corto → nada; dos `swipeRight` → dos llamadas;
    nuevo test con `createAndroidComposeRule` y `scenario.recreate()` tras un gesto → una sola llamada. Regresión: el
    resto de `DashboardContentTest`. Prueba rápida en el emulador para ajustar umbral y duraciones.
  - **Hecho cuando:** los tests pasan y el gesto se siente bien en el emulador.
  - **Evidencia:** —

- [ ] **T-04 · Movimientos**
  - **Cubre:** RF-01 a RF-05, RF-08 · CA-02, CA-04, CA-05, CA-07 · **Depende de:** T-02
  - **Alcance:** `movements/MovementsContent.kt`: `monthSwipe` en la `Column` raíz y `monthTransition` en una `Column`
    con los filtros y la lista; flechas envueltas.
  - **Validación:** casos nuevos en `MovementsContentTest`: izquierda y derecha; límite; `swipeUp`; deslizar sobre la
    fila de filtros con fuente grande → ningún callback de mes; tocar una fila sigue llamando a `onMovementClick`.
    Regresión: el resto de `MovementsContentTest`.
  - **Hecho cuando:** los tests pasan.
  - **Evidencia:** —

- [ ] **T-05 · Presupuestos**
  - **Cubre:** RF-01 a RF-04, RF-07, RF-08 · CA-02, CA-04, CA-09 · **Depende de:** T-02
  - **Alcance:** `budgets/BudgetsContent.kt`: `monthSwipe` en la `LazyColumn` de `BudgetsList`, ítems salvo `"month"`
    animados y callbacks envueltos; «Mes actual» hacia delante si `isPast`, hacia atrás en un mes futuro.
  - **Validación:** casos nuevos en `BudgetsContentTest`: izquierda y derecha; límite (`canGoNext = false`); con el
    formulario abierto, deslizar no llama a los callbacks. Regresión: el resto de `BudgetsContentTest` y
    `BudgetsFormsTest`.
  - **Hecho cuando:** los tests pasan.
  - **Evidencia:** —

- [ ] **T-06 · Reportes**
  - **Cubre:** RF-01 a RF-05, RF-07, RF-08 · CA-02, CA-04, CA-07, CA-09 · **Depende de:** T-02
  - **Alcance:** `reports/ReportsContent.kt`: `monthSwipe` en la `LazyColumn` principal, ítems salvo `"month"` animados,
    callbacks del mes elegido envueltos (el comparado no cambia); `AmountMovements` sin gesto.
  - **Validación:** casos nuevos en `ReportsContentTest`: izquierda y derecha; límite; deslizar sobre el gráfico → ningún
    callback de mes; con `amountList` → ningún callback. Regresión: el resto de `ReportsContentTest`.
  - **Hecho cuando:** los tests pasan.
  - **Evidencia:** —

## Cierre

- [ ] **T-07 · Prueba manual en el emulador**
  - **Cubre:** RF-01 a RF-08 · CA-01, CA-03, CA-06, CA-09, CA-10, CA-11 · **Depende de:** T-03 a T-06
  - **Alcance:** las cuatro pestañas con el backend local: gesto en ambos sentidos y en el límite; Reportes con el
    comparado sin elegir; flechas y «Mes actual» (también desde un mes futuro de Presupuestos); escala de animación a 0;
    filtros de Reportes abiertos; recrear (cambio de tema) y volver del segundo plano; gesto «atrás» desde el borde;
    fuente grande.
  - **Validación:** capturas o grabación y notas por criterio.
  - **Hecho cuando:** cada criterio tiene su resultado anotado.
  - **Evidencia:** —

- [ ] **T-08 · Suite completa y documentación**
  - **Cubre:** todos · **Depende de:** T-07
  - **Alcance:** `./gradlew :app:assembleDebug :app:testDebugUnitTest :app:lintDebug` y
    `:app:connectedDebugAndroidTest` completo; describir el gesto en `AGENTS.md` (sección de presentación y
    `ui/common/MonthSwipe.kt`) y la 020 en `docs/ROADMAP.md` con lo verificado y lo pendiente.
  - **Validación:** resultados de los comandos; revisión de que AGENTS y ROADMAP coinciden con lo implementado.
  - **Hecho cuando:** todo en verde y la documentación al día.
  - **Evidencia:** —
