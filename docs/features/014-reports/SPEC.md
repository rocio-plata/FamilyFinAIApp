# SPEC: Reportes

**Estado:** Aprobada (2026-12-04) <!-- Borrador | En revisión | Aprobada -->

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

Las familias que registran sus movimientos quieren entender en qué se va (o de
dónde llega) su dinero y cómo cambia con el tiempo. La pestaña «Reportes» permite
desglosar los montos de un mes por categoría, etiqueta o medio de pago, acotarlos
con filtros, llegar a los movimientos que componen cada monto y compararlos con
otros meses para reconocer tendencias.

## Situación actual

<!-- Comportamiento actual relevante, limitación que queremos resolver y
comportamientos existentes que deben conservarse. No describas la arquitectura. -->

La pestaña «Reportes» solo muestra su título (001). Inicio (008) ya muestra, para
un mes, los totales, el reparto por categoría con gráfico, la variación contra el
mes anterior y los montos por medio de pago, pero sin filtros, sin detalle por
etiqueta, sin llegar a los movimientos ni ver varios meses. «Movimientos» (007)
lista un mes y solo filtra por tipo. El backend tiene endpoints de Reporting
(`docs/backend/api-contract.md` §3.6) que la app no usa. Inicio, «Movimientos» y
«Presupuestos» conservan su comportamiento y su propio mes.

## Dentro del alcance

<!-- Requisitos concretos, con identificadores estables para vincularlos a
criterios, decisiones del plan y tareas. -->

- **RF-01:** «Reportes» muestra, para la familia activa, un mes y un tipo (gastos o
  ingresos), el total y su desglose en montos con su porcentaje del total. Se abre
  en el mes en curso y en gastos.
- **RF-02:** Elegir el mes: el en curso o cualquiera pasado, independiente del mes
  de Inicio, «Movimientos» y «Presupuestos».
- **RF-03:** Agrupar el desglose por Categoría, Etiqueta o Medio de pago.
- **RF-04:** Filtrar por categorías, etiquetas y medios de pago, eligiendo varios
  valores en cada filtro, ver cuáles están activos y quitarlos.
- **RF-05:** Al tocar un monto (el total o el de un grupo), ver los movimientos que
  lo componen y, desde ellos, abrir el detalle de un movimiento.
- **RF-06:** Comparar el mes elegido con otro mes a elección: el total y cada grupo
  muestran ambos montos, la diferencia y la variación porcentual.
- **RF-07:** Gráfico mes a mes de lo filtrado, de los 6 o 12 meses que terminan en
  el mes elegido.

## Fuera de alcance

<!-- Exclusiones acordadas, no deducidas por el agente. Si no hay exclusiones
adicionales, indícalo tras revisarlo con la persona. -->

Acordado el 2026-12-04:

- Ver un año completo o un rango de meses como periodo del desglose.
- Rangos de tendencia distintos de 6 y 12 meses.
- Comparar contra el promedio de meses previos.
- Mezclar gastos e ingresos en una misma vista, y el balance.

Confirmado al aprobar:

- Exportar o compartir reportes (PDF, CSV, imagen).
- Filtrar por persona que registró, monto o texto.
- Guardar filtros como reportes favoritos.
- Textos de análisis o conclusiones con IA.
- Cambiar Inicio.

## Flujo de usuario

<!-- Cómo se inicia, qué hace el usuario y qué resultado obtiene.
Incluye pantallas afectadas, navegación y alternativas relevantes. -->

1. La persona abre la pestaña «Reportes» y ve los gastos del mes en curso
   agrupados por categoría.
2. Cambia mes, tipo, agrupación o filtros y los montos, la comparación y el gráfico
   se recalculan.
3. Toca un monto y ve sus movimientos; toca uno para abrir su detalle. Atrás vuelve
   a la lista y de ahí al reporte, tal como estaba.
4. Elige otro mes con el que comparar para ver qué subió y qué bajó.
5. Consulta el gráfico de 6 o 12 meses para reconocer la tendencia de lo filtrado.

## Datos y reglas de negocio

<!-- Información que necesita el usuario, campos obligatorios, validaciones,
límites y reglas como duplicados u orden de presentación. Describe significado
y comportamiento, sin diseñar tablas, DTO, DAO ni almacenamiento. -->

- Las cifras se calculan en la app con los movimientos, así que coinciden con
  «Movimientos» e Inicio y reflejan al instante altas, ediciones y eliminaciones.
- Cualquier miembro ve los reportes, con los movimientos de toda la familia.
- Dinero como entero en la unidad menor, en la moneda de los movimientos. Montos de
  distintas monedas no se suman ni comparan: se informa.
- Filtros: dentro de un mismo filtro basta coincidir con uno de los valores; entre
  filtros deben cumplirse todos. Sin valores elegidos, el filtro no acota.
