# SPEC: Registro por recibo con IA

**Estado:** Aprobada <!-- Borrador | En revisión | Aprobada -->
<!-- 2026-12-11: borrador. La persona decide: imagen desde la cámara y desde la galería del sistema (sin
permisos), acceso desde «Escribir con IA» y la foto visible en la revisión solo mientras esté en memoria.
El backend aún no lee recibos de verdad (BACKEND_GAPS.md, BG-01): la spec no se puede aprobar para
implementar contra IA real hasta resolverlo o decidir cómo seguir.
2026-12-11: la persona decide esperar al backend: la spec no se aprueba hasta que el backend lea recibos con
IA real (BG-01), como se hizo con la 015.
2026-12-11: la persona confirma las exclusiones de «Fuera de alcance».
2026-12-11: el backend resuelve BG-01 a BG-04 (`4ad8bd0`, mergeado a `main` con el PR 175, `732c869`): lee
recibos con un modelo con visión. Pasa a «En revisión».
2026-12-11: aprobada por la persona. -->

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

Después de pagar, la persona suele tener la boleta o el recibo en la mano. Esta
funcionalidad permite a cualquier miembro de la familia activa **sacar una foto del
recibo (o elegir una ya guardada)** desde «Escribir con IA» y recibir un gasto
**sugerido por IA** (monto, comercio, fecha y categoría) que revisa, corrige y
confirma con el mismo flujo de la 015. Sigue la regla de la app: **la IA propone y la
persona confirma**; un recibo nunca se convierte en movimiento sin «Confirmar».

## Situación actual

<!-- Comportamiento actual relevante, limitación que queremos resolver y
comportamientos existentes que deben conservarse. No describas la arquitectura. -->

«Escribir con IA» (015, con «Dictar» de la 016) solo acepta texto: campo de 1 a 500
caracteres, cuota diaria, «Sugerir», revisión con el formulario de la 007 (badge
«Sugerido por IA», texto original, avisos de confianza baja y de otra moneda) y
«Registrar a mano». La pestaña «IA» lista las sugerencias pendientes, pero hoy la app
**ignora las que vienen de un recibo** (solo lee las de texto). La app no usa la
cámara ni lee imágenes.

El backend (`familyFinAI-backend`, `main` en `732c869`, PR 175, leído el 2026-12-11) expone `POST /families/:familyId/suggestions/receipt`
(un archivo JPEG, PNG o WebP de hasta 10 MB) que lee el recibo con un modelo con visión
(Groq o Gemini, según `AI_RECEIPT_PROVIDER`) y crea una sugerencia de gasto con comercio,
monto en la moneda de la familia, fecha, categoría y etiqueta activas y una confianza
graduada. Comparte cuota, vencimiento (24 h), confirmación y descarte con las de texto,
y no guarda la imagen. Las brechas encontradas están resueltas en el backend
(`BACKEND_GAPS.md`, BG-01 a BG-05).

Debe conservarse: todo el flujo de texto de la 015 y el dictado de la 016, el alta
manual de la 007 y el «+» de Inicio y Movimientos.

## Dentro del alcance

<!-- Requisitos concretos, con identificadores estables para vincularlos a
criterios, decisiones del plan y tareas. -->

**Acceso e imagen**

- **RF-01:** «Escribir con IA» muestra una acción «Recibo» junto a «Dictar». Al
  tocarla se ofrecen «Tomar foto» (cámara del sistema) y «Elegir de la galería»
  (selector de fotos del sistema). La app no pide permisos de cámara ni de
  almacenamiento. Si el dispositivo no tiene una app de cámara, solo se ofrece la
  galería.
- **RF-02:** Elegida o tomada la foto, la pantalla la muestra en vista previa con
  «Sugerir desde el recibo» y «Cambiar foto»/«Quitar». Nada se envía ni se consume
  cuota hasta tocar «Sugerir desde el recibo». Lo escrito en el campo de texto se
  conserva y no se envía con el recibo.
- **RF-03:** Antes de enviarla, la app prepara una copia de la imagen: la reduce
  para que pese menos que el límite del backend y se envíe rápido sin perder
  legibilidad, respeta su orientación y quita los metadatos (ubicación, dispositivo).
  El nombre del archivo enviado es genérico, no el original. La foto original de la
  galería no se modifica.

