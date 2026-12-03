# SPEC: Presupuestos

**Estado:** Aprobada (2026-12-03) <!-- Borrador | En revisión | Aprobada -->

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

Las familias que registran sus movimientos quieren saber si se están pasando en
lo que gastan. Esta funcionalidad permite fijar, para cada mes, un presupuesto por
categoría de gasto y ver en la pestaña «Presupuestos» cuánto se lleva gastado,
cuánto queda y qué categorías se excedieron, también en meses anteriores, además
de preparar los siguientes.

## Situación actual

<!-- Comportamiento actual relevante, limitación que queremos resolver y
comportamientos existentes que deben conservarse. No describas la arquitectura. -->

La pestaña «Presupuestos» solo muestra su título (001). La app permite gestionar
categorías (005, 010) y movimientos (007), y calcula en el dispositivo los totales
del mes (008). El backend tiene endpoints de Budgeting
(`docs/backend/api-contract.md` §3.5) que la app no usa; sus límites están en
`BACKEND_GAPS.md` de esta carpeta. La moneda de la familia ya no se puede cambiar
si hay presupuestos activos y «Mi familia» lo informa (009).

## Dentro del alcance

<!-- Requisitos concretos, con identificadores estables para vincularlos a
criterios, decisiones del plan y tareas. -->

- **RF-01:** La pestaña «Presupuestos» muestra, para la familia activa y el mes
  elegido, cada presupuesto con categoría, límite, gastado, restante (negativo si
  se excedió) y una barra de progreso.
- **RF-02:** Crear en el mes elegido un presupuesto con su monto, para una
  categoría de gasto activa que no tenga uno en ese mes.
- **RF-03:** Cambiar el monto de un presupuesto. Solo afecta a ese mes.
- **RF-04:** En un mes sin presupuestos, copiar los del mes inmediatamente
  anterior (categorías y montos) y ajustarlos después.
- **RF-05:** Quitar un presupuesto, con confirmación. Solo se quita de ese mes; no
  borra la categoría ni sus movimientos.
- **RF-06:** Distinguir tres estados: dentro del límite, cerca del límite (desde el
  80 %) y excedido, con texto o icono además del color.
- **RF-07:** Resumen del mes elegido con total presupuestado, gastado en las
  categorías con presupuesto y restante; aparte, el gasto sin presupuesto y el
  gasto total del mes. El resumen no tiene estado de «cerca» ni «excedido».
- **RF-08:** Elegir el mes: cualquiera pasado y hasta 12 meses después del actual.
  Se abre en el mes en curso y la elección es independiente de la de Movimientos y
  del dashboard.
- **RF-09:** Cualquier miembro de la familia, Propietario o Integrante, puede
  crear, copiar, cambiar y quitar presupuestos.
- **RF-10:** Lo gastado se calcula en la app con los movimientos del mes elegido:
  coincide con «Movimientos» y el dashboard para la misma familia, categoría y mes,
  incluye los gastos anteriores a la creación del presupuesto y se actualiza al
  registrar, editar o eliminar un gasto.
- **RF-11:** Los meses pasados son de solo consulta; crear, copiar, cambiar y
  quitar solo es posible en el mes en curso y los siguientes.
- **RF-12:** Bajo los presupuestos, un bloque «Sin presupuesto» muestra las
  categorías de gasto sin presupuesto en ese mes que tengan gasto, cada una con su
  monto, sin límite, barra ni estado.

## Fuera de alcance

<!-- Exclusiones acordadas, no deducidas por el agente. Si no hay exclusiones
adicionales, indícalo tras revisarlo con la persona. -->

Confirmado el 2026-12-03:

- Un monto genérico que se repita solo cada mes y la copia automática.
- Crear o modificar presupuestos de meses pasados.
- Preparar meses a más de 12 del actual.
- Alertas o notificaciones por acercarse o superar un presupuesto.
- Aviso sobre el total del mes: el estado es solo por categoría.
- Interruptor «Mostrar sección Presupuestos».
- Presupuestos por tag, por medio de pago, por persona o de ingresos.
- Periodos distintos del mensual y traspaso del saldo sobrante al mes siguiente.
- Mostrar presupuestos en el dashboard de Inicio.
- Sugerencias de montos con IA.

