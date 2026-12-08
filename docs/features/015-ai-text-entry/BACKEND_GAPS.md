# Brechas de backend — spec 015-ai-text-entry

Revisado el 2026-12-07 **leyendo el código** de `familyFinAI-backend` (`main`,
`15f938a`), contexto `src/contexts/ai-assistance`. Nada se ha probado en ejecución.

**Segunda revisión (2026-12-07):** `main` en `45b90ff` (PR 170, parser con Groq) y
la rama `feature/ai-gemini-provider` en `9c11e0f` (parser con Gemini, aún sin
mergear). Solo lectura de código; la prueba real de Gemini la registra el propio
backend en `docs/pendientes.md`, no se ha probado desde la app.

**Tercera revisión (2026-12-08):** `main` en `87fa7ef` (PR 171, Gemini, y PR 172,
`c1e5611`, «close the AI text entry backend gaps»). Comprobado leyendo el código y
los tests del commit; nada probado en ejecución desde la app. **Todas las brechas
están resueltas en el backend.** El contrato de la app (`docs/backend/`) se
actualizó con las secciones de IA y el nuevo `GET …/me/default-payment-method`.

| ID | Brecha | Estado | Evidencia |
| --- | --- | --- | --- |
| BG-01 | No hay IA real: el texto lo procesa un parser falso que solo extrae el primer número con una expresión regular. Siempre propone gasto, sin categoría, sin etiqueta, sin concepto (`title: null`), fecha de hoy y confianza 0,5. Un texto sin número responde `AI_ASSISTANCE.UNPARSEABLE_TEXT`. | **Resuelta en el backend** (`main`): Groq y Gemini ya están en `main`; proponen tipo, monto en la moneda de la familia, fecha, categoría y etiqueta activas y concepto. `AI_PROVIDER` sigue en `fake` por defecto: falta saber qué proveedor usa producción | `llm-natural-language-parser.adapter.ts`; `buildNaturalLanguageParser`; `.env.example` |
| BG-02 | La sugerencia usa siempre `Currency.default()` (CLP), no la moneda de la familia; con decimales («15,99») genera un monto no entero. Al confirmar, un `amount` sin `currency` se toma como CLP. | **Resuelta en el backend** (`c1e5611`): el parser falso también usa la moneda de la familia y `confirm` sin `currency` usa la de la sugerencia | `FinancialTrackingExpenseParsingCatalog`; `toMinorUnits`; ruta `confirm` (`body.currency ?? "CLP"`) |
| BG-03 | `confirm` no acepta `paymentMethodId` ni `note` (brecha S3 del contrato): el movimiento se crea con el medio predeterminado del usuario, que la app no puede leer (BG-01 de la 006), o falla con `NO_DEFAULT_PAYMENT_METHOD_SET`. | **Resuelta en el backend** (`c1e5611`): `confirm` acepta `paymentMethodId` y `note` con las reglas del alta de movimientos. Además, `GET …/me/default-payment-method` permite leer el medio predeterminado (resuelve también BG-01 de la 006) | Ruta `confirm` y `ConfirmSuggestionUseCase` sin cambios |
| BG-04 | La respuesta no incluye el tipo propuesto (`EXPENSE`/`INCOME`) aunque la entidad lo tiene; el tipo final lo decide la categoría. | **Resuelta en el backend** (`c1e5611`): la sugerencia trae `type` | `serializeSuggestion` sin cambios |
| BG-05 | `confirm` no es idempotente: si se pierde la respuesta, el reintento da `AI_ASSISTANCE.SUGGESTION_NOT_PENDING` y la app no sabe qué movimiento se creó. | **Resuelta en el backend** (`c1e5611`): reintentar `confirm` devuelve el mismo movimiento; si ese movimiento se eliminó, `SUGGESTION_NOT_PENDING`. Dos confirmaciones simultáneas no están protegidas: la app ya permite una sola operación a la vez | `ExpenseSuggestion.ensurePending` sin cambios |
| BG-06 | Los errores usan dos prefijos (`AI.*` y `AI_ASSISTANCE.*`), y `UNPARSEABLE_TEXT`, `PROVIDER_UNAVAILABLE` y `USAGE_LIMIT_EXCEEDED` no están en el diccionario del contrato. | **Resuelta en el backend** (`c1e5611`): todo el contexto usa `AI_ASSISTANCE.*` y el contrato documenta todos los errores | `docs/api-contract.md` y `openapi.yaml` del backend |
| BG-07 | `AI_ASSISTANCE.PROVIDER_UNAVAILABLE` cae en el estado por defecto 400 en vez de 503. | **Resuelta en el backend** (`main`): responde 503 y es reintentable | `domain-error-http-status.ts` |
| BG-08 | `resetsAt` de la cuota se calcula como la medianoche UTC siguiente, mientras el día se cuenta en `AI_USAGE_TIMEZONE` (America/Santiago): la hora de renovación mostrada puede no coincidir con la real. | **Resuelta en el backend** (`c1e5611`): `resetsAt` es la medianoche siguiente en `AI_USAGE_TIMEZONE`, con cambio de horario | `AiUsagePolicy.nextDay` sin cambios |
| BG-09 | El parser con IA nunca propone etiqueta (`suggestedTagId: null`). | **Resuelta en el backend** (`c1e5611`): con IA real propone una etiqueta activa de la categoría; el parser falso no | `LlmNaturalLanguageParser.parse` |
| BG-10 | La confianza ya no la informa el modelo: es 0,8 si se encontró categoría y 0,5 si no. | **Resuelta en el backend** (`c1e5611`): la confianza se gradúa (base 0,5; +0,3 categoría, +0,05 etiqueta, +0,1 concepto; −0,1 por categoría inexistente o fecha inválida o futura). Sin categoría nunca supera 0,6 y con categoría nunca baja de 0,7 | `CONFIDENCE_WITH_CATEGORY` / `CONFIDENCE_WITHOUT_CATEGORY` |

## Qué queda antes del PLAN

- Nada bloqueante en el backend. Falta saber qué `AI_PROVIDER` usa producción
  (Render) para probar de extremo a extremo con IA real; en local se puede probar
  con `groq` o `gemini` y su clave en el `.env` del backend.

## Pendiente en la app

- El aviso de privacidad de la spec («el texto se envía para procesarlo con IA») cubre
  lo que pide `docs/pendientes.md` del backend.
- La lectura del medio predeterminado también desbloquea BG-01 de la 006 y el
  pendiente de «Perfil» (011); no forma parte de esta spec.
