# SPEC: Transferencias entre familias

**Estado:** Aprobada <!-- Borrador | En revisión | Aprobada -->
<!-- 2026-12-25: borrador del agente a partir del pedido de la persona. Ese día la persona decide D-01 a D-04
(ver «Datos y reglas de negocio»). Las P-xx son propuestas del agente, pendientes de su aceptación.
2026-12-26: la persona pide que también se pueda registrar con texto y voz desde la pestaña «IA» y que se propongan
las transferencias frecuentes (D-05: RF-13 a RF-20). Cambian RF-01, RF-02, RF-08, P-02, P-03 y P-06.
2026-12-26: la persona aprueba la SPEC con las propuestas P-01 a P-10. -->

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

Una persona que pertenece a dos o más familias a veces mueve dinero de una a otra (por ejemplo, de «Personal» a
«Casa»). Podrá registrarlo **una sola vez**: la app crea un gasto en la familia de la que sale el dinero y un
ingreso en la que lo recibe, unidos entre sí para que nunca queden descuadrados. Podrá hacerlo a mano, escribiendo o
dictando en «Escribir con IA», o aceptando la propuesta de una transferencia que suele repetir cada mes.

La app solo registra el movimiento: no mueve dinero real ni se conecta con ningún banco.

## Situación actual

<!-- Comportamiento actual relevante, limitación que queremos resolver y
comportamientos existentes que deben conservarse. No describas la arquitectura. -->

Cada movimiento pertenece a una sola familia. Para reflejar un traspaso hay que registrar un gasto en una familia,
cambiar de familia activa y registrar un ingreso en la otra. Nada los relaciona: si se corrige o se borra uno, el
otro queda como estaba, y quien ve el ingreso no sabe de dónde viene.

«Escribir con IA» (015, 016) solo propone gastos o ingresos de la familia activa, y la bandeja de propuestas (019)
solo detecta gastos recurrentes de una familia.

Debe conservarse: el alta, la edición y la eliminación de gastos e ingresos normales (007), con cualquier miembro
pudiendo gestionarlos; los cálculos de Inicio, Presupuestos, Reportes y Asistente; y la familia activa elegida en
la cabecera.

## Dentro del alcance

<!-- Requisitos concretos, con identificadores estables para vincularlos a
criterios, decisiones del plan y tareas. -->

**Alta**

- **RF-01:** En «Nuevo movimiento», el selector de tipo ofrece «Transferencia» además de «Gasto» e «Ingreso», solo
  si la persona pertenece a dos o más familias (P-01). También al revisar una sugerencia de texto o voz. No aparece al
  editar un movimiento, al revisar un recibo ni al registrar un gasto recurrente propuesto.
- **RF-02:** Una de las dos familias es siempre la activa: de entrada es el origen, y «Invertir» la convierte en el
  destino (P-02). La otra se elige entre las demás familias de la persona. Las que tienen otra moneda se muestran
  deshabilitadas, con el motivo.
- **RF-03:** El formulario pide, una vez para las dos partes: monto (con las sumas y restas de la 007), concepto,
  fecha y observaciones (opcional). Para cada familia pide: categoría (de gasto en el origen y de ingreso en el
  destino), etiqueta opcional y medio de pago.
- **RF-04:** Antes de guardar, el formulario avisa de que los miembros de cada familia verán el nombre de la otra,
  además del concepto y las observaciones.
- **RF-05:** Al guardar se crean el gasto y el ingreso, o ninguno: nunca queda solo una de las partes. Un reintento
  tras un fallo de conexión no crea la transferencia dos veces.

**Consulta**

- **RF-06:** En los listados y en el detalle, cada parte se identifica como transferencia, con «Transferencia a
  <familia>» en el gasto y «Transferencia desde <familia>» en el ingreso. Se muestra a cualquier miembro, pertenezca o no a la otra
  familia, y no se le muestra ningún otro dato de ella.
- **RF-07:** Las dos partes cuentan como un gasto y un ingreso normales en su familia: resumen del mes, Inicio,
  presupuestos, reportes, lo destacado y Asistente.
- **RF-08:** La bandeja de propuestas (019) no trata las transferencias como gastos recurrentes, porque tienen su
  propia propuesta (RF-18), ni propone cambiarlas de categoría (P-03).

**Corrección**

