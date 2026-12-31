# SPEC: Cambiar el nombre y eliminar una familia

**Estado:** Aprobada <!-- Borrador | En revisión | Aprobada -->
<!-- 2026-12-31: la persona aprueba la SPEC con las propuestas P-01 a P-06, y pide tratar después, en otra
funcionalidad (023), la exportación de datos y la eliminación de la única familia. -->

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

El Propietario de una familia puede corregir su nombre y, si ya no la necesita,
eliminarla con todo lo que contiene. Completa la gestión de familias (009), que
hoy permite crear, consultar y cambiar la moneda, pero no renombrar ni eliminar.
Como eliminar no se puede deshacer y afecta a todos los miembros, la app se
asegura de que quien lo hace es Propietario y sabe lo que se pierde.

## Situación actual

<!-- Comportamiento actual relevante, limitación que queremos resolver y
comportamientos existentes que deben conservarse. No describas la arquitectura. -->

- El nombre se elige al crear la familia (1 a 60 caracteres) y no se puede cambiar.
  «Mis finanzas personales», que nace con el registro, tampoco.
- La moneda ya la cambia el Propietario en «Mi familia» mientras no haya
  movimientos ni presupuestos activos (009, RF-13). No cambia en esta spec.
- No se puede eliminar una familia. El único Propietario tampoco puede salir de
  ella, así que una familia que ya no se usa se queda para siempre en su lista.
- El backend no tiene ninguna de las dos operaciones (BG-02 de la 009).
- Una familia puede tener transferencias con otra (021). Hoy, si una de las dos
  dejara de existir, el backend respondería con un error al consultar los
  movimientos de la que queda. Hay que resolverlo antes de permitir eliminar.

Debe conservarse: que una familia tenga siempre un Propietario, las reglas para
salir de una familia, el borrado en el dispositivo de lo guardado de una familia
perdida (009, RF-23) y el mensaje cuando la persona se queda sin familias (RF-24).

## Dentro del alcance

<!-- Requisitos concretos, con identificadores estables para vincularlos a
criterios, decisiones del plan y tareas. -->

**Cambiar el nombre**

- **RF-01:** En «Mi familia», el Propietario puede cambiar el nombre de la
  familia. El formulario empieza con el nombre actual y tiene contador «n / 60».
  El Integrante no ve la acción.
- **RF-02:** Al guardar, el nombre nuevo se ve de inmediato en «Mi familia», la
  cabecera y el selector. Los demás miembros lo ven la próxima vez que su app se
  actualiza. También cambia en las transferencias de las otras familias.

**Eliminar la familia**

- **RF-03:** «Eliminar familia» aparece al final de «Mi familia», separada del
  resto y con aspecto de acción peligrosa, solo para el Propietario. Cualquier
  Propietario puede hacerlo, aunque haya otros (P-01).
- **RF-04:** Primer paso, los riesgos. La app muestra el nombre de la familia,
  que la acción no se puede deshacer y qué se elimina, con cantidades:
  movimientos, presupuestos, categorías y medios de pago. Si hay más miembros,
  dice cuántos perderán el acceso. Si hay transferencias con otras familias,
  explica qué pasa con ellas (RF-08). «Continuar» lleva al segundo paso.
- **RF-05:** Segundo paso, la confirmación. La persona escribe el nombre de la
  familia. «Eliminar definitivamente» solo se habilita cuando coincide (P-02).
- **RF-06:** El backend vuelve a comprobar que quien lo pide es Propietario en
  ese momento y que el nombre de confirmación coincide. Si no, no elimina nada.
- **RF-07:** Se elimina todo lo de la familia: movimientos, presupuestos,
  categorías y etiquetas, medios de pago y predeterminados, acumulados de
  reportes, sugerencias de IA y lo aprendido de sus comercios, invitaciones,
  notificaciones y pertenencias. Se elimina todo o nada. Las cuentas de los
  miembros y sus demás familias no cambian.
- **RF-08:** En una transferencia con otra familia, la parte de la otra se
  conserva y sus totales no cambian. Pasa a ser un movimiento normal que sus
  miembros pueden editar o eliminar, y muestra el nombre que tenía la familia
  con «(familia eliminada)» (P-03).