**Sugerencia y revisión**

- **RF-04:** La cuota es la misma que la del texto (RF-03 de la 015): sin cuota,
  «Sugerir desde el recibo» queda desactivado con el motivo y se ofrece «Registrar a
  mano».
- **RF-05:** Al recibir la sugerencia se abre la revisión de la 015 (formulario de la
  007 relleno, badge «Sugerido por IA», avisos de confianza baja y de otra moneda,
  medio de pago propuesto con la misma regla, «Confirmar», «Descartar» y cerrar
  dejándola pendiente). En lugar del texto original muestra la referencia del
  recibo: la miniatura de la foto (ampliable) si sigue en memoria y, siempre, el
  comercio detectado.
- **RF-06:** El tipo propuesto es siempre gasto y el concepto propuesto es el
  comercio (el backend envía «Comercio desconocido» si no lo reconoce; se puede
  cambiar como cualquier concepto); el resto de reglas de lo propuesto son las de la 015 (categoría y
  etiqueta solo si siguen activas, fecha futura → hoy, monto en otra moneda → vacío).
- **RF-07:** Descartar o cerrar una revisión abierta tras el recibo vuelve a «Escribir
  con IA» con la foto aún en vista previa (para cambiarla o salir); confirmar vuelve a
  la pestaña «IA» con el aviso de guardado, como en la 015.

**Pendientes**

- **RF-08:** La lista de pendientes de la pestaña «IA» incluye las sugerencias de
  recibo, identificadas como «Recibo · <comercio>» en vez del texto, con monto y
  tiempo restante. Al abrir una desde la lista, la revisión muestra el comercio (la
  foto ya no está disponible).
- **RF-09:** Cualquier miembro puede usarla y cada persona ve solo sus sugerencias
  (como RF-11 de la 015).

**Privacidad**

- **RF-10:** Junto a «Recibo» se informa que la imagen se envía a un servicio externo
  de IA para leerla, y se aconseja no fotografiar datos personales que no hagan falta.
  La foto tomada con la cámara no se guarda en la galería ni queda en el dispositivo
  después de usarla.

## Fuera de alcance

<!-- Exclusiones acordadas, no deducidas por el agente. Si no hay exclusiones
adicionales, indícalo tras revisarlo con la persona. -->

Confirmadas por la persona el 2026-12-11:

- Varios movimientos a partir de un recibo (una línea por producto) o varias fotos
  para un recibo largo.
- PDF o boletas electrónicas, y leer el código o timbre del SII.
- Cámara propia dentro de la app (detección de bordes, recorte automático) y editar
  la imagen (recortar, girar) antes de enviarla.
- Guardar la foto en el dispositivo o en el backend, o adjuntarla al movimiento.
- Enviar recibos sin conexión o en cola para después.
- Compartir una imagen a la app desde otra app.
- Asistente de consultas (018).

## Flujo de usuario

<!-- Cómo se inicia, qué hace el usuario y qué resultado obtiene.
Incluye pantallas afectadas, navegación y alternativas relevantes. -->

1. La persona abre «Escribir con IA» desde el «+» de la pestaña «IA».
2. Toca «Recibo» y elige «Tomar foto» o «Elegir de la galería».
3. Saca la foto (y la acepta en la cámara del sistema) o la elige; vuelve a la
   pantalla, que muestra la vista previa.
4. Toca «Sugerir desde el recibo»: ve un indicador mientras se envía y se procesa.
5. Se abre la revisión con la miniatura y el comercio; corrige y toca «Confirmar».
   Se guarda el gasto y vuelve a la pestaña «IA».
6. Alternativas: cancelar la cámara o el selector no cambia nada; «Cambiar foto» o
   «Quitar» antes de enviar; un recibo ilegible avisa y deja la foto para cambiarla;
   cerrar la revisión la deja pendiente; desde la lista se retoma sin foto.

## Datos y reglas de negocio

<!-- Información que necesita el usuario, campos obligatorios, validaciones,
límites y reglas como duplicados u orden de presentación. Describe significado
y comportamiento, sin diseñar tablas, DTO, DAO ni almacenamiento. -->

