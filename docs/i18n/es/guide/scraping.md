# Arte y escrapeo

Tandem puede descargar portadas, logos, imágenes destacadas, capturas y detalles de los juegos de tu biblioteca. Es opcional, solo empieza cuando tú lo decides, y la forma más fácil no necesita ninguna cuenta.

> [!TIP]
> **Arte sin cuenta:** **Ajustes › Biblioteca y arte › Configurar fuentes › LaunchBox › Descargar** (una sola descarga del índice de juegos de LaunchBox, unos 105 MB), y luego **Ajustes › Biblioteca y arte › Escrapear biblioteca › Empezar a escrapear**.

## Arte sin cuenta

Dos fuentes funcionan sin registrarte en nada, y entre las dos cubren la mayoría de las bibliotecas.

- **LaunchBox** es una gran base de datos gratuita de juegos, con portadas, logos, fanart, capturas y detalles, fuerte tanto en sistemas modernos (Switch, Wii U, Vita, PC) como en clásicos. Tandem descarga su índice una vez y busca tus juegos en la propia consola, así que **no se envía nada sobre tus juegos a ningún lado**. Si vienes de Cocoon, cuyo escrapeador funciona sin configurar nada, esto es lo más parecido en Tandem.
- **libretro** siempre está lista. Es genial para sistemas clásicos y no tiene nada para juegos de Switch, Wii U o PC.

![Configurar fuentes: un mosaico por cada fuente de arte, en el orden en que se consultan, con lo que necesita y lo que da.](../../../../site/assets/screenshots/guide/set-up-sources.webp "Ajustes › Biblioteca y arte › Configurar fuentes")

1. Abre **Ajustes › Biblioteca y arte** (<kbd>Start</kbd> › **Ajustes**) y presiona <kbd>A</kbd> sobre **Configurar fuentes**. La ventana **Configurar fuentes** muestra cada fuente como un ícono, en el orden en que se consultan (de izquierda a derecha), con lo que necesita y su estado.
2. Resalta **LaunchBox** (su estado dice **Sin descargar**) y presiona <kbd>A</kbd>. Su tarjeta explica lo que ofrece.
3. Presiona <kbd>A</kbd> sobre **Descargar (105 MB)** y luego **Descargar** en la pregunta. Mejor por Wi-Fi; con una conexión medida, la pregunta te lo avisa. Pip dice “LaunchBox está listo: … juegos ✨” cuando termina. Solo se guardan tus sistemas.
4. Opcional: **Probar** busca un juego conocido en el dispositivo y muestra ✓ con lo que encontró.
5. **Listo**, y luego <kbd>B</kbd> para cerrar la lista. De vuelta en Biblioteca y arte, presiona <kbd>A</kbd> sobre **Escrapear biblioteca**, y en la pantalla de escrapeo presiona <kbd>A</kbd> sobre **Empezar a escrapear**.

![La tarjeta de LaunchBox: No necesita cuenta, con sus dos notas a la izquierda; lo que da, lo que envía y que aún no está descargada a la derecha; y los botones para desactivarla, descargarla (105 MB), probarla y terminar.](../../../../site/assets/screenshots/guide/launchbox-card.webp "La tarjeta de LaunchBox")

También puedes saltarte el paso 3: si empiezas un escrapeo y LaunchBox no está descargado, Tandem pregunta **¿Descargar la base de datos de juegos de LaunchBox?** con **Descargar y escrapear** (la descarga y luego escrapea) u **Omitir LaunchBox** (escrapea con las otras fuentes).

<details>
<summary>Cómo se mantiene al día la copia de LaunchBox</summary>

El índice de LaunchBox se actualiza solo cuando tiene un mes y empiezas un escrapeo por Wi-Fi. Una vez que está en el dispositivo, Tandem también completa descripciones, géneros, año, desarrollador y jugadores que falten después de cada escaneo de la biblioteca, a partir de la copia de la consola, sin conectarse.

</details>

> [!NOTE]
> **¿Ya tienes arte?** Tandem usa lo que ya está en `ROMs/downloaded_media/` (las carpetas que escriben ES-DE y frontends parecidos) y en la propia `ES-DE/downloaded_media/` de ES-DE, donde está, y el primer escaneo trae el arte y los detalles de tus gamelists de ES-DE y de tu respaldo de Cocoon más reciente: mira [Importar](importing.md). Un escrapeo en modo **Completar lo que falta** (el predeterminado) cuenta ese arte y solo descarga lo que todavía falta.

### Ejemplo: portadas para una biblioteca de Switch, sin cuenta

Aquí va una pasada completa de principio a fin. Tienes 40 juegos de Switch, algunos sin portada, y nunca configuraste ninguna fuente.

