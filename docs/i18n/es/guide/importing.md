# Importar desde Cocoon y ES-DE

Cambiarte a Tandem no debería costarte los títulos, descripciones, favoritos y tiempo de juego que juntaste en otro lado. Tandem lee los archivos `gamelist.xml` que escribe ES-DE y exporta Cocoon, y los suma a su propia biblioteca.

## Cuándo pasa

La importación corre sola una vez, y de nuevo cada vez que se lo pides:

- **Automáticamente, una vez,** la primera vez que Tandem busca tus juegos.
- **Cada vez que se lo pides,** con **Ajustes › Tandem › Tus datos › Importar detalles de juegos**. Vuelve a correrla después de escrapear más juegos en ES-DE o de hacer un respaldo nuevo en Cocoon.

Importar nunca toca los archivos que lee, y tu frontend anterior sigue funcionando.

## Dónde busca Tandem

Para cada sistema, Tandem revisa estos lugares y usa todos los archivos que encuentra:

| Fuente | Ubicación |
| --- | --- |
| Un gamelist junto a los juegos | `ROMs/<system folder>/gamelist.xml` |
| ES-DE | `ES-DE/gamelists/<system>/gamelist.xml` en el almacenamiento interno o en una tarjeta SD |
| Cocoon | La carpeta `ROMs/backups/cocoon_backup_*` más reciente, en `categories/metadata/<system>/gamelist.xml` |

`<system>` es el `id` del sistema o uno de sus nombres `art` de [`platforms.json`](platforms.md), así que para la 3DS sirven tanto `n3ds` como `3ds`.

> [!TIP]
> Para importar desde Cocoon, primero haz un respaldo en Cocoon y asegúrate de que quede guardado en `ROMs/backups/`.

## El arte de ES-DE se queda donde está

Tandem muestra las imágenes, los videos y los manuales que escrapeó ES-DE directamente desde la carpeta de ES-DE. No se copia nada, y Tandem nunca escribe, renombra ni borra nada ahí.

- **Dónde:** `ES-DE/downloaded_media` en la raíz del almacenamiento interno o de una tarjeta SD, o la carpeta indicada en ES-DE como **Game media directory**.
- **Lo que escrapees después en ES-DE** aparece tras el siguiente escaneo, sin importar nada.
- **Lo tuyo va primero:** el arte que elegiste en Tandem, luego el de tus carpetas de juegos y `ROMs/downloaded_media`, y después el de ES-DE.

¿No quieres todo? **ES-DE y Cocoon**, en los ajustes de la biblioteca, tiene un interruptor para las imágenes, los vídeos y los detalles de cada app. Lo desactivado deja de leerse y mostrarse; no se borra nada y al activarlo vuelve todo. Los favoritos y el tiempo de juego se quedan.

## Qué se trae

Cada entrada `<game>` se empareja con un juego de tu biblioteca por **nombre de archivo**, así que los archivos tienen que ser los mismos que vio el otro frontend. Se traen títulos, descripciones, géneros, favoritos, historial de juego y arte.

<details>
<summary>Qué campo del gamelist llena cada campo de Tandem</summary>

| Campo de Tandem | Se lee de |
| --- | --- |
| Título | El título propio de Cocoon, o `name` |
| Descripción | `desc` |
| Géneros | `genre`, separado por `;`, `,` y `/` |
| Desarrollador, editor | `developer`, `publisher` |
| Año | los primeros cuatro dígitos de `releasedate` |
| Jugadores, valoración | `players`, `rating` |
| Favorito, oculto | `favorite`, `hidden` |
| Veces jugado, última partida | `playcount`, `lastplayed` |
| Tiempo de juego | El tiempo de juego de Cocoon |
| Portada | La portada local de Cocoon, o `image`, o `thumbnail` |
| Imagen destacada | La imagen destacada local de Cocoon, o `fanart` |
| Logo | El logo local de Cocoon, o `marquee` |
| Captura | La captura de juego o de título de Cocoon, o `screenshot` |

Las rutas del arte pueden ser relativas al gamelist (`./media/…`), empezar con `~/`, ser absolutas o ser enlaces de contenido al almacenamiento interno. Tandem solo guarda una ruta si el archivo de verdad está ahí.

</details>

## Qué gana cuando los dos tienen un valor

Tandem nunca sobrescribe lo que ya tiene:

- **Texto y arte** (títulos, descripciones, géneros, etc.): el valor de Tandem se queda si tiene uno; la importación solo llena los huecos.
- **Favorito y oculto**: un juego es favorito si cualquiera de los dos lados lo dice en la primera importación; las siguientes importaciones dejan los favoritos como los pusiste en Tandem. Oculto funciona igual en cada importación: un gamelist puede ocultar un juego, pero nunca volver a mostrarlo.
- **Veces jugado, tiempo de juego y última partida**: gana el valor más alto, así que el historial de ambos lados no se cuenta doble, y tampoco se pierde.

## Temas de Cocoon

Tu look de Cocoon también se puede venir contigo.

Los paquetes de tema que descargaste en Cocoon (en `ROMs/themes`) aparecen solos en **Ajustes › Hazlo tuyo › Descubrir › Paquetes de tema**, con sus fondos, íconos de sistemas, imágenes destacadas y logos. También puedes importar un paquete desde una carpeta o un `.zip`. Mira [Temas](themes.md) para saber qué lee Tandem de un paquete, y el [ejemplo del formato](../../../example-cocoon-theme.json).

**Ajustes › Tandem › Tus datos › Importar configuración de Cocoon** va más allá: de tu respaldo de Cocoon más reciente se trae la organización de la cuadrícula del inicio, las carpetas, el paquete de tema y los valores de apariencia. **Deshacer importación de Cocoon** deja todo como estaba.

## Para el otro lado

Irte es igual de fácil. Los datos de Tandem son JSON sencillo: **Ajustes › Tandem › Tus datos › Respaldar** los escribe en una carpeta con fecha dentro de `ROMs/tandem/backup/`, y cualquier herramienta puede leerlos. Mira [Respaldar y restaurar](library.md#back-up-and-restore).
