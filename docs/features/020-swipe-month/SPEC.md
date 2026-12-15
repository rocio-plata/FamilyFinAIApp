# SPEC: Cambiar de mes deslizando

**Estado:** Aprobada <!-- Borrador | En revisión | Aprobada -->
<!-- 2026-12-15: borrador a partir del pedido de la persona («cuando estoy en inicio o movimientos o cualquier pantalla
que tenga filtro del mes, y le arrastro el dedo hacia un lado, que cambie el selector de mes»). La persona eligió un
deslizamiento corto al soltar (no un carrusel que sigue al dedo) y documentarlo como funcionalidad nueva.
2026-12-15: aprobada por la persona, con la transición también al tocar las flechas y «Mes actual» (RF-08). -->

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

Para mirar otro mes hoy hay que tocar las flechas pequeñas del selector, arriba de la pantalla. Esta funcionalidad
permite a cualquier miembro de la familia **deslizar el dedo hacia un lado** sobre el contenido de las pestañas que
tienen selector de mes para pasar al mes anterior o al siguiente, como quien pasa la página de un calendario. Las
flechas siguen funcionando igual.

## Situación actual

<!-- Comportamiento actual relevante, limitación que queremos resolver y
comportamientos existentes que deben conservarse. No describas la arquitectura. -->

Cuatro pestañas tienen selector de mes, cada una con su propio mes (independiente de las demás):

- **Inicio** (dashboard, 008): flechas anterior y siguiente y «Mes actual»; no deja pasar del mes en curso.
- **Movimientos** (007): flechas anterior y siguiente; no deja pasar del mes en curso. Bajo el selector hay una fila
  de filtros por tipo que se desplaza hacia los lados si no cabe.
- **Presupuestos** (013): flechas y «Mes actual»; deja avanzar hasta 12 meses después del mes en curso.
- **Reportes** (014): flechas y «Mes actual» para el mes elegido, más un segundo selector para el mes comparado; no
  deja pasar del mes en curso. El gráfico mes a mes se desplaza hacia los lados. Al abrir los movimientos de un monto,
  la pestaña muestra esa lista sin selector de mes.

Al cambiar de mes con las flechas, el contenido se reemplaza sin animación (RF-08 lo cambia). Deben conservarse los selectores, sus
límites, el desplazamiento vertical de las pantallas y los desplazamientos horizontales existentes.

## Dentro del alcance

<!-- Requisitos concretos, con identificadores estables para vincularlos a
criterios, decisiones del plan y tareas. -->

- **RF-01:** En Inicio, Movimientos, Presupuestos y Reportes, deslizar el dedo hacia la **izquierda** sobre el
  contenido de la pestaña pasa al **mes siguiente**, y deslizarlo hacia la **derecha** pasa al **mes anterior**. Cambia
  el mismo mes que cambian las flechas del selector de esa pestaña, con el mismo resultado que tocarlas (datos, mes
  comparado de Reportes, avisos y carga).
- **RF-02:** El gesto respeta los límites de las flechas: si la flecha «siguiente» está desactivada, deslizar hacia la
  izquierda no cambia el mes; lo mismo hacia la derecha si la flecha «anterior» lo estuviera.
- **RF-03:** Solo cambia el mes un gesto claramente horizontal y de cierta longitud (o rápido). Un toque, un
  desplazamiento vertical o un gesto corto o diagonal no cambian el mes, y el desplazamiento vertical de la pantalla
  sigue funcionando como hoy.
- **RF-04:** Al cambiar de mes con el gesto, el contenido bajo el selector sale hacia el lado del deslizamiento y el
  del nuevo mes entra por el lado contrario, en una transición corta. Mientras el dedo se mueve, el contenido no lo
  sigue. Si el sistema tiene desactivadas o reducidas las animaciones, el cambio es inmediato.
- **RF-05:** Las zonas que ya se desplazan hacia los lados (filtros de Movimientos y gráfico de Reportes) conservan su
  desplazamiento: deslizar sobre ellas no cambia el mes.
- **RF-06:** Cada gesto completado cambia un solo mes; varios gestos seguidos avanzan un mes cada uno.
- **RF-07:** El gesto no está disponible cuando la pestaña no muestra su selector de mes (la lista de movimientos de un
  monto en Reportes) ni cuando hay un diálogo, menú u hoja abiertos encima.
- **RF-08:** La misma transición de RF-04 se ve al cambiar de mes con las flechas y con «Mes actual» (en el sentido
  que corresponda: hacia un mes anterior, como deslizar a la derecha; hacia uno posterior, como deslizar a la
  izquierda).