- **RF-09:** Quien pertenece a las dos familias puede editar la transferencia desde cualquiera de sus partes. Los
  cambios de monto, concepto, fecha y observaciones se aplican a las dos; la categoría, la etiqueta y el medio de
  pago se cambian por separado en cada familia. Se aplican todos los cambios o ninguno. No se pueden cambiar las
  familias ni convertirla en un movimiento normal.
- **RF-10:** Quien pertenece a las dos familias puede eliminar la transferencia desde cualquiera de sus partes; la
  confirmación avisa de que se elimina en ambas familias, con sus nombres.
- **RF-11:** Quien pertenece solo a una de las dos ve el movimiento sin poder editarlo ni eliminarlo, con una
  explicación del motivo.
- **RF-12:** Si ya nadie pertenece a las dos familias, cada parte pasa a gestionarse como un movimiento normal de su
  familia y conserva el texto de RF-06 (P-04).

**Texto y voz en «Escribir con IA»**

- **RF-13:** En «Escribir con IA», un texto escrito o dictado que mencione otra familia de la persona («pasé 50 mil a
  Casa», «recibí 50 mil de Casa») produce una sugerencia de transferencia, con el sentido que diga el texto. Si no
  menciona ninguna de sus familias («transferí 20 mil a Juan»), se propone un gasto o ingreso como hasta ahora.
- **RF-14:** La revisión es el formulario de transferencia relleno con lo propuesto: las dos familias, monto,
  concepto, fecha y la categoría y etiqueta de la familia activa. Conserva el badge «Sugerido por IA», el texto
  original y el aviso de confianza baja. Todo se puede corregir, también el tipo, y nada se guarda sin «Confirmar».
- **RF-15:** La categoría y la etiqueta de la otra familia se rellenan con las de la última transferencia de la
  persona entre esas dos familias en el mismo sentido, si siguen activas; si no, quedan vacías (P-07).
- **RF-16:** Si no está claro a qué familia se refiere el texto, o esa familia tiene otra moneda, la otra familia
  queda sin elegir y se explica el motivo.
- **RF-17:** Las sugerencias de transferencia gastan la misma cuota (una cada una) y siguen las reglas de la 015 para
  quedar pendientes, vencer y descartarse. La lista de pendientes las muestra como «Transferencia a <familia>» o
  «Transferencia desde <familia>».

**Transferencias frecuentes en la bandeja de propuestas**

- **RF-18:** Se propone registrar una transferencia cuando otra con el mismo concepto, origen y destino se registró en
  cada uno de los 3 meses completos anteriores, con montos que no varían más de un 10 % del más reciente, y este mes
  no está registrada pasados 3 días de su día habitual. Son las reglas de los gastos recurrentes de la 019 (P-08).
- **RF-19:** La propuesta aparece solo en la familia de origen y solo a quien pertenece a las dos. Dice el concepto,
  el último monto, la familia de destino y el día habitual. No usa la IA ni la cuota.
- **RF-20:** «Registrar» abre el formulario de transferencia con los datos de la última en ambas familias y la fecha
  de hoy; lo archivado queda vacío. No se registra nada sin guardar. «Descartar» funciona como en la 019.

## Fuera de alcance

<!-- Exclusiones acordadas, no deducidas por el agente. Si no hay exclusiones
adicionales, indícalo tras revisarlo con la persona. -->

Acordado:

- Transferencias entre familias con monedas distintas (D-02).

Propuesto por el agente y aceptado por la persona el 2026-12-26 (P-06):

- Mover dinero real o conectarse con bancos.
- Transferencias entre medios de pago de una misma familia.
- Transferencias a una familia a la que la persona no pertenece, o que el destino deba aceptar.
- Unir como transferencia un gasto y un ingreso ya registrados, o separar una transferencia.
- Crear transferencias desde un recibo o desde el chat del Asistente, que solo responde preguntas.
- Transferencias programadas que se registren solas, sin confirmación.
- Proponer con texto o voz una transferencia entre dos familias si ninguna es la activa.
- Notificar a los miembros de la otra familia.
- Un total que excluya las transferencias, o un filtro para verlas aparte.

## Flujo de usuario

<!-- Cómo se inicia, qué hace el usuario y qué resultado obtiene.
Incluye pantallas afectadas, navegación y alternativas relevantes. -->

1. Con «Personal» activa, la persona toca «+» y elige «Transferencia».
2. Elige la familia de destino, «Casa», y escribe el monto, el concepto y la fecha.
3. En «Sale de Personal» elige categoría de gasto y medio de pago; en «Entra en Casa», categoría de ingreso y medio
   de pago.
