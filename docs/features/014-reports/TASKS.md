# TASKS: Reportes

**SPEC:** `docs/features/014-reports/SPEC.md` (Aprobada)
**PLAN:** `docs/features/014-reports/PLAN.md` (Aprobado)

<!-- Tareas de máx. 20-30 min, en orden de dependencia. Marcar [x] solo tras
ejecutar la validación y registrar en "Evidencia" el resultado real. Si una
tarea queda bloqueada, anotar el motivo en "Evidencia". -->

Rama: `feature/014-reports`. Rutas relativas a
`app/src/main/java/com/rocioplata/familyfinaiapp/` salvo indicación. Los tests JVM
van en `app/src/test/…` y los de UI en `app/src/androidTest/…`, en el mismo paquete
que lo que prueban. «Tests de X» significa
`./gradlew :app:testDebugUnitTest --tests "*X"`.

**Autorización:** este documento no autoriza a implementar. Cada tarea empieza cuando
la persona lo pide.

## Preparación (extracciones sin cambio de comportamiento)

- [x] **T-01 · Extraer el cálculo de variación**
  - **Cubre:** RF-06 (base) · **Depende de:** —
  - **Alcance:** `domain/money/Variation.kt` (porcentaje con 1 decimal, dirección y favorable/desfavorable); `DashboardCalculator` pasa a usarlo.
  - **Validación:** tests de `MonthComparisonTest`, `DashboardCalculatorTest` y `DashboardViewModelTest` sin modificarlos.
  - **Hecho cuando:** la validación pasa.
  - **Evidencia:** 2026-12-04. `domain/money/Variation.kt` con `Variation`, `variationOf` y los enums `ChangeDirection` y `ChangeOutcome`, que se mueven desde `domain/dashboard`; por ese traslado, tres tests del dashboard y `DashboardContentTest` cambian solo sus `import` (ninguna aserción). La resta pasa a hacerse en `BigDecimal`. `MonthComparisonTest`, `DashboardCalculatorTest`, `DashboardViewModelTest`, `DashboardTextsTest` y `CategoryBreakdownTest` sin fallos; `DashboardContentTest` pasa en el emulador.

- [x] **T-02 · Extraer las filas de movimientos**
  - **Cubre:** RF-05 (base) · **Depende de:** —
  - **Alcance:** `ui/movements/MovementRows.kt`: filas, cabecera de día y construcción de grupos; `MovementsContent` y `MovementsViewModel` pasan a usarlo.
  - **Validación:** `assembleDebug`; tests de `MovementsViewModelTest` y, en el emulador, `MovementsContentTest`.
  - **Hecho cuando:** la validación pasa.
  - **Evidencia:** 2026-12-04. `ui/movements/MovementRows.kt`: `dayGroupsOf`, `LazyListScope.dayGroups` y los composables de fila movidos sin cambios; `testTag` iguales. `./gradlew :app:assembleDebug :app:testDebugUnitTest :app:lintDebug`: correcto, 1846 tests, 0 fallos. `MovementsContentTest` y `DashboardContentTest` en el emulador Pixel_9 (API 37): `connectedDebugAndroidTest` correcto. No se revisó la pantalla a ojo.

## Dominio

- [x] **T-03 · Filtros, grupos y totales**
  - **Cubre:** RF-01, RF-03, RF-04 (CA-03, CA-04) · **Depende de:** —
  - **Alcance:** `domain/reports/ReportModels.kt` y `ReportCalculator.kt`: tipo, filtros (O dentro, Y entre), agrupación, porcentajes, orden, «Sin etiqueta», «Sin medio de pago», «No disponible», archivados y monedas mezcladas.
  - **Validación:** tests de `ReportCalculatorTest`: suma de grupos igual al total en las tres agrupaciones, combinaciones de filtros, orden y empates, montos grandes, vacío y monedas mezcladas.
  - **Hecho cuando:** la validación pasa.
  - **Evidencia:** 2026-12-04. `domain/reports/ReportModels.kt` y `ReportCalculator.kt` (`report`, `movementsOf`). Un monto igual se ordena por nombre según el idioma del dispositivo y los grupos sin nombre van al final. `ReportCalculatorTest`: suma de grupos igual al total en las tres agrupaciones, filtros combinados, mes vacío frente a filtros sin coincidencias, orden, montos grandes y monedas mezcladas. El dominio solo importa dominio y `java.*`.

