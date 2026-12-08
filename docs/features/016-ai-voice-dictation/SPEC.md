# SPEC: Dictado por voz en «Escribir con IA»

**Estado:** Aprobada <!-- Borrador | En revisión | Aprobada -->
<!-- 2026-12-08: borrador a partir de lo acordado al cerrar la 015 (diálogo de voz del sistema, sin permiso de
micrófono ni dependencias nuevas).
2026-12-08: la persona elige añadir entero lo dictado aunque supere 500 (RF-04) y confirma el alcance (solo en
«Escribir con IA», sin elegir idioma).
2026-12-08: aprobada por la persona. Al planificar se corrige CA-09: la app es solo vertical, así que
la recreación se prueba con otro cambio de configuración (por ejemplo, el tema), no rotando. -->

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

Escribir una frase en el móvil, sobre todo justo después de pagar, es lento. Esta
funcionalidad permite a cualquier miembro de la familia activa **dictar** en
«Escribir con IA» lo que gastó o ingresó («gasté dieciocho mil quinientos en la
farmacia») con un botón de micrófono. Lo dictado se convierte en texto dentro del
mismo campo, la persona puede corregirlo y después sigue el flujo de la 015:
«Sugerir», revisar y «Confirmar». Dictar nunca envía nada por sí solo.

## Situación actual

<!-- Comportamiento actual relevante, limitación que queremos resolver y
comportamientos existentes que deben conservarse. No describas la arquitectura. -->

«Escribir con IA» (015) tiene un campo de texto libre de 1 a 500 caracteres con
contador, el aviso de privacidad («Lo que escribas se envía a un servicio externo de
IA…»), «Sugerir» y «Registrar a mano». El campo admite escribir más de 500
caracteres, pero entonces lo marca como error y «Sugerir» queda desactivado. La
única forma de dictar hoy es el micrófono del teclado del sistema, si lo tiene; la
015 dejó fuera de alcance un dictado propio de la app. La app no pide el permiso de
micrófono ni usa ningún reconocedor de voz.

Debe conservarse todo el flujo de la 015 (cuota, sugerencia, revisión, pendientes,
avisos y validaciones del texto) y el dictado del teclado del sistema.

## Dentro del alcance

<!-- Requisitos concretos, con identificadores estables para vincularlos a
criterios, decisiones del plan y tareas. -->

- **RF-01:** La pantalla «Escribir con IA» muestra un botón «Dictar» (micrófono)
  junto al campo de texto. Al tocarlo se abre el diálogo de reconocimiento de voz
  del sistema; la app no graba ni recibe el audio.
- **RF-02:** Si el dispositivo no tiene un servicio de reconocimiento de voz
  disponible, el botón no se muestra y la pantalla funciona como en la 015.
- **RF-03:** Lo reconocido se **añade** al final de lo que ya hay en el campo
  (separado por un espacio si hace falta), sin borrar lo escrito; la persona puede
  editarlo como cualquier texto. Dictar no pide la sugerencia: hay que tocar
  «Sugerir».
- **RF-04:** Lo dictado se añade entero aunque el campo pase de 500 caracteres:
  el campo lo marca como cuando se escribe de más (contador en error y «Sugerir»
  desactivado con el motivo) y la persona lo recorta a mano. Nada de lo dictado se
  pierde.
- **RF-05:** El reconocimiento usa el idioma del dispositivo y, cuando el servicio
  lo permite, se pide que funcione sin conexión.
- **RF-06:** «Dictar» está desactivado mientras se procesa una sugerencia (cuando el
  campo tampoco se puede editar). No depende de la cuota: dictar no consume
  sugerencias.
- **RF-07:** Si la persona cancela el diálogo, no cambia nada y no se avisa. Si el
  servicio no reconoce nada o falla, se avisa («No se entendió. Intenta de nuevo o
  escríbelo») y el campo queda como estaba.
- **RF-08:** El aviso de privacidad de la pantalla, cuando «Dictar» está disponible,
  explica además que la voz la procesa el servicio de voz del dispositivo (no la app
  ni el backend) y que solo el texto resultante se envía a la IA al tocar «Sugerir».

## Fuera de alcance

<!-- Exclusiones acordadas, no deducidas por el agente. Si no hay exclusiones
adicionales, indícalo tras revisarlo con la persona. -->

- Reconocimiento de voz dentro de la propia pantalla (con permiso de micrófono,
  transcripción en vivo o forma de onda): se descartó por ahora el 2026-12-08.
- Enviar audio al backend o a un proveedor de IA.
- Pedir la sugerencia automáticamente al terminar de dictar.
- Dictar en otros campos (concepto u observaciones del formulario de revisión o
  del alta manual) y elegir el idioma desde la app.
- Registro por recibo (017) y asistente (018).

## Flujo de usuario

<!-- Cómo se inicia, qué hace el usuario y qué resultado obtiene.
Incluye pantallas afectadas, navegación y alternativas relevantes. -->

