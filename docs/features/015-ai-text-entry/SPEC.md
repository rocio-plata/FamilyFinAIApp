# SPEC: Registro por texto con IA

**Estado:** Aprobada <!-- Borrador | En revisión | Aprobada -->
<!-- 2026-12-08: aprobada por la persona tras resolver BG-01 a BG-10 en el backend.
2026-12-08: vuelve a revisión porque la persona cambió el acceso (RF-01): el «+» de Inicio y Movimientos sigue
abriendo el alta manual, y la IA se abre desde la pestaña «Asistente», que pasa a llamarse «IA» y muestra la
cuota y las sugerencias pendientes.
2026-12-08: aprobada de nuevo por la persona con el acceso desde la pestaña «IA». -->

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

Registrar un movimiento a mano exige recorrer todo el formulario. Esta
funcionalidad permite a cualquier miembro de la familia activa escribir lo que
gastó o ingresó en una frase («Gasté 18500 en farmacia Ahumada hoy para los
remedios») y recibir un movimiento **sugerido por IA** que revisa, corrige si
hace falta y confirma. Sigue la regla de la app: **la IA propone y la persona
confirma**; nada se guarda como movimiento sin esa confirmación explícita.

## Situación actual

<!-- Comportamiento actual relevante, limitación que queremos resolver y
comportamientos existentes que deben conservarse. No describas la arquitectura. -->

El botón «+» de Inicio y de Movimientos abre directamente el formulario «Nuevo
movimiento» (007), que se rellena a mano; una categoría del dashboard lo abre con
la categoría ya elegida (008). La quinta pestaña de la barra inferior, «Asistente»,
solo muestra un texto provisional. La app no usa ninguna función de IA.

El backend expone (contrato §3.7, comprobado leyendo su código en `main`,
`87fa7ef`, el 2026-12-08): generar una sugerencia desde un texto de 1 a 500
caracteres con IA real (Groq o Gemini, según `AI_PROVIDER`), que propone tipo,
monto en la moneda de la familia, fecha, categoría y etiqueta activas, concepto y
una confianza; listar las sugerencias pendientes del usuario en una familia;
confirmarlas (crea el movimiento, con medio de pago y observaciones, y un
reintento devuelve el mismo movimiento) o descartarlas; consultar la cuota diaria
de uso de IA (30 sugerencias por persona y día) y leer el medio de pago
predeterminado de la persona. Las sugerencias vencen a las 24 h. Las brechas
encontradas están resueltas en el backend (`BACKEND_GAPS.md`, BG-01 a BG-10).

Debe conservarse: el alta manual con todas sus reglas (007), incluida el alta
desde una categoría del dashboard; el listado, el detalle y la edición de
movimientos; el «+» de Inicio y de Movimientos tal como está; y el resto de
pestañas y rutas.

## Dentro del alcance

<!-- Requisitos concretos, con identificadores estables para vincularlos a
criterios, decisiones del plan y tareas. -->

**Acceso y texto**

- **RF-01:** La pestaña «Asistente» de la barra inferior pasa a llamarse «IA» y
  tiene su propio botón «+», que abre «Escribir con IA». El «+» de Inicio y de
  Movimientos sigue abriendo directamente el alta manual de la 007, y el alta
  desde una categoría del dashboard tampoco cambia.
- **RF-02:** «Escribir con IA» abre una pantalla completa de la familia activa
  con un campo de texto libre (de 1 a 500 caracteres, con contador), un ejemplo
  de frase y la acción «Sugerir». No se puede enviar un texto vacío o solo con
  espacios ni uno de más de 500 caracteres.
- **RF-03:** La pestaña «IA» y la pantalla «Escribir con IA» muestran cuántas
  sugerencias le quedan hoy a la persona y cuándo se renueva la cuota. Sin cuota
  disponible, «Sugerir» queda desactivado con el motivo visible, y la pantalla
  ofrece «Registrar a mano» (el alta de la 007).

**Sugerencia y revisión**

