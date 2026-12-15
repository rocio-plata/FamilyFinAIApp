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

**Estado (2026-12-15):** T-01 a T-08 hechas. Sin verificar: la sensación del gesto en un teléfono real y TalkBack con voz (los prueba la persona). El fallo anterior a la 020 en `AiTextContentTest` (ver T-08) quedó corregido en el test.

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

- [x] **T-03 · Inicio**
  - **Cubre:** RF-01 a RF-04, RF-08 · CA-01, CA-04, CA-05, CA-08, CA-10 · **Depende de:** T-02
  - **Alcance:** `dashboard/DashboardContent.kt`: `monthSwipe` en la `Column`, `monthTransition` en lo que va bajo el
    selector y callbacks de flechas y «Mes actual» envueltos (siempre hacia delante). Actualizar el KDoc.
  - **Validación:** casos nuevos en `DashboardContentTest`: `swipeRight` → una llamada a `onPreviousMonth`; `swipeLeft`
    con `canGoNext` → `onNextMonth`, sin él → nada; `swipeUp` y gesto corto → nada; dos `swipeRight` → dos llamadas;
    nuevo test con `createAndroidComposeRule` y `scenario.recreate()` tras un gesto → una sola llamada. Regresión: el
    resto de `DashboardContentTest`. Prueba rápida en el emulador para ajustar umbral y duraciones.
  - **Hecho cuando:** los tests pasan y el gesto se siente bien en el emulador.
  - **Evidencia:** 2026-12-15. `DashboardContent`: `rememberMonthNavigation`, `monthSwipe` en la `Column` y `monthTransition` en una `Column` interior con lo que va bajo el selector; «Mes actual» siempre hacia delante. `DashboardContentTest`: 5 tests nuevos (derecha → anterior e izquierda → siguiente, límite, gesto corto y desplazamiento vertical sin cambio, dos gestos → dos meses, tocar una categoría sigue funcionando); dos tests existentes de flechas y «Mes actual» esperan ahora la transición (`waitForIdle`) porque el callback llega tras la salida (RF-08). `DashboardSwipeLifecycleTest` (nuevo): gesto interrumpido al recrear la actividad → una llamada; gesto terminado no se repite al recrear. En el emulador con el backend local: diciembre → deslizar a la derecha → noviembre; gesto corto de ~40 dp sin cambio; deslizar a la izquierda tras desplazar en vertical → diciembre; en diciembre (mes en curso) deslizar a la izquierda no cambia. Umbral y duraciones del PLAN sin ajustes. Al cerrar la sección: `./gradlew :app:assembleDebug :app:testDebugUnitTest :app:lintDebug` correcto (2252 tests JVM, 0 fallos; lint «No issues found») y las seis clases de UI afectadas juntas en `Pixel_9` (API 37): 153 tests, 0 fallos.

- [x] **T-04 · Movimientos**
  - **Cubre:** RF-01 a RF-05, RF-08 · CA-02, CA-04, CA-05, CA-07 · **Depende de:** T-02
  - **Alcance:** `movements/MovementsContent.kt`: `monthSwipe` en la `Column` raíz y `monthTransition` en una `Column`
    con los filtros y la lista; flechas envueltas.
  - **Validación:** casos nuevos en `MovementsContentTest`: izquierda y derecha; límite; `swipeUp`; deslizar sobre la
    fila de filtros con fuente grande → ningún callback de mes; tocar una fila sigue llamando a `onMovementClick`.
    Regresión: el resto de `MovementsContentTest`.
  - **Hecho cuando:** los tests pasan.
  - **Evidencia:** 2026-12-15. `MovementsContent`: gesto en la `Column` raíz y transición en una `Column` con filtros y lista. `MovementsContentTest`: 5 tests nuevos (ambos sentidos, límite, desplazamiento vertical, fila de filtros desbordada a fuente 2× y 280 dp de ancho: se desplaza y el mes no cambia, tocar una fila abre su detalle); el test de flechas espera la transición. Al cerrar la sección: `./gradlew :app:assembleDebug :app:testDebugUnitTest :app:lintDebug` correcto (2252 tests JVM, 0 fallos; lint «No issues found») y las seis clases de UI afectadas juntas en `Pixel_9` (API 37): 153 tests, 0 fallos.

