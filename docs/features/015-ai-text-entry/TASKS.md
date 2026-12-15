# TASKS: Registro por texto con IA

**SPEC:** `docs/features/015-ai-text-entry/SPEC.md` (Aprobada)
**PLAN:** `docs/features/015-ai-text-entry/PLAN.md` (Aprobado)

<!-- Tareas de máx. 20-30 min, en orden de dependencia. Marcar [x] solo tras
ejecutar la validación y registrar en "Evidencia" el resultado real. Si una
tarea queda bloqueada, anotar el motivo en "Evidencia". -->

Rutas relativas a `app/src/main/java/com/rocioplata/familyfinaiapp/` salvo
indicación. Los tests JVM van en `app/src/test/…` y los de UI en
`app/src/androidTest/…`, en el mismo paquete que lo que prueban. «Tests de X»
significa `./gradlew :app:testDebugUnitTest --tests "*X"`; los de UI, con
`:app:connectedDebugAndroidTest` filtrado por clase.

**Dependencia externa:** backend `familyFinAI-backend` en `main` (`87fa7ef` o
posterior), con las migraciones aplicadas y `AI_PROVIDER=groq` o `gemini` en su `.env`
para las pruebas con IA real (T-06, T-17). Lo que no coincida se anota en
`BACKEND_GAPS.md` y se consulta antes de adaptar la app. Las contraseñas de las
cuentas de prueba y las claves de IA nunca se escriben aquí.

**Estado (2026-12-08):** derivado del PLAN aprobado y ajustado al cambio de RF-01
(pestaña «IA» con su «+» en lugar de la hoja inferior). SPEC y PLAN aprobados de nuevo
el mismo día con ese cambio. T-01 a T-18 hechas: **funcionalidad terminada** (prueba de
extremo a extremo con IA real en T-17 y TalkBack con voz en T-18).

**Autorización:** este documento no autoriza a implementar. Cada tarea empieza cuando
la persona lo pide.

## Contrato y dominio

