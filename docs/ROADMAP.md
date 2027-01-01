# Roadmap de implementación

Orden esperado de construcción de la app. Es la guía para decidir **qué
funcionalidad se especifica a continuación**; no reemplaza a la SPEC, el PLAN ni
las TASKS de cada una.

## Cómo usar este documento

- Cada funcionalidad sigue el flujo SDD de `AGENTS.md`: `SPEC.md` → aprobación →
  `PLAN.md` → aprobación → `TASKS.md` → implementación con evidencia.
- Sus documentos viven en `docs/features/<NNN>-<nombre>/`. **El número `NNN` es
  siempre el de la columna «Orden» de este documento** (por ejemplo, la fila 10
  vive en `010-…`). Una funcionalidad nueva se inserta en el orden que le
  corresponda y las posteriores que aún no tienen carpeta se renumeran en el
  mismo cambio; las que ya tienen carpeta nunca cambian de número. Mientras una
  fila no tiene carpeta, su columna «Carpeta» muestra solo el nombre.
- El alcance de cada paso es orientativo: lo fija su SPEC. Si una SPEC cambia el
  alcance o el orden, se actualiza este documento en el mismo cambio.
- Una funcionalidad se especifica cuando los endpoints que necesita existen o su
  contrato está acordado (`docs/backend/api-contract.md`). Si el backend bloquea
  un paso, se registra en la columna **Notas** y se puede adelantar el siguiente
  que no dependa de él.
- Estados: `Pendiente` · `Spec` · `Plan` · `Tareas` · `En curso` · `Hecha`.
  Coinciden con el documento más avanzado aprobado de la funcionalidad.

## Estado general

