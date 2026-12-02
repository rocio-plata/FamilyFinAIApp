# SPEC: Notificaciones en la app

**Estado:** Aprobada (implementada; ver `TASKS.md`) <!-- Borrador | En revisión | Aprobada -->

<!-- PARA LA PERSONA
Copia esta plantilla como SPEC.md en una carpeta de la funcionalidad.
Pide al agente que la complete contigo usando MOBILE_GUIDELINES.md.
SPEC.md define qué debe cumplirse; PLAN.md desarrolla cómo implementarlo;
TASKS.md organiza los pasos de ejecución.
-->

<!-- PARA EL AGENTE
- Lee las instrucciones del proyecto y MOBILE_GUIDELINES.md. Inspecciona el
  repositorio para comprobar el comportamiento actual. Si falta la guía, pide su ubicación.
- Completa esta spec con la persona: investiga lo comprobable y consulta las
  decisiones pendientes. Haz pocas preguntas por vez y actualiza las respuestas.
- No inventes requisitos ni exclusiones. Distingue propuestas de decisiones
  confirmadas y marca como PENDIENTE lo que aún no esté resuelto.
- Aplica las consideraciones mobile relevantes sin ampliar el alcance automáticamente.
- No incluyas diseño de clases, tablas, componentes, archivos o algoritmos:
  esos detalles pertenecen a PLAN.md. Sí registra restricciones explícitas del pedido.
- Mantén el documento breve y proporcional a la funcionalidad. Conserva los comentarios.
- Un documento completo no está aprobado automáticamente. Solicita aprobación
  antes de marcarlo como Aprobada. No implementes durante esta etapa.
-->

## Qué construimos y para quién

<!-- Qué necesidad resolvemos, quién tiene esa necesidad y qué podrá hacer.
Describe el objetivo en lenguaje de producto. -->

Quien usa la app y comparte familias con otras personas necesita enterarse de lo
que pasa con sus invitaciones sin tener que ir a buscarlo. Esta funcionalidad
convierte la campana de la cabecera en un centro de notificaciones dentro de la
app: la persona ve en una lista las invitaciones que recibe (y puede
responderlas) y, si es quien invitó, cómo respondieron las personas invitadas.
Distingue lo leído de lo no leído.

## Situación actual

<!-- Comportamiento actual relevante, limitación que queremos resolver y
comportamientos existentes que deben conservarse. No describas la arquitectura. -->

La campana muestra el número de invitaciones pendientes recibidas y, al tocarla,
abre «Invitaciones» (002 RF-04; 009 RF-18 a RF-21), donde se aceptan o rechazan.
Esa pantalla no guarda nada en el dispositivo. Quien invita solo ve el estado de
sus invitaciones dentro de «Mi familia» (009 RF-15) y no recibe ningún aviso
cuando la persona invitada responde. El backend no tiene ninguna noción de
notificaciones, ni de leído o no leído (se verificó en `docs/backend/api-contract.md`
y `openapi.yaml`).

Debe conservarse: aceptar y rechazar invitaciones con el comportamiento de la
009 (confirmación al rechazar, aviso «Cambiar a esta familia», errores por
invitación vencida o ya respondida).

## Dentro del alcance

<!-- Requisitos concretos, con identificadores estables para vincularlos a
criterios, decisiones del plan y tareas. -->

- **RF-01:** Tocar la campana abre «Notificaciones» a pantalla completa desde
  cualquier pestaña, también sin familias y sin notificaciones. Sustituye a la
  apertura directa de «Invitaciones» (modifica 002 RF-04 y 009 RF-18).
- **RF-02:** La lista muestra las notificaciones de la más reciente a la más
  antigua. Cada una indica su tipo, un texto, cuándo ocurrió y si está leída o no;
  el estado no se comunica solo con color.
- **RF-03:** *Invitación recibida.* Muestra la familia, quién invita, el rol
  ofrecido y cuándo vence, con «Aceptar» y «Rechazar» y el comportamiento de
  009 RF-19 a RF-21. Una vez respondida, revocada o vencida deja de ofrecer las
  acciones y lo indica.