- **RF-04:** Al pedir la sugerencia se abre el formulario de movimiento de la
  007 relleno con lo que propuso la IA (tipo, monto, concepto, categoría,
  etiqueta y fecha), con el badge «Sugerido por IA» visible y el texto original como
  referencia. La persona puede cambiar cualquier campo con las mismas reglas que
  el alta manual (tipo, categorías y etiquetas activas, medio de pago
  obligatorio, fecha no futura, monto con sumas y restas, observaciones
  opcionales).
- **RF-05:** Lo que la IA no propone queda vacío y se completa a mano (por
  ejemplo, sin categoría reconocida hay que elegirla). El tipo es el que propone
  la IA (coincide con el de la categoría propuesta). El medio de pago propuesto
  es el último que usó esa persona en el dispositivo para esa familia, si sigue
  activo (regla de la 007); si no lo hay, su medio predeterminado en el backend,
  si está activo; si tampoco, queda vacío y hay que elegirlo. El alta manual de
  la 007 no cambia.
- **RF-06:** Si la confianza de la sugerencia es baja, el formulario lo avisa
  con un texto («Revisa los datos: la IA no está segura») además del badge.
- **RF-07:** «Confirmar» guarda el movimiento con **todos** los valores que se
  ven en el formulario (incluidos medio de pago y observaciones), no con los de
  la IA. Al guardarse, el formulario se cierra, se avisa y el movimiento aparece
  en Movimientos y en el resto de la app igual que uno registrado a mano.
- **RF-08:** «Descartar» (con confirmación) descarta la sugerencia en el backend
  y vuelve a donde se abrió la revisión: a la pantalla del texto con lo escrito,
  para corregirlo o salir, o a la pestaña «IA» si se abrió desde su lista.

**Sugerencias pendientes**

- **RF-09:** La pestaña «IA» lista las sugerencias pendientes de la persona en
  la familia activa (texto original, monto propuesto y cuánto le queda para
  vencer). Tocar una abre su revisión (RF-04); cada una se puede descartar con
  confirmación. Sin pendientes, la pestaña invita a usar el «+».
- **RF-10:** Cerrar la revisión sin confirmar ni descartar no la descarta: queda
  pendiente y se puede retomar desde la lista de la pestaña «IA» hasta que venza.
  Se vuelve a donde se abrió la revisión (pantalla del texto o pestaña «IA»).

**Permisos**

- **RF-11:** Cualquier miembro (Propietario o Integrante) puede usar esta
  funcionalidad. Cada persona ve y gestiona solo sus propias sugerencias.

## Fuera de alcance

<!-- Exclusiones acordadas, no deducidas por el agente. Si no hay exclusiones
adicionales, indícalo tras revisarlo con la persona. -->

- Registro por foto de recibo (016) y el asistente de consultas (017).
- Varios movimientos a partir de un solo texto.
- Dictado por voz propio de la app (el teclado del sistema puede dictar).
- Sugerencias sin conexión o guardadas para enviar después.
- Elegir o configurar el proveedor o el modelo de IA (lo decide el backend).

## Flujo de usuario

<!-- Cómo se inicia, qué hace el usuario y qué resultado obtiene.
Incluye pantallas afectadas, navegación y alternativas relevantes. -->

1. La persona abre la pestaña «IA»: ve su cuota del día y, si las tiene, sus
   sugerencias pendientes. Toca «+».
2. Se abre «Escribir con IA», con el campo de texto y la cuota.
3. Escribe la frase y toca «Sugerir»; mientras se procesa ve un indicador y no
   puede enviar de nuevo.
4. Se abre el formulario relleno con el badge «Sugerido por IA», el texto
   original y, si corresponde, el aviso de confianza baja.
5. Revisa y corrige lo necesario y toca «Confirmar»: el movimiento se guarda, se
   avisa y se vuelve a la pestaña «IA».
6. Alternativas: «Descartar» vuelve al texto; cerrar con «X» o atrás deja la
   sugerencia pendiente y vuelve a la pantalla del texto; desde la lista de la
   pestaña «IA» se retoma o descarta una anterior (al cerrarla o descartarla se
   vuelve a la pestaña); «Registrar a mano» abre el alta de la 007. Para
   registrar a mano, el «+» de Inicio y Movimientos sigue como hasta ahora.

