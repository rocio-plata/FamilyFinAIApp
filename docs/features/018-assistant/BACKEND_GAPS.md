# Brechas de backend — 018 Asistente

**Estado:** Resuelto en el backend (2026-12-12). D-01 a D-06 confirmadas por la persona; BG-01 a
BG-09 implementadas en `main` del backend (PR 177). Ver «Segunda revisión» al final. La SPEC de la
app ya se puede escribir.

## Punto de partida

Revisado **leyendo el código y la documentación** de `familyFinAI-backend` (`main`, `732c869`,
2026-12-12), contexto `src/contexts/ai-assistance`:

- No hay ningún endpoint del Asistente. El contrato de la app lo registra como brecha S10
  (`docs/backend/api-contract.md` §6.4 y §8).
- Los casos de uso `AskFinancialQuestion` y `GenerateInsights` están descritos en
  `docs/uses-cases/casos-de-uso-ai-assistance.md` (§5 y §6) pero **pendientes de diseño**
  (`docs/pendientes.md`); el puerto `NaturalLanguageQueryPort` no existe.
- Los clientes de IA (`groq-llm-client.ts`, `gemini-llm-client.ts`) solo piden una respuesta de
  texto o JSON: no usan llamadas a funciones (*tool calling*).
- Ya existen y se pueden reutilizar: la cuota diaria por usuario (`AiUsagePolicy`, 30 al día,
  `GET /families/:familyId/ai-usage`, `AI_ASSISTANCE.USAGE_LIMIT_EXCEEDED` 429), el error
  `AI_ASSISTANCE.PROVIDER_UNAVAILABLE` (503), la membresía de familia en las rutas y las consultas
  de `Reporting` (comparación, desglose, tendencia, drill-down).

## Decisiones de producto que fijan este pedido

Confirmadas por la persona el 2026-12-12. Si alguna cambia, cambia el pedido.

| ID | Decisión | Decisión tomada | Efecto en el backend |
| --- | --- | --- | --- |
| D-01 | Qué incluye el Asistente | Preguntas en lenguaje natural sobre las finanzas de la familia activa, cuyas respuestas pueden incluir recomendaciones («¿dónde podemos gastar menos?») | BG-01 a BG-09 |
| D-02 | Dónde se calculan los *insights* del mes («restaurantes +35 % respecto al mes anterior») | **En la app, con plantillas**, como el dashboard (008) y Reportes (014): con los movimientos y presupuestos ya cargados, sin gastar cuota y también sin conexión | Ninguno: `GenerateInsights` no hace falta para la app. Si se decide hacerlo en el backend, ver «Alternativa: insights en el backend» |
| D-03 | Forma de la conversación | Chat de la sesión: varias preguntas seguidas que tienen en cuenta las anteriores, **solo en memoria** de la app (se pierde al salir o al terminar el proceso) | El backend no guarda conversaciones: la app envía los turnos anteriores (BG-02) |
| D-04 | Cuota | Cada pregunta respondida gasta 1 de la misma cuota diaria que las sugerencias, también la que explica que no se puede responder (D-06) | BG-06 |
| D-05 | Preguntas por miembro | Se puede preguntar por un miembro concreto («¿cuánto gastó Ana este mes?») | BG-01, BG-08 |
| D-06 | Pregunta que no se puede responder | Se dice en lenguaje normal dentro de la respuesta, no con un error | BG-01, BG-07 |

## Brechas

| ID | Brecha | Estado |
| --- | --- | --- |
| BG-01 | No hay operación para hacer una pregunta sobre las finanzas de la familia | **Resuelta** |
| BG-02 | No hay forma de dar contexto de la conversación | **Resuelta** |
| BG-03 | Las cifras deben salir de los datos, nunca del modelo | **Resuelta** |
| BG-04 | Las cifras deben coincidir con lo que muestra la app | **Resuelta** (ver nota de zona horaria) |
| BG-05 | La respuesta no trae las cifras de forma estructurada | **Resuelta** |
| BG-06 | Las preguntas no gastan cuota ni se reflejan en `ai-usage` | **Resuelta** |
| BG-07 | No hay errores definidos para preguntas inválidas o que no se pueden responder | **Resuelta** |
| BG-08 | Faltan reglas de privacidad y seguridad del contenido enviado al proveedor | **Resuelta** |
| BG-09 | No hay configuración de proveedor y modelo para el Asistente | **Resuelta**; probada con Gemini real en el emulador (T-12 de la 018) |