- **RF-09:** Al terminar, la app borra del dispositivo lo guardado de esa familia,
  activa la primera de la lista, vuelve a Inicio y avisa «Se eliminó «X»».
- **RF-10:** Los demás miembros la pierden la próxima vez que su app se
  actualiza, con el aviso que ya existe («Ya no perteneces a X»). Si era su única
  familia, ven el mensaje de la 009 para crear otra. No reciben una notificación
  aparte (P-04).
- **RF-11:** No se puede eliminar la única familia que se tiene, igual que no se
  puede salir de ella: la acción aparece deshabilitada con el motivo (P-05).

**Reglas comunes**

- **RF-12:** Las dos acciones requieren conexión. Sin ella no se aplican y se
  informa. Si el rol ya no lo permite, se informa, se actualiza y la pantalla
  pasa a solo lectura (009, RF-22).

## Fuera de alcance

<!-- Exclusiones acordadas, no deducidas por el agente. Si no hay exclusiones
adicionales, indícalo tras revisarlo con la persona. -->

Para la funcionalidad 023, a pedido de la persona (2026-12-31):

- Exportar los datos de una familia.
- Eliminar la única familia que se tiene (aquí, RF-11).

Propuesto por el agente y aceptado por la persona el 2026-12-31 (P-06):

- Deshacer la eliminación, papelera o período de gracia.
- Archivar una familia sin eliminarla.
- Pedir la contraseña o la aprobación de otros Propietarios.
- Elegir una imagen, color o descripción de la familia.
- Eliminar la cuenta de la persona.

## Flujo de usuario

<!-- Cómo se inicia, qué hace el usuario y qué resultado obtiene.
Incluye pantallas afectadas, navegación y alternativas relevantes. -->

**Cambiar el nombre**

1. El Propietario abre el selector de familias y entra en «Mi familia».
2. Toca editar junto al nombre, lo cambia y guarda.
3. Ve el nombre nuevo y un aviso breve.

**Eliminar**

1. En «Mi familia», baja hasta «Eliminar familia» y la toca.
2. Lee qué se perderá y a quién afecta. Puede cancelar o continuar.
3. Escribe el nombre de la familia y toca «Eliminar definitivamente».
4. Ve el progreso y después Inicio con su primera familia y el aviso.

## Datos y reglas de negocio

<!-- Información que necesita el usuario, campos obligatorios, validaciones,
límites y reglas como duplicados u orden de presentación. Describe significado
y comportamiento, sin diseñar tablas, DTO, DAO ni almacenamiento. -->

- **Nombre:** obligatorio, de 1 a 60 caracteres sin contar espacios al inicio y al
  final. Como al crear, no puede repetir el de otra familia propia. Guardar sin
  cambios no hace nada.
- **Coincidencia al confirmar:** se ignoran los espacios al inicio y al final;
  mayúsculas y tildes sí cuentan.
- **Cantidades:** son las del momento en que se abre el aviso. Si no se pueden
  obtener, no se puede continuar y se ofrece reintentar.
- **Cambios simultáneos:** lo que otro miembro registre mientras se elimina la
  familia se elimina también o se rechaza. No quedan datos sueltos de ella.
- **Sugerencias de IA de otras familias** que apuntaban a la eliminada como
  transferencia: se conservan y piden elegir otra familia.
- **Cuota de IA:** es de la persona; eliminar una familia no la devuelve.

**Decisiones de la persona (2026-12-31):** solo un Propietario puede eliminar;
al eliminar se borran todos los datos de la familia; antes se avisa de los
riesgos y se pide confirmación.

## Comportamiento mobile y casos alternativos

<!-- Adapta la tabla usando MOBILE_GUIDELINES.md. Añade escenarios relevantes.
Marca No aplica con su motivo cuando corresponda. No presupongas soporte offline
ni conservación de todo el estado. Expresa resultados, no mecanismos técnicos. -->