## Datos y reglas de negocio

<!-- Información que necesita el usuario, campos obligatorios, validaciones,
límites y reglas como duplicados u orden de presentación. Describe significado
y comportamiento, sin diseñar tablas, DTO, DAO ni almacenamiento. -->

- Una sugerencia pertenece a una persona y a una familia, está pendiente hasta
  confirmarse, descartarse o vencer (24 h desde su creación) y nunca es un
  movimiento hasta confirmarse.
- La cuota la fija el backend (30 por persona y día); cada sugerencia generada
  consume una aunque luego se descarte. La app muestra lo que informa el backend.
- La moneda del movimiento es siempre la de la familia (como en la 007). El
  backend propone el monto en la moneda de la familia; solo una sugerencia
  pendiente creada antes de un cambio de moneda llega en otra: la revisión avisa
  de ello y deja el monto vacío para escribirlo en la moneda actual; el resto de
  lo propuesto se conserva (decidido el 2026-12-08).
- Las categorías y etiquetas propuestas solo se aceptan si siguen activas en la
  familia; si no, el campo queda vacío para elegir otra.
- Una fecha propuesta futura se cambia por hoy (la 007 no admite fechas futuras).
- La confianza es baja cuando es menor que 0,7 (decidido el 2026-12-08). El
  backend gradúa la confianza según lo que resolvió: sin categoría nunca supera
  0,6 y con categoría nunca baja de 0,7, así que con ese umbral el aviso aparece
  cuando la IA no encontró categoría.
- Las sugerencias pendientes se ordenan de la más reciente a la más antigua; las
  vencidas no se muestran.
- El texto escrito y las sugerencias no se guardan en el dispositivo: viven en
  el backend y en memoria mientras la pantalla está abierta.
- Tras guardar con éxito, el medio de pago usado pasa a ser el «último usado»
  de la 007, igual que en el alta manual.

## Comportamiento mobile y casos alternativos

<!-- Adapta la tabla usando MOBILE_GUIDELINES.md. Añade escenarios relevantes.
Marca No aplica con su motivo cuando corresponda. No presupongas soporte offline
ni conservación de todo el estado. Expresa resultados, no mecanismos técnicos. -->