1. **Ajustes › Biblioteca y arte › Configurar fuentes**, <kbd>A</kbd> sobre **LaunchBox**, <kbd>A</kbd> sobre **Descargar (105 MB)**, **Descargar**. Espera a que diga “LaunchBox está listo”.
2. **Listo**, <kbd>B</kbd>, y luego <kbd>A</kbd> sobre **Escrapear biblioteca**.
3. En la pantalla de escrapeo, **Juegos** dice **Todos los sistemas**: presiona <kbd>◀</kbd> / <kbd>▶</kbd> hasta que diga **Nintendo Switch**. A la derecha aparece algo como “40 juegos por revisar · 12 todavía sin portada”, y debajo las fuentes que se van a consultar (sin claves, `LaunchBox › libretro`).
4. Deja **Modo** en **Completar lo que falta** y presiona <kbd>A</kbd> sobre **Empezar a escrapear**. Con dos pantallas, Tandem vuelve a la biblioteca y la tarjeta de progreso aparece en la pantalla de abajo (“Escrapeando en segundo plano”); la barra superior muestra **✦ Escrapeando 5/40**. Puedes seguir navegando; el escrapeo se pausa mientras juegas. La tarjeta cuenta los juegos **encontrados**, con **detalles**, **faltantes** y ya **completos**, con **Pausar**, **Cancelar** y **Cerrar** para tocar.
5. Cuando termina, la tarjeta lo resume (“Arte nuevo para 12 juegos · detalles para 30”) durante medio minuto. **Escrapear biblioteca** vuelve a mostrar la pasada terminada: **¡Todo listo!**, las portadas nuevas y **Sin encontrar**, los juegos que ninguna fuente conocía, para elegirles arte a mano (<kbd>Y</kbd> › **Editar** › **Arte**).

![La tarjeta de escrapeo en la pantalla de abajo durante un escrapeo: Buscando arte…, 9 de 15, la fuente que se está consultando y el tiempo restante, con Pausar y Cancelar.](../../../../site/assets/screenshots/guide/scrape-running.webp "Un escrapeo en marcha")
![La tarjeta de escrapeo al pie de la pantalla de abajo después de un escrapeo: arte para 12 juegos y detalles para 15, con las cuentas y el botón de cerrar.](../../../../site/assets/screenshots/guide/scrape-done.webp "Un escrapeo terminado en la pantalla de abajo")

## Más cobertura con claves gratis (opcional)

Tres fuentes necesitan una clave gratis propia. Ninguna es obligatoria; cada una suma arte que las otras quizá no tengan. LaunchBox, Miniaturas de libretro y HowLongToBeat no necesitan ninguna.

<details>
<summary>Por qué Tandem no puede traer claves incluidas</summary>

Estos servicios dan claves a una persona o a un proyecto, y sus condiciones no permiten publicarlas. Tandem es de código abierto, así que una clave incluida podría leerla cualquiera, la compartirían todos los usuarios (una sola cuota para todos) y pronto la revocarían. Por eso cada persona registra su propia clave gratis, que además le da su propia cuota.

</details>

### iiDB (clave de API personal)

Abre **Ajustes › Biblioteca y arte › Configurar fuentes › iiDB** y pulsa <kbd>A</kbd> sobre **Conseguir una clave**. Inicia sesión en iiSU, copia la clave de iiDB de tu perfil y pégala en **Clave de API**. Tandem comprueba el acceso y guarda la clave cifrada en este dispositivo. Para quitarla, guarda el campo vacío.

iiDB trae portadas, fondos, logos y capturas de los juegos que identifica; los títulos ambiguos se omiten. Si prefieres su arte, sube iiDB en el orden de las fuentes. Los modos de búsqueda y los bloqueos de arte funcionan como siempre.

