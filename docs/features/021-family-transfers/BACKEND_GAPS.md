# Brechas de backend — 021 Transferencias entre familias

**Estado:** Aprobado junto con `PLAN.md` (2026-12-26). BG-01 a BG-05 y BG-09 están en `main` del
backend (rocio-plata/familyFinAI-backend#184); BG-06 a BG-08 y BG-10, en su rama `feat/ai-transfers`, sin publicar.

## Punto de partida

Revisado **leyendo el código** de `familyFinAI-backend` (2026-12-26), sin ejecutarlo:

- `financial_items` no relaciona movimientos entre sí. Crear, editar, reclasificar y eliminar trabajan sobre un solo
  movimiento de una sola familia, y `FinancialItemRepository.save`/`delete` no aceptan una transacción.
- Existe `UnitOfWork` (`src/platform/db/unit-of-work.ts`), que ya usa `AcceptInvitationUseCase`: guarda dentro de la
  transacción y publica los eventos después.
- `requireFamilyMembership` comprueba una sola familia, la de la ruta.
- Los errores de dominio pueden llevar `details` (`src/platform/http/error-handler.ts`).
- El parser por texto solo admite `EXPENSE`/`INCOME`; al modelo le llegan el texto, la fecha, la moneda y los nombres
  de categorías y etiquetas. `confirm` es idempotente por `confirmedItemId`.
- `CreateFinancialItemUseCase` y `ReclassifyFinancialItemUseCase` **no comprueban que la categoría sea de la familia**
  del movimiento; el medio de pago sí se comprueba (BG-09).
- Confirmar y descartar una sugerencia comprueban la familia, pero **no que sea de quien la pidió** (BG-10).

## Brechas

| ID | Brecha | Entrega | Estado |
| --- | --- | --- | --- |
| BG-01 | No se pueden crear las dos partes de una transferencia como una sola operación | A | Resuelta, en `main` |
| BG-02 | Los movimientos no dicen si son parte de una transferencia ni quién puede gestionarla | A | Resuelta, en `main` |
| BG-03 | No se pueden leer las dos partes juntas | A | Resuelta, en `main` |
| BG-04 | No se pueden editar ni eliminar las dos partes a la vez | A | Resuelta, en `main` |
| BG-05 | Las rutas de movimientos permitirían cambiar una sola parte | A | Resuelta, en `main` |
| BG-06 | No se puede consultar la última transferencia entre dos familias | B | En la rama del backend |
| BG-07 | Las sugerencias por texto no reconocen transferencias | B | En la rama del backend |
| BG-08 | Confirmar una sugerencia solo crea un movimiento | B | En la rama del backend |
| BG-09 | Se puede asignar a un movimiento una categoría de otra familia | A | Resuelta, en `main` (hallazgo previo) |
| BG-10 | Otro miembro puede confirmar o descartar una sugerencia ajena si conoce su id | B | En la rama del backend (hallazgo previo) |

Todas las rutas van bajo `/families/:familyId`, con `authenticate` y `requireFamilyMembership`; la pertenencia a la
otra familia (*counterpart*) la comprueba el caso de uso. `direction` es siempre desde la familia de la ruta: `OUT` si
sale dinero de ella (su parte es un gasto) e `IN` si entra (un ingreso).

### BG-01 · Crear

`POST /families/:familyId/transfers` → `201`

```json
{
  "id": "uuid generado por la app",
  "direction": "OUT",
  "counterpartFamilyId": "uuid",
  "amount": 50000,
  "currency": "CLP",
  "title": "Arriendo",
  "note": "opcional",
  "occurredOn": "2026-12-26T15:00:00Z",
  "own": { "categoryId": "uuid", "tagId": null, "paymentMethodId": "uuid" },
  "counterpart": { "categoryId": "uuid", "tagId": null, "paymentMethodId": "uuid" }
}
```

- Respuesta: `{ "id", "own": <movimiento>, "counterpart": <movimiento> }`, con el formato de `GET …/items`.
- Las dos partes se guardan en **una transacción**; los `ItemRecorded` se publican después.
- **Idempotencia:** el mismo `id`, de la misma persona y con el mismo contenido, devuelve la transferencia existente.
  Con otro contenido o de otra persona, `409 FINANCIAL_TRACKING.TRANSFER_ALREADY_EXISTS`.
- Validaciones: familias distintas, pertenencia a las dos, misma moneda y, en cada lado, categoría activa **de esa
  familia** y del tipo que corresponde, etiqueta activa de esa categoría y medio activo de esa familia.
- Los errores de categoría, etiqueta y medio conservan su código y añaden `details.side`: `OWN` o `COUNTERPART`.
- También llevan `details.side` `SHARED.CURRENCY_MISMATCH` y `FINANCIAL_TRACKING.TRANSFER_CATEGORY_TYPE_MISMATCH` (`400`,
  categoría del tipo contrario). Dos familias iguales: `400 FINANCIAL_TRACKING.TRANSFER_BETWEEN_SAME_FAMILY`.
- Sin acceso a la otra familia: `403 FINANCIAL_TRACKING.COUNTERPART_FAMILY_NOT_ACCESSIBLE`, igual si no existe.

### BG-02 · Identificar en los movimientos

`GET …/items` añade `transfer` a cada movimiento (`null` si no lo es):

```json
{
  "id": "uuid",
  "direction": "IN",
  "counterpartFamilyName": "Personal",
  "counterpartFamilyId": null,
  "linked": true,
  "canManage": false
}
```

- `counterpartFamilyName` es el nombre actual. `counterpartFamilyId` solo se informa a quien pertenece a las dos.
- `linked` es falso si ya nadie pertenece a las dos familias; entonces cada parte es independiente (RF-12).
- `canManage` es cierto si quien consulta pertenece a las dos, o si `linked` es falso.
- La consulta resuelve familias y miembros por lotes, no una vez por movimiento.

### BG-03 · Leer las dos partes

`GET /families/:familyId/transfers/:transferId` → `{ "id", "own", "counterpart" }`. Solo para quien pertenece a las
dos; si no, o si las partes ya están separadas, `403 FINANCIAL_TRACKING.TRANSFER_NOT_MANAGEABLE`.

### BG-04 · Editar y eliminar

- `PATCH /families/:familyId/transfers/:transferId`: todos los campos opcionales (al menos uno): `amount` con
  `currency`, `title`, `note` (`null` la quita), `occurredOn`, `own` y `counterpart`, cada uno con `categoryId` y
  `tagId` juntos y/o `paymentMethodId`. Una transacción para todo. Lo archivado que no se envía se conserva.
- `DELETE /families/:familyId/transfers/:transferId` → `204`; elimina las dos partes en una transacción.
- `404 FINANCIAL_TRACKING.TRANSFER_NOT_FOUND`, `403 …TRANSFER_NOT_MANAGEABLE`.
- Los eventos existentes de cada parte se publican después de la transacción.

### BG-05 · Proteger las rutas actuales

Con una parte vinculada, `PATCH …/items/:id`, `PATCH …/items/:id/category` y `DELETE …/items/:id` responden
`409 FINANCIAL_TRACKING.ITEM_BELONGS_TO_TRANSFER`. Si `linked` es falso funcionan como hoy, y el primer cambio marca la
separación como **definitiva**: si alguien vuelve a estar en las dos familias, no se unen de nuevo partes que ya pueden
ser distintas.

### BG-06 · Última transferencia

`GET /families/:familyId/transfers/latest?counterpartFamilyId=&direction=` → la última que registró quien consulta, con
el formato de BG-03, o `204` si no hay. Ordena por `occurredOn` y después por `createdAt`; las
separadas no cuentan. Sin acceso a la otra familia, `403 COUNTERPART_FAMILY_NOT_ACCESSIBLE`.

### BG-07 · Sugerir

`POST …/suggestions/text` acepta `supportsTransfers: true`. Sin él, todo sigue igual, así que una versión anterior de
la app no recibe transferencias. La sugerencia, también en `GET …/suggestions`, añade:

```json
"transfer": { "direction": "OUT", "counterpartFamilyId": "uuid o null", "issue": null }
```

- `issue`: `AMBIGUOUS_FAMILY` u `OTHER_CURRENCY`, con `counterpartFamilyId` nulo. `suggestedType`, categoría y etiqueta
  son los de la familia de la ruta.
- Al modelo se le envían además los **nombres** de las demás familias de la persona (P-09), nunca ids ni otros datos; los
  nombres se tratan como datos, no como instrucciones.
- El modelo solo nombra las familias entre las que se mueve dinero y el backend las resuelve: ninguna = gasto o ingreso
  normal; una = transferencia; varias, un nombre repetido, o un texto que encaja igual con otra familia = `AMBIGUOUS_FAMILY`.
- Al leer una pendiente se vuelve a comprobar el acceso a la otra familia; si se perdió, llega como `AMBIGUOUS_FAMILY`; si
  cambió de moneda, como `OTHER_CURRENCY`.
- Los recibos nunca producen transferencias.

### BG-08 · Confirmar

`POST …/suggestions/:id/confirm` acepta `transfer: { direction, counterpartFamilyId, counterpart: { categoryId, tagId,
paymentMethodId } }`; los demás campos son los de la familia de la ruta.

- Con `transfer` se crean las dos partes con el caso de uso de BG-01 y **el id de la sugerencia como id de la
  transferencia**, así que un reintento no duplica aunque fallara el guardado de la sugerencia. Responde como BG-01.
- Sin `transfer` crea un movimiento normal, aunque se hubiera sugerido una transferencia. Una sugerencia de gasto o
  ingreso por texto también se puede confirmar con `transfer`; una de recibo, no
  (`400 AI_ASSISTANCE.TRANSFER_FROM_RECEIPT`). Con `transfer`, `paymentMethodId` es obligatorio.

### BG-09 y BG-10 · Hallazgos previos

BG-09 se corrige al extraer la validación de categoría, etiqueta y medio que comparten movimientos y transferencias:
una categoría de otra familia responde `CATEGORY_NOT_FOUND`. BG-10 se corrige al tocar `confirm`: una sugerencia ajena
responde `SUGGESTION_NOT_FOUND`, también al descartar.

## Persistencia propuesta

- Tabla `transfers`: `id`, `source_family_id`, `destination_family_id`, `created_by`, `separated_at` (nulo) y
  `created_at`.
- `financial_items.transfer_id` nulo, con referencia a `transfers` e índice único `(transfer_id, type)`: como mucho un
  gasto y un ingreso por transferencia.
- `suggestions`: `is_transfer` (falso), `counterpart_family_id` y `transfer_issue`, ambos nulos.
- Las migraciones solo añaden, así que se despliegan antes que la app y los datos actuales no cambian.
