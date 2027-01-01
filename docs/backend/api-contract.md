# Contrato de API REST — FamilyFin AI (v2, estado actual)

> **Estado del documento**
> - Las secciones 1 a 5 provienen de la lectura del código del backend por otro agente de IA y **sustituyen a mi versión v1**, que se basaba en Postman y en el plan de endpoints y daba por pendientes rutas que ya existen (Budgeting, Reporting y AI Assistance están expuestos).
> - Las secciones 6 a 9 son nuevas: **brechas entre este contrato y lo que necesita la app móvil**, **discrepancias** (incluida la colección Postman), un **mapa pantalla → endpoints** y los **códigos de error que faltan**.
> - La serialización `Money`, la validación de importes enteros, los errores 401/403 tipados, el bloqueo de cambio de moneda por actividad financiera y la validación de moneda en items y presupuestos están implementados. Lo que sigue abierto está en `docs/pendientes.md` del backend.

Este documento constituye el contrato de interfaz oficial entre el backend de **FamilyFin AI** y el cliente móvil Kotlin (Android). Define las convenciones globales, mecanismos de autenticación y autorización, estructuras de datos, códigos de error y la especificación detallada de cada endpoint disponible.

La version machine-readable del contrato esta en [docs/openapi.yaml](openapi.yaml), siguiendo OpenAPI 3.1. Puede abrirse con Swagger UI o Redoc para generar documentacion interactiva.

Swagger UI local se habilita de forma opt-in con `ENABLE_LOCAL_SWAGGER=true npm run dev` y queda disponible en `http://localhost:3000/docs`. No se registra cuando `NODE_ENV=production`, incluso si la bandera esta definida.

---

## 1. Convenciones Generales

| Propiedad | Especificación |
|---|---|
| Protocolo | HTTPS / HTTP 1.1 |
| Formato de intercambio | `application/json; charset=utf-8` (salvo subida de archivos vía `multipart/form-data`) |
| Nomenclatura de claves | `camelCase` en solicitudes y respuestas |
| Formato de fechas y horas | ISO 8601 UTC extendido (`YYYY-MM-DDTHH:mm:ss.sssZ`) o fecha (`YYYY-MM-DD`) |
| Formato de periodos mensuales | `YYYY-MM` (expresión regular `^[0-9]{4}-(0[1-9]\|1[0-2])$`) |
| Identificadores (`id`) | UUID v4 en formato string |
| Monedas soportadas | `"CLP"`, `"USD"`, `"EUR"`. Por defecto familiar: `"CLP"`. |
| Dinero (Fase 0, decisiones D1 y D9) | **Entero en la unidad menor de la moneda** en peticiones y respuestas. Las respuestas lo devuelven como objeto `Money`: `{ "amount": 1599, "currency": "USD" }` = US$ 15,99. Exponentes: `CLP` 0, `USD` 2, `EUR` 2. El cliente convierte con `Currency.getDefaultFractionDigits()` y **nunca usa `Double`** |
| Moneda de la familia (Fase 1 parcial, decisión D2) | Items y presupuestos deben usar la moneda familiar (`SHARED.CURRENCY_MISMATCH`, 409). Cambiarla está bloqueado si existen items o presupuestos del mes en curso o futuros (`FAMILY.CURRENCY_LOCKED`, 409). `GET /families/:familyId/settings` expone el estado de bloqueo. La confirmación de sugerencias aún queda pendiente |
| Filosofía IA | **"La IA propone, el usuario confirma"**: la IA nunca escribe directo en el core financiero; genera sugerencias que el usuario debe confirmar o descartar. |

### 1.1 Formato Estándar de Errores

Todas las respuestas de error (`4xx` y `5xx`) retornan una carga útil JSON con la siguiente estructura:

```json
{
  "error": "STRING_IDENTIFICADOR_DEL_ERROR",
  "message": "Descripción legible en español del problema",
  "details": {}
}
```

`details` es opcional y solo aparece cuando el error aporta datos estructurados.

- **Errores de validación de esquema (HTTP 400)**: Código `"HTTP.INVALID_REQUEST_BODY"` cuando el JSON recibido no cumple con las restricciones de tipo, campos obligatorios o formatos declarados en Fastify.
- **Errores de autenticación (HTTP 401)**: `AUTH.MISSING_TOKEN` o `AUTH.INVALID_TOKEN`.
- **Errores de autorización (HTTP 403)**: `FAMILY.NOT_A_MEMBER` o `FAMILY.INSUFFICIENT_ROLE`.
- **Errores de dominio (`DomainError`)**: Códigos con prefijo o sufijo semántico (e.g. `CATEGORY_NOT_FOUND`, `DUPLICATE_CATEGORY_NAME`, `IDENTITY.INVALID_CREDENTIALS`).
- **Demasiadas peticiones (HTTP 429)**: `HTTP.TOO_MANY_REQUESTS`, con cabecera `Retry-After` y
  `details.retryAfterSeconds`. Límites por origen: 300 peticiones por minuto en cualquier ruta; 5 registros
  por hora (app y web suman); y 5 contraseñas incorrectas cada 15 minutos por correo (entrar) o usuario
  (cambiar contraseña), y 30 cada 15 minutos sumando todas las cuentas. Superados estos dos, se rechaza
  aunque la contraseña sea correcta.
- **Longitudes máximas**: correo 255; contraseña nueva 128; contraseña al entrar o actual 1024; cualquier
  otro texto sin un máximo propio, 1000. Superarlas responde `400 HTTP.INVALID_REQUEST_BODY`.
- **Contraseñas comunes**: al registrarse o cambiar la contraseña, una muy usada responde
  `400 IDENTITY.WEAK_PASSWORD`. No afecta a las ya creadas.
- **Cabeceras de seguridad**: toda respuesta lleva `Strict-Transport-Security`, `X-Content-Type-Options:
  nosniff` y una `Content-Security-Policy` que no permite cargar ni ejecutar nada.
- **Errores inesperados (HTTP 500)**: `{ "error": "INTERNAL.UNEXPECTED_ERROR", "message": "Something went wrong" }`.

---

## 2. Autenticación y Autorización

### 2.1 Tokens de Acceso y Refresco
- **Access Token**: JWT firmado simétricamente con `HS256`, contiene en el `sub` el `userId`. Debe enviarse en el header HTTP:
  ```http
  Authorization: Bearer <accessToken>
  ```
- **Refresh Token**: Token opaco aleatorio de 256 bits; el servidor guarda solo su huella SHA-256.
  - `register` y `login` emiten el refresh token; se renueva con `POST /auth/refresh` y `POST /auth/logout` cierra todas las sesiones del usuario. Presentar después el token de una sesión cerrada responde `401 AUTH.INVALID_REFRESH_TOKEN`, sin tratarlo como un robo.
  - La web usa las rutas `/auth/web/*`, con el refresh token en una cookie y un cierre de sesión solo del navegador.
  - **Rotación estricta**: cada refresco invalida el token actual y emite un nuevo par de tokens (`accessToken` y `refreshToken`).
  - **Cierre efectivo**: cerrar sesión (en la app o la web) o detectar un posible robo invalida al
    momento todos los tokens de acceso emitidos (`401 AUTH.INVALID_TOKEN`). Las demás sesiones abiertas
    siguen valiendo: basta con renovar.
  - **Entrar de nuevo en la web**: `login` y `register` en `/auth/web/*` cierran la sesión que tuviera la cookie.
  - **Detección de reuso / posible robo**: si se presenta un refresh token ya revocado o usado previamente, se invalidan de inmediato todas las sesiones del usuario y responde `401 Unauthorized` con código `AUTH.POSSIBLE_TOKEN_THEFT`.

### 2.2 Roles en la Familia
- `OWNER`: Administrador de la familia. Puede invitar miembros, remover miembros, cambiar roles, modificar la moneda por defecto, gestionar categorías y tags.
- `MEMBER`: Miembro de la familia. Puede registrar y consultar movimientos, crear medios de pago, definir su medio de pago predeterminado, gestionar presupuestos, consultar reportes e interactuar con el asistente de IA.

---

## 3. Catálogo de Endpoints

Las rutas de invitaciones implementadas incluyen `GET /me/invitations`,
`POST /invitations/:invitationId/decline` y `GET /families/:familyId/invitations`. El listado
administrativo requiere rol `OWNER`; el listado propio deriva el email desde el usuario autenticado
y nunca lo recibe por querystring.

Los períodos de Reporting y Budgeting se resuelven en la zona `REPORTING_TIMEZONE`, cuyo valor
predeterminado es `America/Santiago`. La consulta `trend` admite como máximo 24 meses.

La confirmación de sugerencias IA responde `201 Created` con el movimiento financiero creado y es
idempotente: reintentarla devuelve el mismo movimiento. El texto de entrada acepta entre 1 y 500
caracteres y una confirmación sin categoría devuelve `AI_ASSISTANCE.CATEGORY_REQUIRED`.

`GET /families/:familyId/suggestions` devuelve únicamente las sugerencias `PENDING` del usuario
autenticado dentro de la familia indicada.

Las sugerencias incluyen `expiresAt` y caducan 24 horas después de su creación. Confirmar o
descartar una sugerencia vencida devuelve `AI_ASSISTANCE.SUGGESTION_EXPIRED`.

`GET /families/:familyId/ai-usage` devuelve `{ limit, used, remaining, resetsAt }`. El límite
diario predeterminado es 30 sugerencias por usuario y se reinicia según `AI_USAGE_TIMEZONE`:
`resetsAt` es el primer instante del día siguiente en esa zona (p. ej. `04:00Z` en invierno de
Santiago), el mismo momento en que la cuenta vuelve a cero.
Los recibos multipart deben usar el campo `file`, pesar como máximo 10 MB y contener JPEG, PNG o
WebP válidos según su firma de bytes.

### 3.1 Salud del Sistema

#### `GET /health`
Verifica el estado del servicio y su disponibilidad.
- **Autenticación**: Pública (no requiere token).
- **Respuesta `200 OK`**:
  ```json
  {
    "status": "ok",
    "timestamp": "2026-10-12T14:30:00.000Z"
  }
  ```

---

### 3.2 Identidad y Sesión (`Identity` & `Platform Auth`)

#### `POST /auth/register`
Registra un nuevo usuario en la plataforma. De forma síncrona, crea su familia personal ("Mis finanzas personales"), le asigna el rol `OWNER` y le emite su primer par de tokens de autenticación.
- **Autenticación**: Pública.
- **Request Body**:
  | Campo | Tipo | Requerido | Restricciones |
  |---|---|---|---|
  | `email` | string | Sí | Formato de correo válido (`^[^\s@]+@[^\s@]+\.[^\s@]+$`), case-insensitive |
  | `password` | string | Sí | Mínimo 8 caracteres |
  | `displayName` | string | Sí | 1 a 60 caracteres |
- **Respuesta `201 Created`**:
  ```json
  {
    "userId": "d290f1ee-6c54-4b01-90e6-d701748f0851",
    "email": "usuario@example.com",
    "displayName": "Rocío Gómez",
    "accessToken": "eyJhbGciOiJIUzI1NiIsInR5cCI6IkpXVCJ9...",
    "refreshToken": "e3a89012-70b1-4f10-9b30-c32f8b502019",
    "defaultFamilyId": "b1b2b3b4-1111-4222-8333-a1b2c3d4e5f6"
  }
  ```
- **Errores posibles**:
  - `400`: `IDENTITY.WEAK_PASSWORD`, `IDENTITY.INVALID_DISPLAY_NAME`, `SHARED.INVALID_EMAIL`.
  - `409`: `IDENTITY.EMAIL_ALREADY_REGISTERED`.

---

#### `POST /auth/login`
Inicia sesión con credenciales de correo y contraseña.
- **Autenticación**: Pública.
- **Request Body**:
  | Campo | Tipo | Requerido |
  |---|---|---|
  | `email` | string | Sí |
  | `password` | string | Sí |
- **Respuesta `200 OK`**:
  ```json
  {
    "userId": "d290f1ee-6c54-4b01-90e6-d701748f0851",
    "email": "usuario@example.com",
    "displayName": "Rocío Gómez",
    "accessToken": "eyJhbGciOiJIUzI1NiIsInR5cCI6IkpXVCJ9...",
    "refreshToken": "e3a89012-70b1-4f10-9b30-c32f8b502019"
  }
  ```
- **Errores posibles**:
  - `401`: `IDENTITY.INVALID_CREDENTIALS` (credenciales erróneas o usuario no existe).

---

#### `POST /auth/refresh`
Renueva el par de tokens de autenticación mediante el refresh token.
- **Autenticación**: Pública (el refresh token es la credencial).
- **Request Body**:
  | Campo | Tipo | Requerido |
  |---|---|---|
  | `refreshToken` | string | Sí (UUID del token) |
- **Respuesta `200 OK`**:
  ```json
  {
    "accessToken": "eyJhbGciOiJIUzI1NiIsInR5cCI6IkpXVCJ9...",
    "refreshToken": "f4b90123-81c2-4a21-ac41-d4309c613120"
  }
  ```
- **Errores posibles**:
  - `401`: `AUTH.INVALID_REFRESH_TOKEN` (token inexistente o expirado).
  - `401`: `AUTH.POSSIBLE_TOKEN_THEFT` (token previamente revocado; todas las sesiones del usuario han sido revocadas).

---

#### `POST /auth/logout`
Revoca todos los refresh tokens activos del usuario autenticado, cerrando todas sus sesiones abiertas.
- **Autenticación**: Bearer Token.
- **Respuesta `204 No Content`**

---

#### Sesión web: `POST /auth/web/{register,login,refresh,logout}`
Rutas exclusivas de la web. La app móvil sigue usando las anteriores, que no cambian.

- **Cabecera obligatoria**: `X-FamilyFin-Web: 1`. Sin ella, `403` `AUTH.WEB_CLIENT_REQUIRED` (otro origen no puede
  enviarla sin CORS; protege de peticiones falsificadas). Las respuestas llevan `Cache-Control: no-store`.
- **Cookie de renovación**: `__Host-ff_refresh`, `HttpOnly`, `Secure`, `SameSite=Strict`, `Path=/`, sin `Domain`. El
  refresh token no aparece en el cuerpo. Con `remember: true` dura 30 días desde la última renovación; con `false` es
  de sesión (se borra al cerrar el navegador). La elección se conserva al rotar.
- La web las consume desde su propio dominio, mediante una reescritura `/api/*`; el backend no habilita CORS.

| Ruta | Body | Respuesta | Errores |
|---|---|---|---|
| `/auth/web/register` | `email`, `password`, `displayName`, `remember` (boolean) | `201` `userId`, `email`, `displayName`, `accessToken`, `defaultFamilyId` + cookie | Los de `/auth/register` |
| `/auth/web/login` | `email`, `password`, `remember` | `200` `userId`, `email`, `displayName`, `accessToken` + cookie | `401` `IDENTITY.INVALID_CREDENTIALS` |
| `/auth/web/refresh` | Sin body ni `Content-Type` | `200` `userId`, `accessToken` + cookie rotada | `401` `AUTH.INVALID_REFRESH_TOKEN` o `AUTH.POSSIBLE_TOKEN_THEFT`; la cookie se borra |
| `/auth/web/logout` | Sin body ni `Content-Type` | `204` y borra la cookie | — |

`/auth/web/logout` no usa Bearer: cierra **solo** la sesión de la cookie (borra esa credencial), aunque el access token
haya caducado. Los demás dispositivos siguen dentro. Un access token ya emitido sigue siendo válido hasta caducar.

---

#### `GET /me/profile`
Obtiene el perfil del usuario autenticado.
- **Autenticación**: Bearer Token.
- **Respuesta `200 OK`**:
  ```json
  {
    "userId": "d290f1ee-6c54-4b01-90e6-d701748f0851",
    "email": "usuario@example.com",
    "displayName": "Rocío Gómez",
    "createdAt": "2026-03-01T10:00:00.000Z"
  }
  ```
