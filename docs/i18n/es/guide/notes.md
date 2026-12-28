# Notas

Las notas sirven para apuntar cosas mientras juegas: qué significa un glifo, dónde estaba la llave, qué te falta por hacer. Cada juego tiene su propio cuaderno, y cada nota es un simple archivo Markdown en `ROMs/notes`, tuyo para leerlo y editarlo donde quieras.

## Abrir las notas

Hay tres caminos, según dónde estés.

- **Desde un juego:** <kbd>Y</kbd> › **Notas** sobre cualquier juego abre el cuaderno de ese juego.
- **Mientras juegas:** toca **Notas** entre las herramientas del compañero en la pantalla de abajo (si estás en el arte del juego, primero su pestaña **Compañero**). Muestra ahí el cuaderno del juego, con el táctil, mientras el juego se queda con el mando. Mira [Mientras juegas](#while-playing).
- **La app Notas** en la cuadrícula del inicio enumera todos los cuadernos: primero **General**, luego el juego al que estás jugando, luego cada juego con notas (los más recientes primero), y al final tus propios cuadernos.

## Una nota

Una nota puede mezclar texto, listas, glosarios, bocetos e imágenes como quieras.

| Parte | Qué es | En el archivo |
| --- | --- | --- |
| Texto | Párrafos, encabezados, listas, citas, código: cualquier Markdown | Tal como lo escribiste |
| Elementos de lista | Márcalos a medida que avanzas | `- [ ] item`, `- [x] done` |
| Glosario | Una tabla, con Símbolo y Significado para empezar; cada símbolo se puede dibujar | Una tabla Markdown, con los dibujos como imágenes en sus celdas |
| Bocetos | Un dibujo sobre papel | Una imagen: `![](Name.assets/sketch-….png)` |
| Capturas e imágenes | La pantalla del juego, o una imagen de la Galería, con dibujos encima y recortada si quieres | Una imagen |

**+ Nota**, **+ Lista**, **+ Glosario** y **+ Boceto** empiezan cada uno una nota de ese tipo, pero cualquier nota puede tener de todo. Las notas nuevas se llaman según lo que son y cuándo se crearon (“Glosario 3 nov 14.02”); puedes renombrarlas cuando quieras.

## En la pantalla de arriba

En la pantalla de arriba recorres cuadernos y notas con el mando.

| Dónde | Botón | Qué hace |
| --- | --- | --- |
| Cuadernos | <kbd>A</kbd> | Abre el cuaderno |
|  | <kbd>X</kbd> | Nota nueva en General, o un cuaderno nuevo |
|  | <kbd>Y</kbd> | Abrir, Nueva nota aquí, Renombrar (tus propios cuadernos), Borrar cuaderno (solo uno vacío, mantén <kbd>A</kbd>) |
|  | <kbd>Select</kbd> | Busca en todas las notas (títulos y texto); la etiqueta de arriba borra la búsqueda |
| Un cuaderno | <kbd>A</kbd> | Abre la nota |
|  | <kbd>X</kbd> | Nota nueva: Nota, Lista, Glosario o Boceto (también las etiquetas de arriba) |
|  | <kbd>Y</kbd> | Renombrar, Mover a otro cuaderno, Borrar (mantén <kbd>A</kbd>) |
|  | <kbd>B</kbd> | Vuelve a los cuadernos |
| Una nota | <kbd>A</kbd> | Edita la parte resaltada: el texto abre el teclado, un elemento de lista se marca, una imagen se abre para dibujarle encima, una entrada de glosario abre sus celdas; sobre el título, renombra la nota |
|  | <kbd>X</kbd> | Agrega texto, elementos de lista, una entrada de glosario, un boceto o una imagen de la Galería, después de la parte resaltada |
|  | <kbd>Y</kbd> | Las opciones de esa parte: editar, pie de foto, subir o bajar, borrar (Deshacer durante 6 segundos); en un glosario, también sus encabezados, una columna nueva o borrarlo; sobre el título, Borrar nota (mantén <kbd>A</kbd>) |
|  | <kbd>B</kbd> | Vuelve al cuaderno |

**Para escribir** se usa el teclado de Android.

- <kbd>Start</kbd> (o Listo en el teclado) guarda lo que escribiste.
- <kbd>B</kbd> guarda el texto de una nota, y deja un nombre como estaba.
- Mientras agregas elementos de lista, cada Listo te pide el siguiente; deja uno vacío para terminar.

**Los glosarios** están hechos para símbolos: dibuja el glifo, escribe lo que crees que significa y corrígelo cuando sepas más. Una entrada de glosario abre sus celdas: <kbd>A</kbd> escribe en una, <kbd>Y</kbd> (o una pulsación larga) dibuja en ella, sobre una hoja cuadrada.

**El táctil** funciona en todas partes: toca para resaltar, toca otra vez para editar, mantén presionado para ver las opciones.

## Dibujar

Los bocetos, los símbolos del glosario y las marcas sobre capturas usan el mismo lienzo. Un dedo dibuja en cualquiera de las dos pantallas; con el mando:

| Botón | Qué hace |
| --- | --- |
| Cruceta | Mueve el cursor (más rápido si la mantienes) |
| <kbd>A</kbd> | Baja el lápiz, o lo levanta |
| <kbd>Y</kbd> | Siguiente herramienta: Lápiz, Borrador (borra trazos enteros), Recortar (arrastra para marcar la parte que se queda) |
| <kbd>L1</kbd> / <kbd>R1</kbd> | Tinta: negra, roja, azul, verde, dorada |
| <kbd>L2</kbd> / <kbd>R2</kbd> | Más fino o más grueso |
| <kbd>X</kbd> / <kbd>Select</kbd> | Deshacer / Rehacer |
| <kbd>Start</kbd> o <kbd>B</kbd> | Guarda y cierra |

Toca **Descartar** para salir sin guardar.

<details>
<summary>Qué pasa con la imagen original, y con tus trazos</summary>

Dibujar sobre una captura o una imagen conserva la original tal como estaba: la copia marcada (`…-marked.png`) la reemplaza en la nota, y la original se queda en la carpeta de la nota. Cada dibujo guarda sus trazos al lado (`….strokes.json`), así que vuelve a abrirse para seguir, con deshacer incluido y el recorte todavía ajustable (**Imagen completa** lo quita).

</details>

## Mientras juegas

En la pantalla de abajo, **Notas** muestra las notas del juego con el táctil, para que el juego se quede con el mando.

- **+ Captura** crea una nota nueva con una captura del juego, tomada en ese momento; dentro de una nota, **+ Captura** le agrega una. Toca la captura para encerrar la pista en un círculo o recortarla. Esto requiere [acceso al dispositivo](resume.md), igual que el botón Captura del compañero.
- **+ Nota**, **+ Lista**, **+ Glosario** y **+ Boceto** empiezan notas; dentro de una nota, **+ Texto**, **+ Elemento**, **+ Entrada** y **+ Boceto** le agregan cosas.
- **Toca** un texto para editarlo, un elemento de lista para marcarlo, una imagen para dibujarle encima. En un glosario, toca un símbolo para dibujarlo y un significado para escribirlo (mantén presionada una celda para lo otro). Mantén presionada cualquier parte para ver **Arriba**, **Abajo**, **Borrar** y más.
- Toca el nombre de la nota para renombrarla. **‹** retrocede un paso; **‹ Compañero** vuelve al compañero.

> [!NOTE]
> Al escribir aparece el teclado de Android, que necesita el mando mientras está en pantalla. Cuando terminas, Tandem le devuelve el mando al juego (con acceso al dispositivo; sin él, toca la pantalla del juego).

La pantalla de abajo no se atenúa mientras las notas están abiertas.

## Dónde se guardan

Cada cuaderno es una carpeta en `ROMs/notes`, y cada nota un archivo Markdown con una carpeta `.assets` para sus imágenes:

```text
ROMs/notes/
  General/
    Shopping.md
  Chants of Sennaar/
    .game                     which game this notebook belongs to
    Glyphs.md
    Glyphs.assets/            the note's pictures
      shot-2026-11-03_14-02-11.png
      symbol-2026-11-03_14-05-40.png
      symbol-2026-11-03_14-05-40.strokes.json
```

Los enlaces a las imágenes son relativos, así que puedes copiar un cuaderno a cualquier lado y se sigue abriendo en cualquier app de Markdown (Obsidian, Markor, un editor de texto).

> [!IMPORTANT]
> Las notas no forman parte de los respaldos de Tandem (ya son archivos tuyos), y desinstalar Tandem las deja donde están. Las notas del diario son otra cosa: una línea por sesión de juego o por juego, guardadas con los datos de Tandem. Mira [Privacidad](privacy.md).

<details>
<summary>Renombrar, editar a mano y juegos ocultos</summary>

- El cuaderno de un juego lleva el nombre del juego (con su sistema cuando dos juegos comparten título) y se vuelve a encontrar por su archivo `.game`, así que puedes renombrar la carpeta. Una carpeta que creaste a mano con el nombre del juego pasa a ser su cuaderno.
- Renombrar o mover una nota se lleva su carpeta `.assets` y sus enlaces. Borrar una nota también borra su carpeta `.assets`.
- Los archivos que agregas o cambias tú aparecen la próxima vez que se abre la lista. El Markdown para el que Tandem no tiene una vista especial se queda tal como lo escribiste; cuando Tandem guarda una nota, solo ordena el espaciado entre partes, las marcas de lista (`- [ ]`) y las tablas.
- Las notas de juegos ocultos no aparecen en la app Notas mientras los juegos ocultos estén ocultos, igual que los juegos mismos. Los archivos siguen en `ROMs/notes`, donde cualquier app con acceso al almacenamiento puede leerlos.

</details>
