# SPEC: Perfil (nombre visible, contraseña y cierre de sesión)

**Estado:** Aprobada <!-- Borrador | En revisión | Aprobada -->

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

Cualquier usuario con sesión iniciada necesita un lugar donde ver su cuenta y gestionarla. Hoy no
puede cerrar sesión desde la app: la capacidad existe desde la 003, pero no hay ningún botón que la
ejecute. Con esta funcionalidad, el usuario toca su avatar en la cabecera y abre «Perfil», donde ve
su nombre visible y su correo, puede cambiar el nombre, cambiar la contraseña y cerrar sesión con
confirmación.

Se adelanta en el roadmap (antes era el último paso) para poder cerrar sesión cuando haga falta.

## Situación actual

<!-- Comportamiento actual relevante, limitación que queremos resolver y
comportamientos existentes que deben conservarse. No describas la arquitectura. -->

- El avatar de la cabecera muestra la inicial del nombre visible (o un icono genérico sin nombre) y
  tocarlo no hace nada (RF-05 y RF-06 de la 002). El nombre se guarda en el teléfono con los datos de
  la cabecera y se ve sin conexión.
- El cierre de sesión ya está definido e implementado sin botón (RF-08 y RF-09 de la 003): avisa al
  backend, que cierra las sesiones del usuario **en todos sus dispositivos**; sin conexión no se
  cierra y se muestra «Necesitas conexión para cerrar sesión.»; si el backend ya no acepta la sesión,
  se cierra igualmente en el teléfono; al cerrar se borran la sesión y todos los datos guardados y se
  muestra el inicio de sesión con los campos vacíos. Esta spec solo añade el botón y la confirmación
  que la 003 dejó pendientes y conserva todo ese comportamiento.
- No hay forma de cambiar el nombre visible ni la contraseña después del registro.
- El backend ofrece leer el perfil (`userId`, `email`, `displayName`, `createdAt`), cambiar el nombre
  visible (1 a 60 caracteres) y cambiar la contraseña verificando la actual (nueva de al menos 8
  caracteres) (`docs/backend/api-contract.md` §3.2). Cambiar la contraseña no cierra ninguna sesión,
  tampoco las de otros dispositivos (BG-01 de `BACKEND_GAPS.md`).
- El medio de pago predeterminado del usuario por familia, previsto para «Perfil y ajustes» en el
  roadmap, sigue sin poder leerse desde el backend (BG-01 de la 006, comprobado de nuevo el
  2026-12-01, BG-02 de `BACKEND_GAPS.md`): queda fuera de esta spec. *(El backend permitió leerlo
  después (015) y desde el 2026-12-08 se ve y cambia en «Mi familia»: ampliación de la 009, RF-26 a RF-29.)*

## Dentro del alcance

<!-- Requisitos concretos, con identificadores estables para vincularlos a
criterios, decisiones del plan y tareas. -->

- **RF-01:** Tocar el avatar de la cabecera abre la pantalla «Perfil» desde cualquier pestaña,
  también cuando el usuario no tiene familias. Se abre como las otras gestiones (ocupa la pantalla,
  sin cabecera ni barra inferior) y atrás vuelve a la pestaña desde la que se abrió. Esto sustituye
  RF-06 de la 002 (el avatar ya no está inactivo).
- **RF-02:** «Perfil» muestra el avatar con la inicial, el nombre visible y el correo del usuario, y
  las acciones «Editar nombre», «Cambiar contraseña» y «Cerrar sesión». El correo no se puede editar.
- **RF-03:** Al abrir «Perfil» se consultan los datos al backend. Mientras llegan, el nombre que ya
  conoce la app se muestra de inmediato. Si la consulta falla, se muestra un aviso con «Reintentar» y
  el nombre conocido; las acciones que no dependen del correo siguen disponibles.
- **RF-04:** «Editar nombre» abre un formulario con el nombre actual. Al guardar con éxito se cierra,
  el nuevo nombre aparece en «Perfil» y la inicial del avatar de la cabecera se actualiza sin esperar
  a otra consulta, también en los datos guardados para usarse sin conexión. Guardar sin cambios
  (tras recortar espacios) cierra el formulario sin llamar al backend.
