# Continuar y Shizuku

Tandem puede traer de vuelta un juego abierto en lugar de empezarlo desde cero. Esto requiere [el acceso propio de la consola](#the-handhelds-own-device-access) o Shizuku; sin ninguno de los dos, los juegos arrancan de nuevo, como en la mayoría de los frontends.

## Qué hace Continuar

Sales de un juego, curioseas un poco y vuelves justo a donde estabas.

Presiona <kbd>Home</kbd> en plena partida, échale un vistazo a lo que quieras y luego elige el mismo juego: si sigue abierto en su emulador, Tandem trae el emulador al frente exactamente como lo dejaste.

- Un juego resaltado que sigue abierto muestra la insignia **● Abierto**, y la indicación de <kbd>A</kbd> dice **Continuar**.
- Continuar es rápido: un zoom corto en vez de toda la animación de inicio, y sin la pregunta de “¿cerrar el juego abierto?”, porque no se cierra nada.
- Continuar suma tiempo de juego, pero no cuenta como una partida nueva.

## Por qué requiere acceso

Android no deja que las apps vean qué otras apps están abiertas. [Shizuku](https://shizuku.rikka.app/) permite que una app a la que tú le das permiso ejecute algunos comandos con permisos de nivel `adb`.

<details>
<summary>Los comandos que usa Continuar</summary>

- `ps -A -o NAME` y `dumpsys activity activities`, para ver qué emuladores tienen un juego abierto.
- `am force-stop <emulator package>`, para cerrar un emulador antes de cambiar de juego (mira [Cómo decide Tandem](#how-tandem-decides)).

</details>

### Qué cuenta como abierto

Un juego cuenta como abierto solo mientras su emulador tiene una ventana abierta, al frente o en Recientes.

- En los emuladores con una pantalla de juego aparte (Eden, Azahar, Dolphin, Cemu, DuckStation, AetherSX2, melonDS, Winlator), esa pantalla de juego tiene que estar abierta; su menú solo no cuenta.
- Un proceso que Android mantiene después de que cierras un juego nunca aparece como abierto ni genera preguntas.

## El acceso propio de la consola

Algunas consolas traen un acceso hecho por su fabricante; las de AYN y Retroid lo tienen. En ellas, todo lo de esta página funciona sin Shizuku: no hay nada que instalar.

Está desactivado hasta que lo actives, en la configuración inicial o en **Ajustes › Al jugar › Al jugar › Acceso al dispositivo**. La configuración inicial muestra lo que tu consola gana antes de preguntarte: continuar juegos, capturas y clips, el volumen del juego junto a tu música, los interruptores de Wi-Fi y Bluetooth y, en las consolas AYN, el rendimiento de cada juego. Una línea debajo nombra el resto, y <kbd>Y</kbd> muestra la lista completa.

| Opción | Qué significa |
| --- | --- |
| **Integrado** | Solo aparece si la consola lo tiene. Tandem primero dice qué permite y luego pregunta. |
| **Shizuku** | La app que se explica abajo. Si ya la usas, nada cambia hasta que elijas. |
| **Desactivado** | Los juegos empiezan de cero y las funciones de abajo no están disponibles. |

![Ajustes › Al jugar: la fila Acceso al dispositivo con Integrado, Shizuku y Desactivado, Integrado elegido, y al lado lo que ese acceso le permite a Tandem.](../../../../site/assets/screenshots/guide/device-access.webp "Acceso al dispositivo")

Tandem inicia un pequeño ayudante propio que solo hace una lista fija de cosas y no responde a ninguna otra app. Elige **Desactivado** y se detiene al momento.

Con **Integrado**, el juego también tiene su propio volumen: bájalo, o quítalo del todo para oír solo tu música. Vale para el juego que tienes delante y vuelve a la normalidad cuando el juego se cierra, cuando Tandem se detiene o cuando eliges **Desactivado**. En algunos juegos de Android, los efectos cortos no se pueden bajar así.

**Si ya usas Shizuku** en una de estas consolas, Tandem te habla de **Integrado** una sola vez, al final de las Novedades tras una actualización. **Cambiar** muestra lo que permite y te pregunta; **Ahora no** deja todo como está, y no se vuelve a mencionar. Mientras el volumen del juego no esté disponible, la [página de música](music.md) del compañero dice **Requiere el acceso integrado** en su lugar; elige esa fila para activarlo sin salir del juego.

- **Reinicia la consola**: el servicio del fabricante no respondió. Reinicia para intentarlo de nuevo; mientras tanto puedes usar Shizuku.
- **No disponible**: el sistema de la consola no lo permite, por ejemplo tras una actualización. Usa Shizuku.

## Para qué se usa Shizuku

Continuar es el motivo principal, pero una vez que está en marcha Shizuku o el acceso propio de la consola, otras funciones también lo usan. Sin él, cada una simplemente no está disponible (su ajuste dice **Requiere acceso al dispositivo**), y todo lo demás funciona.

| Función | Sin acceso al dispositivo |
| --- | --- |
| [Continuar](#what-resume-does), la insignia **● Abierto**, el selector de juegos | Los juegos arrancan de nuevo |
| **Cerrar el juego anterior**, **Preguntar antes de cerrar**, **Cerrar juego** en el compañero | Tandem nunca cierra juegos |
| La **Captura** del compañero, y **+ Captura** en [Notas](notes.md) | No hay capturas desde la pantalla de abajo |
| El **Clip** del compañero empieza sin pedir permiso | Android pide el micrófono y la captura de pantalla |
| El teclado y el trackpad del [Deck](ayn-thor.md#while-you-play) | El Deck dice **Requiere acceso al dispositivo** |
| Los [perfiles de rendimiento](ayn-thor.md#performance-profiles) en las consolas AYN | Las filas dicen **Requiere acceso al dispositivo** |
| [Mover apps](apps.md#moving-an-open-app) entre pantallas manteniendo Atrás | No disponible |
| [Jugar con un mando](controls.md#play-with-a-controller-passthrough) (o root) | Un mando nuevo hay que asignarlo en cada emulador |
| Los íconos de Wi-Fi, Bluetooth y Modo avión se cambian ahí mismo en Ajustes rápidos | Los íconos abren la página de ajustes de Android |
| Darse a sí mismo el acceso a notificaciones y el acceso a No interrumpir | Los das tú en los ajustes de Android |
| Instalar una actualización de Tandem sin preguntar | Android te pide confirmar |
| Darse a sí mismo el permiso de control de Eden Duo para el botón **Pantalla del juego** | Tandem no puede dárselo solo |
| [Peanuts Native](switch.md#peanuts-native): juegos de Switch nativos y **Compilar versión nativa** | Los juegos de Switch se juegan en Eden Duo o Eden |
| **Cerrarla con el juego**, en la app complementaria de un juego | La app se queda abierta |
| **Juegos ocultos sin conexión** ([modo privado](privacy.md#private-mode)) | No disponible |
| **Pausar en suspensión** (requiere el acceso propio de la consola, o Shizuku **con root**) | Los juegos siguen corriendo con la pantalla apagada |
| La [sincronización de partidas de Switch](switch.md#one-save-across-eden-duo-and-peanuts-native) (requiere el acceso propio de la consola o root) | Cada app conserva su propia partida |

## Configurar Shizuku

No hace falta si la consola tiene su propio acceso. Se configura una sola vez, y después de cada reinicio hay que volver a iniciar Shizuku, que es rapidito.

1. Instala Shizuku y ábrelo.
2. Inícialo. Sin root, usa **Start via wireless debugging** y sigue sus pasos de vinculación (el Wi-Fi hace falta para iniciarlo, no para que siga corriendo).
3. Dale permiso a Tandem: en la pantalla de configuración de Tandem (**¿Permitir el acceso al dispositivo?**) si Shizuku ya está en marcha, o después en la lista de apps autorizadas de Shizuku.
4. **Ajustes › Al jugar › Al jugar › Acceso al dispositivo** muestra **Shizuku** cuando ya funciona.

> [!IMPORTANT]
> En la mayoría de los dispositivos Shizuku no sobrevive a un reinicio: vuelve a iniciarlo después de reiniciar.

## Cómo decide Tandem

Lo que pasa cuando inicias un juego mientras otro sigue abierto.

Un emulador tiene un solo juego a la vez, sea cual sea el sistema: RetroArch corre todos los núcleos, y GameNative o Winlator corren todos los juegos de PC. Los juegos en emuladores **distintos** pueden quedarse abiertos a la vez.

Cuando presionas <kbd>A</kbd> en un juego, Tandem:

1. Comprueba si el emulador del juego está abierto.
2. Si lo está, y el último juego que Tandem inició ahí es este, lo trae al frente. Eso es continuar.
3. Si tiene abierto un juego **distinto**, primero cierra el emulador y luego inicia el juego nuevo. Algunos emuladores ignoran un juego nuevo mientras hay otro abierto, así que esta es la única forma confiable de cambiar.
4. Con **Cerrar el juego anterior** activado, también cierra todos los demás emuladores abiertos.
5. Si no, inicia el juego normalmente.

> [!WARNING]
> Los pasos 3 y 4 cierran los emuladores como lo hace **Forzar detención** de Android. Se pierde todo lo que no esté guardado en esos juegos.
> Guarda primero, o usa los estados guardados del emulador.

### Cerrar el juego anterior

**Ajustes › Al jugar › Al jugar › Cerrar el juego anterior** (activado de forma predeterminada) cierra los otros emuladores cuando inicias un juego, para que un juego olvidado en segundo plano no gaste memoria ni batería. Desactívalo para mantener abiertos juegos en emuladores distintos; el [selector de juegos](controls.md) (mantén <kbd>Select</kbd>) los lista.

### Tandem pregunta primero

Antes de cerrar un juego que inició, Tandem pregunta. Si un juego que Tandem inició sigue abierto e iniciar el que elegiste lo cerraría, una pregunta nombra el juego abierto (o cada uno, con su portada y el tiempo de la sesión):

| Botón | Qué hace |
| --- | --- |
| **Continuar** el juego abierto (resaltado primero) | Vuelve a él. No se cierra nada. |
| **Cerrar e iniciar** el juego nuevo | Presiona <kbd>A</kbd> dos veces. El juego abierto se cierra y empieza el nuevo. |
| **Cancelar** (<kbd>B</kbd>) | Vuelve a la biblioteca. |
| **No volver a preguntar** (<kbd>Y</kbd>) | Deja de preguntar. Esta vez no se cierra nada; presiona <kbd>A</kbd> otra vez para iniciar. |

Esto aplica donde sea que inicies un juego: cuadrículas, búsqueda, colecciones, Siguiente partida, el panel Start, el selector de juegos y los widgets. **Ajustes › Al jugar › Al jugar › Preguntar antes de cerrar** trae la pregunta de vuelta o la desactiva.

<details>
<summary>Cuándo Tandem cierra sin preguntar</summary>

Tandem solo pregunta por los juegos que inició él mismo, porque solo esos pueden tener progreso que perder.

- Un emulador que abriste por tu cuenta, o que se reinició desde que Tandem inició un juego en él, se cierra sin preguntar: su menú o sus ajustes no tienen nada que guardar.
- Si el archivo del juego se borró desde entonces, la pregunta nombra el emulador, para no nombrar nunca un juego que en realidad ya no está.
- En modo privado, un juego oculto aparece solo como **Un juego oculto sigue abierto**.

</details>

## Solución de problemas

**La insignia nunca aparece.** Mira **Ajustes › Al jugar › Al jugar › Acceso al dispositivo**. Si dice **Desactivado** y usas Shizuku, Shizuku no está en marcha o Tandem no tiene permiso en él.

**El juego se reinició de todos modos.** Puede que Android haya cerrado el emulador en segundo plano para liberar memoria, o que el emulador se cierre cuando sales de él; busca en sus ajustes una opción de “pausar en segundo plano”.

**Un juego quedó en una ventanita.** Una app que se encoge a una ventana flotante (picture-in-picture) cuando presionas <kbd>Home</kbd> (Moonlight, con ese ajuste activado, mantiene conectado así un [juego por streaming](streaming.md)) sigue abierta. Presionar <kbd>A</kbd> en su juego vuelve a abrir la ventana a pantalla completa; nada se reinicia.

**Continuó lo que no era.** Tandem solo conoce el último juego que inició en ese emulador. Si abriste otro juego desde dentro del emulador, cierra el emulador y vuelve a elegir el juego.
