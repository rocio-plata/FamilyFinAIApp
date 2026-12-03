# TASKS: Presupuestos

**SPEC:** `docs/features/013-budgets/SPEC.md` (Aprobada)
**PLAN:** `docs/features/013-budgets/PLAN.md` (Aprobado)

<!-- Tareas de máx. 20-30 min, en orden de dependencia. Marcar [x] solo tras
ejecutar la validación y registrar en "Evidencia" el resultado real. Si una
tarea queda bloqueada, anotar el motivo en "Evidencia". -->

Rutas relativas a `app/src/main/java/com/rocioplata/familyfinaiapp/` salvo
indicación. Los tests JVM van en `app/src/test/…` y los de UI en
`app/src/androidTest/…`, en el mismo paquete que lo que prueban. «Tests de X»
significa `./gradlew :app:testDebugUnitTest --tests "*X"`; los de UI, con
`:app:connectedDebugAndroidTest` filtrado por clase.

**Dependencia externa:** rama `feat/monthly-budgets` del backend
(`familyFinAI-backend`, `2da8479`, sin merge) con la migración `0016` aplicada, para
las pruebas contra el backend (T-08, T-18). Lo que no coincida se anota en
`BACKEND_GAPS.md` y se consulta antes de adaptar la app. Las contraseñas de las
cuentas de prueba nunca se escriben aquí.

**Autorización:** este documento no autoriza a implementar. Cada tarea empieza cuando
la persona lo pide.

## Contrato y dominio

- [x] **T-01 · Copiar el contrato del backend a la app**
  - **Cubre:** base de todos los RF · **Depende de:** —
  - **Alcance:** sustituir la sección de presupuestos y sus errores en `docs/backend/api-contract.md` y `openapi.yaml` por los de la rama del backend (también la regla de bloqueo de moneda). Sin código.
  - **Validación:** `diff` con los documentos del backend sin diferencias de presupuestos; `openapi.yaml` carga como YAML; coincide con «Datos y contratos» del PLAN.
  - **Hecho cuando:** la validación pasa.
  - **Evidencia:** 2026-12-03. Backend en `feat/monthly-budgets` (`2da8479`). Se copiaron a `docs/backend/api-contract.md` la sección 3.5, las filas de error `BUDGETING.*`, la regla de bloqueo de moneda, la fila resumen de Presupuestos y las notas de eliminar categoría y movimiento; a `openapi.yaml`, las tres rutas, `BudgetId`, `Budget` y `BudgetCopy` (fuera `BudgetConfiguration` y `PeriodPath`). `openapi.yaml` carga como YAML (Ruby) con `/budgets`, `/budgets/copy-previous` y `/budgets/{budgetId}`; `grep` sin restos del modelo anterior y `diff` con el backend sin líneas de presupuestos. Las demás diferencias entre ambas copias (auth, perfil, categorías) no se tocaron. Coincide con «Datos y contratos» del PLAN. `diff` y lectura, nada ejecutado contra el backend (T-08).

- [x] **T-02 · Modelo, reglas de mes y contrato del repositorio**
  - **Cubre:** RF-08, RF-11 (CA-08) · **Depende de:** T-01
  - **Alcance:** `domain/budgets/`: `Budget`, `BudgetFailure` y resultado tipado, `BudgetsRepository` y `BudgetMonths` (editable si es el mes en curso o posterior; navegable hasta +12).
  - **Validación:** tests de `BudgetMonthsTest`: pasado, en curso, +12, +13 y cambio de año.
  - **Hecho cuando:** la validación pasa.
  - **Evidencia:** 2026-12-03. `domain/budgets/`: `Budget.kt` (`Budget`, `BudgetsData`, `NewBudget`, `BudgetsCopy`), `BudgetFailure.kt`, `BudgetsRepository.kt` y `BudgetMonths.kt`. `isEditable` excluye también los meses más allá de +12. `./gradlew :app:assembleDebug :app:testDebugUnitTest --tests "…domain.budgets.*"` sin errores; `BudgetMonthsTest` 4 tests, 0 fallos. El dominio solo importa dominio, `java.*` y `Flow`.

