# Tus juegos en tu PC: la Tienda

Guarda tus propios juegos en tu PC, recórrelos en la consola como en una tienda y obtén los que quieras cuando quieras. Nada está a la venta: la Tienda solo muestra los juegos que tú pusiste en tu PC.

> [!NOTE]
> Desactivado hasta que conectes una PC. Hasta entonces Tandem no le pide nada a nadie para esto, y nada se ejecuta.

Hay dos formas de conectar. **Una carpeta en tu PC** es la sencilla: un programa gratuito y un comando. **RomM** es para quien ya tiene un servidor [RomM](https://romm.app).

## Conectar una carpeta de tu PC

1. En la PC, instala [rclone](https://rclone.org/install/) (un programa pequeño para Windows, macOS y Linux; sin cuenta).
2. Pon tus juegos en una sola carpeta, con una carpeta para cada sistema: `Games/snes`, `Games/psx`… Los nombres son los que Tandem conoce de la carpeta `ROMs` ([todos los sistemas y sus nombres](platforms.md)).
3. En la consola, abre la Tienda y pulsa **Conectar** (o **Ajustes › Biblioteca y arte › Juegos de la PC › Conectar tu PC**), y elige **En una carpeta de mi PC**. Tandem te guía paso a paso: <kbd>A</kbd> avanza y <kbd>B</kbd> vuelve.
4. En la PC, abre la Terminal y escribe el comando que muestra Tandem, con tu carpeta de juegos en lugar de `"Games"`. Puedes arrastrar la carpeta a la Terminal en vez de escribir dónde está.

   ```sh
   rclone serve webdav "Games" --read-only --dir-cache-time 10s --addr :8080 --user tandem --pass <la contraseña que muestra Tandem>
   ```

   Déjalo funcionando mientras quieras llegar a tus juegos. En Windows, permítelo en redes privadas cuando pregunte el firewall.
5. Tandem busca tu PC en tu Wi-Fi. Elígela cuando aparezca, o usa **Escribir la dirección**, con el puerto: `192.168.1.20:8080`. (Windows: `ipconfig`; macOS y Linux: los ajustes de red, o `ip addr`.)
6. Tandem avisa una vez de que la dirección no tiene cifrado, y luego se conecta y dice cuántos juegos encontró.

Tandem crea una contraseña solo para esto. **Nombre y contraseña**, en la página del comando, la cambia, o cambia el puerto si otro programa ya usa el 8080.

Con `--read-only`, nada en tu PC se puede cambiar ni borrar por esta conexión, ni por Tandem ni por nadie.

Los juegos nuevos aparecen cuando rclone los nota, hasta cinco minutos después de copiarlos. Agrega `--dir-cache-time 10s` al comando para verlos antes.

### Si el firewall de tu PC lo impide

Tandem dice **Tu PC no responde** cuando la PC descarta la conexión. Abre el puerto solo para tu red de casa. Usa el puerto de tu comando, o el de RomM.

**Windows:** comprueba que tu red de casa esté marcada como **Privada** (Configuración › Red e Internet). Después, en PowerShell abierto como administrador:

```powershell
New-NetFirewallRule -DisplayName "Tandem games" -Direction Inbound -Action Allow -Protocol TCP -LocalPort 8080 -Profile Private -RemoteAddress LocalSubnet
```

Si alguna vez pulsaste **Cancelar** cuando preguntó el firewall, Windows seguirá bloqueando rclone: en **Permitir una aplicación a través de Firewall de Windows**, marca **Privada** para rclone y deja **Pública** sin marcar.

**macOS:** solo si el firewall está activado. En **Ajustes del Sistema › Red › Firewall › Opciones**, añade rclone y elige **Permitir conexiones entrantes**. macOS permite un programa en todas las redes, así que cierra rclone cuando te lleves el Mac a otro sitio.

**Linux:** pon tu propia red en lugar de `192.168.1.0/24` y usa las líneas del firewall que tengas.

```sh
# ufw (Ubuntu, Mint…)
sudo ufw allow from 192.168.1.0/24 to any port 8080 proto tcp
# firewalld (Fedora…)
sudo firewall-cmd --permanent --add-rich-rule='rule family="ipv4" source address="192.168.1.0/24" port port="8080" protocol="tcp" accept'
sudo firewall-cmd --reload
```

```nix
# NixOS, configuration.nix
networking.firewall.extraCommands = "iptables -A nixos-fw -p tcp -s 192.168.1.0/24 --dport 8080 -j nixos-fw-accept";
```

¿Hay una VPN activa en la consola o en la PC? Activa su opción para la red local (suele llamarse **acceso a la LAN** o **detección de red local**).

### Con cifrado

En la red de tu casa suele bastar una contraseña que no usas en ningún otro lugar. Para cifrar también todo lo demás, crea un certificado una vez y dáselo a rclone:

```sh
openssl req -x509 -newkey rsa:2048 -nodes -days 3650 -subj "/CN=my-pc" -keyout key.pem -out cert.pem
openssl x509 -in cert.pem -noout -fingerprint -sha256
rclone serve webdav . --read-only --dir-cache-time 10s --addr :8443 --user tandem --pass <contraseña> --cert cert.pem --key key.pem
```

Escribe la dirección con `https://` delante. Tandem muestra el código del certificado: acéptalo si es el mismo que imprimió el segundo comando. Desde entonces Tandem solo habla con ese certificado, y se detiene si alguna vez cambia.

## Conectar RomM

RomM 4.8 o posterior.

1. En la Tienda, pulsa **Conectar** (o **Ajustes › Biblioteca y arte › Juegos de la PC › Conectar tu PC**), elige **RomM** y escribe su dirección.
2. RomM 5.4 y posterior: escanea la imagen con un teléfono con tu sesión de RomM iniciada, o abre la página que indica Tandem y escribe el código. Versiones anteriores, o si lo prefieres: **De otra manera** y luego **Escribir un código de RomM** (tu perfil › **Client API Tokens** › **Pair device**), o **Pegar una clave** que hayas creado ahí.

Tandem solo pide permiso para leer tus juegos, sus imágenes, tus plataformas y tus colecciones. Nunca pide tu contraseña de RomM. Los títulos, las descripciones y las carátulas vienen de RomM; lo que cambies o escrapees en Tandem va primero.

## La Tienda

Ábrela desde la barra del sistema, arriba en el inicio, desde **Ajustes › Biblioteca y arte › Juegos de la PC › Abrir la Tienda**, o desde las herramientas del menú Start.

![La Tienda con una PC inventada: primero Añadidos hace poco y luego una fila de juegos por sistema.](../../../../site/assets/screenshots/guide/shop.webp "La Tienda")
![La pantalla inferior de la Tienda: el arte y los detalles del juego resaltado.](../../../../site/assets/screenshots/guide/shop-bottom.webp "Un juego de tu PC")

| Botón | Qué hace |
| --- | --- |
| <kbd>A</kbd> | Obtiene el juego, lo abre si ya está en la consola, o muestra su descarga |
| <kbd>X</kbd> | Busca |
| <kbd>L1</kbd> / <kbd>R1</kbd> | Pasa de un sistema a otro |
| <kbd>Y</kbd> | El menú de una descarga, en la página Descargas |
| <kbd>B</kbd> | Atrás |

El juego resaltado llena la parte de arriba con su arte, cuánto ocupa y si ya está aquí. Primero va **Añadidos hace poco**, y luego una fila por sistema; **Ver todo** abre el resto. Los botones sobre las filas muestran todos los juegos, solo los que siguen en tu PC, o los de la consola.

Los juegos muestran sus carátulas solos: el arte que ya está en la consola o, si no, la imagen que tiene tu PC (una carátula de RomM, o una guardada con los juegos: `Some Game.png` junto al juego, `cover.jpg` en su carpeta, el `downloaded_media` de ES-DE o lo que indique un `gamelist.xml`). Para los demás, Tandem pregunta una vez si tus [fuentes de imágenes](scraping.md) pueden buscar; **Ajustes › Biblioteca y arte › Juegos de la PC › Buscar carátulas** lo cambia después. La carátula viene con el juego cuando lo obtienes. **Escrapear biblioteca** encuentra todo lo demás, como para los juegos de la consola.

## En tu biblioteca

Los juegos de tu PC también aparecen en sus sistemas, en las colecciones y en la búsqueda, en todos los diseños, con una nube pequeña. Un juego que está en los dos lados aparece una sola vez, como el de la consola: Tandem se guía por el nombre del archivo en el mismo sistema, por su ID de título, por su hash cuando el servidor lo da, o por su nombre si la región, el disco y demás no dicen otra cosa.

- <kbd>Y</kbd> en una lista › **En la biblioteca** muestra todos los juegos, los de la consola o los de tu PC, hasta que se cierre Tandem.
- **Juegos de la PC en la biblioteca** desactivado deja los juegos que no tienes solo en la Tienda.
- Mientras no se pueda llegar a tu PC, sus juegos se ven atenuados y con la nube tachada. Los juegos de la consola nunca se ven afectados.

## Obtener un juego

<kbd>A</kbd> muestra cuánto ocupa, cuánto queda libre y dónde se guarda; **Obtener** lo empieza. Un anillo en su mosaico se va llenando mientras llega. Se descarga uno a la vez; los demás esperan en orden.

- Las descargas siguen mientras juegas o usas otras apps, y retoman donde quedaron tras un corte o un reinicio. Puedes apagar las pantallas y dejar la consola a un lado. Si tu PC no responde durante unos minutos, esperan y siguen cuando Tandem vuelva a encontrarla; con un 15 % de batería o menos, esperan al cargador.
- **Descargas** (desde la Tienda) dice de cada juego qué pasa ahora, y por qué si se detiene. <kbd>A</kbd> siempre hace lo que ayuda: pausar, reanudar, liberar espacio, conectar otra vez. <kbd>Y</kbd> tiene lo demás, como poner uno primero.
- Todo lo que necesita un juego viene con él: discos, pistas, carpetas. Un `.zip` de un sistema cuyos emuladores no saben leerlo se descomprime. Los `.7z` y `.rar` se dejan como están, y solo aparecen en los sistemas que los aceptan.
- Nunca se reemplaza nada que ya esté en la consola. Si hay un archivo con ese nombre, Tandem lo dice y se detiene.
- Siempre quedan libres 200 MB.

**Guardar juegos en** elige a qué carpeta van los juegos nuevos: `ROMs` de Tandem, o una que agregaste, por ejemplo en una tarjeta SD.

Para quitar un juego de la consola, <kbd>Y</kbd> › **Editar juego** › **Quitar de esta consola**. Sigue en tu PC, y vuelve a mostrarse con su nube. Para conservar su icono, su tiempo de juego y sus carpetas tal como están, [archívalo](library.md#archiving-a-game).

## Guarda tus partidas en tu PC

Tus partidas pueden ser las mismas en todos tus dispositivos, con una carpeta de tu propia PC. Está desactivado hasta que lo actives.

1. Crea en tu PC una carpeta vacía para las partidas. No uses la de tus juegos.
2. Ejecuta el comando que muestra Tandem, junto al de tus juegos:

   ```
   rclone serve webdav "Saves" --addr :8081 --user tandem --pass <la contraseña que muestra Tandem>
   ```

3. Activa las partidas en Tandem. Encuentra la carpeta en la misma PC.

En esta carpeta se puede escribir, por eso tiene su propia contraseña. Tus juegos siguen siendo de solo lectura. Antes de empezar un juego, Tandem busca un momento una partida más nueva; si tu PC está apagada, el juego empieza sin más. Si una partida más nueva tarda más de unos tres segundos, Tandem muestra cuánto falta: espera, o presiona <kbd>A</kbd> para jugar con la partida de este dispositivo. Al cerrarlo, la partida va a tu PC. Si cambiaron las dos, Tandem pregunta cuál conservar, señala la más reciente y guarda también la otra. Dos dispositivos con el mismo nombre se distinguen por un código corto; ponle a cada uno su nombre en los ajustes de Android para ver ese.

![Las dos pantallas cuando una partida cambió en dos sitios: ¿Qué partida quieres conservar? para Coral Quest, con Este dispositivo y Otro dispositivo lado a lado, cada una con su fecha y tamaño, la más nueva marcada, y debajo Decidir más tarde.](../../../../site/assets/screenshots/guide/save-question.webp "¿Qué partida quieres conservar? (ilustración)")
![Partidas anteriores de Coral Quest: tres partidas en una lista, cada una con su fecha, el dispositivo del que vino y su tamaño.](../../../../site/assets/screenshots/guide/save-earlier.webp "Partidas anteriores (ilustración)")

| Compatible | |
|---|---|
| RetroArch | mGBA, Gambatte, Gearboy, SameBoy, gpSP, VBA-M, Snes9x, bsnes, FCEUmm, Nestopia, Mesen, Mesen-S, Genesis Plus GX, PicoDrive, Mupen64Plus-Next, ParaLLEl N64, PCSX-ReARMed. No los juegos en disco, salvo PlayStation |
| melonDS | Partidas guardadas junto al juego |

Los demás emuladores y los estados guardados no son compatibles. Tandem lo dice en el juego. RomM aún no puede guardar estas partidas.

## Si algo sale mal

| Tandem dice | Qué hacer |
| --- | --- |
| Ahí no se comparte nada | ¿La PC está encendida y rclone sigue funcionando? ¿Están en la misma red? ¿El firewall deja pasar a rclone? |
| Tu PC no responde | Lo más probable es el firewall: [abre el puerto](#if-your-pcs-firewall-is-in-the-way). Una VPN puede causar lo mismo |
| La contraseña no coincide | Copia de nuevo el comando: cada conexión nueva tiene su propia contraseña |
| Esa no es tu carpeta de juegos | Otra cosa usa ese puerto. Elige otro en `--addr`, y en la dirección |
| Sin cifrado, solo valen direcciones de tu propia red | Fuera de casa, usa `https://`, o una red privada como Tailscale |
| Se omitieron archivos | Su nombre no se puede guardar en Android o en una tarjeta SD (`:`, `?`, un nombre que termina en punto…). Cámbialo en la PC |
| Faltan algunos juegos | Tu PC está encendida, pero el disco con esos juegos no. Cuando vuelva, los juegos y sus descargas siguen solos. Si los borraste, elige **Juegos que faltan** › **Quitar de la lista**; a los 7 días se van solos |

¿Tu PC tiene otra dirección? Abre la Tienda: Tandem la busca en la misma red y pregunta **¿Es esta tu PC?** Pulsa **Conectar** y todo sigue. ¿Otra contraseña? **Ajustes › Biblioteca y arte › Juegos de la PC › Conectar otra vez** muestra de nuevo tu comando. Tu lista y tus descargas se quedan.

## Qué envía Tandem, y qué guarda

Tandem solo habla con la dirección que escribiste o elegiste, y solo mientras hay una PC conectada: cuando abres Tandem (como mucho cada 15 minutos), cuando le pides que mire, y cuando obtienes un juego. No sigue ninguna dirección que apunte a otro lugar. La contraseña o la clave se sella con el almacén de claves de Android en un archivo que nunca está en las copias de Tandem ni de Android, y se quita de los informes de errores. En el [modo privado](privacy.md#private-mode) no se envía nada, y una descarga en curso se detiene donde está.

**Buscar tu PC** solo ocurre mientras esa página está abierta, o mientras la Tienda está abierta y tu PC no está donde estaba. Tandem pregunta a las direcciones de tu propia red Wi-Fi (254 como mucho, durante 25 segundos como mucho, y solo en el puerto del comando) si comparten una carpeta. No envía ningún nombre ni contraseña, nunca pasa por una VPN, y en modo privado no busca nada. Sin cifrado, ninguna respuesta puede demostrar que viene de tu PC, así que una dirección nueva solo recibe tu contraseña cuando dices que sí; una con un certificado que aceptaste lo demuestra primero. Y una dirección que ya no responde como tu PC no recibe nada.

**Desconectar tu PC** olvida la dirección, la contraseña, la lista y las imágenes. Los juegos de la consola se quedan.