- [x] **T-05 · Presupuestos**
  - **Cubre:** RF-01 a RF-04, RF-07, RF-08 · CA-02, CA-04, CA-09 · **Depende de:** T-02
  - **Alcance:** `budgets/BudgetsContent.kt`: `monthSwipe` en la `LazyColumn` de `BudgetsList`, ítems salvo `"month"`
    animados y callbacks envueltos; «Mes actual» hacia delante si `isPast`, hacia atrás en un mes futuro.
  - **Validación:** casos nuevos en `BudgetsContentTest`: izquierda y derecha; límite (`canGoNext = false`); con el
    formulario abierto, deslizar no llama a los callbacks. Regresión: el resto de `BudgetsContentTest` y
    `BudgetsFormsTest`.
  - **Hecho cuando:** los tests pasan.
  - **Evidencia:** 2026-12-15. `BudgetsList`: gesto en la `LazyColumn`, ítems salvo `"month"` con `monthItem`/`monthItems`, «Mes actual» hacia delante si `isPast` y hacia atrás en un mes futuro. `BudgetsContentTest`: 3 tests nuevos (ambos sentidos, último mes permitido, formulario abierto sin cambio de mes); el test del selector espera la transición. `BudgetsFormsTest` sin cambios y en verde. Al cerrar la sección: `./gradlew :app:assembleDebug :app:testDebugUnitTest :app:lintDebug` correcto (2252 tests JVM, 0 fallos; lint «No issues found») y las seis clases de UI afectadas juntas en `Pixel_9` (API 37): 153 tests, 0 fallos.

- [x] **T-06 · Reportes**
  - **Cubre:** RF-01 a RF-05, RF-07, RF-08 · CA-02, CA-04, CA-07, CA-09 · **Depende de:** T-02
  - **Alcance:** `reports/ReportsContent.kt`: `monthSwipe` en la `LazyColumn` principal, ítems salvo `"month"` animados,
    callbacks del mes elegido envueltos (el comparado no cambia); `AmountMovements` sin gesto.
  - **Validación:** casos nuevos en `ReportsContentTest`: izquierda y derecha; límite; deslizar sobre el gráfico → ningún
    callback de mes; con `amountList` → ningún callback. Regresión: el resto de `ReportsContentTest`.
  - **Hecho cuando:** los tests pasan.
  - **Evidencia:** 2026-12-15. `ReportsContent`: igual que Presupuestos en la lista principal; `AmountMovements` sin gesto. `monthItem`/`monthItems` pasan a apilar en `Column` (no `Box`) porque cada grupo dibuja la fila y su divisor. `ReportsContentTest`: 4 tests nuevos (ambos sentidos sin tocar el comparado, mes en curso, gráfico desplazable sin cambio de mes, lista de un monto sin cambio de mes: allí deslizar sobre una fila la toca, como antes de la 020); el test del tipo y la agrupación espera la transición. Al cerrar la sección: `./gradlew :app:assembleDebug :app:testDebugUnitTest :app:lintDebug` correcto (2252 tests JVM, 0 fallos; lint «No issues found») y las seis clases de UI afectadas juntas en `Pixel_9` (API 37): 153 tests, 0 fallos.

## Cierre

