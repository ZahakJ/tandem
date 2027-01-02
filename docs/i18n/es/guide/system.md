# Sistema: memoria y almacenamiento

**Sistema** muestra lo que está corriendo en tu consola y lo que llena su almacenamiento, y te deja cerrar apps y
borrar archivos. Viene de maravilla cuando algo que abriste fuera de Tandem sigue corriendo: la página Continuar de
Tandem solo conoce los juegos que inició él, Sistema lo ve todo.

Ábrelo con <kbd>A</kbd> sobre el widget **Almacenamiento** o **Monitor del sistema** (cada uno abre su propia pestaña),
desde **Start › Memoria y espacio**, o búscalo (<kbd>X</kbd>, y luego “system”, “ram” o “storage”). No está en la
cuadrícula del inicio por defecto: <kbd>Y</kbd> en un espacio vacío › **Nuevo ›** › **App de Tandem…** lo pone ahí.

<kbd>L1</kbd> y <kbd>R1</kbd> cambian entre las tres pestañas: Memoria, Almacenamiento y **Monitor**, [Tandem Monitor](monitor.md) (los fps reales y lo que frena a un juego). La pantalla de abajo muestra la app o el archivo resaltado, o un
desglose de toda la pestaña; en Monitor, un vistazo en vivo a la memoria libre, las apps que más ocupan y el
almacenamiento libre.

Sistema ve las otras apps a través del [acceso al dispositivo](resume.md), igual que Continuar. Sin él, Memoria solo muestra Tandem y
Almacenamiento no puede medir apps ni datos de emuladores; las dos lo avisan.

## Memoria

![Sistema en la pestaña Memoria: un anillo con el 60 % en uso y 4,9 GB libres de 12 GB, una gráfica del último minuto, la memoria usada, la caché y la de intercambio; a la derecha lo que está abierto: Coral Quest en segundo plano, Tandem al frente, el propio Android y dos apps.](../../../../site/assets/screenshots/guide/system-memory.webp "Memoria")

- **Memoria libre** es lo que las apps pueden usar ahora mismo (la cifra “disponible” del propio Android, incluida la
  caché que puede devolver). La gráfica muestra el último minuto. Se actualiza más o menos una vez por segundo mientras
  usas Tandem y se pausa cuando lo dejas quieto, así que en segundo plano no cuesta nada.
- **La lista** son todas las apps que corren, de la más grande a la más pequeña: juegos y emuladores con el arte de su
  juego, apps que abriste fuera de Tandem y los servicios del propio Android. Cada una dice si está **Al frente**,
  **Corriendo** (se ve o se oye, como la música), en **Segundo plano** o **En caché** (guardada solo para que abra más
  rápido).
- **Los tamaños** son la parte justa de cada app: lo que varias apps usan en común se reparte entre ellas, así que la
  lista suma lo que de verdad está en uso. **Núcleo del sistema** es lo que ocupan el kernel y los controladores de
  Android, que no es de ninguna app. Medir tarda hasta un segundo, así que se hace al abrir la página y luego más o menos
  una vez por minuto; <kbd>Select</kbd> mide de nuevo.
- <kbd>A</kbd> trae una app al frente, en su propia ventana.
- <kbd>Y</kbd> la cierra. Presiónalo dos veces: al cerrar un juego se pierde lo que no esté guardado.
- <kbd>X</kbd> cierra todas las apps en segundo plano que no sean un juego ni un emulador. Las apps que estás usando
  (al frente, reproduciendo música) se quedan abiertas.
- Un candado marca lo que Tandem nunca cierra: Tandem mismo, las partes propias de Android (System UI, Google Play
  services, Shizuku), tu teclado y tu app de inicio. La pantalla de abajo dice por qué.

## Almacenamiento

![Sistema en la pestaña Almacenamiento: 113 GB libres con una barra de colores y una lista de lo que la llena (Juegos, Juegos de PC, Arte y videos, Datos de emuladores, Tandem); a la derecha los Lugares: Almacenamiento interno, ROMs, Archivos más grandes, Cachés de emuladores y Cachés de sombreadores viejas, cada uno con su tamaño.](../../../../site/assets/screenshots/guide/system-storage.webp "Almacenamiento")

- **Espacio libre** y una barra de lo que llena el resto: **Juegos** (tus carpetas de juegos, por sistema), **Juegos de
  PC**, **Arte y videos** (lo que descargó Tandem), **Datos de emuladores**, **Tandem**, **Apps** y **Otros**.
  <kbd>A</kbd> sobre uno te lleva a donde está ese espacio.
- Los tamaños se miden en segundo plano mientras la pestaña está abierta y se guardan para la próxima vez.
  <kbd>Select</kbd> vuelve a medir.
- **Lugares**: todo tu almacenamiento y tu carpeta de juegos para explorar, **Archivos más grandes**, **Cachés de
  emuladores**, **Cachés de sombreadores viejas** (sin usar desde hace 30 días) y **Caché de Tandem**.
- **Explorar**: primero las carpetas, con sus tamaños a medida que se miden. <kbd>A</kbd> abre una carpeta,
  <kbd>B</kbd> vuelve, <kbd>X</kbd> ordena por tamaño, nombre o fecha.
- **Borrar**: <kbd>Y</kbd> › **Borrar…**, y luego mantén <kbd>A</kbd>. La pregunta dice qué se va y cuánto espacio
  libera. El archivo de un juego se borra como lo hace **Borrar juego**, así que sale de tu biblioteca con sus partes.

Algunas cosas no se pueden borrar aquí: todo tu almacenamiento, una carpeta de juegos que lee Tandem (o una carpeta que
tenga una), las carpetas propias de Android (DCIM, Download y similares: lo que tienen dentro sí se puede borrar), los
datos propios de Tandem y todo lo que las apps guardan en `Android/`, salvo las cachés de emuladores. Vaciar una caché
pregunta una vez más: el emulador la vuelve a crear, así que un juego puede trabarse un poquito la primera vez después.
