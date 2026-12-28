# Compilar desde el código fuente

Compila el APK de Tandem en Linux, macOS o Windows, con Android Studio o con el wrapper de Gradle, e instálalo en un dispositivo.

## Qué necesitas

- **JDK 17 o 21.** Android Studio trae uno que funciona; en la línea de comandos, cualquier JDK 17 o 21 (Temurin, por ejemplo).
- **Android SDK** con la plataforma 34 (`platforms;android-34`) y build-tools 34.0.0 (`build-tools;34.0.0`).
- **Android NDK** (opcional, cualquiera reciente; la CI usa 29.0.14206865) para el ayudante del passthrough del mando. Sin él, Tandem se compila sin esa función.
- Git.

Gradle viene con el repositorio (`./gradlew`, o `gradlew.bat` en Windows); la primera compilación descarga Gradle 8.9 y todo lo demás que necesita.

```sh
git clone https://github.com/ZahakJ/tandem
cd tandem
```

## Con Android Studio

Android Studio Koala (2024.1) o más nuevo.

1. **File › Open** y elige la carpeta `tandem`. Android Studio encuentra el SDK solo y lo escribe en `local.properties`.
2. Si te lo pregunta, deja que instale las partes del SDK que faltan. Si no, abre **Tools › SDK Manager** y marca Android 14 (API 34) en **SDK Platforms**, y Android SDK Build-Tools 34.0.0 y NDK (Side by side) en **SDK Tools**.
3. Elige la configuración **app** y presiona **Run** con un dispositivo conectado, o compila un APK desde el menú **Build**.

## En la línea de comandos

Instala un JDK 17 y las herramientas de línea de comandos del Android SDK, y luego dile a Gradle dónde está el SDK, ya sea con una variable de entorno:

```sh
export ANDROID_HOME="$HOME/Android/Sdk"          # Linux
export ANDROID_HOME="$HOME/Library/Android/sdk"  # macOS
```

```bat
set ANDROID_HOME=%LOCALAPPDATA%\Android\Sdk
```

o con un archivo `local.properties` en la raíz del repositorio (git lo ignora; en Windows escribe la ruta con `/` o `\\`):

```properties
sdk.dir=/home/you/Android/Sdk
```

Instala los paquetes del SDK (sáltate el NDK si no necesitas el passthrough del mando):

```sh
sdkmanager "platforms;android-34" "build-tools;34.0.0" "ndk;29.0.14206865"
```

y compila:

```sh
./gradlew assembleDebug
```

En Windows, usa `gradlew.bat assembleDebug` (o `.\gradlew assembleDebug` en PowerShell); todo lo demás es igual.

## Dónde queda el APK

| Comando | Resultado |
| --- | --- |
| `./gradlew assembleDebug` | `app/build/outputs/apk/debug/app-debug.apk` |
| `./gradlew assembleRelease -Ptandem.noDiscord` | `app/build/outputs/apk/release/app-release.apk`: reducido con R8 y rápido. Firmado con tu clave de debug salvo que exista un `keystore.properties` (mira [Publicar versiones](../../../RELEASING.md)). |