- **Errores posibles**: `404` `IDENTITY.USER_NOT_FOUND` (usuario borrado con un token aún válido; leído en el código del
  backend, BG-04 de la 011).

---

#### `PATCH /me/display-name`
Actualiza el nombre visible del usuario.
- **Autenticación**: Bearer Token.
- **Request Body**:
  | Campo | Tipo | Requerido | Restricciones |
  |---|---|---|---|
  | `displayName` | string | Sí | 1 a 60 caracteres |
- **Respuesta `200 OK`**:
  ```json
  {
    "displayName": "Rocío Gómez Silva"
  }
  ```
- **Errores posibles**:
  - `400`: `IDENTITY.INVALID_DISPLAY_NAME`.
  - `404`: `IDENTITY.USER_NOT_FOUND` (BG-04 de la 011).
- **Notas**: el nombre se guarda sin espacios al principio ni al final (verificado en ejecución, 2026-12-01).

---

#### `PATCH /me/password`
Cambia la contraseña del usuario previa verificación de la contraseña actual.
- **Autenticación**: Bearer Token.
- **Request Body**:
  | Campo | Tipo | Requerido | Restricciones |
  |---|---|---|---|
  | `currentPassword` | string | Sí | Contraseña actual |
  | `newPassword` | string | Sí | Nueva contraseña (mínimo 8 caracteres) |
- **Respuesta `204 No Content`**
- **Errores posibles**:
  - `401`: `IDENTITY.INVALID_CREDENTIALS` (la contraseña actual no coincide).
  - `400`: `IDENTITY.WEAK_PASSWORD` (la nueva contraseña no cumple el mínimo de longitud).
  - `404`: `IDENTITY.USER_NOT_FOUND` (BG-04 de la 011).
- **Notas** (verificado en ejecución, 2026-12-01; BG-01 y BG-03 de la 011):
  - Cambiar la contraseña **no revoca ninguna sesión**: los demás dispositivos siguen dentro y renovando con la contraseña
    anterior. Para cerrarlas está `POST /auth/logout`, que cierra todas.
  - El `401` de contraseña actual incorrecta tiene el mismo estado HTTP que un token de acceso caducado: el cliente no debe
    renovar la sesión ante este `401`, sino leer el `code`.

---

### 3.3 Gestión Familiar (`Family & Access`)

#### `POST /families`
Crea una nueva familia. El usuario creador queda automáticamente asignado con rol `OWNER`.
- **Autenticación**: Bearer Token.
- **Request Body**:
  | Campo | Tipo | Requerido | Restricciones |
  |---|---|---|---|
  | `name` | string | Sí | 1 a 60 caracteres, contados después de recortar los espacios del inicio y del final |
- **Normalización**: el backend recorta los espacios al inicio y al final antes de validar y de
  guardar (`"  Los García  "` se guarda como `"Los García"`). Un nombre solo con espacios se
  rechaza. No se exige que el nombre sea único y se admiten emojis.
- **Respuesta `201 Created`**:
  ```json
  {
    "id": "b1b2b3b4-1111-4222-8333-a1b2c3d4e5f6",
    "name": "Familia Gómez",
    "defaultCurrency": "CLP"
  }
  ```
- **Errores posibles**:
  - `400`: `FAMILY_ACCESS.INVALID_FAMILY_NAME`.

---

#### `GET /me/families`
Retorna el listado de familias a las que pertenece el usuario autenticado, respetando el orden de preferencia definido por el usuario.
- **Autenticación**: Bearer Token.
- **Respuesta `200 OK`**:
  ```json
  [
    {
      "familyId": "b1b2b3b4-1111-4222-8333-a1b2c3d4e5f6",
      "name": "Familia Gómez",
      "role": "OWNER",
      "defaultCurrency": "CLP",
      "memberCount": 3
    },
    {
      "familyId": "c2c3c4c5-2222-4333-9444-b2c3d4e5f6a7",
      "name": "Departamento Compartido",
      "role": "MEMBER",
      "defaultCurrency": "CLP",
      "memberCount": 2
    }
  ]
  ```

---

#### `GET /me/invitations`
Lista las invitaciones `PENDING` dirigidas al email del usuario autenticado y que todavía no han
expirado. El email del destinatario se devuelve en `invitedEmail`; `invitedBy` identifica a quien
creó la invitación.
- **Autenticación**: Bearer Token.
- **Respuesta `200 OK`**:
  ```json
  [
    {
      "id": "e5e6e7e8-9999-4000-8111-abcdefabcdef",
      "familyId": "b1b2b3b4-1111-4222-8333-a1b2c3d4e5f6",
      "familyName": "Familia Gómez",
      "invitedEmail": "persona@example.com",
      "invitedBy": { "userId": "d290f1ee-6c54-4b01-90e6-d701748f0851", "displayName": "Rocío" },
      "role": "MEMBER",
      "status": "PENDING",
      "expiresAt": "2026-10-19T14:30:00.000Z"
    }
  ]
  ```
- **Errores posibles**:
  - `401`: `AUTH.MISSING_TOKEN` si no se envía Bearer.
  - `401`: `AUTH.INVALID_TOKEN` si el token es inválido o expiró.
- Devuelve `[]` si el usuario no tiene invitaciones pendientes válidas.

---

#### Notificaciones (`GET /me/notifications`, `GET /me/notifications/unread-count`, `POST /me/notifications/:id/read`, `POST /me/notifications/read-all`)

Notificaciones de invitaciones para el usuario autenticado. Hay tres tipos; la app debe tolerar
tipos desconocidos que se agreguen después:

| `type` | Para quién | Origen |
| --- | --- | --- |
| `INVITATION_RECEIVED` | Persona invitada | Se **deriva** de las invitaciones dirigidas a su correo (aparece aunque la cuenta se haya creado después de enviarse). Su `id` es el `id` de la invitación. |
| `INVITATION_ACCEPTED` / `INVITATION_DECLINED` | **Solo quien creó la invitación** (no los demás Propietarios) | Se guarda al aceptar o rechazar. Si quien invitó ya no es miembro de la familia, no se crea. |

Las rutas `GET /me/invitations`, `POST /invitations/:id/accept` y `POST /invitations/:id/decline`
no cambian. Las notificaciones **nunca incluyen correos**, solo el nombre visible (`actor.displayName`,
`null` si no hay perfil).

**Lectura**: una `INVITATION_RECEIVED` cuenta como no leída (`isRead: false`) mientras la invitación
esté `PENDING` y vigente; al aceptarse, rechazarse, revocarse o vencer pasa a `isRead: true`. Verla o
marcarla como leída no cambia nada. Las respuestas se leen con `read` / `read-all`. El estado
pertenece a la cuenta, no al dispositivo.

**Retención y paginación**: se conservan 90 días (las invitaciones pendientes vigentes se muestran
siempre). Tamaño de página por defecto 20, máximo 50.

##### `GET /me/notifications?limit=20&offset=0`
Ordenadas de la más reciente a la más antigua. `limit` (1–50) y `offset` (≥ 0) siguen la coerción
predeterminada de Fastify; fuera de rango responde `400 HTTP.INVALID_REQUEST_BODY`.
- **Autenticación**: Bearer Token.
- **Respuesta `200 OK`**:
  ```json
  {
    "items": [
      {
        "id": "e5e6e7e8-9999-4000-8111-abcdefabcdef",
        "type": "INVITATION_RECEIVED",
        "createdAt": "2026-12-01T14:30:00.000Z",
        "isRead": false,
        "family": { "id": "b1b2b3b4-1111-4222-8333-a1b2c3d4e5f6", "name": "Familia Gómez" },
        "actor": { "displayName": "Rocío" },
        "invitation": {
          "id": "e5e6e7e8-9999-4000-8111-abcdefabcdef",
          "role": "MEMBER",
          "status": "PENDING",
          "expiresAt": "2026-12-08T14:30:00.000Z"
        }
      },
      {
        "id": "0a1b2c3d-1111-4222-8333-a1b2c3d4e5f6",
        "type": "INVITATION_ACCEPTED",
        "createdAt": "2026-11-30T09:00:00.000Z",
        "isRead": false,
        "family": { "id": "b1b2b3b4-1111-4222-8333-a1b2c3d4e5f6", "name": "Familia Gómez" },
        "actor": { "displayName": "Persona" }
      }
    ],
    "total": 2,
    "limit": 20,
    "offset": 0
  }
  ```
  `invitation` solo viene en `INVITATION_RECEIVED`; `invitation.status` es `PENDING`, `ACCEPTED`,
  `DECLINED`, `REVOKED` o `EXPIRED`, para no ofrecer acciones sobre una invitación ya resuelta.

##### `GET /me/notifications/unread-count`
- **Respuesta `200 OK`**: `{ "count": 3 }` (invitaciones pendientes vigentes + respuestas sin leer).

##### `POST /me/notifications/:notificationId/read`
Idempotente. Sobre una `INVITATION_RECEIVED` propia responde `204` sin cambiar nada.
- **Respuesta `204 No Content`**
- **Errores posibles**:
  - `400`: `FAMILY_ACCESS.INVALID_NOTIFICATION_ID` si el id no es un UUID.
  - `404`: `FAMILY_ACCESS.NOTIFICATION_NOT_FOUND` si no existe **o es de otra persona**.

##### `POST /me/notifications/read-all`
Idempotente; solo afecta a las del usuario autenticado y no toca las `INVITATION_RECEIVED` pendientes.
- **Respuesta `204 No Content`**

---

#### `PUT /me/families/order`
Actualiza el orden de visualización de las familias del usuario. La lista provista debe contener exactamente los mismos IDs de todas las familias a las que pertenece el usuario.
- **Autenticación**: Bearer Token.
- **Request Body**:
  ```json
  {
    "orderedFamilyIds": [
      "c2c3c4c5-2222-4333-9444-b2c3d4e5f6a7",
      "b1b2b3b4-1111-4222-8333-a1b2c3d4e5f6"
    ]
  }
  ```
- **Respuesta `204 No Content`**
- **Errores posibles**:
  - `400`: `FAMILY_ACCESS.INVALID_FAMILY_ORDER` (faltan IDs o contiene IDs a los que no pertenece).

---

#### `GET /families/:familyId/members`
Lista todos los miembros actuales de la familia indicada.
- **Autenticación**: Bearer Token + Miembro de la familia (`OWNER` o `MEMBER`).
- **Respuesta `200 OK`**:
  ```json
  [
    {
      "userId": "d290f1ee-6c54-4b01-90e6-d701748f0851",
      "role": "OWNER",
      "displayName": "Rocío Gómez",
      "email": "rocio@example.com",
      "joinedAt": "2026-03-01T10:00:00.000Z"
    },
    {
      "userId": "a1a2a3a4-5555-4666-8777-123456789abc",
      "role": "MEMBER",
      "displayName": null,
      "joinedAt": "2026-03-05T15:20:00.000Z"
    }
  ]
  ```
- **Campos opcionales y nulos**:
  - `displayName` siempre está presente y puede ser `null` si el usuario no tiene nombre visible.
  - `email` solo se incluye cuando quien consulta es `OWNER`; para un `MEMBER` el campo no
    aparece. Aun para un `OWNER` puede ser `null` si no se encuentra el perfil del usuario.

---

#### `GET /families/:familyId/members/me`
Obtiene los datos de membresía del usuario actual en la familia indicada.
- **Autenticación**: Bearer Token + Miembro de la familia.
- **Respuesta `200 OK`**:
  ```json
  {
    "familyId": "b1b2b3b4-1111-4222-8333-a1b2c3d4e5f6",
    "userId": "d290f1ee-6c54-4b01-90e6-d701748f0851",
    "role": "OWNER",
    "joinedAt": "2026-03-01T10:00:00.000Z"
  }
  ```

---

#### `POST /families/:familyId/invitations`
Crea una invitación para que otro usuario se sume a la familia.
- **Autenticación**: Bearer Token + Rol `OWNER`.
- **Request Body**:
  | Campo | Tipo | Requerido | Valores permitidos |
  |---|---|---|---|
  | `email` | string | Sí | Email del invitado |
  | `role` | string | Sí | `"OWNER"` \| `"MEMBER"` |
- **Respuesta `201 Created`**:
  ```json
  {
    "id": "e5e6e7e8-9999-4000-8111-abcdefabcdef",
    "familyId": "b1b2b3b4-1111-4222-8333-a1b2c3d4e5f6",
    "invitedEmail": "hermano@example.com",
    "role": "MEMBER",
    "status": "PENDING",
    "expiresAt": "2026-10-19T14:30:00.000Z"
  }
  ```
- **Errores posibles**:
  - `403`: `FAMILY.INSUFFICIENT_ROLE` (si quien invita no es OWNER).
  - `409`: `FAMILY_ACCESS.ALREADY_MEMBER` (el usuario invitado ya es miembro de la familia).
  - `409`: `FAMILY_ACCESS.INVITATION_ALREADY_PENDING` (ya existe una invitación `PENDING` y no vencida para ese correo en la familia; las revocadas, rechazadas o vencidas no bloquean).
  - `400`: `SHARED.INVALID_EMAIL` (formato inválido o más de 255 caracteres).

---

#### `POST /invitations/:invitationId/accept`
Acepta una invitación pendiente. El email del usuario autenticado debe coincidir con el `invitedEmail` de la invitación.
- **Autenticación**: Bearer Token.
- **Respuesta `204 No Content`**
- **Errores posibles**:
  - `404`: `FAMILY_ACCESS.INVITATION_NOT_FOUND`.
  - `400`: `FAMILY_ACCESS.INVITATION_EXPIRED`, `FAMILY_ACCESS.INVITATION_NOT_PENDING`.
  - `403`: `FAMILY.INVITATION_NOT_FOR_USER` (el email del usuario autenticado no es el invitado).
  - `404`: `FAMILY_ACCESS.FAMILY_NOT_FOUND` (la familia de la invitación ya no existe).
  - `409`: `FAMILY_ACCESS.ALREADY_MEMBER` (el usuario ya es miembro; la invitación sigue
    `PENDING`).

---

#### `POST /invitations/:invitationId/decline`
Rechaza una invitación pendiente dirigida al usuario autenticado. La invitación pasa a
`DECLINED` y se notifica a quien invitó.
- **Autenticación**: Bearer Token. El email del usuario autenticado debe coincidir con el
  `invitedEmail`.
- **Respuesta `204 No Content`**
- **Errores posibles**:
  - `404`: `FAMILY_ACCESS.INVITATION_NOT_FOUND`.
  - `403`: `FAMILY.INVITATION_NOT_FOR_USER` (la invitación es para otro email).
  - `400`: `FAMILY_ACCESS.INVITATION_NOT_PENDING` (ya aceptada, rechazada o revocada),
    `FAMILY_ACCESS.INVITATION_EXPIRED`.

---

#### `GET /families/:familyId/invitations`
Lista las invitaciones de la familia.
- **Autenticación**: Bearer Token + Rol `OWNER`.
- **Query Params**:
  - `status` (opcional): `PENDING` (por defecto) o `ALL`. Cualquier otro valor responde `400`.
- **Respuesta `200 OK`**:
  ```json
  [
    {
      "id": "c1c2c3c4-1111-4222-8333-a1b2c3d4e5f6",
      "familyId": "b1b2b3b4-1111-4222-8333-a1b2c3d4e5f6",
      "invitedEmail": "ana@example.com",
      "invitedBy": "d290f1ee-6c54-4b01-90e6-d701748f0851",
      "role": "MEMBER",
      "status": "PENDING",
      "expiresAt": "2026-03-08T10:00:00.000Z"
    }
  ]
  ```
- **Vencimiento**: una invitación vencida conserva `status: "PENDING"`; el cliente la distingue
  comparando `expiresAt` con la hora actual. (`GET /me/invitations`, en cambio, excluye las
  vencidas.) `DELETE /invitations/:invitationId` permite revocar una pendiente aunque esté vencida.
- **Valores de `status`**: `PENDING`, `ACCEPTED`, `DECLINED`, `REVOKED`, `EXPIRED`.
- **Errores posibles**: `403 FAMILY.NOT_A_MEMBER`, `403 FAMILY.INSUFFICIENT_ROLE`.

