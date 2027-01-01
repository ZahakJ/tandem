# Sistemas e emuladores

Quais sistemas o Tandem conhece, quais emuladores ele inicia e como adicionar os seus editando o `platforms.json`: sem recompilar nem atualizar o app, é só mudar um arquivo e verificar de novo.

## O que já vem pronto

O Tandem conhece 104 sistemas de fábrica e oferece cada emulador instalado que sirva. Os mais comuns:

| Sistema | Nomes de pasta | Principais tipos de arquivo | Emuladores |
| --- | --- | --- | --- |
| Nintendo 3DS | `n3ds`, `3ds` | `.3ds` `.cia` `.cci` `.cxi` `.3dsx` `.zcci` | Azahar, RetroArch (Citra) |
| Nintendo DS | `nds` | `.nds` `.dsi` `.zip` `.7z` | WatermelonDS, melonDS, DraStic, RetroArch |
| Nintendo Switch | `switch` | `.nsp` `.xci` `.nca` `.nro`, e pacotes Peanuts `.nup` sem dump ao lado | Eden Duo, Eden, Peanuts Native (jogos que ele construiu), Asterwake (veja [Jogos de Switch](switch.md)) |
| Nintendo Switch 2 | `switch2` | Pacotes `.nup` do Banana Native e dumps descompactados | Banana Native, Asterwake (veja [Jogos de Switch](switch.md)) |
| Nintendo Wii U | `wiiu` | `.wux` `.wud` `.wua` `.rpx` `.wuhb` | Cemu |
| Wii, GameCube | `wii`, `gc` | `.iso` `.rvz` `.wbfs` `.gcz` | Dolphin, RetroArch |
| Nintendo 64 | `n64` | `.n64` `.z64` `.v64` `.zip` | RetroArch (Mupen64Plus-Next, ParaLLEl), Mupen64Plus FZ |
| NES, SNES | `nes`, `snes` | `.nes` `.sfc` `.smc` `.zip` | RetroArch (FCEUmm, Nestopia, Mesen, Snes9x, bsnes) |
| Game Boy, Color, Advance | `gb`, `gbc`, `gba` | `.gb` `.gbc` `.gba` `.zip` `.7z` | RetroArch (Gambatte, SameBoy, mGBA, gpSP) |
| PlayStation | `psx`, `ps1` | `.cue` `.chd` `.pbp` `.m3u` `.iso` | DuckStation, RetroArch, ARMSX1 |
| PlayStation 2 | `ps2` | `.iso` `.chd` `.cso` | ARMSX2, NetherSX2 |
| PSP | `psp` | `.iso` `.cso` `.chd` `.pbp` | PPSSPP |
| PS Vita | `psvita`, `vita` | `.dpt` `.psvita` | Vita3K, e ports nativos de jogos de Vita para os jogos que eles rodam |
| PlayStation 4 | `ps4` | arquivos de atalho `.ps4` de uma linha, veja [Jogos de PS4](#ps4-games) | Bachata S4 |
| Genesis, Master System, Game Gear | `genesis`, `megadrive`, `mastersystem`, `gamegear` | `.md` `.gen` `.sms` `.gg` `.zip` | RetroArch (Genesis Plus GX, PicoDrive) |
| Saturn, Dreamcast | `saturn`, `dreamcast` | `.chd` `.cue` `.gdi` `.cdi` | Yaba Sanshiro, Flycast, Redream, RetroArch |
| Arcade, Neo Geo | `arcade`, `mame`, `fbneo`, `neogeo` | `.zip` `.7z` `.chd` | RetroArch (FinalBurn Neo, MAME), MAME4droid |
| Windows | `windows`, `pc`, `steam` | `.steam` `.epic` `.pcgame` `.desktop` e outros atalhos; `.moonlight` para [jogos transmitidos](streaming.md); jogos instalados no DroidDeck ou GameNative entram sozinhos ([como](library.md#games-installed-in-droiddeck-and-gamenative)) | GameNative, DroidDeck, Winlator, Moonlight (só jogos transmitidos) |
| DOS, ScummVM | `dos`, `scummvm` | `.zip` `.dosz` `.exe` `.scummvm` | DOSBox Pure, ScummVM |

Os arquivos de Arcade e Neo Geo têm nomes curtos de set (`mslug.zip`). Deixe assim: o emulador precisa deles, e o Tandem mostra, ordena e procura o jogo pelo título de verdade (Metal Slug), mesmo offline, e acha a arte por ele. Ele também conhece os nomes antigos de sets mais velhos, como os do MAME 2003. Os títulos de NAOMI e Atomiswave, e os de alguns jogos mais raros, vêm com o banco de dados do LaunchBox (**Configurações › Biblioteca e arte › Configurar fontes**). Dois sets do mesmo jogo mostram a versão, e o título que você deu a um jogo sempre fica. Programas da máquina, como `neogeo.zip`, não aparecem como jogos; deixe-os na pasta.

Um sistema só aparece quando a pasta dele tem pelo menos um jogo. O [`platforms.json`](../../../../app/src/main/assets/platforms.json) embutido lista todos os sistemas, nomes de pasta e tipos de arquivo. Jogos de PC são arquivos de atalho; [Jogos de Windows e Steam](library.md#windows-and-steam-games) explica.

### Jogos de PS4

Os jogos de PS4 ficam instalados no app que os roda; o Tandem recebe um pequeno arquivo de texto por jogo em `ROMs/ps4`, com o ID de título:

```
[ps4_title_id] CUSA04943
```

Um arquivo `.ps4` abre o jogo no Bachata S4. Dê ao arquivo o nome do jogo (`The Last Guardian.ps4`) e a arte e os detalhes (descrição, gêneros, ano) serão achados como os de qualquer jogo. O ScreenScraper também reconhece o ID de título, então um arquivo chamado só `CUSA04943.ps4` ainda pode ser achado lá. Se você baixou o banco do LaunchBox antes de adicionar jogos de PS4, o Tandem o baixa de novo com o PS4 na próxima conexão Wi-Fi e preenche as descrições.

## A tela Sistemas e emuladores

É onde você escolhe o emulador de cada sistema, liga ou desliga sistemas e adiciona pastas, sem mexer em arquivo.

**Configurações › Biblioteca e arte › Sistemas e emuladores** mostra todos os sistemas em uma grade de blocos, cada um com a imagem (do seu pacote de ícones, como no início, ou o desenho do aparelho feito pelo Tandem), o nome e quantos jogos tem, com o ícone do emulador ao lado. O canto diz **Sem emulador**, **Off** ou **Inferior** quando for o caso.

- **Abas.** Três abas no alto os separam: **Na sua biblioteca** (sistemas com jogos), **Desativados** e **Mais sistemas** (nenhum jogo achado ainda; adicione uma pasta para começar). <kbd>L1</kbd> / <kbd>R1</kbd> passam entre elas.
- **Ordem.** Os com mais jogos vêm primeiro; empatados vão por fabricante, para os de um mesmo ficarem juntos.
- **Busca.** <kbd>X</kbd> (ou o campo de busca) procura por nome, nome curto ou fabricante: "sega", "gba", "Sony".

![Sistemas e emuladores: o campo de busca e as abas Na sua biblioteca, Desativados e Mais sistemas, acima dos blocos de sistemas (Super Nintendo, Nintendo Switch, Game Boy Advance e PlayStation 2), cada um com imagem, nome e número de jogos, e depois o ícone do emulador ou a marca Sem emulador.](../../../../site/assets/screenshots/guide/systems-emulators.webp "Sistemas e emuladores")

<kbd>A</kbd> em um sistema abre a página dele, com a imagem sobre a arte principal:

| Parte | O que faz |
| --- | --- |
| Mostrar na biblioteca | Uma chave: ligada (padrão) ou desligada. Um sistema desligado some da biblioteca, com os jogos, e espera em **Desativados** até você religar |
| Emuladores | Todo emulador capaz de rodar o sistema, em cartões com o ícone, instalados primeiro: **Padrão** (marcado) no que está em uso, **Instalado** em outro (<kbd>A</kbd> o torna padrão), **Obter** no que não está instalado (o Tandem baixa dos criadores). Um que só existe em uma loja aparece depois que você o instala |
| Iniciar jogos na | **Tela superior** (padrão) ou **Tela inferior**, dois cartões com um desenho das telas, para os jogos deste sistema. O **Iniciar na** do próprio jogo (<kbd>Y</kbd> › **Editar** › **Jogar**) vence |
| Tela inferior ao jogar | O que a tela inferior mostra enquanto os jogos do sistema rodam, um cartão por opção: Arte do jogo, Companheiro do Tandem, Tela apagada, Deixar com o emulador (e o Deck em jogos de PC). Segue **Configurações › Duas telas › Ao jogar** até você escolher; 3DS e DS usam por padrão Deixar com o emulador |
| Pastas | As pastas do sistema que existem, em cartões: **Embutida** nos nomes usuais, **Adicionada** numa que você adicionou (<kbd>A</kbd> a tira, com Desfazer). Os nomes usuais que ainda não existem dividem um cartão **Também procura em** |
| Adicionar uma pasta… | Escolhe mais uma pasta só com jogos deste sistema, em qualquer lugar do aparelho ou do cartão SD |

<kbd>B</kbd> volta ao bloco que você abriu (na nova aba, se acabou de desligar o sistema). Com uma tela só, Iniciar jogos na e Tela inferior ao jogar ficam de fora.

Um jogo ainda pode usar um emulador diferente do sistema: <kbd>Y</kbd> nele › **Editar** › **Jogar** › **Emulador**.

![A página do Nintendo DS: a imagem do sistema, o fabricante e o número de jogos com a chave Mostrar na biblioteca, depois os emuladores de quatro em quatro: o WatermelonDS primeiro, marcado como padrão, dois núcleos do RetroArch marcados como Instalado, e o melonDS com Obter.](../../../../site/assets/screenshots/guide/system-page.webp "A página de um sistema")

## Baixar emuladores

**Configurações › Biblioteca e arte › Baixar emuladores** sugere um emulador para cada sistema que não tem nenhum, e a primeira configuração pergunta o mesmo. Um jogo que nada consegue rodar leva direto ao sistema dele aqui.

![Baixar emuladores: uma linha por sistema com o emulador sugerido e o tamanho, o RetroArch para cinco sistemas de uma vez, e embaixo o botão para baixar 9 emuladores, 503 MB no total.](../../../../site/assets/screenshots/guide/get-emulators.webp "Baixar emuladores")

1. **Escolha.** Cada linha é um sistema e o emulador que ele teria. ◀ / ▶ trocam, e <kbd>A</kbd> mostra todos com o tamanho. Uma frase abaixo da lista diz o que cada um faz bem. **Nenhum** deixa o sistema como está, e já vem escolhido quando o emulador pode ser pesado demais para o seu portátil.
2. **Veja a lista.** **Baixar** pergunta a cada criador qual é a versão pronta mais nova e mostra o tamanho e a origem. Nada é baixado ainda. <kbd>A</kbd> em uma linha a deixa de fora.
3. **Baixe.** Eles vêm um depois do outro, com **Pausar** e **Continuar**, e você pode continuar enquanto isso. Se um falha, os outros seguem.
4. **Instale.** O Android pergunta sobre cada um. Na primeira vez, também pergunta se o Tandem pode instalar apps.

Depois, o sistema roda no novo emulador, a não ser que você já tivesse escolhido um.

- **De onde vêm.** Direto dos criadores: os lançamentos no GitHub ou o próprio site. O Tandem baixa tudo e nunca manda você para uma loja.
- **O que é verificado.** Cada arquivo precisa estar inteiro e assinado pelos criadores. Se não estiver, é apagado, e o Tandem diz por quê.
- **Dados móveis.** Os downloads esperam o Wi-Fi, a não ser que você escolha **Usar dados móveis**. No modo privado, nada é baixado.
- **O que você tem fica.** Quando um jogo não abre, **Atualizar** traz a versão mais nova do emulador, se o seu for assinado pelos criadores. Um que veio de uma loja tem outra assinatura: o Tandem não mexe nele, e ele se atualiza por onde foi instalado. O Tandem não guarda nenhum arquivo depois de instalar.
- **O RetroArch** precisa de um núcleo para cada sistema. O Tandem diz de quais os seus precisam, com um botão que abre o RetroArch. Lá, escolha **Carregar núcleo**, depois **Baixar um núcleo** e então cada um desses nomes.

Os emuladores podem pedir arquivos do seu próprio console. O Tandem não fornece nenhum.

## Emuladores do ES-DE

Se você tem as suas próprias listas no ES-DE, ou usa listas que outra pessoa mantém em dia, o Tandem as usa onde estão. Não há nada para importar: troque os arquivos, e a próxima busca, ou a sua volta ao Tandem, já os encontra.

- **Onde:** `custom_systems/es_systems.xml` e `custom_systems/es_find_rules.xml` na pasta `ES-DE`, no armazenamento interno ou em um cartão SD. O Tandem só lê esses arquivos.
- **Os emuladores** das listas aparecem ao lado dos do Tandem, com a marca **Do ES-DE**, enquanto estiverem instalados. Eles vêm por último, então você joga no mesmo emulador até escolher outro. Quando os dois têm o mesmo, fica o do Tandem.
- **Os sistemas novos** das listas aparecem em **Mais sistemas**, com a pasta e os tipos de arquivo deles.
- **De fora:** um comando que o Tandem não entende não gera emulador. A página do sistema diz qual foi e por quê.
- **Se o emulador que você escolheu sumir** das listas, o padrão entra no lugar e o Tandem avisa. Ele volta a ser o seu quando reaparecer.
- **Configurações › Biblioteca e arte › ES-DE e Cocoon › Emuladores do ES-DE** desliga isso, e **Ler o ES-DE de novo** procura na hora.

Na primeira vez que um emulador das listas abre um jogo, o Tandem pergunta uma única vez se você quer.

## Usar o seu próprio platforms.json

Para o que a tela Sistemas e emuladores não faz (um sistema novo, um emulador que o Tandem não conhece, outros tipos de arquivo), você pode dar ao Tandem a sua lista. Sem recompilar nem atualizar. A lista embutida é [`app/src/main/assets/platforms.json`](../../../../app/src/main/assets/platforms.json). Para mudá-la:

1. Copie esse arquivo para `ROMs/tandem/platforms.json` no aparelho.
2. Edite: adicione um sistema, um emulador, mude um nome de pasta.
3. No Tandem, **Configurações › Biblioteca e arte** e verifique os jogos de novo.

> [!IMPORTANT]
> Quando `ROMs/tandem/platforms.json` existe, o Tandem o usa no lugar da lista embutida, por inteiro. Comece de uma cópia do arquivo embutido, para manter os sistemas que você não queria mudar.

> [!TIP]
> Se o Tandem não mostrar nenhum sistema depois de uma edição, o arquivo provavelmente tem um erro de sintaxe JSON, como uma vírgula faltando. Cole-o em um validador de JSON para achar a linha.

## O formato

O arquivo é um objeto com uma lista `platforms`. Cada entrada é um sistema, com os emuladores que o rodam:

<details>
<summary>Um exemplo completo (GBA com RetroArch)</summary>

```json
{
  "platforms": [
    {
      "id": "gba",
      "name": "Game Boy Advance",
      "short": "GBA",
      "folders": ["gba"],
      "extensions": ["gba", "zip", "7z"],
      "skipDirs": [],
      "art": ["gba"],
      "players": [
        {
          "name": "RetroArch",
          "component": "com.retroarch.aarch64/com.retroarch.browser.retroactivity.RetroActivityFuture",
          "action": "android.intent.action.MAIN",
          "game": "extra-path:ROM",
          "extras": {
            "LIBRETRO": "/data/data/com.retroarch.aarch64/cores/mgba_libretro_android.so",
            "CONFIGFILE": "/storage/emulated/0/Android/data/com.retroarch.aarch64/files/retroarch.cfg"
          }
        }
      ]
    }
  ]
}
```

</details>

### Campos do sistema

| Campo | Obrigatório | Significado |
| --- | --- | --- |
| `id` | Sim | Um nome curto, único e minúsculo. Faz parte da identidade de cada jogo (`gba/Some Game.gba`), então mudá-lo depois faz o Tandem esquecer favoritos e tempo de jogo do sistema. |
| `name` | Sim | O nome completo, mostrado nos cartões e na tela inferior. |
| `short` | Não | Poucas letras para blocos e etiquetas, como `GBA`. O padrão é o `name`. |
| `folders` | Não | Nomes de pasta que indicam este sistema em qualquer pasta de jogos (comparação flexível, veja [Como os jogos são encontrados](library.md#how-games-are-found)). O padrão é o `id`. Um caminho completo é mais uma pasta própria. |
| `extensions` | Sim | Extensões que contam como jogos, sem o ponto. Maiúsculas não importam. |
| `skipDirs` | Não | Nomes de subpastas a ignorar, para dados de emulador guardados junto dos jogos. |
| `art` | Não | Pastas em `ROMs/downloaded_media/` de onde tirar a arte. O padrão é o `id`. A busca salva na primeira. |
| `aliases` | Não | Outros nomes do sistema, usados para casar arquivos do Cocoon e do Daijisho e a arte de pacotes de tema (`3ds` para `n3ds`). |
| `players` | Sim | Os emuladores que rodam o sistema. O primeiro é o padrão. |

### Campos do emulador

Cada entrada de `players` descreve como iniciar um emulador.

| Campo | Obrigatório | Significado |
| --- | --- | --- |
| `name` | Não | Mostrado no menu do jogo. O padrão é o nome do pacote. |
| `component` | Sim | A atividade do emulador, como `package/full.activity.Name`. |
| `action` | Não | A ação do intent. O padrão é `android.intent.action.VIEW`. |
| `game` | Não | Como o jogo é entregue; veja abaixo. O padrão é `data`. |
| `extras` | Não | Valores extras enviados no intent. Mantêm o tipo JSON: texto, lista (enviada como vetor de textos), `true`/`false` ou número. Um número com modelo é escrito `{"int": "{file.id}"}` (também `long`, `float`, `bool`, `uri`, `string`). Acrescente `"optional": true` a esse objeto para omitir o extra em um arquivo sem a linha `[name]` que o `{tags.<name>}` lê (o `game_source` do DroidDeck). |
| `extensions` | Não | As extensões que este emulador abre. Os outros arquivos vão para os demais, e o menu do jogo só o oferece para essas. O DroidDeck lista `steam`, `steamappid` e as das lojas dele (`epic`, `gog`, `amazon`, `xbox`…). |
| `own` | Não | `true`: os arquivos de `extensions` são só deste emulador. Nenhum outro é usado ou oferecido para eles, qualquer que seja o padrão. O Moonlight é dono de `moonlight`. |
| `firstDisc` | Não | `true`: este emulador não abre a lista `.m3u` de um jogo de vários discos (entregue como documento compartilhado), então o Tandem entrega o disco 1, e você troca pelo menu do emulador. Dolphin, ARMSX2 e NetherSX2 usam isso. Veja [Jogos com vários discos](library.md#multi-disc-games). |
| `data`, `type` | Não | Modelos para os dados e o tipo MIME do intent, para emuladores que querem outra coisa que não o arquivo (`gamenative://run?appid={file.id}`, por exemplo). |
| `categories` | Não | Categorias de intent a adicionar. |
| `byExtension` | Não | Mudanças para um tipo de arquivo: um objeto por extensão (ou `dir` para jogos que são pastas) com `action`, `game`, `data` ou `extras` próprios. O GameNative usa para enviar `game_source` por extensão. |
| `store` | Não | A página do emulador na web. Para um emulador que você adiciona, ou um endereço que você muda, **Obter** abre a página quando o Tandem não consegue baixar o emulador. |
| `note` | Não | Uma observação para quem edita o arquivo; o Tandem ignora. |

> [!TIP]
> `{"core": "mgba"}` é a forma curta do RetroArch (`com.retroarch.aarch64`) com esse núcleo; acrescente `"package"` para outra versão do RetroArch. Um objeto `"launch"` no lugar de `players` também é aceito.

O campo `game` aceita uma destas formas:

| Valor | O que o emulador recebe |
| --- | --- |
| `data` | Um link de conteúdo do jogo como dado do intent. A maioria dos emuladores independentes. |
| `extra-uri:<key>` | O mesmo link, no extra chamado `<key>`. |
| `extra-path:<key>` | O caminho do arquivo, no extra chamado `<key>`. O RetroArch funciona assim. |
| `data-file` | Um link `file://` como dado do intent. |
| `none` | Nada: o jogo vai em `extras` ou `data` por modelos (Vita3K, GameNative, DroidDeck). |

<details>
<summary>Modelos que você pode usar em extras, data e type</summary>

`{file.path}`, `{file.uri}` (um link compartilhado), `{file.fileuri}`, `{file.name}`, `{file.stem}`, `{file.ext}`, `{file.dir}`, `{file.mime}`, `{file.id}` (o id dentro de um pequeno arquivo de atalho, como um `.dpt` do Vita ou um `.steam` de PC), `{file.text}` (a primeira linha), `{tags.<name>}` (uma linha `[name] value` nele; sem ela, o id do arquivo: `{tags.gamenative}` do GameNative e `{tags.droiddeck}` do DroidDeck leem os arquivos do Tandem para os jogos deles, e o id de qualquer atalho), `{storage}`, `{roms}` e `{package}`.

</details>

<details>
<summary>Por que links de conteúdo precisam de uma pasta de jogos escolhida</summary>

Um link de conteúdo aponta para dentro da pasta de jogos que você escolheu (na primeira abertura ou em **Configurações › Biblioteca e arte › Pastas de jogos**), e o Tandem dá ao emulador acesso só àquele arquivo. Por isso escolher a pasta na configuração importa para emuladores que usam `data` ou `extra-uri`.

</details>

## Descobrir o component e a action de um emulador

A maioria dos projetos de emulador documenta como um frontend deve iniciá-los; procure por "frontend", "intent" ou "ES-DE" na documentação. A configuração do próprio ES-DE (`es_find_rules.xml` e `es_systems.xml` do Android) lista a atividade e a ação de muitos emuladores, e se traduz direto:

| No ES-DE | No `platforms.json` |
| --- | --- |
| A entrada `package/activity` do emulador em `es_find_rules.xml` | `component` |
| `%ACTION%=…` | `action` |
| `%DATA%=%ROMSAF%` | `"game": "data"` |
| `%EXTRA_key%=%ROM%` (um caminho de arquivo) | `"game": "extra-path:key"` |
| `%EXTRA_key%=%ROMSAF%` (um link de conteúdo) | `"game": "extra-uri:key"` |
| Qualquer outro `%EXTRA_key%=value` | uma entrada em `extras` |

<details>
<summary>Listar as atividades de um app por um computador com adb</summary>

```sh
adb shell cmd package resolve-activity --brief -a android.intent.action.VIEW <package>
adb shell dumpsys package <package> | grep -i activity
```

</details>

## Vários emuladores para um sistema

Adicione mais entradas em `players`. A primeira é o padrão, e qualquer jogo pode usar outra pelo menu dele (<kbd>Y</kbd> › **Editar** › **Jogar** › **Emulador**). Por exemplo, para oferecer um mGBA independente ao lado do RetroArch no GBA, adicione-o como segundo emulador.

## Compartilhar o que funciona

Se você fizer um emulador funcionar, compartilhe: abra um [pedido de novo emulador](https://github.com/ZahakJ/tandem/issues/new?template=new_emulator.yml) com a sua entrada, ou um pull request que a adicione ao arquivo embutido.