## Flujo de usuario

<!-- Cómo se inicia, qué hace el usuario y qué resultado obtiene.
Incluye pantallas afectadas, navegación y alternativas relevantes. -->

1. La persona abre la pestaña «Presupuestos» y ve el mes en curso.
2. Cambia de mes para consultar uno anterior o preparar uno de los siguientes.
3. Si el mes no tiene presupuestos, puede copiar los del anterior o crearlos.
4. Con «Nuevo presupuesto» elige una categoría de gasto sin presupuesto en ese
   mes, escribe el monto y guarda.
5. Al tocar un presupuesto puede cambiar su monto o quitarlo con confirmación.
6. En un mes pasado solo consulta: no se ofrecen acciones de cambio.
7. Atrás o cancelar cierran el formulario; si hay cambios sin guardar se pide
   confirmar el descarte.

## Datos y reglas de negocio

<!-- Información que necesita el usuario, campos obligatorios, validaciones,
límites y reglas como duplicados u orden de presentación. Describe significado
y comportamiento, sin diseñar tablas, DTO, DAO ni almacenamiento. -->

- Un presupuesto pertenece a una familia, una categoría de gasto y un mes; como
  máximo uno por categoría y mes. Los meses no dependen entre sí.
- Monto obligatorio, mayor que 0, en la moneda de la familia, con los decimales de
  esa moneda y sin `Double`.
- Presupuestar una categoría es opcional: las que no tienen presupuesto en el mes
  son libres y no generan avisos.
- El gasto sin presupuesto no se resta del restante. Gasto total del mes = gastado
  en categorías con presupuesto + gasto sin presupuesto, y coincide con
  «Movimientos».
- «Sin presupuesto» incluye categorías archivadas con gasto, sigue el orden de las
  categorías y se oculta si no hay ninguna.
- Restante = límite − gastado. Excedido cuando lo gastado supera el límite; gastar
  exactamente el límite no es excederlo.
- Sin moneda válida de la familia no se puede crear, copiar ni cambiar.
- La copia solo se ofrece en un mes editable y sin presupuestos cuando el anterior
  tiene alguno. Nunca sobrescribe y se aplica completa o no se aplica.
  No copia las categorías archivadas y avisa de cuántas omitió.
- Los montos no se convierten: si el mes anterior está en otra moneda, la copia no
  se hace y se avisa «No se puede copiar: el mes anterior usa otra moneda».
- Una categoría archivada conserva sus presupuestos, marcados como «Archivada»; en
  un mes editable se pueden quitar, pero no se crean nuevos para ella.
- Un mes futuro muestra sus presupuestos con lo gastado en 0, porque no se admiten
  movimientos con fecha futura (007).
- Orden: el de las categorías (010).
- El mes en curso se determina con la fecha y zona del dispositivo, como en
  «Movimientos».

## Comportamiento mobile y casos alternativos

<!-- Adapta la tabla usando MOBILE_GUIDELINES.md. Añade escenarios relevantes.
Marca No aplica con su motivo cuando corresponda. No presupongas soporte offline
ni conservación de todo el estado. Expresa resultados, no mecanismos técnicos. -->