| Situación | Comportamiento esperado |
| --- | --- |
| Carga o acción en curso | Mientras se obtienen las cantidades, se guarda o se elimina, se ve el progreso y no se puede repetir la acción ni cerrar el diálogo. |
| Sin datos | Una familia vacía se elimina con los mismos dos pasos; el aviso muestra solo lo que tiene. |
| Entrada inválida | Nombre vacío, largo o repetido: aviso junto al campo y no se guarda. Confirmación que no coincide: el botón sigue deshabilitado. |
| Error o espera excesiva | Se informa y se conserva lo escrito. Si no se sabe si se eliminó, la app consulta la lista de familias: si ya no está, lo da por hecho; si sigue, permite reintentar. |
| Sin conexión o conexión interrumpida | No se aplica nada y se informa. Un corte durante la eliminación se trata como en la fila anterior. |
| Cancelar o volver atrás | Antes de confirmar, vuelve a «Mi familia» sin cambios. Un nombre modificado sin guardar pide confirmar el descarte. |
| Pasar a segundo plano y regresar | Se conserva el paso y lo escrito. Una operación en curso continúa. |
| Recrear la pantalla | Se conserva el paso, lo escrito y la operación en curso. |
| Reabrir después de terminarse el proceso | Se abre Inicio; no se retoma la confirmación. Si la eliminación llegó al backend, la familia ya no aparece. |
| Otros puntos aplicables de la guía | Accesibilidad: el peligro se expresa con texto, no solo con color; el lector anuncia los riesgos, por qué el botón está deshabilitado y el resultado. Con fuente grande y teclado abierto se llega a todas las acciones. Privacidad: los nombres y cantidades no se escriben en logs. |

**Puntos de la guía no aplicables y motivo:** permisos y capacidades del dispositivo (no se usan) y trabajo en segundo plano (la eliminación la completa el backend).

## Restricciones del pedido

<!-- Condiciones ya impuestas: compatibilidad, límites de alcance, requisitos
de accesibilidad o rendimiento medibles, o una tecnología expresamente exigida.
Ejemplo: Usar Room puede ser una restricción; el diseño de entidades va en PLAN.md.
No conviertas una preferencia del agente en una restricción. -->

- Solo un Propietario elimina la familia, comprobado también en el backend.
- La confirmación avisa de los riesgos antes de eliminar.
- El backend se despliega antes que la app y la web.
- La web ofrece lo mismo (2026-12-31, a pedido de la persona), con su propia SPEC:
  `familyFinAI-web/docs/features/015-family-edit-delete/`.
- Las versiones instaladas de la app deben seguir mostrando los movimientos de
  una familia que tenía transferencias con otra ya eliminada.

## Criterios de aceptación

<!-- Resultados observables que permitan decidir si se cumple cada requisito.
Incluye los casos alternativos acordados. No uses Funciona correctamente.
Repite el formato según sea necesario. -->

- **CA-01 · RF-01, RF-02:** Dado un Propietario, cuando cambia el nombre por uno válido, entonces lo ve en «Mi familia», la cabecera y el selector, y otro miembro lo ve al actualizar.
- **CA-02 · RF-01:** Dado un nombre vacío, de más de 60 caracteres o igual al de otra familia propia, cuando intenta guardar, entonces ve el motivo junto al campo y el nombre no cambia.
- **CA-03 · RF-01, RF-03:** Dado un Integrante, cuando abre «Mi familia», entonces no ve cambiar el nombre ni eliminar.
- **CA-04 · RF-04:** Dada una familia con datos, dos miembros y una transferencia, cuando el Propietario toca «Eliminar familia», entonces ve que es irreversible, las cantidades reales, que otra persona perderá el acceso y qué pasa con la transferencia.
- **CA-05 · RF-05:** Dado el segundo paso, cuando el texto no coincide, entonces no puede eliminar; cuando coincide, sí.
- **CA-06 · RF-04, RF-05:** Dado cualquiera de los dos pasos, cuando cancela o vuelve atrás, entonces no se elimina nada.
- **CA-07 · RF-06:** Dada una petición directa al backend de un Integrante, de alguien ajeno o con un nombre que no coincide, entonces se rechaza y no se elimina nada.
- **CA-08 · RF-07:** Dada una familia con datos de todos los tipos, cuando se elimina, entonces no queda ninguno en el backend, y las cuentas y demás familias de los miembros siguen igual.
- **CA-09 · RF-07:** Dado un fallo a mitad de la eliminación, entonces la familia sigue completa.
- **CA-10 · RF-08:** Dada una transferencia de A a B, cuando se elimina A, entonces B conserva su movimiento y sus totales, lo muestra con «(familia eliminada)» y un miembro de B puede editarlo y eliminarlo.
- **CA-11 · RF-09:** Dada una eliminación correcta, entonces se ve Inicio con la primera familia y el aviso, y en el dispositivo no queda nada de la eliminada.
- **CA-12 · RF-10:** Dado otro miembro con la app abierta en esa familia, cuando se actualiza, entonces ve «Ya no perteneces a X» y otra de sus familias, o el mensaje para crear una si no tiene más.
- **CA-13 · RF-11:** Dado un Propietario con una sola familia, entonces «Eliminar familia» está deshabilitada con el motivo.
- **CA-14 · RF-12:** Dado que no hay conexión, cuando intenta cambiar el nombre o eliminar, entonces no se aplica y se informa.
- **CA-15 · RF-12:** Dado un Propietario que pasó a Integrante desde otra sesión, cuando confirma la eliminación, entonces se rechaza, se informa y la pantalla pasa a solo lectura.
- **CA-16 · RF-09:** Dado un corte de red al eliminar, cuando vuelve la conexión, entonces la app muestra si la familia sigue o ya no está, sin un error engañoso.

