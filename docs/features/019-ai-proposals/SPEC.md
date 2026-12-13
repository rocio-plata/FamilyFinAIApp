# SPEC: Bandeja de propuestas

**Estado:** Aprobada <!-- Borrador | En revisión | Aprobada -->
<!-- 2026-12-13: borrador del agente a partir de la idea elegida por la persona («Bandeja de propuestas»:
propuestas accionables y proyección de cierre de mes). Las reglas numéricas son propuestas del agente y están
listadas en «Decisiones pendientes» hasta que la persona las acepte o cambie.
2026-12-13: la persona acepta P-01 (cálculo en la app), P-03 (descartes recordados), los cuatro tipos de
propuesta y las reglas numéricas P-04, P-06, P-08 y P-09.
2026-12-13: la persona acepta P-02, P-05, P-07 y la lista de fuera de alcance; pasa a revisión.
2026-12-13: aprobada por la persona. -->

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

El chat del Asistente (018) obliga a saber qué preguntar, y «Lo destacado del mes» informa pero no
propone qué hacer. Esta funcionalidad convierte la pestaña «IA» en un lugar que **trae propuestas
concretas que se aplican con un toque**, para cualquier miembro de la familia activa:

- **Registrar un gasto recurrente que falta:** «Netflix ($9.990) suele registrarse cerca del día 5 y
  este mes aún no está. ¿Registrarlo?»
- **Presupuestos del mes:** «Te propongo 6 presupuestos para enero según lo que gastaron los últimos
  3 meses», con la cifra de cada categoría, para crearlos de una vez.
- **Ordenar categorías:** «3 movimientos "Uber" están en Otros y los otros 12 en Transporte. ¿Los
  muevo a Transporte?»
- **Proyección de cierre de mes:** «A este ritmo, Restaurantes superará su presupuesto alrededor del
  día 22», antes de que ocurra.

Nada se aplica sin que la persona lo confirme, y cada propuesta se puede descartar.

## Situación actual

<!-- Comportamiento actual relevante, limitación que queremos resolver y
comportamientos existentes que deben conservarse. No describas la arquitectura. -->

La pestaña «IA» muestra la cuota diaria, «Lo destacado del mes» (018: presupuestos excedidos o
cerca, totales del mes, variaciones por categoría y mayor gasto, calculados en la app sin IA), el
acceso «Preguntar al Asistente» y las sugerencias pendientes; su «+» abre «Escribir con IA».

Lo que la app ya permite y las propuestas reutilizan:

- Crear un movimiento con el formulario de la 007, también con datos ya puestos (dashboard y
  sugerencias de IA).
- Cambiar la categoría y la etiqueta de un movimiento (`PATCH …/items/:id/category`).
- Crear presupuestos de un mes uno por uno (`POST …/budgets`); los meses editables son el en curso y
  los 12 siguientes (013). No hay operación para crear varios a la vez.
- Leer los movimientos de varios meses (Reportes descarga hasta 12) y los presupuestos de un mes.

El backend no ofrece propuestas, recurrentes ni proyecciones, y no se necesita: todo se puede
calcular en la app con datos que ya descarga (P-01).

Se conserva todo lo de la pestaña «IA», «Escribir con IA» y el Asistente.

## Dentro del alcance

<!-- Requisitos concretos, con identificadores estables para vincularlos a
criterios, decisiones del plan y tareas. -->

**La bandeja**

- **RF-01:** La pestaña «IA» muestra una sección «Propuestas» con las propuestas vigentes de la
  familia activa, calculadas en el dispositivo con los movimientos, categorías, medios de pago y
  presupuestos que la app ya tiene (también desde la copia local), sin llamar a la IA ni gastar
  cuota. Se ubica entre «Lo destacado del mes» y «Preguntar al Asistente» (P-02).