- [x] **T-03 · Calculadora de presupuestos**
  - **Cubre:** RF-01, RF-06, RF-07, RF-10, RF-12 (CA-06, CA-07, CA-12) · **Depende de:** T-02
  - **Alcance:** `domain/budgets/BudgetCalculator.kt`: filas en el orden de las categorías (gastado, restante, fracción, estado), resumen y «Sin presupuesto», con aritmética entera; categorías desconocidas y monedas distintas según el PLAN.
  - **Validación:** tests de `BudgetCalculatorTest`: 79, 80, 100 y más del 100 %; ejemplo de la SPEC; sin presupuestos; categoría archivada; ingresos ignorados; categoría desconocida; monedas mezcladas.
  - **Hecho cuando:** la validación pasa.
  - **Evidencia:** 2026-12-03. `domain/budgets/BudgetCalculator.kt`. Mismo comando que T-02: `BudgetCalculatorTest` 12 tests, 0 fallos (79/80/100/101 %, sin redondear hacia el umbral, montos grandes, ejemplo de la SPEC, restante negativo y barra llena, sin presupuestos, archivadas, ingresos, categoría desconocida, monedas mezcladas, mes en moneda anterior y sin moneda). Las categorías se usan en el orden del repositorio, que ya aplica `inDisplayOrder()`. La mezcla de monedas se evalúa entre gastos y presupuestos; los ingresos no cuentan.

## Datos

- [ ] **T-04 · Fuente remota**
  - **Cubre:** RF-02 a RF-05 (CA-02, CA-04) · **Depende de:** T-02
  - **Alcance:** `data/budgets/BudgetsRemoteDataSource.kt`: las cinco rutas, `omittedArchivedCount`, errores de dominio (`BUDGETING.*`, `FINANCIAL_TRACKING.*`/`FINANCIAL.*`, `SHARED.CURRENCY_MISMATCH`), `DELETE` sin `Content-Type`, relanza `CancellationException`.
  - **Validación:** tests de `BudgetsRemoteDataSourceTest` con `ktor-client-mock`: petición y respuesta de cada ruta, cada código, red y datos mal formados.
  - **Hecho cuando:** la validación pasa.
  - **Evidencia:**

- [ ] **T-05 · Caché local**
  - **Cubre:** CA-13, privacidad · **Depende de:** T-02
  - **Alcance:** `data/budgets/BudgetsLocalDataSource.kt` (`budgets_cache`, clave por familia y mes, `schemaVersion = 1`) y exclusión en `backup_rules.xml` y `data_extraction_rules.xml`.
  - **Validación:** tests de `BudgetsLocalDataSourceTest`: guardar y leer, versión desconocida o JSON ilegible, `retainFamilies`, `clear`.
  - **Hecho cuando:** la validación pasa.
  - **Evidencia:**

- [ ] **T-06 · Repositorio**
  - **Cubre:** RF-02 a RF-05, CA-03, CA-13 · **Depende de:** T-04, T-05
  - **Alcance:** `BudgetsRepositoryImpl`: flujo por familia y mes, un refresco a la vez, `CachePolicy`, mutaciones sin cola (`Offline` sin llamar), cambios aplicados a memoria y caché, época al borrar.
  - **Validación:** tests de `BudgetsRepositoryImplTest`: caché vigente, desactualizada, vencida y de otro usuario; offline; cada cambio; solo cambia el mes afectado.
  - **Hecho cuando:** la validación pasa.
  - **Evidencia:**

- [ ] **T-07 · Alta en `AppContainer`**
  - **Cubre:** cambio de familia y fin de sesión · **Depende de:** T-06
  - **Alcance:** registrar el repositorio y su `DataStore`; `clear()` al terminar la sesión y `retainFamilies` al perder familias.
  - **Validación:** `./gradlew :app:assembleDebug :app:testDebugUnitTest`; tests de fin de sesión y de retención de familias ampliados.
  - **Hecho cuando:** la validación pasa.
  - **Evidencia:**

- [ ] **T-08 · Comprobar el contrato contra el backend local**
  - **Cubre:** riesgo del PLAN · **Depende de:** T-07
  - **Alcance:** listar, crear, cambiar, copiar y quitar con peticiones al backend local, incluidos duplicado, mes no vacío, mes anterior vacío y eliminar un gasto de una categoría presupuestada (BG-02). Sin código.
  - **Validación:** registrar estado y cuerpo de cada petición (sin credenciales) y compararlos con el contrato.
  - **Hecho cuando:** la validación pasa.
  - **Evidencia:**

## Consulta

- [ ] **T-09 · Selector de mes compartido**
  - **Cubre:** RF-08, regresión del dashboard · **Depende de:** —
  - **Alcance:** extraer `MonthSelector` a `ui/common/`, con textos y `testTag` del dashboard sin cambios y estado «siguiente» configurable.
  - **Validación:** tests de UI del dashboard y `./gradlew :app:assembleDebug`.
  - **Hecho cuando:** la validación pasa.
  - **Evidencia:**

- [ ] **T-10 · ViewModel de consulta**
  - **Cubre:** RF-01, RF-07, RF-08, RF-10 a RF-12 (CA-01, CA-08, CA-10, CA-11, CA-13) · **Depende de:** T-03, T-07
  - **Alcance:** `ui/budgets/BudgetsUiState.kt` y `BudgetsViewModel.kt`: mes mostrado y anterior, combinación de repositorios, estados de carga, contenido, vacío y error, refresco (inicio, `ON_START`, reconexión), solo lectura en pasados, rechazo por rol.
  - **Validación:** tests de `BudgetsViewModelTest` con repositorios falsos y reloj fijo: estados, límites de navegación, cambio de gasto, mes pasado, moneda nula, cambio de mes en curso.
  - **Hecho cuando:** la validación pasa.
  - **Evidencia:**