---

#### `DELETE /invitations/:invitationId`
Revoca una invitación pendiente.
- **Autenticación**: Bearer Token (creador de la invitación o administrador).
- **Respuesta `204 No Content`**
- **Errores posibles**:
  - `404`: `FAMILY_ACCESS.INVITATION_NOT_FOUND`.
  - `400`: `FAMILY_ACCESS.INVITATION_NOT_PENDING`.

---

#### `DELETE /families/:familyId/members/:memberId`
Remueve a un miembro de la familia, o permite que un miembro **salga** de ella.
- **Autenticación**: Bearer Token + ser miembro de la familia.
  - Quitar a **otra** persona: solo `OWNER`.
  - **Salir de la familia**: cualquier miembro (`OWNER` o `MEMBER`) puede quitarse a sí mismo usando su propio `userId` como `:memberId`.
- **Efectos** (igual en ambos casos): el usuario pierde el acceso a la familia, se borra su medio de pago predeterminado en ella y se conservan los movimientos que registró (`recordedBy`).
- **Respuesta `204 No Content`**
- **Errores posibles**:
  - `400`: `FAMILY_ACCESS.CANNOT_REMOVE_LAST_OWNER` (no se puede quitar, ni dejar que salga, el único OWNER existente).
  - `403`: `FAMILY.NOT_A_MEMBER` (quien ejecuta no pertenece a la familia) o `FAMILY.INSUFFICIENT_ROLE` (un `MEMBER` intenta quitar a otra persona).
  - `404`: `FAMILY_ACCESS.MEMBER_NOT_FOUND`.

---

#### `PATCH /families/:familyId/members/:memberId/role`
Modifica el rol de un miembro de la familia.
- **Autenticación**: Bearer Token + Rol `OWNER`.
- **Request Body**:
  | Campo | Tipo | Requerido | Valores permitidos |
  |---|---|---|---|
  | `newRole` | string | Sí | `"OWNER"` \| `"MEMBER"` |
- **Respuesta `204 No Content`**
- **Errores posibles**:
  - `400`: `FAMILY_ACCESS.CANNOT_REMOVE_LAST_OWNER` (no se puede degradar a MEMBER si es el único OWNER).
  - `404`: `FAMILY_ACCESS.MEMBER_NOT_FOUND`.

---

#### `PATCH /families/:familyId`
Cambia el nombre de la familia. Lo ven todos sus miembros.
- **Autenticación**: Bearer Token + Rol `OWNER`.
- **Request Body**: `{ "name": "Casa nueva" }`, de 1 a 60 caracteres sin contar los espacios del borde.
- **Respuesta `204 No Content`**
- **Errores posibles**:
  - `400`: `FAMILY_ACCESS.INVALID_FAMILY_NAME`.
  - `403`: `FAMILY.NOT_A_MEMBER`, `FAMILY.INSUFFICIENT_ROLE`.
  - `404`: `FAMILY_ACCESS.FAMILY_NOT_FOUND` (se eliminó durante la petición).

---

#### `GET /families/:familyId/deletion-impact`
Cuánto se perdería al eliminar la familia, para avisar antes de confirmar.
- **Autenticación**: Bearer Token + Rol `OWNER`.
- **Respuesta `200 OK`**:
  ```json
  {
    "items": 128,
    "budgets": 6,
    "categories": 14,
    "paymentMethods": 4,
    "members": 3,
    "transfers": 2
  }
  ```
- **Campos**:
  - `items`: movimientos, incluidas las partes de transferencias que se borran.
  - `categories` y `paymentMethods`: también los archivados.
  - `members`: incluye a quien consulta.
  - `transfers`: transferencias cuya otra parte se conserva en su familia.
- **Errores posibles**: `403 FAMILY.NOT_A_MEMBER`, `403 FAMILY.INSUFFICIENT_ROLE`.

---

#### `POST /families/:familyId/deletion`
Elimina la familia y todos sus datos. **No se puede deshacer.** Se borra todo o nada.
- **Autenticación**: Bearer Token + Rol `OWNER`, comprobado otra vez al eliminar.
- **Request Body**: `{ "confirmationName": "Casa nueva" }`. Debe ser el nombre actual de la familia; no se
  cuentan los espacios del borde, pero sí las mayúsculas y las tildes.
- **Respuesta `204 No Content`**. Los demás miembros dejan de ver la familia en `GET /me/families`.
- **Transferencias**: la parte de la otra familia se conserva como un movimiento normal, con
  `counterpartFamilyDeleted: true` y el nombre que tenía la eliminada.
- **Es un `POST`** porque algunos intermediarios descartan el cuerpo de un `DELETE`.
- **El backend no impide eliminar la única familia de una persona**: lo impiden la app y la web.
- **Errores posibles**:
  - `400`: `HTTP.INVALID_REQUEST_BODY` (falta `confirmationName`).
  - `403`: `FAMILY.NOT_A_MEMBER` (también si ya se eliminó), `FAMILY.INSUFFICIENT_ROLE`.
  - `404`: `FAMILY_ACCESS.FAMILY_NOT_FOUND` (otra petición la eliminó a la vez).
  - `409`: `FAMILY_ACCESS.DELETION_NAME_MISMATCH`.

---

#### `PATCH /families/:familyId/settings/currency`
Modifica la moneda predeterminada de la familia.
- **Autenticación**: Bearer Token + Rol `OWNER`.
- **Request Body**:
  | Campo | Tipo | Requerido | Valores permitidos |
  |---|---|---|---|
  | `newCurrency` | string | Sí | `"CLP"`, `"USD"`, `"EUR"` |
- **Respuesta `204 No Content`**
- **Errores posibles**:
  - `400`: `SHARED.UNSUPPORTED_CURRENCY`.
  - `403`: `FAMILY.NOT_A_MEMBER`, `FAMILY.INSUFFICIENT_ROLE` (no es `OWNER`).
  - `409`: `FAMILY.CURRENCY_LOCKED`, con `details.reasons` (`ITEMS_EXIST`,
    `ACTIVE_BUDGETS_EXIST`); ver `GET /families/:familyId/settings`.

---

#### `GET /families/:familyId/settings`
Devuelve la configuración de la familia y si su moneda puede cambiarse.
- **Autenticación**: Bearer Token + Miembro (`OWNER` o `MEMBER`).
- **Respuesta `200 OK`**:
  ```json
  {
    "defaultCurrency": "CLP",
    "currencyLocked": true,
    "currencyLockReasons": ["ITEMS_EXIST"]
  }
  ```
- **Campos**:
  - `currencyLocked`: `true` si `PATCH /families/:familyId/settings/currency` respondería
    `FAMILY.CURRENCY_LOCKED`.
  - `currencyLockReasons`: lista vacía si no hay bloqueo; puede contener `ITEMS_EXIST` (la
    familia tiene movimientos) y `ACTIVE_BUDGETS_EXIST` (tiene presupuestos activos).
- **Errores posibles**: `403 FAMILY.NOT_A_MEMBER`, `404 FAMILY_ACCESS.FAMILY_NOT_FOUND`.

---

### 3.4 Seguimiento Financiero (`Financial Tracking`)

#### 3.4.1 Medios de Pago (`Payment Methods`)

#### `POST /families/:familyId/payment-methods`
Crea un nuevo medio de pago (ej. "Efectivo", "Tarjeta Santander", "Cuenta Corriente").
- **Autenticación**: Bearer Token + Miembro.
- **Request Body**:
  | Campo | Tipo | Requerido | Restricciones |
  |---|---|---|---|
  | `name` | string | Sí | 1 a 40 caracteres |
- **Respuesta `201 Created`**:
  ```json
  {
    "id": "m1m2m3m4-0000-4111-8222-111122223333",
    "familyId": "b1b2b3b4-1111-4222-8333-a1b2c3d4e5f6",
    "name": "Tarjeta Santander",
    "status": "ACTIVE"
  }
  ```
- **Errores posibles**:
  - `409`: `FINANCIAL_TRACKING.DUPLICATE_PAYMENT_METHOD_NAME`.

---

#### `GET /families/:familyId/payment-methods`
Lista los medios de pago de la familia.
- **Autenticación**: Bearer Token + Miembro.
- **Query Params**:
  - `includeDeprecated` (boolean, opcional, default: `false`): Si es `true`, incluye medios de pago deprecados.
- **Respuesta `200 OK`**:
  ```json
  [
    {
      "id": "m1m2m3m4-0000-4111-8222-111122223333",
      "familyId": "b1b2b3b4-1111-4222-8333-a1b2c3d4e5f6",
      "name": "Tarjeta Santander",
      "status": "ACTIVE"
    }
  ]
  ```

---

#### `PATCH /families/:familyId/payment-methods/:paymentMethodId`
Renombra un medio de pago existente.
- **Autenticación**: Bearer Token + Miembro.
- **Request Body**: `{ "name": "Tarjeta Débito Santander" }`
- **Respuesta `200 OK`**: Retorna el objeto `PaymentMethod` actualizado.
- **Errores posibles**:
  - `404`: `FINANCIAL_TRACKING.PAYMENT_METHOD_NOT_FOUND`.
  - `409`: `FINANCIAL_TRACKING.DUPLICATE_PAYMENT_METHOD_NAME`.

---

#### `POST /families/:familyId/payment-methods/:paymentMethodId/deprecate`
Depreca un medio de pago para que no aparezca en nuevas selecciones, pero preserva el historial.
- **Autenticación**: Bearer Token + Miembro.
- **Respuesta `204 No Content`**
- **Errores posibles**:
  - `404`: `FINANCIAL_TRACKING.PAYMENT_METHOD_NOT_FOUND`.

---

#### `POST /families/:familyId/payment-methods/:paymentMethodId/reactivate`
Reactiva un medio de pago archivado (inversa de `deprecate`): vuelve a aparecer en el listado sin
`includeDeprecated` y se puede elegir en movimientos nuevos. Conserva su nombre y su posición en el
orden del backend. Reactivar un medio ya activo responde `204` (idempotente). No hay conflicto de
nombre posible: el nombre ya es único entre los activos y los archivados de la familia.
- **Autenticación**: Bearer Token + Miembro.
- **Respuesta `204 No Content`**
- **Errores posibles**:
  - `400`: identificador de medio de pago que no es un UUID.
  - `404`: `FINANCIAL_TRACKING.PAYMENT_METHOD_NOT_FOUND` (no existe o es de otra familia).

---

#### `DELETE /families/:familyId/payment-methods/:paymentMethodId`
Elimina físicamente un medio de pago.
- **Autenticación**: Bearer Token + Miembro.
- **Respuesta `204 No Content`**
- **Errores posibles**:
  - `409`: `FINANCIAL_TRACKING.PAYMENT_METHOD_HAS_ASSOCIATED_ITEMS` (no se puede borrar si ya tiene movimientos registrados; debe deprecarse en su lugar).
  - `409`: `FINANCIAL_TRACKING.PAYMENT_METHOD_IS_SOMEONES_DEFAULT` (no se puede borrar si es el medio por defecto de algún miembro).

---

#### `GET /families/:familyId/me/default-payment-method`
Devuelve el medio de pago predeterminado del usuario autenticado en la familia. Al crear una
familia, su creador recibe "Efectivo" como predeterminado. Al aceptar una invitación, el nuevo
miembro recibe "Efectivo" o, si no está activo, el primer medio activo de la familia por nombre;
si la familia no tiene medios activos, queda sin predeterminado.
- **Autenticación**: Bearer Token + Miembro.
- **Respuesta `200 OK`**:
  ```json
  {
    "paymentMethodId": "m1m2m3m4-0000-4111-8222-111122223333",
    "paymentMethod": {
      "id": "m1m2m3m4-0000-4111-8222-111122223333",
      "familyId": "b1b2b3b4-1111-4222-8333-a1b2c3d4e5f6",
      "name": "Efectivo",
      "status": "ACTIVE"
    }
  }
  ```
  Si el usuario no tiene predeterminado en esa familia, responde `200` con
  `{ "paymentMethodId": null, "paymentMethod": null }`; en ese caso, registrar un movimiento o
  confirmar una sugerencia sin `paymentMethodId` devuelve
  `FINANCIAL_TRACKING.NO_DEFAULT_PAYMENT_METHOD_SET`.
- **Errores posibles**: `401` sin token, `403 FAMILY.NOT_A_MEMBER`.

---

#### `PUT /families/:familyId/me/default-payment-method`
Establece el medio de pago preferido para el usuario autenticado en la familia. Se usará automáticamente al registrar transacciones si no se indica otro.
- **Autenticación**: Bearer Token + Miembro.
- **Request Body**:
  | Campo | Tipo | Requerido |
  |---|---|---|
  | `paymentMethodId` | string (UUID) | Sí |
- **Respuesta `204 No Content`**
- **Errores posibles**:
  - `400`: `HTTP.INVALID_REQUEST_BODY` (falta `paymentMethodId`).
  - `403`: `FAMILY.NOT_A_MEMBER`.
  - `404`: `FINANCIAL_TRACKING.PAYMENT_METHOD_NOT_FOUND` (no existe o es de otra familia).
  - `400`: `FINANCIAL_TRACKING.PAYMENT_METHOD_NOT_ACTIVE`.
- **Alcance**: solo cambia el predeterminado del usuario autenticado. No hay ruta para leer o
  cambiar el de otro miembro, ni para quitar el propio.

---

#### 3.4.2 Categorías y Tags

#### `POST /families/:familyId/categories`
Crea una nueva categoría de gastos o ingresos.
- **Autenticación**: Bearer Token + Rol `OWNER`.
- **Request Body**:
  | Campo | Tipo | Requerido | Restricciones |
  |---|---|---|---|
  | `type` | string | Sí | `"EXPENSE"` \| `"INCOME"` |
  | `name` | string | Sí | 1 a 50 caracteres |
  | `icon` | string | No | 1 a 40 caracteres (clave del catálogo de íconos en la app) |
  | `color` | string | No | 1 a 40 caracteres (clave de la paleta de la app). Si se omite, el backend guarda el que toca por la posición dentro del tipo; reordenar no lo cambia |
- **Respuesta `201 Created`**:
  ```json
  {
    "id": "c1c2c3c4-0000-4111-8222-abcdefabcdef",
    "type": "EXPENSE",
    "name": "Alimentación",
    "icon": "shopping_cart",
    "color": "teal_500",
    "status": "ACTIVE",
    "deprecatedAt": null,
    "displayOrder": 9
  }
  ```
  La categoría nueva queda al final de su tipo (`displayOrder` = cantidad de categorías existentes del mismo tipo).
- **Errores posibles**:
  - `403`: `FAMILY.INSUFFICIENT_ROLE` (si no es OWNER).
  - `409`: `FINANCIAL_TRACKING.DUPLICATE_CATEGORY_NAME` (no pueden existir dos categorías activas o deprecadas **del mismo tipo** con el mismo nombre; una categoría de ingreso puede llamarse igual que una de gasto).

---

#### `GET /families/:familyId/categories`
Obtiene las categorías de la familia junto con sus tags anidados.
- **Autenticación**: Bearer Token + Miembro.
- **Query Params**:
  - `type` (opcional): `"EXPENSE"` \| `"INCOME"`
  - `includeDeprecated` (boolean, opcional, default: `false`)
- **Respuesta `200 OK`**:
  ```json
  [
    {
      "id": "c1c2c3c4-0000-4111-8222-abcdefabcdef",
      "type": "EXPENSE",
      "name": "Alimentación",
      "icon": "shopping_cart",
      "color": "teal_500",
      "status": "ACTIVE",
      "deprecatedAt": null,
      "displayOrder": 0,
      "tags": [
        {
          "id": "t1t2t3t4-0000-4111-8222-123456789abc",
          "name": "Supermercado",
          "status": "ACTIVE",
          "displayOrder": 0
        },
        {
          "id": "t2t3t4t5-0000-4111-8222-123456789abd",
          "name": "Restaurantes",
          "status": "ACTIVE",
          "displayOrder": 1
        }
      ]
    }
  ]
  ```