- [x] **T-07 · Prueba manual en el emulador**
  - **Cubre:** RF-01 a RF-08 · CA-01, CA-03, CA-06, CA-09, CA-10, CA-11 · **Depende de:** T-03 a T-06
  - **Alcance:** las cuatro pestañas con el backend local: gesto en ambos sentidos y en el límite; Reportes con el
    comparado sin elegir; flechas y «Mes actual» (también desde un mes futuro de Presupuestos); escala de animación a 0;
    filtros de Reportes abiertos; recrear (cambio de tema) y volver del segundo plano; gesto «atrás» desde el borde;
    fuente grande.
  - **Validación:** capturas o grabación y notas por criterio.
  - **Hecho cuando:** cada criterio tiene su resultado anotado.
  - **Evidencia:** 2026-12-15. En `Pixel_9` (API 37) con el backend local y el usuario de prueba. **CA-01:** Inicio diciembre → deslizar a la derecha → noviembre con su resumen. **CA-02:** Movimientos diciembre ↔ noviembre (deslizando sobre una fila, que no se abre); Presupuestos diciembre → enero → febrero 2027; Reportes diciembre ↔ noviembre. **CA-03:** Reportes: el comparado pasa a octubre con noviembre y vuelve a noviembre con diciembre. **CA-04:** a la izquierda en el mes en curso (Inicio, Movimientos, Reportes) no cambia. **CA-05:** gesto corto y desplazamiento vertical sin cambio. **CA-06:** con escala de animación 10, captura a mitad: el contenido sale hacia la derecha atenuado y el selector queda fijo; con escala 0 la primera versión dejaba uno o dos fotogramas en blanco (la salida terminaba en opacidad 0 antes de llegar el mes nuevo): corregido en `MonthNavigation.change` (con `MotionDurationScale` 0 se llama al callback sin salida) y comprobado de nuevo: cambio inmediato sin fotograma en blanco. **CA-07:** la fila de filtros de Movimientos, que aquí cabe entera, también toma el arrastre y no cambia de mes (riesgo previsto en el PLAN; con desborde lo cubre el test de T-04); el gráfico, por tests. **CA-09:** con la hoja de filtros de Reportes abierta, deslizar no cambia de mes; deslizar sobre una fila con casilla de la hoja la marca (comportamiento anterior a la 020; se desmarcó después). **CA-10:** Reportes en noviembre → tema oscuro (recrea) → noviembre y contenido en su sitio; a segundo plano y vuelta → noviembre. **CA-11:** con escala 10, «Mes actual» desde noviembre en Inicio sale hacia la izquierda; desde febrero 2027 en Presupuestos sale hacia la derecha y vuelve a diciembre. Gesto «atrás» desde el borde: hace «atrás» del sistema (vuelve a Inicio) y ningún mes cambia. Fuente al doble: el gesto funciona en Inicio. La escala de animación, el tema y la fuente del emulador quedaron como estaban.

- [x] **T-08 · Suite completa y documentación**
  - **Cubre:** todos · **Depende de:** T-07
  - **Alcance:** `./gradlew :app:assembleDebug :app:testDebugUnitTest :app:lintDebug` y
    `:app:connectedDebugAndroidTest` completo; describir el gesto en `AGENTS.md` (sección de presentación y
    `ui/common/MonthSwipe.kt`) y la 020 en `docs/ROADMAP.md` con lo verificado y lo pendiente.
  - **Validación:** resultados de los comandos; revisión de que AGENTS y ROADMAP coinciden con lo implementado.
  - **Hecho cuando:** todo en verde y la documentación al día.
  - **Evidencia:** 2026-12-15. Tras T-07 se corrigió además un hueco de `MonthNavigation.change`: si la pantalla se iba antes de que la corrutina de la transición se despachara, su `finally` no corría y el cambio se perdía; ahora arranca con `CoroutineStart.UNDISPATCHED`. `MonthSwipeTest` suma 4 tests de `MonthNavigation` (el mes cambia tras la salida, un cambio durante otro ejecuta antes el pendiente, un cambio cancelado antes del primer despacho se ejecuta una sola vez, sin animaciones del sistema el cambio es inmediato); el de la cancelación falla sin `UNDISPATCHED` (comprobado quitándolo) y pasa con él. `./gradlew :app:assembleDebug :app:testDebugUnitTest :app:lintDebug :app:connectedDebugAndroidTest` en `Pixel_9` (API 37), 1 h 4 min: 2256 tests JVM, 0 fallos; lint «No issues found»; 799 tests instrumentados, 1 fallo y 1 omitido. El omitido es `AuthWiringTest`, que necesita credenciales como argumentos. El fallo es `AiTextContentTest.contadorYSugerir_soloConDe1A500Caracteres` (`expected [suggest] but was []`: el toque en «Sugerir» no llega tras cerrar el teclado con 500 caracteres); falla igual aislado dos veces y **también con `main`** en un worktree aparte en el mismo emulador, así que es anterior a la 020 (que no toca `ui/ai`). Corregido después en el test: con el teclado abierto «Sugerir» queda bajo el `imePadding` y `closeSoftKeyboard()` vuelve antes de que termine su animación, así que el botón seguía recortado (límites visibles vacíos); ahora se desplaza hasta él con `performScrollTo()`. `AiTextContentTest` en `Pixel_9`: 24 tests, 0 fallos, dos veces seguidas. `AGENTS.md` describe el gesto en «Cambiar de mes deslizando» y `docs/ROADMAP.md` marca la 020 como hecha.