| Situación | Comportamiento esperado |
| --- | --- |
| Carga o acción en curso | Al sugerir, confirmar o descartar se ve un indicador y la acción no se puede repetir hasta terminar. En la pestaña «IA», la lista de pendientes y la cuota muestran su propia carga y el «+» sigue disponible; en «Escribir con IA», la cuota no bloquea el campo. |
| Sin datos | Sin pendientes, la pestaña «IA» muestra la cuota y una invitación a usar el «+». Sin cargar la lista (error), se ofrece «Reintentar». Sin familias, la pestaña muestra lo mismo que las demás. |
| Entrada inválida | Texto vacío o de más de 500 caracteres: «Sugerir» desactivado con el motivo. Texto sin un movimiento reconocible: aviso para reformularlo, conservando lo escrito. En el formulario rigen las validaciones de la 007. |
| Error o espera excesiva | Fallo del servicio de IA o del servidor: aviso con «Reintentar» y lo escrito conservado. Cuota agotada al enviar: aviso con la hora de renovación y la cuota actualizada. Sugerencia vencida, ya resuelta o inexistente al confirmar o descartar: aviso, se quita de la lista y se vuelve al texto. |
| Sin conexión o conexión interrumpida | Sin conexión, «Sugerir», «Confirmar» y «Descartar» no se envían y se avisa; lo escrito y lo editado se conservan. Si la conexión se corta tras enviar «Confirmar», el resultado es incierto: «Reintentar» vuelve a confirmar y, si ya se había guardado, se obtiene el mismo movimiento sin duplicarlo. Si ese movimiento se eliminó entretanto, se avisa y la sugerencia sale de la lista. |
| Cancelar o volver atrás | Atrás en la revisión con cambios pide confirmar la salida (como la 007); la sugerencia queda pendiente. Atrás en la pantalla del texto con texto escrito pide confirmar el descarte de lo escrito. |
| Pasar a segundo plano y regresar | Se conservan el texto, el formulario y la operación en curso; al volver se actualizan la cuota y la lista de pendientes. |
| Recrear la pantalla | Se conservan el texto, la revisión abierta con lo editado y el resultado de una operación en curso. |
| Reabrir después de terminarse el proceso | Se vuelve a Inicio (las rutas y la pestaña elegida viven en memoria, como en la 007); lo escrito se pierde, pero una sugerencia generada sigue en la lista de la pestaña «IA» hasta vencer. |
| Cambio de familia o sesión | La pantalla y la revisión pertenecen a la familia con la que se abrieron: si esa familia desaparece o la sesión termina, se cierran como las demás rutas de movimientos. La pestaña «IA» muestra siempre la familia activa y vuelve a cargar al cambiarla. |
| Teclado y foco | Al abrir «Escribir con IA» el foco va al campo; «Sugerir» sigue visible con el teclado abierto. |
| Tamaño de texto y pantallas | El campo, el contador, la cuota, la lista y el badge no se cortan con la fuente máxima ni en pantallas pequeñas. La etiqueta «IA» de la barra inferior sigue la regla de tamaño de las demás. |
| Accesibilidad | El badge «Sugerido por IA» y el aviso de confianza son texto leído por TalkBack, no solo color o icono; la cuota y el contador se anuncian; el resultado de cada acción se anuncia. |
| Privacidad | Se informa en la pantalla de que el texto se envía a un servicio externo de IA para procesarlo (el backend envía el texto, la fecha, la moneda y los nombres de categorías y etiquetas, nunca datos de personas). El texto no se guarda en el dispositivo ni aparece en logs. |

**Puntos de la guía no aplicables y motivo:** permisos y capacidades del
dispositivo (no usa cámara, micrófono ni ubicación); trabajo en segundo plano
(nada sigue cuando la app se cierra); persistencia local (no se guarda nada
nuevo en el dispositivo).

## Restricciones del pedido

<!-- Condiciones ya impuestas: compatibilidad, límites de alcance, requisitos
de accesibilidad o rendimiento medibles, o una tecnología expresamente exigida.
Ejemplo: Usar Room puede ser una restricción; el diseño de entidades va en PLAN.md.
No conviertas una preferencia del agente en una restricción. -->

- La IA nunca guarda un movimiento sin la confirmación explícita de la persona
  (AGENTS.md y contrato §1).
- La app no contiene claves ni llamadas directas a proveedores de IA: todo pasa
  por el backend.
- Reutiliza el formulario de movimiento de la 007 (ROADMAP, paso 15).
- El movimiento se guarda confirmando la sugerencia en el backend, que debe
  acepta medio de pago y observaciones (decidido el 2026-12-07; BG-03, resuelta
  en el backend el 2026-12-08).
- Dinero siempre como entero en la unidad menor, nunca `Double`.

## Criterios de aceptación

<!-- Resultados observables que permitan decidir si se cumple cada requisito.
Incluye los casos alternativos acordados. No uses Funciona correctamente.
Repite el formato según sea necesario. -->

- **CA-01 · RF-01:** Dada la barra inferior, entonces la quinta pestaña se llama
  «IA» y su «+» abre «Escribir con IA»; el «+» de Inicio y de Movimientos abre
  directamente el alta manual de la 007 y tocar una categoría del dashboard sigue
  abriendo el alta manual con esa categoría.
- **CA-02 · RF-02:** Dado el campo vacío, solo con espacios o con más de 500
  caracteres, entonces «Sugerir» está desactivado y se ve el motivo; con 1 a 500
  caracteres se activa.