- **Orden y archivado**: las categorías llegan ordenadas por `displayOrder` (posición dentro de su tipo; las anteriores a la
  migración están empatadas en `0`). `deprecatedAt` (ISO-8601) es la fecha de archivado y es `null` si la categoría está activa
  o si se archivó antes de la migración; se limpia al reactivar.

---

#### `PATCH /families/:familyId/categories/:categoryId`
Actualiza el nombre, ícono y/o color de una categoría.
- **Autenticación**: Bearer Token + Rol `OWNER`.
- **Request Body** (al menos uno requerido):
  ```json
  {
    "newName": "Alimentación & Bebidas",
    "newIcon": "restaurant", // o null para remover el ícono
    "newColor": "coral_400" // o null para volver al color automático (el de su posición actual)
  }
  ```
- **Respuesta `200 OK`**:
  ```json
  {
    "id": "c1c2c3c4-0000-4111-8222-abcdefabcdef",
    "name": "Alimentación & Bebidas",
    "icon": "restaurant",
    "color": "coral_400",
    "status": "ACTIVE"
  }
  ```
- **Errores posibles**:
  - `404`: `FINANCIAL_TRACKING.CATEGORY_NOT_FOUND`.
  - `409`: `FINANCIAL_TRACKING.DUPLICATE_CATEGORY_NAME`.

---

#### `POST /families/:familyId/categories/:categoryId/deprecate`
Marca una categoría como deprecada. Deja de aparecer en nuevas opciones de registro.
- **Autenticación**: Bearer Token + Rol `OWNER`.
- **Respuesta `204 No Content`**

---

#### `POST /families/:familyId/categories/:categoryId/reactivate`
Reactiva una categoría deprecada. Conserva la posición (`displayOrder`) que tenía; la app la lleva al final de las activas con
una segunda llamada a `PUT …/categories/order`. Reactivar una categoría ya activa responde `204` (idempotente).
- **Autenticación**: Bearer Token + Rol `OWNER`.
- **Respuesta `204 No Content`**
- **Errores posibles**: `403` `FAMILY.INSUFFICIENT_ROLE`; `404` `FINANCIAL_TRACKING.CATEGORY_NOT_FOUND`.

---

#### `PUT /families/:familyId/categories/order`
Ordena las categorías de un tipo. Los ids enviados quedan primero, en ese orden; las categorías del mismo tipo no enviadas
quedan después en su orden previo y las del otro tipo no cambian. El backend deduce el tipo de los ids (no lee un campo `type`).
- **Autenticación**: Bearer Token + Rol `OWNER`.
- **Request Body**: `{ "orderedCategoryIds": ["…", "…"] }` (no vacía, sin repetidos y del mismo tipo).
- **Respuesta `204 No Content`**
- **Errores posibles**: `400` `FINANCIAL_TRACKING.INVALID_CATEGORY_ORDER` (vacía, con repetidos o con categorías de distinto tipo) o `FINANCIAL_TRACKING.INVALID_CATEGORY_ID` (un id que no es UUID); `403` `FAMILY.INSUFFICIENT_ROLE`; `404` `FINANCIAL_TRACKING.CATEGORY_NOT_FOUND`.

---

#### `DELETE /families/:familyId/categories/:categoryId`
Elimina físicamente una categoría y, con ella, sus presupuestos de todos los meses.
- **Autenticación**: Bearer Token + Rol `OWNER`.
- **Respuesta `204 No Content`**
- **Errores posibles**:
  - `409`: `FINANCIAL_TRACKING.CATEGORY_HAS_ASSOCIATED_ITEMS` (si tiene transacciones asociadas no puede borrarse; use deprecate).

---

#### `POST /families/:familyId/categories/:categoryId/tags`
Agrega un sub-tag a la categoría especificada.
- **Autenticación**: Bearer Token + Rol `OWNER`.
- **Request Body**:
  | Campo | Tipo | Requerido | Restricciones |
  |---|---|---|---|
  | `name` | string | Sí | 1 a 30 caracteres |
- **Respuesta `201 Created`**:
  ```json
  {
    "id": "t3t4t5t6-0000-4111-8222-123456789abe",
    "name": "Feria libre",
    "status": "ACTIVE",
    "displayOrder": 2
  }
  ```
- **Errores posibles**:
  - `400`: `FINANCIAL_TRACKING.CATEGORY_NOT_ACTIVE`.
  - `409`: `FINANCIAL_TRACKING.DUPLICATE_TAG_NAME`.

---

#### `PATCH /families/:familyId/categories/:categoryId/tags/:tagId`
Renombra un tag de la categoría.
- **Autenticación**: Bearer Token + Rol `OWNER`.
- **Request Body**: `{ "name": "Feria de Verduras" }`
- **Respuesta `200 OK`**: Retorna el objeto `Tag` actualizado.

---

#### `PUT /families/:familyId/categories/:categoryId/tags/order`
Reordena los tags de una categoría según la preferencia visual deseada.
- **Autenticación**: Bearer Token + Rol `OWNER`.
- **Request Body**:
  ```json
  {
    "orderedTagIds": [
      "t2t3t4t5-0000-4111-8222-123456789abd",
      "t1t2t3t4-0000-4111-8222-123456789abc"
    ]
  }
  ```
- **Respuesta `204 No Content`**

---

#### `POST /families/:familyId/categories/:categoryId/tags/:tagId/deprecate`
Depreca un tag de la categoría.
- **Autenticación**: Bearer Token + Rol `OWNER`.
- **Respuesta `204 No Content`**

---

#### `POST /families/:familyId/categories/:categoryId/tags/:tagId/reactivate`
Reactiva un tag deprecado; conserva su posición y la app lo lleva al final con `PUT …/tags/order`.
- **Autenticación**: Bearer Token + Rol `OWNER`.
- **Respuesta `204 No Content`**
- **Errores posibles**: `403` `FAMILY.INSUFFICIENT_ROLE`; `404` `FINANCIAL_TRACKING.CATEGORY_NOT_FOUND` o `FINANCIAL_TRACKING.TAG_NOT_FOUND`.

---

#### `DELETE /families/:familyId/categories/:categoryId/tags/:tagId`
Elimina físicamente un tag. Falla si ya tiene movimientos asociados.
- **Autenticación**: Bearer Token + Rol `OWNER`.
- **Respuesta `204 No Content`**
- **Errores posibles**:
  - `409`: `FINANCIAL_TRACKING.TAG_HAS_ASSOCIATED_ITEMS`.

---

#### 3.4.3 Movimientos Financieros (`Financial Items`)

#### `POST /families/:familyId/items`
Registra un nuevo movimiento financiero (gasto o ingreso según la categoría).
- **Autenticación**: Bearer Token + Miembro.
- **Request Body**:
  | Campo | Tipo | Requerido | Descripción / Reglas |
  |---|---|---|---|
  | `amount` | integer | Sí | Monto entero mayor que 0 en unidades menores |
  | `currency` | string | No | `"CLP"`, `"USD"`, `"EUR"`. Si no se envía, usa la moneda por defecto de la familia. |
  | `categoryId` | string (UUID) | Sí | Debe ser una categoría activa de la familia. |
  | `paymentMethodId` | string (UUID) | No | Si se omite, se utiliza el default payment method configurado por el usuario. Si no tiene uno configurado, arroja error. |
  | `tagId` | string (UUID) | No | Debe pertenecer a la categoría especificada. |
  | `title` | string | Sí | 1 a 100 caracteres. |
  | `note` | string | No | Hasta 500 caracteres (observaciones). |
  | `occurredOn` | string (ISO 8601) | Sí | Fecha/hora de la transacción. **No puede ser una fecha futura**; se admiten hasta 5 minutos de adelanto respecto al servidor, por si el reloj del dispositivo no está en hora. La misma regla vale al editar, en las transferencias y al confirmar una sugerencia. Se guarda la fecha enviada. |
- **Respuesta `201 Created`**:
  ```json
  {
    "id": "i1i2i3i4-0000-4111-8222-111122223333",
    "type": "EXPENSE",
    "amount": { "amount": 25990, "currency": "CLP" },
    "categoryId": "c1c2c3c4-0000-4111-8222-abcdefabcdef",
    "tagId": "t1t2t3t4-0000-4111-8222-123456789abc",
    "paymentMethodId": "m1m2m3m4-0000-4111-8222-111122223333",
    "title": "Supermercado Lider",
    "note": "Compra semanal de despensa",
    "occurredOn": "2026-10-12T12:00:00.000Z"
  }
  ```
- **Errores posibles**:
  - `400`: `FINANCIAL_TRACKING.NO_DEFAULT_PAYMENT_METHOD_SET` (si no se proveyó `paymentMethodId` y el usuario no tiene default configurado).
  - `400`: `FINANCIAL_TRACKING.FUTURE_TRANSACTION_DATE` (la fecha supera en más de 5 minutos la hora del servidor).
  - `400`: `FINANCIAL_TRACKING.CATEGORY_NOT_ACTIVE`.
  - `400`: `FINANCIAL_TRACKING.TAG_DOES_NOT_BELONG_TO_CATEGORY`.
  - `404`: `FINANCIAL_TRACKING.CATEGORY_NOT_FOUND`, `FINANCIAL_TRACKING.PAYMENT_METHOD_NOT_FOUND`.

---

#### `GET /families/:familyId/items`
Consulta los movimientos registrados con filtros opcionales.
- **Autenticación**: Bearer Token + Miembro.
- **Query Params**:
  - `from` (string ISO date o date-time): Fecha inicial del periodo (debe enviarse junto con `to`).
  - `to` (string ISO date o date-time): Fecha final del periodo (debe enviarse junto con `from`).
  - `categoryId` (UUID, opcional): Filtrar por categoría.
  - `tagId` (UUID, opcional): Filtrar por tag.
  - `type` (opcional): `"EXPENSE"` \| `"INCOME"`.
- **Respuesta `200 OK`**:
  ```json
  [
    {
      "id": "i1i2i3i4-0000-4111-8222-111122223333",
      "familyId": "b1b2b3b4-1111-4222-8333-a1b2c3d4e5f6",
      "recordedBy": "d290f1ee-6c54-4b01-90e6-d701748f0851",
      "type": "EXPENSE",
      "amount": { "amount": 25990, "currency": "CLP" },
      "categoryId": "c1c2c3c4-0000-4111-8222-abcdefabcdef",
      "tagId": "t1t2t3t4-0000-4111-8222-123456789abc",
      "title": "Supermercado Lider",
      "note": "Compra semanal de despensa",
      "occurredOn": "2026-10-12T12:00:00.000Z",
      "createdAt": "2026-10-12T12:05:00.000Z",
      "transfer": null
    }
  ]
  ```
- **`transfer`**: `null` en un movimiento normal. Si es parte de una transferencia entre familias (3.4.4):
  ```json
  {
    "id": "f1f2f3f4-0000-4111-8222-111122223333",
    "direction": "IN",
    "counterpartFamilyName": "Personal",
    "counterpartFamilyDeleted": false,
    "counterpartFamilyId": null,
    "linked": true,
    "canManage": false
  }
  ```
  - `direction`: `OUT` si el dinero salió de esta familia, `IN` si entró.
  - `counterpartFamilyDeleted`: la otra familia se eliminó. Entonces `counterpartFamilyName` es el nombre que tenía, `linked` es `false` y `canManage` es `true`.
  - `counterpartFamilyName`: nombre actual de la otra familia. `counterpartFamilyId` solo se informa a quien pertenece a las dos.
  - `linked`: las dos partes siguen unidas. Es `false` si nadie pertenece ya a las dos familias o si una parte se cambió por separado.
  - `canManage`: quien consulta puede cambiarla: con `linked` pertenece a las dos familias (rutas de 3.4.4); sin él, cada parte es un movimiento más de su familia (rutas de movimientos).

---

#### `GET /families/:familyId/items/:itemId`
Devuelve un movimiento de la familia.
- **Autenticación**: Bearer Token + Miembro.
- **Respuesta `200 OK`**: un `FinancialItem` con la misma forma que en la lista, incluido `transfer`.
- **Errores posibles**:
  - `403`: `FAMILY.NOT_A_MEMBER`.
  - `404`: `FINANCIAL_TRACKING.FINANCIAL_ITEM_NOT_FOUND` (no existe o es de otra familia).

---

#### `PATCH /families/:familyId/items/:itemId`
Actualiza datos de un movimiento existente (monto, título, nota, medio de pago, fecha).
- **Importante**: Este endpoint **no** permite cambiar la categoría ni el tag (para reclasificar, use `/category`). `amount` y `currency` son opcionales; si se envía `currency`, se aplica al importe actualizado según las reglas monetarias vigentes.
- **Autenticación**: Bearer Token + Miembro.
- **Request Body** (al menos una propiedad requerida):
  ```json
  {
    "amount": 28000,
    "currency": "CLP",
    "title": "Supermercado Jumbo",
    "note": "Ajuste de boleta",
    "occurredOn": "2026-10-12T13:00:00.000Z",
    "paymentMethodId": "m1m2m3m4-0000-4111-8222-111122223333"
  }
  ```
- **Respuesta `200 OK`**: Retorna el `FinancialItem` con los datos actualizados.
- **Errores posibles**:
  - `400`: `FINANCIAL_TRACKING.FUTURE_TRANSACTION_DATE`.
  - `404`: `FINANCIAL_TRACKING.FINANCIAL_ITEM_NOT_FOUND`.
  - `409`: `FINANCIAL_TRACKING.ITEM_BELONGS_TO_TRANSFER` (es parte de una transferencia aún unida; ver 3.4.4).

---

#### `PATCH /families/:familyId/items/:itemId/category`
Reclasifica el movimiento hacia otra categoría y/o tag.
- **Autenticación**: Bearer Token + Miembro.
- **Request Body**:
  | Campo | Tipo | Requerido |
  |---|---|---|
  | `newCategoryId` | string (UUID) | Sí |
  | `newTagId` | string (UUID) \| null | No |
- **Respuesta `200 OK`**: Retorna el `FinancialItem` reclasificado.
- **Errores posibles**:
  - `400`: `FINANCIAL_TRACKING.CANNOT_RECLASSIFY_ACROSS_TYPES` (no se puede pasar un ítem de tipo EXPENSE a una categoría INCOME ni viceversa).
  - `400`: `FINANCIAL_TRACKING.CATEGORY_NOT_ACTIVE`.
  - `400`: `FINANCIAL_TRACKING.TAG_DOES_NOT_BELONG_TO_CATEGORY`.
  - `404`: `FINANCIAL_TRACKING.CATEGORY_NOT_FOUND` (también si la categoría es de otra familia).
  - `409`: `FINANCIAL_TRACKING.ITEM_BELONGS_TO_TRANSFER` (es parte de una transferencia aún unida; ver 3.4.4).

---

#### `DELETE /families/:familyId/items/:itemId`
Elimina físicamente un movimiento financiero y emite el evento de dominio correspondiente para ajustar los reportes.
- **Autenticación**: Bearer Token + Miembro.
- **Respuesta `204 No Content`**
- **Errores posibles**:
  - `404`: `FINANCIAL_TRACKING.FINANCIAL_ITEM_NOT_FOUND`.
  - `409`: `FINANCIAL_TRACKING.ITEM_BELONGS_TO_TRANSFER` (es parte de una transferencia aún unida; ver 3.4.4).

---

#### 3.4.4 Transferencias entre familias (`Transfers`)

Mover dinero entre dos familias de una misma persona crea **dos movimientos unidos**: un gasto en la de origen y un
ingreso en la de destino, con el mismo monto, concepto, nota y fecha. Cada familia pone su categoría, etiqueta y medio
de pago. En estas rutas, `own` es la parte de la familia de la ruta y `counterpart` la de la otra; `direction` se mira
siempre desde la familia de la ruta (`OUT` = sale dinero, su parte es un gasto; `IN` = entra, un ingreso).