1. La persona abre «Escribir con IA» desde el «+» de la pestaña «IA» (015).
2. Toca «Dictar»: se abre el diálogo de voz del sistema y habla.
3. Al terminar, el diálogo se cierra y lo reconocido aparece al final del campo,
   con el contador actualizado.
4. Corrige el texto si hace falta (o vuelve a dictar para añadir más) y toca
   «Sugerir»; desde ahí el flujo es el de la 015.
5. Alternativas: cancelar el diálogo deja el campo igual; si no se entiende nada se
   avisa; sin servicio de voz no hay botón y se escribe a mano.

## Datos y reglas de negocio

<!-- Información que necesita el usuario, campos obligatorios, validaciones,
límites y reglas como duplicados u orden de presentación. Describe significado
y comportamiento, sin diseñar tablas, DTO, DAO ni almacenamiento. -->

- Si el servicio devuelve varias alternativas, se usa la primera (la más probable).
- Lo dictado se trata igual que lo escrito: las reglas del texto de la 015 (1 a 500
  caracteres, vacío o solo espacios no se envía) se aplican al campo completo.
- Lo dictado no se guarda en el dispositivo ni aparece en logs, como el texto
  escrito de la 015.
- La app no guarda ni recibe audio.

## Comportamiento mobile y casos alternativos

<!-- Adapta la tabla usando MOBILE_GUIDELINES.md. Añade escenarios relevantes.
Marca No aplica con su motivo cuando corresponda. No presupongas soporte offline
ni conservación de todo el estado. Expresa resultados, no mecanismos técnicos. -->

| Situación | Comportamiento esperado |
| --- | --- |
| Carga o acción en curso | Mientras el diálogo del sistema está abierto, la pantalla de la app queda debajo sin cambios. Mientras se procesa una sugerencia, «Dictar» está desactivado. |
| Sin datos | Campo vacío: dictar lo rellena con lo reconocido. |
| Entrada inválida | Nada reconocido: aviso y campo sin cambios. Lo dictado que deja el campo por encima de 500: se añade entero y el campo lo marca como error hasta recortarlo (RF-04). |
| Error o espera excesiva | Error del servicio de voz o tiempo agotado sin hablar: aviso de RF-07 y campo sin cambios. |
| Sin conexión o conexión interrumpida | Se pide reconocimiento sin conexión; si el servicio no puede funcionar sin red, muestra su propio error y la app avisa como en RF-07. «Sugerir» sigue con las reglas sin conexión de la 015. |
| Cancelar o volver atrás | Atrás o cancelar en el diálogo de voz: vuelve a la pantalla sin cambios. El atrás de la pantalla sigue la regla de la 015 (confirma el descarte si hay texto). |
| Pasar a segundo plano y regresar | Se conserva lo escrito; si el diálogo de voz estaba abierto, lo gestiona el sistema y un resultado que llegue se añade. |
| Recrear la pantalla | Si se recrea mientras el diálogo de voz está abierto, el texto dictado se añade igualmente al volver. |
| Reabrir después de terminarse el proceso | Se vuelve a Inicio como en la 015 (las rutas viven en memoria); lo dictado se pierde. |
| Permisos y capacidades del dispositivo | No se pide ningún permiso. Sin servicio de reconocimiento de voz (o desactivado), no hay botón (RF-02). |
| Teclado y foco | Al volver del diálogo, el foco sigue en el campo; «Dictar» no tapa el contador ni «Sugerir» con el teclado abierto. |
| Tamaño de texto y pantallas | El botón y el aviso de privacidad ampliado no se cortan con la fuente máxima ni en pantallas pequeñas. |
| Accesibilidad | El botón se anuncia como «Dictar» con un área táctil de al menos 48 dp; tras dictar se anuncia que se añadió el texto; el aviso de error también se anuncia. |
| Privacidad | Ver RF-08: el audio lo procesa el servicio de voz del dispositivo (que puede usar sus propios servidores según su configuración); la app solo recibe texto. |
| Idiomas y formatos | Se usa el idioma del dispositivo; los números dictados llegan como los escriba el servicio (cifras o palabras) y la IA los interpreta como en la 015. |

**Puntos de la guía no aplicables y motivo:** trabajo en segundo plano (nada sigue
al cerrar la app); persistencia local (no se guarda nada nuevo); conservación de
posición de listas (la pantalla no tiene listas).

## Restricciones del pedido

<!-- Condiciones ya impuestas: compatibilidad, límites de alcance, requisitos
de accesibilidad o rendimiento medibles, o una tecnología expresamente exigida.
Ejemplo: Usar Room puede ser una restricción; el diseño de entidades va en PLAN.md.
No conviertas una preferencia del agente en una restricción. -->

- Usar el diálogo de reconocimiento de voz del sistema (`RecognizerIntent`),
  decidido el 2026-12-08.
- Sin el permiso `RECORD_AUDIO` y sin dependencias nuevas.
- La app nunca guarda un movimiento sin «Confirmar» y no contiene claves ni
  llamadas a proveedores de IA (AGENTS.md); dictar no cambia eso.