4. Guarda. Vuelve a donde estaba, ve «Transferencia registrada en Personal y Casa» y el gasto ya aparece. Al cambiar
   a «Casa» ve el ingreso.
5. Corrección: abre cualquiera de las dos partes, toca «Editar» o «Eliminar» y el cambio se aplica en ambas familias.
6. Con texto o voz: en «IA» toca «+», escribe o dicta «pasé 50 mil a Casa para el arriendo», toca «Sugerir», revisa el
   formulario relleno, completa lo que falte y toca «Confirmar».
7. Frecuente: en «IA» ve «Arriendo ($50.000 a Casa) suele registrarse cerca del día 5 y este mes aún no está», toca
   «Registrar», revisa y guarda.

## Datos y reglas de negocio

<!-- Información que necesita el usuario, campos obligatorios, validaciones,
límites y reglas como duplicados u orden de presentación. Describe significado
y comportamiento, sin diseñar tablas, DTO, DAO ni almacenamiento. -->

**Decidido por la persona (2026-12-25)**

- **D-01:** Las dos partes están vinculadas: editar o eliminar afecta a ambas, y solo puede hacerlo quien pertenece
  a las dos familias.
- **D-02:** Solo entre familias con la misma moneda.
- **D-03:** La categoría se elige en cada familia, entre las que ya existen.
- **D-04:** Los miembros de cada familia ven el nombre de la otra.
- **D-05 (2026-12-26):** También se registran con texto o voz desde la pestaña «IA», y se proponen las frecuentes.

**Reglas**

- Origen y destino son familias distintas y la persona pertenece a ambas al guardar. Basta con ser miembro, sea
  Propietario o Integrante, como en los movimientos normales.
- Monto, concepto, observaciones y fecha siguen las reglas de la 007 (monto mayor que cero, concepto de 1 a 100
  caracteres, observaciones hasta 500, sin fecha futura).
- Categoría, etiqueta y medio de pago deben estar activos y ser de su familia. Al editar se conservan los archivados
  mientras no se cambien.
- El medio de pago de cada parte viene propuesto con «Transferencia», que el backend crea en cada familia, si esa
  familia lo tiene activo con ese nombre (sin distinguir mayúsculas). Si no (lo renombró, archivó o eliminó), con el
  último que la persona usó en esa familia y dispositivo, según la 007. Se puede cambiar por otro activo (P-10).
- El medio usado en una transferencia no cambia el que se propone después en un gasto o ingreso normal.
- Las dos partes tienen siempre el mismo monto, moneda, fecha, concepto y observaciones, y las registra la misma
  persona.
- Las dos familias ven quién registró la transferencia, en el listado y en el detalle, como en cualquier movimiento
  (RF-15 de la 007): su nombre, «Tú» si es quien consulta, o «Ex-miembro» en la familia que haya dejado después. El
  rol que muestra el detalle es el que tiene en la familia consultada. Editarla no cambia quién la registró.
- El nombre mostrado es el nombre actual de la otra familia.
- Para reconocer la familia mencionada, el servicio de IA recibe, además de lo que ya recibe hoy, los nombres de las
  demás familias de esa persona, y nada más de ellas: ni miembros, ni movimientos, ni categorías (P-09).
- Una sugerencia pendiente solo la ve quien la pidió (015). Si al revisarla ya no pertenece a la otra familia, esa
  familia queda sin elegir.
- Una familia con movimientos no puede cambiar de moneda (regla vigente del backend), así que las dos partes no
  llegan a tener monedas distintas.

## Comportamiento mobile y casos alternativos

<!-- Adapta la tabla usando MOBILE_GUIDELINES.md. Añade escenarios relevantes.
Marca No aplica con su motivo cuando corresponda. No presupongas soporte offline
ni conservación de todo el estado. Expresa resultados, no mecanismos técnicos. -->