- **CA-03 · RF-03:** Dada una cuota con sugerencias disponibles, entonces la
  pestaña «IA» y «Escribir con IA» muestran las restantes y la hora de
  renovación; dada la cuota agotada, «Sugerir» está desactivado con el motivo y
  «Registrar a mano» está disponible.
- **CA-04 · RF-04, RF-05:** Dado un texto válido, cuando se toca «Sugerir»,
  entonces se abre el formulario con los valores propuestos (tipo incluido, también
  un ingreso sin categoría), el badge «Sugerido por IA» y el texto original; los
  campos no propuestos quedan vacíos.
- **CA-05 · RF-05:** Dada una sugerencia con una categoría o etiqueta archivada
  o una fecha futura, entonces la categoría o etiqueta queda vacía y la fecha es
  hoy.
- **CA-18 · RF-05:** Dada una sugerencia, entonces el medio de pago propuesto es
  el último usado por la persona en el dispositivo para esa familia si sigue
  activo; sin él, su predeterminado si está activo; sin ninguno, el campo está
  vacío y «Confirmar» exige elegirlo.
- **CA-19 · RF-04:** Dada una sugerencia pendiente en una moneda distinta de la
  actual de la familia, cuando se abre su revisión, entonces se avisa y el monto
  está vacío, con el resto de lo propuesto conservado.
- **CA-06 · RF-06:** Dada una sugerencia de confianza baja, entonces el
  formulario muestra el aviso «Revisa los datos»; con confianza alta no aparece.
- **CA-07 · RF-07:** Dada una sugerencia corregida (monto, categoría, medio de
  pago y observaciones cambiados), cuando se toca «Confirmar», entonces el
  movimiento guardado tiene exactamente los valores del formulario, aparece en
  Movimientos y la sugerencia deja de estar pendiente.
- **CA-08 · RF-07:** Dado «Confirmar» pulsado varias veces seguidas, entonces se
  guarda un solo movimiento.
- **CA-09 · RF-08:** Dada una revisión abierta tras «Sugerir», cuando se descarta
  y se confirma el descarte, entonces la sugerencia deja de estar pendiente, no
  se crea ningún movimiento y se vuelve al texto con lo escrito; abierta desde la
  lista, se vuelve a la pestaña «IA».
- **CA-10 · RF-09, RF-10:** Dada una revisión cerrada con «X» sin confirmar,
  entonces la sugerencia aparece en la lista de la pestaña «IA» con su texto,
  monto y tiempo restante, y al tocarla se abre su revisión; cerrarla de nuevo
  vuelve a la pestaña.
- **CA-11 · RF-09:** Dada una sugerencia de la lista, cuando se descarta con
  confirmación, entonces desaparece de la lista; sin pendientes, la pestaña
  invita a usar el «+».
- **CA-12 · RF-11:** Dados dos miembros de la misma familia, entonces cada uno
  ve solo sus sugerencias pendientes y ambos pueden confirmar las suyas.
- **CA-13 · Casos alternativos:** Sin conexión, «Sugerir», «Confirmar» y
  «Descartar» avisan sin enviar y conservan lo escrito; un texto no reconocible,
  un fallo del servicio de IA y la cuota agotada al enviar muestran su aviso y
  conservan lo escrito.
- **CA-14 · Casos alternativos:** Dada una sugerencia vencida o ya resuelta,
  cuando se intenta confirmar o descartar, entonces se avisa, se quita de la
  lista y no se crea ningún movimiento duplicado.
- **CA-15 · Casos alternativos:** Dado un corte de conexión tras enviar
  «Confirmar» con el movimiento ya guardado, cuando se reintenta, entonces se
  informa del guardado como en un éxito y Movimientos muestra el movimiento una
  sola vez.
- **CA-16 · Ciclo de vida:** Dado texto escrito o una revisión con cambios,
  cuando se recrea la pantalla o se vuelve desde segundo plano, entonces se
  conservan; tras terminarse el proceso se vuelve a Inicio y la sugerencia sigue
  en la lista de la pestaña «IA».
- **CA-17 · Accesibilidad:** Con TalkBack se leen el badge, el aviso de
  confianza, el contador, la cuota y el resultado de cada acción; con la fuente
  máxima nada se corta.