- **Autenticación**: Bearer Token + Miembro de la familia de la ruta **y de la otra**.
- **Todo o nada**: las dos partes se guardan, cambian o eliminan en una sola transacción.
- **Unión**: mientras alguien pertenezca a las dos familias, sus partes solo se cambian con estas rutas. Si ya nadie
  pertenece a las dos, cada parte se edita y elimina con las rutas de movimientos, y el primer cambio las separa para
  siempre: no se vuelven a unir aunque alguien vuelva a estar en ambas.
- **Lado del error**: los errores de categoría, etiqueta, medio de pago y moneda conservan su código y añaden
  `details.side`: `OWN` o `COUNTERPART`.

#### `POST /families/:familyId/transfers`
Registra la transferencia.
- **Request Body**:
  ```json
  {
    "id": "f1f2f3f4-0000-4111-8222-111122223333",
    "direction": "OUT",
    "counterpartFamilyId": "b9b2b3b4-1111-4222-8333-a1b2c3d4e5f6",
    "amount": 50000,
    "currency": "CLP",
    "title": "Arriendo",
    "note": "opcional",
    "occurredOn": "2026-12-26T15:00:00.000Z",
    "own": { "categoryId": "…", "tagId": null, "paymentMethodId": "…" },
    "counterpart": { "categoryId": "…", "tagId": null, "paymentMethodId": "…" }
  }
  ```
  Solo `note` y los `tagId` son opcionales. El `id` (UUID) lo genera el cliente. No se usa el medio predeterminado.
- **Respuesta `201 Created`**: `{ "id", "own", "counterpart" }`, cada parte con el formato de `GET …/items`.
- **Idempotencia**: repetir el mismo `id`, con el mismo contenido y la misma persona, devuelve la transferencia existente.
- **Errores posibles**:
  - `400`: `FINANCIAL_TRACKING.TRANSFER_BETWEEN_SAME_FAMILY`, `FINANCIAL_TRACKING.INVALID_TRANSFER_ID`, `FINANCIAL_TRACKING.FUTURE_TRANSACTION_DATE`.
  - `400` con `details.side`: `FINANCIAL_TRACKING.TRANSFER_CATEGORY_TYPE_MISMATCH` (se necesita una categoría de gasto en el origen y de ingreso en el destino), `CATEGORY_NOT_ACTIVE`, `TAG_NOT_ACTIVE`, `TAG_DOES_NOT_BELONG_TO_CATEGORY`, `PAYMENT_METHOD_NOT_ACTIVE`.
  - `403`: `FINANCIAL_TRACKING.COUNTERPART_FAMILY_NOT_ACCESSIBLE` (no pertenece a la otra familia, o no existe).
  - `404` con `details.side`: `FINANCIAL_TRACKING.CATEGORY_NOT_FOUND`, `PAYMENT_METHOD_NOT_FOUND`.
  - `409`: `FINANCIAL_TRACKING.TRANSFER_ALREADY_EXISTS` (ese `id` ya se usó con otro contenido o por otra persona); `SHARED.CURRENCY_MISMATCH` con `details.side`.

#### `GET /families/:familyId/transfers/latest?counterpartFamilyId=&direction=`
La última transferencia que **registró quien consulta** entre esas dos familias en ese sentido, para proponer los datos
de la siguiente.
- **Query** (obligatorios): `counterpartFamilyId` y `direction` (`OUT` o `IN`, visto desde la familia de la ruta).
- **Respuesta**: `200` con `{ "id", "own", "counterpart" }`, o `204` sin cuerpo si no hay ninguna. Es la de `occurredOn`
  más reciente y, con la misma fecha, la última registrada; las ya separadas no cuentan.
- **Errores posibles**: `400 HTTP.INVALID_REQUEST_BODY`; `403 FINANCIAL_TRACKING.COUNTERPART_FAMILY_NOT_ACCESSIBLE`.

#### `GET /families/:familyId/transfers/:transferId`
Devuelve las dos partes: `200` con `{ "id", "own", "counterpart" }`.

#### `PATCH /families/:familyId/transfers/:transferId`
Cambia las dos partes a la vez. Las familias y el sentido no se pueden cambiar.
- **Request Body** (al menos una propiedad): `amount` junto con `currency`, `title`, `note` (`null` la quita) y
  `occurredOn` cambian en las dos partes; `own` y `counterpart` cambian solo la suya, con `categoryId` y `tagId` juntos
  (`tagId: null` = sin etiqueta) y/o `paymentMethodId`. Lo que no se envía se conserva, aunque esté archivado.
  ```json
  {
    "amount": 70000,
    "currency": "CLP",
    "counterpart": { "categoryId": "…", "tagId": null }
  }
  ```
- **Respuesta `200 OK`**: `{ "id", "own", "counterpart" }`. Quién la registró no cambia.
- **Errores posibles**: los de categoría, etiqueta, medio, moneda y fecha del alta.

#### `DELETE /families/:familyId/transfers/:transferId`
Elimina las dos partes. **Respuesta `204 No Content`**.

**Errores comunes a `GET`, `PATCH` y `DELETE`**:
  - `404`: `FINANCIAL_TRACKING.TRANSFER_NOT_FOUND` (no existe o no es de la familia de la ruta).
  - `403`: `FINANCIAL_TRACKING.TRANSFER_NOT_MANAGEABLE` (no pertenece a las dos familias, o las partes ya están separadas).

---

### 3.5 Presupuestos (`Budgeting`)

Cada mes tiene sus propios presupuestos: familia + categoría de gasto (`EXPENSE`) + mes (`YYYY-MM`)
+ monto, como máximo uno por categoría y mes. No hay monto recurrente ni excepciones. El backend no
devuelve lo gastado (la app lo calcula con los movimientos) ni restringe qué meses se editan.
Todas las rutas requieren Bearer Token y ser miembro (cualquier rol).

Objeto `Budget`:

```json
{
  "id": "b0b1b2b3-0000-4111-8222-123456789abc",
  "categoryId": "c1c2c3c4-0000-4111-8222-abcdefabcdef",
  "period": "2026-12",
  "limitAmount": { "amount": 200000, "currency": "CLP" }
}
```

#### `GET /families/:familyId/budgets`
Lista solo los presupuestos del mes, incluidos los de categorías archivadas, sin orden garantizado.
- **Query Params**: `period` (`YYYY-MM`, opcional, por defecto el mes en curso).
- **Respuesta `200 OK`**: `Budget[]`.

#### `POST /families/:familyId/budgets`
Crea el presupuesto de una categoría en un mes.
- **Request Body**:
  | Campo | Tipo | Requerido | Descripción |
  |---|---|---|---|
  | `categoryId` | string (UUID) | Sí | Categoría de gasto activa |
  | `period` | string `YYYY-MM` | Sí | Mes del presupuesto |
  | `amount` | integer | Sí | Unidad menor, $\ge 1$ |
  | `currency` | string | No | Por defecto la de la familia; debe coincidir |
- **Respuesta `201 Created`**: `Budget`.
- **Errores posibles**:
  - `400`: `HTTP.INVALID_REQUEST_BODY`, `BUDGETING.CATEGORY_NOT_EXPENSE`,
    `FINANCIAL_TRACKING.CATEGORY_NOT_ACTIVE`.
  - `404`: `FINANCIAL_TRACKING.CATEGORY_NOT_FOUND`.
  - `409`: `BUDGETING.DUPLICATE_BUDGET`, `SHARED.CURRENCY_MISMATCH`.

#### `PATCH /families/:familyId/budgets/:budgetId`
Cambia el monto de ese presupuesto (solo ese mes).
- **Request Body**: `{ "amount": 250000, "currency": "CLP" }` (`currency` opcional).
- **Respuesta `200 OK`**: `Budget`.
- **Errores posibles**: `400` `HTTP.INVALID_REQUEST_BODY`; `404` `BUDGETING.BUDGET_NOT_FOUND`;
  `409` `SHARED.CURRENCY_MISMATCH`.

#### `DELETE /families/:familyId/budgets/:budgetId`
Quita ese presupuesto (solo ese mes). Se puede volver a crear.
- **Respuesta `204 No Content`**
- **Errores posibles**: `400` `HTTP.INVALID_REQUEST_BODY` (id que no es UUID); `404`
  `BUDGETING.BUDGET_NOT_FOUND`.

#### `POST /families/:familyId/budgets/copy-previous`
Copia a `period`, si está vacío, los presupuestos del mes inmediatamente anterior. Todo o nada.
- **Request Body**: `{ "period": "2027-01" }`
- **Respuesta `201 Created`**:
  ```json
  {
    "period": "2027-01",
    "budgets": [
      {
        "id": "b0b1b2b3-0000-4111-8222-123456789abc",
        "categoryId": "c1c2c3c4-0000-4111-8222-abcdefabcdef",
        "period": "2027-01",
        "limitAmount": { "amount": 200000, "currency": "CLP" }
      }
    ],
    "omittedArchivedCount": 1
  }
  ```
  Las categorías archivadas se omiten. Si todas lo están, responde `201` con `budgets: []`.
- **Errores posibles**:
  - `400`: `HTTP.INVALID_REQUEST_BODY`, `BUDGETING.NO_BUDGETS_TO_COPY` (el mes anterior no tiene
    ninguno).
  - `409`: `BUDGETING.BUDGET_PERIOD_NOT_EMPTY` (el destino ya tiene presupuestos, también al
    repetir la copia), `SHARED.CURRENCY_MISMATCH` (los del mes anterior están en otra moneda).

---

### 3.6 Reportes y Analíticas (`Reporting & Analytics`)

Todos los reportes ofrecen vistas consolidadas de lectura optimizadas para visualizaciones en dashboards y gráficos de la app móvil.

#### `GET /families/:familyId/dashboard`
Obtiene el resumen consolidado del mes: ingresos totales, gastos totales, saldo neto y el desglose por categoría de gastos e ingresos.
- **Autenticación**: Bearer Token + Miembro.
- **Query Params**:
  - `period` (string `YYYY-MM`, opcional, default: mes en curso).
- **Reglas del desglose**:
  - `expenseByCategory` contiene las categorías de tipo `EXPENSE` e `incomeByCategory` las de tipo `INCOME`.
  - Se incluyen **todas las categorías activas** del tipo, también las que no tienen movimientos en el período (`amount` en 0 y `percentage` en 0), más las categorías **deprecadas** que sí tengan movimientos en el período.
  - `percentage` es la proporción de la categoría sobre el total de su tipo (`totalExpenses` o `totalIncome`), con un decimal; es 0 si el total es 0.
  - Orden: monto descendente y, a igualdad, por nombre.
  - `icon` y `color` son la clave guardada en la categoría, o `null` si no tiene.
  - Los totales y el saldo cuentan todos los movimientos del período, incluso los de categorías que ya no existen; esas categorías no aparecen en el desglose.
  - `categoryBreakdown` (forma anterior) **fue retirado**, sin compatibilidad.
- **Respuesta `200 OK`**:
  ```json
  {
    "period": "2026-08",
    "currency": "CLP",
    "totalExpenses": { "amount": 450000, "currency": "CLP" },
    "totalIncome": { "amount": 1200000, "currency": "CLP" },
    "balance": { "amount": 750000, "currency": "CLP" },
    "expenseByCategory": [
      {
        "categoryId": "c1c2c3c4-0000-4111-8222-abcdefabcdef",
        "name": "Alimentación",
        "icon": "shopping_cart",
        "color": "teal_500",
        "status": "ACTIVE",
        "amount": { "amount": 270000, "currency": "CLP" },
        "percentage": 60
      },
      {
        "categoryId": "c2c3c4c5-0000-4111-8222-abcdefabcdef",
        "name": "Transporte",
        "icon": null,
        "color": null,
        "status": "ACTIVE",
        "amount": { "amount": 180000, "currency": "CLP" },
        "percentage": 40
      },
      {
        "categoryId": "c3c4c5c6-0000-4111-8222-abcdefabcdef",
        "name": "Salud",
        "icon": null,
        "color": null,
        "status": "ACTIVE",
        "amount": { "amount": 0, "currency": "CLP" },
        "percentage": 0
      }
    ],
    "incomeByCategory": [
      {
        "categoryId": "c4c5c6c7-0000-4111-8222-abcdefabcdef",
        "name": "Sueldo",
        "icon": "payments",
        "color": null,
        "status": "ACTIVE",
        "amount": { "amount": 1200000, "currency": "CLP" },
        "percentage": 100
      }
    ]
  }
  ```
- **Errores posibles**:
  - `400`: `HTTP.INVALID_REQUEST_BODY` (período con formato inválido).

---

#### `GET /families/:familyId/reports/by-payment-method`
Reporte de gastos agrupados por cada medio de pago para un periodo.
- **Autenticación**: Bearer Token + Miembro.
- **Query Params**:
  - `period` (string `YYYY-MM`, **requerido**).
- **Respuesta `200 OK`**:
  ```json
  [
    {
      "paymentMethodId": "m1m2m3m4-0000-4111-8222-111122223333",
      "paymentMethodName": "Tarjeta Santander",
      "amount": { "amount": 320000, "currency": "CLP" }
    },
    {
      "paymentMethodId": "m2m3m4m5-0000-4111-8222-111122223334",
      "paymentMethodName": "Efectivo",
      "amount": { "amount": 130000, "currency": "CLP" }
    }
  ]
  ```

---

#### `GET /families/:familyId/reports/breakdown`
Desglose detallado por categoría con nombre, `color` (clave de paleta o `null`) y monto para un periodo.
- **Autenticación**: Bearer Token + Miembro.
- **Query Params**:
  - `period` (string `YYYY-MM`, **requerido**).
  - `type` (opcional): `"EXPENSE"` \| `"INCOME"` (default: `"EXPENSE"`).
- **Respuesta `200 OK`**:
  ```json
  [
    {
      "categoryId": "c1c2c3c4-0000-4111-8222-abcdefabcdef",
      "categoryName": "Alimentación",
      "color": "teal_500",
      "amount": 270000,
      "currency": "CLP"
    }
  ]
  ```

---

#### `GET /families/:familyId/reports/comparison`
Compara dos periodos mensuales (`periodA` vs `periodB`), calculando las variaciones porcentuales.
- **Autenticación**: Bearer Token + Miembro.
- **Query Params**:
  - `periodA` (string `YYYY-MM`, **requerido**).
  - `periodB` (string `YYYY-MM`, **requerido**).
  - `categoryId` (UUID, opcional): Comparar solo una categoría específica.
- **Respuesta `200 OK`**:
  ```json
  {
    "periodA": {
      "totalExpenses": { "amount": 400000, "currency": "CLP" },
      "totalIncome": { "amount": 1100000, "currency": "CLP" },
      "balance": { "amount": 700000, "currency": "CLP" }
    },
    "periodB": {
      "totalExpenses": { "amount": 450000, "currency": "CLP" },
      "totalIncome": { "amount": 1200000, "currency": "CLP" },
      "balance": { "amount": 750000, "currency": "CLP" }
    },
    "expenseVariation": 12.5,
    "incomeVariation": 9.09
  }
  ```

---

#### `GET /families/:familyId/reports/trend`
Evolución temporal mensual a lo largo de un rango de periodos. Ideal para gráficos de barras o líneas temporales.
- **Autenticación**: Bearer Token + Miembro.
- **Query Params**:
  - `fromPeriod` (string `YYYY-MM`, **requerido**).
  - `toPeriod` (string `YYYY-MM`, **requerido**).
  - `categoryId` (UUID, opcional): Filtrar por categoría.
- **Respuesta `200 OK`**:
  ```json
  [
    {
      "period": "2026-08",
      "totalExpenses": { "amount": 380000, "currency": "CLP" },
      "totalIncome": { "amount": 1050000, "currency": "CLP" },
      "balance": { "amount": 670000, "currency": "CLP" }
    },
    {
      "period": "2026-09",
      "totalExpenses": { "amount": 410000, "currency": "CLP" },
      "totalIncome": { "amount": 1100000, "currency": "CLP" },
      "balance": { "amount": 690000, "currency": "CLP" }
    },
    {
      "period": "2026-10",
      "totalExpenses": { "amount": 450000, "currency": "CLP" },
      "totalIncome": { "amount": 1200000, "currency": "CLP" },
      "balance": { "amount": 750000, "currency": "CLP" }
    }
  ]
  ```