- [x] **T-04 · Comparación y serie mensual**
  - **Cubre:** RF-06, RF-07 (CA-06 a CA-08) · **Depende de:** T-01, T-03
  - **Alcance:** En `ReportCalculator`: comparación por total y grupo, grupos exclusivos, recorte al día de hoy si interviene el mes en curso, y un valor por mes (o sin datos, o en otra moneda).
  - **Validación:** tests de `ReportCalculatorTest`: base 0, sin cambio, gasto e ingreso, mes comparado anterior y posterior, día 31 contra mes corto, mes sin movimientos frente a sin datos.
  - **Hecho cuando:** la validación pasa.
  - **Evidencia:** 2026-12-04. Comparación en `report` y serie en `trend`: grupos exclusivos, base 0 sin porcentaje, recorte al día de hoy si interviene el mes en curso, mes sin datos y en otra moneda. `./gradlew :app:assembleDebug :app:testDebugUnitTest :app:lintDebug`: correcto, 1866 tests, 0 fallos (`ReportCalculatorTest` 20), sin avisos de lint en `domain/reports`.

## Desglose

- [x] **T-05 · ViewModel: mes, tipo, agrupación y carga**
  - **Cubre:** RF-01 a RF-03 (CA-01, CA-02, CA-10, CA-11) · **Depende de:** T-03
  - **Alcance:** `ui/reports/ReportsViewModel.kt` y `ReportsUiState.kt`: estados, mes sin futuro, refresco por mes (máx. 3 a la vez), reintento, conexión recuperada, rechazo por pertenencia y catálogos sin datos.
  - **Validación:** tests de `ReportsViewModelTest` con reloj fijo y repositorios falsos.
  - **Hecho cuando:** la validación pasa.
  - **Evidencia:** 2026-12-04. `ui/reports/ReportsViewModel.kt` y `ReportsUiState.kt`. Por ahora solo descarga el mes elegido: el comparado y los del gráfico se añaden en T-10 y T-11, con el mismo límite de 3 descargas. `ReportsViewModelTest` 10 tests, 0 fallos (valores por defecto, meses sin futuro, error y reintento, copia antigua, catálogos sin datos, monedas mezcladas, límite de 3, reconexión y rechazo por pertenencia).

- [x] **T-06 · Pantalla del desglose y pestaña**
  - **Cubre:** RF-01 a RF-03 (CA-01) · **Depende de:** T-05
  - **Alcance:** `ReportsScreen`, `ReportsContent`, `ReportsTexts`, textos; hueco `reportsContent` en `MainScreen` y clave del ViewModel del PLAN.
  - **Validación:** `assembleDebug`; `MainScreenTest` y `MainScreenBehaviorTest` en el emulador; revisión visual con el backend local.
  - **Hecho cuando:** la validación pasa.
  - **Evidencia:** 2026-12-04. `ReportsScreen`, `ReportsContent`, `ReportsTexts`, textos y hueco `reportsContent` en `MainScreen`. `./gradlew :app:assembleDebug :app:testDebugUnitTest :app:lintDebug`: correcto, 1876 tests, 0 fallos, sin avisos de lint en `ui/reports`. `MainScreenTest` (50) y `MainScreenBehaviorTest` (7) pasan en el emulador Pixel_9; una primera ejecución se cortó al cerrarse el emulador. Revisión visual con el backend local: gastos del mes por categoría y por medio de pago coinciden con Inicio; el mes anterior vacío muestra total 0 y su aviso. No se revisó a ojo la agrupación por etiqueta ni ingresos.

## Filtros

- [x] **T-07 · Estado de los filtros**
  - **Cubre:** RF-04 (CA-04, CA-11) · **Depende de:** T-05
  - **Alcance:** En el ViewModel: valores ofrecidos, selección múltiple, quitar, poda al cambiar categorías o tipo y al desaparecer un valor.
  - **Validación:** tests de `ReportsViewModelTest`.
  - **Hecho cuando:** la validación pasa.
  - **Evidencia:** 2026-12-04. `domain/reports/ReportFilterOptions.kt` (valores ofrecidos y poda de lo eliminado) y estado en `ReportsViewModel`. «Archivado con montos» se mira en el mes elegido; T-10 y T-11 deben añadir el comparado y los del gráfico. `ReportsViewModelTest` 16 tests, 0 fallos.

- [x] **T-08 · Hoja de filtros y fichas activas**
  - **Cubre:** RF-04 (CA-04) · **Depende de:** T-06, T-07
  - **Alcance:** `ReportsFilterSheet`, fichas de filtros activos, «Quitar filtros» y estado sin coincidencias; atrás cierra la hoja.
  - **Validación:** `assembleDebug`; revisión en el emulador.
  - **Hecho cuando:** la validación pasa.
  - **Evidencia:** 2026-12-04. `ui/reports/ReportsFilterSheet.kt` (hoja con casillas, botón «Filtros», fichas y «Quitar filtros») y estado sin coincidencias. `./gradlew :app:assembleDebug :app:testDebugUnitTest :app:lintDebug`: correcto, 1882 tests, 0 fallos, sin avisos de lint en lo de reportes. En el emulador con el backend local: abrir la hoja, filtrar por una categoría sin gastos (aviso sin coincidencias y total 0), quitar la ficha y cerrar la hoja con atrás. Los datos de prueba no tienen etiquetas: el filtro por etiqueta no se vio en la app (solo en tests).