| Situación | Comportamiento esperado |
| --- | --- |
| Carga o acción en curso | Indicador la primera vez; al refrescar se conserva lo visible. Una sola operación de cambio a la vez, sin envíos duplicados. |
| Sin datos | Mes editable vacío: mensaje que explica la función, «Nuevo presupuesto» y, si corresponde, copiar el anterior. Mes pasado vacío: se indica que no tuvo presupuestos. En ambos casos, el gasto del mes se sigue viendo en «Sin presupuesto» y en el resumen. Sin categorías de gasto disponibles: se indica el motivo. |
| Entrada inválida | Monto vacío, 0 o fuera de rango: error en el campo y no se envía. |
| Error o espera excesiva | Error con «Reintentar»; lo escrito se conserva. Si el presupuesto ya no existe o ya había uno para la categoría, se informa y se actualiza la lista. |
| Sin conexión o conexión interrumpida | Se consulta la última copia guardada de cada mes ya visto, con las mismas reglas de antigüedad que el resto de la app; un mes no descargado muestra error con «Reintentar». Los cambios requieren conexión; no hay cola. |
| Cancelar o volver atrás | Con cambios sin guardar se confirma el descarte. |
| Pasar a segundo plano y regresar | Se refresca; el mes elegido y el formulario abierto se conservan. Si el mes del formulario pasó a ser pasado, guardar se rechaza con un aviso. |
| Recrear la pantalla | Se conservan el mes elegido, el formulario, la confirmación abierta y el desplazamiento. |
| Reabrir después de terminarse el proceso | Se vuelve a Inicio y al mes en curso; lo no guardado se pierde. |
| Cambio de familia, de usuario o fin de sesión | No se ven presupuestos de otra familia o usuario; lo guardado se borra al terminar la sesión o perder la familia. |
| Accesibilidad | Cada presupuesto se anuncia con categoría, límite, gastado, restante y estado; áreas de 48 dp; fuente grande sin texto cortado. |
| Idiomas y formatos | Montos y meses con la configuración regional del dispositivo. |

**Puntos de la guía no aplicables y motivo:** permisos del dispositivo y trabajo
en segundo plano (no hay avisos ni tareas fuera de la app abierta).

## Restricciones del pedido

<!-- Condiciones ya impuestas: compatibilidad, límites de alcance, requisitos
de accesibilidad o rendimiento medibles, o una tecnología expresamente exigida.
Ejemplo: Usar Room puede ser una restricción; el diseño de entidades va en PLAN.md.
No conviertas una preferencia del agente en una restricción. -->

- Dinero como entero en la unidad menor (`AGENTS.md`).
- Lo que falte en el backend se registra en `BACKEND_GAPS.md` de esta carpeta.
- Las brechas abiertas de `BACKEND_GAPS.md` deben estar resueltas en el backend
  antes de crear el PLAN (decidido el 2026-12-03).

## Criterios de aceptación

<!-- Resultados observables que permitan decidir si se cumple cada requisito.
Incluye los casos alternativos acordados. No uses Funciona correctamente.
Repite el formato según sea necesario. -->

- **CA-01 · RF-01:** Dado un mes con presupuestos, entonces cada uno muestra categoría, límite, gastado, restante y progreso de ese mes.
- **CA-02 · RF-02:** Dada una categoría de gasto activa sin presupuesto en el mes elegido, cuando guarda un monto válido, entonces aparece en ese mes con lo ya gastado; no se ofrecen las que ya tienen uno ni las de ingreso.
- **CA-03 · RF-03:** Cuando cambia el monto de un presupuesto, entonces se actualizan límite, restante y estado, y los demás meses no cambian.
- **CA-04 · RF-04:** Dado un mes vacío cuyo anterior tiene presupuestos, cuando copia, entonces aparecen las mismas categorías y montos; si no hay anterior o el mes ya tiene alguno, no se ofrece.
- **CA-05 · RF-05:** Cuando quita un presupuesto y confirma, entonces desaparece solo de ese mes, puede volver a crearlo y la categoría y sus movimientos se conservan.
- **CA-06 · RF-06:** Dados gastos al 79 %, 80 %, 100 % y más del 100 %, entonces el estado es dentro, cerca, cerca y excedido, y se entiende sin color.
- **CA-07 · RF-07:** Dados gastos en categorías con y sin presupuesto, entonces presupuestado, gastado y restante solo cuentan las presupuestadas, el gasto sin presupuesto va aparte, el total coincide con «Movimientos» y el resumen no muestra estado.
- **CA-08 · RF-08:** Cuando cambia de mes, entonces ve ese mes, no puede pasar de 12 meses adelante y no se altera el mes de Movimientos ni del dashboard.
- **CA-09 · RF-09:** Dado un Integrante, entonces puede crear, copiar, cambiar y quitar presupuestos.
- **CA-10 · RF-10:** Dado un gasto registrado, editado (monto, categoría o fecha) o eliminado, entonces lo gastado de cada mes afectado coincide con «Movimientos».
- **CA-11 · RF-11:** Dado un mes pasado, entonces muestra sus presupuestos como quedaron y no ofrece crear, copiar, cambiar ni quitar.
- **CA-12 · RF-12:** Dada una categoría de gasto sin presupuesto con gasto en el mes, entonces aparece en «Sin presupuesto» con su monto y sin barra ni estado; al crearle un presupuesto pasa a la lista y al quitarlo vuelve; sin gasto no aparece.
- **CA-13 · Sin conexión:** Dado el dispositivo sin conexión, entonces ve la copia del mes o un error con «Reintentar», y al intentar un cambio se avisa sin llamar al backend.
- **CA-14 · Accesibilidad:** Dado TalkBack y fuente máxima, entonces cada presupuesto y el selector de mes se anuncian completos y nada se corta.

