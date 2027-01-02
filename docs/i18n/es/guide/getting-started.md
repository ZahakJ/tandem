# Primeros pasos

Instala Tandem, muéstrale dónde están tus juegos y responde unas preguntas en el primer inicio. Te toma unos minutos.

## Qué necesitas

Cuatro cosas, y solo las tres primeras son obligatorias.

- Una consola Android con **Android 11 o posterior**. Tandem está pensado para dispositivos de dos pantallas como la AYN Thor, y también funciona con una sola.
- Tus juegos, en cualquier carpeta del dispositivo o de una tarjeta SD (mira [más abajo](#put-your-games-in-place)).
- Los emuladores que quieras usar, instalados y abiertos al menos una vez. Los que Tandem reconoce de entrada están en [Sistemas y emuladores](platforms.md#what-comes-built-in).
- Opcional: [Shizuku](https://shizuku.rikka.app/), si quieres que tus juegos [continúen](resume.md) justo donde los dejaste.

> [!NOTE]
> Tandem no trae juegos, archivos BIOS ni emuladores. Solo consigue un emulador cuando se lo pides, directo de quien lo hace, y solo descarga juegos de tu propia PC, si la conectas.

## Instala la app

- **GitHub Releases.** Desde tu consola, descarga el `tandem-<version>.apk` más reciente de la [página de versiones](https://github.com/ZahakJ/tandem/releases/latest) y ábrelo. Android te pregunta una vez si tu navegador o tu administrador de archivos puede instalar apps: permítelo.
- **Obtainium.** [Obtainium](https://obtainium.imranr.dev/) instala apps directo desde GitHub y las mantiene al día. Toca **Add app**, pega `https://github.com/ZahakJ/tandem` y toca **Add**. A partir de ahí, te avisa cuando sale una versión nueva.

Todos los APK de cada versión están firmados con la misma clave, así que las actualizaciones se instalan encima de la versión anterior y conservan tus datos.

### Actualizaciones de software

Si lo instalaste desde GitHub Releases, Tandem se mantiene al día solo, y **nada se instala hasta que tú lo digas**.

Cada pocas horas, mientras Tandem está abierto, le pregunta a GitHub el número de su última versión (no se envía nada más). Cuando hay una más nueva:

- un mensaje te avisa una sola vez (**Ya salió Tandem 0.6.1 · abre Start para actualizar**), nunca encima de un juego;
- una discreta fila **Ya salió Tandem 0.6.1** te espera en el panel Start hasta que actualices.

![El panel Start con una fila que avisa de que salió un nuevo Tandem.](../../../../site/assets/screenshots/guide/update-start-row.webp "Una versión nueva en el panel Start")

Para actualizar:

1. Presiona <kbd>A</kbd> en esa fila para ver lo que trae: el salto de tu versión a la nueva, el tamaño de la descarga, el día en que salió y las notas de la versión. Si la versión trae imágenes, aparecen junto a las notas: <kbd>L1</kbd> y <kbd>R1</kbd> (o un deslizamiento) las recorren. <kbd>▲</kbd> <kbd>▼</kbd> desplazan las notas.
2. Elige **Actualizar** (o **Ahora no**).
3. Tandem descarga el APK, lo comprueba y lo instala. Con [acceso al dispositivo](resume.md) se instala de inmediato; si no, Android te pide una vez permitir instalaciones desde Tandem y luego confirmar.

Tandem se reinicia en la versión nueva con tus datos tal como estaban.

**Buscar a mano.** En **Ajustes › Tandem › Actualizaciones**, <kbd>A</kbd> sobre **Actualizaciones** le pregunta a GitHub al instante y te muestra cómo va todo: *Al día*, *0.6.1 disponible* (<kbd>A</kbd> abre las notas y Actualizar), el progreso de la descarga o qué salió mal.

![Ajustes › Tandem › Actualizaciones: Actualizaciones resaltado, con Buscar automáticamente y Novedades debajo.](../../../../site/assets/screenshots/guide/about-updates.webp "Actualizaciones en Ajustes")

<details>
<summary>Cómo se comprueba la descarga, y cómo apagar la búsqueda automática</summary>

Antes de instalar, Tandem compara el APK con el `SHA256SUMS` de la versión y con la clave de firma propia de Tandem, así que solo entra una versión auténtica.

Desactiva **Ajustes › Tandem › Actualizaciones › Buscar automáticamente** y Tandem nunca le preguntará nada a GitHub por su cuenta: ni mensaje, ni fila en el panel Start, y solo se actualiza cuando presionas <kbd>A</kbd> en **Actualizaciones** y luego **Actualizar**. El modo privado también se salta la búsqueda automática.

También puedes actualizar a mano: descarga el nuevo `tandem-<version>.apk` de la [página de versiones](https://github.com/ZahakJ/tandem/releases/latest) y ábrelo, o deja que [Obtainium](https://obtainium.imranr.dev/) lo haga por ti. Las compilaciones hechas sin el actualizador no lo tienen para nada.

</details>

### Novedades después de actualizar

La primera vez que abres una versión nueva (0.14, 0.15, 0.16…), Pip te muestra lo que trae: unas cuantas diapositivas en la pantalla de arriba, cada una con la novedad funcionando en vivo sobre sistemas de muestra y una o dos líneas que la explican. La pantalla de abajo lista las diapositivas e ilumina la que está a la vista.

- <kbd>◀</kbd> <kbd>▶</kbd>, <kbd>L1</kbd> <kbd>R1</kbd> o un deslizamiento van hacia atrás y hacia adelante (en árabe, <kbd>◀</kbd> es la siguiente); <kbd>A</kbd> es **Siguiente**, y en la última, **¡A jugar!**; <kbd>B</kbd> las cierra. Tocar un punto o un nombre en la pantalla de abajo te lleva directo ahí.
- Aparece una vez por versión. Una actualización de correcciones (0.9.1, 0.9.2) no muestra nada; si te saltas versiones, solo ves la que tienes ahora. Una instalación nueva se lo salta (tu recorrido es la primera configuración).
- **Ajustes › Tandem › Actualizaciones › Novedades de la …** (tu versión) lo vuelve a mostrar cuando quieras, y **Mostrar novedades** (justo al lado) apaga el automático.
- Con **Reducir movimiento** activado, las diapositivas cambian con un fundido y las imágenes se quedan quietas.

## Pon tus juegos en su lugar

Tus juegos pueden quedarse donde están. Durante la configuración le indicas a Tandem la carpeta, que puede llamarse como sea y estar organizada de cualquier forma.

Lo habitual es una carpeta por sistema, y los nombres son flexibles (`n3ds`, `3DS`, `Nintendo 3DS` y `3DS ROMs` funcionan todos):

```text
Games/
├─ 3DS/           Nintendo 3DS
├─ nds/           Nintendo DS
├─ Switch/        Nintendo Switch
├─ GBA/           Game Boy Advance
└─ PlayStation 2/
```

Otras formas también sirven:

- **La carpeta de un solo sistema** (`Games/3DS`), sola.
- **Todo mezclado en una carpeta.** Un archivo que solo juega un sistema (`.3ds`, `.nsp`, `.gba`, `.sfc`…) se encuentra esté donde esté. Las imágenes de disco y los archivos comprimidos (`.iso`, `.chd`, `.zip`…) necesitan una carpeta con el nombre de su sistema.
- **Subcarpetas** dentro de la carpeta de un sistema (por ejemplo `3DS/RPG/`) aparecen en Tandem como carpetas, hasta tres niveles de profundidad.

La lista completa de nombres y tipos de archivo por sistema está en [Sistemas y emuladores](platforms.md#what-comes-built-in).

> [!TIP]
> ¿Tienes juegos en más de un lugar, o en una tarjeta SD? Agrega cada carpeta en **Ajustes › Biblioteca y arte › Carpetas de juegos**. Sus juegos se suman a los mismos sistemas. Mira [Tu propia carpeta de juegos](library.md#your-own-games-folder).

<details>
<summary>La carpeta ROMs, y lo que nunca se toma por un juego</summary>

`ROMs`, en la raíz del almacenamiento interno (`/storage/emulated/0/ROMs`), es la carpeta propia de Tandem, donde guarda sus datos. También se lee siempre en busca de juegos, pero solo con una carpeta por sistema (`ROMs/3ds`, `ROMs/switch`…; los archivos sueltos en `ROMs` no son juegos). Si ya usas ES-DE o Cocoon, lo más seguro es que tus juegos ya estén ahí.

Las carpetas de actualizaciones, DLC, parches o mods nunca se toman por juegos.

</details>

El arte es opcional. Si ya escrapeaste arte antes con otro frontend, lo más probable es que esté en `ROMs/downloaded_media/`, y Tandem lo usa tal cual; si vienes de Cocoon, el primer escaneo también trae el arte al que apuntan sus gamelists. [Tu biblioteca](library.md#artwork) explica qué carpetas lee, y [Consigue arte](#get-artwork), más abajo, se encarga del resto.

## Primer inicio

Una chispa de luz se abre en el nombre de Tandem, con una sola línea debajo: presiona <kbd>A</kbd> para empezar. Ahí, <kbd>◀</kbd> <kbd>▶</kbd> cambian el idioma en las dos pantallas a la vez.

Después hace una pregunta a la vez: en la pantalla de abajo si hay dos, o junto a tu inicio si hay una. Solo ves las que tu consola necesita.

- <kbd>A</kbd> elige la respuesta resaltada y <kbd>B</kbd> regresa una pregunta.
- **Ahora no**, o <kbd>Y</kbd> donde aparece, sigue sin responder.
- <kbd>Start</kbd> deja el resto para después. **Terminar la configuración**, en el panel Start, sigue desde ahí. Si Tandem se cierra a medio camino, vuelve a abrirse en la misma pregunta.

### Las preguntas

1. **¿Permitir que Tandem lea tus juegos?** Android abre **Acceso a todos los archivos**: activa Tandem y presiona <kbd>B</kbd> para volver.
2. **¿Usar la carpeta ROMs para tus juegos?** Android muestra la carpeta: toca **Usar esta carpeta** y luego **Permitir**. **Elegir otra**, si tus juegos están en otro lugar. Algunos emuladores (entre ellos Eden, Cemu y melonDS) solo abren juegos compartidos con ellos de esta forma.
3. **¿Traer tu inicio de Cocoon?** Solo si Tandem encuentra un respaldo de Cocoon. Trae el diseño, el tema y el dock, y puedes deshacerlo en Ajustes.
4. **Elige tu diseño y tu tema**: Cuadrícula, Estantes, Órbita o Mínimo, y seis temas. Tu propio inicio cambia mientras te mueves, y <kbd>A</kbd> lo deja así. **Ajustes › Hazlo tuyo** tiene todos los demás.
5. **¿Descargar portadas para tus juegos?** Unos 105 MB, mejor con Wi-Fi y sin cuenta. Sigue por detrás de las demás preguntas. Hay más en [Consigue arte](#get-artwork).
6. **¿Obtener emuladores para tus juegos ahora?** Cada sistema tiene uno que va bien en tu consola. <kbd>A</kbd> sobre un sistema muestra los demás, y **Ninguno**. Cada uno se descarga directo de su creador, dentro de Tandem, y Android pregunta antes de instalarlo. RetroArch necesita además un núcleo para cada sistema: mira [Obtener emuladores](platforms.md#get-emulators).
7. **¿Permitir el acceso al dispositivo?** Las filas de abajo son lo que tu consola gana con él, y la línea que las sigue dice qué más permite; <kbd>Y</kbd> muestra la lista completa donde el acceso es integrado. En consolas AYN y Retroid, y donde Shizuku esté en marcha. [Continuar y Shizuku](resume.md) explica qué hace.
8. **¿Qué panel se abre mientras juegas?** En consolas AYN y Retroid: el del fabricante o el de Tandem.
9. **¿Usar Tandem como pantalla de inicio?** Así <kbd>Home</kbd> siempre te regresa a Tandem. Android te pide confirmarlo.

![La pantalla de arriba durante la primera configuración: el propio inicio, como cuadrícula de juegos inventados.](../../../../site/assets/screenshots/guide/setup-layout.webp "La primera configuración: tu propio inicio cambia mientras eliges")
![La pantalla de abajo: Elige tu diseño y tu tema, con cuatro diseños, seis temas y los botones para aceptar, volver y terminar luego.](../../../../site/assets/screenshots/guide/setup-layout-bottom.webp "La pregunta en la pantalla de abajo")
![La misma pregunta en una consola de una pantalla: el inicio a un lado, y los diseños y temas en un panel.](../../../../site/assets/screenshots/guide/setup-layout-one.webp "En una sola pantalla, la pregunta va junto a tu inicio")

Tandem escanea tus carpetas mientras respondes. La primera vez también busca gamelists de ES-DE y respaldos de Cocoon, y se trae lo que encuentra: títulos, descripciones, géneros, favoritos, tiempo de juego y rutas del arte. El arte de la carpeta de ES-DE se usa donde está. Un mensaje de Pip te dice cuántos juegos actualizó. [Importar](importing.md) tiene los detalles.

Nada de esto es definitivo: cada respuesta está también en Ajustes, y **Ajustes › Tandem › Repetir la configuración** vuelve a preguntar todo. Nada cambia hasta que lo elijas.

## Consigue arte

Puedes conseguir la mayoría de portadas, logos y descripciones sin cuenta.

> [!TIP]
> **Arte sin cuenta:**
>
> 1. **Ajustes › Biblioteca y arte › Configurar fuentes › LaunchBox › Descargar** (una descarga única del índice de LaunchBox, de unos 105 MB).
> 2. **Ajustes › Biblioteca y arte › Escrapear biblioteca › Empezar a escrapear**.
>
> Es lo más parecido al escrapeador sin configuración de Cocoon: sin cuenta, sin clave, y los juegos se buscan en la propia consola.

Con eso, la mayoría de los sistemas tienen portadas, logos, imágenes destacadas, capturas y descripciones. Si quieres más, puedes sacar tus propias claves gratis de SteamGridDB (lo mejor para PC y Switch) e IGDB, pero son opcionales; lo mismo iiDB, con una cuenta de iiSU (de ahí salen también los clips de **Fragmentos de sonido**). [Arte y escrapeo](scraping.md) tiene cada paso, un ejemplo completo y qué hacer cuando un escrapeo no encuentra nada.

<details>
<summary>Por qué Tandem no puede traer claves incluidas</summary>

Cada servicio entrega las claves a una persona, con condiciones que no permiten publicarlas, y cualquier cosa incluida en una app de código abierto la puede leer cualquiera.

</details>

## Cómo moverte

Un recorrido rápido por las dos pantallas y los botones que más vas a usar.

La pantalla de arriba es tu biblioteca. Cómo se ve el inicio depende del diseño que elegiste (mira [Diseños del inicio](themes.md#home-layouts)); el inicio Estantes tiene hasta tres filas:

- **Seguir jugando**, los juegos que jugaste más recientemente (un juego que sigue abierto va primero).
- **Sistemas**, una tarjeta por cada sistema que tiene al menos un juego.
- **Colecciones**: primero [Esta semana](library.md#this-week), luego Jugando, Pendientes, Terminados, Favoritos, Más jugados, Agregados recientemente, Nunca jugados y Géneros. Una colección aparece en cuanto tiene algo.

![La pantalla de arriba: el inicio de Tandem como cuadrícula de íconos, con una tarjeta de Última vez jugado para Coral Quest junto a los íconos de sistemas y apps, la Super Nintendo resaltada, los botones redondos de la barra del sistema arriba al centro y un dock de apps abajo.](../../../../site/assets/screenshots/home-top.webp "Pantalla de arriba: el inicio, aquí con el diseño de cuadrícula de íconos")
![La pantalla de abajo en el mismo momento: un ícono grande de Super Nintendo con su número de juegos y tiempo de juego.](../../../../site/assets/screenshots/home-bottom-system.webp "Pantalla de abajo: detalles de lo que está resaltado")

La pantalla de abajo muestra los detalles de lo que esté resaltado. Lo básico:

| Botón | Qué hace |
| --- | --- |
| Cruceta o stick izquierdo | Mover el resaltado |
| <kbd>A</kbd> | Abrir, o jugar el juego resaltado |
| <kbd>B</kbd> | Regresar |
| <kbd>Y</kbd> | El menú del juego resaltado |
| <kbd>X</kbd> | Buscar |
| <kbd>Start</kbd> | El panel Start, donde están los Ajustes |

La [referencia de controles](controls.md) tiene todos los botones.

En la parte superior de casi todas las pantallas corre la **barra superior**: dónde estás, una píldora **✦ Escrapeando…** mientras se escrapea, **● 2 abiertos** mientras hay juegos abiertos (el [selector de juegos](controls.md#the-game-switcher)), el chip de vista de juegos dentro de un sistema (y **★ Estadísticas** y **◐ Rápido** si los activas), la batería y el reloj. Presiona <kbd>▲</kbd> para llegar a ella y <kbd>▼</kbd> para volver a la página. (La cuadrícula de íconos no tiene barra superior: les deja toda la pantalla a sus íconos). En el inicio, la **barra del sistema** queda en el centro de la barra superior, o de la franja de títulos de la cuadrícula de íconos: botones redondos para Plaza, Logros, Diario, Galería y Siguiente partida, con una vista previa del resaltado en la otra pantalla (mira [La barra superior](controls.md#the-top-bar)).

![El menú Y sobre Coral Quest: Jugar, Favorito, Estado, Tu valoración, Agregar a tu lista, Notas, Tiempo de juego, Ocultar este juego, Editar y Personalizar esto…](../../../../site/assets/screenshots/guide/game-menu.webp "Y sobre un juego")

Para jugar, resalta un juego y presiona <kbd>A</kbd>. Tandem lo inicia en el emulador del sistema. Cuando vuelves a Tandem (con <kbd>Home</kbd> o saliendo del emulador), tu lugar en la biblioteca está tal como lo dejaste.

## Próximos pasos

- ¿Tienes una AYN Thor? [Configurar la AYN Thor](ayn-thor.md) tiene consejos para ese dispositivo.
- Qué hace cada ajuste, con su valor predeterminado: [Todos los ajustes](settings.md).
- Arte para tus juegos: [Arte y escrapeo](scraping.md).
- Agrega un sistema o un emulador distinto: [Sistemas y emuladores](platforms.md).
- Juega a Switch en Eden Duo y Peanuts Native, con una sola partida guardada: [Juegos de Switch](switch.md).
- Haz que los juegos vuelvan donde los dejaste: [Continuar y Shizuku](resume.md).
- Crea un personaje y conoce a otros Tandems cuando te cruces con ellos: [Bump y la Plaza](plaza.md).
- Algo no funciona: [Preguntas frecuentes y solución de problemas](faq.md).
