# SPEC: Asistente

**Estado:** Aprobada <!-- Borrador | En revisión | Aprobada -->
<!-- 2026-12-12: borrador tras resolver BG-01 a BG-09 en el backend (PR 177) y con las decisiones de
producto D-01 a D-06 de BACKEND_GAPS.md y las de ubicación, tipos de insight y salida del chat.
2026-12-12: «Dictar» incluido en el chat (RF-14) y aceptadas las propuestas de umbral y máximo de
hallazgos, mayor gasto, preguntas de ejemplo, mes en curso y detalles del chat; pasa a revisión.
Las referencias D-01 a D-06 son las decisiones de producto de BACKEND_GAPS.md.
2026-12-12: aprobada por la persona. -->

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

Para saber cómo va el mes, hoy hay que revisar el dashboard, Presupuestos y Reportes y sacar
conclusiones a mano. Esta funcionalidad da a cualquier miembro de la familia activa dos cosas:

- **Lo destacado del mes:** en la pestaña «IA», unos pocos hallazgos escritos en frases cortas
  («Restaurantes: +35 % respecto al mes anterior», «Supermercado superó su presupuesto»),
  calculados en el dispositivo con los datos que la app ya tiene, sin gastar cuota de IA.
- **Preguntar al Asistente:** un chat en el que la persona pregunta con sus palabras («¿cuánto
  gastamos en comida los últimos tres meses?», «¿cuánto gastó Ana este mes?», «¿dónde podemos
  gastar menos?») y recibe una respuesta con las cifras en las que se apoya.

El Asistente **solo consulta**: nunca registra, edita ni borra nada. Las cifras de las respuestas
las calcula el backend con los movimientos, nunca el modelo de IA.

## Situación actual

<!-- Comportamiento actual relevante, limitación que queremos resolver y
comportamientos existentes que deben conservarse. No describas la arquitectura. -->

La quinta pestaña, «IA» (015), muestra la cuota diaria de IA y las sugerencias pendientes, y su
«+» abre «Escribir con IA» (texto, dictado de la 016 y recibo de la 017). No hay forma de
preguntar sobre los datos ni de ver hallazgos del mes. El dashboard (008), Presupuestos (013) y
Reportes (014) calculan sus cifras en la app con los movimientos, y la copia local permite verlos
sin conexión.

El backend expone desde el 2026-12-12 (`main`, PR 177; contrato §3.7 y `BACKEND_GAPS.md`)
`POST /families/:familyId/assistant/questions`: recibe la pregunta (1 a 500 caracteres), la fecha
del dispositivo y hasta 10 turnos anteriores (4.000 caracteres en total) y responde un texto en
español, las cifras usadas (`facts`) y la cuota. Comparte la cuota diaria con las sugerencias,
cada respuesta gasta 1 (también la que explica que no se puede responder) y un error no gasta. No
guarda conversaciones. Por defecto usa un modelo `fake` que reconoce unas pocas preguntas; falta
probarlo con el proveedor real.

Se conserva todo lo de la pestaña «IA» y de «Escribir con IA».

## Dentro del alcance

<!-- Requisitos concretos, con identificadores estables para vincularlos a
criterios, decisiones del plan y tareas. -->

**Lo destacado del mes**

- **RF-01:** La pestaña «IA» muestra una sección «Lo destacado del mes», encima de las
  sugerencias pendientes, con los hallazgos del **mes en curso** de la familia activa, calculados
  en el dispositivo con los movimientos, las categorías y los presupuestos que la app ya tiene
  (también desde la copia local), sin llamar a la IA ni gastar cuota.
- **RF-02:** Tipos de hallazgo:
  - **Gasto e ingreso del mes:** total de gastos y de ingresos del mes frente al mes anterior,
    con la misma regla que el chip de comparación del dashboard (del día 1 a hoy en ambos meses).
  - **Variación por categoría:** categorías de gasto cuyo monto cambió de forma relevante
    respecto al mes anterior, con la misma regla de corte por día. Es relevante si cambia al menos
    un 20 % **y** la diferencia supera el 5 % del gasto total del mes anterior al mismo día (para
    no destacar categorías pequeñas); sin gasto el mes anterior no hay variación.
  - **Presupuestos:** categorías con el presupuesto del mes excedido o cerca (desde el 80 %), con
    las mismas reglas de Presupuestos (013), indicando lo que queda o lo excedido.
  - **Mayor gasto del mes:** el movimiento de gasto de mayor monto del mes, con su título,
    categoría, día y monto; tocarlo abre su detalle con la ruta que ya existe.