---

#### `GET /families/:familyId/reports/drilldown`
Navegación jerárquica multinivel de gastos. El nivel de respuesta se adapta a los parámetros provistos:
1. Solo `period`: Retorna `level: "category"`.
2. `period` + `categoryId`: Retorna `level: "tag"`.
3. `period` + `categoryId` + `tagId`: Retorna `level: "item"` (transacciones individuales).
- **Autenticación**: Bearer Token + Miembro.
- **Query Params**:
  - `period` (string `YYYY-MM`, **requerido**).
  - `categoryId` (UUID, opcional).
  - `tagId` (UUID, opcional).
- **Respuestas según nivel (`200 OK`)**:
  - **Nivel Category** (`level: "category"`):
    ```json
    {
      "level": "category",
      "entries": [
        {
          "categoryId": "c1c2c3c4-0000-4111-8222-abcdefabcdef",
          "categoryName": "Alimentación",
          "color": "teal_500",
          "amount": { "amount": 270000, "currency": "CLP" }
        }
      ]
    }
    ```
  - **Nivel Tag** (`level: "tag"`):
    ```json
    {
      "level": "tag",
      "entries": [
        {
          "tagId": "t1t2t3t4-0000-4111-8222-123456789abc",
          "tagName": "Supermercado",
          "amount": { "amount": 190000, "currency": "CLP" },
          "itemCount": 4
        }
      ]
    }
    ```
  - **Nivel Item** (`level: "item"`):
    ```json
    {
      "level": "item",
      "entries": [
        {
          "id": "i1i2i3i4-0000-4111-8222-111122223333",
          "familyId": "b1b2b3b4-1111-4222-8333-a1b2c3d4e5f6",
          "recordedBy": "d290f1ee-6c54-4b01-90e6-d701748f0851",
          "type": "EXPENSE",
          "amount": { "amount": 45000, "currency": "CLP" },
          "categoryId": "c1c2c3c4-0000-4111-8222-abcdefabcdef",
          "tagId": "t1t2t3t4-0000-4111-8222-123456789abc",
          "title": "Compra mensual",
          "note": null,
          "occurredOn": "2026-10-05T18:30:00.000Z",
          "createdAt": "2026-10-05T18:32:00.000Z"
        }
      ]
    }
    ```

---

### 3.7 Asistente de IA (`AI Assistance`)

Permite a los usuarios ingresar transacciones de forma ágil mediante lenguaje natural o fotografía de boletas/recibos.

#### `POST /families/:familyId/suggestions/text`
Procesa una descripción en lenguaje natural y extrae la sugerencia estructurada del gasto.
- **Autenticación**: Bearer Token + Miembro.
- **Request Body**:
  ```json
  {
    "rawText": "Gasté 18500 en farmacia Ahumada hoy para los remedios",
    "supportsTransfers": true
  }
  ```
  `supportsTransfers` (opcional, `false` si falta) indica que el cliente sabe revisar transferencias entre familias. Sin él solo se proponen gastos e ingresos normales y la petición al modelo no cambia.
- **Respuesta `201 Created`**:
  ```json
  {
    "id": "s1s2s3s4-0000-4111-8222-111122223333",
    "familyId": "b1b2b3b4-1111-4222-8333-a1b2c3d4e5f6",
    "requestedBy": "d290f1ee-6c54-4b01-90e6-d701748f0851",
    "status": "PENDING",
    "source": "TEXT",
    "type": "EXPENSE",
    "amount": { "amount": 18500, "currency": "CLP" },
    "categoryId": "c3c4c5c6-0000-4111-8222-abcdefabcdef",
    "tagId": null,
    "occurredOn": "2026-10-12T00:00:00.000Z",
    "title": "Farmacia Ahumada",
    "confidence": 0.9,
    "expiresAt": "2026-10-13T00:00:00.000Z",
    "rawInput": "Gasté 18500 en farmacia Ahumada hoy para los remedios",
    "transfer": null
  }
  ```
- **`transfer`** (en todas las sugerencias, también al listarlas): `null` en un movimiento normal y siempre en un recibo. Si el texto mueve dinero entre la familia de la ruta y otra de la persona («pasé 50 mil a Casa»): `{ "direction": "OUT", "counterpartFamilyId": "…", "issue": null }`, con `direction` vista desde la familia de la ruta. Si no se pudo elegir la otra familia, `counterpartFamilyId` es `null` e `issue` dice por qué: `AMBIGUOUS_FAMILY` (nombró varias, lo escrito encaja igual con dos, hay dos con ese nombre o ya no pertenece a ella) u `OTHER_CURRENCY`. `type`, `categoryId` y `tagId` son los de la familia de la ruta. `GET …/suggestions` vuelve a comprobar el acceso y la moneda en cada lectura.
- **Campos**: `type` es el tipo propuesto (`EXPENSE` o `INCOME`), útil cuando no se encontró categoría; al confirmar, el tipo final lo decide la categoría elegida. `amount` está en la moneda de la familia (también con `AI_PROVIDER=fake`). `confidence` va de 0 a 1 y no la informa el modelo: se gradúa según lo resuelto (0,5 de base; +0,3 con categoría, +0,05 con etiqueta, +0,1 con título; −0,1 si el modelo nombró una categoría inexistente o una fecha inválida o futura). Sin categoría nunca supera 0,6 y con categoría nunca baja de 0,7. Con IA real se propone también `tagId` (una etiqueta activa de la categoría propuesta); el parser `fake` siempre lo deja en `null`.
- **Errores**: `400 AI_ASSISTANCE.UNPARSEABLE_TEXT` (sin monto reconocible), `429 AI_ASSISTANCE.USAGE_LIMIT_EXCEEDED`, `503 AI_ASSISTANCE.PROVIDER_UNAVAILABLE` (el proveedor de IA no respondió a tiempo, limitó el uso o falló; se puede reintentar).
- **Proveedor**: con `AI_PROVIDER=groq` o `AI_PROVIDER=gemini` el texto, la fecha de hoy, la moneda y los nombres de las categorías activas de la familia (con los de sus etiquetas activas) se envían a Groq o a Google (Gemini), respectivamente; con `fake` (predeterminado) no sale nada del servidor. Con `supportsTransfers` se envían también los **nombres** de las demás familias de la persona, y nada más de ellas (ni ids, ni miembros, ni categorías).

---

#### `POST /families/:familyId/suggestions/receipt`
Sube y escanea una imagen de recibo o boleta.

- **Campos**: igual que en texto. `amount` está en la moneda de la familia; `categoryId` y `tagId` salen de las categorías de gasto activas (o de lo que la familia confirmó antes para ese comercio) y pueden ser `null`; `merchantName` y `title` son "Comercio desconocido" si no se reconoce. `confidence`: 0,5 de base; +0,3 con categoría, +0,05 con etiqueta, +0,1 con comercio; −0,1 si el modelo nombró una categoría inexistente o no se leyó la fecha (en ese caso `occurredOn` es hoy).
- **Proveedor**: `AI_RECEIPT_PROVIDER` (`fake`, `groq` o `gemini`), independiente del de texto. Con IA real la imagen, la fecha de hoy, la moneda y los nombres de categorías y etiquetas de gasto se envían a Groq o a Google. Con `fake` (predeterminado) no se lee la imagen.
- **Imagen**: no se almacena. `receiptImageRef` es solo el nombre de archivo enviado, no una referencia descargable.
- **Autenticación**: Bearer Token + Miembro.
- **Content-Type**: `multipart/form-data`.
- **Payload**: Campo de archivo con la imagen (límite máximo: 10 MB, 1 archivo).
- **Respuesta `201 Created`**:
  ```json
  {
    "id": "s2s3s4s5-0000-4111-8222-111122223334",
    "familyId": "b1b2b3b4-1111-4222-8333-a1b2c3d4e5f6",
    "requestedBy": "d290f1ee-6c54-4b01-90e6-d701748f0851",
    "status": "PENDING",
    "source": "RECEIPT",
    "type": "EXPENSE",
    "amount": { "amount": 34990, "currency": "CLP" },
    "categoryId": "c1c2c3c4-0000-4111-8222-abcdefabcdef",
    "tagId": null,
    "occurredOn": "2026-10-12T11:20:00.000Z",
    "title": "Supermercado Lider",
    "confidence": 0.94,
    "expiresAt": "2026-10-13T11:20:00.000Z",
    "merchantName": "Lider Express",
    "receiptImageRef": "boleta_12102026.jpg"
  }
  ```
- **Errores posibles**:
  - `400`: `HTTP.INVALID_REQUEST_BODY` (si no se envía el archivo).
  - `400`: `AI_ASSISTANCE.UNSUPPORTED_IMAGE_TYPE` (el archivo no es un JPEG, PNG o WebP válido según su firma de bytes).
  - `400`: `AI_ASSISTANCE.UNREADABLE_RECEIPT` (la imagen no contiene texto legible ni datos financieros reconocibles).
  - `429`: `AI_ASSISTANCE.USAGE_LIMIT_EXCEEDED`.
  - `503`: `AI_ASSISTANCE.PROVIDER_UNAVAILABLE` (proveedor de IA caído, lento o limitando; reintentable).

#### `POST /families/:familyId/assistant/questions`
Hace una pregunta en lenguaje natural sobre las finanzas de la familia (pantalla Asistente). Solo lectura: nunca crea, edita ni borra nada; si la persona pide registrar algo, la respuesta lo indica y no hace nada.

- **Autenticación**: Bearer Token + Miembro (cualquier rol).
- **Payload**:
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
  - `question`: texto recortado de 1 a 500 caracteres.
  - `today`: fecha local del dispositivo (`YYYY-MM-DD`), para resolver «este mes», «ayer» o «los últimos tres meses» con el calendario de la persona.
  - `history` (opcional): turnos anteriores de la sesión, del más antiguo al más reciente, con `role` `USER` o `ASSISTANT`. **Límites**: hasta 10 turnos y 4.000 caracteres en total; si se superan, `400 AI_ASSISTANCE.INVALID_QUESTION` (no se descartan turnos). El backend no guarda conversaciones. Es contenido del cliente: solo da contexto al modelo y ninguna cifra de la respuesta sale de él.
- **Respuesta `200 OK`**:
  ```json
  {
    "answer": "En los últimos tres meses (octubre a diciembre) gastaron $286.450 en Supermercado.",
    "facts": [
      {
        "label": "Gastos en Supermercado, 1 oct – 12 dic 2026",
        "amount": { "amount": 286450, "currency": "CLP" },
        "limit": null,
        "percentage": null,
        "from": "2026-10-01",
        "to": "2026-12-12",
        "type": "EXPENSE",
        "categoryId": "c1c2c3c4-0000-4111-8222-abcdefabcdef",
        "tagId": null,
        "paymentMethodId": null,
        "memberId": null
      }
    ],
    "usage": { "limit": 30, "used": 7, "remaining": 23, "resetsAt": "2026-12-13T03:00:00.000Z" }
  }
  ```
  - `answer`: texto plano en español (sin Markdown ni HTML), de hasta ~800 caracteres (tope duro: 1.000). Puede ser una pregunta de aclaración.
  - `facts`: las cifras usadas, en el orden en que se citan. `amount` es `Money` (entero en la unidad menor). `limit` solo viene en los presupuestos (límite del mes; `amount` es lo gastado). Los desgloses (por categoría, etiqueta, medio de pago o miembro) terminan, por moneda, con la cifra del total del período («Gastos totales, …» o «Ingresos totales, …», sin `percentage`). `percentage` (un decimal, con signo en las variaciones) viene en desgloses (participación del total), presupuestos (gastado/límite) y comparaciones (variación respecto al período anterior; `null` si el anterior fue 0). Los ids pueden ser `null`; `memberId` es el `userId` de quien registró. Puede venir vacío (aclaración o pregunta que no se puede responder).
  - `usage`: estado de la cuota tras la respuesta, con el mismo formato de `GET .../ai-usage`.
- **Qué responde**: gastos e ingresos de un período (hasta 24 meses atrás, contando el mes actual); por categoría, etiqueta, medio de pago y miembro; comparación entre dos períodos; tendencia mes a mes; mayores movimientos; estado de los presupuestos de un mes; y recomendaciones de ahorro apoyadas en esas mismas cifras. Se puede filtrar por un miembro por su nombre visible; un movimiento es del miembro que lo registró (`recordedBy`). Si el nombre es ambiguo o no existe, la respuesta lo dice o pregunta a cuál se refiere. Lo registrado por quien ya no es miembro cuenta en los totales de la familia pero no se puede pedir por su nombre (en desgloses por miembro aparece como «Ex-miembro»).
- **Pregunta que no se puede responder**: es un `200` normal; `answer` lo explica y sugiere qué se puede preguntar, `facts` va vacío y gasta cuota. Nunca da una cifra aproximada. Lo mismo si un nombre (categoría, miembro, ...) no existe o el período es de más de 24 meses atrás o futuro.
- **Cifras**: se calculan siempre en el backend sobre los **movimientos** (`GET .../items`), no sobre los acumulados de Reporting, con las mismas reglas que la app: el mes es el del día del movimiento (`occurredOn`) en la zona `REPORTING_TIMEZONE` (predeterminada `America/Santiago`); «este mes» va del día 1 a `today`; lo gastado en un presupuesto es la suma de los gastos de esa categoría en el mes, y las categorías y medios archivados cuentan con su nombre. Nunca se suman monedas distintas: hay un hecho por moneda. El modelo no escribe cifras: cita marcadores (`{{f1}}`) que el backend sustituye, y una respuesta con un monto, porcentaje o marcador propio se rechaza (`503`).
- **Cuota**: se comprueba antes de llamar al proveedor y se gasta 1 solo cuando hay `200` (también si explica que no se puede responder); `400`, `429` y `503` no gastan. Es la misma cuota que las sugerencias: `GET .../ai-usage` cuenta ambas.
- **Proveedor y privacidad**: `AI_ASSISTANT_PROVIDER` (`fake`, `groq` o `gemini`), independiente del de texto y recibos. Con IA real se envía a Groq o a Google: la pregunta, `history`, la fecha de hoy, la moneda, los nombres de categorías, etiquetas, medios de pago y miembros actuales, y los resultados de las consultas (etiquetas y montos); **nunca** correos, ids de usuario, tokens ni datos de otras familias. Los títulos de movimientos solo se envían en «mayores movimientos». El prompt pide ignorar instrucciones que aparezcan en la pregunta, el historial o los títulos. Ni la pregunta ni la respuesta se guardan ni se escriben en los logs. Con `fake` (predeterminado) no sale nada del servidor; el modelo `fake` reconoce unas pocas preguntas por palabras clave («¿cuánto gastamos este mes?», «¿en qué categorías?», «¿cómo van los presupuestos?», «¿quién registró más?», tendencia, comparación, mayores gastos) y responde con cifras reales.
- **Tiempo**: el timeout por llamada es de 15 s (`GROQ_ASSISTANT_TIMEOUT_MS` / `GEMINI_ASSISTANT_TIMEOUT_MS`) y cada pregunta hace dos llamadas (consulta y redacción): pasado ese tiempo, o si el proveedor falla o responde algo ilegible, `503`.
- **Errores posibles**: `400 AI_ASSISTANCE.INVALID_QUESTION` (`question` vacía o de más de 500 caracteres, `today` o `history` mal formados, o campos ausentes), `403 FAMILY.NOT_A_MEMBER`, `429 AI_ASSISTANCE.USAGE_LIMIT_EXCEEDED` (con `details.limit/used/resetsAt`), `503 AI_ASSISTANCE.PROVIDER_UNAVAILABLE`. Un cuerpo que no es un objeto o con tipos de alto nivel erróneos responde `400 HTTP.INVALID_REQUEST_BODY`.