## Criterios de aceptación

<!-- Resultados observables que permitan decidir si se cumple cada requisito.
Incluye los casos alternativos acordados. No uses Funciona correctamente.
Repite el formato según sea necesario. -->

- **CA-01 · RF-01:** Dado un dispositivo con servicio de voz, cuando se abre
  «Escribir con IA», entonces se ve «Dictar» junto al campo y al tocarlo se abre el
  diálogo de voz del sistema sin que la app pida ningún permiso.
- **CA-02 · RF-02:** Dado un dispositivo sin servicio de voz, entonces «Dictar» no
  se muestra y escribir, «Sugerir» y «Registrar a mano» funcionan como en la 015.
- **CA-03 · RF-03:** Dado el campo vacío, cuando se dicta una frase, entonces el
  campo contiene lo reconocido y el contador lo refleja; dado texto ya escrito,
  cuando se dicta, entonces lo reconocido aparece al final separado por un espacio y
  lo anterior se conserva.
- **CA-04 · RF-03:** Dado un texto dictado, entonces no se pide ninguna sugerencia
  ni se consume cuota hasta tocar «Sugerir».
- **CA-05 · RF-04:** Dado un texto que, con lo dictado, superaría 500 caracteres,
  entonces se añade entero, el contador muestra el exceso como error, «Sugerir»
  está desactivado con el motivo y, al recortar a 500 o menos, se vuelve a activar.
- **CA-06 · RF-06:** Dada una sugerencia en curso, entonces «Dictar» está
  desactivado; al terminar vuelve a estar activo, también con la cuota agotada.
- **CA-07 · RF-07:** Dado el diálogo de voz abierto, cuando se cancela, entonces el
  campo no cambia y no hay aviso; cuando no se reconoce nada o el servicio falla,
  entonces se avisa y el campo no cambia.
- **CA-08 · RF-08:** Dado «Dictar» disponible, entonces el aviso de privacidad
  menciona que la voz la procesa el servicio de voz del dispositivo; sin «Dictar»,
  el aviso es el de la 015.
- **CA-09 · Ciclo de vida:** Dado el diálogo de voz abierto, cuando se recrea la
  pantalla (por ejemplo, al cambiar el tema del sistema) y se termina de dictar, entonces lo reconocido se añade al campo.
- **CA-10 · Accesibilidad:** Con TalkBack, el botón se lee como «Dictar», se
  anuncia el texto añadido y el error; con la fuente máxima nada se corta.

## Cómo se comprueba el comportamiento

<!-- Una fila por criterio: escenario y resultado que debemos comprobar.
La selección de tests, herramientas, comandos y evidencias se desarrolla en PLAN.md.
No marques los criterios como superados durante la especificación. -->

| Criterio | Condiciones y pasos | Resultado esperado |
| --- | --- | --- |
| CA-01 | Emulador o dispositivo con Google; abrir «Escribir con IA» y tocar «Dictar» | Botón visible, diálogo del sistema, sin pedir permiso |
| CA-02 | Dispositivo o simulación sin reconocedor | Sin botón; flujo de la 015 intacto |
| CA-03 | Dictar con el campo vacío y con texto escrito | Texto reconocido al final, lo anterior conservado |
| CA-04 | Dictar y mirar la cuota antes de «Sugerir» | Sin sugerencia ni cambio de cuota |
| CA-05 | Escribir cerca de 500 caracteres, dictar una frase y recortar | Texto completo; error y «Sugerir» desactivado hasta recortar |
| CA-06 | Tocar «Sugerir» y observar «Dictar»; repetir con la cuota agotada | Desactivado durante la sugerencia; activo después |
| CA-07 | Cancelar el diálogo; dictar en silencio o con el servicio sin red ni modelo local | Sin cambios; aviso en el segundo caso |
| CA-08 | Con y sin reconocedor | Aviso ampliado solo con «Dictar» |
| CA-09 | Cambiar el tema del sistema con el diálogo de voz abierto y terminar de dictar | Texto añadido |
| CA-10 | TalkBack y fuente máxima | Botón, texto añadido y error leídos; sin cortes |

## Decisiones pendientes

<!-- Al resolverlas, actualiza las secciones afectadas. Escribe Ninguna cuando
no queden pendientes funcionales ni restricciones por decidir. -->

Ninguna. Resueltas el 2026-12-08: lo dictado que supera 500 caracteres se añade
entero y se recorta a mano (RF-04); «Dictar» solo en «Escribir con IA» y sin
elegir el idioma desde la app.

<!-- ANTES DE SOLICITAR APROBACIÓN
Comprueba que el alcance está acordado, los flujos son coherentes, los puntos
mobile relevantes están cubiertos y cada requisito tiene criterios comprobables.
Resuelve las dudas y los marcadores pendientes. Mantén el diseño técnico en PLAN.md.
-->