iiDB es la base de datos de arte de juegos de iiSU: [iidb.iisu.network](https://iidb.iisu.network).

### SteamGridDB (clave gratis, lo mejor para PC y Switch)

Portadas, imágenes destacadas y logos hechos por la comunidad, buscados por título. Genial para juegos de PC y Switch: para Switch y Switch 2 pide primero sus portadas altas de 600 × 900, así la caja se ve como el estuche real.

1. **Ajustes › Biblioteca y arte › Configurar fuentes**, <kbd>A</kbd> sobre **SteamGridDB** y luego <kbd>A</kbd> sobre **Conseguir una clave**. El navegador abre [steamgriddb.com/profile/preferences/api](https://www.steamgriddb.com/profile/preferences/api) en la pantalla de arriba. Inicia sesión con una cuenta de Steam.
2. Genera una clave de API y cópiala (mantenla presionada, **Copiar**).
3. Vuelve a Tandem: sal del navegador, o elige Tandem en Recientes. La tarjeta cae en **Usar la clave copiada (b63…)**: presiona <kbd>A</kbd>. Solo se muestran los tres primeros caracteres de la clave.
4. Tandem prueba la clave al instante: la tarjeta debería decir “Se encontró Super Mario Odyssey con … imágenes destacadas”.

¿No tienes navegador en la consola? Consigue la clave en una computadora o un teléfono, y luego <kbd>A</kbd> sobre **Clave de API** y escríbela con el teclado en pantalla. Si la copiaste de otra forma, <kbd>R1</kbd> en el teclado la pega.

![La tarjeta de SteamGridDB: Cuenta gratis y los tres pasos para conseguir una clave a la izquierda, lo que da y envía a la derecha, el campo Clave de API en Sin configurar, y Desactivar, Conseguir una clave, Probar y Listo.](../../../../site/assets/screenshots/guide/steamgriddb-card.webp "La tarjeta de SteamGridDB")

### ScreenScraper (opcional, requiere credenciales de desarrollador)

ScreenScraper identifica el propio archivo del juego por su checksum, y tiene portadas, fanart, logos, capturas, videos y detalles para casi todos los sistemas. Es la única fuente que pide algo más que una clave rápida:

1. **Conseguir una clave** en su tarjeta abre [screenscraper.fr](https://www.screenscraper.fr): créate ahí una cuenta gratis.
2. Pide acceso a la API en su foro (“Demande d'accès à l'API”) para obtener un **ID y una contraseña de desarrollador**. ScreenScraper se los da a desarrolladores de software, y publicarlos en código abierto rompería sus reglas, así que Tandem no puede traer unos.
3. En la tarjeta de ScreenScraper, escribe **ID de desarrollador** y **Contraseña de dev** (en el teclado, <kbd>R1</kbd> pega lo que copiaste). Si quieres, también **Tu usuario** y **Tu contraseña** (tu propia cuenta): así tienes la cuota diaria de tu cuenta y hasta 4 consultas a la vez, en lugar de la cuota anónima compartida.
4. Cuando están los dos, Tandem los prueba solo; **Probar** lo repite.

### IGDB (aplicación gratis de Twitch)

La base de datos de juegos de Twitch: portadas, arte, capturas y detalles, buena para juegos más nuevos.

1. **Conseguir una clave** en la tarjeta de IGDB abre [dev.twitch.tv/console/apps](https://dev.twitch.tv/console/apps) en el navegador. Inicia sesión (Twitch pide verificación en dos pasos).
2. **Register Your Application**: cualquier nombre, OAuth redirect URL `http://localhost`, categoría “Application Integration”, tipo de cliente “Confidential”.
3. Copia el **Client ID** y vuelve a Tandem: **Usar la clave copiada (gp7…) como Client ID** lo pone.
4. **Conseguir una clave** otra vez, presiona **New Secret**, copia el **Client Secret** y vuelve: **Usar la clave copiada (41v…) como Client secret**. Tandem prueba el par al instante.

### HowLongToBeat (sin cuenta, desactivado hasta que lo actives)

Cuánto dura un juego: historia principal, principal + extras y 100%, en la pantalla de abajo junto a tu tiempo de juego. Usa el buscador del propio sitio en lugar de una API oficial, así que está desactivado hasta que presiones **Activar** en su tarjeta; si el sitio cambia, los escrapeos simplemente lo omiten con un aviso.

## Configurar fuentes

Una sola ventana reúne todas las fuentes: actívalas y desactívalas, agrega claves, pruébalas y elige en qué orden se consultan.

**Ajustes › Biblioteca y arte › Configurar fuentes** abre la ventana **Configurar fuentes**. Las mismas fuentes también están en la pantalla de escrapeo, en **Fuentes**.

| En la lista | Qué hace |
| --- | --- |
| La cruceta | Se mueve entre los íconos |
| <kbd>A</kbd> sobre una fuente | Abre su tarjeta: lo que da, si necesita cuenta, dónde conseguir exactamente una clave, y lo que envía |
| <kbd>L1</kbd> / <kbd>R1</kbd> sobre una fuente | La consulta antes o después: el ícono se mueve un lugar, y el resaltado con él |
| <kbd>L2</kbd> / <kbd>R2</kbd> | Va al orden de otro tipo de arte |
| <kbd>B</kbd> | Listo |

**El orden.** Un escrapeo le pide todo a la primera fuente, y a cada una de las siguientes solo lo que todavía falta. El orden predeterminado es ScreenScraper, LaunchBox, IGDB, SteamGridDB, Miniaturas de libretro, HowLongToBeat, iiDB; una fuente sin sus claves simplemente se salta, así que sin claves el orden real es LaunchBox y luego libretro.

Mientras no cambies el orden, las imágenes de tu región van primero, las tenga la fuente que las tenga. En cuanto lo cambias, se usa la primera fuente que tenga una imagen, y la región y el idioma solo eligen entre las de esa fuente. La [forma](#cover-shape) y el [estilo de la portada](#cover-style) que elijas van antes que el orden: a todas las fuentes se les pide primero esa forma.

**Un orden para cada tipo de arte.** Encima de las fuentes hay pestañas: **Todo el arte**, **Portadas**, **Fondos**, **Logos** y **Capturas**. Cada tipo dice **Como todo** hasta que mueves ahí una fuente; entonces dice **Orden propio**, y el botón **Como todo** lo deshace. Cada pestaña muestra solo las fuentes que tienen ese tipo.

<details>
<summary>Qué muestran el estado y la tarjeta de una fuente</summary>

El estado de una fuente: **Lista**, **Requiere clave** (se va a saltar), **Sin descargar** (LaunchBox), **✓ Funciona** o **✗ La prueba falló** después de Probar, **Descargando …%**, o **Desactivada**.

En una tarjeta: los pasos, lo que da y envía, los campos de clave (cada uno dice **Sin configurar**, **Opcional** o **Guardado ✓**, o muestra lo que escribiste; <kbd>A</kbd> lo edita), y luego **Desactivar** / **Activar**, **Descargar** (LaunchBox), **Conseguir una clave** (SteamGridDB, IGDB, ScreenScraper, iiDB), **Probar** y **Listo**. El botón relleno es el siguiente paso obvio: **Activar**, **Descargar**, **Conseguir una clave** mientras falte una clave, o **Probar** cuando ya están las claves.

**Conseguir una clave** abre la página que entrega la clave en el navegador predeterminado, en la pantalla de arriba. Cuando vuelves, la tarjeta está donde la dejaste, sobre la clave. Si lo que copiaste parece una clave de esa fuente (SteamGridDB: 32 caracteres, 0–9 y a–f; Twitch: 30 letras y dígitos), **Usar la clave copiada (b63…)** aparece sobre los campos de clave, resaltado, y una pulsación la guarda. Muestra los tres primeros caracteres de la clave, nunca más, y un campo secreto se queda en **Guardado ✓**. Android puede avisar que Tandem leyó el portapapeles: solo lo lee en una tarjeta a la que aún le falta una clave, y al volver de **Conseguir una clave**.

Una clave que guardas se prueba al instante, escrita o copiada. **Probar** hace una búsqueda real de un juego conocido (nunca uno tuyo) y muestra ✓ con lo que encontró, o ✗ con el motivo: “Necesita una clave de API”, “No se pudo conectar. Revisa el Wi-Fi e inténtalo de nuevo”, “Respondió con un error (401)”, etc.

</details>

## Empezar un escrapeo

Puedes escrapear toda la biblioteca, un sistema o una carpeta, o un solo juego:

| Desde | Escrapea |
| --- | --- |
| **Ajustes › Biblioteca y arte › Escrapear biblioteca** | La pantalla de escrapeo, para todos los sistemas o uno (<kbd>A</kbd> sobre **Juegos** abre una cuadrícula con tus sistemas) |
| <kbd>Y</kbd> sobre un sistema o una de sus carpetas › **Escrapear estos juegos** | La pantalla de escrapeo, para ese sistema o carpeta. En la cuadrícula de íconos, un sistema cuyos juegos aún no tienen portada lo tiene en la primera página de su pantalla de edición. |
| <kbd>Y</kbd> › **Editar** › **Buscar arte** | Solo ese juego, al instante, pide lo mismo que Escrapear biblioteca pero lo vuelve a traer todo (sin reemplazar nunca los campos bloqueados): portada, imagen destacada, logo y captura, más los extras y detalles que elegiste. Aparece resaltado en un juego al que le falta alguno; la tarjeta dice a qué fuente está consultando, y luego qué encontró o dónde buscó en vano, con **Otro nombre…**, **Elegir de los resultados**, **Elegir una imagen** y **Configurar …** debajo cuando no apareció nada (mira [Editar un juego](library.md#editing-a-game)) |
| <kbd>Y</kbd> › **Editar** › **Arte** › **Elegir de los resultados** | Muestra lo que tiene cada fuente para ese juego; <kbd>L1</kbd> / <kbd>R1</kbd> cambian entre portada, imagen destacada y logo; **Desde este dispositivo** abre el explorador de imÃ¡genes de Tandem para elegir una tuya: ROMs, Arte de Tandem, ImÃ¡genes, Descargas o cualquier carpeta, con la cruceta, y **App Archivos** y **Fotos** a un botÃ³n |

**Arte más nítido.** Tandem guarda las imágenes lo bastante grandes para el lugar que ocupan: portadas de hasta 1024 píxeles, imágenes destacadas de 2560, logos de 1200, pantallas de título y capturas de 1920 (una pantalla de arriba completa). De SteamGridDB toma primero las portadas e imágenes destacadas más grandes. El arte que descargó Tandem 0.11 o anterior se guardaba más pequeño (portada 640, imagen destacada 1280) y no se vuelve a descargar solo: en un juego así, **Buscar arte** dice qué imágenes pueden verse más nítidas ahora (la etiqueta dice **Más nítido**) y <kbd>A</kbd> las vuelve a descargar para ese juego. Las imágenes que elegiste tú se quedan como están. Para hacer muchos juegos a la vez, escrapéalos en modo **Rehacer todo**.

**En la pantalla de abajo** manda una imagen destacada grande (recortada en su parte con más acción), y después lo que llene la pantalla con nitidez: una captura o pantalla de título de 16:9 le gana a un banner pequeño de 1920 × 620, que se vería como una franja delgada, y entre imágenes del mismo tipo gana la más grande. Si la mejor sigue siendo demasiado pequeña para llenarla sin verse borrosa, se muestra completa sobre una copia desenfocada de sí misma en lugar de estirarse. Para elegir tú, escoge una imagen para cada pantalla en [Editar › Arte](library.md#the-pictures-on-the-screens).

![La pantalla de escrapeo: Juegos en Todos los sistemas, Completar lo que falta o Rehacer todo, luego los tipos de arte como íconos con una imagen de tus juegos, marcados cuando están activados (Portada, Destacada, Logo), con Pantalla de título desactivada; a la derecha 15 juegos por revisar, una nota sobre el modo y Empezar a escrapear.](../../../../site/assets/screenshots/guide/scrape-library.webp "Ajustes › Biblioteca y arte › Escrapear biblioteca")

Las opciones de la pantalla de escrapeo:

| Opción | Predeterminado | Qué hace |
| --- | --- | --- |
| Juegos, Carpeta | Todos los sistemas | Qué juegos: <kbd>A</kbd> abre una cuadrícula con tus sistemas y sus íconos, y luego con las carpetas de ese sistema |
| Modo | Completar lo que falta | Los dos lado a lado; <kbd>◀</kbd> / <kbd>▶</kbd> se mueve entre ellos. **Completar lo que falta**: cada juego al que le falte arte o detalles recibe justo eso. **Rehacer todo**: lo vuelve a traer todo y lo reemplaza. En ambos casos, lo que elegiste o editaste a mano se queda. A la derecha cuenta los juegos que necesitan arte y detalles |
| Arte | Portada, Imagen destacada, Logo, Captura de juego | Un ícono por tipo, que lo muestra con uno de tus juegos. Portada, Imagen destacada, Logo y Captura de juego siempre se traen (su ícono dice **Siempre se trae**), igual que en **Buscar arte**; <kbd>A</kbd> activa o desactiva los extras: Pantalla de título, Video (unos 3 MB por juego) y **Caja física** (escaneos de la caja y el lomo reales para la vista Estante, aparte de tu portada) |
| Forma de la portada | Como la caja | Qué forma buscar primero: **Como la caja**, **Cuadrada** o **Vertical**, para todos los sistemas o, con un sistema elegido en Juegos, solo para ese. Mira [Forma de la portada](#cover-shape) |
| Estilo de la portada | Cualquiera | Qué aspecto buscar primero, para que las portadas parezcan una colección. Mira [Estilo de la portada](#cover-style) |
| Detalles del juego | Activado | Un interruptor, y luego una etiqueta para cada uno: Nombre, Descripción, Géneros, Desarrollador y editor, Año de lanzamiento, Jugadores, Valoración y Duración (HowLongToBeat) |
| Región e idioma | los de tu dispositivo | Qué portada y qué descripción preferir: las cuatro regiones lado a lado, los idiomas en una cuadrícula |
| Fuentes | | Las fuentes en el orden en que se consultan, con el estado de cada una. <kbd>A</kbd> abre **Configurar fuentes**, el único lugar para configurarlas y cambiar su orden |

<details>
<summary>Qué tipo de arte aparece dónde</summary>

Resalta un ícono de arte y la nota junto a **Empezar a escrapear** dice qué es ese tipo y dónde lo muestra Tandem:

| Tipo | Dónde aparece |
| --- | --- |
| Portada | La portada de cada tarjeta de juego, en los estantes y con los detalles de un juego. La única imagen que usan todos los diseños |
| Imagen destacada | Arte principal ancho: detrás de los detalles de un juego en la pantalla de abajo, el fondo de Spotlight y el arte detrás de un juego resaltado |
| Logo | El nombre del juego dibujado como arte, sobre la imagen destacada en la pantalla de abajo y en Spotlight, en lugar de texto plano |
| Pantalla de título | Detrás de un juego sin imagen destacada, y una de las imágenes entre las que elige la pantalla de abajo |
| Juego | Una imagen fija de la partida: detrás de un juego sin imagen destacada ni pantalla de título, y una de las imágenes entre las que elige la pantalla de abajo. No se mueve |
| Video | Un clip corto que se reproduce sobre la imagen destacada un momento después de resaltar un juego, solo mientras **Ajustes › Dos pantallas › Arte y video › Videos** está activado |
| Caja física | Escaneos reales del frente y el lomo de la caja, para la vista Estante y las portadas con forma de caja |

</details>

**Empezar a escrapear** lo hace en segundo plano: con dos pantallas, la tarjeta de progreso está en la otra pantalla y puedes seguir navegando; la barra superior muestra **✦ Escrapeando 12/40** estés donde estés. Un escrapeo se pausa mientras hay un juego en primer plano y sigue cuando vuelves. En la pantalla de progreso: **Detener**, **Pausar** / **Continuar**, **Seguir navegando**; al final, **Listo**, **Nuevo escrapeo** y **Sin encontrar**.

<details>
<summary>Dónde se guardan las imágenes escrapeadas</summary>

Las imágenes escrapeadas se guardan en `ROMs/downloaded_media/<system>/<kind>/`, con el mismo nombre que el archivo del juego, la estructura que lee ES-DE, y **Borrar medios descargados** solo quita lo que descargó Tandem. Si otra app ya tiene una imagen con ese nombre, o cambió la de Tandem, ese archivo se queda como está y la descarga se guarda al lado como `<game file name>__tandem`. Hay más detalle sobre archivos, identificación y cada fuente en la [referencia de escrapeo](../../../SCRAPING.md); lo que recibe cada fuente está en [Privacidad](privacy.md#what-is-sent-and-to-whom).

</details>

## Forma de la portada

**Forma de la portada**, en la pantalla **Escrapear biblioteca**, dice qué portadas buscar primero. Tres tarjetas muestran los mismos juegos en cada forma:

![Forma de la portada en la pantalla de escrapeo: tres tarjetas, Como la caja, Cuadrada y Vertical, cada una con las mismas tres portadas dibujadas con esa forma, Cuadrada elegida y marcada, y debajo Estilo de la portada.](../../../../site/assets/screenshots/guide/cover-shape.webp "Forma de la portada (ilustración)")

- **Como la caja**: la forma que tenga la caja del juego. Una portada de tu región va antes que el orden de tus fuentes.
- **Cuadrada** o **Vertical**: a cada fuente se le pide primero esa forma, en el orden que pusiste. Si ninguna fuente la tiene, se usa la mejor que haya, nunca estirada. Las pantallas de inicio muestran esa portada con su propia forma, también la de un juego de Switch. Las tarjetas anchas y redondas siguen igual. Con **Cuadrada**, una portada cuadrada también va antes que el escaneo de la caja (`box2dfront`), que queda para el Estante.

Un sistema puede tener la suya: elígelo en **Juegos** y escoge ahí, o abre su página en **Sistemas y emuladores**. **Como el resto** sigue lo elegido para todos los sistemas.

Las portadas que ya tienes se quedan. **Rehacer portadas**, debajo de las tarjetas, dice cuántas portadas descargadas por Tandem tienen otra forma, o se encontraron con otro orden u otro estilo, y las vuelve a buscar. Si ninguna fuente tiene una mejor, se queda la portada anterior. Las que elegiste o bloqueaste, y el arte de otras apps, nunca se reemplazan.

Cuando eliges arte a mano, las imágenes con tu forma salen primero. Ninguna otra portada aparece en lugar de la que elegiste.

<details>
<summary>Las mismas portadas en dos dispositivos</summary>

Dos dispositivos con los mismos ajustes acaban con las mismas portadas. Tienen que coincidir las fuentes y su orden (LaunchBox tiene que estar descargado en los dos), la forma y el estilo de la portada, y la región y el idioma, que parten del país y el idioma de cada dispositivo. Lo que ofrecen las fuentes también cambia con el tiempo. El arte que ya estaba, de otra app o de un escrapeo anterior, se queda: **Rehacer portadas** vuelve a buscar las que descargó Tandem.

Si durante un escrapeo no se puede conectar con una fuente, Tandem usa lo que tienen las otras y vuelve a buscar la próxima vez que uses **Completar lo que falta**.

</details>

## Estilo de la portada

El **Estilo de la portada**, en la pantalla **Escrapear biblioteca**, da a las portadas un mismo aspecto. Las tarjetas muestran los mismos juegos en cada estilo:

![Estilo de la portada en la pantalla de escrapeo: seis tarjetas, Cualquiera, Ilustración, Desenfocado, Logo blanco, Minimalista y Sin logo, cada una con las mismas portadas inventadas en ese estilo, con Minimalista elegido y marcado.](../../../../site/assets/screenshots/guide/cover-style.webp "Estilo de la portada (ilustración)")

SteamGridDB es la única fuente que ordena sus portadas por estilo, así que necesitas su clave. Se le pide primero ese estilo, sea cual sea el orden. Si no tiene ninguna para un juego, se usa la mejor que haya. En SteamGridDB los estilos se llaman Alternate (**Ilustración**), Blurred, White Logo, Material (**Minimalista**) y No Logo.

Con **Cualquiera** decide solo el orden. Para que las portadas que ya tienes tomen el estilo nuevo, pulsa **Rehacer portadas**.

Para saber de dónde salió una imagen, abre el arte del juego al editarlo y pulsa <kbd>A</kbd> sobre ella: **De SteamGridDB**, por ejemplo. Tandem lo sabe de las imágenes que descargó.

## Arte de sistemas

El escrapeo descarga arte para tus **juegos**. El **arte de sistemas** es arte para **los sistemas mismos**: una foto de la consola, su logo, un banner, fanart o un fondo, un mando, el tipo de imágenes que otros frontends muestran en sus pantallas de sistemas. Igual que el escrapeo, solo se descarga cuando lo pides.

> [!TIP]
> **Arte real para todos los sistemas:** **Ajustes › Hazlo tuyo › Diseño e íconos › Arte de íconos**, y luego **Fotos de consolas**, **Logos** o **Fondos de fanart**.

El arte de sistemas se descarga desde tres lugares, para todos los sistemas de tu biblioteca o solo para uno:

- **Ajustes › Hazlo tuyo › Diseño e íconos › Arte de íconos**: elegir arte real lo descarga para todos los sistemas, si alguno aún no tiene.
- **Ajustes › Biblioteca y arte › Escrapear biblioteca**, al final: **Arte de sistemas › Descargar arte de sistemas**, todos los sistemas. Presiona <kbd>A</kbd> otra vez mientras corre para detenerlo.
- <kbd>Y</kbd> sobre un sistema › **Editar** › **Hazlo tuyo** › **Arte**: **De la web › Descargar de la web** en la página Ícono, Imagen destacada o Título, solo ese sistema.

La fila muestra cuánto lleva (**12/40**), y luego cuántos sistemas tienen arte; un aviso te dice cuándo empieza y cuándo termina. Con datos móviles pregunta primero; en modo privado no se ejecuta.

De dónde sale, en el orden que Tandem prefiere cuando dos dan el mismo tipo de imagen:

| Fuente | Lo que le da a un sistema | Cuenta |
| --- | --- | --- |
| **ScreenScraper** | Wheel (logo), foto, ilustración, mando, fanart, fondo y marquee (banner) | Solo si la configuraste para escrapear |
| **Wikimedia Commons** (a través de Wikidata) | Una foto de la consola (la mayoría son fotos de dominio público de Evan-Amos) y su logo, con fondo transparente | Ninguna |
| **IGDB** | El logo de la plataforma | Solo si la configuraste para escrapear |
| **RetroArch** | El ícono de sistema a color propio de RetroArch (CC BY 4.0, de libretro) | Ninguna |

ScreenScraper e IGDB solo se consultan cuando están activados y configurados en **Configurar fuentes**. El índice de juegos de LaunchBox no tiene imágenes de los sistemas, y las miniaturas de libretro son solo para juegos, así que no se consulta a ninguno de los dos.

### Elegirlo

- **Para todos los sistemas a la vez:** **Ajustes › Hazlo tuyo › Diseño e íconos › Arte de íconos**. **Fotos de consolas** pone la foto de cada consola en su ícono (ajustada sobre el color del sistema, nunca recortada; una foto tomada sobre blanco pierde el blanco de alrededor) y en su imagen destacada; **Logos** pone el logo en el ícono y el fanart o la foto en la imagen destacada; **Fondos de fanart** pone fanart (si no, un fondo, y si no, la foto) en la imagen destacada. Todos usan además el logo como título sobre la imagen destacada. Una foto de consola nunca queda tapada: donde el logo y la tarjeta del nombre irían sobre una imagen destacada, la otra pantalla los acomoda alrededor de la consola (el logo pequeño arriba, la consola en el medio, la tarjeta del nombre debajo; en una pantalla ancha, la consola de un lado y el logo y el nombre del otro), y el banner destacado de la cuadrícula de íconos pone la consola en el extremo opuesto al nombre. Los fondos siguen llenando la pantalla. Un sistema sin nada que le quede conserva lo que tenía. **Tema** vuelve al arte de tu tema.
- **Para un sistema:** <kbd>Y</kbd> › **Editar** › **Hazlo tuyo** › **Arte**. Las páginas Ícono, Imagen destacada y Título tienen un grupo **De la web** con todas las imágenes descargadas para ese sistema que sirven para la página, cada una mostrada tal como se verá, y con el nombre de lo que es y de dónde vino (**Foto de la consola · Wikimedia Commons**). La página Título solo enumera imágenes que pueden flotar sobre la imagen destacada (logos e íconos). **Tema** vuelve a seguir la elección para todos los sistemas; **Arte del paquete** deja a este sistema fuera de ella.

El orden, de más fuerte a más débil: una imagen que subiste tú, luego la elección propia de un sistema (una imagen de la web, un set de arte o **Arte del paquete**), y luego **Arte de íconos** para todos los sistemas. Donde el arte real no tiene una imagen adecuada, se ve lo que habías elegido antes (un [set de arte](themes.md#art-sets), el arte de un paquete) o, si no, el ícono dibujado por Tandem.

Los íconos se hacen cuadrados sobre el color del sistema, con aire alrededor de la imagen; las imágenes destacadas llenan 16:9 para la pantalla de arriba con la consola centrada, así la pantalla de abajo (que muestra el centro de una imagen destacada) también la tiene completa; las imágenes grandes se reducen (como máximo 1920 píxeles de ancho para los fondos, 1280 para el resto).

<details>
<summary>Dónde se guarda el arte de sistemas, y qué viaja</summary>

- Las imágenes se guardan en `ROMs/tandem/art/systems/<system>/`, con nombre según fuente y tipo (`wiki-photo.jpg`, `ss-logo.png`, `ra-icon.png`), con un `credits.json` al lado que dice de dónde vino cada una, quién la hizo y con qué licencia, según la fuente. ES-DE y Cocoon solo guardan arte de sistemas dentro de los temas, así que no hay una estructura compartida que seguir. Aparecen junto con tus otras descargas: **Borrar medios descargados** también las quita, y los sistemas vuelven a mostrar lo que tenían antes.
- El ícono y la imagen destacada hechos a partir de ellas se guardan en la caché de Tandem y se rehacen cuando hace falta.
- **Arte de íconos** es un ajuste de aspecto (**Respaldar › Hazlo tuyo**); la elección propia de cada sistema se guarda con la cuadrícula de íconos (**Respaldar › Diseño y carpetas**). Los reescaneos no cambian ninguno de los dos. Un respaldo guarda las elecciones, no las imágenes: después de restaurar en otra consola, descarga el arte de sistemas ahí.
- **Se queda en la consola.** El arte de sistemas es trabajo de otras personas y marcas registradas de los fabricantes: nunca se incluye en un look compartido (ni las imágenes ni las elecciones), y Tandem no trae nada de él.

</details>

## Cuando un escrapeo no encuentra nada

Busca lo que ves en la columna izquierda; la derecha te dice por qué y qué hacer.

| Lo que ves | Por qué, y qué hacer |
| --- | --- |
| “El modo privado mantiene a Tandem sin conexión: sin escrapeo ni búsqueda de arte” | El modo privado está activado y deja a Tandem sin conexión. Desactívalo en **Ajustes › Tandem › Privacidad y ocultos › Modo privado** (te pide el PIN), escrapea y vuelve a activarlo |
| **Empezar a escrapear** en gris, “Activa al menos una fuente en Fuentes” | Todas las fuentes están desactivadas o sin su clave. Activa LaunchBox o libretro, o agrega una clave |
| Los juegos de Switch, Wii U o PC no reciben nada | Sin claves, solo se consultan LaunchBox y libretro, y libretro no tiene nada para esos sistemas. Si elegiste **Omitir LaunchBox**, o su descarga falló, no quedó nadie a quien preguntar: descarga LaunchBox (arriba) y vuelve a escrapear, o agrega una clave de SteamGridDB |
| Parece que nunca se consulta una fuente | No tiene clave (**Requiere clave**), así que se salta. Agrega la clave en su tarjeta y **Probar** |
| “LaunchBox necesita su base de datos” | Te saltaste la descarga. **Ajustes › Biblioteca y arte › Configurar fuentes › LaunchBox › Descargar** |
| “Algunos sistemas aún no están en la descarga de LaunchBox; descárgala de nuevo para agregarlos” | Agregaste un sistema después de descargar. Presiona **Descargar de nuevo** en la tarjeta de LaunchBox |
| “Se agotó el límite diario de ScreenScraper para tu cuenta” o “ScreenScraper pausó las búsquedas” | La cuota de ScreenScraper. El escrapeo sigue con las otras fuentes; vuelve a probar ScreenScraper mañana, o agrega tu propio usuario para tener una cuota mayor |
| “No se pudo conectar con …, usando las otras fuentes”, “Sin conexión a internet” | No hay red, o el servicio está caído. Revisa el Wi-Fi y vuelve a empezar |
| “Los detalles necesitan LaunchBox, ScreenScraper o IGDB activados” | libretro, SteamGridDB y HowLongToBeat no dan descripciones |
| “Nada nuevo esta vez” | En los modos “que falta”, un juego que ya tiene lo que elegiste se salta. Usa **Rehacer todo**, o **Buscar arte** para uno |
| Un juego que editaste conserva su arte o su nombre viejos | Lo bloqueaste al editarlo, y un escrapeo nunca reemplaza lo que elegiste. Usa <kbd>X</kbd> sobre el campo en **Editar › Detalles** para desbloquearlo |
| Un juego hecho por fans (un rom hack, un mod) tiene el nombre o la portada del original | Tandem busca primero el nombre y las imágenes propias del juego hecho por fans, según el nombre de su archivo, como `Star Drift (Night Tracks)`. Vuelve a escrapear con **Rehacer todo**. Si ninguna fuente tiene su portada, puede quedar la del original: elige otra con **Elegir una imagen** |
| Algunos juegos se saltan | Los juegos ocultos nunca se envían a ningún lado. Muestra el juego para escrapearlo |
| **No encontrado** para un juego | Ninguna fuente conocía el título. Cámbiale el nombre en **Editar › Detalles** por el correcto y **Buscar arte**, o **Elegir una imagen** en su ícono de portada |