- [x] **T-01 · Copiar el contrato del backend a la app**
  - **Cubre:** base de todos los RF · **Depende de:** —
  - **Alcance:** en `docs/backend/api-contract.md`, las secciones de IA (§3.7, introducción, errores y diccionario) y `GET …/me/default-payment-method`; en `openapi.yaml`, el cambio del backend entre `15f938a` y `87fa7ef`. Sin código.
  - **Validación:** `openapi.yaml` carga como YAML con las rutas de IA y del medio predeterminado; no quedan códigos `AI.*` vigentes; coincide con «Datos y contratos» del PLAN.
  - **Hecho cuando:** la validación pasa.
  - **Evidencia:** 2026-12-08. `api-contract.md`: se trasladaron desde el backend (`87fa7ef`) el párrafo de IA de §3, el `GET …/me/default-payment-method`, §3.7 completa, las filas `AI_ASSISTANCE.*` de los dos diccionarios, la fila «Perfil y ajustes», la nota de prefijos y S3 marcada como resuelta; el resto de anotaciones propias de la app no se tocó. `openapi.yaml`: el diff del backend `15f938a..87fa7ef` se aplicó con `git apply` sin conflictos. `ruby -ryaml` carga el archivo y lista las 7 rutas (`ai-usage`, `suggestions`, `text`, `receipt`, `confirm`, descarte y medio predeterminado). `grep` de `` `AI\. `` solo encuentra la nota histórica «antes usaban `AI.*`». Coincide con «Datos y contratos» del PLAN. Nada ejecutado contra el backend (T-06).

- [x] **T-02 · Modelos, fallos y contrato del repositorio**
  - **Cubre:** RF-02 a RF-11 · **Depende de:** T-01
  - **Alcance:** `domain/ai/`: `AiSuggestion` (sin el texto en `toString()`), `AiUsage`, `AiSuggestionFailure` (con `Movement(MovementFailure)` y `UsageLimit(resetsAt)`), resultado tipado y `AiSuggestionsRepository` (cuota, pendientes, sugerir, confirmar, descartar, `clear`).
  - **Validación:** `./gradlew :app:assembleDebug`; el dominio solo importa dominio, `java.*` y `Flow`.
  - **Hecho cuando:** la validación pasa.
  - **Evidencia:** 2026-12-08. Creados `domain/ai/AiSuggestion.kt` (`toString()` sin `rawText`), `AiUsage.kt`, `AiSuggestionFailure.kt` (`AiSuggestionFailure` con `UsageLimit(resetsAt)` y `Movement(MovementFailure)`, y `AiSuggestionResult`) y `AiSuggestionsRepository.kt` (`usage`, `pending`, `refreshUsage`, `refreshPending`, `suggest`, `confirm` con `NewMovement` y respuesta `Movement`, `discard`, `clear`). Los imports del paquete son solo `domain.money`, `domain.movements`, `java.time` y `kotlinx.coroutines.flow.Flow`. `./gradlew :app:assembleDebug` correcto. Sin tests propios: son tipos sin lógica (las reglas van en T-03).

- [x] **T-03 · Reglas de la revisión**
  - **Cubre:** RF-02, RF-04 a RF-06 (CA-02, CA-05, CA-06, CA-19) · **Depende de:** T-02
  - **Alcance:** `domain/ai/AiReview.kt`: texto válido (1 a 500 tras recortar), confianza baja (< 0,7), monto en otra moneda, fecha futura → hoy, sugerencia vencida (`expiresAt` ≤ ahora) y orden de pendientes (`expiresAt` descendente).
  - **Validación:** tests de `AiReviewTest`: 0, solo espacios, 1, 500 y 501 caracteres; 0,69 y 0,7; misma y otra moneda; hoy, ayer y mañana; vencida justo en `expiresAt`.
  - **Hecho cuando:** la validación pasa.
  - **Evidencia:** 2026-12-08. `domain/ai/AiReview.kt`: `isValidText` (1 a 500 tras recortar), `isLowConfidence` (< `LOW_CONFIDENCE` = 0,7), `isOtherCurrency`, `reviewDate` (fecha futura → hoy), `isExpired` (`expiresAt` ≤ ahora) y `visiblePending` (sin vencidas, `expiresAt` descendente). `./gradlew :app:testDebugUnitTest --tests "…domain.ai.AiReviewTest"`: 9 tests, 0 fallos (0, solo espacios, 1, 500 y 501 caracteres; 0,69 y 0,7; misma y otra moneda; hoy, ayer y mañana; vencida justo en `expiresAt`; orden y omisión de vencidas; `toString()` sin el texto).

## Datos

- [x] **T-04 · Fuente remota de sugerencias**
  - **Cubre:** RF-02, RF-03, RF-07 a RF-09 (CA-07, CA-13, CA-14) · **Depende de:** T-02
  - **Alcance:** `data/ai/AiSuggestionsRemoteDataSource.kt`: las cinco rutas de §3.7; cuerpo completo de `confirm` (`tagId` nulo explícito, `note` solo si hay, `occurredOn` con `MovementDates`); respuesta de `confirm` convertida con el mapeo de movimientos (expuesto desde `MovementsRemoteDataSource`); errores `AI_ASSISTANCE.*` y los de movimientos; 429 con `details.resetsAt`; sugerencias de recibo y mal formadas omitidas; `DELETE` sin `Content-Type`; relanza `CancellationException`.
  - **Validación:** tests de `AiSuggestionsRemoteDataSourceTest` con `ktor-client-mock`: petición y respuesta de cada ruta, cada código, red, tiempo agotado y datos mal formados; `MovementsRemoteDataSourceTest` sigue en verde.
  - **Hecho cuando:** la validación pasa.
  - **Evidencia:** 2026-12-08. `data/ai/AiSuggestionsRemoteDataSource.kt` con `usage`, `pending`, `suggest`, `confirm` y `discard`. El mapeo de movimientos (`MovementDto`, `MoneyDto`, `movementTypeOf`) y la traducción de sus fallos (`movementFailureOf`) pasan de privados en `MovementsRemoteDataSource` a `data/movements/MovementJson.kt` (`internal`), sin cambiar su comportamiento. Leyendo el backend (`87fa7ef`, `serializeFinancialItem`): la respuesta de `confirm` trae `createdAt` pero no `recordedBy`, así que `confirm` recibe el `userId` de quien confirma (como `createMovement`). Los códigos `FINANCIAL_TRACKING.*`, `FINANCIAL.*`, `SHARED.*` y el 403 se devuelven como `Movement(MovementFailure)`; un 429 sin cuerpo es `UsageLimit(null)` y un 503 sin cuerpo, `ProviderUnavailable`. «Sugerir» tiene 30 s de tiempo máximo (el backend espera al proveedor hasta 15 s); el resto, 15 s. `./gradlew :app:testDebugUnitTest --tests "…data.ai.AiSuggestionsRemoteDataSourceTest" --tests "…data.movements.*"`: 15 tests nuevos y 121 de movimientos (47 de `MovementsRemoteDataSourceTest`), 0 fallos.

- [x] **T-05 · Medio de pago predeterminado**
  - **Cubre:** RF-05 (CA-18) · **Depende de:** T-01
  - **Alcance:** `defaultPaymentMethodId(familyId)` en `PaymentMethodsRepository`, su implementación y `PaymentMethodsRemoteDataSource` (`GET …/me/default-payment-method`, `null` sin predeterminado; sin conexión, `Offline` sin llamar; sin caché).
  - **Validación:** tests del data source y del repositorio: con predeterminado, sin él, offline, 403 y red; regresión de medios de pago en verde.
  - **Hecho cuando:** la validación pasa.
  - **Evidencia:** 2026-12-08. `PaymentMethodsRemoteDataSource.defaultPaymentMethodId` (`GET …/me/default-payment-method`; solo lee `paymentMethodId`, `null` sin predeterminado, vacío = `InvalidData`) y `PaymentMethodsRepository.defaultPaymentMethodId` (sin conexión `Offline` sin llamar; sin caché ni memoria). `FAMILY.NOT_A_MEMBER` se traduce ahora a `InsufficientRole` en todas las rutas de medios de pago, para que la interfaz vuelva a consultar la cabecera como con el rol. Falsos actualizados (`Fakes.kt` con `defaultResult`, `PaymentMethodsViewModelTest`). `./gradlew :app:testDebugUnitTest --tests "…data.paymentmethods.*" --tests "…ui.paymentmethods.*"`: 6 tests nuevos (con y sin predeterminado, mal formado, offline, 403 y red); 136 de medios de pago, 0 fallos.

- [x] **T-06 · Comprobar el contrato contra el backend local**
  - **Cubre:** riesgo del PLAN · **Depende de:** T-04, T-05
  - **Alcance:** por peticiones al backend local con IA real: cuota, sugerir (gasto e ingreso, con y sin categoría), pendientes, confirmar con medio y observaciones, reintentar la confirmación, descartar, vencida o ya resuelta, y medio predeterminado. Sin código.
  - **Validación:** cada respuesta coincide con lo que esperan T-04 y T-05; las diferencias se anotan en `BACKEND_GAPS.md`.
  - **Hecho cuando:** la validación pasa o las diferencias quedan registradas y consultadas.
  - **Evidencia:** 2026-12-08. Backend local en `:3000` (`main` `87fa7ef`, `AI_PROVIDER=groq`) con base de datos local y las 18 migraciones, cuenta `DEV_TEST*`. (Un primer intento con la base alojada falló con `500` en sugerir y pendientes porque le faltaba la migración `0017`; se descartó y se registró allí una cuenta `DEV_TEST3*` que la base local no tiene.) Resultados, todos como esperan T-04 y T-05: cuota `{limit:30, used:0, remaining:30, resetsAt:"2026-12-09T03:00:00.000Z"}` y `used:3` tras tres sugerencias (el texto sin monto no gasta cuota); predeterminado `{paymentMethodId:…}`; sugerir gasto (`EXPENSE`, categoría, título, confianza 0,9), ingreso (`INCOME`, categoría, `title:null`, 0,8) y sin categoría (`categoryId:null`, 0,5), siempre `source:TEXT`, `rawInput`, `tagId:null` y `expiresAt` a 24 h; sin monto `400 UNPARSEABLE_TEXT`; `GET …/suggestions` con las tres; confirmar con medio, observaciones y `tagId:null` → `201` con `id, type, amount, categoryId, tagId, paymentMethodId, title, note, occurredOn, createdAt` (sin `recordedBy`, como se vio en T-04); reintentar → `201` con el mismo id; descartar → `204` y otra vez `400 SUGGESTION_NOT_PENDING`; confirmar descartada `400 SUGGESTION_NOT_PENDING`; inexistente `404 SUGGESTION_NOT_FOUND`; sin categoría `400 CATEGORY_REQUIRED`; tras borrar el movimiento confirmado, confirmar de nuevo `400 SUGGESTION_NOT_PENDING`. Vencida (se adelantó `expires_at` en la base local): sigue apareciendo en `GET …/suggestions` (la app la oculta con `AiReview.visiblePending`) y confirmar o descartar dan `400 SUGGESTION_EXPIRED` (`Gone`: la app la quita de la lista). Los datos de prueba se borraron (movimiento confirmado y pendientes). Sin diferencias que anotar en `BACKEND_GAPS.md`.

- [x] **T-07 · `recordCreated` en movimientos**
  - **Cubre:** RF-07 (CA-07, CA-15) · **Depende de:** T-02
  - **Alcance:** `MovementsRepository.recordCreated(familyId, movement)`: añade (o reemplaza por id) el movimiento en el mes cargado, guarda en caché con su `savedAt` y recuerda su medio como último usado; `createMovement` pasa a usar lo mismo tras la red.
  - **Validación:** tests de `MovementsRepositoryImplTest`: mes cargado y no cargado, mismo id dos veces (un solo movimiento), último usado guardado, época tras `clear()`; el resto del archivo sigue en verde.
  - **Hecho cuando:** la validación pasa.
  - **Evidencia:** 2026-12-08. `MovementsRepository.recordCreated(familyId, movement)`: comparte con `createMovement` el paso posterior a la red (`record`): quita el id de cualquier mes cargado, lo coloca en el mes de su fecha si está cargado (caché con su `savedAt`) y guarda el medio como último usado. Sin sesión no hace nada; tras `clear()` (época distinta) tampoco guarda el último medio, también en `createMovement` (antes lo guardaba aunque la sesión hubiera terminado durante la llamada). Falsos actualizados (`FakeMovements.recorded`, `BudgetsFormsTest`). `./gradlew :app:testDebugUnitTest --tests "…data.movements.*" --tests "…ui.movements.*"`: 4 tests nuevos (mes cargado, mismo id dos veces, mes no cargado, tras terminar la sesión); `MovementsRepositoryImplTest` 61 y el resto de movimientos en verde, 0 fallos.

- [x] **T-08 · Repositorio de sugerencias y `AppContainer`**
  - **Cubre:** RF-07, RF-09 a RF-11 (CA-10, CA-11, CA-13, CA-14) · **Depende de:** T-04, T-07
  - **Alcance:** `data/ai/AiSuggestionsRepositoryImpl.kt`: pendientes en memoria (lista del backend más las creadas; quita confirmadas, descartadas y `Gone`), `Offline` sin llamar, `confirm` → `recordCreated`, `clear()`; alta en `AppContainer` con `clear()` en `onSessionEnded`.
  - **Validación:** tests de `AiSuggestionsRepositoryImplTest` y un `SessionEnd…` del repositorio; `./gradlew :app:assembleDebug :app:testDebugUnitTest`.
  - **Hecho cuando:** la validación pasa.
  - **Evidencia:** 2026-12-08. `data/ai/AiSuggestionsRepositoryImpl.kt`: cuota y pendientes en `MutableStateFlow` (nada en disco); `pending(familia)` es nula hasta la primera recarga; «Sugerir» solo añade a una lista ya cargada y vuelve a consultar la cuota; un 429 deja la cuota en 0 con `resetsAt` (o la consulta si no se conocía); confirmar quita la pendiente y llama a `recordCreated` con el `userId` de la sesión; confirmar o descartar con `Gone` también la quita; sin conexión, `Offline` sin llamar; `clear()` sube una época y descarta lo que llegue después. Alta en `AppContainer` y `clear()` en `onSessionEnded`. Tests: `AiSuggestionsRepositoryImplTest` (14) y `session/SessionEndDuringAiRefreshTest` (1). `./gradlew :app:assembleDebug :app:compileDebugAndroidTestKotlin :app:testDebugUnitTest`: correcto, 86 clases y 1945 tests, 0 fallos.

## Formulario de revisión

- [x] **T-09 · `prefill` y `submit` en el ViewModel del formulario**
  - **Cubre:** RF-04, RF-05, RF-07 (CA-04, CA-05, CA-07, CA-08, CA-18, CA-19) · **Depende de:** T-03, T-05, T-08
  - **Alcance:** `MovementFormViewModel` con `prefill` (tipo, monto o vacío por otra moneda, concepto, categoría, etiqueta, fecha recortada) y `submit` opcionales; medio propuesto: último usado activo → predeterminado activo → vacío; «sin cambios» respecto a lo propuesto; resultado `Gone` que cierra la revisión. Sin parámetros, comportamiento actual.
  - **Validación:** tests nuevos en `MovementFormViewModelTest` (o `MovementFormSuggestionTest`): valores propuestos, ingreso sin categoría, categoría archivada, fecha futura, las tres opciones de medio, otra moneda, doble «Confirmar» con una sola llamada, `Gone` y fallo de movimiento; todos los tests existentes del formulario en verde.
  - **Hecho cuando:** la validación pasa.
  - **Evidencia:** 2026-12-08. `ui/movements/MovementPrefill.kt`: `MovementPrefill.fromSuggestion` (tipo, monto formateado o vacío si la moneda no es la de la familia, concepto, categoría, etiqueta, fecha con `AiReview.reviewDate`), `SuggestionReview` (texto original, confianza baja, otra moneda; sin el texto en `toString()`) y `MovementSubmitResult` (`Success`, `Failure(MovementFailure)`, `Gone`). `MovementFormViewModel` gana `prefill`, `submit`, `onSaved` y `onGone` opcionales (por defecto, `onClose` y el alta de siempre): el descarte compara con los valores con los que empezó el alta (ahora también la etiqueta, también en el alta normal); en la revisión, si el último usado no es un medio activo, pide una vez `defaultPaymentMethodId` y lo propone si está activo; `MovementFormScreen` pasa los mismos parámetros. `./gradlew :app:testDebugUnitTest --tests "…ui.movements.*"`: `MovementFormSuggestionTest` 15 tests (valores propuestos y cerrar sin cambios, cambio que pide confirmar, ingreso sin categoría, categoría y etiqueta archivadas, fecha futura, las tres opciones de medio y un fallo al pedir el predeterminado, otra moneda, confianza 0,6 y 0,7, confirmar con los valores del formulario, doble «Confirmar» con una sola llamada, `Gone`, fallo de movimiento, alta normal sin predeterminado) y los 120 de `MovementFormViewModelTest` en verde.

- [x] **T-10 · Badge, texto original y avisos en el formulario**
  - **Cubre:** RF-04, RF-06 (CA-04, CA-06, CA-17, CA-19) · **Depende de:** T-09
  - **Alcance:** `MovementFormUiState`/`MovementFormContent`: título «Revisar sugerencia», botón «Confirmar», badge «Sugerido por IA», texto original y avisos de confianza baja y de otra moneda como texto con `liveRegion`; textos en `strings.xml`.
  - **Validación:** test de UI del formulario en modo sugerencia (badge, texto, avisos visibles solo cuando tocan, descripciones para TalkBack) y regresión de los tests de UI de movimientos.
  - **Hecho cuando:** la validación pasa.
  - **Evidencia:** 2026-12-08. `MovementFormContent` en modo sugerencia (`state.suggestion`): título «Revisar sugerencia», botón «Confirmar», badge «Sugerido por IA» (icono decorativo y texto), «Lo que escribiste» con el texto original, avisos de confianza baja y de otra moneda como texto con `liveRegion` educado, y «Descartar sugerencia» si se pasa `onDiscardSuggestion` (la confirmación la pide la pantalla del texto, T-12). Textos `ai_review_*` en `strings.xml`. `./gradlew :app:connectedDebugAndroidTest -Pandroid.testInstrumentationRunnerArguments.package=…ui.movements` en el emulador Pixel 9 (API 37): 92 tests, 0 fallos, con 4 nuevos en `MovementFormContentTest` (título, badge, texto y «Confirmar»; avisos solo cuando tocan y con `LiveRegion`; «Descartar sugerencia»; el alta normal sin nada de esto). Cierre de sección: `./gradlew :app:assembleDebug :app:testDebugUnitTest :app:lintDebug` correcto (87 clases, 1960 tests, 0 fallos; lint sin errores y sin avisos en los archivos tocados).

## Pantalla del texto

- [x] **T-11 · ViewModel del texto**
  - **Cubre:** RF-02, RF-03, RF-08, RF-10 (CA-02, CA-03, CA-09, CA-10, CA-13, CA-14) · **Depende de:** T-08
  - **Alcance:** `ui/ai/AiTextViewModel.kt` y `AiTextUiState.kt`: texto, cuota, `isSuggesting`, `reviewing` con su origen («texto» o «lista») y n.º de apertura, confirmación de salir con texto, aviso de una sola vez; arranque con una sugerencia ya en revisión (origen «lista»); resultado de la revisión (cerrada, descartada, `Gone`): con origen «texto» vuelve al texto, con origen «lista» pide cerrar la ruta.
  - **Validación:** tests de `AiTextViewModelTest`: cuota disponible y agotada (también por 429), sugerir correcto y cada fallo conservando el texto, sin conexión sin llamar, una operación a la vez, cerrar, descartar y `Gone` con cada origen.
  - **Hecho cuando:** la validación pasa.
  - **Evidencia:** 2026-12-08. `AiTextViewModel` (texto, cuota `Loading/Known/Unknown` recargada al iniciar, en `ON_START` y al recuperar la conexión, `isSuggesting` fijado con `compareAndSet` antes de lanzar, `reviewing` con origen `TEXT`/`LIST` y n.º de apertura, confirmación de salir con texto y de descartar la sugerencia, aviso de una sola vez) y `AiTextExit` (`Closed`, `Saved`, `Discarded`, `Gone`, `ManualEntry`) para quien abre la ruta. `confirm` traduce `AiSuggestionFailure` al resultado del formulario. «Sugerir» exige de 1 a 500 caracteres contados tal cual (pasado de 500 no se envía aunque recortado cupiera). `AiTextViewModelTest`: 25 tests, 0 fallos (cuota disponible, agotada, desconocida y agotada por 429; sugerir correcto con el texto recortado y cada fallo conservando el texto; `Offline` solo avisa, sin llamar lo comprueba el repositorio en T-06; una operación a la vez; cerrar, descartar, descartar con fallo, `Gone` y guardado con cada origen; arranque desde la lista con la sugerencia cargada, descargándola, vencida o ausente).

- [x] **T-12 · Pantalla del texto**
  - **Cubre:** RF-02, RF-03 (CA-02, CA-03, CA-16, CA-17) · **Depende de:** T-10, T-11
  - **Alcance:** `ui/ai/AiTextScreen.kt` (entrada con estado, clave por apertura) y `AiTextContent.kt` stateless: campo con contador y foco inicial, ejemplo, aviso de privacidad, cuota, «Registrar a mano», `imePadding`; la revisión monta `MovementFormScreen` en modo sugerencia; `AiTexts.kt` traduce los fallos.
  - **Validación:** tests de `AiTextContentTest` (contador, «Sugerir» activo solo con 1 a 500, cuota agotada, avisos) y uno con `activityRule.scenario.recreate()` que conserve texto y revisión.
  - **Hecho cuando:** la validación pasa.
  - **Evidencia:** 2026-12-08. `AiTextScreen` (clave del formulario de revisión `<clave>-ai-review-<sugerencia>-<n.º>`), `AiTextContent` stateless (campo con foco inicial, ejemplo, contador anunciado como «N de 500 caracteres», aviso de privacidad, cuota con renovación hoy/mañana/fecha y `liveRegion`, «Sugerir» con indicador, «Registrar a mano», `imePadding`, diálogos de salir y de descartar, avisos por snackbar) y `AiTexts.kt` (mensaje por fallo y texto de la cuota con plurales). `./gradlew :app:connectedDebugAndroidTest -Pandroid.testInstrumentationRunnerArguments.package=…ui.ai` en el emulador Pixel 9 (API 37): 10 tests, 0 fallos (9 en `AiTextContentTest` y `AiTextLifecycleTest`, que recrea la actividad con texto escrito y con la revisión abierta, con el ViewModel real). Cierre de sección: `./gradlew :app:assembleDebug :app:testDebugUnitTest :app:lintDebug` correcto (88 clases, 1985 tests, 0 fallos; lint sin errores y sin avisos en los archivos tocados).

## Pestaña «IA» y navegación

- [x] **T-13 · Pestaña «IA»: ViewModel y contenido**
  - **Cubre:** RF-01, RF-03, RF-09 (CA-03, CA-10, CA-11, CA-17) · **Depende de:** T-08
  - **Alcance:** `ui/ai/AiTabViewModel.kt`, `AiTabUiState.kt`, `AiTabScreen.kt` y `AiTabContent.kt` stateless: cuota, lista de pendientes (texto, monto, tiempo restante; vencidas ocultas, `expiresAt` descendente), descartar con confirmación y `busyId`, estado vacío con invitación al «+», error con «Reintentar»; recarga en `ON_START` y al recuperar conexión (primera emisión ignorada).
  - **Validación:** tests de `AiTabViewModelTest` (carga, vacío, error, descartar, `Gone`, una operación a la vez, recargas) y de `AiTabContentTest` (estados, confirmación, descripciones para TalkBack).
  - **Hecho cuando:** la validación pasa.
  - **Evidencia:** 2026-12-08. `AiTabViewModel` (combina la cuota y las pendientes del repositorio con el estado local en un `StateFlow`; recarga al iniciar, en `ON_START` y al recuperar la conexión, sin solapar recargas; descartar con confirmación y `busyId` fijado con `compareAndSet`; `Gone` avisa y la sugerencia sale de la lista; un rechazo por rol llama a `onInsufficientRole`), `AiTabScreen` (reloj de 30 s para el tiempo restante) y `AiTabContent` stateless (cuota con `liveRegion`, filas con texto, monto y «Vence en N horas/minutos», acción «Revisar» para TalkBack y descartar con descripción propia, vacío con invitación al «+», error con «Reintentar»). `AiTabViewModelTest`: 11 tests, 0 fallos. `AiTabContentTest`: 7 tests, 0 fallos en el emulador Pixel 9 (API 37).

- [x] **T-14 · Etiqueta «IA», «+» de la pestaña y ruta**
  - **Cubre:** RF-01, RF-07 (CA-01, CA-10) · **Depende de:** T-12, T-13
  - **Alcance:** `tab_assistant` = «IA» (el enum `Assistant` no cambia); hueco `assistantContent` en `MainScreen`; «+» también en la pestaña «IA», que llama a `openAiText()`; tocar una pendiente llama a `openAiText(id)`; `MovementRoute.AiText(suggestionId)` en `openRoute`/`managementBack`; `MainNotice.AiMovementSaved` y `closeManagement` tras confirmar. El «+» de Inicio y Movimientos y el alta desde el dashboard no cambian.
  - **Validación:** tests de `MainViewModelTest` (ruta con y sin sugerencia, atrás, aviso), `MainBottomBarTest` (etiqueta «IA» y tamaño con fuente grande) y `MainScreenBehaviorTest` («+» de la pestaña «IA» abre la IA; el de Inicio y Movimientos, el alta manual; el dashboard sigue abriendo el alta); regresión de `MainScreenTest`.
  - **Hecho cuando:** la validación pasa.
  - **Evidencia:** 2026-12-08. `tab_assistant` = «IA»; `MovementRoute.AiText(suggestionId)` en `openRoute`/`managementBack`; `MainViewModel.openAiText` y `onAiTextExit` (cerrar vuelve a la pestaña; guardar, descartar desde la lista y `Gone` con aviso `MainNotice.AiMovementSaved`/`AiSuggestionDiscarded`/`AiSuggestionGone`; «Registrar a mano» cambia al alta de la 007 con una instancia nueva); hueco `assistantContent`; el «+» de la pestaña «IA» se lee «Escribir con IA» y el de Inicio y Movimientos sigue siendo «Agregar». `MainViewModelTest`: 4 tests nuevos, 0 fallos. `./gradlew :app:connectedDebugAndroidTest` con los paquetes `ui.ai` y `ui.main` en el Pixel 9: 100 tests, 0 fallos (etiqueta «IA» en `MainBottomBarTest` con fuente máxima y pantalla estrecha, nuevo test del «+» por pestaña en `MainScreenBehaviorTest` y regresión de `MainScreenTest`; el alta desde el dashboard la cubren los tests existentes). Cierre de sección: `./gradlew :app:assembleDebug :app:testDebugUnitTest :app:lintDebug` correcto (89 clases, 2000 tests, 0 fallos; lint sin errores y sin avisos en los archivos tocados).

## Cierre

- [x] **T-15 · Suite completa**
  - **Cubre:** regresión · **Depende de:** T-14
  - **Alcance:** compilar, tests JVM, lint y tests de UI.
  - **Validación:** `./gradlew :app:assembleDebug :app:testDebugUnitTest :app:lintDebug` y `./gradlew :app:connectedDebugAndroidTest` con emulador.
  - **Hecho cuando:** todo pasa o los fallos ajenos quedan identificados con evidencia.
  - **Evidencia:** 2026-12-08. `./gradlew :app:assembleDebug :app:testDebugUnitTest :app:lintDebug` correcto (89 clases, 2000 tests, 0 fallos; lint sin errores). `./gradlew :app:connectedDebugAndroidTest` en el emulador Pixel 9 (API 37): 685 tests, 1 fallo y 1 omitido. El fallo, `MovementFormContentTest.backWithTheDiscardDialogOpenKeepsEditing`, fue de foco de ventana del emulador (`RootViewWithoutFocusException`): la clase entera pasó dos veces seguidas por separado (47/47). El omitido es `AuthWiringTest`, que solo corre con credenciales pasadas como argumento.

- [x] **T-16 · Documentación**
  - **Cubre:** documentación del proyecto · **Depende de:** T-15
  - **Alcance:** `AGENTS.md` (arquitectura de IA, cambio del formulario, pestaña «IA» y su «+»), `docs/ROADMAP.md` y `README.md` si corresponde.
  - **Validación:** lectura contra el código implementado.
  - **Hecho cuando:** la validación pasa.
  - **Evidencia:** 2026-12-08. `AGENTS.md`: nueva sección «Registro por texto con IA» (repositorio en memoria, rutas §3.7, reglas de `AiReview`, reutilización del formulario con `prefill`/`submit`, pestaña y pantalla del texto con sus claves) y navegación (`MovementRoute.AiText`, `openAiText`, `onAiTextExit`, hueco `assistantContent`, el «+» de la pestaña «IA»). `docs/ROADMAP.md` (fila 15) y `README.md` (tabla de funcionalidades). Revisado contra el código.

- [x] **T-17 · Prueba de extremo a extremo**
  - **Cubre:** CA-01 a CA-19 · **Depende de:** T-15
  - **Alcance:** recorrido en el emulador con el backend local e IA real: pestaña «IA» y su «+», el «+» de Inicio sin cambios, flujo completo, corrección y confirmación, descartar, retomar pendientes, cuota (bajando `AI_DAILY_LIMIT` en el backend local), modo avión, corte de red al confirmar, sugerencia vencida o resuelta en otra cuenta, dos cuentas en la misma familia (CA-12), cambio de moneda con una pendiente (CA-19), recreación, proceso terminado y fuente máxima.
  - **Validación:** tabla por criterio con resultado y lo que quede sin verificar.
  - **Hecho cuando:** la validación pasa.
  - **Evidencia:** 2026-12-08, en el emulador Pixel 9 (API 37) con el backend local (base local, IA real con Groq) y el usuario de prueba `DEV_TEST`; los datos creados se borraron al terminar.

  | Criterio | Resultado | Cómo |
  | --- | --- | --- |
  | CA-01 | Cumple | Barra con «IA»; su «+» («Escribir con IA») abre la pantalla del texto; el «+» de Inicio y Movimientos («Agregar») y la tarjeta Salud del dashboard abren «Nuevo movimiento». |
  | CA-02 | Cumple (tests) | Contador «0/500» y «34/500» en ejecución; los límites 500/501 en `AiTextContentTest`. |
  | CA-03 | Cumple en parte | Restantes y renovación en la pestaña y la pantalla (30 → 21 a lo largo de la prueba; un texto no reconocido y uno sin conexión no gastan). La cuota agotada no se forzó en ejecución (habría que bajar `AI_DAILY_LIMIT` y reiniciar el backend): cubierta por `AiTextViewModelTest` y `AiTextContentTest`. |
  | CA-04 | Cumple | «Gaste 18500 en farmacia hoy» → gasto, 18500, concepto, Salud, hoy; badge «Sugerido por IA» y «Lo que escribiste». |
  | CA-05 | Sin verificar en ejecución | La IA real no propone categorías archivadas ni fechas futuras a demanda; cubierto por `AiReviewTest` y `MovementFormSuggestionTest`. |
  | CA-06 | Cumple | «pague 5000 por algo» (sin categoría) muestra «Revisa los datos: la IA no está segura.»; las de farmacia, restaurante y transporte no. |
  | CA-07 | Cumple | Monto corregido de 12500 a 13000 y confirmado: Movimientos muestra 13000 el 7 de diciembre en Restaurantes, una sola vez; la sugerencia sale de la lista. |
  | CA-08 | Cumple | Tres toques seguidos en «Confirmar»: un solo movimiento de 18500 en el backend. |
  | CA-09 | Cumple | Descartar tras «Sugerir» vuelve al texto con «Sugerencia descartada.»; descartar la abierta desde la lista vuelve a la pestaña con el mismo aviso. |
  | CA-10 | Cumple | Cerrar la revisión con «X» vuelve al texto con lo escrito; la pendiente aparece en la lista con texto, monto y «Vence en 23 horas»; al tocarla se abre su revisión. |
  | CA-11 | Cumple | Descartar desde la lista con confirmación: desaparece, «Sugerencia descartada.» y la invitación al «+». |
  | CA-12 | Sin verificar | Las cuentas de prueba locales no comparten familia; habría que invitar a `DEV_TEST2`. |
  | CA-13 | Cumple en parte | Modo avión: «Necesitas conexión para usar la IA. Lo escrito se conserva.» sin gastar cuota; «hola que tal»: «No se entendió el texto…» con el texto conservado. Fallo del proveedor y cuota agotada: solo en tests. |
  | CA-14 | Cumple | Confirmada por la API y su movimiento borrado: al confirmar en la app, «Esa sugerencia ya no está disponible.», vuelve a la pestaña y sale de la lista. Confirmada por la API sin borrar: el backend devuelve el mismo movimiento (idempotente) y la app avisa «Movimiento guardado.» sin duplicar. La vencida que dejó T-06 sigue en `GET /suggestions` y la pestaña no la muestra. |
  | CA-15 | Cumple en parte | Confirmar en modo avión avisa y conserva la revisión; al volver la conexión «Confirmar» guarda («Movimiento guardado.»). El corte justo después de enviar no se puede provocar con precisión; la idempotencia se probó en T-06. |
  | CA-16 | Cumple | Recrear la actividad (cambio de tema) con la revisión abierta la conserva, y también el texto; con el proceso terminado en segundo plano se vuelve a Inicio y la sugerencia sigue en la lista. |
  | CA-17 | Cumple en parte | Fuente al máximo (2,0): la pestaña y la pantalla del texto sin cortes. TalkBack con voz: T-18. |
  | CA-18 | Cumple en parte | Propone el último usado (Efectivo). Archivado con predeterminado y sin ninguno: solo en `MovementFormSuggestionTest`. |
  | CA-19 | Sin verificar en ejecución | No se cambió la moneda de la familia de prueba; cubierto por `AiReviewTest` y `MovementFormSuggestionTest`. |

  Observación: con «con tarjeta de credito» en el texto el medio propuesto siguió siendo el último usado, como fija RF-05 (la IA no propone medio de pago).

- [x] **T-18 · TalkBack con voz**
  - **Cubre:** CA-17 · **Depende de:** T-17
  - **Alcance:** la persona recorre el flujo con TalkBack (el emulador no deja leer la voz).
  - **Validación:** confirmación de la persona.
  - **Hecho cuando:** la persona lo confirma.
  - **Evidencia:** 2026-12-08. La persona recorrió el flujo con TalkBack en el emulador y confirmó que todo se lee bien («todo probado»).