- **RF-05:** «Cambiar contraseña» abre un formulario con «Contraseña actual», «Nueva contraseña» y
  «Repetir nueva contraseña», cada uno oculto y con el control mostrar/ocultar de la 003. Al guardar
  con éxito se cierra el formulario, se confirma con «Contraseña actualizada.» y la sesión sigue
  iniciada en este teléfono. Las sesiones de otros dispositivos también siguen abiertas (lo decide el
  backend, BG-01); quien quiera cerrarlas usa «Cerrar sesión» (RF-07).
- **RF-06:** Si la contraseña actual no es correcta, se indica «La contraseña actual no es correcta.»
  junto a ese campo, se conserva lo escrito y la sesión no se ve afectada (no se cierra ni se renueva
  por ese motivo).
- **RF-07:** «Cerrar sesión» pide confirmación con el aviso «Se cerrará tu sesión en todos tus
  dispositivos.» Al confirmar se ejecuta el cierre de sesión de la 003 (RF-08 y RF-09 de la 003): sin
  conexión se muestra «Necesitas conexión para cerrar sesión.» y se sigue en «Perfil»; ante otro
  error se muestra un mensaje genérico y se puede reintentar; con éxito se muestra el inicio de sesión
  con los campos vacíos.
- **RF-08:** Editar el nombre y cambiar la contraseña requieren conexión: sin ella no se llama al
  backend, se muestra «Sin conexión. Revisa tu red e inténtalo de nuevo.» y se conserva lo escrito.
  No hay cola para enviar después.
- **RF-09:** Solo hay una operación de cambio a la vez (guardar nombre, guardar contraseña o cerrar
  sesión). Mientras está en curso se muestra progreso, sus controles quedan deshabilitados y las
  pulsaciones repetidas no la duplican.

## Fuera de alcance

<!-- Exclusiones acordadas, no deducidas por el agente. Si no hay exclusiones
adicionales, indícalo tras revisarlo con la persona. -->

- Medio de pago predeterminado por familia: el backend no permite leerlo (BG-01 de la 006). Sigue
  pendiente en el roadmap.
- Cerrar sesión solo en este dispositivo: el backend no lo permite (ya excluido en la 003).
- Cambiar el correo, recuperar la contraseña y eliminar la cuenta: el backend no lo ofrece.
- Foto de perfil, idioma, interruptor «Mostrar sección Presupuestos», acceso a la gestión de medios
  de pago desde «Perfil», información de moneda y etiqueta de versión de la app: aparecen en la
  referencia de Stitch (`docs/ui/prompts-stitch.md`, Prompt 12), pero quedan fuera (decidido con la
  usuaria, 2026-12-01).

## Flujo de usuario

<!-- Cómo se inicia, qué hace el usuario y qué resultado obtiene.
Incluye pantallas afectadas, navegación y alternativas relevantes. -->

1. Desde cualquier pestaña, el usuario toca su avatar y se abre «Perfil» con su nombre y correo.
2. Editar nombre: toca «Editar nombre», cambia el texto y guarda. Vuelve a «Perfil» con el nombre
   nuevo y la cabecera muestra la nueva inicial.
3. Cambiar contraseña: toca «Cambiar contraseña», escribe la actual, la nueva y su repetición, y
   guarda. Ve «Contraseña actualizada.» y sigue en «Perfil».
4. Cerrar sesión: toca «Cerrar sesión», lee el aviso de que se cerrará en todos sus dispositivos y
   confirma. Llega al inicio de sesión vacío.
5. Alternativas: atrás desde «Perfil» vuelve a la pestaña de origen; atrás o «Cancelar» en un
   formulario con cambios pide confirmación para descartarlos; cancelar la confirmación de cierre no
   cambia nada.

## Datos y reglas de negocio

<!-- Información que necesita el usuario, campos obligatorios, validaciones,
límites y reglas como duplicados u orden de presentación. Describe significado
y comportamiento, sin diseñar tablas, DTO, DAO ni almacenamiento. -->

- **Nombre visible:** obligatorio, de 1 a 60 caracteres tras quitar espacios al inicio y al final
  (misma regla que el registro de la 003). No se puede escribir más allá del límite.
- **Contraseña actual:** obligatoria; solo se exige que no esté vacía.
- **Nueva contraseña:** obligatoria, mínimo 8 caracteres (misma regla que el registro). Se envía tal
  cual, sin recortar espacios.