- Se puede filtrar y agrupar «Sin etiqueta» y «Sin medio de pago».
- Las etiquetas pertenecen a una categoría: cada una se identifica junto a la suya
  y, con categorías elegidas, el filtro solo ofrece las de ellas.
- Categorías, etiquetas y medios archivados aparecen, marcados como tales, si
  tienen montos en el mes elegido, en el comparado o en el gráfico.
- Al cambiar de tipo se quitan los filtros de categoría y etiqueta (dependen del
  tipo); el de medio de pago se conserva.
- Se muestran los grupos con monto en el mes elegido o en el comparado, para que
  también se vea lo que desapareció. Orden: monto del mes elegido, de mayor a menor;
  a igualdad, por nombre.
- Comparación: por defecto con el mes anterior; se puede elegir cualquier otro mes
  no futuro distinto del elegido. Los filtros se aplican igual a ambos.
- Si uno de los dos meses es el en curso, se comparan del día 1 al día de hoy en los
  dos y se indica; si no, meses completos (misma regla que Inicio). Los montos del
  desglose siguen siendo los del mes completo elegido.
- Si el monto comparado es 0 no hay porcentaje: se indica que antes no hubo.
- Colores como en Inicio: favorable (gasta menos o ingresa más), desfavorable o sin
  cambio, siempre acompañados de texto o icono.
- Gráfico: un total por mes con el tipo y los filtros activos; no depende de la
  agrupación ni del mes comparado. Un mes sin movimientos vale 0; un mes sin datos
  disponibles se señala como tal, no como 0. El mes en curso se marca como parcial.
  Cada valor se puede consultar en forma de texto.

## Comportamiento mobile y casos alternativos

<!-- Adapta la tabla usando MOBILE_GUIDELINES.md. Añade escenarios relevantes.
Marca No aplica con su motivo cuando corresponda. No presupongas soporte offline
ni conservación de todo el estado. Expresa resultados, no mecanismos técnicos. -->

| Situación | Comportamiento esperado |
| --- | --- |
| Carga o acción en curso | Indicador la primera vez; al refrescar se conserva lo visible. El desglose no espera a que el gráfico tenga todos sus meses. |
| Sin datos | Mes sin movimientos del tipo: mensaje y total 0; la comparación y el gráfico siguen disponibles. Filtros sin coincidencias: se indica y se ofrece quitarlos. |
| Entrada inválida | No aplica: todo se elige de opciones válidas. |
| Error o espera excesiva | Error con «Reintentar». Si falla solo el mes comparado o parte del gráfico, el resto se ve y se señala lo que falta. |
| Sin conexión o conexión interrumpida | Se usan las copias guardadas de cada mes, con las mismas reglas de antigüedad que el resto de la app; lo no descargado se indica con «Reintentar». |
| Cancelar o volver atrás | Atrás cierra el selector de filtros, el detalle o la lista de movimientos, en ese orden de apertura. |
| Pasar a segundo plano y regresar | Se refresca y se conservan mes, tipo, agrupación, filtros, comparación y rango. |
| Recrear la pantalla | Se conserva lo anterior, además de lo abierto y el desplazamiento. |
| Reabrir después de terminarse el proceso | Se vuelve a Inicio; Reportes empieza con sus valores por defecto. |
| Cambiar de pestaña | La selección de Reportes se conserva mientras la app siga abierta. |
| Cambio de familia, de usuario o fin de sesión | Reportes empieza de nuevo y no muestra datos de otra familia o usuario. |
| Un filtro deja de existir | Si se elimina el valor filtrado, se quita del filtro. |
| Movimiento cambiado desde el detalle | La lista y los montos se actualizan; si ya no cumple los filtros o el mes, sale de la lista. |
| Accesibilidad | Cada monto se anuncia con su grupo, porcentaje y variación; el gráfico tiene equivalente en texto; áreas de 48 dp; fuente grande sin texto cortado. |
| Rendimiento y uso de datos | La interfaz no se bloquea al reunir 12 meses ni al cambiar filtros. |
| Idiomas y formatos | Montos, porcentajes y meses con la configuración regional del dispositivo. |

**Puntos de la guía no aplicables y motivo:** permisos del dispositivo y trabajo en
segundo plano (no hay avisos ni tareas fuera de la app abierta); formularios (solo
consulta).

## Restricciones del pedido

<!-- Condiciones ya impuestas: compatibilidad, límites de alcance, requisitos
de accesibilidad o rendimiento medibles, o una tecnología expresamente exigida.
Ejemplo: Usar Room puede ser una restricción; el diseño de entidades va en PLAN.md.
No conviertas una preferencia del agente en una restricción. -->

- Las cifras se calculan en la app, no con los endpoints de Reporting (decidido el
  2026-12-04).
