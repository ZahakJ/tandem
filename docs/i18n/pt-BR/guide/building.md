# Compilar do código-fonte

Compile o APK do Tandem no Linux, macOS ou Windows, com o Android Studio ou o Gradle wrapper, e instale em um dispositivo.

## O que você precisa

- **JDK 17 ou 21.** O Android Studio traz um que funciona; na linha de comando, qualquer JDK 17 ou 21 (Temurin, por exemplo).
- **Android SDK** com a plataforma 34 (`platforms;android-34`) e build-tools 34.0.0 (`build-tools;34.0.0`).
- **Android NDK** (opcional, qualquer um recente; o CI usa o 29.0.14206865) para o auxiliar de repasse do controle. Sem ele, o Tandem é compilado sem esse recurso.
- Git.

O Gradle vem com o repositório (`./gradlew`, ou `gradlew.bat` no Windows); a primeira compilação baixa o Gradle 8.9 e tudo o mais que precisar.

```sh
git clone https://github.com/ZahakJ/tandem
cd tandem
```

## Com o Android Studio

Android Studio Koala (2024.1) ou mais novo.

1. **File › Open** e escolha a pasta `tandem`. O Android Studio acha o SDK sozinho e o grava em `local.properties`.
2. Se ele pedir, deixe instalar as partes do SDK que faltam. Senão, abra **Tools › SDK Manager** e marque Android 14 (API 34) em **SDK Platforms**, e Android SDK Build-Tools 34.0.0 e NDK (Side by side) em **SDK Tools**.
3. Escolha a configuração **app** e aperte **Run** com um dispositivo conectado, ou gere um APK pelo menu **Build**.

## Na linha de comando

Instale um JDK 17 e as ferramentas de linha de comando do Android SDK, e diga ao Gradle onde o SDK está, com uma variável de ambiente:

```sh
export ANDROID_HOME="$HOME/Android/Sdk"          # Linux
export ANDROID_HOME="$HOME/Library/Android/sdk"  # macOS
```

```bat
set ANDROID_HOME=%LOCALAPPDATA%\Android\Sdk
```

ou com um arquivo `local.properties` na raiz do repositório (o git o ignora; no Windows escreva o caminho com `/` ou `\\`):

```properties
sdk.dir=/home/you/Android/Sdk
```

Instale os pacotes do SDK (pule o NDK se não precisar do repasse do controle):

```sh
sdkmanager "platforms;android-34" "build-tools;34.0.0" "ndk;29.0.14206865"
```

e compile:

```sh
./gradlew assembleDebug
```

No Windows, use `gradlew.bat assembleDebug` (ou `.\gradlew assembleDebug` no PowerShell); o resto é igual.

## Onde fica o APK

| Comando | Saída |
| --- | --- |
| `./gradlew assembleDebug` | `app/build/outputs/apk/debug/app-debug.apk` |
| `./gradlew assembleRelease -Ptandem.noDiscord` | `app/build/outputs/apk/release/app-release.apk`: reduzido com R8 e rápido. Assinado com a sua chave de depuração, a menos que exista um `keystore.properties` (veja [Releasing](../../../RELEASING.md)). |