- **Repetir nueva contraseña:** debe coincidir con la nueva.
- Validación como en la 003: cada campo muestra su error al perder el foco y todos al guardar; el
  error desaparece al corregirlo; con errores no se envía nada.
- Las contraseñas nunca se guardan en el teléfono ni aparecen en logs ni mensajes.
- **Correo:** solo se muestra con lo que llega del backend y no se guarda en el teléfono (igual que
  los correos de los miembros en la 009). Sin conexión, «Perfil» muestra el nombre guardado y, en
  lugar del correo, que no está disponible sin conexión.
- El nombre visible es el mismo que ven los demás miembros de sus familias; cambiarlo no cambia el
  nombre de ninguna familia.
- **Backend:** `GET /me/profile`, `PATCH /me/display-name`, `PATCH /me/password` y `POST /auth/logout`
  (`docs/backend/api-contract.md` §3.2). Errores: `IDENTITY.INVALID_DISPLAY_NAME`,
  `IDENTITY.INVALID_CREDENTIALS` (contraseña actual incorrecta) e `IDENTITY.WEAK_PASSWORD`.
  Comprobado en el código del backend (2026-12-01): la contraseña actual incorrecta responde `401`
  con `IDENTITY.INVALID_CREDENTIALS`, el mismo estado que una sesión caducada, y se comprueba antes
  que la longitud de la nueva; el nombre se guarda recortado y se rechaza vacío o con más de 60
  caracteres (`400`); la nueva contraseña puede ser igual a la actual. Ver `BACKEND_GAPS.md`.

## Comportamiento mobile y casos alternativos

<!-- Adapta la tabla usando MOBILE_GUIDELINES.md. Añade escenarios relevantes.
Marca No aplica con su motivo cuando corresponda. No presupongas soporte offline
ni conservación de todo el estado. Expresa resultados, no mecanismos técnicos. -->

| Situación | Comportamiento esperado |
| --- | --- |
| Carga o acción en curso | Primera carga: nombre conocido visible e indicador en el lugar del correo. Guardar o cerrar sesión: RF-09. |
| Sin datos | No aplica como estado vacío: siempre hay sesión y usuario. Sin nombre conocido, avatar genérico y el nombre aparece al llegar los datos. |
| Entrada inválida | Errores por campo según *Datos y reglas*; no se envía nada. Un rechazo del backend por nombre o contraseña inválidos se muestra junto al campo correspondiente. |
| Error o espera excesiva | Carga: RF-03. Guardar: mensaje genérico, se conserva lo escrito y se puede reintentar. Cerrar sesión: RF-07. Mismos límites de espera que el resto de la app. |
| Sin conexión o conexión interrumpida | RF-03, RF-07 y RF-08. Al recuperar la conexión con «Perfil» abierto, los datos se vuelven a consultar. |
| Cancelar o volver atrás | Formulario con cambios: pide confirmar el descarte; sin cambios se cierra directamente. Cancelar la confirmación de cierre de sesión no hace nada. |
| Pasar a segundo plano y regresar | Se conservan la pantalla, el formulario abierto y lo escrito; los datos de «Perfil» se vuelven a consultar. Una operación en curso no se repite. |
| Recrear la pantalla | Se conservan «Perfil», el formulario abierto con lo escrito (también las contraseñas, solo en memoria) y la confirmación abierta. |
| Reabrir después de terminarse el proceso | La app abre en Inicio; no se conservan «Perfil» ni lo escrito en los formularios. |
| Sesión terminada durante una acción | Se aplica la 003: se vuelve al acceso con su mensaje y se borran los datos guardados. |
| Nombre cambiado desde otro dispositivo | Se ve al abrir «Perfil», al volver a la app o al recuperar la conexión; no hay actualización en tiempo real. |
| Otros puntos aplicables de la guía | Accesibilidad: el avatar se anuncia como botón para abrir el perfil; campos y acciones con etiqueta; mostrar/ocultar anuncia su estado; áreas táctiles de al menos 48 dp; el aviso de cierre se lee completo. Nombres y correos largos se ajustan o truncan sin romper la pantalla, también con texto grande. El teclado no tapa el campo activo ni la acción de guardar. Textos traducibles. Privacidad: correo y contraseñas fuera de logs. |

**Puntos de la guía no aplicables y motivo:** permisos y capacidades del dispositivo, trabajo en
segundo plano y listas grandes: la funcionalidad no los usa.