| Situación | Comportamiento esperado |
| --- | --- |
| Carga o acción en curso | Al elegir destino se cargan sus categorías y medios de pago, con indicador en ese bloque. Al guardar o eliminar se muestra progreso y pulsar varias veces no repite la operación. |
| Sin datos | Si todas las demás familias tienen otra moneda, se explica y no se puede guardar. Si a una de las dos familias le faltan categorías activas del tipo necesario o medios de pago activos, se indica cuál y dónde crearlos. |
| Entrada inválida | Al guardar se avisa junto a cada campo que falta o no es válido, indicando de qué familia es, y no se guarda. |
| Error o espera excesiva | Si fallan los datos del destino, error con «Reintentar» en ese bloque. Si falla el guardado, se conserva lo escrito y se puede reintentar sin duplicar. Si una categoría, etiqueta o medio dejó de estar disponible, se informa y se actualizan las opciones. |
| Sin conexión o conexión interrumpida | Crear, editar y eliminar requieren conexión: se informa y se conserva lo escrito. Las transferencias ya descargadas se ven sin conexión, identificadas como tales. |
| Pérdida de acceso a una familia | Si la persona deja de pertenecer a una de las dos mientras crea, edita o elimina, no se aplica nada y se le informa; las familias se actualizan. |
| Transferencia ya eliminada por otra persona | Se informa y se vuelve al listado actualizado, como en la 007. |
| Cancelar o volver atrás | Con cambios sin guardar se pide confirmación; sin cambios se sale directamente. |
| Cambiar el tipo en el alta | Se conservan monto, concepto, fecha y observaciones. Desde «Gasto», la familia activa queda como origen, y desde «Ingreso», como destino; así se conservan su categoría, su etiqueta y su medio de pago. Entre «Gasto» e «Ingreso», como en la 007. |
| Invertir el sentido | Se conservan las familias, los medios de pago y los datos comunes; se quitan las categorías y etiquetas de las dos, porque cambia su tipo. |
| Cambiar la otra familia | Se quitan la categoría, la etiqueta y el medio de pago elegidos para la anterior. |
| Sugerencia por texto o voz | Sin conexión, sin cuota, con texto no reconocible o con el servicio de IA caído: los mismos avisos de la 015 y el texto se conserva. Sin reconocimiento de voz en el dispositivo no aparece «Dictar» (016). |
| Transferencia frecuente sin datos suficientes | Si falta alguno de los 4 meses necesarios, no se propone, como en la 019. |
| Pasar a segundo plano y regresar | Se conservan la pantalla y lo escrito. |
| Recrear la pantalla | Se conservan el destino y todo lo escrito y elegido. |
| Reabrir después de terminarse el proceso | La app abre en Inicio; no se conserva lo no guardado, como en la 007. |
| Accesibilidad y pantallas | Cada bloque se anuncia con el nombre de su familia; una familia deshabilitada se lee con su motivo; la transferencia se distingue con texto, no solo con icono o color. Nombres largos y texto grande no cortan contenido ni ocultan la acción de guardar. |
| Privacidad | Los nombres de familia, montos y conceptos no aparecen en los logs. Lo guardado en el dispositivo se borra con las reglas vigentes al cerrar sesión o perder la familia. |

**Puntos de la guía no aplicables y motivo:** permisos y capacidades del dispositivo (no se usan), trabajo en segundo
plano (no hay tareas diferidas), orientación (solo vertical, definido en la 001).

## Restricciones del pedido

<!-- Condiciones ya impuestas: compatibilidad, límites de alcance, requisitos
de accesibilidad o rendimiento medibles, o una tecnología expresamente exigida.
Ejemplo: Usar Room puede ser una restricción; el diseño de entidades va en PLAN.md.
No conviertas una preferencia del agente en una restricción. -->

- **Necesita cambios en el backend**, que hoy no relaciona movimientos entre sí ni entre familias. Debe crear, editar
  y eliminar las dos partes como una sola operación, comprobar la pertenencia a ambas familias, no duplicar ante un
  reintento e indicar en cada movimiento si es una transferencia, el nombre de la otra familia y si quien consulta
  puede gestionarla. Su contrato se acuerda en PLAN.md.
- **El servicio de sugerencias del backend también cambia:** hoy solo reconoce gastos e ingresos de una familia. Debe
  reconocer transferencias y confirmarlas creando las dos partes, o ninguna, sin duplicar ante un reintento.
- La IA propone y la persona confirma: ninguna transferencia se registra sin revisión (`AGENTS.md`).
- El backend debe impedir que una versión anterior de la app edite o elimine solo una de las partes.
- Los movimientos ya registrados no cambian, y los datos guardados por versiones anteriores de la app siguen siendo
  legibles.
- El dinero se maneja como entero en la unidad menor de la moneda (`AGENTS.md`).

## Criterios de aceptación