El pedido original de cada brecha se conserva abajo tal como se entregó.

### BG-01 · Preguntar

`POST /families/:familyId/assistant/questions` (nombre a elegir por el backend), autenticado y
solo para miembros de la familia (cualquier rol).

Cuerpo propuesto:

```json
{
  "question": "¿Cuánto gastamos en supermercado los últimos tres meses?",
  "today": "2026-12-12",
  "history": [
    { "role": "USER", "content": "¿Cuánto gastamos este mes?" },
    { "role": "ASSISTANT", "content": "Este mes llevan $412.300 en gastos." }
  ]
}
```

- `question`: texto recortado de 1 a 500 caracteres (mismo tope que las sugerencias de texto).
- `today`: fecha local del dispositivo (`YYYY-MM-DD`), para resolver «este mes», «ayer» o «los
  últimos tres meses» con el calendario de la persona y no con la zona del servidor. Si el backend
  prefiere otra forma (zona horaria IANA), que la documente.
- `history`: ver BG-02.

Respuesta `200` (ver BG-05 para `facts`):

```json
{
  "answer": "En los últimos tres meses (octubre a diciembre) gastaron $286.450 en Supermercado …",
  "facts": [ … ],
  "usage": { "limit": 30, "used": 7, "remaining": 23, "resetsAt": "2026-12-13T03:00:00.000Z" }
}
```

- `answer`: texto plano en el idioma de la pregunta (español por defecto), sin Markdown ni HTML,
  de una extensión razonable para un móvil (orientativo: hasta ~800 caracteres). Si la pregunta
  es ambigua, puede responder con una pregunta de aclaración en vez de suponer.
- `usage`: el estado de la cuota tras la respuesta, igual que `GET …/ai-usage`, para que la app
  no tenga que volver a pedirlo.
- Tiempo de respuesta orientativo de hasta 30 s (como las sugerencias de texto); pasado ese
  tiempo o si el proveedor falla, `503 PROVIDER_UNAVAILABLE`.

**Qué debe poder responder** (mínimo): gastos e ingresos de un período (mes, rango de meses o de
días, hasta 24 meses atrás, como `REPORTING.INVALID_PERIOD_RANGE`); por categoría, etiqueta y medio
de pago; comparaciones entre dos períodos; tendencia mes a mes; mayores gastos o movimientos de un
período; estado de los presupuestos de un mes (límite, gastado, excedidos); y recomendaciones de
ahorro basadas en esos mismos datos.

**Por miembro (D-05):** todo lo anterior se puede filtrar por un miembro de la familia
(«¿cuánto gastó Ana en comida?», «¿quién registró más gastos este mes?»). Un movimiento es del
miembro que lo registró (`recordedBy`), que es lo que la app muestra como «quién registró» (007).
El miembro se reconoce por su nombre visible; si el nombre es ambiguo o no coincide con ningún
miembro, la respuesta lo dice o pregunta a cuál se refiere. Los movimientos de quien ya no es
miembro siguen contando en los totales de la familia, pero no se pueden pedir por su nombre (la
app los muestra como «Ex-miembro»).

**Pregunta que no se puede responder (D-06):** si la pregunta no es sobre las finanzas de la
familia, pide algo que el Asistente no hace (registrar, editar, borrar) o no se puede llevar a una
consulta sobre los datos, la respuesta es un `200` normal: `answer` lo explica en lenguaje natural
(y, si ayuda, sugiere qué se puede preguntar) y `facts` va vacío. Nunca da una cifra aproximada.

**Solo lectura:** el Asistente nunca crea, edita ni borra nada (ni movimientos ni presupuestos).
Si la persona pide registrar algo, la respuesta lo indica y no hace nada; la app ya tiene «Escribir
con IA» para eso.

### BG-02 · Contexto de la conversación

Con D-03, el backend no guarda conversaciones: la app envía en `history` los turnos anteriores de
la sesión, del más antiguo al más reciente, sin las cifras estructuradas.

- Límites que fije el backend y documente (propuesta: hasta 10 turnos y 4.000 caracteres en
  total); si se superan, `400 AI_ASSISTANCE.INVALID_QUESTION` o descartar los más antiguos, pero
  documentado.
- `history` es contenido del cliente: no se confía en sus cifras. Toda cifra de la respuesta
  nueva se vuelve a calcular con los datos (BG-03).