- Dinero como entero en la unidad menor, nunca `Double` (`AGENTS.md`).

## Criterios de aceptación

<!-- Resultados observables que permitan decidir si se cumple cada requisito.
Incluye los casos alternativos acordados. No uses Funciona correctamente.
Repite el formato según sea necesario. -->

- **CA-01 · RF-01:** Dado un mes con movimientos, al abrir «Reportes» se ven los gastos del mes en curso por categoría, con total y porcentajes que coinciden con «Movimientos»; al elegir ingresos, lo mismo para ingresos.
- **CA-02 · RF-02:** Al cambiar de mes se ve ese mes, no se puede pasar del actual y no cambia el mes de las otras pestañas.
- **CA-03 · RF-03:** Al agrupar por categoría, etiqueta o medio de pago, la suma de los grupos es igual al total, incluidos «Sin etiqueta» y «Sin medio de pago».
- **CA-04 · RF-04:** Con dos categorías y un medio de pago elegidos, total y grupos cuentan solo los movimientos de cualquiera de esas categorías pagados con ese medio; al quitar los filtros se recupera todo.
- **CA-05 · RF-05:** Al tocar un monto se listan exactamente los movimientos que lo suman; desde uno se abre su detalle y atrás recupera lista y reporte.
- **CA-06 · RF-06:** Al comparar con otro mes, total y grupos muestran ambos montos, diferencia y porcentaje, incluidos los grupos que solo existen en uno; con base 0 no hay porcentaje.
- **CA-07 · RF-06:** Si interviene el mes en curso, ambos meses se comparan del día 1 a hoy y se indica.
- **CA-08 · RF-07:** El gráfico muestra 6 o 12 meses hasta el elegido, con valores iguales a los de «Movimientos» filtrados, y cada valor se puede leer como texto.
- **CA-09 · Actualización:** Al editar o eliminar un movimiento, desglose, lista, comparación y gráfico quedan consistentes.
- **CA-10 · Sin conexión:** Se ven las copias disponibles; los meses sin datos se señalan y no aparecen como 0.
- **CA-11 · Estado:** Tras rotar o recrear la pantalla se conserva la selección; al cambiar de familia se reinicia.
- **CA-12 · Accesibilidad:** Con TalkBack y fuente máxima, filtros, montos, variaciones y gráfico se anuncian completos y nada se corta.

## Cómo se comprueba el comportamiento

<!-- Una fila por criterio: escenario y resultado que debemos comprobar.
La selección de tests, herramientas, comandos y evidencias se desarrolla en PLAN.md.
No marques los criterios como superados durante la especificación. -->

| Criterio | Condiciones y pasos | Resultado esperado |
| --- | --- | --- |
| CA-01 | Abrir con gastos e ingresos del mes; sumar contra «Movimientos» | Coinciden |
| CA-02 | Navegar a meses pasados y cambiar de pestaña | Límite y meses independientes |
| CA-03 | Datos con y sin etiqueta; cambiar la agrupación | La suma siempre es el total |
| CA-04 | Combinar filtros y quitarlos | Según el criterio |
| CA-05 | Tocar total y grupos con filtros activos | Lista exacta y regreso correcto |
| CA-06 | Meses con grupos comunes y exclusivos | Valores, diferencias y porcentajes correctos |
| CA-07 | Comparar el mes en curso con uno pasado con gastos después del día de hoy | No cuentan en la comparación |
| CA-08 | Alternar 6 y 12 meses con filtros y meses vacíos | Valores correctos, vacíos en 0 |
| CA-09 | Editar monto, categoría y fecha y eliminar desde la lista | Todo consistente |
| CA-10 | Cortar la red con meses guardados y sin guardar | Según el criterio |
| CA-11 | Rotar y cambiar de familia | Según el criterio |
| CA-12 | TalkBack y fuente máxima | Según el criterio |

## Decisiones pendientes

<!-- Al resolverlas, actualiza las secciones afectadas. Escribe Ninguna cuando
no queden pendientes funcionales ni restricciones por decidir. -->

Ninguna.

Resueltas el 2026-12-04: desglose agrupable y filtrable con varios valores por
filtro; periodo de un mes; gastos o ingresos; comparación con un mes a elección y
gráfico de 6 o 12 meses; cálculo en la app. Al aprobar se confirmaron las exclusiones,
el orden por monto, el mes anterior como comparación inicial, la comparación del día 1
a hoy con el mes en curso y los filtros que se quitan al cambiar de tipo.

<!-- ANTES DE SOLICITAR APROBACIÓN
Comprueba que el alcance está acordado, los flujos son coherentes, los puntos
mobile relevantes están cubiertos y cada requisito tiene criterios comprobables.
Resuelve las dudas y los marcadores pendientes. Mantén el diseño técnico en PLAN.md.
-->