- Un recibo produce como máximo una sugerencia de gasto. Cada envío que el backend
  procesa consume una sugerencia de la cuota diaria, también si luego se descarta.
- Se envía una sola imagen por vez. El backend admite JPEG, PNG o WebP de hasta 10 MB;
  la app envía siempre una imagen ya preparada dentro de ese límite (RF-03). Si no
  consigue prepararla (imagen dañada o formato que el dispositivo no lee), avisa y no
  envía.
- La foto vive solo en memoria y en archivos temporales de la app mientras
  «Escribir con IA» está abierta; se borra al salir de la pantalla o al confirmar, y
  lo que quede tras terminarse el proceso se borra en el siguiente inicio. Nunca
  aparece en logs.
- Las sugerencias de recibo se ordenan junto a las de texto (de la más reciente a la
  más antigua) y siguen la misma regla de confianza baja (menor que 0,7). El backend
  gradúa la confianza como en texto (sin categoría nunca supera 0,6), así que el aviso
  aparece cuando la IA no encontró categoría.
- Si el recibo no tiene fecha legible (o es futura), el backend propone hoy y baja la
  confianza.
- Tras guardar, el medio de pago usado pasa a ser el «último usado» de la 007.

## Comportamiento mobile y casos alternativos

<!-- Adapta la tabla usando MOBILE_GUIDELINES.md. Añade escenarios relevantes.
Marca No aplica con su motivo cuando corresponda. No presupongas soporte offline
ni conservación de todo el estado. Expresa resultados, no mecanismos técnicos. -->

| Situación | Comportamiento esperado |
| --- | --- |
| Carga o acción en curso | Mientras se prepara y envía el recibo se ve un indicador; «Sugerir», «Sugerir desde el recibo», «Recibo» y «Dictar» no se pueden repetir hasta terminar. La pantalla sigue respondiendo mientras se prepara la imagen. |
| Sin datos | Sin foto elegida no hay vista previa ni «Sugerir desde el recibo». Sin pendientes, la pestaña «IA» se ve como en la 015. |
| Entrada inválida | Imagen que no se puede abrir o preparar: aviso y sin envío. Recibo ilegible para la IA: «No se pudo leer el recibo. Prueba con mejor luz y encuadre», la foto queda en vista previa para cambiarla. Formato rechazado por el backend: aviso genérico de imagen no admitida. |
| Error o espera excesiva | Fallo del servicio de IA o del servidor, o tiempo agotado: aviso con «Reintentar», sin perder la foto. Cuota agotada al enviar: aviso con la hora de renovación, como en la 015. |
| Sin conexión o conexión interrumpida | Sin conexión, «Sugerir desde el recibo» no envía y avisa; la foto se conserva. Si se corta durante el envío, el resultado es incierto: se avisa, la foto se conserva y, al volver a la pestaña «IA», una sugerencia que sí se creó aparece en pendientes. Confirmar sigue la regla de reintento sin duplicado de la 015. |
| Cancelar o volver atrás | Cancelar la cámara o el selector: sin cambios ni aviso. Atrás en «Escribir con IA» con foto o texto pide confirmar el descarte (como la 015 con texto). Atrás en la revisión sigue la 015. |
| Pasar a segundo plano y regresar | Se conservan el texto, la foto en vista previa y la operación en curso. Volver de la cámara o del selector entrega la foto. |
| Recrear la pantalla | Si se recrea con la cámara o el selector abiertos, la foto elegida llega igualmente; se conservan la vista previa, el texto y la revisión abierta. |
| Reabrir después de terminarse el proceso | Se vuelve a Inicio como en la 015 (las rutas viven en memoria); la foto se pierde y su archivo temporal se borra. Esto incluye el caso de que el sistema termine la app mientras la cámara está abierta. Una sugerencia ya creada sigue en pendientes. |
| Permisos y capacidades del dispositivo | No se pide ningún permiso. Sin app de cámara, solo «Elegir de la galería». |
| Rendimiento y recursos | Preparar la imagen no bloquea la pantalla; la miniatura no carga la imagen a tamaño completo; el envío pesa mucho menos que la foto original para ahorrar datos. |
| Tamaño de texto y pantallas | La acción «Recibo», la vista previa, sus botones y la miniatura de la revisión no se cortan con la fuente máxima ni en pantallas pequeñas. |
| Accesibilidad | «Recibo», «Tomar foto», «Elegir de la galería», «Cambiar foto» y «Quitar» se anuncian con su nombre y un área táctil de al menos 48 dp; la vista previa y la miniatura se leen como «Foto del recibo»; el comercio es texto; el resultado de cada acción y los errores se anuncian. |
| Privacidad | RF-10: aviso de envío a un servicio externo; sin metadatos de ubicación (RF-03); la foto no queda en la galería ni en el dispositivo; nada de la imagen en logs. |
| Idiomas y formatos | El monto y la fecha que lee la IA se muestran con la configuración regional del dispositivo, como en la 015. |