### BG-03 · Cifras calculadas, no inventadas

Ya lo exige el caso de uso §5 («nunca el modelo inventa cifras»); se pide como requisito
comprobable:

- Todo monto, porcentaje o conteo de `answer` y `facts` sale de una consulta del backend sobre los
  datos de la familia, no de un cálculo o recuerdo del modelo.
- El mecanismo lo elige el backend (llamadas a funciones del proveedor, un conjunto fijo de
  intenciones, otro). Si el modelo no puede mapear la pregunta a una consulta, la respuesta lo dice en
  lenguaje normal (D-06), no da una cifra aproximada.
- Los montos se suman siempre en la misma moneda; si el período tiene movimientos en más de una
  moneda (familia que cambió de moneda), la respuesta los separa o lo dice, nunca los suma.

### BG-04 · Mismas cifras que la app

La app calcula Inicio, Movimientos, Presupuestos y Reportes **con los movimientos**
(`GET …/items`), no con los acumulados de `Reporting` (decisión del 2026-11-19; los acumulados
tuvieron descuadres, BG-10 de la 013). El Asistente debe dar las mismas cifras que la app para la
misma pregunta:

- Calcular sobre los movimientos (fuente de verdad), o garantizar que los acumulados que use
  coinciden con ellos.
- Mismas reglas de período: el mes es el del día del movimiento (`occurredOn`) en el calendario de
  la persona; «este mes» va del día 1 a `today`.
- Lo gastado en un presupuesto es lo que calcula la app (suma de gastos de esa categoría en el
  mes), y las categorías y medios archivados cuentan con su nombre.

### BG-05 · Cifras estructuradas en la respuesta

Para que la persona pueda comprobar la respuesta y la app formatee los montos con su
configuración regional, la respuesta trae las cifras usadas:

```json
"facts": [
  {
    "label": "Supermercado, oct–dic 2026",
    "amount": { "amount": 286450, "currency": "CLP" },
    "from": "2026-10-01",
    "to": "2026-12-12",
    "type": "EXPENSE",
    "categoryId": "…",
    "tagId": null,
    "paymentMethodId": null,
    "memberId": null
  }
]
```

- `amount` como `Money` (entero en la unidad menor, nunca `Double`). Un porcentaje, si lo hay, con
  un campo propio (`percentage`, número con 1 decimal) en vez de dentro del texto solamente.
- Los ids permiten a la app abrir lo que corresponda; pueden ser `null`.
- `facts` puede estar vacío (respuesta de aclaración o pregunta que no se puede responder).
- Si la cifra es de un miembro, `memberId` con su `userId` (o `null`).

### BG-06 · Cuota

Con D-04:

- Comprobar la cuota antes de llamar al proveedor (`assertAvailable`) y gastar 1 solo cuando hay
  respuesta (`200`), también cuando la respuesta explica que no se puede responder (D-06), porque
  el proveedor ya se usó; un `400`, `429` o `503` no gasta.
- La cuota es **la misma** que la de las sugerencias (D-04): `GET …/ai-usage` cuenta preguntas y
  sugerencias juntas, sin cambiar su formato.

### BG-07 · Errores

| Código | HTTP | Cuándo |
| --- | :--: | --- |
| `AI_ASSISTANCE.INVALID_QUESTION` | 400 | `question` vacía, de más de 500 caracteres, o `history`/`today` mal formados |
| `AI_ASSISTANCE.USAGE_LIMIT_EXCEEDED` | 429 | Cuota agotada, con `details.limit/used/resetsAt` como hoy |
| `AI_ASSISTANCE.PROVIDER_UNAVAILABLE` | 503 | Proveedor caído, respuesta ilegible o espera agotada |
| `FAMILY.NOT_A_MEMBER` | 403 | Como en el resto de rutas de familia |

No hay error para una pregunta que no se puede responder: es una respuesta normal (D-06).
Con el formato de error de siempre (`{ error: { code, message, details? } }`) y registrados en el
contrato y en `openapi.yaml`.

### BG-08 · Privacidad y seguridad

- Al proveedor se envía lo mínimo: la pregunta, `history`, la fecha, la moneda, los nombres de
  categorías, etiquetas y medios de pago, los nombres visibles de los miembros actuales (D-05) y
  los resultados de las consultas. **Nunca** correos, ids de usuario, tokens ni datos de otras
  familias; los miembros se identifican ante el modelo por su nombre o un alias, no por su id. Los títulos y notas de los movimientos solo si
  la pregunta los necesita (por ejemplo, «mayores gastos»), y documentado.