- **RF-04:** *Respuesta a una invitación enviada.* Quien creó la invitación
  recibe una notificación informativa cuando la persona invitada la acepta o la
  rechaza, con el nombre de la familia y quién respondió. No ofrece acciones.
- **RF-05:** Una notificación informativa pasa a leída al tocarla (solo se marca,
  no navega a ninguna parte) o con «Marcar todas como leídas». Una invitación recibida pendiente no se considera resuelta
  hasta que se responde, venza o sea revocada.
- **RF-06:** La campana muestra el número de notificaciones no leídas cuando es
  distinto de 0 (sin límite superior) y nada con 0. Reemplaza al contador de
  invitaciones pendientes de 002 RF-04.
- **RF-07:** La lista se actualiza al abrir «Notificaciones», al volver la app a
  primer plano y al recuperar la conexión. La persona puede refrescarla a mano.
- **RF-08:** Las notificaciones y su estado de lectura pertenecen a la cuenta, no
  al dispositivo: lo leído en uno se ve leído en otro. Al terminar la sesión no
  queda nada en el dispositivo.

## Fuera de alcance

<!-- Exclusiones acordadas, no deducidas por el agente. Si no hay exclusiones
adicionales, indícalo tras revisarlo con la persona. -->

Acordadas el 2026-12-01:

- Notificaciones push (FCM), avisos del sistema operativo y el permiso
  `POST_NOTIFICATIONS`: solo hay lista dentro de la app.
- Otros eventos: cambios en la familia (rol, expulsión), movimientos de otros
  miembros, recordatorios y alertas de presupuesto.

Confirmadas el 2026-12-01: borrar o descartar notificaciones y abrir «Mi
familia» al tocar una respuesta. Preferencias para silenciar tipos: no se ha
pedido y no se incluye.

## Flujo de usuario

<!-- Cómo se inicia, qué hace el usuario y qué resultado obtiene.
Incluye pantallas afectadas, navegación y alternativas relevantes. -->

1. Quien invita crea una invitación (009). Cuando la persona invitada responde,
   la campana de quien invitó muestra un contador.
2. La persona toca la campana desde cualquier pestaña y ve «Notificaciones».
3. Abre una respuesta informativa: pasa a leída y el contador baja.
4. Ante una invitación recibida, la acepta o la rechaza con confirmación; la
   notificación pasa a «respondida», el contador baja y, al aceptar, un aviso
   ofrece «Cambiar a esta familia» (009 RF-19).
5. Atrás vuelve a la pestaña de origen. «Invitaciones» como pantalla propia
   deja de existir: su contenido vive en «Notificaciones».

## Datos y reglas de negocio

<!-- Información que necesita el usuario, campos obligatorios, validaciones,
límites y reglas como duplicados u orden de presentación. Describe significado
y comportamiento, sin diseñar tablas, DTO, DAO ni almacenamiento. -->

- Tipos de esta versión: invitación recibida, invitación aceptada, invitación
  rechazada. La lista debe poder incorporar otros tipos después sin cambiar la
  pantalla (se resuelve en el PLAN).
- Cada notificación tiene un instante de creación y un estado leída/no leída.
- Orden: por instante de creación descendente; las no leídas no se separan.
- Una respuesta a una invitación solo se notifica a quien la creó, no a los demás
  Propietarios.
- Los correos de otras personas no se muestran: se usa el nombre visible
  (privacidad, como en 009).
- Una invitación recibida deja de contar como no leída cuando se responde, vence
  o es revocada; ver una invitación pendiente no la marca como leída.

## Comportamiento mobile y casos alternativos

<!-- Adapta la tabla usando MOBILE_GUIDELINES.md. Añade escenarios relevantes.
Marca No aplica con su motivo cuando corresponda. No presupongas soporte offline
ni conservación de todo el estado. Expresa resultados, no mecanismos técnicos. -->