## Restricciones del pedido

<!-- Condiciones ya impuestas: compatibilidad, límites de alcance, requisitos
de accesibilidad o rendimiento medibles, o una tecnología expresamente exigida.
Ejemplo: Usar Room puede ser una restricción; el diseño de entidades va en PLAN.md.
No conviertas una preferencia del agente en una restricción. -->

- Se entra a «Perfil» tocando el avatar de la cabecera (decidido con la usuaria, 2026-12-01).
- El cierre de sesión reutiliza el comportamiento de la 003 sin cambiarlo.
- Se especifica antes que Presupuestos, Reportes, IA y Asistente: pasa a ser el paso 11 del roadmap.

## Criterios de aceptación

<!-- Resultados observables que permitan decidir si se cumple cada requisito.
Incluye los casos alternativos acordados. No uses Funciona correctamente.
Repite el formato según sea necesario. -->

- **CA-01 · RF-01:** Dada cualquier pestaña, también sin familias, cuando el usuario toca su avatar, entonces se abre «Perfil» sin cabecera ni barra inferior, y atrás vuelve a esa pestaña.
- **CA-02 · RF-02, RF-03:** Dada una sesión con conexión, cuando se abre «Perfil», entonces se ven la inicial, el nombre visible, el correo y las tres acciones; el correo no es editable.
- **CA-03 · RF-03:** Dada una sesión sin conexión, cuando se abre «Perfil», entonces se ven el nombre guardado y el aviso de que el correo no está disponible con «Reintentar», y al recuperar la conexión aparece el correo.
- **CA-04 · RF-04:** Dado el formulario de nombre, cuando se guarda un nombre válido distinto, entonces «Perfil» y la inicial de la cabecera muestran el nuevo nombre, y al reabrir la app sin conexión se sigue viendo el nuevo.
- **CA-05 · RF-04:** Dado el formulario de nombre, cuando se guarda el mismo nombre (con o sin espacios alrededor), entonces el formulario se cierra sin llamar al backend.
- **CA-06 · RF-04:** Dado el formulario de nombre, cuando el nombre queda vacío o solo con espacios, entonces se muestra «Este campo es obligatorio.» y no se envía nada; no se pueden escribir más de 60 caracteres.
- **CA-07 · RF-05:** Dado el formulario de contraseña con la actual correcta y una nueva válida repetida igual, cuando se guarda, entonces se muestra «Contraseña actualizada.», se vuelve a «Perfil» y la sesión sigue iniciada; al cerrar sesión e iniciarla de nuevo, solo la contraseña nueva permite entrar.
- **CA-08 · RF-05:** Dado el formulario de contraseña, cuando la nueva tiene menos de 8 caracteres o la repetición no coincide, entonces se muestra el error junto al campo y no se envía nada.
- **CA-09 · RF-06:** Dado el formulario de contraseña con una actual incorrecta, cuando se guarda, entonces se muestra «La contraseña actual no es correcta.» junto a ese campo, se conserva lo escrito y la sesión sigue iniciada, también en otro dispositivo con la misma cuenta.
- **CA-10 · RF-07:** Dado «Perfil» con conexión, cuando se toca «Cerrar sesión» y se confirma, entonces se ve el inicio de sesión con los campos vacíos y, al reabrir la app, sigue en el inicio de sesión.
- **CA-11 · RF-07:** Dada la confirmación de cierre abierta, cuando se cancela, entonces se sigue en «Perfil» con la sesión iniciada.
- **CA-12 · RF-07:** Dado «Perfil» sin conexión, cuando se confirma el cierre de sesión, entonces se muestra «Necesitas conexión para cerrar sesión.», se sigue en «Perfil» y los datos guardados se conservan.
- **CA-13 · RF-08:** Dado un formulario de nombre o de contraseña sin conexión, cuando se guarda, entonces se muestra «Sin conexión. Revisa tu red e inténtalo de nuevo.», no se llama al backend y se conserva lo escrito.
- **CA-14 · RF-09:** Dada una operación de guardar o cerrar sesión en curso, cuando se pulsa repetidas veces la acción, entonces se envía una sola petición y los controles se ven deshabilitados con progreso.
- **CA-15 · Mobile:** Dado un formulario con cambios, cuando se pulsa atrás, entonces se pide confirmar el descarte; y dado un formulario abierto con texto, cuando se rota la pantalla, entonces se conservan el formulario y lo escrito.
- **CA-16 · Mobile:** Dado TalkBack y el tamaño de texto máximo, cuando se recorren la cabecera, «Perfil» y sus formularios, entonces el avatar se anuncia como botón de perfil, cada campo y acción tiene su etiqueta, el estado de mostrar/ocultar se anuncia y nada queda cortado ni tapado por el teclado.