**Puntos de la guía no aplicables y motivo:** trabajo en segundo plano (nada sigue
cuando la app se cierra); persistencia local de datos (solo archivos temporales que se
borran); orientación (la app es solo vertical).

## Restricciones del pedido

<!-- Condiciones ya impuestas: compatibilidad, límites de alcance, requisitos
de accesibilidad o rendimiento medibles, o una tecnología expresamente exigida.
Ejemplo: Usar Room puede ser una restricción; el diseño de entidades va en PLAN.md.
No conviertas una preferencia del agente en una restricción. -->

- Cámara y selector de fotos del sistema, sin permisos de cámara ni de almacenamiento
  (decidido el 2026-12-11).
- Acceso desde «Escribir con IA»; el «+» de la pestaña «IA» no cambia (decidido el
  2026-12-11).
- La foto se ve en la revisión solo mientras esté en memoria; no se guarda (decidido
  el 2026-12-11).
- Reutiliza la revisión de la 015 y el formulario de la 007.
- La IA nunca guarda un movimiento sin confirmación y la app no contiene claves ni
  llamadas a proveedores de IA (AGENTS.md).
- Dinero siempre como entero en la unidad menor, nunca `Double`.

## Criterios de aceptación

<!-- Resultados observables que permitan decidir si se cumple cada requisito.
Incluye los casos alternativos acordados. No uses Funciona correctamente.
Repite el formato según sea necesario. -->

- **CA-01 · RF-01:** Dado «Escribir con IA», cuando se toca «Recibo», entonces se
  ofrecen «Tomar foto» y «Elegir de la galería», y ninguna de las dos pide permisos;
  sin app de cámara solo se ofrece la galería.
- **CA-02 · RF-02:** Dada una foto tomada o elegida, entonces se ve en vista previa y
  la cuota no cambia hasta tocar «Sugerir desde el recibo»; «Cambiar foto» y
  «Quitar» funcionan y lo escrito en el campo se conserva.
- **CA-03 · RF-03:** Dada una foto grande con ubicación en sus metadatos, cuando se
  envía, entonces lo enviado pesa menos de 10 MB, conserva la orientación correcta,
  no lleva ubicación ni el nombre original del archivo, y la foto de la galería no
  cambia.
- **CA-04 · RF-04:** Dada la cuota agotada, entonces «Sugerir desde el recibo» está
  desactivado con el motivo y «Registrar a mano» disponible.
- **CA-05 · RF-05, RF-06:** Dado un recibo legible, cuando se toca «Sugerir desde el
  recibo», entonces se abre la revisión con un gasto relleno, el concepto igual al
  comercio, el badge, la miniatura (ampliable) y el comercio.
- **CA-06 · RF-05:** Dada una revisión de recibo corregida, cuando se toca
  «Confirmar», entonces el gasto se guarda con los valores del formulario, aparece en
  Movimientos y se vuelve a la pestaña «IA».
- **CA-07 · RF-07:** Dada una revisión abierta tras el recibo, cuando se descarta o se
  cierra, entonces se vuelve a «Escribir con IA» con la foto en vista previa; si se
  cerró, la sugerencia queda pendiente.
- **CA-08 · RF-08:** Dada una sugerencia de recibo pendiente, entonces aparece en la
  lista como «Recibo · <comercio>» con monto y tiempo restante, junto a las de texto;
  al abrirla, la revisión muestra el comercio sin foto.