- **RF-02:** Cada propuesta se muestra como una tarjeta con una frase que explica qué se detectó y
  por qué, una acción principal («Registrar», «Revisar y crear», «Mover») y «Descartar».
- **RF-03:** Orden de las tarjetas: recurrentes que faltan (por día habitual, del más antiguo al más
  reciente), presupuestos del mes y ordenar categorías (de más a menos movimientos afectados). Se
  muestran todas las vigentes (P-07).
- **RF-04:** Sin propuestas vigentes, la sección lo dice («No hay propuestas por ahora») en vez de
  desaparecer. Si los datos son de la copia local con más de 24 h, se indica como en el resto de la
  app.
- **RF-05:** «Descartar» quita la tarjeta al instante y la app la recuerda en el dispositivo para
  esa persona y esa familia: la misma propuesta no vuelve a aparecer, pero una propuesta nueva (otro
  mes, otro concepto) sí (P-03).
- **RF-06:** Cuando la persona aplica una propuesta y los datos cambian, la propuesta deja de estar
  vigente y desaparece sola; si se aplicó solo en parte, se muestra lo que falta.

**Recurrente que falta**

- **RF-07:** Se propone registrar un gasto recurrente cuando un mismo concepto (sin distinguir
  mayúsculas, tildes ni espacios sobrantes) de la misma categoría de gasto se registró en cada uno
  de los 3 meses completos anteriores, con montos que no varían más de un 10 % respecto al más
  reciente, y este mes aún no está registrado habiendo pasado 3 días de su día habitual (el más
  tardío de esos 3 meses) (P-04).
- **RF-08:** La tarjeta dice el concepto, el último monto y el día habitual. «Registrar» abre el
  formulario de alta con el concepto, la categoría, la etiqueta, el medio de pago y el monto del
  último registro, y la fecha de hoy; la persona revisa y guarda. Si la categoría, la etiqueta o el
  medio de pago están archivados, ese campo queda vacío para elegir otro.

**Presupuestos del mes**

- **RF-09:** Se proponen presupuestos para un mes editable sin ningún presupuesto: el mes en curso
  si no tiene, o el siguiente durante los últimos 7 días del mes en curso (P-05). La propuesta
  incluye cada categoría de gasto activa con gasto en al menos 2 de los 3 meses completos anteriores,
  con un límite igual al promedio de esos 3 meses (un mes sin gasto cuenta como 0) redondeado hacia
  arriba a dos cifras significativas (318.450 → 320.000) (P-06).
- **RF-10:** «Revisar y crear» abre una lista con cada categoría, su límite propuesto (editable, con
  las reglas de monto de Presupuestos) y una casilla para incluirla. «Crear» crea los presupuestos
  marcados y avisa cuántos se crearon. Si alguno falla, se dice cuáles y se pueden reintentar; los ya
  creados se conservan.
- **RF-11:** Si mientras tanto el mes recibió presupuestos (por otro miembro o desde Presupuestos),
  la propuesta deja de estar vigente; al crear, un duplicado se informa y esa categoría se omite.

**Ordenar categorías**

- **RF-12:** Se propone mover movimientos cuando un mismo concepto aparece en al menos 4 movimientos
  de los últimos 3 meses y el mes en curso, al menos el 75 % está en una categoría activa (la
  habitual) y el resto en otra categoría del mismo tipo (P-08).
- **RF-13:** La tarjeta dice el concepto, cuántos movimientos están en otra categoría y cuál es la
  habitual. «Mover» muestra la lista de esos movimientos (día, monto y categoría actual), todos
  marcados, y al confirmar los pasa a la categoría habitual con la etiqueta más usada en ella para
  ese concepto (o sin etiqueta). Si alguno falla, se dice cuántos y se pueden reintentar.

**Proyección de cierre de mes**

