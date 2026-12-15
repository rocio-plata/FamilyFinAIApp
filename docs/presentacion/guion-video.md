# Guion del vídeo del TFM

Vídeo de unos **7 minutos** que explica FamilyFin AI. Lo que pide la entrega (requisito 5 del documento del TFM):

- grabar la pantalla mientras se explica (obligatorio);
- salir en cámara es opcional;
- publicarlo en una URL pública y enlazarla en la documentación.

**Qué se graba:** la app de release ([v1.0](https://github.com/rocio-plata/FamilyFinAIApp/releases/tag/v1.0)) en el emulador o en un teléfono, contra el backend de producción. Algunas diapositivas de la [presentación](README.md) acompañan la parte técnica. La voz va encima y la cámara es opcional: al principio y al final, en una esquina.

Cada bloque tiene tres partes:
- **En pantalla:** lo que hay que tocar.
- **Locución:** el texto para leer. Está escrito para decirlo en voz alta; cámbialo a tu manera de hablar.
- **Si falla:** qué hacer si algo no sale.

El tiempo de cada bloque es orientativo. Unas 130 palabras por minuto, con pausas para que se vea cada paso.

| Bloque | Tiempo | Qué se ve |
| --- | --- | --- |
| 1. Presentación | 0:00–0:30 | Diapositiva de portada, después la pantalla de acceso |
| 2. Dos familias | 0:30–1:15 | Selector de familias |
| 3. El día a día | 1:15–2:30 | Inicio, alta de un gasto, Movimientos, deslizar de mes |
| 4. Entender el mes | 2:30–3:30 | Reportes y Presupuestos |
| 5. La IA propone | 3:30–5:15 | Escribir con IA, Dictar, Recibo, Asistente |
| 6. Lo que la app hace sola | 5:15–5:45 | Lo destacado del mes |
| 7. Cómo está hecho | 5:45–6:30 | Diapositivas de arquitectura, metodología y cifras |
| 8. Cierre | 6:30–7:00 | Diapositiva «Cómo acceder al proyecto» y cierre |

---

## Antes de grabar

- **Despertar el backend.** Unos minutos antes, abre `https://familyfinai-backend.onrender.com/health` o la app. El plan gratuito de Render tarda cerca de un minuto en arrancar y esa espera no debe salir en el vídeo.
- **Datos de la familia compartida.** El guion está pensado para «Familia Segura Sanz» tal como está en diciembre de 2026: mes en curso con movimientos y meses anteriores cargados, para que Reportes compare y el gráfico tenga barras. Comprueba antes que sigue así:
  - en Presupuestos, «Servicios» sale «Cerca del límite»;
  - en «Lo destacado del mes» sale la proyección de «Comestibles» («A este ritmo, … superará su presupuesto alrededor del día …»).

  Esta familia no tiene propuestas, así que el vídeo no las enseña: quedan en la diapositiva de capturas.
- **La cuenta.** Usa una cuenta con su familia personal y la compartida. Comprueba que la personal existe y tiene dos o tres movimientos distintos, para que se note el cambio en el bloque 2.
- **Ensayar la IA.** Prueba antes, en esa misma cuenta:
  - el texto del bloque 5;
  - la frase que vas a dictar;
  - la foto del recibo;
  - la pregunta al Asistente sobre la tarjeta de crédito.

  Quédate con lo que responda bien. Cada intento gasta cuota diaria, así que no ensayes justo antes de grabar ese bloque.
- **La foto del recibo.** Tenla ya en la galería del emulador o del teléfono, sin datos personales (RUT, nombre, tarjeta).
- **Pantalla limpia.** Activa el modo demo de la barra de estado (hora fija, batería llena), quita las notificaciones y pon el idioma en español.
- **Grabar por bloques.** Si un paso de IA tarda o falla, repites solo ese bloque y montas después.
- **Nada de credenciales en pantalla.** Graba el inicio de sesión con la contraseña oculta, o empieza con la sesión ya iniciada.

---

## 1. Presentación · 0:00–0:30

**En pantalla:** diapositiva de portada (`cover`) y después la app en la pantalla de acceso, iniciando sesión.

**Locución:**

> Hola, soy Rocío Plata y este es mi Trabajo Fin de Máster del Máster de Desarrollo con IA de BIG school: FamilyFin AI.
>
> Es una app Android para que una familia lleve una sola economía compartida, cada persona desde su propio teléfono. Tiene inteligencia artificial para registrar y analizar los gastos, con una regla que no se rompe nunca: la IA propone y tú confirmas.

**Si falla:** si el inicio de sesión tarda, corta y empieza el bloque 2 con la sesión ya abierta.

## 2. Dos familias · 0:30–1:15

**En pantalla:**
1. Toca la cabecera para abrir el selector de familias.
2. Cambia de «Mis finanzas personales» a la familia compartida.
3. Deja ver un momento cómo cambian los datos de Inicio.

**Locución:**

> El proyecto nace de una necesidad personal: quería llevar las cuentas de mi familia sin perder mi contabilidad personal.
>
> Por eso, en FamilyFin AI una persona puede estar en varias familias. Al registrarte se crea tu familia personal, y puedes crear otras o aceptar invitaciones. Cada familia tiene sus propias categorías, medios de pago, presupuestos y moneda, y lo de una nunca aparece en la otra.
>
> Cambio de familia con un toque y toda la app pasa a mostrar la compartida.

## 3. El día a día · 1:15–2:30

**En pantalla:**
1. **Inicio:** el dashboard del mes con el gráfico de anillo y las tarjetas por categoría y por medio de pago.
2. **Alta manual:** toca «+».
   - En el monto escribe una suma, por ejemplo `12000+3500`, y deja ver el resultado.
   - Elige categoría y medio de pago y guarda.
3. **Movimientos:** el gasto recién creado aparece arriba, con quién lo registró.
4. **Cambio de mes:** desliza hacia la derecha para ver el mes anterior, y después vuelve.

**Locución:**

> Esta es la pantalla de inicio: lo que entró y salió este mes, en qué categorías y con qué medios de pago.
>
> Registrar un gasto a mano es rápido. Puedo escribir una suma directamente en el monto, por ejemplo una compra en dos partes, y la app me da el total.
>
> En Movimientos aparece al instante, con quién lo registró. Para cambiar de mes basta con deslizar.
>
> Un detalle importante: el dashboard no se pide al servidor, se calcula en el teléfono a partir de los movimientos. Por eso coincide siempre con la lista, se actualiza al momento y funciona también sin conexión.

## 4. Entender el mes · 2:30–3:30

**En pantalla:**
1. **Reportes:** los gastos del mes agrupados por categoría y comparados con el mes anterior.
   - Cambia la agrupación a medio de pago.
   - Baja hasta el gráfico mes a mes.
   - Toca un monto para ver sus movimientos.
2. **Presupuestos:** el resumen y las barras por categoría, con «Servicios» cerca del límite.

**Locución:**

> Anotar es la mitad. La otra mitad es entender a dónde se va el dinero.
>
> En Reportes comparo este mes con el anterior, agrupo por categoría, etiqueta o medio de pago, y veo la tendencia de los últimos meses. Si toco un monto, veo exactamente qué movimientos lo forman.
>
> En Presupuestos cada categoría tiene un límite para el mes. La app me avisa cuando llego al 80 %, como aquí con Servicios, y cuando lo supero.

**Si falla:** si la categoría cerca del límite ya no es Servicios, cambia el nombre en la locución.

## 5. La IA propone · 3:30–5:15

**En pantalla:**
1. **Escribir con IA:** pestaña «IA», «+».
   - Escribe `almuerzo 12 lucas ayer con débito` y toca «Sugerir».
   - Se abre «Revisar sugerencia» con el badge «Sugerido por IA». Señala el tipo, el monto, la categoría y la fecha de ayer.
   - Toca «Confirmar».
2. **Dictar:** vuelve a «Escribir con IA», toca «Dictar» y di una frase corta. Enseña el texto dictado en el campo; no hace falta sugerir otra vez.
3. **Recibo:** «Recibo», «Elegir de la galería» y la foto. Toca «Sugerir desde el recibo». Enseña la revisión con la miniatura y el comercio, y descarta o confirma.
4. **Asistente:** «Preguntar al Asistente» y pregunta «¿Puedes decirme cuánto hemos gastado en la tarjeta de crédito y hacer el desglose de los movimientos?». Deja ver la respuesta: el total y una cifra por categoría, con su respaldo debajo.

**Locución:**

> Ahora, la inteligencia artificial. Registrar cada gasto a mano cansa, así que la app me deja contarlo con mis palabras.
>
> Escribo «almuerzo 12 lucas ayer con débito». La IA entiende que es un gasto de 12.000 pesos, en restaurantes, de ayer, pagado con débito. Pero no guarda nada: me abre el mismo formulario del alta manual, marcado como sugerido por IA, para que lo revise. Solo cuando toco Confirmar se convierte en un movimiento.
>
> También puedo dictarlo. Uso el dictado del propio teléfono, así que la app no pide permiso de micrófono.
>
> O fotografiar un recibo. Antes de enviarla, la app reduce la foto y le quita los metadatos, y no la guarda en el teléfono. La IA lee el comercio, el total y la fecha, y otra vez soy yo quien confirma.
>
> Y por último, el Asistente. Le pregunto cuánto hemos gastado con la tarjeta de crédito y que me haga el desglose. Me da el total y lo reparte por categoría, y las cifras cuadran. No las inventa el modelo: las calcula el backend con los datos reales de la familia, y el modelo solo redacta la respuesta citándolas. Además, trata los nombres y las preguntas como datos, no como órdenes; lo probé con intentos de inyección.

**Si falla:**
- Si la IA no entiende «lucas», usa «almuerzo 12.000 ayer con débito» y cambia la locución.
- Si un paso tarda más de unos segundos, corta y repite ese paso.
- La respuesta del Asistente cambia de una vez a otra (a veces se despide con «¡Un abrazo!»). Lo que importa son las cifras: señala el total al decir «las cifras cuadran».

## 6. Lo que la app hace sola · 5:15–5:45

**En pantalla:** pestaña «IA», arriba, «Lo destacado del mes». Señala:
1. «Servicios» cerca de su presupuesto;
2. la proyección de «Comestibles»;
3. los totales del mes comparados con el anterior y el mayor gasto.

**Locución:**

> No todo necesita un modelo de lenguaje. Lo destacado del mes se calcula en el teléfono, sin IA y sin gastar cuota.
>
> Me avisa de los presupuestos que están cerca del límite y proyecta cómo cerrará el mes: a este ritmo, Comestibles superará su presupuesto alrededor del día 20. También detecta propuestas, como un gasto que se paga todos los meses y este mes falta, y siempre las reviso antes de aplicarlas.

**Si falla:** si la proyección es de otra categoría o de otro día, cambia la locución por lo que se vea.

## 7. Cómo está hecho · 5:45–6:30

**En pantalla:** tres diapositivas, unos 15 segundos cada una:
1. `arquitectura` («Dos repositorios, un solo sistema»);
2. `metodologia` («Spec-Driven Development con agentes de IA»);
3. `numeros` («El proyecto en números»).

Opcional: unos segundos de `docs/features/` en GitHub.

**Locución:**

> Por dentro son dos repositorios.
>
> La app está hecha en Kotlin con Jetpack Compose. No tiene ninguna clave: todo pasa por un backend en Node.js con Fastify, organizado con DDD y arquitectura hexagonal, con PostgreSQL en Neon y desplegado en Render. El backend es el único que habla con los modelos de IA, Groq y Gemini, con una cuota diaria por persona.
>
> Lo construí con Spec-Driven Development y un agente de IA, Claude Code. Primero la especificación, luego el plan y luego tareas pequeñas, cada una con la evidencia de sus pruebas. Yo aprobaba cada paso antes de seguir.
>
> El resultado son veinte funcionalidades, más de dos mil doscientas pruebas en la app y casi setecientos commits.

## 8. Cierre · 6:30–7:00

**En pantalla:** diapositiva `demo` («Cómo acceder al proyecto») y, para terminar, la diapositiva de cierre (`cierre`).

**Locución:**

> Puedes instalar la app desde la release de GitHub, en Android 14 o superior, y el código de los dos repositorios es público. Todos los enlaces están en el README.
>
> Lo siguiente sería una versión web que use el mismo backend, para registrar desde el computador, y notificaciones push.
>
> Gracias por verlo.

---

## Después de grabar

1. Sube el vídeo a YouTube (como «No listado» si no quieres que aparezca en búsquedas; sigue siendo público con el enlace) o a Drive con acceso para cualquiera con el enlace.
2. Si confirmaste la sugerencia del bloque 5, borra ese movimiento de la familia si no lo quieres conservar.
3. Pon el enlace en:
   - la diapositiva `demo`, sustituyendo `[Enlace al vídeo]`;
   - su copia en `docs/presentacion/deck/slides/demo.html`;
   - el README principal, en la fila «Vídeo de demostración».
4. Comprueba el enlace en una ventana de incógnito.