- [ ] **T-11 · Pantalla de consulta**
  - **Cubre:** RF-01, RF-06, RF-07, RF-11, RF-12 (CA-01, CA-06, CA-12, CA-14) · **Depende de:** T-09, T-10
  - **Alcance:** `BudgetsContent`, `BudgetsScreen`, `BudgetsTexts` y textos: selector, resumen, filas con barra y estado con texto, «Sin presupuesto», vacíos, error y semántica por fila.
  - **Validación:** tests de UI de `BudgetsContentTest` y vistas previas.
  - **Hecho cuando:** la validación pasa.
  - **Evidencia:**

- [ ] **T-12 · Conectar la pestaña**
  - **Cubre:** RF-01 (CA-01, CA-08) · **Depende de:** T-11
  - **Alcance:** hueco `budgetsContent` en `MainScreen` con la clave del ViewModel del PLAN; sin familia, como hasta ahora.
  - **Validación:** tests de UI de `MainScreenTest`; recorrido en el emulador.
  - **Hecho cuando:** la validación pasa.
  - **Evidencia:**

## Crear, cambiar y quitar

- [ ] **T-13 · Formulario y operaciones en el ViewModel**
  - **Cubre:** RF-02, RF-03, RF-05, RF-09, RF-11 (CA-02, CA-03, CA-05, CA-09) · **Depende de:** T-10
  - **Alcance:** diálogo (categorías disponibles, monto de un solo número, validación), confirmación de quitar y descartar, una operación a la vez, errores del PLAN y comprobación del mes al guardar.
  - **Validación:** tests de `BudgetsViewModelTest`: éxito, validaciones, cada error, offline, doble toque y mes que pasó a pasado.
  - **Hecho cuando:** la validación pasa.
  - **Evidencia:**

- [ ] **T-14 · Diálogos**
  - **Cubre:** RF-02, RF-03, RF-05 (CA-02, CA-05, CA-14) · **Depende de:** T-11, T-13
  - **Alcance:** `BudgetFormDialog` con `imePadding`, confirmaciones y avisos; tocar una fila abre el cambio solo en meses editables.
  - **Validación:** tests de UI de `BudgetsContentTest` (con `closeSoftKeyboard()` en `@After`) y recreación con el diálogo abierto.
  - **Hecho cuando:** la validación pasa.
  - **Evidencia:**

## Copiar el mes anterior

- [ ] **T-15 · Copia en el ViewModel y la pantalla**
  - **Cubre:** RF-04, RF-11 (CA-04) · **Depende de:** T-13, T-14
  - **Alcance:** ofrecer solo en mes editable vacío con anterior no vacío; aviso de omitidas, de moneda distinta y de mes ya ocupado o anterior vacío; sin repetir envíos.
  - **Validación:** tests de `BudgetsViewModelTest` y `BudgetsContentTest`: cuándo se ofrece y cada resultado.
  - **Hecho cuando:** la validación pasa.
  - **Evidencia:**

## Cierre

- [ ] **T-16 · Suite completa**
  - **Cubre:** regresiones del PLAN · **Depende de:** T-12, T-15
  - **Alcance:** ejecutar todas las comprobaciones y corregir lo que falle por esta funcionalidad.
  - **Validación:** `./gradlew :app:assembleDebug :app:testDebugUnitTest :app:lintDebug :app:connectedDebugAndroidTest`, con recuentos.
  - **Hecho cuando:** la validación pasa.
  - **Evidencia:**

- [ ] **T-17 · Documentación**
  - **Cubre:** — · **Depende de:** T-16
  - **Alcance:** sección de presupuestos y cachés en `AGENTS.md`, `docs/ROADMAP.md`, `README.md` y estado de `BACKEND_GAPS.md`.
  - **Validación:** revisión de que lo descrito coincide con el código.
  - **Hecho cuando:** la validación pasa.
  - **Evidencia:**

- [ ] **T-18 · Prueba de extremo a extremo**
  - **Cubre:** CA-01 a CA-14 · **Depende de:** T-16
  - **Alcance:** recorrido en el emulador con el backend local y dos cuentas (Propietario e Integrante), preparando por peticiones un mes pasado con presupuestos; modo avión, recreación, proceso terminado y fuente máxima. TalkBack con voz queda para la persona.
  - **Validación:** tabla por criterio con resultado y lo que quede sin verificar.
  - **Hecho cuando:** la validación pasa.
  - **Evidencia:**