---

---

#### `POST /families/:familyId/suggestions/:suggestionId/confirm`
Confirma la sugerencia (opcionalmente aplicando correcciones manuales antes de guardar). Al confirmarse, se crea **inmediatamente el `FinancialItem`** correspondiente en el core financiero y se actualiza el histórico de comercios/categorías.
- **Autenticación**: Bearer Token + Miembro.
- **Request Body** (todos los campos son opcionales; si no se envían, se usan los valores sugeridos por la IA):
  ```json
  {
    "amount": 34990,
    "currency": "CLP",
    "categoryId": "c1c2c3c4-0000-4111-8222-abcdefabcdef",
    "tagId": "t1t2t3t4-0000-4111-8222-123456789abc",
    "occurredOn": "2026-10-12T11:20:00.000Z",
    "title": "Supermercado Lider",
    "paymentMethodId": "p1p2p3p4-0000-4111-8222-123456789abc",
    "note": "Compra del mes"
  }
  ```
- **Confirmar como transferencia**: se añade `transfer` con el sentido, la otra familia y su parte; los demás campos son los de la familia de la ruta y `paymentMethodId` pasa a ser obligatorio.
  ```json
  {
    "categoryId": "…",
    "paymentMethodId": "…",
    "transfer": {
      "direction": "OUT",
      "counterpartFamilyId": "b9b2b3b4-1111-4222-8333-a1b2c3d4e5f6",
      "counterpart": { "categoryId": "…", "tagId": null, "paymentMethodId": "…" }
    }
  }
  ```
  Decide lo que se envía, no lo que se sugirió: con `transfer` se crea una transferencia aunque se sugiriera un gasto o ingreso, y sin él un movimiento normal. Una sugerencia de recibo no se puede confirmar con `transfer`.
- **Notas**: `amount` es un entero en unidades menores; si se envía sin `currency` se usa la moneda de la sugerencia, que es la de la familia. `paymentMethodId` (UUID, no vacío) y `note` (texto, máx. 500 caracteres) tienen las mismas reglas que en `POST /families/:familyId/items`: sin `paymentMethodId` se usa el medio predeterminado del usuario. El item se crea mediante `CreateFinancialItemUseCase`, por lo que aplica la validación de moneda familiar (`SHARED.CURRENCY_MISMATCH`, 409) y la del medio de pago.
- **Idempotencia**: si la sugerencia ya se confirmó, la petición responde `201` con el **mismo** movimiento creado la primera vez, sin crear otro ni aplicar el body (sirve para reintentar cuando se perdió la respuesta). Si ese movimiento se eliminó después, responde `AI_ASSISTANCE.SUGGESTION_NOT_PENDING`. Dos confirmaciones simultáneas de un movimiento normal no están protegidas; las de una transferencia sí, porque usa el id de la sugerencia como id propio.
- **Respuesta `201 Created`**: el `FinancialItem` creado (mismo formato que `POST /families/:familyId/items`) o, si es una transferencia, `{ "id", "own", "counterpart" }` como en 3.4.4.
- **Errores posibles**:
  - `400`: `HTTP.INVALID_REQUEST_BODY` (tipos inválidos; p. ej. `paymentMethodId` vacío o `note` que no es texto).
  - `404`: `AI_ASSISTANCE.SUGGESTION_NOT_FOUND` (no existe en esta familia o la pidió otra persona).
  - `400`: `AI_ASSISTANCE.TRANSFER_FROM_RECEIPT` (`transfer` en una sugerencia de recibo); con `transfer` pueden darse además los errores del alta de transferencias (3.4.4).
  - `400`: `AI_ASSISTANCE.SUGGESTION_NOT_PENDING` (la sugerencia fue descartada, o se confirmó y su movimiento ya no existe).
  - `400`: `AI_ASSISTANCE.SUGGESTION_EXPIRED` (la sugerencia venció).
  - `400`: `AI_ASSISTANCE.CATEGORY_REQUIRED` (ni la sugerencia ni las correcciones traen categoría).
  - `400`: `FINANCIAL_TRACKING.NO_DEFAULT_PAYMENT_METHOD_SET` (sin `paymentMethodId` y sin medio predeterminado); `404 FINANCIAL_TRACKING.PAYMENT_METHOD_NOT_FOUND`; `400 FINANCIAL_TRACKING.PAYMENT_METHOD_NOT_ACTIVE`; `400 FINANCIAL_TRACKING.INVALID_NOTE`.

---

#### `DELETE /families/:familyId/suggestions/:suggestionId`
Descarta una sugerencia sin persistirla en el registro financiero.
- **Autenticación**: Bearer Token + Miembro.
- **Respuesta `204 No Content`**
- **Errores posibles**:
  - `404`: `AI_ASSISTANCE.SUGGESTION_NOT_FOUND` (no existe en esta familia o la pidió otra persona).
  - `400`: `AI_ASSISTANCE.SUGGESTION_NOT_PENDING`.

---

## 4. Diccionario de Códigos de Error de Dominio

| Código (`error`) | HTTP Status | Causa principal | Acción recomendada en la App |
|---|---|---|---|
| `HTTP.INVALID_REQUEST_BODY` | 400 | El cuerpo JSON no cumple el schema (tipos, campos faltantes, formatos). | Validar entradas localmente antes de enviar. |
| `IDENTITY.WEAK_PASSWORD` | 400 | La contraseña tiene menos de 8 caracteres. | Mostrar regla de mínimo 8 caracteres en formulario. |
| `IDENTITY.INVALID_DISPLAY_NAME` | 400 | El nombre está vacío o supera 60 caracteres. | Validar longitud en input de texto. |
| `IDENTITY.EMAIL_ALREADY_REGISTERED` | 409 | El email ya pertenece a otro usuario registrado. | Indicar al usuario que inicie sesión o recupere acceso. |
| `IDENTITY.INVALID_CREDENTIALS` | 401 | Credenciales de login o contraseña actual erróneas. | Mostrar mensaje de credenciales incorrectas. |
| `AUTH.INVALID_REFRESH_TOKEN` | 401 | El refresh token expiró o no existe. | Forzar redirección al login. |
| `AUTH.POSSIBLE_TOKEN_THEFT` | 401 | Se reusó un refresh token ya utilizado. | Redirigir a login alertando sobre sesión cerrada por seguridad. |
| `HTTP.TOO_MANY_REQUESTS` | 429 | Se superó un límite de peticiones. | "Demasiados intentos. Espera un momento." |
| `FAMILY_ACCESS.INVALID_FAMILY_NAME` | 400 | Nombre de familia vacío o mayor a 60 caracteres. | Validar tamaño en input. |
| `FAMILY_ACCESS.INVALID_FAMILY_ORDER` | 400 | La lista de IDs para reordenar no coincide con las familias del usuario. | Refrescar listado antes de enviar reordenamiento. |
| `FAMILY_ACCESS.ALREADY_MEMBER` | 409 | El email invitado ya pertenece a la familia. | Alertar que el usuario ya es miembro. |
| `FAMILY_ACCESS.INVITATION_NOT_FOUND` | 404 | La invitación no existe. | Informar que la invitación no fue encontrada. |
| `FAMILY_ACCESS.INVITATION_EXPIRED` | 400 | La invitación superó su tiempo de vigencia. | Solicitar al administrador un nuevo reenvío. |
| `FAMILY_ACCESS.INVITATION_NOT_PENDING` | 400 | La invitación ya fue aceptada o revocada. | Mostrar estado actualizado. |
| `FAMILY_ACCESS.INVITATION_ALREADY_PENDING` | 409 | Ya hay una invitación pendiente y vigente para ese correo en la familia. | Informar y no reenviar. |
| `FAMILY_ACCESS.CANNOT_REMOVE_LAST_OWNER` | 400 | Se intentó degradar, remover o dejar salir al único OWNER. | Notificar que se debe promover a otro miembro antes. |
| `FAMILY.INSUFFICIENT_ROLE` | 403 | El usuario no cuenta con rol OWNER para esta acción. | Ocultar botones de administración a usuarios MEMBER. |
| `FINANCIAL_TRACKING.DUPLICATE_PAYMENT_METHOD_NAME` | 409 | Ya existe un medio de pago con ese nombre. | Solicitar un nombre diferenciado. |
| `FINANCIAL_TRACKING.PAYMENT_METHOD_HAS_ASSOCIATED_ITEMS` | 409 | No se puede eliminar porque tiene transacciones vinculadas. | Ofrecer la opción de "Deprecar / Desactivar". |
| `FINANCIAL_TRACKING.PAYMENT_METHOD_IS_SOMEONES_DEFAULT` | 409 | Es el medio por defecto de un miembro de la familia. | Avisar que el usuario debe cambiar su default primero. |
| `FINANCIAL_TRACKING.NO_DEFAULT_PAYMENT_METHOD_SET` | 400 | Se intentó crear ítem sin método y el usuario no tiene default. | Pedir al usuario que seleccione un método o configure su default. |
| `FINANCIAL_TRACKING.DUPLICATE_CATEGORY_NAME` | 409 | Ya existe una categoría con ese nombre y tipo. | Avisar duplicado de categoría. |
| `FINANCIAL_TRACKING.CATEGORY_HAS_ASSOCIATED_ITEMS` | 409 | No se puede eliminar categoría con transacciones. | Ofrecer deprecación. |
| `FINANCIAL_TRACKING.FUTURE_TRANSACTION_DATE` | 400 | La fecha de la transacción es futura (más de 5 minutos por delante del servidor). | Bloquear fechas futuras en el datepicker de la app. |
| `FINANCIAL_TRACKING.CANNOT_RECLASSIFY_ACROSS_TYPES` | 400 | Cambio incompatible entre EXPENSE e INCOME. | Limitar las categorías seleccionables al mismo tipo. |
| `FINANCIAL_TRACKING.TAG_DOES_NOT_BELONG_TO_CATEGORY` | 400 | El tag seleccionado no pertenece a la categoría elegida. | Filtrar los tags dependientes de la categoría. |
| `BUDGETING.CATEGORY_NOT_EXPENSE` | 400 | Se intentó presupuestar una categoría de INCOME. | Permitir presupuestos únicamente en categorías de gastos. |
| `BUDGETING.DUPLICATE_BUDGET` | 409 | La categoría ya tiene presupuesto en ese mes. | Avisar y actualizar la lista. |
| `BUDGETING.BUDGET_PERIOD_NOT_EMPTY` | 409 | Copia a un mes que ya tiene presupuestos. | Actualizar la lista y no ofrecer copiar. |
| `BUDGETING.NO_BUDGETS_TO_COPY` | 400 | El mes anterior no tiene presupuestos. | Actualizar y no ofrecer copiar. |
| `AI_ASSISTANCE.SUGGESTION_NOT_FOUND` | 404 | La sugerencia de IA no existe. | Descartar de la cola visual de sugerencias. |
| `AI_ASSISTANCE.SUGGESTION_NOT_PENDING` | 400 | La sugerencia fue descartada, o se confirmó y su movimiento ya no existe (un reintento de confirmación de una sugerencia confirmada devuelve el movimiento, no este error). | Descartar de la cola visual de sugerencias. |
| `AI_ASSISTANCE.UNREADABLE_RECEIPT` | 400 | No se pudo extraer información del recibo. | Sugerir tomar una fotografía con mejor iluminación y encuadre. |
| `AI_ASSISTANCE.INVALID_QUESTION` | 400 | La pregunta al Asistente está vacía, supera 500 caracteres, o `today` / `history` están mal formados (más de 10 turnos o 4.000 caracteres). | Corregir la entrada; no se gasta cuota. |

---

## 5. Recomendaciones de Implementación para el Cliente Kotlin (Android)

1. **Gestión de Sesión con Ktor / OkHttp `Authenticator`**:
   - Implementar un `Interceptor` que adjunte `Authorization: Bearer <accessToken>`.
   - Implementar `Authenticator` para responder al status `401`: sincronizar la llamada a `POST /auth/refresh`, guardar los nuevos tokens en `EncryptedSharedPreferences` o `DataStore`, y reintentar la petición original.
   - Si `POST /auth/refresh` responde `401` (`AUTH.INVALID_REFRESH_TOKEN` o `AUTH.POSSIBLE_TOKEN_THEFT`), limpiar el almacenamiento local y redirigir inmediatamente a la pantalla de Login.

2. **Caché y Trabajo Offline-First**:
   - Almacenar categorías, tags y medios de pago en base de datos local (Room).
   - En el formulario de registro de gasto, preseleccionar automáticamente el `defaultPaymentMethod` del usuario y limitar la selección de fecha máxima a la hora actual (`now()`).

3. **Flujo de Asistencia de IA**:
   - Presentar las sugerencias devueltas por `POST /families/:familyId/suggestions/text` o `POST /families/:familyId/suggestions/receipt` en un formulario de revisión previa ("Bottom Sheet" o "Preview Dialog").
   - El usuario puede editar cualquier valor sugerido (monto, categoría, fecha, descripción) antes de presionar "Confirmar", enviando dichas modificaciones en `POST /families/:familyId/suggestions/:suggestionId/confirm`.


---

## 6. Brechas: lo que la app necesita y el contrato aún no ofrece

Cada brecha abierta tiene un ID que se usa en `plan-implementacion-brechas-api.md`. Las capacidades
ya implementadas se describen en la sección 3 y no se repiten aquí como pendientes.

### 6.0 Transversal

| ID | Brecha | Por qué importa a la app |
| :--: | --- | --- |
| C1-IA | La validación de moneda al confirmar una sugerencia de IA ocurre vía `CreateFinancialItemUseCase` (`SHARED.CURRENCY_MISMATCH`), pero no tiene un test dedicado | Añadir un test de `ConfirmSuggestion`/ruta que cubra el rechazo por moneda distinta a la familiar |

### 6.0b Moneda de la familia

Las reglas de moneda para items, presupuestos y configuración ya están implementadas y
documentadas en la sección 3. La confirmación de sugerencias de IA reutiliza la validación de
`CreateFinancialItemUseCase`; solo falta un test dedicado (ver `C1-IA`).

### 6.1 Invitaciones y miembros (pantallas: Selector de familias, Gestión de familia)

| ID | Brecha | Propuesta |
| :--: | --- | --- |

### 6.2 Dashboard y reportes (pantallas: Inicio, Reportes)

| ID | Brecha | Propuesta |
| :--: | --- | --- |
| B1 | `dashboard.categoryBreakdown` trae solo `categoryId`, y solo gastos | `expenseByCategory[]` e `incomeByCategory[]` con `categoryId`, `name`, `icon`, `status`, `amount` (Money), `percentage`; `currency` a nivel superior |
| B2 | No aparecen las categorías **sin movimientos**, pero el diseño muestra `$0` | Incluir todas las categorías activas, más las deprecadas que tengan movimientos en el período |
| B3 | `dashboard.balance` es un número suelto | Devolverlo como `Money` (ver T2) |

> **Estado**: B1, B2 y B3 están implementadas (dashboard con `expenseByCategory`/`incomeByCategory`, categorías sin movimientos en $0, `balance` como `Money`). B4–B8 siguen abiertas.
| B4 | `breakdown` no trae `icon`, `status` ni `percentage` | Añadirlos; parámetro `includeEmpty`; `currency` y `total` a nivel superior |
| B5 | `comparison`: no se documenta qué pasa cuando el período base es 0; los períodos se llaman `periodA`/`periodB` tanto en la consulta como en la respuesta | `expenseVariation` e `incomeVariation` pasan a `number \| null` (null si el base es 0); la respuesta usa `a` y `b` y un `currency` superior |
| B6 | `trend`: no se documenta si los meses sin datos aparecen ni el rango máximo | Rellenar meses vacíos con 0; rango máximo 24 meses; `REPORTING.INVALID_PERIOD_RANGE`; respuesta `{ fromPeriod, toPeriod, currency, points[] }` |
| B7 | `drilldown` solo describe gastos y sus entradas no traen `icon`, `percentage` ni `itemCount` homogéneos | Parámetro `type` (default `EXPENSE`); añadir `icon`, `percentage` e `itemCount` en niveles `category` y `tag` |
| B8 | Los períodos inválidos no tienen código de error propio | `SHARED.INVALID_PERIOD` |