| Situación | Comportamiento esperado |
| --- | --- |
| Carga o acción en curso | Indicador de carga la primera vez; al refrescar se conserva la lista. Aceptar o rechazar permiten una sola operación a la vez y desactivan los botones mientras dura. |
| Sin datos | Mensaje de vacío «No tienes notificaciones» y sin contador. |
| Entrada inválida | No aplica: no hay campos de texto. |
| Error o espera excesiva | Error con «Reintentar»; si ya había lista, se conserva y se avisa del fallo. Un error al marcar como leída no pierde la lectura visible: se reintenta y se informa si persiste. |
| Sin conexión o conexión interrumpida | Las notificaciones no se guardan en el dispositivo: sin conexión se ve un error con «Reintentar» y la campana conserva el último contador conocido de la sesión. Aceptar y rechazar requieren conexión y lo informan, como en 009. Al recuperar la conexión se actualiza. |
| Cancelar o volver atrás | Atrás sale a la pestaña de origen. Cancelar la confirmación de rechazo no cambia nada. |
| Pasar a segundo plano y regresar | Al volver se refresca (RF-07). Una operación en curso no se pierde ni se duplica. |
| Recrear la pantalla | Se conserva la posición de desplazamiento y cualquier confirmación abierta. |
| Reabrir después de terminarse el proceso | Se vuelve a la pestaña de Inicio (las rutas son solo en memoria); el contador se recupera al refrescar. |
| Cambio de usuario o fin de sesión | No quedan notificaciones del usuario anterior en el dispositivo ni en pantalla. |
| Accesibilidad | Lector de pantalla: cada fila anuncia tipo, texto, fecha y si está leída; el contador de la campana anuncia «n sin leer». Áreas táctiles de 48 dp y fuente grande sin cortar texto. |

**Puntos de la guía no aplicables y motivo:** permisos del dispositivo (no hay
avisos del sistema), trabajo en segundo plano (no hay envío ni sincronización
fuera de la app abierta) y entrada de formularios (no hay campos).

## Restricciones del pedido

<!-- Condiciones ya impuestas: compatibilidad, límites de alcance, requisitos
de accesibilidad o rendimiento medibles, o una tecnología expresamente exigida.
Ejemplo: Usar Room puede ser una restricción; el diseño de entidades va en PLAN.md.
No conviertas una preferencia del agente en una restricción. -->

- El backend no tiene hoy nada de notificaciones. Esta spec define lo que la app
  necesita; lo que falte se registra como brecha de backend en
  `BACKEND_GAPS.md` de esta carpeta, igual que en las demás funcionalidades.
- No se añaden dependencias de mensajería ni de push.
- Las notificaciones no se guardan en el dispositivo (llevan nombres de otras
  personas), igual que las invitaciones de la 009.

## Criterios de aceptación

<!-- Resultados observables que permitan decidir si se cumple cada requisito.
Incluye los casos alternativos acordados. No uses Funciona correctamente.
Repite el formato según sea necesario. -->

- **CA-01 · RF-01:** Dada cualquier pestaña, con o sin familias, cuando toca la campana, entonces ve «Notificaciones» a pantalla completa, o el mensaje de vacío; atrás vuelve a la pestaña de origen.
- **CA-02 · RF-02:** Dadas varias notificaciones, entonces aparecen de la más reciente a la más antigua y cada una muestra tipo, texto, fecha y su estado leída/no leída también con texto o icono, no solo con color.
- **CA-03 · RF-03:** Dada una invitación recibida, entonces muestra familia, quién invita, rol y vencimiento con «Aceptar» y «Rechazar»; al aceptar o rechazar se comporta como 009 (CA-23 y CA-24).
- **CA-04 · RF-03:** Dada una invitación revocada, vencida o respondida en otro dispositivo, cuando intenta responder, entonces se informa del motivo, se actualiza la lista y deja de ofrecer acciones.
- **CA-05 · RF-04:** Dada una invitación que envió, cuando la persona invitada la acepta o la rechaza, entonces al refrescar aparece una notificación «<nombre> aceptó/rechazó tu invitación a <familia>» sin acciones.
- **CA-06 · RF-05:** Dada una notificación informativa no leída, cuando la toca, entonces pasa a leída, no navega a ninguna parte y el contador baja en 1; con «Marcar todas como leídas», todas pasan a leídas.
- **CA-07 · RF-06:** Dadas n no leídas con n > 0, entonces la campana muestra n y su etiqueta accesible lo anuncia; con 0 no muestra contador.
- **CA-08 · RF-07:** Dada la app en segundo plano mientras llega una notificación, cuando vuelve a primer plano, entonces la lista y el contador se actualizan; lo mismo al recuperar la conexión.
- **CA-09 · RF-08:** Dada una notificación leída en un dispositivo, cuando se abre la cuenta en otro, entonces aparece leída; tras cerrar sesión, no queda ninguna en el dispositivo y otro usuario no ve las anteriores.
- **CA-10 · RF-01:** Dada la pantalla anterior «Invitaciones», entonces ya no se puede abrir por separado y la campana lleva solo a «Notificaciones».
- **CA-11 · Sin conexión:** Dado el dispositivo sin conexión, cuando abre «Notificaciones», entonces ve un error con «Reintentar» (sin lista guardada) y, al intentar aceptar o rechazar, se informa de que requiere conexión sin llamar al backend.
- **CA-12 · Accesibilidad:** Dado TalkBack activo y fuente al máximo, entonces cada fila se anuncia completa, los botones tienen etiqueta y el texto no se corta.

