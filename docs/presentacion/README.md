# Presentación del TFM

Copia versionada de la presentación de FamilyFin AI para el Trabajo Fin de Máster. Tiene 19 diapositivas.

La presentación se edita en Claude: <https://claude.ai/artifact/P1q23BatPBphcEbydzsXfv>. El enlace es privado hasta que se comparta.

Esta carpeta guarda una copia de sus archivos para tener historial y poder revisar los cambios. No es una versión que se pueda abrir por separado: las diapositivas usan elementos del visor de Claude, como `<x-shape>` y `<x-icon>`, y las imágenes se cargan con rutas `/_blob/…`. Para verla, usar el enlace.

- **Versión copiada:** `1797374138-30e0`, del 15 de diciembre de 2026.
- **Enlace público:** _pendiente_.
- **Copia en PDF:** _pendiente_.

## Contenido

| Ruta | Qué es |
| --- | --- |
| `deck/deck.json` | Índice: título, orden de las diapositivas, secciones y tipografía (Inter) |
| `deck/deck.css` | Estilos compartidos por todas las diapositivas |
| `deck/slides/<id>.html` | Una diapositiva por archivo; su `<aside>` son las notas del orador |
| `capturas/` | Capturas de la app que muestran las diapositivas `pantallas` y `pantallas-ia` |
| [`guion-video.md`](guion-video.md) | Guion del vídeo de demostración, con tiempos, acciones en pantalla y texto para leer |

Orden de las diapositivas:

1. `cover`
2. `origen`
3. `problema`
4. `solucion`
5. `funcionalidades`
6. `pantallas`
7. `ia`
8. `confirmar`
9. `pantallas-ia`
10. `arquitectura`
11. `backend`
12. `app`
13. `stack`
14. `metodologia`
15. `numeros`
16. `seguridad`
17. `demo`
18. `aprendizajes`
19. `cierre`

Las capturas se hicieron en el emulador con la familia de demostración, en diciembre de 2026. Cada una se corresponde con una imagen subida a la presentación:

| Captura | Imagen en la presentación | Diapositiva |
| --- | --- | --- |
| `02-dashboard.png` | `/_blob/ff3cfa7dd5b9adb74aea551fc7d62285` | `pantallas` |
| `03-movimientos.png` | `/_blob/f82af3dd62f2c7ba6bbaa41a7f26bbeb` | `pantallas` |
| `04-reportes.png` | `/_blob/65c2b0e1b391fead5ad508d4df01b388` | `pantallas` |
| `05-presupuestos.png` | `/_blob/ba00bff546335ce8222f7073e998d9ef` | `pantallas` |
| `08-ia-revision.png` | `/_blob/3c3c8c9fb6b6810f84d18a98120c42da` | `pantallas-ia` |
| `06-ia.png` | `/_blob/4cf498038ac4bf3a0f2968326b093b6c` | `pantallas-ia` |
| `09-propuestas.png` | `/_blob/688fbb65c929ff19b63fa3a16f2c7a3c` | `pantallas-ia` |
| `10-asistente.png` | `/_blob/66d6c556d23e4c000733eef7c81b704f` | `pantallas-ia` |

## Pendiente de completar

La diapositiva `demo` («Cómo acceder al proyecto») todavía tiene un hueco:

- **Vídeo:** `[Enlace al vídeo]`, el enlace público al vídeo de demostración.

El APK ya está enlazado a la release [v1.0](https://github.com/rocio-plata/FamilyFinAIApp/releases/tag/v1.0).

Cuando esté el vídeo, también hay que rellenar su fila _Pendiente_ en [*Entrega del proyecto final*](../../README.md#-entrega-del-proyecto-final) en el README.

## Cómo actualizar esta copia

1. Editar la presentación en Claude.
2. Copiar aquí los archivos que cambiaron, en `deck/`, con la misma ruta que tienen dentro de `project/` en la presentación.
3. Actualizar la versión copiada al principio de este archivo.
4. Si cambia una captura, sustituir el archivo de `capturas/` y la fila de su tabla.
5. Hacer commit.

En la presentación no deben aparecer credenciales: las de la cuenta de prueba se entregan aparte.
