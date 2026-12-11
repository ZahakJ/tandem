# La Guía

Esta guía, dentro de Tandem: todas sus páginas, para leer con el mando en la consola, sin necesidad de internet. Se arma con el mismo Markdown que este sitio web cuando se compila Tandem, así que las dos siempre dicen lo mismo.

![La portada de la Guía: la barra de búsqueda, Sigue donde te quedaste en Configurar la AYN Thor, y las tarjetas de la sección Primeros pasos: Primeros pasos, Todos los ajustes, Preguntas frecuentes y solución de problemas, La Guía.](../../site/assets/screenshots/guide/handbook-home.webp "La portada de la Guía")

## Abrirla

- **El dock.** Un Tandem recién instalado tiene la Guía en su dock: el ícono rosa con Pip asomándose sobre un libro. En la portada de la Guía, <kbd>Y</kbd> la agrega al dock o la quita.
- **Ajustes › Juego y sistema › Actualizaciones › Guía.**
- **Saber más** desde cualquier ajuste: resalta una fila en Ajustes y presiona <kbd>Y</kbd>. La Guía se abre en la fila de ese ajuste en [Todos los ajustes](settings.md), iluminada un momento; <kbd>B</kbd> te devuelve a la fila.
- **La cuadrícula de íconos.** **Start › Nuevo › Agregar al inicio…** muestra la Guía junto con las otras apps de Tandem.

## La portada

Las secciones de la guía (Primeros pasos, A jugar, Hazlo tuyo, Biblioteca, Dispositivo), cada una con una tarjeta por página, en el mismo orden que en el sitio web. La tarjeta de arriba busca; debajo, **Sigue donde te quedaste** abre la última página que leíste, justo donde te detuviste.

## Leer una página

Una página se lee igual que aquí: títulos, listas, tablas, las capturas de la guía, notas y consejos, desplegables que se abren, y cada botón dibujado como el botón mismo, en el estilo de indicaciones que elegiste (Xbox, PlayStation, Nintendo o el propio de Tandem). Los enlaces a otras páginas y a una parte de una página se quedan en la Guía; los enlaces a la web abren el navegador.

| Botón | Qué hace |
| --- | --- |
| <kbd>▲</kbd> / <kbd>▼</kbd> | Desplaza |
| <kbd>◀</kbd> / <kbd>▶</kbd> | Elige un enlace, un desplegable o una imagen en pantalla, uno tras otro |
| <kbd>A</kbd> | Abre lo elegido: sigue el enlace, abre o cierra el desplegable, muestra la imagen en grande |
| <kbd>L1</kbd> / <kbd>R1</kbd> | La página anterior o siguiente, en el orden de la guía |
| <kbd>L2</kbd> / <kbd>R2</kbd> | Una pantalla completa arriba o abajo |
| <kbd>Start</kbd> (o <kbd>Y</kbd>) | El índice de la página, y debajo los botones que no caben al costado; <kbd>A</kbd> sobre un título te lleva ahí |
| <kbd>X</kbd> | Busca en todas las páginas |
| <kbd>Select</kbd> | La pantalla de abajo: el índice, o la imagen en la que estás |
| <kbd>B</kbd> | Te devuelve a donde estabas: la página antes de un enlace, la búsqueda, la portada, y luego sale |

El táctil también funciona: toca un enlace, un desplegable o una imagen.

![Todos los ajustes abierto desde Saber más en Intercambiar A y B: su fila en la tabla de Controles, con los botones A, B, X e Y dibujados en el texto, y al costado la parte en la que estás y los botones.](../../site/assets/screenshots/guide/handbook-page.webp "Una página: tablas, enlaces y botones de verdad") ![La pantalla de abajo mientras lees Todos los ajustes: su índice, con Controles iluminado, y los chips Índice e Imagen arriba.](../../site/assets/screenshots/guide/handbook-bottom.webp "La pantalla de abajo: el índice")

El costado de la pantalla muestra la parte en la que estás, cuánto llevas de la página y cuánto tarda en leerse, y cuatro botones: elegir un enlace (o lo que hace <kbd>A</kbd> con él), pasar páginas, el índice y atrás. Los demás esperan debajo del índice. Mientras lees, <kbd>Start</kbd> es de la Guía: abre el índice, igual que abre **Ir a la página** en el manual de un juego; en la portada de la Guía y en la búsqueda abre el panel Start, como en las otras apps de Tandem. Cada página recuerda dónde ibas: si sales y vuelves, incluso después de reiniciar, se abre donde te detuviste.

## La pantalla de abajo

Mientras lees, la pantalla de abajo muestra el índice de la página con la parte en la que estás iluminada, y un toque en un título te lleva ahí. O, con <kbd>Select</kbd> o el chip **Imagen**, muestra en grande la imagen junto a la que estás leyendo, con su pie de foto, para que la pantalla de arriba se quede con el texto.

## Buscar

<kbd>X</kbd> escribe con el teclado del mando; los resultados llegan mientras escribes. Cada palabra que escribes tiene que estar en algún lugar del título de la página, el título de la parte o su texto. No importan las mayúsculas ni los acentos. Cada resultado nombra la página y la parte, con las palabras alrededor de la coincidencia, y <kbd>A</kbd> abre la página justo ahí.

## En tu idioma

Los botones, indicaciones y secciones de la Guía están en el idioma de Tandem. Una página traducida a ese idioma se lee en lugar de la inglesa; las demás páginas se quedan en inglés. Las páginas traducidas viven en `docs/i18n/<language>/guide/` junto a las inglesas en `docs/guide/` ([Traducir](../../../TRANSLATING.md)). Una página en árabe se lee de derecha a izquierda; una página en inglés se sigue leyendo de izquierda a derecha, sea cual sea el idioma.

![Esta página en árabe: el texto y su lista se leen de derecha a izquierda, el panel lateral a la derecha, con los botones Y y B dibujados dentro de las frases en árabe.](../../site/assets/screenshots/guide/handbook-arabic.webp "العربية: una página traducida")

## Cómo se hace

Cuando se compila Tandem, `docs/guide/*.md`, sus traducciones y las capturas que muestran se copian dentro de la app, y Tandem lee ese Markdown por su cuenta. Corrige una página aquí y el próximo Tandem ya la trae. Las páginas y sus imágenes ocupan unos 3 MB de la app (las imágenes se achican con cwebp al compilar).