- **RF-03:** Se muestran como máximo 5 hallazgos, en este orden: presupuestos excedidos,
  presupuestos cerca, gasto e ingreso del mes, variaciones por categoría (de mayor a menor
  diferencia) y mayor gasto. Cada
  uno se escribe con una frase y su monto con el formato de la app; si es favorable,
  desfavorable o neutro se indica con texto o icono además del color, como el chip del dashboard.
- **RF-04:** Sin datos suficientes para ningún hallazgo, la sección lo dice («Aún no hay nada
  destacado este mes») en vez de desaparecer. Si los datos son de la copia local con más de 24 h,
  se indica como en el resto de la app.

**Preguntar al Asistente**

- **RF-05:** La pestaña «IA» tiene un acceso «Preguntar al Asistente» que abre una pantalla
  completa de chat ligada a la familia activa (ruta en memoria, como «Escribir con IA»); mientras
  está abierta no se puede cambiar de familia y atrás vuelve a la pestaña.
- **RF-06:** La persona escribe una pregunta (1 a 500 caracteres tras recortar espacios, con
  contador) y la envía. Se ve su pregunta en la conversación y un indicador mientras espera; solo
  hay una pregunta en curso a la vez y el botón de enviar no admite pulsaciones repetidas.
- **RF-07:** La respuesta aparece en la conversación con su texto y, debajo, las cifras en las que
  se apoya (`facts`): etiqueta, monto con el formato de la app y, si las trae, el porcentaje y el
  límite del presupuesto. Una respuesta sin cifras (aclaración o pregunta que no se puede
  responder) se muestra igual, solo con el texto.
- **RF-08:** Cada pregunta envía como contexto los turnos anteriores de la conversación, los más
  recientes que quepan en el límite del backend (10 turnos y 4.000 caracteres), para que se pueda
  seguir preguntando («¿y el mes pasado?»).
- **RF-09:** La pantalla muestra cuántas preguntas o sugerencias de IA quedan hoy (la misma cuota
  de la 015) y se actualiza con cada respuesta. Con la cuota agotada no se puede enviar y se
  indica cuándo se renueva.
- **RF-10:** La conversación vive solo en memoria: sobrevive a girar la pantalla y a pasar a
  segundo plano, y se pierde **sin pedir confirmación** al salir de la pantalla, al terminar el
  proceso, al cambiar de usuario o al cerrar sesión. No se guarda en el dispositivo.
- **RF-11:** Con la conversación vacía, la pantalla explica qué se puede preguntar y ofrece
  4 preguntas de ejemplo fijas: «¿Cuánto gastamos este mes?», «¿En qué categoría gastamos
  más?», «¿Cómo van los presupuestos?» y «¿Dónde podemos gastar menos?». Tocar una la pone en el
  campo (reemplazando lo escrito) para enviarla o editarla; no se envía sola.
- **RF-12:** La pantalla informa que las preguntas se envían a un servicio externo de IA para
  responderlas, como «Escribir con IA».
- **RF-13:** Cualquier miembro (Propietario o Integrante) puede usar el Asistente.
- **RF-14:** El campo de la pregunta tiene el botón «Dictar» de «Escribir con IA» (016), con el
  mismo comportamiento: abre el diálogo de voz del sistema, sin pedir permiso de micrófono, y añade
  lo reconocido al final del campo; no envía la pregunta ni gasta cuota. Solo se muestra si el
  dispositivo ofrece reconocimiento de voz, y no se puede usar mientras hay una pregunta en curso.

## Fuera de alcance

<!-- Exclusiones acordadas, no deducidas por el agente. Si no hay exclusiones
adicionales, indícalo tras revisarlo con la persona. -->

- Que el Asistente registre, edite o borre movimientos o presupuestos (D-01 de
  `BACKEND_GAPS.md`; para registrar está «Escribir con IA»).