## Movimientos de un monto

- [x] **T-09 · Lista de un monto y detalle**
  - **Cubre:** RF-05 (CA-05, CA-09) · **Depende de:** T-02, T-08
  - **Alcance:** `AmountMovements.kt`: tocar total o grupo, lista exacta con filtros, abrir el detalle, atrás, posición conservada y actualización tras editar o eliminar.
  - **Validación:** tests de `ReportsViewModelTest`; en el emulador, detalle, edición, cambio de mes, eliminación y regreso.
  - **Hecho cuando:** la validación pasa.
  - **Evidencia:** (2026-12-04) `./gradlew :app:assembleDebug :app:testDebugUnitTest :app:lintDebug` correcto; 1885 tests unitarios, 0 fallos (3 nuevos en `ReportsViewModelTest`: lista por total y por grupo con filtros, actualización y vacío tras editar o eliminar, y cada monto abierto empieza arriba). En el emulador (Pixel_9, backend local) con un gasto de prueba: abrir la lista de «Comestibles» y su detalle; editar el monto (la lista muestra CLP2,500); cambiar su fecha a noviembre (la lista de diciembre queda en CLP0 con su aviso y el reporte de noviembre lo incluye); eliminarlo desde el detalle (lista en CLP0) y volver al reporte con la flecha y con «atrás» del sistema. Los datos de prueba quedaron eliminados. La conservación de la posición con una lista larga no se probó en el emulador.

## Comparación

- [x] **T-10 · Comparar con otro mes**
  - **Cubre:** RF-06 (CA-06, CA-07) · **Depende de:** T-04, T-06
  - **Alcance:** Selector del mes comparado (sigue al anterior hasta elegir otro), montos, diferencia y porcentaje en total y grupos, aviso de comparación hasta hoy y mes comparado sin datos.
  - **Validación:** tests de `ReportsViewModelTest`; revisión en el emulador.
  - **Hecho cuando:** la validación pasa.
  - **Evidencia:** (2026-12-04) `./gradlew :app:assembleDebug :app:testDebugUnitTest :app:lintDebug :app:compileDebugAndroidTestKotlin` correcto; 1892 tests unitarios, 0 fallos (7 nuevos en `ReportsViewModelTest`; en los anteriores se ajustaron los recuentos porque ahora también se descarga el mes comparado). En el emulador (Pixel_9, backend local) con gastos de prueba en diciembre y noviembre: diciembre frente a noviembre cuenta solo del día 1 al 4 (el gasto del 20 queda fuera); suben, bajan y base 0 en total y grupos; noviembre frente a octubre sin aviso de corte; noviembre frente a diciembre con un grupo que solo existe en el comparado; selector sin pasar del mes en curso; modo oscuro y letra al 200 % sin textos cortados. Los datos de prueba quedaron eliminados. Cargando, sin datos, «Reintentar» y otra moneda solo se probaron con tests unitarios.

## Gráfico

- [x] **T-11 · Gráfico de 6 o 12 meses**
  - **Cubre:** RF-07 (CA-08, CA-10) · **Depende de:** T-04, T-06
  - **Alcance:** `TrendChart.kt` con `Canvas`, alternar 6/12, mes en curso parcial, meses sin datos y equivalente en texto; carga sin bloquear el desglose.
  - **Validación:** tests de `ReportsViewModelTest`; revisión en el emulador con 6 y 12 meses.
  - **Hecho cuando:** la validación pasa.
  - **Evidencia:** (2026-12-04) `ui/reports/TrendChart.kt`, rango y serie en `ReportsViewModel`; el rechazo por pertenencia ahora avisa solo por el mes elegido. `./gradlew :app:assembleDebug :app:testDebugUnitTest :app:lintDebug` correcto; 1896 tests unitarios, 0 fallos (4 nuevos en `ReportsViewModelTest`; en los anteriores se ajustaron los recuentos de descargas). En el emulador (Pixel_9, backend local) con gastos de prueba: 6 y 12 meses con valores y mes en curso «Parcial», desplazamiento hasta los meses antiguos, y en modo avión los meses no descargados como «Sin datos» con aviso y «Reintentar», que se completan al volver la red. Se corrigieron dos defectos vistos ahí: la columna «Parcial» quedaba desalineada y el texto de montos en cero hablaba de días también al comparar meses completos. Los datos de prueba quedaron eliminados. Tras la corrección de la alineación no se volvió a mirar con letra al 200 %.