## Cómo se comprueba el comportamiento

<!-- Una fila por criterio: escenario y resultado que debemos comprobar.
La selección de tests, herramientas, comandos y evidencias se desarrolla en PLAN.md.
No marques los criterios como superados durante la especificación. -->

| Criterio | Condiciones y pasos | Resultado esperado |
| --- | --- | --- |
| CA-01 | Ver la barra inferior; tocar «+» en «IA», Inicio y Movimientos; tocar una categoría del dashboard | Pestaña «IA»; su «+» abre la IA; los demás, el alta manual sin cambios |
| CA-02 | Escribir vacío, espacios, 500 y 501 caracteres | «Sugerir» activo solo con 1 a 500 |
| CA-03 | Cuota con restantes y cuota agotada, en la pestaña y en la pantalla | Restantes y renovación visibles; «Sugerir» desactivado al agotarse |
| CA-04 | Enviar «Gasté 18500 en farmacia hoy» con categorías existentes | Formulario relleno, badge y texto original |
| CA-05 | Sugerencia con categoría archivada y con fecha futura | Categoría vacía, fecha de hoy |
| CA-18 | Con último usado activo; con él archivado y predeterminado activo; sin ninguno | Propone el último usado, luego el predeterminado, luego vacío |
| CA-19 | Generar una sugerencia, cambiar la moneda de la familia y abrirla desde pendientes | Aviso y monto vacío |
| CA-06 | Sugerencias de confianza baja y alta | Aviso solo en la baja |
| CA-07 | Corregir varios campos y confirmar | Movimiento con los valores del formulario; sugerencia no pendiente |
| CA-08 | Tocar «Confirmar» repetidamente | Un solo movimiento |
| CA-09 | Descartar desde la revisión abierta tras «Sugerir» y desde la abierta en la lista | Sin movimiento; vuelve al texto o a la pestaña |
| CA-10 | Cerrar la revisión con «X» y volver a abrirla desde la lista de la pestaña | Sugerencia en la lista, retomable, y al cerrar vuelve a la pestaña |
| CA-11 | Descartar desde la lista hasta vaciarla | Desaparece; invitación a usar el «+» |
| CA-12 | Dos cuentas en la misma familia | Cada una ve solo las suyas |
| CA-13 | Modo avión; texto sin monto; backend con fallo de IA; cuota agotada | Aviso correspondiente y texto conservado |
| CA-14 | Confirmar una vencida y una ya confirmada en otro dispositivo | Aviso, fuera de la lista, sin duplicado |
| CA-15 | Cortar la conexión justo después de «Confirmar» y reintentar | Éxito y un solo movimiento |
| CA-16 | Rotar, pasar a segundo plano y terminar el proceso | Estado conservado; tras el proceso, Inicio y pendiente en la lista |
| CA-17 | TalkBack y fuente máxima | Todo leído y sin cortes |

## Decisiones pendientes

<!-- Al resolverlas, actualiza las secciones afectadas. Escribe Ninguna cuando
no queden pendientes funcionales ni restricciones por decidir. -->

Ninguna. Resueltas el 2026-12-08: acceso desde la pestaña «IA» (antes «Asistente»)
con su «+», lista de pendientes y cuota en la pestaña, y el «+» de Inicio y
Movimientos sin cambios; umbral de confianza baja (menor que 0,7),
sugerencia en otra moneda (monto vacío), medio de pago propuesto (último usado y,
si no, el predeterminado) y exclusiones (la lista queda como está). Para la prueba
de extremo a extremo con IA real falta saber qué `AI_PROVIDER` usa producción; en
local se usa `groq` o `gemini`.

<!-- ANTES DE SOLICITAR APROBACIÓN
Comprueba que el alcance está acordado, los flujos son coherentes, los puntos
mobile relevantes están cubiertos y cada requisito tiene criterios comprobables.
Resuelve las dudas y los marcadores pendientes. Mantén el diseño técnico en PLAN.md.
-->