<!-- Resultados observables que permitan decidir si se cumple cada requisito.
Incluye los casos alternativos acordados. No uses Funciona correctamente.
Repite el formato según sea necesario. -->

- **CA-01 · RF-01:** Dada una persona con dos familias o más, cuando abre «Nuevo movimiento», entonces puede elegir «Transferencia»; con una sola familia, al editar, al revisar un recibo o al registrar un gasto recurrente propuesto, la opción no aparece.
- **CA-02 · RF-02:** Dado «Personal» activa (CLP) y otras dos familias, «Casa» (CLP) y «Viaje» (USD), cuando elige «Transferencia», entonces el origen es «Personal», puede elegir «Casa», y «Viaje» aparece deshabilitada con el motivo; con «Invertir», «Casa» pasa a ser el origen y «Personal» el destino.
- **CA-03 · RF-03:** Dado el destino «Casa» elegido, cuando rellena el formulario, entonces el origen solo ofrece categorías de gasto y medios activos de «Personal», y el destino solo categorías de ingreso y medios activos de «Casa»; al elegir una categoría en cualquiera de los dos bloques, puede elegir una de sus etiquetas activas o ninguna.
- **CA-04 · RF-03:** Dado el formulario de transferencia con un campo obligatorio vacío en cualquiera de las dos familias, cuando intenta guardar, entonces no se guarda nada y ve el aviso junto al campo, indicando su familia.
- **CA-05 · RF-04:** Dado un destino elegido, cuando mira el formulario antes de guardar, entonces ve el aviso de que cada familia verá el nombre de la otra, el concepto y las observaciones.
- **CA-06 · RF-05:** Dada una transferencia válida de $50.000 de «Personal» a «Casa», cuando guarda, entonces «Personal» tiene un gasto y «Casa» un ingreso, ambos de $50.000 y con la misma fecha y concepto.
- **CA-07 · RF-05:** Dado un fallo al registrar cualquiera de las partes, cuando se produce, entonces ninguna de las dos familias muestra el movimiento y lo escrito se conserva.
- **CA-08 · RF-05:** Dado un guardado cuya respuesta no llegó por la conexión, o pulsaciones repetidas, cuando reintenta, entonces existe una sola transferencia.
- **CA-09 · RF-06:** Dado un miembro que solo pertenece a «Casa», cuando ve el ingreso en el listado y en su detalle, entonces lee «Transferencia desde Personal» y ningún otro dato de «Personal».
- **CA-10 · RF-07:** Dada una transferencia del mes en curso con una categoría que tiene presupuesto en el origen, cuando consulta Inicio, Presupuestos y Reportes de cada familia, entonces suma como gasto en el origen, también en ese presupuesto, y como ingreso en el destino.
- **CA-11 · RF-08:** Dadas transferencias con el mismo concepto en los 3 meses anteriores, cuando abre la pestaña «IA», entonces no se proponen como gasto recurrente ni para cambiar de categoría.
- **CA-12 · RF-09:** Dada una persona de ambas familias, cuando cambia el monto y la fecha desde cualquiera de las partes, entonces las dos partes muestran los nuevos valores; si algo falla, ninguna cambia.
- **CA-13 · RF-09:** Dada una persona de ambas familias, cuando cambia la categoría de una de las partes, entonces la otra parte conserva la suya.
- **CA-14 · RF-10:** Dada una persona de ambas familias, cuando elimina una de las partes y confirma el aviso que nombra las dos familias, entonces el movimiento desaparece de ambas; si cancela, no cambia nada.
- **CA-15 · RF-11:** Dado un miembro de una sola de las dos familias, aunque sea Propietario, cuando abre el detalle, entonces no puede editar ni eliminar y ve el motivo.
- **CA-16 · RF-12:** Dada una transferencia sin ninguna persona que siga en ambas familias, cuando un miembro de «Casa» elimina su parte, entonces desaparece solo de «Casa».
- **CA-17 · Mobile:** Dado el formulario con datos y destino elegidos, cuando se recrea la pantalla o la app vuelve de segundo plano, entonces conserva todo; al salir con cambios pide confirmación.
- **CA-18 · Mobile:** Dado el dispositivo sin conexión, cuando intenta crear, editar o eliminar una transferencia, entonces no se aplica, se le informa y lo escrito se conserva; las ya descargadas se siguen viendo como transferencias.
- **CA-19 · Mobile:** Dada una persona que pierde el acceso a una de las familias con el formulario abierto, cuando guarda, entonces no se registra nada y se le informa.
- **CA-20 · Mobile:** Dado texto grande o lector de pantalla, cuando usa el formulario y el detalle, entonces todo el contenido es accesible y cada bloque se identifica por su familia.
- **CA-21 · RF-06:** Dada una transferencia registrada por Ana, cuando otro miembro de cualquiera de las dos familias ve su parte, entonces lee que la registró Ana, con su rol en esa familia en el detalle; si Ana deja una de las dos, en esa se lee «Ex-miembro» y en la otra sigue su nombre.
- **CA-22 · RF-13, RF-14:** Dado «Personal» activa y otra familia «Casa», cuando la persona escribe o dicta «pasé 50 mil a Casa para el arriendo» y toca «Sugerir», entonces ve la transferencia de «Personal» a «Casa» por $50.000 con el badge y el texto original, y nada se registra hasta «Confirmar».
- **CA-23 · RF-13:** Dado «Personal» activa, cuando el texto es «recibí 50 mil de Casa», entonces propone la transferencia de «Casa» a «Personal».
- **CA-24 · RF-13:** Dado un texto que no menciona ninguna familia de la persona, como «transferí 20 mil a Juan», cuando toca «Sugerir», entonces propone un gasto normal.
- **CA-25 · RF-15:** Dada una transferencia anterior de «Personal» a «Casa», cuando revisa una sugerencia en el mismo sentido, entonces la categoría y la etiqueta de «Casa» vienen rellenas con las de aquella; sin una anterior o si están archivadas, quedan vacías y hay que elegir la categoría.
- **CA-26 · RF-16:** Dado un texto que menciona una familia con otra moneda o de forma ambigua, cuando abre la revisión, entonces la otra familia está sin elegir y se explica por qué.
- **CA-27 · RF-17:** Dada una sugerencia de transferencia, cuando cierra la revisión sin confirmar, entonces se descontó una sugerencia de la cuota y aparece en pendientes como «Transferencia a Casa», desde donde puede retomarla o descartarla.
- **CA-28 · RF-18, RF-19:** Dado «Arriendo» de $50.000 de «Personal» a «Casa» en los 3 meses anteriores, cerca del día 5, y no este mes, cuando es día 9 o más y abre «IA» en «Personal», entonces ve la propuesta; no aparece en «Casa», ni a quien no está en ambas familias, ni si un monto varió más del 10 % o ya está registrada este mes.
- **CA-29 · RF-20:** Dada esa propuesta, cuando toca «Registrar» y guarda, entonces el formulario venía con los datos de la última y la fecha de hoy, se registran las dos partes y la propuesta desaparece; si la descarta, no vuelve ese mes.
- **CA-30 · RF-03:** Dadas dos familias con el medio «Transferencia» activo, cuando abre una transferencia a mano o desde texto o voz, entonces las dos partes lo traen propuesto y puede cambiar cada una por separado; si una familia no lo tiene activo, su parte propone el último usado o queda sin elegir; el siguiente gasto normal propone el mismo medio que antes de la transferencia.