Una compilación release sin el SDK de Discord se detiene y lo avisa, salvo que pases `-Ptandem.noDiscord` ([Estado de Discord](#discord-status)). Las compilaciones debug nunca lo necesitan, pero van más lentas: para probar cómo se siente Tandem, usa una compilación release.

Una compilación debug tampoco toca tus archivos: pulses lo que pulses, no borra, mueve ni sobrescribe nada del almacenamiento fuera de sus propias carpetas, salvo en una carpeta llamada `TandemTest` en la raíz del almacenamiento. Pon ahí juegos para probar a borrarlos.

Tus compilaciones se firman con tu propia clave; las versiones oficiales, con la del proyecto. Las dos usan el mismo id de app, así que Android no instala una encima de la otra: para cambiar entre ellas, primero hay que desinstalar.

> [!WARNING]
> Desinstalar borra los datos de Tandem, así que respalda primero (**Ajustes › Tandem › Tus datos › Respaldar**).

## Instalar en un dispositivo

Con la depuración por USB (o la depuración inalámbrica) activada:

```sh
adb install -r app/build/outputs/apk/debug/app-debug.apk
```

`./gradlew installDebug` compila e instala en un solo paso; en Android Studio, **Run** hace las dos cosas. Para ver lo que registra Tandem:

```sh
adb logcat -s Tandem
```

En el dispositivo, **Ajustes › Tandem › Reporte de error** guarda esas mismas líneas, censuradas, sin adb.

## Pruebas

```sh
./gradlew testDebugUnitTest
```

ejecuta las pruebas unitarias en tu computadora, sin dispositivo. La CI ejecuta la misma compilación en cada pull request.

## El ayudante del passthrough del mando

El passthrough del mando ([Controles](controls.md#play-with-a-controller-passthrough)) necesita un pequeño ayudante nativo, que la compilación crea por ti cuando hay un NDK instalado. Sin NDK, la compilación avisa (“No NDK found”) y lo deja fuera, y la función queda oculta.

<details>
<summary>Cómo se compila y empaqueta el ayudante</summary>

El ayudante es un pequeño programa en C, `app/src/padlink/padlink.c`. La compilación lo compila para ARM de 64 bits con el NDK más nuevo del SDK (las tareas `buildPadLink` y `buildAccess`) y lo empaqueta como `lib/arm64-v8a/libpadlink.so`; las bibliotecas nativas se desempaquetan al instalar (`useLegacyPackaging`), así Tandem puede ejecutarlo a través de Shizuku o `su`. Para probarlo a mano en un dispositivo: `adb shell <Tandem's lib folder>/libpadlink.so` muestra cómo se usa. El segundo programa, `app/src/access/letgo.c`, arranca el ayudante del acceso al dispositivo ([cómo funciona](../../../DEVICE-ACCESS.md), en inglés).

</details>

## Estado de Discord

El estado de Discord opcional ([Privacidad](privacy.md#discord-status)) usa el Social SDK de Discord, que es propietario. Los APK de las versiones publicadas de Tandem lo incluyen (desactivado hasta que conectes tu cuenta en **Cuentas**), pero el repositorio no lo trae, así que una compilación desde el código fuente lo deja fuera: no se compila nada de código de Discord y el ajuste no aparece. Una compilación release (`assembleRelease`) sin él se detiene y dice qué falta; pasa `-Ptandem.noDiscord` para compilar una sin Discord. Las compilaciones debug nunca lo necesitan. Para compilar con él:

1. Crea una aplicación de Discord en el [Discord Developer Portal](https://discord.com/developers/applications) y activa el Social SDK para ella. En **OAuth2**, activa **Public Client** y agrega la redirección `discord-<application ID>:/authorize/callback`, con el ID de tu aplicación.
2. Descarga el Social SDK desde el portal y copia su `lib/release/discord_partner_sdk.aar` en `third_party/discord/` (sirve cualquier carpeta dentro). Git ignora esa carpeta; nunca hagas commit del SDK.
3. Pon el ID de la aplicación en `local.properties` (o pasa `-Pdiscord.appId=...`):

   ```properties
   discord.appId=123456789012345678
   ```

4. Instala el Android NDK y CMake 3.22.1 (**SDK Manager › SDK Tools**, o `sdkmanager "ndk;29.0.14206865" "cmake;3.22.1"`) y compila como siempre. Sin NDK, la compilación deja fuera a Discord y lo avisa.

<details>
<summary>Qué agrega la compilación con el SDK de Discord</summary>

Con el `.aar` y el ID presentes, la compilación compila un pequeño puente JNI (`app/src/discord`) y agrega la actividad de inicio de sesión del SDK para la redirección. Se quitan los permisos de chat de voz del SDK, y la compilación incluye solo la biblioteca ARM de 64 bits (unos 9 MB más).

</details>

## Con Nix

Si usas Nix, el `shell.nix` del repositorio trae JDK 17, el Android SDK (plataforma 34, build-tools 34.0.0, el NDK), `adb` y `cwebp`, así que no tienes que instalar nada más:

```sh
nix-shell --run './gradlew assembleDebug'
```

También agrega CMake en cuanto existe `third_party/discord`, y le indica a Gradle el `aapt2` propio del SDK (el que descarga Gradle no funciona en NixOS).

## Imágenes para la Guía

La Guía dentro de la app es esta misma guía, empaquetada en el APK al compilar junto con las capturas que muestran sus páginas. Con `cwebp` en el `PATH` (del paquete `webp` o `libwebp`), la compilación deja esas imágenes en más o menos la mitad del tamaño; sin él entran tal cual, y la compilación lo avisa.

## Capturas sin dispositivo

Las pruebas de `app/src/shots` dibujan algunas pantallas con Robolectric en tu computadora, en inglés y árabe, con los tamaños de pantalla de la Thor, sobre datos de demostración inventados: prácticas para revisar un diseño o una traducción sin consola. Las capturas reales de la guía salen de un dispositivo ([`site/assets/screenshots`](../../../../site/assets/screenshots/README.md) explica cómo).

```sh
./gradlew testDebugUnitTest -Ptandem.shots=/some/folder --tests '*SettingsHomeShot*'
```

escribe PNG en esa carpeta (`app/build/shots` con un `-Ptandem.shots` sin valor). Sin la propiedad, no se descarga ni se ejecuta nada extra. Cada prueba lleva el nombre de lo que dibuja (`HandbookShot`, `MonitorHubShot`, `RadiosShot`, `SystemShot`, etc.); el comentario al principio de cada una dice qué contiene.

## Integración continua

GitHub Actions compila cada push y cada pull request ([`ci.yml`](../../../../.github/workflows/ci.yml)), y el APK debug se adjunta a la ejecución como artefacto, así que puedes probar un pull request sin compilarlo tú. Las versiones se compilan desde tags con [`release.yml`](../../../../.github/workflows/release.yml), cuando el mantenedor aprueba la ejecución; las ejecuciones de pull requests nunca ven sus secretos. Mira [Publicar versiones](../../../RELEASING.md).

## Compilar este sitio web

El sitio web vive en `site/`, y las páginas de documentación se generan a partir del Markdown de `docs/` con un pequeño script sin dependencias (Node.js 18 o más nuevo):

```sh
node scripts/build-docs.mjs
```

Eso escribe `site/docs/`, y falla si hay un enlace roto entre páginas o a un encabezado. El comentario de cabecera del script enumera los extras que puede usar la guía y que igual se leen bien en GitHub: etiquetas de botones `<kbd>A</kbd>`, avisos `> [!TIP]` y desplegables `<details>`. Para previsualizarlo, sirve `site/` con cualquier servidor de archivos estáticos, por ejemplo `npx serve site` o `python3 -m http.server -d site`.
