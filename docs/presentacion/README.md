# Presentación del TFM

Copia versionada de la presentación de FamilyFin AI para el Trabajo Fin de Máster. Tiene 19 diapositivas.

La presentación se edita en Claude: <https://claude.ai/artifact/P1q23BatPBphcEbydzsXfv>. El enlace es privado hasta que se comparta.

Para verla, abrir el **[PDF de la presentación](FamilyFinAI_Presentacion_TFM.pdf)** (19 diapositivas en 16:9, sin notas del orador), exportado desde el editor el 21 de diciembre de 2026.

La carpeta `deck/` guarda además una copia de los archivos de la presentación para tener historial y poder revisar los cambios. Esa copia no se puede abrir por separado: las diapositivas usan elementos del visor de Claude, como `<x-shape>` y `<x-icon>`, y las imágenes se cargan con rutas `/_blob/…`.

- **Versión copiada:** `1797867382-f26d`, del 21 de diciembre de 2026 (el PDF se exportó de esta versión).

## Contenido

| Ruta | Qué es |
| --- | --- |
| [`FamilyFinAI_Presentacion_TFM.pdf`](FamilyFinAI_Presentacion_TFM.pdf) | La presentación exportada en PDF, para verla sin el editor |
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

- `02` a `06`, `08` y `10`: con la app de release v1.0 contra producción, en la familia de ejemplo «Familia Segura Sanz». La sugerencia de `08` se descartó sin confirmarla. `06` y `10` son de una release sin publicar que ya incluye el arreglo del punto doble del aviso de la cuota (PR #35), así que ahí el aviso termina en «a. m.» y no en «a. m..».
- `09-propuestas.png`: antes, con la versión de desarrollo contra el backend local, porque esa familia no tiene propuestas. Sus categorías no tienen icono ni color.

| Captura | Imagen en la presentación | Diapositiva |
| --- | --- | --- |
| `02-dashboard.png` | `/_blob/7d9c810d873e1030274e89e163a045a6` | `pantallas` |
| `03-movimientos.png` | `/_blob/c5d66a4d4f641278093d2b9ae1995c44` | `pantallas` |
| `04-reportes.png` | `/_blob/7993c281fe0307d84c6283178f2bf917` | `pantallas` |
| `05-presupuestos.png` | `/_blob/c1024c23a9bee46826c87a6de4ff2b7f` | `pantallas` |
| `08-ia-revision.png` | `/_blob/f62cf329be917b0a4ed062f5d2b5d6a7` | `pantallas-ia` |
| `06-ia.png` | `/_blob/4b3e3cbf71560936e908ed16cf77059f` | `pantallas-ia` |
| `09-propuestas.png` | `/_blob/688fbb65c929ff19b63fa3a16f2c7a3c` | `pantallas-ia` |
| `10-asistente.png` | `/_blob/62e1e06d89e6c7fec7391979648127a4` | `pantallas-ia` |

## Enlaces de la diapositiva `demo`

La diapositiva `demo` («Cómo acceder al proyecto») enlaza el APK de la release [v1.0](https://github.com/rocio-plata/FamilyFinAIApp/releases/tag/v1.0) y el [vídeo de demostración](https://drive.google.com/file/d/1MwUxkMbNwI8OwJFvALhu619_9dcRb2A6/view), el mismo de la tabla [*Entrega del proyecto final*](../../README.md#-entrega-del-proyecto-final) del README.

## Cómo actualizar esta copia

1. Editar la presentación en Claude.
2. Copiar aquí los archivos que cambiaron, en `deck/`, con la misma ruta que tienen dentro de `project/` en la presentación.
3. Actualizar la versión copiada al principio de este archivo.
4. Si cambia una captura, sustituir el archivo de `capturas/` y la fila de su tabla.
5. Hacer commit.

En la presentación no deben aparecer credenciales: las de la cuenta de prueba se entregan aparte.