- **RF-14:** «Lo destacado del mes» gana un tipo de hallazgo: una categoría con presupuesto en el mes
  en curso que aún no lo superó pero, al ritmo actual, lo superará antes de fin de mes. El ritmo es
  lo gastado hasta hoy dividido por los días transcurridos; solo se calcula desde el día 7 del mes. La
  frase indica el día aproximado en que se superaría y lo que se proyecta gastar (P-02, P-09).
- **RF-15:** La proyección sigue el orden y el máximo de 5 hallazgos de la 018: va después de los
  presupuestos excedidos y cerca. Una categoría que ya está «cerca» no se repite como proyección.

**Comunes**

- **RF-16:** Cualquier miembro (Propietario o Integrante) puede ver y aplicar las propuestas.
- **RF-17:** Las propuestas no usan la IA del backend ni la cuota, y funcionan sin conexión para
  verlas; aplicar requiere conexión, como el resto de cambios de la app.

## Fuera de alcance

<!-- Exclusiones acordadas, no deducidas por el agente. Si no hay exclusiones
adicionales, indícalo tras revisarlo con la persona. -->

- Propuestas de ingresos recurrentes (solo gastos).
- Avisar de cambios de precio de un recurrente o de que dejó de cobrarse.
- Avisos fuera de la app (notificaciones push o del sistema).
- Registrar recurrentes sin pasar por el formulario, o de forma automática.
- Volver a ver las propuestas descartadas.
- Registro en lote desde extractos bancarios: será otra funcionalidad (idea 020).

## Flujo de usuario

<!-- Cómo se inicia, qué hace el usuario y qué resultado obtiene.
Incluye pantallas afectadas, navegación y alternativas relevantes. -->

1. La persona abre la pestaña «IA» y ve «Lo destacado del mes» (con la proyección, si la hay) y la
   sección «Propuestas».
2. **Recurrente:** toca «Registrar», se abre el alta con los datos puestos, revisa y guarda; vuelve a
   la pestaña y la tarjeta ya no está.
3. **Presupuestos:** toca «Revisar y crear», ajusta montos o desmarca categorías y toca «Crear»; vuelve
   a la pestaña con el aviso de cuántos se crearon.
4. **Ordenar categorías:** toca «Mover», revisa la lista y confirma; los movimientos cambian de
   categoría y la tarjeta desaparece.
5. En cualquier tarjeta puede tocar «Descartar» y no vuelve a verla.

Alternativas: sin conexión, con un fallo parcial o si otro miembro ya resolvió lo propuesto (ver la
tabla siguiente).

## Datos y reglas de negocio

<!-- Información que necesita el usuario, campos obligatorios, validaciones,
límites y reglas como duplicados u orden de presentación. Describe significado
y comportamiento, sin diseñar tablas, DTO, DAO ni almacenamiento. -->

- **Meses usados:** el mes en curso (según el reloj y la zona del dispositivo) y los 3 meses
  completos anteriores. Si alguno no está disponible (ni copia ni backend), no se calculan las
  propuestas que lo necesitan; las demás sí.
- **Concepto igual:** se comparan los conceptos sin distinguir mayúsculas, tildes ni espacios
  sobrantes; nada más (no se agrupan conceptos parecidos).
- **Moneda:** solo se usan movimientos en la moneda de la familia; los de otra moneda se ignoran en
  los cálculos.
- **Categorías archivadas:** nunca son destino de una propuesta (ni presupuesto ni «mover a»).
- **Descartes:** se recuerdan en el dispositivo por persona y familia, sin datos financieros (solo
  qué propuesta fue), excluidos de las copias de seguridad, y se borran al cerrar sesión, al perder
  la familia y a los 6 meses (P-03).
- **Aplicar:** una sola operación a la vez; pulsaciones repetidas no duplican cambios.
- **Proyección:** proyectado = lo gastado hasta hoy × días del mes ÷ días transcurridos (hoy incluido);
  sin decimales en el dinero (entero en la unidad menor, redondeo hacia arriba).

## Comportamiento mobile y casos alternativos