## Cómo se comprueba el comportamiento

<!-- Una fila por criterio: escenario y resultado que debemos comprobar.
La selección de tests, herramientas, comandos y evidencias se desarrolla en PLAN.md.
No marques los criterios como superados durante la especificación. -->

| Criterio | Condiciones y pasos | Resultado esperado |
| --- | --- | --- |
| CA-01 | Tocar el avatar desde cada pestaña y desde la pantalla sin familias; pulsar atrás | «Perfil» a pantalla completa; vuelta a la pestaña de origen |
| CA-02 | Cuenta con nombre y correo; abrir «Perfil» con red | Inicial, nombre, correo no editable y tres acciones |
| CA-03 | Modo avión; abrir «Perfil»; volver a conectar | Nombre guardado y aviso del correo; correo visible al reconectar |
| CA-04 | Cambiar el nombre; mirar la cabecera; reabrir la app en modo avión | Nombre e inicial nuevos en ambos casos |
| CA-05 | Guardar el mismo nombre con espacios alrededor | Se cierra sin petición al backend |
| CA-06 | Dejar el nombre vacío o con espacios; intentar escribir 61 caracteres | Error de obligatorio; tope en 60 |
| CA-07 | Cambiar la contraseña; cerrar sesión; entrar con la antigua y con la nueva | Confirmación; solo la nueva permite entrar |
| CA-08 | Nueva de 7 caracteres; repetición distinta | Error junto al campo; sin petición |
| CA-09 | Contraseña actual incorrecta, con la misma cuenta abierta en otro dispositivo | Mensaje junto al campo; ambas sesiones siguen activas |
| CA-10 | Confirmar el cierre con red; reabrir la app | Inicio de sesión vacío las dos veces |
| CA-11 | Abrir la confirmación y cancelar | Sigue en «Perfil» con sesión |
| CA-12 | Modo avión; confirmar el cierre | Mensaje de conexión necesaria; sigue en «Perfil» |
| CA-13 | Modo avión; guardar cada formulario | Mensaje sin conexión; texto conservado; sin petición |
| CA-14 | Red lenta; pulsar guardar o confirmar varias veces | Una sola petición; controles deshabilitados con progreso |
| CA-15 | Escribir en un formulario; atrás; rotar con el formulario abierto | Confirmación de descarte; formulario y texto conservados |
| CA-16 | TalkBack y fuente máxima en cabecera, «Perfil» y formularios | Etiquetas y estados anunciados; nada cortado ni tapado |

## Decisiones pendientes

<!-- Al resolverlas, actualiza las secciones afectadas. Escribe Ninguna cuando
no queden pendientes funcionales ni restricciones por decidir. -->

Ninguna.

- Resuelto (2026-12-01): quedan fuera todas las opciones de la referencia de Stitch que no están en
  el alcance (foto, idioma, interruptor de Presupuestos, medios de pago, moneda y versión).
- Resuelto (2026-12-01): el correo no se guarda en el teléfono y sin conexión se indica que no está
  disponible (*Datos y reglas*, RF-03, CA-03).
- Resuelto (2026-12-01, código del backend): cambiar la contraseña no cierra ninguna sesión, ni la de
  este teléfono ni las de otros dispositivos. RF-05 se mantiene y la brecha queda en BG-01.
- Resuelto (2026-12-01): alcance «perfil completo» (ver, editar nombre, cambiar contraseña y cerrar
  sesión); se entra tocando el avatar, como una gestión a pantalla completa; el medio de pago
  predeterminado queda fuera por BG-01 de la 006.

<!-- ANTES DE SOLICITAR APROBACIÓN
Comprueba que el alcance está acordado, los flujos son coherentes, los puntos
mobile relevantes están cubiertos y cada requisito tiene criterios comprobables.
Resuelve las dudas y los marcadores pendientes. Mantén el diseño técnico en PLAN.md.
-->