Uma compilação de lançamento sem o SDK do Discord para e avisa, a menos que você passe `-Ptandem.noDiscord` ([Status do Discord](#discord-status)). Compilações de depuração nunca precisam dele, mas rodam mais devagar: para sentir como o Tandem se comporta, use uma de lançamento.

Uma compilação de depuração também não mexe nos seus arquivos: aperte o que apertar, ela não apaga, move nem substitui nada no armazenamento fora das próprias pastas, exceto em uma pasta chamada `TandemTest` na raiz do armazenamento. Coloque jogos ali para testar a exclusão.

As suas compilações são assinadas com a sua chave; os lançamentos oficiais, com a do projeto. Os dois usam o mesmo id de app, então o Android não instala um sobre o outro: trocar entre eles exige desinstalar antes.

> [!WARNING]
> Desinstalar apaga os dados do Tandem, então faça backup antes (**Configurações › Tandem › Seus dados › Fazer backup**).

## Instalar em um dispositivo

Com a depuração USB (ou sem fio) ativada:

```sh
adb install -r app/build/outputs/apk/debug/app-debug.apk
```

`./gradlew installDebug` compila e instala em um passo; no Android Studio, **Run** faz os dois. Para ver o que o Tandem registra:

```sh
adb logcat -s Tandem
```

No dispositivo, **Configurações › Tandem › Relatório de bug** salva as mesmas linhas, sem dados sensíveis, sem adb.

## Testes

```sh
./gradlew testDebugUnitTest
```

roda os testes unitários no seu computador, sem dispositivo. O CI faz a mesma compilação em todo pull request.

## O auxiliar de repasse do controle

O repasse do controle ([Controles](controls.md#play-with-a-controller-passthrough)) precisa de um pequeno auxiliar nativo, que a compilação gera quando há um NDK instalado. Sem NDK, a compilação avisa ("No NDK found"), deixa-o de fora, e o recurso fica oculto.

<details>
<summary>Como o auxiliar é compilado e empacotado</summary>

O auxiliar é um pequeno programa em C, `app/src/padlink/padlink.c`. A compilação o gera para ARM de 64 bits com o NDK mais novo do SDK (tarefas `buildPadLink` e `buildAccess`) e o empacota como `lib/arm64-v8a/libpadlink.so`; as bibliotecas nativas são extraídas na instalação (`useLegacyPackaging`), então o Tandem pode rodá-lo pelo Shizuku ou `su`. Para testar na mão: `adb shell <Tandem's lib folder>/libpadlink.so` mostra o modo de uso. O segundo programa, `app/src/access/letgo.c`, inicia o auxiliar do acesso ao dispositivo ([como funciona](../../../DEVICE-ACCESS.md), em inglês).

</details>

## Discord status

O status opcional no Discord ([Privacidade](privacy.md#discord-status)) usa o Social SDK do Discord, que é proprietário. Os APKs de lançamento do Tandem o incluem (desligado até você conectar a conta em **Contas**), mas o repositório não o carrega, então uma compilação do código-fonte o deixa de fora: nenhum código do Discord é compilado e a configuração não aparece. Uma compilação de lançamento (`assembleRelease`) sem ele para e diz o que falta; passe `-Ptandem.noDiscord` para gerar uma sem o Discord. Compilações de depuração nunca precisam dele. Para compilar com ele:

1. Crie um aplicativo no [Discord Developer Portal](https://discord.com/developers/applications) e ative o Social SDK. Em **OAuth2**, ligue **Public Client** e adicione o redirecionamento `discord-<application ID>:/authorize/callback`, com o ID do seu aplicativo.
2. Baixe o Social SDK pelo portal e copie `lib/release/discord_partner_sdk.aar` para `third_party/discord/` (qualquer pasta dentro dela serve). Essa pasta é ignorada pelo git; nunca faça commit do SDK.
3. Coloque o ID do aplicativo em `local.properties` (ou passe `-Pdiscord.appId=...`):

   ```properties
   discord.appId=123456789012345678
   ```

4. Instale o Android NDK e o CMake 3.22.1 (**SDK Manager › SDK Tools**, ou `sdkmanager "ndk;29.0.14206865" "cmake;3.22.1"`) e compile como de costume. Sem NDK, a compilação deixa o Discord de fora e avisa.

<details>
<summary>O que a compilação acrescenta com o SDK do Discord</summary>

Com o `.aar` e o ID presentes, a compilação gera uma pequena ponte JNI (`app/src/discord`) e adiciona a atividade de login do SDK para o redirecionamento. As permissões de chat de voz do SDK são removidas, e só a biblioteca ARM de 64 bits entra (cerca de 9 MB a mais).

</details>

## Com Nix

Se você usa Nix, o `shell.nix` do repositório traz o JDK 17, o Android SDK (plataforma 34, build-tools 34.0.0, o NDK), `adb` e `cwebp`, então não é preciso instalar mais nada:

```sh
nix-shell --run './gradlew assembleDebug'
```

Ele adiciona o CMake sozinho quando `third_party/discord` existe e aponta o Gradle para o `aapt2` do próprio SDK (o que o Gradle baixa não roda no NixOS).

## Imagens do Guia

O Guia dentro do app é este guia, empacotado no APK durante a compilação com as capturas que as páginas mostram. Com o `cwebp` no `PATH` (pacote `webp` ou `libwebp`), a compilação deixa as imagens com cerca de metade do tamanho; sem ele, entram como estão, e a compilação avisa.

## Capturas sem dispositivo

Os testes em `app/src/shots` desenham algumas telas com o Robolectric no seu computador, em inglês e árabe, nos tamanhos de tela do Thor, com dados de demonstração inventados: úteis para conferir um layout ou uma tradução sem um portátil. As capturas reais do guia vêm de um dispositivo ([`site/assets/screenshots`](../../../../site/assets/screenshots/README.md) explica como).

```sh
./gradlew testDebugUnitTest -Ptandem.shots=/some/folder --tests '*SettingsHomeShot*'
```

grava PNGs nessa pasta (`app/build/shots` com um `-Ptandem.shots` sem valor). Sem a propriedade, nada extra é baixado ou executado. Cada teste tem o nome do que desenha (`HandbookShot`, `MonitorHubShot`, `RadiosShot`, `SystemShot` e assim por diante); o comentário no alto de cada um diz o que há nele.

## Integração contínua

Todo push e pull request é compilado pelo GitHub Actions ([`ci.yml`](../../../../.github/workflows/ci.yml)), e o APK de depuração fica anexado à execução, então você pode testar um pull request sem compilar. Os lançamentos são compilados a partir de tags pelo [`release.yml`](../../../../.github/workflows/release.yml), depois que o mantenedor aprova a execução; as execuções de pull requests nunca veem os segredos dele. Veja [Releasing](../../../RELEASING.md).

## Compilar este site

O site fica em `site/`, e as páginas de documentação são geradas do Markdown de `docs/` por um pequeno script sem dependências (Node.js 18 ou mais novo):

```sh
node scripts/build-docs.mjs
```

Ele grava `site/docs/` e falha em um link quebrado entre páginas ou para um título. O comentário no alto do script lista os extras que o guia pode usar e que continuam legíveis no GitHub: botões `<kbd>A</kbd>`, destaques `> [!TIP]` e trechos `<details>`. Para visualizar, sirva `site/` com qualquer servidor de arquivos estáticos, por exemplo `npx serve site` ou `python3 -m http.server -d site`.