## Cómo se comprueba el comportamiento

<!-- Una fila por criterio: escenario y resultado que debemos comprobar.
La selección de tests, herramientas, comandos y evidencias se desarrolla en PLAN.md.
No marques los criterios como superados durante la especificación. -->

| Criterio | Condiciones y pasos | Resultado esperado |
| --- | --- | --- |
| CA-01 | Cuenta con dos familias y cuenta con una; abrir cada variante del formulario | La opción aparece solo en el primer caso, en el alta manual y en la revisión de texto o voz |
| CA-02 | Tres familias, una en otra moneda; invertir | Opciones, motivo y sentido correctos |
| CA-03 | Categorías y medios distintos en cada familia, algunos archivados | Cada bloque ofrece solo los suyos, activos |
| CA-04 | Guardar dejando vacío cada campo por turno | Aviso en el campo correcto y nada registrado |
| CA-05 | Elegir destino | Aviso visible antes de guardar |
| CA-06 | Guardar y abrir las dos familias | Un gasto y un ingreso iguales en monto, fecha y concepto |
| CA-07 | Provocar un fallo en la segunda parte | Ninguna parte registrada |
| CA-08 | Cortar la conexión tras enviar y reintentar; pulsar dos veces | Una sola transferencia |
| CA-09 | Segunda cuenta que solo está en el destino | Texto de RF-06 y ningún otro dato, tampoco en la respuesta del backend |
| CA-10 | Comparar totales antes y después en ambas familias | Varían exactamente en el monto |
| CA-11 | Tres meses de transferencias iguales | Sin propuestas de gasto recurrente ni de categoría |
| CA-12 | Editar desde el origen y desde el destino; provocar un fallo | Ambas partes iguales siempre |
| CA-13 | Cambiar solo la categoría del destino | La del origen no cambia |
| CA-14 | Eliminar desde cada parte; cancelar | Desaparece de ambas o no cambia nada |
| CA-15 | Segunda cuenta en una sola familia; intentar también la operación directa al backend | Sin acciones en la app y rechazo del backend |
| CA-16 | Sacar de una familia a la única persona común y eliminar una parte | Solo desaparece esa parte |
| CA-17 | Recrear la actividad y pasar a segundo plano con datos escritos | Datos conservados y confirmación al salir |
| CA-18 | Modo avión en cada operación | Aviso, sin cambios y datos descargados visibles |
| CA-19 | Quitar a la persona de una familia desde otra cuenta y guardar | Rechazo informado, sin registros |
| CA-20 | Fuente máxima y TalkBack | Sin cortes y con los bloques identificados |
| CA-21 | Otra cuenta en cada familia; después, quitar de una a quien la registró | Nombre y rol en ambas; «Ex-miembro» solo en la que dejó |
| CA-22 | Escribir y dictar la frase con un proveedor de IA real | Formulario relleno; al confirmar, las dos partes |
| CA-23 | Escribir la frase | Sentido correcto |
| CA-24 | Escribir la frase; repetir con una cuenta de una sola familia | Gasto normal en ambos casos |
| CA-25 | Sugerir con transferencia previa, sin ella y con la categoría archivada | Relleno o vacío según el caso |
| CA-26 | Mencionar «Viaje» (USD) y un nombre que coincida con dos familias | Sin elegir y con motivo |
| CA-27 | Cerrar, retomar, descartar y confirmar dos veces seguidas | Cuota y lista correctas; una sola transferencia |
| CA-28 | Preparar los 3 meses; revisar las dos familias, otra cuenta y cada excepción | Propuesta solo cuando corresponde y cuota sin cambios |
| CA-29 | Registrar una y descartar otra | Dos partes registradas; descarte recordado |
| CA-30 | Con el medio activo en ambas; archivado en una; registrar después un gasto normal | Propuesta correcta en cada caso |