## Fuera de alcance

<!-- Exclusiones acordadas, no deducidas por el agente. Si no hay exclusiones
adicionales, indícalo tras revisarlo con la persona. -->

- Un carrusel en el que el contenido siga al dedo y asome el mes vecino (opción descartada por la persona).
- Cambiar el mes comparado de Reportes con el gesto: solo cambia el mes elegido.
- Pantallas sin selector de mes (pestaña «IA», detalle y formulario de un movimiento, gestiones) y cambiar de pestaña
  deslizando.
- Cambiar los límites de meses de cada pestaña.

## Flujo de usuario

<!-- Cómo se inicia, qué hace el usuario y qué resultado obtiene.
Incluye pantallas afectadas, navegación y alternativas relevantes. -->

1. La persona está en Inicio, Movimientos, Presupuestos o Reportes viendo un mes.
2. Desliza el dedo hacia la derecha sobre el contenido: el contenido sale hacia la derecha, entra el del mes anterior
   y el selector muestra ese mes.
3. Desliza hacia la izquierda: pasa al mes siguiente del mismo modo, salvo que ya esté en el último mes permitido,
   en cuyo caso no pasa nada.
4. Alternativa: sigue usando las flechas o «Mes actual» como hoy.

## Datos y reglas de negocio

<!-- Información que necesita el usuario, campos obligatorios, validaciones,
límites y reglas como duplicados u orden de presentación. Describe significado
y comportamiento, sin diseñar tablas, DTO, DAO ni almacenamiento. -->

- No hay datos nuevos ni cambios en el backend ni en lo guardado en el dispositivo.
- Los límites son los de cada pestaña: Inicio, Movimientos y Reportes, hasta el mes en curso; Presupuestos, hasta 12
  meses después del mes en curso.
- La dirección sigue la de lectura: en un idioma que se lee de derecha a izquierda, los sentidos se invierten, igual
  que las flechas.

## Comportamiento mobile y casos alternativos

<!-- Adapta la tabla usando MOBILE_GUIDELINES.md. Añade escenarios relevantes.
Marca No aplica con su motivo cuando corresponda. No presupongas soporte offline
ni conservación de todo el estado. Expresa resultados, no mecanismos técnicos. -->

| Situación | Comportamiento esperado |
| --- | --- |
| Carga o acción en curso | El gesto funciona también mientras se carga el mes o con un estado de error o vacío, igual que las flechas. |
| Sin datos | El mes nuevo muestra su estado vacío, como con las flechas. |
| Entrada inválida | No aplica: el gesto solo cambia de mes dentro de los límites (RF-02). |
| Error o espera excesiva | Igual que con las flechas: el mes nuevo muestra su error con «Reintentar». |
| Sin conexión o conexión interrumpida | Igual que con las flechas: se ve la copia local del mes o su estado sin datos. |
| Cancelar o volver atrás | Levantar el dedo antes de completar el gesto no cambia nada. Atrás se comporta como hoy. |
| Pasar a segundo plano y regresar | Se conserva el mes elegido, como hoy. |
| Recrear la pantalla | Se conserva el mes elegido, como hoy; una transición a medias no deja el contenido desplazado. |
| Reabrir después de terminarse el proceso | Como hoy: cada pestaña vuelve a su mes inicial. |
| Accesibilidad | El gesto es un atajo: las flechas siguen siendo la forma accesible con lector de pantalla y su descripción no cambia. Con TalkBack, el deslizamiento de un dedo lo usa el lector y no cambia el mes. |
| Tamaño del texto y pantallas | El gesto funciona sobre todo el contenido de la pestaña con cualquier tamaño de fuente. La app es solo vertical. |

**Puntos de la guía no aplicables y motivo:** permisos, trabajo en segundo plano, persistencia y privacidad no
aplican: el gesto no pide accesos, no guarda ni envía datos nuevos.

## Restricciones del pedido

<!-- Condiciones ya impuestas: compatibilidad, límites de alcance, requisitos
de accesibilidad o rendimiento medibles, o una tecnología expresamente exigida.
Ejemplo: Usar Room puede ser una restricción; el diseño de entidades va en PLAN.md.
No conviertas una preferencia del agente en una restricción. -->

- Las cuatro pestañas con selector de mes se comportan igual.
- Transición corta al soltar, sin que el contenido siga al dedo (elegido por la persona).

## Criterios de aceptación

<!-- Resultados observables que permitan decidir si se cumple cada requisito.
Incluye los casos alternativos acordados. No uses Funciona correctamente.
Repite el formato según sea necesario. -->