<!-- Adapta la tabla usando MOBILE_GUIDELINES.md. Añade escenarios relevantes.
Marca No aplica con su motivo cuando corresponda. No presupongas soporte offline
ni conservación de todo el estado. Expresa resultados, no mecanismos técnicos. -->

| Situación | Comportamiento esperado |
| --- | --- |
| Carga o acción en curso | Las propuestas se calculan con lo ya cargado y se actualizan al llegar datos; mientras faltan los meses anteriores, la sección indica que está cargando. Al aplicar, la acción muestra su indicador y no admite otra hasta terminar. |
| Sin datos | «No hay propuestas por ahora» (RF-04). |
| Entrada inválida | En la revisión de presupuestos, un límite vacío, 0 o inválido marca su campo y no se puede crear con él marcado. |
| Error o espera excesiva | Fallo al crear presupuestos o mover movimientos: se informa cuántos fallaron, lo aplicado se conserva y se ofrece «Reintentar» solo con lo que falta. Rechazo por rol o membresía: se avisa y se vuelve a consultar la cabecera, como el resto de la app. |
| Sin conexión o conexión interrumpida | Las propuestas se ven con la copia local. Aplicar sin conexión avisa y no cambia nada; un corte a mitad de una aplicación múltiple se trata como fallo parcial. |
| Cancelar o volver atrás | En la revisión de presupuestos o de movimientos, atrás vuelve a la pestaña sin aplicar nada; con montos cambiados pide confirmar el descarte. En el alta de un recurrente se aplica el descarte con confirmación del formulario de la 007. |
| Pasar a segundo plano y regresar | Al volver se recalculan las propuestas (cambia el día o los datos); una aplicación en curso continúa y su resultado se ve al volver. |
| Recrear la pantalla | Se conservan las revisiones abiertas con sus montos y casillas, y la posición de la pestaña. |
| Reabrir después de terminarse el proceso | Se vuelve a Inicio; los descartes se conservan; una revisión abierta se pierde. |
| Otro miembro resuelve lo propuesto | Al actualizarse los datos, la propuesta deja de estar vigente (RF-06, RF-11); si ya estaba aplicándose, el backend rechaza el duplicado y se informa. |
| Cambiar de familia o perderla | Las propuestas siguen a la familia activa; con una revisión abierta no se puede cambiar de familia y, si la familia desaparece, se cierra como las demás rutas ligadas a una familia. |
| Pantallas y texto grande | Tarjetas y listas se ajustan en varias líneas; con fuente máxima las acciones siguen visibles. |
| Accesibilidad | Cada tarjeta se lee como una unidad con su frase y sus acciones; las casillas y montos de la revisión tienen etiquetas con el nombre de la categoría; el resultado de aplicar se anuncia; nada se comunica solo con color; áreas táctiles de al menos 48 dp. |
| Privacidad | Nada sale del dispositivo para calcular las propuestas. Los descartes no guardan montos ni conceptos legibles (P-03). |
| Rendimiento | El cálculo con 4 meses de movimientos no bloquea la interfaz. |

**Puntos de la guía no aplicables y motivo:** permisos (no se pide ninguno); trabajo en segundo
plano (no hay tareas fuera de la pantalla); idiomas (la app está en español).

## Restricciones del pedido

<!-- Condiciones ya impuestas: compatibilidad, límites de alcance, requisitos
de accesibilidad o rendimiento medibles, o una tecnología expresamente exigida.
Ejemplo: Usar Room puede ser una restricción; el diseño de entidades va en PLAN.md.
No conviertas una preferencia del agente en una restricción. -->

- Nada se aplica sin la confirmación de la persona (regla de la app para todo lo que propone la IA).
- La app no contiene claves ni llamadas a proveedores de IA.
- Sin dependencias nuevas salvo necesidad justificada en el PLAN.

## Criterios de aceptación