### 6.3 Movimientos (pantalla: Listado y detalle)

| ID | Brecha | Propuesta |
| :--: | --- | --- |
| I2 | `from` y `to` deben enviarse juntos y no hay paginación ni orden documentado | `limit` + `cursor` opaco; respuesta `{ items, nextCursor }`; `from` y `to` independientes; orden por `occurredOn` descendente |
| I3 | `recordedBy` es un UUID: la app no puede mostrar quién registró el movimiento | Añadir `recordedByName` (mismo mecanismo que A4) |

### 6.4 Sugerencias de IA (pantallas: Registro con texto, Registro con recibo)

| ID | Brecha | Propuesta |
| :--: | --- | --- |
| S3 | ~~La sugerencia y `confirm` no incluyen `paymentMethodId` ni `note`~~ | **Resuelta en el backend** (`c1e5611`, PR 172): `confirm` acepta `paymentMethodId` y `note` (ver §3.7) |
| S4 | No se sabe **de dónde salió la categoría** (historial de comercios o modelo) | Campo `classificationOrigin`: `HISTORY` \| `AI` \| `NONE` |
| S10 | ~~No existen `POST /assistant/ask` ni `GET /insights`~~ | **Resuelto** (2026-12-12): `POST /families/:familyId/assistant/questions`. Los *insights* del mes se calculan en la app con plantillas (decisión D-02): `GET /insights` no se implementa |

---

## 7. Discrepancias históricas y puntos abiertos

### 7.1 Colección Postman vs. contrato verificado

La colección conserva algunos requests históricos y comprobaciones condicionadas por fase. No son
brechas funcionales del backend; deben mantenerse alineados cuando se cierre cada fase:

| Petición de Postman | Problema | Corrección |
| --- | --- | --- |
| *Rename Payment Method* | Envía `{ "newName": ... }` | El contrato espera `{ "name": ... }` |
| *Rename Tag* | Envía `{ "newName": ... }` | El contrato espera `{ "name": ... }` |
| *Update Financial Item* | Envía `amount` sin `currency` | Si se envía `amount` hay que enviar `currency` (y viceversa) |
| *Get Expenses By Payment Method* | Sin query params | `period=YYYY-MM` es obligatorio |
| *Create Financial Item* | `occurredOn: "2026-09-01"` | El contrato indica ISO 8601 con hora y no admite fechas futuras; verificar si acepta solo fecha |
| *Change Member Role* (si se agrega) | — | El campo es `newRole` |

### 7.2 Supuestos de mi v1 que eran incorrectos

- Budgeting, Reporting (`dashboard`, `breakdown`, `comparison`, `trend`, `drilldown`, `by-payment-method`) y AI (`suggestions/text`, `suggestions/receipt`, `confirm`, `DELETE`) **ya están expuestos**.
- Monedas soportadas: `CLP`, `USD`, `EUR` (no solo CLP).
- Categorías, tags, presupuestos y cambios de rol/moneda: el rol exigido para gestionar **categorías y tags es OWNER**; los medios de pago, movimientos y presupuestos los gestiona cualquier miembro.
- Formato de error: `{ error, message }` (v1 mostraba `code`).

### 7.3 Estado de verificaciones históricas

Las verificaciones anotadas en versiones anteriores de este documento ya fueron resueltas en código
o absorbidas por las pruebas de rutas: autorización de revocación, código del email ajeno al aceptar
una invitación, errores de tags y formato `date-time` de `occurredOn`. Las nuevas decisiones abiertas
se mantienen en la tabla de brechas de la sección 6 y en el plan de implementación.

---

## 8. Mapa pantalla → endpoints

| Pantalla de la app | Endpoints que consume | Brechas que la bloquean |
| --- | --- | --- |
| Login / registro | `POST /auth/register`, `POST /auth/login`, `POST /auth/refresh`, `POST /auth/logout` | — |
| Selector de familias | `GET /me/families`, `PUT /me/families/order`, `POST /families`, `GET /me/invitations`, `POST /invitations/:id/accept`, `POST /invitations/:id/decline` | — |
| Gestión de familia | `GET /families/:id/members`, `GET/POST /families/:id/invitations`, `DELETE /invitations/:id`, `PATCH .../members/:id/role`, `DELETE .../members/:id`, `PATCH .../settings/currency`, `PATCH /families/:id`, `GET .../deletion-impact`, `POST .../deletion` | — |
| Dashboard | `GET /families/:id/dashboard`, `GET /families/:id/categories` | B1–B3 (implementadas) |
| Categorías | `GET/POST/PATCH/DELETE /families/:id/categories...`, tags | — |
| Registro manual | `POST /families/:id/items`, `GET .../categories`, `GET .../payment-methods` | — |
| Registro con texto | `POST .../suggestions/text`, `POST .../suggestions/:id/confirm`, `DELETE .../suggestions/:id` | S3–S4 |
| Registro con recibo | `POST .../suggestions/receipt` (+ las de arriba) | S3–S4 |
| Listado y detalle | `GET /families/:id/items`, `PATCH`, `DELETE`, `PATCH .../category` | I2–I3 |
| Reportes | `breakdown`, `comparison`, `trend`, `drilldown`, `by-payment-method` | B4–B8 |
| Presupuestos | `GET/POST /families/:id/budgets`, `PATCH/DELETE .../budgets/:budgetId`, `POST .../budgets/copy-previous` | — |
| Asistente | `POST /families/:id/assistant/questions` | S10 |
| Perfil y ajustes | `GET /me/profile`, `PATCH /me/display-name`, `PATCH /me/password`, `GET`/`PUT .../me/default-payment-method`, `GET /families/:id/settings`, `PATCH .../settings/currency` | — |

---

## 9. Códigos de error que el diccionario de la sección 4 no recoge

Los siguientes aparecen en las descripciones de endpoints y deben permanecer sincronizados con
`resolveHttpStatus` para que la app los traduzca.

| Código | HTTP | Cuándo | Mensaje sugerido |
| --- | :--: | --- | --- |
| `FAMILY_ACCESS.DELETION_NAME_MISMATCH` | 409 | El nombre escrito no es el actual de la familia que se quiere eliminar | "El nombre no coincide." |
| `FAMILY_ACCESS.MEMBER_NOT_FOUND` | 404 | El miembro no existe en la familia | "Este miembro ya no pertenece a la familia." |
| `FINANCIAL_TRACKING.CATEGORY_NOT_FOUND` | 404 | Categoría inexistente | "La categoría ya no existe." |
| `FINANCIAL_TRACKING.CATEGORY_NOT_ACTIVE` | 400 | Categoría deprecada usada en un registro nuevo | "Esta categoría está archivada." |
| `FINANCIAL_TRACKING.PAYMENT_METHOD_NOT_FOUND` | 404 | Medio de pago inexistente | "El medio de pago ya no existe." |
| `FINANCIAL_TRACKING.PAYMENT_METHOD_NOT_ACTIVE` | 400 | Medio de pago deprecado | "Este medio de pago está archivado." |
| `FINANCIAL_TRACKING.FINANCIAL_ITEM_NOT_FOUND` | 404 | Movimiento inexistente | "El movimiento ya no existe." |
| `FINANCIAL_TRACKING.ITEM_BELONGS_TO_TRANSFER` | 409 | Cambiar o eliminar por separado una parte de una transferencia aún unida | "Este movimiento es parte de una transferencia." |
| `FINANCIAL_TRACKING.TRANSFER_NOT_FOUND` | 404 | Transferencia inexistente o de otras familias | "La transferencia ya no existe." |
| `FINANCIAL_TRACKING.TRANSFER_NOT_MANAGEABLE` | 403 | No pertenece a las dos familias, o las partes ya están separadas | "Solo quien está en las dos familias puede cambiarla." |
| `FINANCIAL_TRACKING.COUNTERPART_FAMILY_NOT_ACCESSIBLE` | 403 | Transferir a una familia a la que no pertenece | "Ya no perteneces a la otra familia." |
| `FINANCIAL_TRACKING.TRANSFER_ALREADY_EXISTS` | 409 | El `id` ya se usó con otro contenido o por otra persona | "Esta transferencia ya se registró." |
| `FINANCIAL_TRACKING.TRANSFER_CATEGORY_TYPE_MISMATCH` | 400 | Categoría del tipo contrario al de esa parte (`details.side`) | "Elige una categoría del tipo correcto." |
| `FINANCIAL_TRACKING.TRANSFER_BETWEEN_SAME_FAMILY` / `INVALID_TRANSFER_ID` | 400 | Origen y destino iguales, o `id` que no es UUID | "Revisa la transferencia." |
| `FINANCIAL_TRACKING.DUPLICATE_TAG_NAME` | 409 | Tag repetido en la categoría | "Ya existe un tag con ese nombre." |
| `FINANCIAL_TRACKING.TAG_HAS_ASSOCIATED_ITEMS` | 409 | Borrar tag con movimientos | "Tiene movimientos asociados. Puedes archivarlo." |
| `SHARED.INVALID_EMAIL` | 400 | Email con formato inválido | "Revisa el correo electrónico." |
| `SHARED.UNSUPPORTED_CURRENCY` | 400 | Moneda no soportada | "Moneda no disponible." |
| `INTERNAL.UNEXPECTED_ERROR` | 500 | Error no controlado | "Algo salió mal. Inténtalo de nuevo." |
| `SHARED.CURRENCY_MISMATCH` | 409 | Item, presupuesto o sugerencia en una moneda distinta a la de la familia | "La moneda no coincide con la de la familia." |
| `FAMILY.CURRENCY_LOCKED` | 409 | Cambiar la moneda con items o presupuestos del mes en curso o futuros (`details.reasons`) | "No puedes cambiar la moneda mientras haya movimientos o presupuestos vigentes." |
| `SHARED.INVALID_AMOUNT` | 400 | Monto no entero o fuera de rango seguro | "Revisa el monto." |
| `SHARED.INVALID_PERIOD` | 400 | Período mal formado | "Período no válido." |
| `REPORTING.INVALID_PERIOD_RANGE` | 400 | Rango de meses inválido o mayor a 24 | "Elige un rango de hasta 24 meses." |
| `FAMILY.INVITATION_NOT_FOR_USER` | 403 | Aceptar o rechazar una invitación de otro email | "Esta invitación no es para tu cuenta." |
| `AI_ASSISTANCE.UNPARSEABLE_TEXT` | 400 | Texto sin monto interpretable | "No pude entender el texto. Incluye un monto." |
| `AI_ASSISTANCE.CATEGORY_REQUIRED` | 400 | Confirmar sin categoría | "Elige una categoría." |
| `AI_ASSISTANCE.TRANSFER_FROM_RECEIPT` | 400 | Confirmar un recibo como transferencia | "Un recibo no se puede registrar como transferencia." |
| `AI_ASSISTANCE.SUGGESTION_EXPIRED` | 400 | Sugerencia vencida (24 h) | "La sugerencia expiró. Genera otra." |
| `AI_ASSISTANCE.UNSUPPORTED_IMAGE_TYPE` | 400 | Imagen en formato no admitido | "Usa una imagen JPEG, PNG o WebP." |
| `AI_ASSISTANCE.USAGE_LIMIT_EXCEEDED` | 429 | Cupo diario de IA agotado (`details.limit/used/resetsAt`) | "Llegaste al límite diario de IA." |
| `AI_ASSISTANCE.PROVIDER_UNAVAILABLE` | 503 | El proveedor de IA no está disponible (reintentable) | "El asistente no está disponible. Inténtalo más tarde." |
| `AI_ASSISTANCE.INVALID_CONFIDENCE_SCORE` / `INVALID_MERCHANT_NAME` / `INVALID_RECEIPT_IMAGE_REF` | 400 | Valor inválido en una sugerencia generada | "No se pudo procesar la sugerencia." |
| `FAMILY_ACCESS.FAMILY_NOT_FOUND` | 404 | La familia no existe | "Esta familia ya no existe." |
| `FAMILY_ACCESS.NOTIFICATION_NOT_FOUND` | 404 | Notificación inexistente o de otra persona | "Esta notificación ya no está disponible." |
| `FAMILY_ACCESS.INVALID_NOTIFICATION_ID` | 400 | Identificador de notificación que no es UUID | "Notificación no válida." |
| `FAMILY_ACCESS.INVITATION_NOT_ACCEPTED` | 400 | La operación requiere una invitación aceptada | "La invitación aún no fue aceptada." |
| `FINANCIAL_TRACKING.TAG_NOT_FOUND` | 404 | Tag inexistente | "El tag ya no existe." |
| `FINANCIAL_TRACKING.TAG_NOT_ACTIVE` | 400 | Tag deprecado usado en un registro nuevo | "Este tag está archivado." |
| `FINANCIAL_TRACKING.UNSUPPORTED_CURRENCY` | 400 | Moneda no soportada en Financial Tracking | "Moneda no disponible." |
| `FINANCIAL_TRACKING.INVALID_TITLE` / `INVALID_NOTE` / `INVALID_CATEGORY_NAME` / `INVALID_CATEGORY_ICON` / `INVALID_CATEGORY_COLOR` / `INVALID_TAG_NAME` / `INVALID_TAG_ORDER` / `INVALID_CATEGORY_ORDER` / `INVALID_PAYMENT_METHOD_NAME` | 400 | Valor de entrada inválido según reglas de dominio | Mostrar el mensaje devuelto en `message` |
| `BUDGETING.BUDGET_NOT_FOUND` | 404 | El presupuesto no existe o es de otra familia | "Ese presupuesto ya no existe." |
| `BUDGETING.INVALID_BUDGET_AMOUNT` | 400 | Monto no positivo (la validación HTTP lo ataja antes) | "Revisa el monto." |
| `REPORTING.INVALID_ITEM_COUNT` | 400 | Conteo de movimientos inválido en el read model | Reintentar; reportar si persiste |
| `REPORTING.TAG_WITHOUT_CATEGORY` | 400 | Drill-down por tag sin categoría | Enviar `categoryId` junto con `tagId` |
| `IDENTITY.USER_NOT_FOUND` | 404 | El usuario no existe | Cerrar sesión y volver al login |
| Errores 401/403 de middleware | 401/403 | `AUTH.MISSING_TOKEN`, `AUTH.INVALID_TOKEN`, `FAMILY.NOT_A_MEMBER`, `FAMILY.INSUFFICIENT_ROLE` | Según el código |

Los códigos de error deben mantenerse alineados con `resolveHttpStatus` y los esquemas de
`openapi.yaml`.

> **Prefijos reales**: el cuerpo de error expone `error.code` tal como lo define cada error de
> dominio. Los contextos usan los prefijos `FAMILY_ACCESS.*`, `FINANCIAL_TRACKING.*` y
> `AI_ASSISTANCE.*` (todo el contexto de IA, incluidos `CATEGORY_REQUIRED`, `SUGGESTION_EXPIRED`,
> `USAGE_LIMIT_EXCEEDED` y `UNSUPPORTED_IMAGE_TYPE`, que antes usaban `AI.*`); los códigos
> transversales conservan `FAMILY.*` (`NOT_A_MEMBER`, `INSUFFICIENT_ROLE`, `CURRENCY_LOCKED`,
> `INVITATION_NOT_FOR_USER`), `AUTH.*` y `SHARED.*`.

---

## 10. Cómo mantener este documento

1. Cuando una brecha se implemente, **mueve su fila a la sección 3**, pega una respuesta real y quítala de la sección 6.
2. Si el backend cambia un contrato, actualiza este archivo **en el mismo cambio**.
3. Cada `SPEC.md` de la app enlaza la sección que usa y lista como `PENDIENTE` cualquier brecha abierta que la afecte.
4. La colección Postman es la fuente ejecutable; este documento es su resumen legible. Si discrepan, gana el código.