## Cómo se comprueba el comportamiento

<!-- Una fila por criterio: escenario y resultado que debemos comprobar.
La selección de tests, herramientas, comandos y evidencias se desarrolla en PLAN.md.
No marques los criterios como superados durante la especificación. -->

| Criterio | Condiciones y pasos | Resultado esperado |
| --- | --- | --- |
| CA-01 | Tocar la campana desde cada pestaña, con y sin familias y sin notificaciones | Se abre «Notificaciones» o el vacío; atrás vuelve a la pestaña |
| CA-02 | Cuenta con notificaciones leídas y no leídas de distintas fechas | Orden descendente y estado visible sin depender del color |
| CA-03 | Cuenta con una invitación recibida; aceptar y, con otra, rechazar | Igual que CA-23 y CA-24 de la 009 |
| CA-04 | Revocar la invitación desde otra cuenta y responder | Aviso del motivo, lista actualizada, sin acciones |
| CA-05 | Cuenta A invita a B; B acepta y, otra vez, rechaza | A ve la notificación correspondiente sin acciones |
| CA-06 | Tocar una informativa; usar «Marcar todas como leídas» | Pasa a leída; contador baja; todas quedan leídas |
| CA-07 | 0, 1 y 100 no leídas | Sin contador, «1» y «100»; etiqueta accesible correcta |
| CA-08 | Generar una notificación con la app en segundo plano; cortar y devolver la red | Se actualizan lista y contador |
| CA-09 | Leer en un dispositivo y abrir la cuenta en otro; cerrar sesión y entrar con otra cuenta | Lectura sincronizada; nada queda del usuario anterior |
| CA-10 | Buscar cualquier ruta a la antigua «Invitaciones» | No existe; la campana lleva a «Notificaciones» |
| CA-11 | Abrir sin conexión; intentar aceptar | Error con «Reintentar»; aviso de conexión requerida sin llamar al backend |
| CA-12 | TalkBack y fuente máxima en «Notificaciones» | Filas anunciadas completas; sin texto cortado |

## Decisiones pendientes

<!-- Al resolverlas, actualiza las secciones afectadas. Escribe Ninguna cuando
no queden pendientes funcionales ni restricciones por decidir. -->

- **Contrato del backend:** resuelto el 2026-12-01: las brechas BG-01 a BG-07 de
  `BACKEND_GAPS.md` están resueltas en la rama `feat/notifications` del backend
  (entonces sin commit ni merge; ya en `main` del backend, `6ea0531`, y probada en ejecución el 2026-12-01) y el PLAN usa sus rutas.
- **Retención y paginación:** resuelto: 90 días, página de 20 (máximo 50). La app
  pagina porque puede haber más.

Resueltas el 2026-12-01: qué cuenta como no leído en una invitación recibida (RF-05),
quién recibe la respuesta (solo quien invitó), comportamiento sin conexión (sin
copia local), acción al tocar una respuesta (solo marcarla leída) y borrar o
descartar (fuera de alcance).

<!-- ANTES DE SOLICITAR APROBACIÓN
Comprueba que el alcance está acordado, los flujos son coherentes, los puntos
mobile relevantes están cubiertos y cada requisito tiene criterios comprobables.
Resuelve las dudas y los marcadores pendientes. Mantén el diseño técnico en PLAN.md.
-->