- Guardar conversaciones o verlas al volver a abrir el chat (D-03 de `BACKEND_GAPS.md`).
- Calcular los hallazgos en el backend o con IA (D-02 de `BACKEND_GAPS.md`); `GET /insights` no
  existe.
- Hallazgos de otros meses: solo el mes en curso, sin selector de mes.
- Tocar las cifras de una respuesta del chat para abrir algo (categoría, movimientos): se ven,
  pero no navegan.

## Flujo de usuario

<!-- Cómo se inicia, qué hace el usuario y qué resultado obtiene.
Incluye pantallas afectadas, navegación y alternativas relevantes. -->

1. La persona abre la pestaña «IA» y ve la cuota, «Lo destacado del mes», el acceso «Preguntar
   al Asistente» y sus sugerencias pendientes.
2. Toca «Preguntar al Asistente»: se abre el chat vacío con la explicación, las preguntas de
   ejemplo, la cuota y el aviso de servicio externo.
3. Escribe, dicta (RF-14) o elige un ejemplo, y envía. Ve su pregunta y el indicador de espera (hasta ~30 s).
4. Llega la respuesta con sus cifras. La persona puede seguir preguntando con el contexto de lo
   anterior.
5. Atrás (botón de la pantalla o del sistema) vuelve a la pestaña «IA» y la conversación se
   pierde.

Alternativas: sin conexión, con la cuota agotada, con el servicio no disponible o con un fallo de
red, la pregunta no se pierde (ver la tabla siguiente).

## Datos y reglas de negocio

<!-- Información que necesita el usuario, campos obligatorios, validaciones,
límites y reglas como duplicados u orden de presentación. Describe significado
y comportamiento, sin diseñar tablas, DTO, DAO ni almacenamiento. -->

- **Mes de los hallazgos:** el mes en curso según el reloj y la zona del dispositivo, como el
  resto de la app. La comparación con el mes anterior sigue la regla del dashboard: del día 1 a
  hoy en ambos meses; sin comparación si el mes anterior no tiene datos, es de otra moneda o suma
  0; una variación que redondea a 0,0 % es «sin cambio».
- **Moneda:** los hallazgos usan la moneda de la familia y nunca suman monedas distintas. En el
  chat, cada cifra trae su moneda y se formatea con ella.
- **Presupuestos:** excedido si lo gastado supera el límite; cerca desde el 80 %, incluido gastar
  el límite exacto (013).
- **Mayor gasto:** entre los gastos del mes; con empate, el registrado más tarde.
- **Pregunta:** se recorta; vacía no se puede enviar y más de 500 caracteres lo marca el campo y no
  se envía. La fecha enviada es la de hoy en el dispositivo.
- **Contexto:** se envían los turnos (preguntas y respuestas correctas) más recientes que quepan
  en 10 turnos y 4.000 caracteres en total; las preguntas fallidas no forman parte del contexto.
- **Cifras del chat:** las da el backend; la app no las recalcula. El texto de la respuesta trae
  los montos ya escritos por el backend; las cifras de debajo usan el formato de la app.
- **Cuota:** la misma de la 015; cada respuesta gasta 1 (también la que dice que no se puede
  responder); un error no gasta.

## Comportamiento mobile y casos alternativos

<!-- Adapta la tabla usando MOBILE_GUIDELINES.md. Añade escenarios relevantes.
Marca No aplica con su motivo cuando corresponda. No presupongas soporte offline
ni conservación de todo el estado. Expresa resultados, no mecanismos técnicos. -->