| Orden | Funcionalidad | Carpeta | Estado | Notas |
| :--: | --- | --- | --- | --- |
| 1 | Andamiaje de la app | `001-scaffold` | Hecha | |
| 2 | Cabecera principal | `002-main-header` | Hecha | Ya usa la sesión real de la 003; su caché se vacía al terminar la sesión. Pendientes de verificar: TalkBack y CA-18 con dos cuentas reales |
| 3 | Autenticación y sesión | `003-auth` | Hecha | BG-01: el registro del backend permite enumerar emails. Sin verificar: CA-03, CA-12 y CA-21 de extremo a extremo y TalkBack con voz |
| 4 | Identidad visual de la app | `004-brand-identity` | Hecha | CA-06 sin verificar: no se logró ver la pantalla de arranque del sistema |
| 5 | Categorías y tags | `005-categories` | Hecha | Listado, alta, edición, archivar, eliminar y tags (con reordenado). BG-01, BG-03 y BG-04: resueltas en el backend (2026-11-24) e incorporadas en la app por la 010. BG-02: el color ya lo guarda el backend y lo usa la 008. BG-05: el backend ya crea 3 categorías de ingreso por defecto. BG-06: el backend emite `FINANCIAL_TRACKING.*` en vez de `FINANCIAL.*`. BG-07: resuelta en el backend, el duplicado se evalúa por tipo. Sin verificar de extremo a extremo: CA-07, los casos «con movimientos» de CA-12 y CA-17, CA-19 con datos de más de 24 h o sin datos, rol Integrante y TalkBack |
| 6 | Medios de pago | `006-payment-methods` | Hecha | Listado, alta, renombrado, archivar, reactivar y eliminar. BG-01: resuelta, el predeterminado propio se ve y cambia en «Mi familia» (ampliación de la 009). BG-02: resuelta en el backend (rama `feat/reactivate-payment-method`); reactivar un archivado añadido por la ampliación del 2026-12-14 (RF-14 a RF-17), probado contra el backend local. BG-04: el backend emite `FINANCIAL_TRACKING.*` en vez de `FINANCIAL.*` (confirmado en ejecución). BG-07: el backend permite renombrar un archivado, que la app no ofrece. Sin verificar de extremo a extremo: CA-14 («Efectivo» es predeterminado), CA-06 (Integrante), el caso «con movimientos» de CA-13 y CA-15 sin copia o con datos de más de 24 h. Sin verificar manualmente: TalkBack, fuente máxima con teclado, foco automático del campo y atrás o tocar fuera con el formulario abierto |
| 7 | Movimientos | `007-financial-items` | Hecha | Listado por mes con resumen, filtro por tipo y subtotales por día; alta, detalle, edición y eliminación; miembros de la familia para mostrar quién registró; moneda de la familia; pestaña seleccionada en `MainViewModel`. Ampliación del 2026-12-01 (RF-18): el monto admite sumas y restas con botones «+» y «−»; probada en el emulador con el backend local. BG-06: el backend no tiene consulta individual y el detalle sale de los meses cargados. BG-07: el backend emite `FINANCIAL_TRACKING.*` en vez de `FINANCIAL.*` (sin comprobar el prefijo real en ejecución). BG-11: el backend no admite movimientos con fecha futura (a pedir). Verificado en el emulador con el backend local (2026-11-17), con los matices de la tabla de `TASKS.md`: CA-01 a CA-11, CA-13, CA-14, CA-16, CA-17, CA-19, CA-20, CA-21, CA-23, CA-25 y CA-26, y la parte propia de CA-24. Sin verificar de extremo a extremo: CA-15 y los casos de otro miembro y «Ex-miembro» de CA-24 (sin segunda cuenta en la familia), CA-12 y CA-22 (medio, categoría o etiqueta archivados por otra sesión), CA-18, CA-16 con datos de más de 24 h, la elección de etiqueta con datos reales y TalkBack |
| 8 | Dashboard | `008-dashboard` | Hecha | Inicio con resumen del mes, gráfico y categorías, comparación con el mes anterior, alta desde una categoría y monto del mes por medio de pago; calculado en la app con los movimientos del mes. Color de categoría elegible (BG-01, resuelta en el backend). Sin verificar: TalkBack y el cambio entre dos familias (ver `TASKS.md`) |
| 9 | Gestión de familias | `009-family-management` | Hecha | Selector con reordenar, crear familia, «Mi familia» (miembros, roles, quitar, salir, moneda e invitaciones enviadas) y familias perdidas. Probada a mano con dos cuentas y con accesibilidad (T-24, T-30, T-31). Ampliación del 2026-12-08 (T-33 a T-38, probada en el emulador): ver y cambiar el medio de pago predeterminado propio en «Mi familia»; el de otros miembros no lo ofrece el backend (BG-11). BG-01, BG-04 y BG-07: resueltas en el backend y verificadas. BG-02: no hay operación para renombrar ni eliminar una familia. No hay ruta para reactivar un medio de pago archivado |
| 10 | Categorías reversibles | `010-categories-reversible` | Hecha | Implementada y probada contra el backend local (2026-11-26): reactivar categorías y tags archivados, «Archivada en …» y reordenar categorías (BG-01, BG-03 y BG-04 de la 005). Sin verificar a mano: CA-07, CA-09, «sin fecha» de CA-13 y TalkBack real (T-15, T-16) |
| 11 | Perfil | `011-profile` | Hecha | Adelantada para poder cerrar sesión. El avatar abre «Perfil»: nombre y correo, editar el nombre, cambiar la contraseña y cerrar sesión con confirmación. Probada contra el backend local (2026-12-01): CA-01 a CA-15 salvo CA-14 (solo por tests) y el caso «sin familias» de CA-01 (por tests). BG-01: cambiar la contraseña no cierra las demás sesiones (confirmado; a pedir al backend). BG-03: la app no renueva la sesión ante la contraseña actual incorrecta. El medio de pago predeterminado propio está en «Mi familia» (ampliación de la 009). Sin verificar: la voz de TalkBack (el emulador no la deja leer) |
| 12 | Notificaciones | `012-notifications` | Hecha | Centro de notificaciones dentro de la app (sin push ni avisos del sistema): invitaciones recibidas, con aceptar y rechazar, y respuestas a las enviadas, con leída/no leída, «Marcar todas como leídas», carga paginada y contador de no leídas en la campana; sustituye a «Invitaciones». Backend resuelto (BG-01 a BG-07 de la 012, mergeado a `main` del backend) y probado en ejecución con dos cuentas (2026-12-01). Sin verificar: invitación vencida vista en la app, leída en un segundo dispositivo, más de 20 notificaciones contra el backend y la voz de TalkBack (ver `TASKS.md`, T-15) |
| 13 | Presupuestos | `013-budgets` | Hecha | Consultar, crear, cambiar, quitar y copiar el mes anterior desde la pestaña (T-01 a T-18, 2026-12-03), con prueba de extremo a extremo con dos cuentas. TalkBack con voz probado por la persona. Sin verificar: copiar desde un mes en otra moneda contra el backend. Backend de presupuestos por mes (`2da8479`, PR 167): en su `main` y desplegado (confirmado el 2026-12-03). BG-10 (acumulados de Reportes, PR 168): corregida y desplegada; falta comprobar si quedan datos descuadrados en producción (no afecta a la app, que no usa Reportes del backend) |
| 14 | Reportes | `014-reports` | Hecha | Desglose con filtros, movimientos de cada monto, comparación entre meses y gráfico (T-01 a T-15, 2026-12-04). Sin verificar: TalkBack con voz (lo prueba la persona) y el cambio de familia en el emulador. Un test de acceso («atrás del sistema») falló en la suite completa y pasa aislado |
| 15 | Registro por texto con IA | `015-ai-text-entry` | Hecha | Implementada y probada de extremo a extremo con IA real y con TalkBack (T-01 a T-18, 2026-12-08): pestaña «IA» (antes «Asistente») con la cuota y las sugerencias pendientes y su propio «+», «Escribir con IA» y revisión con el formulario de la 007 (badge «Sugerido por IA», texto original, avisos de confianza baja y de otra moneda) antes de «Confirmar»; el «+» de Inicio y Movimientos sigue abriendo el alta manual. Brechas del backend BG-01 a BG-10 resueltas en su `main` (`87fa7ef`). Sin verificar en ejecución CA-12 (dos cuentas), CA-19 (cambio de moneda) y la cuota agotada |
| 16 | Dictado por voz en «Escribir con IA» | `016-ai-voice-dictation` | Hecha | Botón «Dictar» que abre el diálogo de voz del sistema y añade lo reconocido al campo, sin permiso de micrófono ni dependencias nuevas (T-01 a T-08, 2026-12-08). Probada en el emulador salvo el dictado con voz real: el micrófono del host no funcionó. Sin verificar: dictado real (CA-03, CA-05 y lo añadido tras recrear de CA-09), reconocimiento en español y TalkBack con voz; los prueba la persona en un dispositivo. Cuando el diálogo de Google muestra su propio error, la app lo recibe como cancelación y no avisa |
| 17 | Registro por recibo con IA | `017-ai-receipt-entry` | Hecha | Foto con la cámara o la galería del sistema desde «Escribir con IA», sin permisos; la app reduce la imagen y quita sus metadatos, y la sugerencia se revisa con la miniatura y el comercio antes de guardar (T-01 a T-13, 2026-12-12; 2078 tests JVM y 738 instrumentados en verde). Probada en el emulador con Groq (`qwen/qwen3.8-27b`) de extremo a extremo, dos cuentas incluidas. Sin verificar a mano: la cuota agotada (cubierta por tests); la persona probó una boleta real con la cámara de un teléfono (2026-12-14); queda TalkBack con voz |
| 18 | Asistente | `018-assistant` | Hecha | «Lo destacado del mes» en la pestaña «IA», calculado en la app sin IA ni cuota (D-02), y chat «Preguntar al Asistente» con «Dictar», cifras de respaldo y la misma cuota diaria que las sugerencias; la conversación no se guarda (T-01 a T-14, 2026-12-12). Backend: `POST …/assistant/questions` (PR 177), BG-01 a BG-09 resueltas. Probada en el emulador con Gemini de extremo a extremo (preguntas encadenadas, por miembro, presupuestos, fuera de alcance, Integrante y dos cuentas). Sin verificar a mano: cuota agotada y servicio caído (503), cubiertos por tests; quedan para la persona el dictado con voz real y TalkBack con voz |
| 19 | Bandeja de propuestas | `019-ai-proposals` | Hecha | Propuestas accionables en la pestaña «IA» (recurrentes que faltan con el alta prellenada, presupuestos del mes según los 3 anteriores y mover movimientos a su categoría habitual, cada una con su revisión), descartes recordados como huella y proyección de cierre de mes en «Lo destacado», calculadas en la app sin IA ni cuota (T-01 a T-15, 2026-12-13). No necesita backend nuevo. Probada en el emulador con el backend local; sin verificar a mano: cuenta Integrante (no hay una segunda cuenta disponible) y TalkBack con voz, cubiertos por tests |
| 20 | Cambiar de mes deslizando | `020-swipe-month` | Hecha | Deslizar hacia un lado sobre Inicio, Movimientos, Presupuestos y Reportes cambia de mes con los límites de las flechas, y todo cambio de mes (también flechas y «Mes actual») anima el contenido bajo el selector (T-01 a T-08, 2026-12-15). Solo presentación, sin backend. Probada en el emulador con el backend local, también con animaciones lentas y desactivadas, recreación, fuente grande y el gesto «atrás» del borde. Sin verificar: la sensación del gesto en un teléfono real y TalkBack con voz. El fallo de `AiTextContentTest.contadorYSugerir_soloConDe1A500Caracteres` en la suite completa, anterior a la 020, quedó corregido en el test |
| 21 | Transferencias entre familias | `021-family-transfers` | Hecha | Tres entregas. **Entrega A, a mano, terminada (T-01 a T-20, 2026-12-26):** alta, consulta, edición y eliminación en las dos familias a la vez, probada en el emulador con el backend local; falta TalkBack con voz. Ya está en `main` en los dos repositorios. **Entrega B, texto y voz:** terminada (T-21 a T-28, 2026-12-27), backend en `feat/ai-transfers` y app en `feature/021-ai-transfers`, con sus pull requests abiertos; falta el dictado con voz real. El backend se despliega antes que la app. **Entrega C, frecuentes:** terminada (T-29 a T-31, 2026-12-27), solo app, en `feature/021-frequent-transfers` |
| 22 | Cambiar el nombre y eliminar una familia | `022-family-edit-delete` | En curso | Backend en producción (PR #198, 2027-01-01). App terminada en `feature/022-family-edit-delete` y web en `feat/family-edit-delete` (015 de la web); faltan sus pull requests |
| 23 | Exportar datos y eliminar la única familia | `family-export` | Pendiente | Pedida por la persona el 2026-12-31, para después de la 022 |

## Detalle por paso

### 1. Andamiaje de la app

Estructura base del proyecto, tema y pantalla principal con barra inferior.

### 2. Cabecera principal

Selector de familia activa, contador de invitaciones pendientes (desde la 012,
de notificaciones sin leer), inicial del
perfil y caché offline de solo lectura. La familia activa vive solo en memoria
de `MainViewModel`.

### 3. Autenticación y sesión

- **Por qué ahora:** todas las funcionalidades necesitan una sesión real y la
  que había era temporal (retirada).
- **Alcance orientativo:** registro, login, almacenamiento seguro de tokens,
  refresh con rotación, cierre de sesión por refresh fallido o reuso, logout.
- **Depende de:** 001.
- **Decisiones que fuerza:** navegación (flujo login → principal), almacenamiento
  seguro de tokens, manejo común de 401 y traducción de `code` de error del
  backend a mensajes.
- **Backend:** Identity.

### 4. Identidad visual de la app

Icono propio del lanzador (adaptativo, redondo y temático), nombre "FamilyFin AI"
y logo de la pantalla de acceso en variantes clara y oscura, en lugar de los de la
plantilla de Android. Queda sin verificar que la pantalla de arranque que dibuja
el sistema muestre el icono nuevo (CA-06).

### 5. Categorías y tags

- **Por qué ahora:** un movimiento necesita una categoría, de la que hereda el
  tipo (gasto o ingreso).
- **Alcance orientativo:** listado por tipo, alta, edición, archivado, tags;
  categorías sin ícono y estado "Archivada".
- **Depende de:** auth.
- **Decisiones que fuerza:** primera funcionalidad que opera sobre la familia
  activa: dónde se comparte ese estado fuera de `MainViewModel`.
- **Backend:** Financial Tracking.

### 6. Medios de pago

- **Alcance orientativo:** listado, alta, renombrado, archivado y eliminación.
  El medio predeterminado es una preferencia del usuario; se ve y cambia en
  «Mi familia» (ampliación de la 009). Se abre desde «Gestionar» en Inicio, como categorías.
- **Depende de:** auth. Puede hacerse en paralelo con categorías.
- **Backend:** Financial Tracking.

### 7. Movimientos

- **Por qué ahora:** es el valor central de la app y la base de dashboard,
  presupuestos, reportes e IA.
- **Alcance orientativo:** alta manual, listado, detalle y edición. Se
  implementó también la eliminación, el filtro por tipo y el resumen del mes.
- **Depende de:** categorías y medios de pago.
- **Decisiones que fuerza:** representación y formato del dinero (entero en la
  unidad menor, nunca `Double`; CLP por defecto) y un formulario de movimiento
  reutilizable por las funcionalidades de IA. Resueltas en la 007: el dinero es
  `Money` con la moneda de la familia (`Family.currency`), el formulario es un
  solo `MovementFormViewModel` para el alta y la edición, y la pestaña
  seleccionada vive en `MainViewModel`.
- **Backend:** Financial Tracking.

### 8. Dashboard

- **Alcance orientativo:** balance del período y categorías con monto. A
  valorar en su spec: que tocar una categoría del resumen abra el alta de un
  movimiento (idea surgida en la 007).
- **Depende de:** movimientos (sin ellos se muestra vacío).
- **Backend:** Financial Tracking.

### 9. Gestión de familias

- **Alcance orientativo:** miembros, roles, invitaciones (enviar, revocar,
  aceptar y rechazar), crear familia, reordenar familias, salir de una familia y
  cambiar su moneda. Completa lo que la cabecera solo muestra.
- **Depende de:** auth.
- **Decisiones que fuerza:** resueltas en la 009: la cabecera es la fuente de verdad de las familias (cambios locales con
  versión por recurso), lo guardado de las familias que se pierden se borra del dispositivo (`retainFamilies`), el selector
  se abre siempre, los correos de los miembros no se guardan y la moneda forma parte de las claves de los ViewModels de
  Movimientos y Dashboard.
- **Backend:** Family & Access.

### 10. Categorías reversibles

- **Alcance orientativo:** reactivar categorías y tags archivados (quedan como
  los últimos de las activas), quitar la advertencia de «irreversible» de la 005,
  mostrar «Archivada en …» y reordenar categorías.
- **Depende de:** categorías (005). Usa lo que el backend publicó el 2026-11-24.
- **Backend:** Financial Tracking.

### 11. Perfil

- **Por qué ahora:** la app ya sabe cerrar sesión (003) pero no tiene un botón
  para hacerlo; se adelanta desde el último lugar del roadmap.
- **Alcance orientativo:** se abre tocando el avatar de la cabecera; ver nombre
  y correo, editar el nombre visible, cambiar la contraseña y cerrar sesión con
  confirmación. El medio de pago predeterminado propio se resolvió después en
  «Mi familia» (ampliación de la 009).
- **Depende de:** auth.
- **Backend:** Identity.

### 12. Notificaciones

- **Alcance orientativo:** la campana de la cabecera abre «Notificaciones»
  (sustituye a «Invitaciones», 009): invitaciones recibidas, con aceptar y
  rechazar, y respuestas a las invitaciones enviadas, con leída/no leída y
  «Marcar todas como leídas». Sin push, sin avisos del sistema y sin otros
  eventos (acordado el 2026-12-01).
- **Depende de:** cabecera (002) y gestión de familias (009).
- **Backend:** Family Access (mergeado a `main`).

### 13. Presupuestos

- **Alcance orientativo:** presupuestos por categoría de gasto independientes
  para cada mes, copia del mes anterior, progreso con aviso por categoría y gasto
  sin presupuesto.
- **Depende de:** categorías y movimientos.
- **Backend:** Budgeting.

### 14. Reportes

- **Alcance orientativo:** desglose de un mes por categoría, etiqueta o medio de
  pago con filtros, acceso a los movimientos de cada monto, comparación con otro
  mes y gráfico de 6 o 12 meses, calculado en la app.
- **Depende de:** movimientos.
- **Decisiones que fuerza:** cómo dibujar los gráficos (donut y barras).
- **Backend:** Financial Tracking (no usa Reporting).

### 15. Registro por texto con IA

- **Alcance orientativo:** texto libre → movimiento sugerido, editable, con
  badge "Sugerido por IA" y confirmación explícita.
- **Depende de:** movimientos (reutiliza su formulario).
- **Backend:** AI Assistance.

### 16. Dictado por voz en «Escribir con IA»

- **Alcance orientativo:** botón «Dictar» en «Escribir con IA» que abre el
  diálogo de voz del sistema y añade lo reconocido al campo de texto; la persona
  sigue tocando «Sugerir» y confirmando como en la 015.
- **Depende de:** registro por texto (015).
- **Decisiones que fuerza:** el diálogo de voz del sistema en lugar de un
  reconocedor propio, para no pedir el permiso de micrófono.
- **Backend:** ninguno nuevo (solo envía texto, como la 015).

### 17. Registro por recibo con IA

- **Alcance orientativo:** foto de recibo → un gasto sugerido por recibo.
- **Depende de:** registro por texto (mismo flujo de confirmación).
- **Decisiones que fuerza:** cámara, permisos y compresión previa al envío. Resueltas en el PLAN de la 017: cámara y
  selector de fotos del sistema sin permisos, `FileProvider` sobre la caché y JPEG de 2048 px sin metadatos.
- **Backend:** AI Assistance.

### 18. Asistente

- **Alcance orientativo:** consultas en lenguaje natural, insights y
  recomendaciones.
- **Depende de:** movimientos; se beneficia de presupuestos y reportes.
- **Backend:** AI Assistance.

### 19. Bandeja de propuestas

- **Por qué ahora:** el chat de la 018 obliga a saber qué preguntar; la pestaña «IA» gana valor si
  propone acciones concretas que se aplican con un toque.
- **Alcance orientativo:** recurrentes que faltan (abre el alta prellenada), presupuestos del mes
  según los 3 anteriores, mover movimientos a su categoría habitual, descartar propuestas y
  proyección de cierre de mes como hallazgo de «Lo destacado».
- **Depende de:** movimientos, presupuestos y la pestaña «IA» (015, 018).
- **Backend:** ninguno nuevo; usa los endpoints existentes de movimientos y presupuestos.

### 20. Cambiar de mes deslizando

- **Alcance orientativo:** deslizar hacia un lado sobre Inicio, Movimientos, Presupuestos y Reportes
  para pasar al mes anterior o al siguiente, con los mismos límites que las flechas y una
  transición corta.
- **Depende de:** dashboard, movimientos, presupuestos y reportes (008, 007, 013, 014).
- **Backend:** ninguno.

### 21. Transferencias entre familias

- **Alcance orientativo:** quien pertenece a dos o más familias registra una vez el dinero que pasa de
  una a otra: un gasto en el origen y un ingreso en el destino, vinculados al editar y eliminar, solo
  entre familias con la misma moneda. A mano, con texto o voz desde «IA», y como propuesta de
  transferencia frecuente.
- **Depende de:** movimientos (007), gestión de familias (009), texto y voz con IA (015, 016) y
  propuestas (019).
- **Decisiones que fuerza:** movimientos relacionados entre familias y quién puede gestionarlos.
- **Backend:** Financial Tracking y AI Assistance (operaciones nuevas, por acordar en el PLAN).

### 22. Cambiar el nombre y eliminar una familia

- **Alcance orientativo:** el Propietario cambia el nombre de la familia o la
  elimina con todos sus datos, tras ver los riesgos y escribir su nombre.
- **Depende de:** gestión de familias (009) y transferencias (021).
- **Decisiones que fuerza:** qué pasa con las transferencias de otras familias.
- **Backend:** Family & Access, con borrado en todos los contextos.

### 23. Exportar datos y eliminar la única familia

- **Alcance orientativo:** exportar los datos de una familia, como copia de
  seguridad y para poder llevarlos a otra base de datos, y permitir eliminar la
  única familia que se tiene, para deshacerse de datos que ya no sirven.
- **Depende de:** eliminar una familia (022), que lo impide con la única.
- **Decisiones que fuerza:** formato del archivo, si también se podrá importar,
  quién puede exportar y cómo queda la persona tras eliminar su única familia.
- **Backend:** por definir en su SPEC.