<!-- Resultados observables que permitan decidir si se cumple cada requisito.
Incluye los casos alternativos acordados. No uses Funciona correctamente.
Repite el formato según sea necesario. -->

- **CA-01 · RF-01, RF-17:** Dada la copia local con datos que generan propuestas y sin conexión,
  cuando abro la pestaña «IA», entonces veo la sección «Propuestas» con sus tarjetas y la cuota no
  cambia.
- **CA-02 · RF-07, RF-08:** Dado «Netflix» de $9.990 registrado el día 5 de cada uno de los 3 meses
  anteriores y no este mes, cuando hoy es día 9 o más, entonces veo su tarjeta; al tocar «Registrar»
  se abre el alta con concepto, categoría, medio de pago, monto y fecha de hoy, y al guardar la
  tarjeta desaparece.
- **CA-03 · RF-07:** Dado un concepto presente solo en 2 de los 3 meses, o con un monto que varía más
  del 10 %, o ya registrado este mes, entonces no hay tarjeta de recurrente.
- **CA-04 · RF-09, RF-10:** Dado el mes en curso sin presupuestos y gasto en 3 categorías en los meses
  anteriores, cuando toco «Revisar y crear», cambio un monto, desmarco una categoría y toco «Crear»,
  entonces se crean solo las marcadas con los montos mostrados y veo cuántas se crearon en
  Presupuestos.
- **CA-05 · RF-09:** Dados los 3 meses anteriores con gastos de 300.000, 310.000 y 345.000 en una
  categoría, entonces su límite propuesto es 320.000; y una categoría con gasto en un solo mes no se
  propone.
- **CA-06 · RF-10, RF-11:** Si un presupuesto falla al crearse (por ejemplo, otro miembro ya lo creó),
  entonces se informa cuál, los demás quedan creados y «Reintentar» solo intenta lo que falta.
- **CA-07 · RF-12, RF-13:** Dados 12 movimientos «Uber» en Transporte y 3 en Otros, cuando toco
  «Mover» y confirmo, entonces los 3 pasan a Transporte y la tarjeta desaparece.
- **CA-08 · RF-12:** Dado un concepto repartido 60/40 entre dos categorías, o con la habitual
  archivada, entonces no hay tarjeta de ordenar categorías.
- **CA-09 · RF-05:** Cuando descarto una tarjeta, entonces desaparece y no vuelve tras cerrar y abrir
  la app; y la propuesta del mismo tipo para otro mes u otro concepto sí aparece.
- **CA-10 · RF-14, RF-15:** Dado el día 10 de un mes de 30 días con 60.000 gastados de un presupuesto
  de 150.000, entonces «Lo destacado» muestra que se superaría alrededor del día 25 con 180.000
  proyectados; el día 5 no se muestra; y una categoría ya «cerca» no aparece también como proyección.
- **CA-11 · RF-04:** Dada una familia sin datos que generen propuestas, entonces veo «No hay
  propuestas por ahora».
- **CA-12 · RF-17:** Sin conexión, cuando intento crear presupuestos o mover movimientos, entonces veo
  el aviso y nada cambia.
- **CA-13 · RF-16:** Siendo Integrante, entonces veo y aplico las mismas propuestas que un
  Propietario.
- **CA-14 · Ciclo de vida:** Con la revisión de presupuestos abierta y montos cambiados, cuando giro
  la pantalla, entonces se conservan; y atrás pide confirmar el descarte.
- **CA-15 · Accesibilidad:** Con TalkBack, cada tarjeta se lee con su frase y acciones y el resultado
  de aplicar se anuncia.

## Cómo se comprueba el comportamiento

<!-- Una fila por criterio: escenario y resultado que debemos comprobar.
La selección de tests, herramientas, comandos y evidencias se desarrolla en PLAN.md.
No marques los criterios como superados durante la especificación. -->

