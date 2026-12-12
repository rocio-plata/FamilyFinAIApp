# Brechas de backend — spec 017-ai-receipt-entry

Primera revisión el 2026-12-11 **leyendo el código** de `familyFinAI-backend` (`main`,
`dbb6fc3`), contexto `src/contexts/ai-assistance`.

**Segunda revisión (2026-12-11):** rama `feat/ai-receipt-gaps`, commit `4ad8bd0`
(«read receipts with a vision model»), mergeada a `main` con el PR 175 (`732c869`,
comprobado el 2026-12-11). Comprobado leyendo
el código y los tests del commit; nada probado en ejecución desde la app. BG-01 a BG-04
están resueltas en el backend y BG-05 queda documentada. La copia del contrato de la app
(`docs/backend/`) se actualizó con esos cambios.

| ID | Brecha | Estado | Evidencia |
| --- | --- | --- | --- |
| BG-01 | No había lectura real del recibo: `FakeReceiptScanner` no miraba la imagen y sacaba el monto del nombre del archivo o **de su tamaño en bytes**. | **Resuelta en el backend** (`4ad8bd0`): `LlmReceiptScanner` lee la imagen con un modelo con visión en Groq o Gemini, elegido con `AI_RECEIPT_PROVIDER` (independiente de `AI_PROVIDER`). Sigue en `fake` por defecto (sin leer la imagen: comercio del nombre del archivo y 1000 unidades menores si no trae número). Falta probar con fotos reales y fijar el proveedor de producción; el modelo de visión por defecto de Groq está en *preview* | `llm-receipt-scanner.adapter.ts`; `ai-provider-config.ts`; `.env.example`; `docs/pendientes.md` del backend |
| BG-02 | La moneda estaba fija en CLP. | **Resuelta en el backend**: el escáner real y el falso usan la moneda de la familia | `catalog.currency` en ambos escáneres |
| BG-03 | Confianza fija en 0,5 y sin categoría ni etiqueta propuestas. | **Resuelta en el backend**: la IA elige entre los nombres de categorías y etiquetas de gasto activas; lo que la familia confirmó antes para ese comercio tiene prioridad si sigue activo. Confianza graduada como en texto: 0,5 de base; +0,3 categoría, +0,05 etiqueta, +0,1 comercio; −0,1 por categoría inexistente o fecha no leída, inválida o futura (entonces la fecha es hoy). Sin categoría nunca supera 0,6 y con categoría nunca baja de 0,7, así que el umbral de 0,7 de la 015 sirve igual | `receipt-confidence.ts`; `scan-receipt.usecase.ts` |
| BG-04 | Sin `AI_ASSISTANCE.PROVIDER_UNAVAILABLE` (503) documentado para recibos. | **Resuelta en el backend**: documentado en el contrato y en el OpenAPI (con 429); el cliente de IA es el mismo que en texto | `docs/api-contract.md`, `docs/openapi.yaml` |
| BG-05 | `receiptImageRef` es el nombre de archivo que envía el cliente y la imagen no se guarda. | **Informativa, documentada**: el contrato dice que no es una referencia descargable. La app envía un nombre genérico y no muestra la imagen desde pendientes (RF-03, RF-08) | `ai-assistance.routes.ts`; `openapi.yaml` (`receiptImageRef`) |

## Comprobado sin brecha

- Comparte cuota (`assertAvailable`/`consume`), vencimiento de 24 h, listado de
  pendientes, `confirm` (con medio de pago, nota e idempotencia) y descarte con las
  sugerencias de texto.
- Valida la firma de bytes (JPEG, PNG, WebP), `files: 1` y 10 MB; el campo debe
  llamarse `file`. La imagen se envía al proveedor en base64, así que una imagen más
  ligera (RF-03) también acorta la espera.
- La respuesta trae `source: "RECEIPT"`, `type: "EXPENSE"`, `merchantName` y `title`
  (igual al comercio, o «Comercio desconocido»), sin `rawInput`.
- Un recibo sin total legible o una respuesta del modelo que no se puede interpretar
  da `AI_ASSISTANCE.UNREADABLE_RECEIPT`. El prompt pide ignorar instrucciones que
  aparezcan en la imagen.
- Con IA real se envían al proveedor la imagen, la fecha de hoy, la moneda y los
  nombres de categorías y etiquetas de gasto (nunca ids ni datos de la cuenta); el
  aviso de RF-10 lo cubre (pendiente del backend «Informar en la app que la foto del
  recibo se envía a un proveedor externo»).

## Qué queda antes del PLAN

- Nada bloqueante: los cambios están en `main` (PR 175) y la persona configuró
  `AI_RECEIPT_PROVIDER` en el `.env` local del backend (2026-12-11). Falta saber qué
  proveedor usará producción.