| Situación | Comportamiento esperado |
| --- | --- |
| Carga o acción en curso | Hallazgos: se calculan con lo ya cargado y se actualizan al llegar datos nuevos. Chat: indicador en la conversación, envío bloqueado hasta la respuesta; la persona puede leer y desplazarse. |
| Sin datos | Hallazgos: mensaje «Aún no hay nada destacado este mes». Chat vacío: explicación y ejemplos (RF-11). |
| Entrada inválida | Pregunta vacía: no se puede enviar. Más de 500 (también tras dictar, que no recorta): el campo lo marca y no se envía. |
| Error o espera excesiva | Servicio no disponible o espera agotada (`503`, ~30 s): aviso «El Asistente no está disponible. Inténtalo de nuevo» con «Reintentar»; la pregunta vuelve al campo y no se gasta cuota. Cuota agotada (`429`): se indica cuándo se renueva y la cuota pasa a 0. Rechazo por rol o membresía: se avisa y se vuelve a consultar la cabecera (como el resto de la app). |
| Sin conexión o conexión interrumpida | Hallazgos: se ven con la copia local. Chat: sin conexión no se envía (aviso) y la pregunta queda en el campo; si la conexión se corta durante la espera, se trata como fallo de red con «Reintentar». |
| Cancelar o volver atrás | Atrás durante la espera sale igual; la respuesta que llegue después se ignora (la cuota puede gastarse en el backend). La conversación se pierde sin confirmación. |
| Pasar a segundo plano y regresar | La conversación y la pregunta en curso se conservan; si la respuesta llega en segundo plano, se ve al volver. |
| Recrear la pantalla | Se conservan la conversación, el texto del campo, la pregunta en curso y la posición de la conversación. |
| Reabrir después de terminarse el proceso | Se vuelve a Inicio, como con las demás rutas en memoria; la conversación se pierde. |
| Cambiar de familia o perderla | No se puede cambiar de familia con el chat abierto; si la familia desaparece, el chat se cierra como las demás rutas ligadas a una familia. Los hallazgos siguen a la familia activa. |
| Teclado y foco | El campo queda visible sobre el teclado; enviar desde el teclado o el botón. Al abrir el chat el campo no toma el foco solo, para que se lean primero la explicación y los ejemplos. |
| Pantallas y texto grande | Mensajes y cifras se ajustan en varias líneas sin cortarse; con fuente máxima, el campo y el botón siguen visibles. |
| Accesibilidad | El lector de pantalla anuncia la llegada de cada respuesta y lee sus cifras; cada mensaje indica si es de la persona o del Asistente; favorable o desfavorable no se comunica solo con color; áreas táctiles de al menos 48 dp. |
| Privacidad | Aviso de servicio externo (RF-12). Ni preguntas ni respuestas se guardan en el dispositivo ni aparecen en logs; se borran de memoria al cerrar sesión. |
| Rendimiento | Los hallazgos se calculan sin bloquear la interfaz; la conversación es una lista que solo dibuja lo visible. |

| Dictado | Como en la 016: cancelar el diálogo no cambia nada; un error o nada reconocido avisa «No se entendió…»; sin reconocimiento de voz en el dispositivo el botón no aparece; lo dictado se conserva si la pantalla se recrea mientras el diálogo está abierto. |

**Puntos de la guía no aplicables y motivo:** permisos (no se pide ninguno: el dictado usa el diálogo del sistema); trabajo en segundo
plano (no hay tareas fuera de la pantalla); idiomas (la app y las respuestas del backend están en
español).

## Restricciones del pedido

<!-- Condiciones ya impuestas: compatibilidad, límites de alcance, requisitos
de accesibilidad o rendimiento medibles, o una tecnología expresamente exigida.
Ejemplo: Usar Room puede ser una restricción; el diseño de entidades va en PLAN.md.
No conviertas una preferencia del agente en una restricción. -->

- Los hallazgos se calculan en la app, con plantillas y sin IA (D-02 de `BACKEND_GAPS.md`).
- La conversación solo en memoria (D-03 de `BACKEND_GAPS.md`).
- Las preguntas comparten la cuota diaria de IA con las sugerencias (D-04 de `BACKEND_GAPS.md`).
- La app no contiene claves ni llamadas a proveedores de IA: todo pasa por el backend.
- Sin dependencias nuevas salvo necesidad justificada en el PLAN.

## Criterios de aceptación

<!-- Resultados observables que permitan decidir si se cumple cada requisito.
Incluye los casos alternativos acordados. No uses Funciona correctamente.
Repite el formato según sea necesario. -->

- **CA-01 · RF-01, RF-02:** Dada una familia con gastos este mes y el mes anterior, cuando abro la
  pestaña «IA», entonces veo «Lo destacado del mes» con el total de gastos e ingresos comparado con
  el mes anterior, y sus porcentajes coinciden con los del chip del dashboard.