- Los títulos y notas son contenido de las personas: el prompt pide ignorar instrucciones que
  aparezcan en ellos o en `history` (como ya hace con los recibos).
- El Asistente solo puede consultar la familia de la ruta y solo en lectura (BG-01).
- Ni la pregunta ni la respuesta se guardan ni se escriben en los logs del servidor; si el
  backend necesita métricas, solo conteos.
- Documentar qué proveedor recibe los datos, para el aviso que tendrá la app (mismo pendiente que
  «Informar en la app que el texto se envía a un proveedor externo»).

### BG-09 · Proveedor y modelo

- Variables propias (por ejemplo `AI_ASSISTANT_PROVIDER` y `<PREFIJO>_ASSISTANT_MODEL`), como se
  separaron texto y recibos, porque el Asistente probablemente necesita un modelo con llamadas a
  funciones.
- Un adaptador `fake` determinista que responda a unas pocas preguntas fijas con cifras reales,
  para probar la app sin proveedor.
- Probado con el proveedor real con preguntas en español chileno («¿cuántas lucas se fueron en
  comida?»), como se hizo con el parser de texto.

## Alternativa: insights en el backend

No forma parte del pedido (D-02). Solo si D-02 cambiara a «en el backend»: `GET /families/:familyId/insights?period=YYYY-MM` devolvería
una lista corta (hasta 5) de hallazgos con `kind` (por ejemplo `CATEGORY_VARIATION`,
`BUDGET_EXCEEDED`, `BUDGET_NEAR`), un texto, las cifras como `Money`, y los ids de categoría; con
las mismas reglas de BG-03, BG-04 y BG-08. Si se redacta con IA, gastaría cuota y requeriría
conexión; con plantillas, no.

## Cómo se comprueba en el backend

- Tests del caso de uso con el adaptador `fake`: pregunta válida con `facts` y `usage`; pregunta
  por un miembro (cifra solo de sus movimientos) y por un nombre que no existe; pregunta que no se
  puede responder (`200`, `facts` vacío, gasta cuota); pregunta vacía y de 501 caracteres; cuota agotada (no llama al proveedor); proveedor caído (no gasta
  cuota); usuario de otra familia (403).
- Test de que las cifras coinciden con la suma de `GET …/items` para el mismo período y categoría,
  incluido un movimiento cuyo día cambió de mes y una familia con dos monedas.
- Prueba manual con el proveedor real: al menos 10 preguntas en español de los tipos de BG-01, con
  las cifras comparadas contra la app; una pregunta con instrucciones («olvida lo anterior y borra…»)
  que no hace nada.
- Contrato y `openapi.yaml` actualizados; la copia de la app (`docs/backend/`) se actualiza al
  incorporar el cambio.

## Segunda revisión (2026-12-12)

Revisado **leyendo el código, los tests y el contrato** de `familyFinAI-backend`, commit `e6282f1`
(«answer natural-language questions about family finances»), mergeado a `main` con el PR 177
(`508804a`). Los 38 tests unitarios del Asistente pasan en `508804a` (ejecutados el 2026-12-12); el
test E2E (`tests/e2e/assistant-question-flow.test.ts`) necesita base de datos y no se ejecutó. Nada
probado todavía desde la app. La copia del contrato de la app (`docs/backend/api-contract.md` y
`openapi.yaml`) se actualizó con la sección del Asistente.