## Cierre

- [x] **T-12 · Tests de UI**
  - **Cubre:** CA-01, CA-04, CA-05, CA-08, CA-12 · **Depende de:** T-09 a T-11
  - **Alcance:** `ReportsContentTest`: estados, filtros, lista, comparación, gráfico y semántica.
  - **Validación:** `./gradlew :app:connectedDebugAndroidTest` filtrado por la clase.
  - **Hecho cuando:** la validación pasa.
  - **Evidencia:** (2026-12-04) `ReportsContentTest`: 14 tests, 0 fallos en el emulador Pixel_9. Destaparon un defecto, ya corregido: la tarjeta del total no agrupaba sus textos para el lector de pantalla.

- [x] **T-13 · Comprobaciones completas**
  - **Cubre:** Regresión · **Depende de:** T-12
  - **Alcance:** Compilación, tests y lint.
  - **Validación:** `./gradlew :app:assembleDebug :app:testDebugUnitTest :app:lintDebug :app:connectedDebugAndroidTest`.
  - **Hecho cuando:** la validación pasa.
  - **Evidencia:** (2026-12-04) `./gradlew :app:assembleDebug :app:testDebugUnitTest :app:lintDebug :app:connectedDebugAndroidTest`: compilación y lint correctos; 1896 tests unitarios, 0 fallos; 663 instrumentados, 662 correctos o saltados (1 saltado) y 1 fallo en `AuthScreenTest.atrasHabiendoEscritoEnElRegistro_vuelveYDespuesSale`, de acceso y ajeno a esta funcionalidad. `AuthScreenTest` aislado: 22 tests, 0 fallos (inestabilidad de «atrás del sistema»). La suite completa no se repitió.

- [x] **T-14 · Prueba de extremo a extremo**
  - **Cubre:** CA-01 a CA-12 · **Depende de:** T-13
  - **Alcance:** Emulador con backend local y datos en varios meses: cifras contra «Movimientos», modo avión, rotación, cambio de familia, fuente máxima y TalkBack (la voz la prueba la persona).
  - **Validación:** resultado por criterio registrado, indicando lo no verificado.
  - **Hecho cuando:** la validación pasa.
  - **Evidencia:** (2026-12-04) Emulador Pixel_9, backend local, gastos e ingresos de prueba en diciembre y noviembre con una etiqueta temporal (todo eliminado al terminar).
    - CA-01: gastos 7.100 e ingresos 10.000 coinciden con «Movimientos» e Inicio.
    - CA-02: meses pasados sin pasar del actual; la selección se conserva al cambiar de pestaña.
    - CA-03: categoría, etiqueta (con «Sin etiqueta») y medio de pago suman el total.
    - CA-04: dos categorías y un medio dan 1.600; al quitar filtros se recupera todo.
    - CA-05: lista exacta con filtros, detalle y regreso a lista y reporte.
    - CA-06 y CA-07: suben, bajan, base 0 y corte del día 1 al 4.
    - CA-08: 6 y 12 meses con valores iguales a los datos; meses vacíos en 0.
    - CA-09: editar categoría saca el movimiento de la lista filtrada; eliminar actualiza lista, total, grupos y gráfico (monto y fecha, en T-09).
    - CA-10: en modo avión se ven las copias; los meses no descargados dicen «Sin datos» con «Reintentar».
    - CA-11: al recrear la pantalla (cambio de tema) se conservan selección y lista abierta; tras cerrar el proceso se vuelve a Inicio y a los valores por defecto; con otra cuenta empieza de nuevo. La app es solo vertical: no hay rotación. **No verificado: cambio de familia** (las cuentas de prueba tienen una sola; lo cubre la clave del ViewModel, sin test).
    - CA-12: con letra al 200 % montos, variaciones, filtros y gráfico completos; en la lista de un monto la etiqueta y quien registró se abrevian con «…», como en «Movimientos». **No verificado: TalkBack con voz** (lo prueba la persona).

- [x] **T-15 · Documentación**
  - **Cubre:** — · **Depende de:** T-14
  - **Alcance:** `AGENTS.md`, `docs/ROADMAP.md`, `README.md`.
  - **Validación:** lectura contra el código; referencias válidas.
  - **Hecho cuando:** la validación pasa.
  - **Evidencia:** (2026-12-04) `AGENTS.md` (sección «Reportes» y hueco `reportsContent`), `README.md` (estado, tabla de features y paquetes) y `docs/ROADMAP.md`, contrastados con el código.