- **CA-02 · RF-02:** Dada una categoría de gasto que cambió por encima del umbral respecto al mes
  anterior (al mismo día), cuando abro la pestaña, entonces aparece su hallazgo con el porcentaje;
  y una categoría por debajo del umbral no aparece.
- **CA-03 · RF-02:** Dada una categoría con el presupuesto excedido y otra al 80 %, cuando abro la
  pestaña, entonces aparecen las dos con lo excedido o lo que queda, igual que en Presupuestos.
- **CA-04 · RF-02:** Dados varios gastos este mes, cuando abro la pestaña, entonces el hallazgo de
  mayor gasto muestra el de mayor monto con su título, categoría y día, y al tocarlo se abre su
  detalle.
- **CA-05 · RF-03:** Dados más hallazgos que el máximo, cuando abro la pestaña, entonces se ven en
  el orden fijo y solo hasta el máximo; lo favorable o desfavorable se distingue sin color.
- **CA-06 · RF-04:** Dada una familia sin movimientos este mes, cuando abro la pestaña, entonces veo
  «Aún no hay nada destacado este mes».
- **CA-07 · RF-01:** Dada la copia local cargada y sin conexión, cuando abro la pestaña, entonces
  veo los hallazgos y no se gasta cuota.
- **CA-08 · RF-05:** Cuando toco «Preguntar al Asistente», entonces se abre el chat de la familia
  activa, no puedo cambiar de familia y atrás vuelve a la pestaña «IA».
- **CA-09 · RF-06, RF-07:** Dado el chat abierto con conexión, cuando envío «¿Cuánto gastamos este
  mes?», entonces veo mi pregunta, el indicador y luego la respuesta con sus cifras formateadas; y
  pulsar enviar varias veces seguidas envía una sola pregunta.
- **CA-10 · RF-07:** Cuando pregunto algo que no es sobre las finanzas, entonces veo la respuesta
  que lo explica, sin cifras, y la cuota baja en 1.
- **CA-11 · RF-08:** Tras una respuesta sobre este mes, cuando pregunto «¿y el mes pasado?»,
  entonces la respuesta es sobre el mes pasado; y con más de 10 turnos la pregunta se envía igual
  (con los más recientes).
- **CA-12 · RF-09:** Dada la cuota en 0, cuando abro el chat, entonces no puedo enviar y veo
  cuándo se renueva; y si se agota al enviar (`429`), la pregunta vuelve al campo con ese aviso.
- **CA-13 · RF-06:** Dado el servicio no disponible (`503`), cuando envío, entonces veo el aviso
  con «Reintentar», la pregunta vuelve al campo y la cuota no baja.
- **CA-14 · RF-06:** Sin conexión, cuando intento enviar, entonces veo el aviso y la pregunta sigue
  en el campo, sin llamar al backend.
- **CA-15 · RF-10:** Dada una conversación con respuestas, cuando giro la pantalla o paso a segundo
  plano y vuelvo, entonces sigue igual; y cuando salgo y vuelvo a entrar, el chat está vacío sin
  que se me haya pedido confirmación.
- **CA-16 · RF-10:** Con una pregunta en curso, cuando giro la pantalla, entonces la respuesta
  llega a la conversación una sola vez.
- **CA-17 · RF-11, RF-12:** Con el chat vacío, entonces veo la explicación, las preguntas de ejemplo
  y el aviso de servicio externo; tocar un ejemplo lo pone en el campo sin enviarlo.
- **CA-18 · RF-13:** Siendo Integrante, cuando pregunto, entonces recibo respuesta igual que un
  Propietario.
- **CA-19 · RF-10:** Con una conversación abierta, cuando cierro sesión y entro con otro usuario,
  entonces el chat no muestra nada de la conversación anterior.
- **CA-21 · RF-14:** Con el chat abierto y reconocimiento de voz disponible, cuando toco «Dictar» y
  digo una pregunta, entonces el texto se añade al campo sin enviarse ni gastar cuota; con una
  pregunta en curso no puedo dictar; y en un dispositivo sin reconocimiento de voz el botón no
  aparece.