| Criterio | Condiciones y pasos | Resultado esperado |
| --- | --- | --- |
| CA-01 | Cargar datos, activar modo avión, abrir «IA» | Tarjetas visibles, cuota sin cambio |
| CA-02 | Tres meses con el recurrente, hoy después del día habitual + 3; registrar | Tarjeta, alta prellenada, tarjeta desaparece |
| CA-03 | Variantes: 2 de 3 meses, monto +15 %, ya registrado | Sin tarjeta |
| CA-04 | Mes sin presupuestos; editar, desmarcar y crear | Solo las marcadas, con sus montos |
| CA-05 | Gastos 300.000 / 310.000 / 345.000; otra categoría con un solo mes | 320.000; la otra no aparece |
| CA-06 | Crear un presupuesto desde otra cuenta antes de confirmar | Fallo informado, resto creado, reintento parcial |
| CA-07 | 12 «Uber» en Transporte y 3 en Otros; mover | Los 3 en Transporte |
| CA-08 | Reparto 60/40; habitual archivada | Sin tarjeta |
| CA-09 | Descartar, matar el proceso y reabrir; otro mes | No vuelve; la nueva sí aparece |
| CA-10 | Reloj en día 10 y día 5 con los montos indicados | Proyección solo el día 10 y sin repetir «cerca» |
| CA-11 | Familia nueva | Mensaje de vacío |
| CA-12 | Modo avión y aplicar | Aviso, sin cambios |
| CA-13 | Cuenta Integrante | Mismas propuestas y acciones |
| CA-14 | Girar con la revisión abierta; atrás | Estado conservado; confirmación de descarte |
| CA-15 | TalkBack en la sección y al aplicar | Lectura y anuncio correctos |

## Decisiones pendientes

<!-- Al resolverlas, actualiza las secciones afectadas. Escribe Ninguna cuando
no queden pendientes funcionales ni restricciones por decidir. -->

Ninguna. Resueltas el 2026-12-13 por la persona:

- **P-01 · Cálculo en la app, sin IA:** las propuestas se calculan en el dispositivo con reglas fijas
  (como «Lo destacado», D-02 de la 018): sin cuota, se ven sin conexión y no dependen del backend.
  Agrupar conceptos parecidos con IA queda para más adelante.
- **P-03 · Descartar:** se recuerda en el dispositivo por persona y familia, sin poder deshacerlo y
  con caducidad de 6 meses.
- **Tipos de propuesta:** los cuatro (recurrente que falta, presupuestos del mes, ordenar categorías
  y proyección de cierre).
- **P-04 · Regla de recurrente:** 3 meses completos seguidos, monto ±10 % y 3 días de margen tras el
  día habitual; solo gastos.
- **P-06 · Límite propuesto:** promedio de 3 meses (sin gasto = 0), categorías con gasto en al menos 2
  de ellos, redondeo hacia arriba a dos cifras significativas.
- **P-08 · Regla de ordenar categorías:** al menos 4 movimientos del concepto en 4 meses y 75 % en la
  habitual.
- **P-09 · Proyección:** ritmo lineal desde el día 7.
- **P-02 · Ubicación:** «Propuestas» entre «Lo destacado» y «Preguntar al Asistente»; la proyección va
  dentro de «Lo destacado» (es información, no una acción).
- **P-05 · Cuándo proponer presupuestos:** el mes en curso si está vacío y el siguiente en los
  últimos 7 días del mes.
- **P-07 · Cantidad:** se muestran todas las propuestas vigentes (se espera que sean pocas).
- **Fuera de alcance:** aceptada la lista (ingresos recurrentes, cambios de precio, avisos push,
  registro automático y ver descartadas).

<!-- ANTES DE SOLICITAR APROBACIÓN
Comprueba que el alcance está acordado, los flujos son coherentes, los puntos
mobile relevantes están cubiertos y cada requisito tiene criterios comprobables.
Resuelve las dudas y los marcadores pendientes. Mantén el diseño técnico en PLAN.md.
-->
