# Configurar la AYN Thor

La AYN Thor es una consola de tipo concha, con una pantalla de arriba de 1920×1080 y una pantalla táctil de 1080×1240 abajo. Esta página explica cómo dejarla lista desde cero con los emuladores que Tandem ya conoce.

> [!TIP]
> ¿Ya usas otro frontend en la Thor? Salta a [Emuladores en la Thor](#emulators-on-the-thor) y [La pantalla de abajo](#the-bottom-screen).

## Antes de empezar

Dos cositas antes de instalar nada.

- Actualiza el software de sistema de la Thor desde la app de ajustes de AYN.
- Copia tus juegos a una carpeta del **almacenamiento interno** o de una tarjeta SD (`ROMs` es la predeterminada). Mira [Primeros pasos](getting-started.md#put-your-games-in-place) para saber cómo los encuentra Tandem.

## Emuladores en la Thor

Instala los emuladores de los sistemas que juegas y **abre cada uno una vez**, para que se configure y pida sus permisos.

| Sistema | Emulador | Notas |
| --- | --- | --- |
| Nintendo 3DS | Azahar | Indícale tus archivos de sistema la primera vez que lo abras. |
| Nintendo DS | MelonDualDS | Una versión de melonDS con soporte para dos pantallas (`me.magnum.melondualds`). Activa ambas pantallas en sus ajustes. |
| Nintendo Switch | Eden Duo o Eden | Instala primero las claves (keys) y el firmware. Eden Duo agrega compañeros de juego en la pantalla de abajo; Peanuts Native puede correr juegos de forma nativa. Mira [Juegos de Switch](switch.md). |
| Nintendo Wii U | Cemu | Configura sus rutas de juegos una vez. |
| Game Boy, Color, Advance | RetroArch (64-bit) | Paquete `com.retroarch.aarch64`. Descarga los núcleos **mGBA** y **Gambatte** desde el Online Updater. |

Cualquier otro emulador o versión también funciona, en cuanto Tandem sepa cómo iniciarlo: mira [Sistemas y emuladores](platforms.md).

## Instalar Tandem

Instala el APK desde [GitHub Releases](https://github.com/ZahakJ/tandem/releases/latest) o con Obtainium, ábrelo y sigue los dos [pasos del primer inicio](getting-started.md#first-launch).

## La pantalla de abajo

Tandem dibuja en las dos pantallas: la biblioteca arriba y, abajo, los detalles de lo que tengas resaltado. La pantalla de abajo nunca se queda con el foco, así que el mando sigue manejando la biblioteca.

![La pantalla de abajo sin nada resaltado: Pip, la hora, un saludo, la cantidad de juegos listos para jugar y el último juego que jugaste.](../../site/assets/screenshots/home-bottom.webp "Nada resaltado: el saludo de Pip")
![La pantalla de abajo mientras Pokémon Emerald sigue abierto en segundo plano: su arte y su logo, Jugando y el tiempo en la esquina, sus chips, y A Continuar, Y Cerrar y X Buscar.](../../site/assets/screenshots/game-bottom.webp "Un juego abierto, listo para continuar")

### Mientras juegas

Qué hace la pantalla de abajo mientras un juego corre arriba. Tandem la mantiene en uno de cuatro estilos (los juegos de PC y los juegos por streaming tienen un quinto, el [Deck](#the-deck)):

| Estilo | Lo que obtienes |
| --- | --- |
| **Arte del juego** (el predeterminado) | El arte del juego flotando despacio, su logo, el tiempo de esta sesión y el tiempo total de juego. Tras un minuto sin que la toques se atenúa y se corre unos píxeles de vez en cuando para evitar marcas en la pantalla. Tócala para despertarla. |
| **Compañero de Tandem** | Pip jugando contigo (su cara dice cómo va el juego), el nombre del juego, el tiempo de sesión y **Cerrar juego**, la tarjeta del Monitor, las herramientas, una fila corta de tus apps con **Todas las apps** y **Elegir** al final, y brillo, volumen y Wi-Fi. Una app que tocas se abre en la pantalla de abajo. |
| **Pantalla apagada** | Negra y quieta desde que empieza el juego: el mayor ahorro de batería que te puede dar la pantalla de abajo. Tócala y el arte del juego se enciende un minuto (con sus pestañas **Juego** y **Compañero**), y luego vuelve a oscurecerse sola. Ese primer toque solo la despierta, así nunca presionas un botón sin querer. |
| **Dejar al emulador** | Tandem no toca la pantalla de abajo. Es lo predeterminado en 3DS y DS, cuyos emuladores usan ambas pantallas. Wii U usa Arte del juego, porque Cemu deja vacía la pantalla de abajo. |

![El estilo Arte del juego mientras corre Pokémon Emerald: el arte y el logo del juego, los chips GBA y Jugando con el tiempo de esta sesión, el tiempo total de juego, y las pestañas Juego y Compañero arriba.](../../site/assets/screenshots/ingame-art.webp "Arte del juego, lo predeterminado mientras juegas")

Puedes elegir el estilo en tres niveles; lo que elige el juego le gana a lo del sistema, que le gana al ajuste:

- **Todos los juegos:** **Ajustes › Dos pantallas › Al jugar › Pantalla de abajo al jugar** (los emuladores de 3DS y DS conservan su propia pantalla, diga lo que diga).
- **Un sistema:** **Ajustes › Biblioteca y arte › Sistemas y emuladores**, <kbd>A</kbd> sobre el sistema › **Pantalla de abajo al jugar**.
- **Un juego:** <kbd>Y</kbd> › **Editar juego** › **Juego** › **Pantalla de abajo al jugar**.

Los juegos que se inician en la pantalla de abajo nunca la tienen.

#### El Monitor en el compañero

Mientras juegas, la pantalla de abajo tiene dos pestañas: **Juego** (la pantalla de abajo del propio emulador cuando
dibuja una, como hacen Peanuts+ y los emuladores de 3DS y DS; si no, el arte y los detalles del juego) y **Compañero**
(Pip, las herramientas, tus apps y el [Monitor](monitor.md)). El botón central abre el compañero desde donde sea,
también sobre la pantalla del emulador, con el mando: la cruceta te mueve, <kbd>A</kbd> presiona, <kbd>Y</kbd> en la
cabecera del juego cierra el juego (dos veces) y en la fila de apps elige sus apps (como su ícono **Elegir**). El
Monitor es su tarjeta; su botón **Compañero** (o <kbd>B</kbd>) te trae de vuelta.
<kbd>B</kbd> en el compañero, o el botón central otra vez, le devuelve al juego el mando y la pantalla de abajo.
Las apps del compañero (Discord, por ejemplo) se abren en la pantalla de abajo; sobre Peanuts+, su segunda pantalla se
hace a un lado para ellas hasta que vuelves a elegir **Juego**. Mira [el botón central](monitor.md#the-middle-button).

![La pestaña Compañero mientras corre Pokémon Emerald: Pip, el nombre del juego, su tiempo y Cerrar juego, la tarjeta del Monitor; en Este juego, Captura, Clip, Notas y Logros; en Apps, Todas las apps y Elegir; y brillo, volumen y Wi-Fi abajo.](../../site/assets/screenshots/guide/companion-panel-game.webp "El compañero")

**Apagar después de**, justo al lado, oscurece cualquier estilo tras 1, 2, 5 o 10 minutos sin tocar la pantalla de abajo (Nunca, lo predeterminado, deja el arte atenuado o el compañero visibles todo el juego). Con Pantalla apagada, también es cuánto tiempo se enciende la pantalla con un toque.

<details>
<summary>Cuándo vuelve una pantalla oscura, y lo que cuesta el temporizador</summary>

Una pantalla oscura vuelve con un toque, cuando el botón Home de un mando trae de vuelta el juego y su compañero desde debajo de otra app, cuando la consola despierta, cuando vuelves a Tandem y cuando termina el juego.

El temporizador no es más que una espera dentro del compañero mientras está a la vista: sin wake lock ni alarmas, así que nunca impide que la Thor se suspenda, y una pantalla oscura no tiene ningún temporizador corriendo.

</details>

<details>
<summary>Por qué Pantalla apagada usa píxeles negros en vez de apagar el panel</summary>

El panel de abajo de la Thor es OLED, así que un píxel negro es un píxel apagado, y no se dibuja ni se mide nada mientras está oscuro.

Android 13 no tiene forma de apagar una pantalla integrada mientras la otra sigue encendida (las dos están en el mismo grupo de energía, y `cmd display` solo puede fijar el brillo de la pantalla principal), y el ajuste de brillo propio de una ventana es un único valor para todas las pantallas en esta versión de Android, así que usarlo en la pantalla de abajo atenuaría el juego. En una OLED, un píxel negro cuesta lo mismo con cualquier brillo, así que no se pierde nada.

La primera vez que aparece un panel de Pantalla apagada con Shizuku en marcha, Tandem escribe en `adb logcat -s Tandem` lo que dice `dumpsys display` sobre la pantalla de abajo (su grupo de energía, su estado y su brillo) y cualquier clave de ajustes relacionada con la pantalla, por si el interruptor de segunda pantalla de AYN resulta alcanzable por ahí.

</details>

#### Botones en la pantalla de abajo

Las herramientas del compañero, en **Este juego** (desde el estilo Arte del juego, su pestaña **Compañero** te lleva a ellas):

- **Captura** (requiere [Shizuku](resume.md)) guarda la pantalla del juego en `ROMs/screenshots/`, donde la muestra la Galería, y la copia al portapapeles para pegarla en un chat. Una tarjetita con una miniatura te lo dice por un momento arriba en la pantalla de abajo, nunca sobre el juego; **Ajustes › Dos pantallas › Compañero y capturas › Aviso de captura** la desactiva (una captura que falla igual dice por qué).
- **Clip** graba los siguientes 15 segundos de la imagen y el sonido del juego, y tu voz, a menos que **Ajustes › Dos pantallas › Compañero y capturas › Voz en los clips** esté desactivado; tócalo otra vez para parar antes. Los clips van a `ROMs/clips/` y se reproducen, con sonido, en la Galería, que también puede compartir una imagen o un clip con el menú para compartir de Android.
- **Notas** abre el cuaderno del juego, con el táctil, con capturas directo a una nota, dibujos, listas de tareas y glosarios. Mira [Notas](notes.md).
- **Manual**, cuando el juego tiene un manual o una guía en `ROMs/manuals` (o uno elegido en su pantalla de edición). Muestra el manual en la pantalla de abajo, página por página, bajo el juego. Toca los lados de una página para pasarla, el centro para hacer zoom y la barra de abajo para saltar; la página donde ibas se recuerda para la próxima vez. Mira [Manuales y guías](library.md#manuals-and-guides).
- **Logros**, para un juego con un set de RetroAchievements cuando ya iniciaste sesión, al lado de Manual: el set bajo el juego, primero los que te faltan (**Bloqueados**, **Perdible**, **Todos**). Toca uno para ver su descripción completa y las pistas de otros jugadores, que ese toque descarga y que siguen borrosas hasta que las tocas. No se atenúa mientras está abierto. Mira [RetroAchievements](library.md#retroachievements).

#### Pantalla del juego

Los juegos de Switch se inician en [Eden Duo](https://github.com/igawa6/eden-duo) cuando está instalado (Eden con compañeros para cada juego). El juego se abre como siempre, con Tandem abajo. Cuando su compañero está listo (un paquete instalado para esa versión exacta del juego), un botón **Pantalla del juego** lo pone en la pantalla de abajo: el mapa de la isla y los bolsillos de Animal Crossing, el mapa de batalla y las unidades de Fire Emblem, y así. Su botón **Hide**, arriba a la derecha, le devuelve la pantalla a Tandem.

Tandem se da a sí mismo el permiso de control de Eden Duo con Shizuku la primera vez. Los juegos compilados por Peanuts Native dibujan su propio compañero; mira [Juegos de Switch](switch.md#peanuts-native).

#### El Deck

Los juegos de PC (GameNative, Winlator) y los [juegos por streaming](streaming.md) tienen un quinto estilo: un teclado y un trackpad para el juego de la pantalla de arriba.

- **Ábrelo** con **Deck** entre las herramientas del compañero mientras juegas, o hazlo la opción de **Pantalla de abajo al jugar** del juego o del sistema. Sus chips **Arte del juego** y **Compañero** te llevan de vuelta.
- **Dos teclados**, que cambias con los chips de arriba:
  - **Teclado completo:** letras, números, flechas, Enter, Tab, Esc, Retroceso. Su tecla **Fn** agrega la fila F1–F12 y **123** cambia las letras por un teclado numérico con Inicio, Fin, Re Pág y Av Pág.
  - **Teclas de juego:** el bloque WASD, Espacio, Shift, Ctrl, Q, E, R, F, Tab, Esc, 1–6, Enter, las flechas y los dos botones del mouse, que se quedan presionados mientras tu dedo lo esté.
- **Shift, Ctrl y Alt son fijas:** toca una para la siguiente tecla, mantenla para bloquearla hasta que la vuelvas a tocar. Una tecla mantenida se repite.
- **El trackpad** mueve el puntero del juego como el de una laptop: arrastrar lo mueve, un toque hace clic, un toque con dos dedos hace clic derecho, y arrastrar con dos dedos o la franja del borde derecho desplazan.
- **Ajustes › Controles › Deck** fija la sensibilidad del trackpad, los sonidos y la vibración de las teclas, y el teclado con el que abre el Deck.

El Deck nunca se atenúa ni se oscurece mientras está a la vista, diga lo que diga **Apagar después de**, así que no pierdes ninguna tecla por despertarlo.

> [!NOTE]
> El Deck requiere [acceso al dispositivo](resume.md): sin él, el chip de arriba dice **Requiere acceso al dispositivo**.

<details>
<summary>Directo o Shell, y juegos que ignoran el Deck</summary>

Con Shizuku, el chip de arriba dice cómo llegan las teclas al juego:

- **Directo** las mete directo en el servicio de entrada de Android, en unos pocos milisegundos, y el puntero sigue tu dedo.
- **Shell** quiere decir que Android no dejó a Tandem entrar en ese servicio, así que cada tecla es un comando `input`: una tecla tarda un momento en llegar, las teclas mantenidas no se repiten y el puntero en la pantalla del juego no se mueve; un toque hace clic donde apunta la marca azul del pad.

En ambos casos el mando se queda con el juego. Un juego que lee el teclado y el mouse directamente (algunas configuraciones de Winlator con raw input, una transmisión con el modo de mouse capturado) puede ignorar lo que envía el Deck; si pasa, cambia el juego al modo normal de teclado y mouse.

</details>

#### Suspensión y notificaciones

- **Pausar en suspensión** (**Ajustes › Al jugar › Rendimiento y suspensión**, activado de forma predeterminada, requiere el acceso propio de la consola, o Shizuku con root, y tener activado [Botón Home del mando](controls.md#the-controllers-home-guide-button)): un minuto después de que se apaga la pantalla, los juegos que quedaron abiertos se pausan, para que el audio de un emulador no mantenga despierta la consola. Siguen donde estaban cuando la despiertas.
- **Modo inmersión** (**Ajustes › Al jugar**, activado de forma predeterminada): mientras juegas, No interrumpir se activa con las reglas propias de Tandem, así que nada de Android se mete: ni notificaciones emergentes, ni sonidos, ni luces, ni vibraciones; solo las alarmas y el sonido del propio juego. Las notificaciones igual llegan a la barra para después. Al volver a Tandem, No interrumpir queda como estaba, y si lo activaste tú, nunca se toca.

<details>
<summary>Permitir el Modo inmersión</summary>

Necesita que Tandem tenga permiso en el acceso a No interrumpir de Android. Si dejaste que Pip muestre tus notificaciones, ya cuenta. Si no, con Shizuku, Tandem se da el permiso la primera vez que inicia un juego (o cuando presionas <kbd>A</kbd> en el ajuste); sin ninguno de los dos, el ajuste te abre la lista de Android.

</details>

#### El táctil y el botón Home

La pantalla de abajo responde al táctil; el mando se queda con el juego hasta que el botón central se lo pasa al compañero. Tocar una app le da los controles a esa app hasta que vuelves a tocar la pantalla del juego, como siempre hace Android. **Cerrar juego**, en la cabecera del juego, requiere Shizuku y pide un segundo toque.

Con una app abierta en la pantalla de abajo sobre el juego, <kbd>Home</kbd> trae de vuelta el juego y su compañero sin pausar el juego; presiónalo otra vez para ir a Tandem. Desde el propio juego, <kbd>Home</kbd> va a Tandem.

El compañero está pensado para no costar casi nada: Pip son unas pocas formas que se redibujan 30 veces por segundo mientras la pantalla está brillante (quieto con Reducir movimiento), su ánimo sale de una lectura de frames cada dos segundos, y una vez atenuado se redibuja solo dos veces por minuto.

### Mientras hay una app abierta

Cuando Tandem es tu app de inicio, también llena la pantalla de abajo cuando no hay nada más ahí, para que la lista de apps de Android no aparezca por accidente:

- Con una app al frente en la pantalla de arriba: el ícono y el nombre de esa app, el reloj, la batería y **Volver a Tandem**.
- Si no: el reloj y Pip sobre una imagen fija de tu fondo de la pantalla de abajo.

Se atenúa después de un minuto y nunca se queda con el mando. Con Shizuku, también se da cuenta de las apps abiertas desde Recientes o desde una notificación.

El launcher de Android sigue ahí cuando lo quieras: **Todas las apps › Inicio de Android** abre la pantalla de inicio de Android arriba, y el botón **Apps de Android** abre la lista de apps de Android abajo. Si eliges otra app de inicio, Android recupera su pantalla de abajo de siempre.

<details>
<summary>La pantalla de abajo muestra la lista de apps de Android o se queda negra</summary>

Justo después de instalar o actualizar Tandem, Android puede conservar su pantalla de abajo anterior hasta el siguiente reinicio; Tandem la cubre la próxima vez que inicia una app o un juego.

Si la pantalla de abajo se queda negra o muestra otra cosa mientras Tandem está abierto, revisa que la segunda pantalla esté activada en los ajustes de pantalla de la Thor, luego sal de Tandem con <kbd>Home</kbd> y vuelve a abrirlo.

</details>

## Perfiles de rendimiento

Corre un juego exigente rápido y a todo ventilador, y todo lo demás fresco y silencioso, sin tocar el centro de control.

El centro de control de la Thor tiene un modo de rendimiento (Estándar, Rendimiento, Alto rendimiento), un modo del ventilador (Apagado, Silencioso, Inteligente, Deportivo o una velocidad personalizada) y una frecuencia de refresco para la pantalla de arriba (60 o 120 Hz). Tandem puede fijarlos mientras dura un juego y dejarlos como estaban cuando vuelves:

- **Para todos los juegos:** **Ajustes › Al jugar › Rendimiento y suspensión**, las filas **Modo de rendimiento**, **Modo del ventilador** y **Frecuencia de refresco**. Cada una empieza en **No cambiar**, que la deja como la pusiste en el centro de control.
- **Para un juego:** <kbd>Y</kbd> sobre el juego › **Editar juego** › **Juego**, las mismas tres filas; <kbd>A</kbd> sobre una lista sus opciones. **Predeterminado** sigue los ajustes de arriba, **No cambiar** la deja en paz diga lo que diga el predeterminado, y un valor es el propio de este juego.

Un juego de Switch exigente puede tener Alto rendimiento, Deportivo y 120 Hz mientras los de Game Boy se quedan en el tranquilo modo Estándar y a 60 Hz. El perfil del juego aparece como una línea en la pantalla de abajo mientras juegas (“Alto rendimiento · Deportivo · 120 Hz”).

> [!NOTE]
> Esto requiere [acceso al dispositivo](resume.md): Android solo deja que el shell escriba las claves de AYN, tenga los permisos que tenga una app. El grupo Al jugar te lo dice hasta que esté listo.

<details>
<summary>Qué se restablece, y en otras consolas</summary>

Cuando termina la sesión, Tandem restablece exactamente lo que cambió, y nada más: un modo que cambias tú en el centro de control a mitad del juego se queda como lo pusiste, y un modo que ya estaba como quería el perfil nunca se toca. Una velocidad de ventilador personalizada es cosa de AYN y se deja como está. Si Tandem se cierra o se reinicia mientras juegas, los modos vuelven cuando termina la sesión del juego.

Tandem cambia los modos igual que el centro de control. En una consola sin los modos de AYN, las filas dejan su lugar a una nota, y nunca se escribe nada.

</details>

## Tandem Monitor y el botón central

Los números que muestra el panel de AYN vienen del emulador, que puede contar frames que nunca mostró. [Tandem Monitor](monitor.md) lee lo que de verdad recibió la pantalla y dice por qué un juego va lento (limitado por la GPU, limitado por la CPU, limitación térmica, memoria al límite, ritmo irregular). En un juego, el botón central trae el compañero con el mando, también sobre la pantalla de abajo del emulador, con el Monitor (y los interruptores de AYN al lado) a una pulsación dentro; <kbd>B</kbd> o el botón central otra vez le devuelven al juego su pantalla de abajo y el mando (mira [El botón central](monitor.md#the-middle-button)); mantén el botón para apagar la pantalla de abajo. **Frames por segundo al jugar** (Ajustes › Dos pantallas › Tandem Monitor) agrega los fps a la pantalla de abajo del juego: en la tarjeta del Monitor del compañero y como una etiqueta sobre el arte del juego. Para quedarte con el panel de AYN, elígelo en **Botón central** ahí mismo: también toma el control siempre que el panel de Tandem no responda.

## Continuar con Shizuku

[Continuar](resume.md) retoma un juego a mitad del nivel en vez de reiniciarlo. Requiere acceso al dispositivo, y la Thor tiene el suyo: actívalo en la configuración inicial o elige **Integrado** en **Ajustes › Al jugar › Al jugar › Acceso al dispositivo**. No hay nada que instalar ([más](resume.md#the-handhelds-own-device-access)).

¿Prefieres Shizuku? Entonces:

1. Instala [Shizuku](https://shizuku.rikka.app/) e inícialo con **depuración inalámbrica** (necesita Wi-Fi para iniciar, no para seguir corriendo).
2. Permite a Tandem, en su pantalla de configuración o después en la lista de apps autorizadas de Shizuku.
3. **Ajustes › Al jugar › Al jugar › Acceso al dispositivo** muestra **Shizuku** cuando funciona.

> [!IMPORTANT]
> Shizuku se detiene cuando la Thor se reinicia; vuelve a iniciarlo después de reiniciar. Hasta entonces, los juegos simplemente empiezan de cero.

![La página Continuar después de presionar Home a mitad del juego: una gran tarjeta Continuar de Pokémon Emerald con Continuar y Cerrar, junto a los íconos de sistemas.](../../site/assets/screenshots/resume.webp "Home a mitad del juego te lleva a la página Continuar")

## Controles

Lo esencial; la tabla completa está en la [referencia de controles](controls.md).

| Botón | Qué hace |
| --- | --- |
| Cruceta o stick izquierdo | Moverse |
| <kbd>A</kbd> | Abrir o jugar |
| <kbd>B</kbd> | Atrás |
| <kbd>X</kbd> | Buscar (algunos diseños del inicio lo usan para lo suyo) |
| <kbd>Y</kbd> | Opciones |
| <kbd>Start</kbd> | El panel Start (ahí están los Ajustes) |
| <kbd>Select</kbd> | [Siguiente partida](library.md#play-next): una idea de a qué jugar ahora. Mantenlo pulsado para el selector de juegos |
| <kbd>L1</kbd> / <kbd>R1</kbd> | En el inicio, las páginas, pestañas o secciones del diseño; dentro de un sistema, tarjetas más grandes o más pequeñas |

Tandem sigue lo que Android reporte como A y B; si los sientes invertidos, revisa la opción de distribución del mando del dispositivo.

## Consejos

- **Guarda los datos de Tandem junto a tus juegos.** **Ajustes › Tandem › Tus datos › Respaldar** guarda favoritos, tiempo de juego, el look, el diseño del inicio y las elecciones de emulador en `ROMs/tandem/backup/`; **Restaurar** los devuelve en un dispositivo nuevo.
- **Oculta lo que no juegas:** <kbd>Y</kbd> sobre un juego › **Editar juego** › **Organizar** › **Ocultar este juego**.
- **¿Ya escrapeaste con ES-DE?** Deja el arte donde está, en `ES-DE/downloaded_media` o en `ROMs/downloaded_media`; Tandem lo usa desde ahí.