- **CA-20 · Accesibilidad:** Con TalkBack, cuando llega una respuesta, entonces se anuncia y se leen
  su texto y sus cifras; cada mensaje dice si es mío o del Asistente.

## Cómo se comprueba el comportamiento

<!-- Una fila por criterio: escenario y resultado que debemos comprobar.
La selección de tests, herramientas, comandos y evidencias se desarrolla en PLAN.md.
No marques los criterios como superados durante la especificación. -->

| Criterio | Condiciones y pasos | Resultado esperado |
| --- | --- | --- |
| CA-01 | Familia con gastos e ingresos en dos meses; abrir «IA» y comparar con el dashboard | Totales y porcentajes iguales a los del dashboard |
| CA-02 | Categoría con variación por encima y otra por debajo del umbral | Solo aparece la primera |
| CA-03 | Presupuesto excedido y otro al 80 % exacto | Ambos aparecen con lo que corresponde |
| CA-04 | Tres gastos de montos distintos; tocar el hallazgo | Aparece el mayor y abre su detalle |
| CA-05 | Datos que generen más hallazgos que el máximo | Orden fijo, tope respetado, indicación no solo por color |
| CA-06 | Familia sin movimientos en el mes | Mensaje de vacío |
| CA-07 | Abrir con datos, desconectar y volver a abrir | Hallazgos visibles, cuota sin cambio |
| CA-08 | Tocar el acceso, intentar cambiar de familia, atrás | Chat ligado a la familia, vuelta a la pestaña |
| CA-09 | Backend `fake`, enviar la pregunta y pulsar enviar repetidas veces | Una pregunta, respuesta con cifras |
| CA-10 | Preguntar «¿qué tiempo hace?» | Respuesta sin cifras, cuota −1 |
| CA-11 | Dos preguntas encadenadas; luego conversación de más de 10 turnos | Contexto usado; envío correcto |
| CA-12 | Cuota agotada antes de abrir y durante el envío | Envío bloqueado y aviso con la renovación |
| CA-13 | Backend que responde `503` | Aviso, «Reintentar», cuota sin cambio |
| CA-14 | Modo avión y enviar | Aviso, sin llamada |
| CA-15 | Girar, segundo plano, salir y volver a entrar | Conversación conservada y luego vacía sin confirmación |
| CA-16 | Girar durante la espera | Una sola respuesta |
| CA-17 | Abrir el chat vacío y tocar un ejemplo | Explicación, ejemplos y aviso visibles |
| CA-18 | Cuenta Integrante | Respuesta normal |
| CA-19 | Cerrar sesión con conversación y entrar con otra cuenta | Chat vacío |
| CA-20 | TalkBack en el chat | Respuesta anunciada y legible |
| CA-21 | Dictar con el campo vacío y con texto; intentar dictar durante la espera; dispositivo sin reconocimiento de voz | Texto añadido sin envío ni cuota; bloqueado durante la espera; botón oculto |

## Decisiones pendientes

<!-- Al resolverlas, actualiza las secciones afectadas. Escribe Ninguna cuando
no queden pendientes funcionales ni restricciones por decidir. -->

Ninguna. Resueltas el 2026-12-12 con las propuestas del agente, aceptadas por la persona:

- Umbral de variación por categoría (20 % y 5 % del gasto del mes anterior) y máximo de 5
  hallazgos en orden fijo (RF-02, RF-03).
- Mayor gasto: el movimiento, que abre su detalle (RF-02).
- Cuatro preguntas de ejemplo fijas que se ponen en el campo sin enviarse (RF-11).
- Solo el mes en curso; las cifras del chat no se pueden tocar; el campo no toma el foco al abrir
  (Fuera de alcance; tabla mobile).
- El chat tiene «Dictar» (RF-14).

<!-- ANTES DE SOLICITAR APROBACIÓN
Comprueba que el alcance está acordado, los flujos son coherentes, los puntos
mobile relevantes están cubiertos y cada requisito tiene criterios comprobables.
Resuelve las dudas y los marcadores pendientes. Mantén el diseño técnico en PLAN.md.
-->