## Cómo se comprueba el comportamiento

<!-- Una fila por criterio: escenario y resultado que debemos comprobar.
La selección de tests, herramientas, comandos y evidencias se desarrolla en PLAN.md.
No marques los criterios como superados durante la especificación. -->

| Criterio | Condiciones y pasos | Resultado esperado |
| --- | --- | --- |
| CA-01 | Dos cuentas; cambiar el nombre con una y actualizar la otra | Mismo nombre nuevo en ambas |
| CA-02 | Probar cada nombre inválido | Aviso junto al campo, sin cambios |
| CA-03 | Abrir «Mi familia» como Integrante | Sin las dos acciones |
| CA-04 | Comparar las cantidades con los datos reales | Coinciden y se ven todos los avisos |
| CA-05 | Escribir el nombre con y sin errores | El botón solo se habilita si coincide |
| CA-06 | Cancelar y volver atrás en cada paso | La familia sigue intacta |
| CA-07 | Llamar al backend en los tres casos | Rechazo y datos intactos |
| CA-08 | Eliminar una familia con datos de todos los tipos y revisar la base | Ningún dato de ella; lo demás igual |
| CA-09 | Provocar un fallo durante la eliminación | Todos los datos siguen |
| CA-10 | Eliminar A y abrir, editar y eliminar el movimiento de B | Totales iguales y cambios permitidos |
| CA-11 | Eliminar y revisar la pantalla y lo guardado en el dispositivo | Primera familia, aviso y sin restos |
| CA-12 | Segunda cuenta con y sin otras familias | Aviso y familia siguiente, o mensaje para crear |
| CA-13 | Cuenta con una sola familia | Acción deshabilitada con motivo |
| CA-14 | Modo avión en ambas acciones | Nada cambia y se informa |
| CA-15 | Cambiar el rol desde otra sesión antes de confirmar | Rechazo y solo lectura |
| CA-16 | Cortar la red justo al eliminar | Estado real tras reconectar |

## Decisiones pendientes

<!-- Al resolverlas, actualiza las secciones afectadas. Escribe Ninguna cuando
no queden pendientes funcionales ni restricciones por decidir. -->

Ninguna. Propuestas del agente aceptadas por la persona el 2026-12-31:

- **P-01:** Basta un Propietario; no se pide permiso a los demás (RF-03).
- **P-02:** Se confirma escribiendo el nombre de la familia (RF-05).
- **P-03:** Las transferencias se conservan en la otra familia como movimientos
  normales. La alternativa, borrar las dos partes, cambiaría los totales de una
  familia que nadie pidió tocar (RF-08).
- **P-04:** Los demás miembros se enteran con el aviso que ya existe, sin una
  notificación nueva (RF-10).
- **P-05:** La única familia no se puede eliminar en esta entrega (RF-11); lo
  tratará la 023.
- **P-06:** Las exclusiones de «Fuera de alcance».

<!-- ANTES DE SOLICITAR APROBACIÓN
Comprueba que el alcance está acordado, los flujos son coherentes, los puntos
mobile relevantes están cubiertos y cada requisito tiene criterios comprobables.
Resuelve las dudas y los marcadores pendientes. Mantén el diseño técnico en PLAN.md.
-->