- **CA-09 · RF-09:** Dados dos miembros de la misma familia, cada uno ve solo sus
  sugerencias de recibo.
- **CA-10 · RF-10:** Dado «Escribir con IA», entonces se ve el aviso de que la imagen
  se envía a un servicio externo; tras tomar una foto y salir de la pantalla, la foto
  no está en la galería ni en los archivos de la app.
- **CA-11 · Casos alternativos:** Sin conexión, recibo ilegible, imagen que no se
  puede abrir, fallo del servicio de IA y cuota agotada al enviar muestran su aviso y
  conservan la foto.
- **CA-12 · Casos alternativos:** Cancelar la cámara o el selector no cambia nada ni
  avisa; atrás con foto en vista previa pide confirmar el descarte.
- **CA-13 · Ciclo de vida:** Dada la cámara o el selector abiertos, cuando se recrea la
  pantalla (por ejemplo, al cambiar el tema), entonces la foto llega a la vista
  previa; tras terminarse el proceso se vuelve a Inicio y no queda la foto en el
  dispositivo.
- **CA-14 · Accesibilidad:** Con TalkBack se leen las acciones, «Foto del recibo», el
  comercio y los avisos; con la fuente máxima nada se corta.

## Cómo se comprueba el comportamiento

<!-- Una fila por criterio: escenario y resultado que debemos comprobar.
La selección de tests, herramientas, comandos y evidencias se desarrolla en PLAN.md.
No marques los criterios como superados durante la especificación. -->

| Criterio | Condiciones y pasos | Resultado esperado |
| --- | --- | --- |
| CA-01 | Tocar «Recibo» en el emulador con cámara; simular sin app de cámara | Dos opciones sin permisos; solo galería sin cámara |
| CA-02 | Elegir una foto, mirar la cuota, cambiarla y quitarla, con texto escrito | Vista previa, cuota igual, texto conservado |
| CA-03 | Enviar una foto grande con GPS y girada contra el backend local | Menos de 10 MB, orientación correcta, sin GPS ni nombre original |
| CA-04 | Cuota agotada | Botón desactivado con motivo; «Registrar a mano» |
| CA-05 | Recibo legible con IA real | Revisión rellena con miniatura y comercio |
| CA-06 | Corregir y confirmar | Gasto con los valores del formulario; vuelve a «IA» |
| CA-07 | Descartar y cerrar la revisión tras el recibo | Vuelve a la vista previa; cerrada queda pendiente |
| CA-08 | Cerrar una revisión de recibo y abrir la pestaña «IA» | «Recibo · comercio» en la lista; revisión sin foto |
| CA-09 | Dos cuentas en la misma familia | Cada una ve solo las suyas |
| CA-10 | Leer el aviso; tomar foto, salir y revisar galería y archivos de la app | Aviso visible; sin foto guardada |
| CA-11 | Modo avión; imagen sin texto; archivo dañado; backend con fallo; cuota agotada | Aviso correspondiente y foto conservada |
| CA-12 | Cancelar cámara y selector; atrás con foto | Sin cambios; confirmación de descarte |
| CA-13 | Cambiar el tema con la cámara abierta; terminar el proceso con la cámara abierta | Foto en vista previa; Inicio y sin archivos |
| CA-14 | TalkBack y fuente máxima | Todo leído y sin cortes |

## Decisiones pendientes

<!-- Al resolverlas, actualiza las secciones afectadas. Escribe Ninguna cuando
no queden pendientes funcionales ni restricciones por decidir. -->

Ninguna funcional. Resueltas el 2026-12-11: cámara y galería del sistema, acceso desde
«Escribir con IA», foto visible solo en memoria y exclusiones. El backend resolvió
BG-01 a BG-04 en `main` (PR 175) y en local ya está configurado
`AI_RECEIPT_PROVIDER`; falta saber cuál usará producción.

<!-- ANTES DE SOLICITAR APROBACIÓN
Comprueba que el alcance está acordado, los flujos son coherentes, los puntos
mobile relevantes están cubiertos y cada requisito tiene criterios comprobables.
Resuelve las dudas y los marcadores pendientes. Mantén el diseño técnico en PLAN.md.
-->