## Cómo se comprueba el comportamiento

<!-- Una fila por criterio: escenario y resultado que debemos comprobar.
La selección de tests, herramientas, comandos y evidencias se desarrolla en PLAN.md.
No marques los criterios como superados durante la especificación. -->

| Criterio | Condiciones y pasos | Resultado esperado |
| --- | --- | --- |
| CA-01 | Mes con presupuestos con y sin gasto | Valores y barra correctos |
| CA-02 | Crear en el mes en curso con gastos previos y en uno futuro | Aparece solo en ese mes |
| CA-03 | Cambiar un mes y revisar los vecinos | Solo cambia ese mes |
| CA-04 | Copiar; revisar mes sin anterior y mes con datos | Según el criterio |
| CA-05 | Quitar, revisar otros meses y recrear | Sin pérdidas; se recrea |
| CA-06 | Cuatro presupuestos con esos porcentajes | Estados correctos |
| CA-07 | Presupuestos de 200.000 y 100.000 con 170.000 y 40.000 gastados, y 90.000 en una categoría libre | 300.000 / 210.000 / 90.000; sin presupuesto 90.000; total 300.000 |
| CA-08 | Navegar atrás, 12 y 13 adelante; cambiar de pestaña | Límite y meses independientes |
| CA-09 | Cuenta con rol Integrante | Operaciones permitidas |
| CA-10 | Hacer cada cambio, incluso moviendo la fecha de mes | Coincide y ninguna operación falla |
| CA-11 | Abrir un mes pasado | Solo consulta |
| CA-12 | Gastar en una categoría libre; crear y quitar su presupuesto | Se mueve entre el bloque y la lista |
| CA-13 | Cortar la red con y sin copia | Según el criterio |
| CA-14 | TalkBack y fuente máxima | Según el criterio |

## Decisiones pendientes

<!-- Al resolverlas, actualiza las secciones afectadas. Escribe Ninguna cuando
no queden pendientes funcionales ni restricciones por decidir. -->

Ninguna. El PLAN espera a que estén resueltas las brechas de backend.

Resueltas el 2026-12-03: cada mes tiene sus propios presupuestos, sin monto
genérico; copia manual del mes anterior; se editan el mes en curso y los siguientes
(hasta 12) y los pasados solo se consultan; lo gastado se calcula en la app; estados
dentro, cerca (80 %) y excedido, solo por categoría; resumen del mes; categorías
libres visibles en «Sin presupuesto»; cualquier miembro gestiona; la copia omite las
categorías archivadas y avisa; la moneda solo la bloquean los presupuestos del mes en
curso y futuros (BG-09).

<!-- ANTES DE SOLICITAR APROBACIÓN
Comprueba que el alcance está acordado, los flujos son coherentes, los puntos
mobile relevantes están cubiertos y cada requisito tiene criterios comprobables.
Resuelve las dudas y los marcadores pendientes. Mantén el diseño técnico en PLAN.md.
-->
