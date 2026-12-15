# Presentación del TFM

Copia versionada de la presentación de FamilyFin AI para el Trabajo Fin de Máster. Tiene 19 diapositivas.

La presentación se edita en Claude: <https://claude.ai/artifact/P1q23BatPBphcEbydzsXfv>. El enlace es privado hasta que se comparta.

Esta carpeta guarda una copia de sus archivos para tener historial y poder revisar los cambios. No es una versión que se pueda abrir por separado: las diapositivas usan elementos del visor de Claude, como `<x-shape>` y `<x-icon>`, y las imágenes se cargan con rutas `/_blob/…`. Para verla, usar el enlace.

- **Versión copiada:** `1797375246-052d`, del 15 de diciembre de 2026.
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

Cada captura se corresponde con una imagen subida a la presentación. Se hicieron en el emulador, en diciembre de 2026, en dos tandas:

- `02` a `06`: con la app de release v1.0 contra producción.
- `08` a `10`: antes, con la versión de desarrollo contra el backend local; sus categorías no tienen icono ni color.

| Captura | Imagen en la presentación | Diapositiva |
| --- | --- | --- |
| `02-dashboard.png` | `/_blob/29584234efd60d96b8aa6eec930ba05e` | `pantallas` |
| `03-movimientos.png` | `/_blob/843933af6633261a36c9458a515e55c2` | `pantallas` |
| `04-reportes.png` | `/_blob/e9b8709cb3f6c5e38d14181040d26fdc` | `pantallas` |
| `05-presupuestos.png` | `/_blob/d3aeb6bb9e9aeda435fa67765809d0b8` | `pantallas` |
| `08-ia-revision.png` | `/_blob/3c3c8c9fb6b6810f84d18a98120c42da` | `pantallas-ia` |
| `06-ia.png` | `/_blob/4e1f4eed016739e0f755ac7c4c7b65fa` | `pantallas-ia` |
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