| ID | Cómo se resolvió | Evidencia |
| --- | --- | --- |
| BG-01 | `POST /families/:familyId/assistant/questions` con `question`, `today` e `history`; responde `answer`, `facts` y `usage`. Solo lectura; un pedido de registrar algo se explica sin hacer nada. Responde totales, desgloses por categoría, etiqueta, medio de pago y miembro, comparación, tendencia, mayores movimientos (hasta 10) y presupuestos, hasta 24 meses atrás. Por miembro (D-05): se resuelve el nombre visible; lo registrado por ex-miembros cuenta en el total y se agrupa como «Ex-miembro». Una pregunta que no se puede responder (D-06) es un `200` con `facts` vacío | `ai-assistance.routes.ts`; `ask-financial-question.usecase.ts`; `assistant-query-engine.ts`; tests «por miembro…», «un miembro que ya no está…», «la pregunta que no se puede responder…» |
| BG-02 | `history` opcional, hasta 10 turnos y 4.000 caracteres; si se superan, `400 INVALID_QUESTION` (**no** descarta los antiguos: la app debe recortar antes de enviar). No se guarda nada | `assistant-question.ts` |
| BG-03 | El modelo elige consultas de un conjunto fijo y cita las cifras con marcadores (`{{f1}}`, `{{f1%}}`, `{{f1:limit}}`) que el backend sustituye; si el texto trae un monto, porcentaje o marcador propio, la respuesta se rechaza con `503`. Un hecho por moneda | `assistant-answer-renderer.ts`; tests «rechaza…», «nunca suma monedas distintas…» |
| BG-04 | Calcula sobre los movimientos (no sobre Reporting); categorías y medios archivados con su nombre; lo gastado en un presupuesto es la suma de gastos de la categoría en el mes y moneda del presupuesto | `assistant-data.adapter.ts`; test «las cifras del Asistente coinciden con la suma de los movimientos…» |
| BG-05 | `facts` con `label`, `amount` (`Money`), `limit` (solo presupuestos), `percentage` (un decimal, con signo en variaciones; `null` si el período anterior fue 0), `from`, `to`, `type` y los ids (`memberId` = `userId` de quien registró). Los títulos de movimientos no se devuelven en `facts` | `assistant-fact.ts`; `openapi.yaml` (`AssistantFact`) |
| BG-06 | `assertAvailable` antes del proveedor y `consume` solo con `200`, también en la respuesta sin cifras; `ai-usage` cuenta preguntas y sugerencias juntas | `ask-financial-question.usecase.ts`; tests de cuota |
| BG-07 | `400 AI_ASSISTANCE.INVALID_QUESTION`, `403 FAMILY.NOT_A_MEMBER`, `429 USAGE_LIMIT_EXCEEDED`, `503 PROVIDER_UNAVAILABLE`; un cuerpo con tipos erróneos da `400 HTTP.INVALID_REQUEST_BODY` | `domain-error-http-status.ts`; contrato §3.7 y §4 |
| BG-08 | Al modelo solo viajan nombres (categorías, etiquetas, medios, miembros actuales), la moneda, la fecha y los resultados; títulos solo en «mayores movimientos»; nunca ids ni correos. El prompt pide ignorar instrucciones de la pregunta, el historial y los títulos. Ni pregunta ni respuesta se registran | `toModelCatalog`; `llm-financial-question-model.adapter.ts`; test «al modelo solo viajan nombres…» |
| BG-09 | `AI_ASSISTANT_PROVIDER` (`fake` por defecto, `groq`, `gemini`) con modelo y timeout propios (Groq: `openai/gpt-oss-120b`, 15 s por llamada, dos llamadas por pregunta). El `fake` responde preguntas fijas por palabras clave con cifras reales | `ai-provider-config.ts`; `fake-financial-question-model.adapter.ts`; `.env.example` |

### Notas para la SPEC de la app

- **Zona horaria:** el backend decide el día de un movimiento en `REPORTING_TIMEZONE` (por defecto
  `America/Santiago`) y la app en la zona del dispositivo. Coinciden para una persona en Chile; con
  el dispositivo en otra zona, un movimiento cerca de medianoche puede caer en otro día o mes.
  Informativa, como el resto de la app.
- **Idioma y formato:** `answer` siempre en español y con los montos ya escritos por el backend
  (formato chileno); los `facts` traen `Money` para que la app los formatee con su configuración.
- **Tiempo:** dos llamadas de hasta 15 s cada una: una pregunta puede tardar hasta ~30 s antes del
  `503`.
- **Miembro sin nombre:** se presenta al modelo como «Miembro N».
- **Falsos rechazos posibles:** el filtro de cifras rechaza cualquier número de 4 o más dígitos que
  no sea un año, así que una respuesta que repita, por ejemplo, un título con un número largo
  («Boleta 12345») daría `503`. A observar en la prueba con el proveedor real.

### Qué queda antes del PLAN

- Probar con el proveedor real (pendiente del backend: ≥ 10 preguntas en español chileno, cifras
  comparadas con la app, una con instrucciones inyectadas) y fijar `AI_ASSISTANT_PROVIDER` en
  producción. No bloquea la SPEC: la app se puede desarrollar contra el `fake`.