## Decisiones pendientes

<!-- Al resolverlas, actualiza las secciones afectadas. Escribe Ninguna cuando
no queden pendientes funcionales ni restricciones por decidir. -->

Ninguna. La persona aceptó el 2026-12-26 estas propuestas del agente, ya incorporadas al texto:

- **P-01:** A mano se entra por «+» → «Transferencia», como tercer tipo del formulario (RF-01).
- **P-02 (cambiada):** Una de las dos familias es siempre la activa, como origen o, con «Invertir», como destino (RF-02).
- **P-03 (cambiada):** Las transferencias tienen su propia propuesta y no se propone cambiarlas de categoría (RF-08).
- **P-04:** Si ya nadie está en las dos familias, cada parte se gestiona como un movimiento normal. Sin esta regla,
  esos movimientos no se podrían corregir nunca (RF-12).
- **P-05:** El concepto y las observaciones son los mismos en las dos familias (RF-03, RF-04).
- **P-06:** Las exclusiones propuestas en «Fuera de alcance».
- **P-07:** Con texto o voz, la IA solo propone la categoría de la familia activa; la de la otra se toma de la última
  transferencia igual (RF-15).
- **P-08:** «Frecuente» significa lo mismo que en la 019: una vez al mes, 3 meses seguidos, con un monto parecido (RF-18).
- **P-09:** Los nombres de las demás familias de la persona se envían al servicio de IA al usar «Escribir con IA».
- **P-10:** El medio de pago viene propuesto con «Transferencia» en las dos familias y se puede cambiar.

<!-- ANTES DE SOLICITAR APROBACIÓN
Comprueba que el alcance está acordado, los flujos son coherentes, los puntos
mobile relevantes están cubiertos y cada requisito tiene criterios comprobables.
Resuelve las dudas y los marcadores pendientes. Mantén el diseño técnico en PLAN.md.
-->