- **CA-01 · RF-01:** Dado Inicio en diciembre de 2026, cuando la persona desliza hacia la derecha sobre el contenido,
  entonces el selector muestra noviembre de 2026 y el resumen es el de noviembre.
- **CA-02 · RF-01:** Dado Movimientos, Presupuestos o Reportes en un mes con mes siguiente permitido, cuando la
  persona desliza hacia la izquierda, entonces la pestaña muestra el mes siguiente, y hacia la derecha, el anterior.
- **CA-03 · RF-01:** Dado Reportes con el mes comparado siguiendo al anterior, cuando la persona cambia de mes
  deslizando, entonces el mes comparado cambia igual que al tocar la flecha.
- **CA-04 · RF-02:** Dado Inicio, Movimientos o Reportes en el mes en curso, o Presupuestos en el último mes
  permitido, cuando la persona desliza hacia la izquierda, entonces el mes no cambia.
- **CA-05 · RF-03:** Dado cualquiera de las cuatro pestañas, cuando la persona desplaza la pantalla en vertical,
  toca un elemento o hace un gesto horizontal corto, entonces el mes no cambia y la pantalla responde como hoy.
- **CA-06 · RF-04:** Dado un cambio de mes por gesto, entonces el contenido sale hacia el lado del deslizamiento y el
  nuevo entra por el contrario; con las animaciones del sistema desactivadas, el cambio es inmediato.
- **CA-07 · RF-05:** Dado Movimientos con la fila de filtros desbordada, o Reportes con el gráfico desplazable,
  cuando la persona desliza sobre esa zona, entonces se desplaza la zona y el mes no cambia.
- **CA-08 · RF-06:** Dado un mes con al menos dos meses anteriores, cuando la persona desliza dos veces hacia la
  derecha, entonces la pestaña muestra el mes dos meses antes.
- **CA-09 · RF-07:** Dado Reportes mostrando los movimientos de un monto, o cualquiera de las pestañas con un diálogo
  abierto, cuando la persona desliza hacia un lado, entonces el mes no cambia.
- **CA-10 · RF-01:** Dado un mes elegido por gesto, cuando la pantalla se recrea o la app vuelve del segundo plano,
  entonces se sigue mostrando ese mes con su contenido en su sitio.
- **CA-11 · RF-08:** Dado un mes pasado, cuando la persona toca la flecha «siguiente» o «Mes actual», entonces el
  contenido sale hacia la izquierda y entra el del mes nuevo por la derecha; con la flecha «anterior», al revés.

## Cómo se comprueba el comportamiento

<!-- Una fila por criterio: escenario y resultado que debemos comprobar.
La selección de tests, herramientas, comandos y evidencias se desarrolla en PLAN.md.
No marques los criterios como superados durante la especificación. -->

| Criterio | Condiciones y pasos | Resultado esperado |
| --- | --- | --- |
| CA-01 | Inicio en el mes en curso; deslizar a la derecha. | Selector y resumen del mes anterior. |
| CA-02 | Movimientos, Presupuestos y Reportes en un mes pasado; deslizar a la izquierda y a la derecha. | Mes siguiente y anterior. |
| CA-03 | Reportes con el comparado sin elegir; deslizar. | Comparado igual que con la flecha. |
| CA-04 | Cada pestaña en su último mes permitido; deslizar a la izquierda. | Mismo mes. |
| CA-05 | Desplazar en vertical, tocar y hacer un gesto corto en cada pestaña. | Mismo mes; desplazamiento y toques como hoy. |
| CA-06 | Deslizar con animaciones activadas y desactivadas en el emulador. | Transición en el sentido del gesto; sin ella, cambio inmediato. |
| CA-07 | Deslizar sobre los filtros de Movimientos y el gráfico de Reportes. | Se desplaza la zona; mismo mes. |
| CA-08 | Deslizar dos veces a la derecha. | Dos meses antes. |
| CA-09 | Lista de un monto en Reportes; diálogo abierto en Presupuestos; deslizar. | Mismo mes. |
| CA-10 | Cambiar de mes deslizando, recrear la actividad y volver del segundo plano. | Mismo mes y contenido en su sitio. |
| CA-11 | Tocar las flechas y «Mes actual» desde un mes pasado. | Transición en el sentido del cambio. |

## Decisiones pendientes

<!-- Al resolverlas, actualiza las secciones afectadas. Escribe Ninguna cuando
no queden pendientes funcionales ni restricciones por decidir. -->

Ninguna. La transición también al tocar las flechas y «Mes actual» quedó resuelta en RF-08.
