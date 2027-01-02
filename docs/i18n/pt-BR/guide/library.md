# Sua biblioteca

Como o Tandem acha os seus jogos, de onde vem a arte deles, do que são feitas as coleções e onde ele guarda o que sabe sobre cada jogo.

## A sua pasta de jogos

Os seus jogos podem ficar onde já estão, no dispositivo ou em um cartão SD, em pastas com o nome que você quiser. Aponte o Tandem para uma pasta e os jogos dela entram na sua biblioteca.

1. Abra **Configurações › Biblioteca e arte › Pastas de jogos**.
2. Escolha **Escolha a sua pasta de jogos…**. O seletor de pastas do Android abre.
3. Vá até a pasta onde os jogos estão, no cartão SD ou no dispositivo. Use o menu no canto do seletor para mudar para o cartão SD, se ele não aparecer de cara.
4. Toque em **Usar esta pasta**.
5. Toque em **Permitir** quando o Android perguntar se o Tandem pode usá-la.

Pronto: o Tandem olha a pasta e os jogos dela entram na biblioteca logo em seguida. Um início vazio e a configuração da primeira abertura oferecem o mesmo botão **Escolha a sua pasta de jogos…**.

- **Qualquer organização serve.** Uma pasta por sistema (`3DS`, `gba`, `PS2`…), a pasta de um só sistema ou todo tipo de jogo misturado. [Como os jogos são achados](#how-games-are-found) tem os detalhes.
- **Adicione quantas quiser.** Cada pasta é um cartão com os sistemas achados nela e quantos jogos ela tem. Os jogos entram nos mesmos sistemas, venham da pasta que vierem.
- **Jogos novos aparecem sozinhos.** O Tandem vigia as suas pastas enquanto está na tela, então um jogo copiado por USB aparece alguns segundos depois, sem precisar verificar de novo.
- **<kbd>Y</kbd> tira uma pasta** (ou segure o toque nela), com **Desfazer** por alguns segundos. <kbd>A</kbd> em uma pasta oferece **Procurar jogos de novo** e **Tirar**. Tirar uma pasta só esconde os jogos dela; favoritos, detalhes e tempo de jogo ficam guardados para quando ela voltar.
- **Um cartão SD fora do aparelho só espera.** O cartão da pasta diz **Não está aqui agora**, os jogos ficam escondidos e voltam sozinhos quando o cartão SD voltar. Nada é esquecido.

> [!NOTE]
> A `ROMs` do armazenamento interno é a pasta de dados do próprio Tandem (backups, arte buscada, manuais). Ela também é sempre lida em busca de jogos, mas os seus não precisam estar lá.

## Onde os jogos ficam

Os jogos podem ficar em qualquer lugar do dispositivo ou de um cartão SD: na `ROMs`, em pastas que você escolhe ([acima](#your-own-games-folder)) ou nos dois. **Configurações › Biblioteca e arte › Pastas de jogos** mostra todas as pastas que o Tandem lê.

- **A `ROMs` sempre entra.** É a pasta do próprio Tandem no armazenamento interno, onde ele guarda os dados, e também é sempre lida em busca de jogos. Ela não precisa existir: o Tandem a cria na primeira vez que salva algo lá. A `ROMs` segue a organização de uma pasta por sistema: só as pastas de sistema dela (`ROMs/n3ds`, `ROMs/switch`…) guardam jogos, nunca arquivos soltos ou outras pastas. Jogos misturados em uma pasta só precisam que essa pasta seja adicionada em Pastas de jogos.
- **As pastas que você adiciona podem ter qualquer organização.** Cada uma é lida do [mesmo jeito](#how-games-are-found): pastas com nomes de sistemas, a pasta de um só sistema ou jogos misturados, com subpastas virando pastas e os mesmos `skipDirs`. A pasta em si pode ter qualquer nome.
- **É tudo uma biblioteca só.** Um jogo é identificado pelo sistema e pelo nome do arquivo, então o mesmo arquivo em duas pastas conta uma vez (vale a cópia da `ROMs`), e mover um jogo para o cartão SD mantém favoritos, detalhes e tempo de jogo.
- **A arte** é lida primeiro da `downloaded_media` da própria pasta do jogo e depois do lugar onde a arte buscada é salva. É `ROMs/downloaded_media`, a não ser que você escolha outro.
- **Salvar a arte no cartão SD.** **Configurações › Biblioteca e arte › Salvar arte em** tem três opções: **Pasta ROMs do Tandem**, **Com os jogos** (a arte de cada jogo vai para a `downloaded_media` da pasta de jogos onde ele está, então um jogo no cartão tem a arte no cartão) ou **Escolher uma pasta…**, qualquer uma do dispositivo ou de um cartão. Depois o Tandem oferece mover o que já baixou. Ele primeiro confere se há espaço, copia e compara cada arquivo antes de apagar o antigo, e você pode parar e continuar depois em **Mover a arte baixada**. A arte do Cocoon, do ES-DE e a sua nunca são movidas, e continuam aparecendo de onde estão.
- **Sem o cartão**, a arte dele volta quando ele volta. Uma busca de arte espera pelo cartão, e nada é salvo em outro lugar.

**Vigiar as pastas.** Enquanto o Tandem está na tela, ele vigia todas as pastas de jogos: as que você adicionou, a pasta de cada sistema e toda pasta que tenha um jogo. Um jogo copiado por USB ou MTP, apagado ou renomeado aparece ou some alguns segundos depois que a cópia termina, sem nova verificação; colocar ou tirar um cartão SD faz o mesmo. **Configurações › Biblioteca e arte › Vigiar as pastas de jogos** desliga isso.

<details>
<summary>Acesso dos emuladores, nuvens, backups e segundo plano</summary>

- As pastas que você escolhe são compartilhadas com os emuladores como a pasta `ROMs` é na configuração inicial, então emuladores que só abrem links compartilhados (Eden, Cemu, melonDS) também iniciam jogos delas.
- A pasta precisa estar no dispositivo ou em um cartão SD; unidades na nuvem não podem ser lidas como arquivos.
- A permissão do seletor de pastas e a lista de pastas ficam salvas em `systems.json` e entram nos backups junto com os sistemas e emuladores.
- Tirar uma pasta mantém o que o Tandem sabe sobre os jogos dela em `library.json`, sob as mesmas chaves, então adicioná-la de volta não perde nada.
- A vigia das pastas nunca roda com o Tandem em segundo plano ou com um jogo rodando; ao voltar ao Tandem, ele confere as pastas como antes.

</details>

## Como os jogos são achados

O Tandem passa por cada pasta de jogos e pela `ROMs` uma vez, quando abre e sempre que você escolhe **Configurações › Biblioteca e arte › Verificar jogos de novo**. Uma pasta pode ser organizada de três jeitos, e uma mesma pasta pode misturá-los:

- **Uma pasta por sistema.** Uma pasta com o nome de um sistema guarda os jogos dele: todo arquivo com uma das extensões do sistema. Os nomes são flexíveis: `n3ds`, `3DS`, `Nintendo 3DS`, `3DS ROMs` e `Nintendo - Nintendo 3DS` são todos o 3DS.
- **A pasta de um só sistema.** Escolha a própria `Games/3DS` e tudo dentro dela é do 3DS.
- **Tudo junto.** Um arquivo que só um sistema roda (`.3ds`, `.cia`, `.nsp`, `.xci`, `.gba`, `.sfc`, `.z64`…) é desse sistema onde quer que esteja em uma pasta que você adicionou (não na própria `ROMs`), até três pastas abaixo. Tipos que vários sistemas usam, e os do dia a dia (`.iso`, `.bin`, `.cue`, `.chd`, `.zip`, `.7z`…), só contam dentro de uma pasta com o nome de um sistema.

**Subpastas viram pastas.** `ROMs/n3ds/RPG/Some Game.3ds` aparece dentro de uma pasta **RPG** na tela do 3DS, até três pastas de profundidade. Na grade de ícones, um sistema que abre como pasta ganha dentro dela uma pasta para cada subpasta, com visual de gênero e uma parede de capas na outra tela; jogos copiados depois para uma subpasta entram na pasta dela ali.

**Os títulos são arrumados.** `Mario Kart 7 (USA) (En,Fr,Es).3ds` aparece como **Mario Kart 7**: as marcas de região e versão entre parênteses ou colchetes saem. Um título importado de uma gamelist tem prioridade.

> [!TIP]
> Um jogo é identificado pelo sistema e pelo nome do arquivo, como `n3ds/Some Game.3ds`. Mova-o entre subpastas ou pastas e ele mantém favoritos e tempo de jogo; **renomear o arquivo** faz o jogo começar do zero.

<details>
<summary>Como os nomes de pastas de sistema são reconhecidos e o que é ignorado</summary>

- **Os nomes das pastas** são comparados com os `folders` e apelidos do sistema em [`platforms.json`](platforms.md), com o nome e o nome curto dele e com alguns apelidos, sem ligar para maiúsculas, espaços, pontuação, um "roms" ou "games" no fim e o fabricante na frente.
- **Dados de emulador são ignorados.** Alguns emuladores guardam as próprias pastas ao lado dos jogos, como a `nand` e a `sdmc` do Azahar. Cada sistema pode listar pastas a ignorar (`skipDirs`).
- **Arquivos ocultos são ignorados:** tudo o que começa com um ponto.
- **Complementos nunca são jogos.** Fora da pasta própria de um sistema, uma pasta cujo nome diz que ela tem atualizações, DLC, patches, mods ou trapaças (`Switch Updates`, `DLC`, `Patches (3DS)`) nunca é aberta, nem as pastas de dados de sempre (`tandem`, `downloaded_media`, `manuals`, `notes`, `bios`, `saves`, `states` e afins).

</details>

![O Super Nintendo com uma pasta para cada gênero, cada uma com sua cor e uma capa.](../../../../site/assets/screenshots/system-grid.webp "Um sistema com as pastas primeiro")

### Jogos de vários discos

Um jogo em vários discos é **um bloco só**, e a tela inferior diz **3 discos** na sua linha de informações.

- **Com uma playlist `.m3u`** na pasta, a playlist é o jogo, e os discos que ela lista (ao lado dela ou em uma subpasta) não são jogos à parte.
- **Sem ela**, arquivos da mesma pasta cujos nomes só diferem na marca do disco são um jogo só: `Final Fantasy VII (USA) (Disc 1).chd`, `(Disc 2)`, `(Disc 3)`. `[CD 2]`, `(Disk 2 of 3)` e um ` CD2` no fim também contam, para arquivos do mesmo tipo. O jogo é o disco 1.

Ao iniciar, o Tandem entrega a playlist ao emulador, então o DuckStation, o RetroArch e os outros podem trocar de disco pelos próprios menus. **Dolphin, ARMSX2 e NetherSX2** não abrem uma playlist entregue pelo Android, então recebem o disco 1, e você troca de disco no menu deles (`firstDisc` em [`platforms.json`](platforms.md#using-your-own-platformsjson)). Um jogo agrupado pelos nomes começa no disco 1 em todos.

**Criar playlists (.m3u)**, em **Configurações › Biblioteca e arte › Ordem e discos**, grava uma playlist ao lado dos discos de cada jogo agrupado pelos nomes, para emuladores que só trocam de disco com uma. Antes, mostra o que vai gravar ("Metal Gear Solid: 2 discos → `Metal Gear Solid (USA).m3u`") e não move nem renomeia nada. A mensagem tem **Desfazer**; depois, apague o `.m3u` que ele criou (todos começam com `# Made by Tandem`).

Tempo de jogo, favoritos e detalhes ficam com o jogo: ele mantém a chave da playlist ou a do disco 1. O que os outros discos tinham quando eram blocos separados (tempo de jogo, sessões, um favorito) se junta a ele uma vez, na próxima verificação. A arte buscada para o disco 1 também aparece para a playlist.

## Arte

O Tandem usa a arte que você já tem, organizada como no ES-DE e em frontends parecidos, e pode baixar o resto para você. A pasta do ES-DE é lida onde está, sem copiar nada: veja [Importar](importing.md).

```text
ROMs/downloaded_media/<system>/<kind>/<game file name>.png
```

Uma imagem é de um jogo quando o nome dela é o nome do arquivo do jogo sem a extensão: `Some Game.png` para `Some Game.3ds`. O que vem depois de um sublinhado duplo é ignorado, então `Some Game__2.png` também vale. A imagem que você escolhe no Tandem é salva como `Some Game__tandem.png`: ela sempre aparece primeiro, e outro frontend que salve a própria `Some Game.png` nunca a substitui. **Remover**, na página dela, traz a compartilhada de volta.

| Usada para | Pastas lidas, em ordem de preferência |
| --- | --- |
| Capa (blocos da grade) | `icon`, `covers`, `box2dfront`, `boxart` |
| Arte principal (tela inferior) | `hero`, `fanart`, `screenshot_title`, `titlescreens`, `screenshot_gameplay`, `screenshots` |
| Logo (tela inferior) | `logo`, `marquees`, `wheel` |

**Imagens dos jogos.** Muitos jogos trazem uma imagem no próprio arquivo. Um jogo sem arte, nem sua nem baixada, mostra essa imagem sozinho, sem internet: o ícone de um jogo de DS, 3DS ou PSP, o banner de um de GameCube, o fundo de um de PlayStation 3 ou Wii U. Um ícone pequeno fica inteiro em um bloco, nunca ampliado até borrar. Qualquer outra arte toma o lugar dela assim que houver, e o jogo mantém o nome.

| Sistema | Arquivos lidos |
| --- | --- |
| Nintendo DS | `.nds`, `.dsi`, `.ids`, ou um deles em um `.zip` |
| Nintendo 3DS | `.cia`, `.3dsx`; `.3ds`, `.cci`, `.cxi`, `.app` sem criptografia |
| PSP | `.iso`, `.cso`, `.pbp` |
| PlayStation | `.pbp` |
| PlayStation 3 | pastas de jogo, `.iso` sem criptografia |
| GameCube | `.iso`, `.gcm`, `.ciso`, `.gcz`, `.rvz` |
| Dreamcast | `.gdi`, `.cue`, nos discos que têm imagem |
| Wii U | jogos guardados como pastas |
| Homebrew de Switch | `.nro` |
| Celulares Java, PICO-8 | `.jar`, `.p8`, `.p8.png` |

O Tandem lê cada arquivo uma vez só, nunca com um jogo rodando, e nunca o altera. Jogos criptografados ficam como estão. Em **Editar** › **Arte**, a imagem é mais uma opção, marcada **Do jogo**. Para desligar: **Configurações › Biblioteca e arte › Imagens dos jogos**.

**Baixar a arte.** Sem conta, pelo LaunchBox e pelo libretro: **Configurações › Biblioteca e arte › Buscar arte e detalhes** para a biblioteca, **Buscar arte e detalhes** em um sistema ou **Buscar arte** na tela de edição de um jogo (<kbd>Y</kbd> › **Editar**). [Arte e busca de detalhes](scraping.md) mostra o passo a passo, e [Privacidade e busca](privacy.md#what-is-sent-and-to-whom) diz o que cada fonte recebe. O Tandem nunca altera nem apaga a arte que você mesmo colocou; **Limpar mídia baixada** remove só o que ele baixou.

**Escolher uma imagem.** <kbd>Y</kbd> › **Editar** › **Arte**: <kbd>A</kbd> no bloco de uma imagem a mostra grande, com **Escolher entre os resultados** (o que cada fonte tem do jogo, com <kbd>L1</kbd> / <kbd>R1</kbd> alternando entre capa, arte principal e logo), **Escolher uma imagem** (uma sua) e **Remover**. Veja [Editar um jogo](#editing-a-game).

<details>
<summary>Qual imagem vale, nomes das pastas de sistema, fontes e detalhes preenchidos</summary>

- **Os nomes das pastas de sistema** vêm da lista `art` de cada sistema em `platforms.json`; para o 3DS são `n3ds` e `3ds`. Um sistema sem lista `art` usa o id dele, então jogos de Windows leem `ROMs/downloaded_media/windows/`, estejam em `windows`, `pc` ou `steam`.
- **Qual imagem vale.** Para capa, arte principal e logo, o Tandem mostra a imagem para a qual os detalhes do jogo apontam, se o arquivo estiver lá: uma que você escolheu (**Escolher entre os resultados** ou **Escolher uma imagem**), um caminho vindo de uma [importação](importing.md) ou o que uma busca ou as imagens da loja Steam ([abaixo](#windows-and-steam-games)) salvaram. Senão, ele pega a primeira que achar nas pastas acima; quando uma pasta tem várias imagens de um jogo, vale a mais nova.
- **Um logo sem transparência** (um cartão de título salvo como logo) é pulado, e o título aparece como texto. Jogos Android usam o ícone do app.
- **Fontes.** O LaunchBox e as miniaturas do libretro não pedem conta; ScreenScraper, IGDB e SteamGridDB usam as suas chaves, e o iiDB a da sua conta do iiSU; o HowLongToBeat dá os tempos de jogo. Configure em **Configurações › Biblioteca e arte › Configurar fontes**; elas são consultadas na ordem em que os blocos aparecem ali (<kbd>L1</kbd> / <kbd>R1</kbd> movem um). As imagens buscadas são salvas nas mesmas pastas acima.
- **Detalhes preenchidos.** Com o banco de dados do LaunchBox baixado (**Configurações › Biblioteca e arte › Configurar fontes › LaunchBox**), o Tandem preenche descrições, gêneros, ano, desenvolvedora e jogadores que faltam depois de cada verificação da biblioteca, usando a cópia no dispositivo. Ele nunca acessa a internet para isso e nunca muda um campo que você editou ou travou.

</details>

## Manuais e guias

Deixe o manual, o mapa ou o detonado de um jogo ao lado dele e leia página por página: na tela do Tandem com <kbd>Y</kbd> › **Manual**, ou na tela inferior enquanto o jogo roda (o botão **Manual** nos estilos Arte do jogo e Companheiro do Tandem). A última página em que você estava é lembrada por jogo.

Coloque-os em `ROMs/manuals/<system>/`, com os mesmos nomes de pasta `<system>` da arte (`gb`, `n3ds`, `windows`…) e o mesmo nome do arquivo do jogo, sem a extensão:

```text
ROMs/manuals/gb/Pokemon Red.pdf        for ROMs/gb/Pokemon Red.gb
ROMs/manuals/snes/Chrono Trigger.cbz
ROMs/manuals/nes/Zelda/                 a folder of pictures, one per page
ROMs/manuals/psx/Final Fantasy VII.md
```

Uma nova verificação (**Configurações › Biblioteca e arte › Verificar jogos de novo**, ou voltar ao Tandem) encontra os manuais novos; a linha diz quantos foram achados.

**Leitura.**

| Botão | O que faz |
| --- | --- |
| <kbd>◀</kbd> / <kbd>▶</kbd>, <kbd>L1</kbd> / <kbd>R1</kbd> | Virar páginas |
| <kbd>▲</kbd> / <kbd>▼</kbd> | Rolar uma página ampliada |
| <kbd>A</kbd> | Alternar entre a página inteira e a largura dela (letra maior, em um guia de texto) |
| <kbd>Start</kbd> | Ir a uma página pelo número |
| <kbd>B</kbd> | Voltar |

No toque, em qualquer tela: toque no terço esquerdo ou direito da página para virar, no meio para ampliar e na barra fina sob a página para pular; uma página ampliada rola com o dedo. Na tela inferior o controle fica com o jogo, então ali é tudo no toque.

**Um manual de qualquer outro lugar.** <kbd>Y</kbd> › **Editar** › **Detalhes** › **Manual** › **Escolher arquivo** o escolhe com o seletor de arquivos do Android. O Tandem o copia para a pasta de manuais do jogo, com o nome do jogo, e lembra que ele é o manual desse jogo mesmo que um arquivo com outro nome apareça ali depois. **Usar o encontrado** volta a procurar pelo nome. O Tandem nunca apaga um manual.

<details>
<summary>Formatos, e qual arquivo vale</summary>

| Formato | O que é | Páginas |
| --- | --- | --- |
| `.pdf` | Um manual escaneado ou digital | Cada página, desenhada no tamanho da tela quando você chega nela |
| `.cbz`, `.zip` | Um zip de imagens (arquivos de quadrinhos são zips) | Uma por imagem, em ordem natural (`page2` antes de `page10`) |
| Uma pasta | Imagens em uma pasta com o nome do jogo | Como acima |
| `.png`, `.jpg`, `.webp`… | Uma imagem só: um mapa, um cartão de referência | Uma |
| `.txt`, `.md` | Um guia, um detonado, um FAQ | Uma por capítulo (títulos com `#`, ou linhas sublinhadas com `===`/`---`); um capítulo longo é dividido em partes. Títulos, parágrafos, listas, citações e texto pré-formatado (recuado ou cercado, para mapas desenhados em texto manterem as colunas) são diagramados para leitura |

Quando vários arquivos servem para um jogo, um PDF é lido antes de um zip, antes de texto, antes de uma imagem única, antes de uma pasta. O que vem depois de um sublinhado duplo no nome é ignorado (`Pokemon Red__scan.pdf`), como na arte.

</details>

## Jogos de Windows e Steam

Os jogos de PC ficam em `ROMs/windows` (ou `ROMs/pc`, `ROMs/steam`) como pequenos arquivos de atalho, não como os jogos em si. Os jogos continuam instalados no app que os roda.

| Atalho | O que é |
| --- | --- |
| `.steam` | Um jogo da Steam, pelo app id: é o que o **Export for frontend** do GameNative grava para um jogo da Steam (`.steamappid` também vale) |
| `.epic` | Um jogo da Epic, do **Export for frontend** (`.epicgame` também vale; `.gog` e `.amazon` para essas lojas) |
| `.pcgame` | Um jogo personalizado do GameNative (um jogo que você adicionou ao GameNative a partir de uma pasta), do **Export for frontend** (`.customgame` também vale) |
| `.desktop`, `.lnk` | Um atalho do Winlator |

O GameNative é o primeiro emulador do sistema. Para atalhos do Winlator, escolha o Winlator por jogo (<kbd>Y</kbd> › **Editar** › **Jogar** › **Emulador**) ou como emulador do sistema em **Sistemas e emuladores**.

- **Jogos que você instalou no DroidDeck ou no GameNative não precisam de atalho.** Eles aparecem sozinhos, de todas as lojas: veja [Jogos instalados no DroidDeck e no GameNative](#games-installed-in-droiddeck-and-gamenative).
- **O DroidDeck como player.** O [DroidDeck](https://gitlab.com/droiddeck/DroidDeck/-/releases) 0.7 ou mais novo roda um jogo da Steam no cliente de verdade da Steam, além de jogos das outras lojas dele. Para um atalho seu (`.steam`, `.steamappid`, ou o arquivo de uma loja, como `.epic`, exportado pelo DroidDeck), <kbd>Y</kbd> › **Editar** › **Jogar** › **Emulador** oferece o DroidDeck ao lado do GameNative (e do Winlator, se instalado), só para esse jogo. O GameNative continua sendo o padrão do sistema.
- **Jogos transmitidos do seu PC.** Um arquivo `.moonlight` na mesma pasta é um jogo que roda no seu próprio PC e é transmitido para o portátil pelo Moonlight; ele fica com os outros jogos de PC e sempre abre no Moonlight. Veja [Transmitir de um PC de casa](streaming.md#a-tile-for-each-streamed-game) para saber o que vai no arquivo.
- **Arte para atalhos da Steam.** Depois de cada verificação, um jogo `.steam` sem capa, arte principal ou logo os recebe das imagens públicas da loja Steam, pelo app id, sem conta nem chave, salvos em `ROMs/downloaded_media/windows/` como a arte buscada. Isso nunca acontece com jogos ocultos nem no modo privado.
- **Conquistas da Steam.** Com a sua chave da API Web da Steam e a sua conta, o Tandem mostra as conquistas de um jogo da Steam e conta o que você desbloqueou quando volta de jogar. Veja [Conquistas da Steam](#steam-achievements).

<details>
<summary>O que um arquivo de atalho guarda, e como cada app é iniciado</summary>

A primeira linha de um atalho guarda o id de que o app precisa: um número puro (`123456`), `app_id=123456` ou uma linha `[name] value` funcionam. O GameNative recebe o id (um número, `app_id`) e a loja que a extensão do arquivo representa (`game_source`: `STEAM`, `EPIC`, `GOG`, `AMAZON`, `CUSTOM_GAME`). O Winlator recebe o caminho do atalho. O Tandem entrega o id ao DroidDeck como texto, com o intent `com.droiddeck.launcher.LAUNCH_GAME` dele, e `game_source` `STEAM` para um jogo da Steam; em `platforms.json`, o DroidDeck é um player com uma lista `extensions` (veja [Sistemas e emuladores](platforms.md#emulator-fields)). Um arquivo pode guardar um id por app em linhas separadas, `[gamenative] 202` e `[droiddeck] 10065604626084986880`: cada player lê a própria linha, e um arquivo sem elas dá aos dois o id da primeira linha.

</details>

<details>
<summary>Adicionar imagens da Steam na mão</summary>

No modo privado, por exemplo, ou para um jogo `.steamappid` ou `.epic`: baixe-as em qualquer computador pela CDN da Steam e copie-as para o portátil, com o nome do atalho.

| Imagem | De `https://cdn.cloudflare.steamstatic.com/steam/apps/<app id>/` | Salvar como |
| --- | --- | --- |
| Capa | `library_600x900_2x.jpg` (ou `library_600x900.jpg`) | `ROMs/downloaded_media/windows/icon/<shortcut name>.jpg` |
| Arte principal | `library_hero.jpg` | `ROMs/downloaded_media/windows/hero/<shortcut name>.jpg` |
| Logo | `logo.png` | `ROMs/downloaded_media/windows/logo/<shortcut name>.png` |

Para `ROMs/windows/Some Game.steam`, fica `icon/Some Game.jpg`, `hero/Some Game.jpg` e `logo/Some Game.png`. Depois, **Configurações › Biblioteca e arte › Verificar jogos de novo**. **Escolher uma imagem** na tela de edição do jogo também funciona, uma imagem por vez.

</details>

### Jogos instalados no DroidDeck e no GameNative

Os jogos que você instala no [DroidDeck](https://gitlab.com/droiddeck/DroidDeck/-/releases) ou baixa no [GameNative](https://github.com/utkarshdalal/GameNative/releases) aparecem sozinhos entre os seus jogos de PC, de todas as lojas que o app tem, e começam direto nesse app. Sem arquivos de atalho: nada é gravado nas suas pastas de jogos.

| App | Lojas |
| --- | --- |
| DroidDeck 0.7.1 ou mais novo | Steam, Epic, GOG, Amazon, Xbox, Ubisoft, EA, Rockstar, Battle.net, itch.io, Game Jolt e jogos que você adicionou ao DroidDeck na mão |
| GameNative | Steam, Epic, GOG, Amazon (os jogos personalizados dele, adicionados de uma pasta, ainda precisam de um arquivo `.pcgame` do **Export for frontend**) |

- **Quando o Tandem olha.** Quando abre, quando você volta a ele e em **Verificar jogos de novo**. É leve: se a biblioteca de nenhum dos dois apps mudou desde a última vez, nada é lido de novo.
- **Um bloco por jogo.** Um jogo que os dois apps têm é um bloco só, reconhecido pelo id da própria loja (o app id da Steam, o nome do app na Epic, o id do produto no GOG ou na Amazon; pelo nome, dentro da mesma loja, só quando o app não informa). Ele começa no app em que você jogou por último, em qualquer um dos dois, senão no DroidDeck. <kbd>Y</kbd> › **Editar** › **Jogar** › **Emulador** troca para o outro só nesse jogo, e oferece apenas os apps que o têm (um jogo da Steam pode ir para qualquer um deles).
- **Desinstalado no app, some do Tandem** na próxima olhada. Tempo de jogo, favorito, status e última vez jogado ficam, e voltam com ele se você instalar de novo. Um jogo nos dois apps mantém o bloco, e tudo o que há nele, enquanto um deles ainda o tiver.
- **O seu atalho tem prioridade.** Se um arquivo nas suas pastas é do mesmo jogo (um `.steam` ou `.steamappid` com o app id dele, ou um arquivo de loja do **Export for frontend**, como `Some Game.epic`), você vê um bloco só, o seu: nome, arte e registros dele. Se ele não tiver capa, arte principal ou logo próprios, recebe as imagens dos apps. Iniciado em um app que tem o jogo, recebe o id desse app, então uma exportação do GameNative para a Epic também começa no DroidDeck.
- **Jogando.** Continuar, retomar, fechar e tempo de jogo funcionam como em qualquer jogo. O menu do jogo não tem **Excluir** para esses: desinstale o jogo no app dele.
- **Configurações › Biblioteca e arte › DroidDeck** e **› GameNative** dizem quantos jogos o Tandem achou ali (contando todas as lojas), ou por que não achou nenhum ("não está instalado", "Requer root"), e cada um tem uma chave para deixar os jogos daquele app de fora. <kbd>A</kbd> na situação olha de novo.

**Root.** Os dois apps guardam a biblioteca na própria pasta privada, que outros apps não conseguem ler: o DroidDeck em `files/library-cache.json`, o GameNative no banco de dados dele (`databases/pluvia.db`). O Tandem os lê como root, pelo acesso do próprio portátil ou pelo Shizuku, do mesmo jeito que a [sincronização de save do Switch](switch.md#one-save-across-eden-duo-and-peanuts-native). Uma única chamada root olha os arquivos dos dois apps; só uma biblioteca que mudou é lida de novo. O banco de dados do GameNative é copiado para o armazenamento do próprio Tandem, lido ali em modo somente leitura e apagado; nada de nenhum dos dois apps é alterado. Sem root, a situação diz **Requer root** e os jogos que você já tinha ficam como estavam. Em um portátil com root, o gerenciador de root pode mostrar um aviso curto a cada vez; voltar ao Tandem pede no máximo uma vez por minuto.

**Quando o DroidDeck compartilhar a biblioteca.** Um provedor de biblioteca somente leitura para o DroidDeck foi proposto ao projeto dele. Quando um DroidDeck instalado tiver isso, o Tandem passa a usá-lo, sem precisar de root para o DroidDeck: a ajuda da situação diz "O DroidDeck compartilha a biblioteca com o Tandem", e uma mudança no DroidDeck aparece no Tandem enquanto ele está aberto. Tempo de jogo e todo o resto continuam, já que o jogo mantém o mesmo id dos dois jeitos. O GameNative não tem nada parecido, então sempre precisa de root.

**Imagens, nunca da internet.** O Tandem copia as imagens que os apps já têm no portátil: as do DroidDeck (a arte do SteamGridDB dele para jogos da Steam, senão a da própria Steam; a de um jogo de outra loja vem do cache de arte do DroidDeck ou da pasta do jogo), depois as que o GameNative guarda no cache de imagens (as capas que ele mostrou na biblioteca). Um jogo de loja que o GameNative nunca mostrou fica sem imagem até você buscar, como qualquer jogo. Um jogo da Steam sem arte recebe as imagens da loja Steam como qualquer atalho `.steam` ([Arte para atalhos da Steam](#windows-and-steam-games)).

<details>
<summary>Para onde vai cada coisa, e o que cada app recebe</summary>

| O quê | Onde |
| --- | --- |
| A cópia do Tandem das listas dos dois apps, e quais imagens foram copiadas | `files/app-games/library.json` no armazenamento do próprio Tandem (era `files/droiddeck/library.json`; é levado para o novo lugar na primeira abertura) |
| Um arquivo pequeno por jogo | `files/app-games/games/` no armazenamento do próprio Tandem: `droiddeck-steam-<app id>.steam`, `droiddeck-<store>-<DroidDeck id>.<store>` (`.droiddeck` para um jogo adicionado na mão), `gamenative-<store>-<GameNative id>.<store>` |
| Capa, arte principal, logo | `ROMs/downloaded_media/windows/icon/`, `hero/`, `logo/` com o nome do arquivo do jogo, como a arte buscada (Limpar mídia baixada os remove; eles voltam na próxima verificação) |
| Uma cópia do banco de dados do GameNative, enquanto é lido | O cache do Tandem (`cache/gamenative-db/`), apagada logo depois |
| As chaves de ligar e desligar | `droidDeck` e `gameNative` em `systems.json` |

O arquivo de um jogo da Steam guarda o app id, que os dois apps aceitam. O de outra loja guarda uma linha por app, `[gamenative] <id>` e `[droiddeck] <id>`, e os players em `platforms.json` leem a própria (`{tags.gamenative}`, `{tags.droiddeck}`).

| Iniciado em | Intent | Extras |
| --- | --- | --- |
| DroidDeck | `com.droiddeck.launcher.LAUNCH_GAME` para `com.droiddeck.launcher/.FrontEndActivity` | `app_id` (texto): o app id de um jogo da Steam, ou o id DroidDeck de 64 bits, sem sinal, de qualquer outro jogo. `game_source`: `STEAM` para um jogo da Steam; para outra loja, o nome dela (`EPIC`, `GOG`…) só com um DroidDeck mais novo que o 0.7.1, que recusa qualquer outra origem e acha o jogo só pelo id |
| GameNative | `app.gamenative.LAUNCH_GAME` para `app.gamenative/.MainActivity` | `app_id` (um número: o app id da Steam, o id do produto no GOG, ou o número do próprio GameNative para um jogo da Epic ou da Amazon), `game_source` (`STEAM`, `EPIC`, `GOG`, `AMAZON`) |

O nome do arquivo de um bloco continua o mesmo enquanto um dos apps tiver o jogo: um jogo que o GameNative teve primeiro mantém `gamenative-…` quando o DroidDeck também o recebe. Tempo de jogo e o resto ficam guardados na chave do jogo, `windows/<file name>`. Uma imagem só é copiada de novo quando o tamanho, a data ou o caminho dela mudam, ou quando a cópia some.

Se você usa a sua própria cópia de `platforms.json` (`ROMs/tandem/platforms.json`), copie de novo os players GameNative e DroidDeck da versão embutida: agora eles leem `{tags.gamenative}` e `{tags.droiddeck}`, e o DroidDeck aceita a extensão de todas as lojas.

</details>

![Os detalhes de um jogo destacado na tela inferior: a arte preenchendo a tela e se desfazendo no logo, uma linha de informações, o tempo de jogo e a história, direto sobre a arte.](../../../../site/assets/screenshots/guide/game-details-bottom.webp "Os detalhes de um jogo na tela inferior")

## Coleções

Coleções são listas que o Tandem monta com o que sabe, sem mover nenhum arquivo. Elas ficam na linha de baixo do início e aparecem assim que têm algo dentro.

| Coleção | O que tem nela |
| --- | --- |
| Continuar jogando | Os 15 jogos que você jogou mais recentemente, do mais novo ao mais antigo (um jogo conta como jogado assim que você o inicia). Aparece como uma linha própria no alto do início, com um jogo ainda aberto primeiro. |
| Favoritos | Jogos que você marcou com <kbd>Y</kbd> › **Favoritar**. |
| Mais jogados | Jogos com tempo de jogo registrado, do maior para o menor. |
| Adicionados recentemente | Os 30 jogos mais novos, pela data em que o Tandem os viu pela primeira vez. |
| Nunca jogados | Jogos que você nunca iniciou pelo Tandem. |
| Jogando, Na fila, Zerado | Jogos por [status](#game-status), para adicionar à grade de ícones (<kbd>Y</kbd> em um espaço vazio › **Novo ›** › **Coleção ou gênero…**) ou a uma pasta inteligente. Zerado inclui os Completos. |
| Gêneros | Uma pasta por gênero, montada com os metadados importados. Jogos sem gênero usam a subpasta em que estão, então uma pasta chamada `RPG` também conta como gênero. Um gênero precisa de pelo menos dois jogos. |

Jogos ocultos ficam de fora de tudo, a menos que **Mostrar jogos ocultos** esteja ativado.

## Esta semana

![O quadro Esta semana: a faixa do jogo da semana com Sky Relay, destacada, depois a fileira para continuar de onde parou e a das novidades da sua biblioteca.](../../../../site/assets/screenshots/guide/this-week.webp "Esta semana")
![A tela inferior de uma sugestão: a arte e o logo de Drift Island, as informações, a etiqueta Esta semana e o motivo em letras grandes: jogado pela última vez há 6 dias.](../../../../site/assets/screenshots/guide/this-week-bottom.webp "Uma sugestão na tela inferior")

**Esta semana** é uma coleção que o Tandem escolhe para você toda segunda-feira, a partir do seu jeito de jogar. Ela vem primeiro entre as coleções, com um ícone próprio de calendário e estrela, então aparece onde as coleções aparecem: um bloco na grade de ícones, uma esfera na Órbita, um grupo no Destaque, a página logo depois de Continuar no Palco, um rolo no Carrossel e a linha de coleções em Prateleiras e Console. Aberta, ela é um quadro: um banner **Escolha da semana** com a arte do jogo, depois uma linha para cada tipo de sugestão. Os jogos de uma linha são cartões ao longo de toda a largura, até quatro (uma linha maior mostra três e parte do próximo, e rola), cada um com a caixa, o motivo em um selo e o nome do jogo; uma linha com um ou dois tem espaço para o motivo por extenso.

| Linha | O que entra nela |
| --- | --- |
| Sua lista | A sua própria [lista](#play-next), primeiro, na sua ordem. |
| Escolha da semana | Um jogo que você não começou, do seu tipo (os gêneros, estúdios e sistemas que você mais joga) e bem avaliado. |
| Continuar de onde parou | Um jogo que você está jogando e em que mexeu pela última vez entre três dias e quatro meses atrás. |
| Quase lá | Cerca de três horas ou menos para o fim da história principal, segundo o HowLongToBeat, ou a maioria das conquistas obtida. |
| Curto para hoje | Não começado, com história principal de três horas ou menos segundo o HowLongToBeat. |
| Porque você zerou … | Mais da série ou do estúdio de um jogo que você zerou nos últimos seis meses, e depois jogos bem avaliados do mesmo gênero para completar a linha. |
| Caça às conquistas | Um conjunto do RetroAchievements ou da Steam que você começou e em que não avançou muito. |
| Joias escondidas | Entre os jogos mais bem avaliados que você tem, não começados, e fora dos três gêneros que você mais joga. |
| Da estante | Na gaveta ou na fila há dois meses, e depois jogos que estão na biblioteca há meio ano e nunca foram começados. |
| Novos na sua biblioteca | Adicionados nas últimas duas semanas e ainda não jogados (não logo depois da primeira verificação, quando tudo é novo). |
| Mais … para você, Algo diferente | O seu gênero favorito, e um gênero que você raramente joga. |

Uma linha só aparece quando algo se encaixa nela. A tela inferior diz em uma frase por que o jogo destacado está ali ("Faltam cerca de 2 h, segundo o HowLongToBeat.", "Do mesmo estúdio de Hades, que você zerou: Supergiant Games."), com os fatos por trás em selos (tempo restante, conquistas, o seu tempo no gênero, até três). Com o quadro aberto (uma página, ou uma janela na grade de ícones), o motivo aparece em letra grande (na grade de ícones, no lugar da história do jogo) com um selo **Esta semana** e o nome da linha, e as dicas de botões são as do próprio quadro: <kbd>X</kbd> Sortear de novo, <kbd>Y</kbd> Opções. Como página ou janela, o quadro se ajusta à altura: o banner e duas linhas inteiras sempre aparecem, os cartões crescem no espaço que houver, e a linha destacada sempre aparece inteira.

- **Ele não muda a semana toda.** As sugestões são sorteadas com a semana (de segunda a domingo) e um número criado uma vez no seu portátil, então o quadro é o mesmo toda vez que você abre, e diferente do de qualquer outra pessoa. Um jogo que você começa sai da linha (outro entra no lugar); uma semana nova traz um quadro novo. Jogos mostrados nas últimas quatro semanas ficam de fora enquanto houver outra coisa para mostrar, e nenhum sistema ou gênero toma o quadro inteiro.
- <kbd>X</kbd> em uma linha sorteia de novo, um pouco mais abaixo na lista dela: a mesma quantidade de jogos, todos diferentes, e nenhum que acabou de mostrar enquanto houver outros. Quando uma linha já mostrou tudo o que tinha nesta semana, ela volta a se encher com os que mostrou há mais tempo. Nada mais no quadro se move: o cursor fica no mesmo cartão, agora com o jogo novo. <kbd>Y</kbd> em uma sugestão tem **Outras sugestões para esta linha**, e **Não sugerir este** (nunca mais é sugerido, até **Configurações › Jogando › Redefinir sugestões**), cada um com Desfazer. Jogou em outro lugar? **Status › Zerado** marca sem sessão de jogo e o quadro segue; **Adicionar à sua lista** o coloca no alto do quadro.
- <kbd>Select</kbd> abre o [Próximo jogo](#play-next), que parte do mesmo conhecimento. Um jogo que você disse não ser para você também fica de fora.
- **Configurações › Jogando › Entre um jogo e outro › Sugestões semanais** desliga a coleção; **Redefinir sugestões** esquece os jogos que você disse não serem para você, o que o quadro mostrou ultimamente e os sorteios desta semana.
- Tudo é calculado no portátil com o que o Tandem já sabe: tempo de jogo e sessões, status, favoritos, gêneros, estúdios, notas, tempos do HowLongToBeat que você buscou, conquistas já obtidas pela consulta e quando cada jogo foi adicionado. Nada é enviado a lugar nenhum, e o seu gosto é contado de novo a cada vez, nunca guardado. Jogos ocultos nunca participam, nem quando estão à mostra. O que ele guarda (a lista do que não é para você, o que mostrou ultimamente, os sorteios desta semana) fica em `week.json`, entra no backup com os dados dos jogos e nunca em um visual compartilhado.

## Próximo jogo

![Próximo jogo na tela de cima: três janelas lado a lado, 20 min, 1 a 2 h e a noite toda, cada uma com um jogo, a arte e os motivos.](../../../../site/assets/screenshots/guide/play-next.webp "Próximo jogo")
![A tela de baixo do Próximo jogo: Sua lista com três jogos em ordem, e embaixo Ideias com um botão para adicionar cada uma.](../../../../site/assets/screenshots/guide/play-next-bottom.webp "Sua lista e Ideias")

<kbd>Select</kbd> abre o **Próximo jogo**: um jogo para o tempo que você tem. Ele também está no início e em <kbd>Start</kbd> › **Ferramentas**.

- São três janelas, uma para cada duração: 20 min, 1 a 2 h e a noite toda. Cada uma tem o seu próprio jogo. **Esquerda** e **Direita** passam de uma para outra, <kbd>A</kbd> joga, <kbd>X</kbd> deixa um jogo de lado por alguns dias (**Agora não**) e <kbd>Select</kbd> de novo é Surpreenda-me.
- **Baixo** leva a **Sua lista** e **Ideias** na outra tela. A lista é sua, na sua ordem: <kbd>Y</kbd> › **Mover na sua lista**, ou segure uma linha e arraste. <kbd>Y</kbd> também adiciona um jogo ou uma nota, edita uma nota e limpa o que você já jogou. Um jogo da sua lista nunca aparece também em Ideias.
- Todo motivo é algo que o Tandem consegue provar no portátil: nada de tempo restante sem duração conhecida, nem "cabe em 20 minutos" antes de três sessões no jogo. Jogos ocultos nunca aparecem.
- <kbd>Y</kbd> › **Mudar layout**, também no <kbd>Start</kbd>, tem **Três janelas**, **Um de cada vez** e **Sua lista**, além das durações, dos motivos e de onde vêm as ideias. A página muda enquanto você escolhe. <kbd>X</kbd> salva, <kbd>Y</kbd> deixa como estava. O mesmo está em **Do seu jeito** › **Ferramentas**.
- <kbd>L1</kbd> e <kbd>R1</kbd> levam ao Diário ou a A seguir, e <kbd>B</kbd>, em qualquer um, volta para onde você os abriu.

## Pastas do início

Crie pastas na grade de ícones para agrupar jogos, apps e sistemas como quiser: <kbd>Y</kbd> em um bloco › **Editar** › **Organizar** › **Mover para a pasta…** › **Nova pasta…**, ou <kbd>Y</kbd> em um espaço vazio › **Novo ›** › **Nova pasta…**. Tudo sobre uma pasta (nome, visual, conteúdo, como abre, onde fica, excluí-la) está na tela de edição dela: <kbd>Y</kbd> › **Editar** (veja [Controles](controls.md#the-edit-screen)).

- **Pastas guardam atalhos.** O mesmo jogo, app ou sistema pode estar em várias pastas e na grade do início ao mesmo tempo. **Mover para a pasta…** tira de onde está; **Adicionar também à pasta…** deixa lá também. Remover um atalho nunca mexe no jogo.
- **Pastas dentro de pastas,** até dois níveis (Início › Jogos › RPGs). O cabeçalho mostra o caminho de volta, e <kbd>B</kbd> sobe um nível. Uma pasta não pode ir para dentro dela mesma nem de uma pasta dela.
- **Ordenar dentro…** ordena uma pasta por Manual (o padrão), A–Z, Jogados recentemente, Mais jogados, Data de adição ou Sistema; as pastas de dentro vêm primeiro. A sua ordem manual fica guardada, então voltar para Manual a restaura. Mover blocos só funciona em Manual.
- **Excluir pasta…** pergunta antes. **Manter o conteúdo** sobe um nível o que estava dentro, para o lugar da pasta e os espaços livres depois dele; **Excluí-la e as suas subpastas** (segure <kbd>A</kbd> até o anel completar) remove a pasta, as pastas de dentro e os atalhos delas. Jogos e apps continuam na biblioteca de qualquer jeito, e Desfazer traz a pasta de volta.
- **Ocultar uma pasta** oculta tudo o que há nela, inclusive as pastas de dentro.

**Exibições.** Dentro de uma pasta, <kbd>X</kbd> troca o jeito de mostrar os jogos (também <kbd>Y</kbd> › **Exibir como…**). Mover e selecionar blocos sempre acontece na grade. <kbd>L1</kbd> / <kbd>R1</kbd> só dão zoom na grade; nas outras exibições eles pulam (veja [L1 e R1 nas pastas](controls.md#l1-and-r1-in-folders)), e a linha de dicas diz o que fazem.

| Exibição | Como é |
| --- | --- |
| Grade | Blocos, como na grade do início |
| Estante | Lombadas em estantes, cada uma na cor da capa, com o logo e o status do jogo; a destacada gira para mostrar a capa nas proporções da própria capa. Pastas de dentro ganham estantes só delas. **Configurações › Do seu jeito › Jogos › Aparência da estante** escolhe uma estante de madeira, fosca ou aberta |
| Estojo | Cada jogo como o objeto de verdade do sistema (um cartão do Switch, um cartão vermelho do Switch 2, um cartucho, um disco em um envelope) em um estojo forrado de espuma, subindo quando destacado |
| Carrossel | Uma capa por vez, as outras virando para o lado, com o nome, o status e o tempo de jogo embaixo |

<details>
<summary>Embalagens reais na Estante e no Estojo, e pastas antigas</summary>

A Estante e o Estojo colocam cada jogo na embalagem real do sistema: um estojo vermelho do Switch, um estojo branco de 3DS ou Wii, um azul de Wii U, pretos de GameCube e PS2, cada um no tamanho e formato reais, com a faixa e a marca do sistema na lombada. A frente é sempre a arte do próprio jogo no formato do estojo (um scan real da caixa como foi impressa, senão a melhor imagem recortada para caber); o Tandem nunca desenha uma faixa, um logo ou um título em uma capa. A lombada de um jogo de Switch 2 ganha um topo preto com a marca sobre um **2**, e o Estojo dá a ele um cartão vermelho do Switch 2. Só um title ID começando com 04 faz um jogo ser de Switch 2 (o do pacote do Peanuts, um `[04…]` no nome do arquivo, ou a lista do próprio Peanuts); um `.nup` sozinho não basta, já que o Peanuts também empacota jogos de Switch, e um dump sem ID é um jogo de Switch. As marcas das lombadas são desenhadas com formas e palavras; nenhum logo é copiado. Com uma chave do SteamGridDB, a capa de Switch e Switch 2 vem primeiro das capas altas de 600 × 900 dele, então a maioria dos jogos ganha uma capa de verdade.

**Capas em todas as exibições.** Uma capa sempre preenche o bloco, o cartão ou o estojo de ponta a ponta com arte de verdade, em todos os sistemas. O Tandem olha todas as imagens que o jogo tem (um scan real da caixa, a capa e o ícone da loja, a arte principal, a tela de título e as capturas) e mostra a que melhor preenche aquele formato: um scan da caixa ou uma capa alta de 600 × 900 em um cartão vertical, o ícone quadrado em um bloco quadrado, a arte principal em um cartão largo. Uma imagem nunca é ampliada muito além do próprio tamanho enquanto houver uma mais nítida, então um ícone pequeno de 256 pixels salvo como frente de caixa dá lugar ao ícone de 1024 pixels do jogo. Caixas são recortadas a partir do alto, para a faixa impressa e o título ficarem; a arte principal é recortada em volta da parte com mais coisa. Um jogo que só tem uma imagem minúscula a mostra inteira sobre um desfoque dela mesma, em vez de ampliada. Uma caixa que você escolheu em **Editar** vem primeiro onde couber. As capas de Switch e Switch 2 ficam no formato alto do estojo real no Destaque e em Prateleiras. Um pacote do Peanuts ou um dump descompactado também acha arte com o nome do título, sem contar a pontuação.

A Estante usa primeiro scans reais de caixa e lombada quando você os tem: ative **Caixa física** em Arte na tela de busca (do libretro, do ScreenScraper e do LaunchBox). Eles são salvos separados da sua capa (`box2dfront`, `box2dside`), então nada mais muda.

Pastas criadas antes de existirem os atalhos mantêm o conteúdo fora da grade do início, como estavam.

</details>

## Pastas inteligentes

Uma pasta inteligente se preenche sozinha a partir de regras, como "RPGs de 3DS não jogados" ou "Pokémon". O conteúdo se atualiza quando a biblioteca, os detalhes de um jogo ou o histórico de jogo mudam, e o bloco mostra quantos jogos há dentro.

1. Aperte <kbd>Start</kbd> › **Novo** › **Pasta inteligente…**.
2. Defina as regras. <kbd>A</kbd> em uma escolha mostra todas as opções em uma grade (<kbd>◀</kbd> / <kbd>▶</kbd> também passam por elas); **Sistemas** abre uma grade dos seus sistemas com os ícones e **Gêneros** uma de selos de gênero, marcados quando escolhidos. Cada gênero é oferecido uma vez, não importa como as suas fontes o escrevam ("Platform" e "Platformers", "Role Playing Game" e "Role-Playing" são um selo só), e um jogo conta em cada parte de um gênero como "RPG & Strategy"; Esta semana agrupa os gêneros do mesmo jeito. A outra tela mostra os jogos que combinam enquanto você escolhe.
3. <kbd>Start</kbd> ou **Criar a pasta** salva; <kbd>B</kbd> sai sem salvar.

| Regra | O que faz |
| --- | --- |
| Combinar | **Todas as regras** (o padrão): o jogo precisa passar em todas as regras que você definiu. **Qualquer regra**: uma basta, então Só favoritos com Gêneros RPG dá todos os favoritos e todos os RPGs. Regras deixadas em Qualquer não contam em nenhum dos dois casos. |
| Sistemas | Só jogos dos sistemas que você escolher. Nenhum escolhido: todos os sistemas. |
| Gêneros | Jogos com qualquer um dos gêneros escolhidos. Jogos sem gênero usam a subpasta, como em Gêneros acima. |
| O título tem | Títulos que contêm esse texto, com maiúsculas ou minúsculas. Com **Comparar como** em **Regex**, o texto é uma expressão regular procurada em qualquer parte do título. Um padrão inválido não combina com nada, e o formulário avisa. |
| A partir do ano, Até o ano | Anos de lançamento, ambos incluídos. Jogos sem ano ficam de fora quando um dos dois é definido. |
| Só favoritos | Só jogos que você marcou como favoritos. |
| Jogado | **Jogado** (qualquer histórico de jogo), **Não jogado** ou **Qualquer**. |
| Status | Jogos com qualquer um dos [status](#game-status) escolhidos; **Nenhum** são os jogos sem status, e Zerado também pega os Completos. |
| Quantos | **Todos**, ou 5, 10, 20 ou 50 sorteados entre os que combinam. O sorteio fica o mesmo até o Tandem abrir de novo. |
| Emulador | Só jogos que começam nesse emulador, por escolha própria ou pelo padrão do sistema. |
| Nota a partir de, Nota até | A nota do jogo, até cinco estrelas, de meia em meia. Jogos sem nota ficam de fora quando uma das duas é definida. |
| Sua nota a partir de, Sua nota até | As estrelas que você deu ao jogo. Os que você ainda não avaliou ficam de fora quando uma das duas é definida. |
| A desenvolvedora tem, A distribuidora tem | Desenvolvedoras ou distribuidoras que contêm esse texto, com maiúsculas ou minúsculas (`Capcom`, `Square`). |
| Jogado mais que, Jogado menos que | Tempo de jogo, somando todas as sessões, em horas (1 a 100). Menos que também pega jogos nunca jogados. |
| Última vez jogado | **Nos últimos** 1, 7, 30, 90 ou 365 dias; **Não em** 30, 90 ou 365 dias (jogos nunca jogados também); ou **Nunca**. |
| Ordem | A–Z, Jogados recentemente, Mais jogados, Data de adição ou Sistema. A pasta mantém essa ordem; o **Ordenar por** geral não se aplica. |
| Abrir jogos na | **Superior**, **Inferior** ou **Padrão**. Jogos abertos de dentro da pasta começam nessa tela, a menos que o jogo tenha a própria configuração de tela. |

Para uma olhada rápida sem criar uma pasta, os filtros da [busca](controls.md#search) usam as mesmas regras: Sistema, Gênero, Ano (por década), Nota (no mínimo), Sua nota (no mínimo), Status, Jogado e Favoritos, com ou sem texto digitado.

<kbd>Y</kbd> em uma pasta inteligente tem **Editar regras…**, **Abrir jogos na** e, em Mais, **Converter em pasta manual**, que mantém os jogos que ela tem agora em uma pasta comum (como atalhos, então eles continuam onde mais estiverem). Em uma pasta comum, **Tornar esta uma pasta inteligente** abre o mesmo formulário, começando pelos sistemas que há nela.

<details>
<summary>Mais sobre pastas inteligentes</summary>

- Quando uma pasta comum vira inteligente, o que estava dentro e ainda não está na grade do início volta para lá.
- Pastas inteligentes não guardam pastas, e nada pode ser movido ou colocado nelas na mão.
- **Abrir jogos na** também funciona em pastas comuns.
- Pastas inteligentes podem ser decoradas, renomeadas, ocultadas e excluídas como qualquer pasta.
- Jogos ocultos só aparecem nelas enquanto os jogos ocultos estão à mostra, e ocultar uma pasta inteligente oculta a pasta, não os jogos.
- Elas são salvas em `icon-grid.json` com o resto da grade. Pastas criadas antes de existirem Combinar e as regras mais novas continuam como eram: todas as regras, nenhuma das novas.
- **Última vez jogado** conta os dias a partir da última vez que a pasta foi calculada (qualquer mudança na biblioteca ou nos detalhes de um jogo, ou uma nova abertura).

</details>

## Ordem e exibição

<kbd>Y</kbd> na tela de um sistema ou coleção, com uma pasta destacada, abre o menu **Exibição** (também em **Configurações › Biblioteca e arte › Ordem e discos** e **Configurações › Do seu jeito › Jogos**).

- **Ordenar por**: Nome, Jogados recentemente, Mais jogados, Ano de lançamento, Nota, Sua nota, Adicionados recentemente ou Sistema (por sistema e depois nome: para coleções que misturam sistemas). Continuar jogando, Mais jogados e Adicionados recentemente mantêm a própria ordem.
- **Os nomes ignoram o artigo inicial:** The Legend of Zelda fica no L, e a letra para a qual <kbd>L2</kbd> / <kbd>R2</kbd> pulam também. The, A e An em inglês, sempre; Le, La, Les e L' em francês, Der, Die e Das em alemão, El, La, Los e Las em espanhol, quando o Tandem ou o dispositivo fala esse idioma; ال no começo de um título em árabe. Japonês e chinês não têm artigos. **Ignorar “The” e “A”**, em **Configurações › Biblioteca e arte › Ordem e discos**, desliga isso.
- **Favoritos primeiro** (na mesma página, ou <kbd>Start</kbd> › **Ordenar**) coloca os favoritos no alto de toda lista ordenada, cada parte na ordem escolhida. Um jogo que você favorita com a lista aberta muda de lugar na próxima vez que abri-la.
- **Títulos dos jogos**: mostrar o nome sob cada bloco, ou só a arte.
- **Jogos ocultos**: mostrar ou ocultar.

## Editar um jogo

Tudo o que você pode mudar em um jogo está em uma tela só: <kbd>Y</kbd> no jogo › **Editar** (na grade de ícones, <kbd>Y</kbd> › **Editar** no bloco dele). A capa do jogo fica grande à esquerda, com o Pip ao lado, e embaixo dela uma miniatura da tela inferior como ela mostra o jogo (a imagem com o logo), que acompanha cada mudança. À direita há cinco seções. <kbd>L1</kbd> / <kbd>R1</kbd> passam entre elas, ou toque em uma.

![A tela de edição de um jogo ainda sem arte: a seção Arte aberta, Buscar arte destacado e dizendo que faltam Capa, Arte principal e Logo, e, em Nas telas, a tela superior e a inferior ainda vazias.](../../../../site/assets/screenshots/guide/game-edit-no-art.webp "A tela de edição de um jogo novo (uma ilustração com um jogo inventado)")

| Seção | O que tem nela |
| --- | --- |
| **Arte** | **Buscar arte**; **Nas telas**: a tela superior e a inferior como vão ficar, com a imagem que cada uma mostra e quem a escolheu (veja [abaixo](#the-pictures-on-the-screens)); depois **A arte do jogo** em blocos: capa, arte principal, logo, tela de título, captura de tela e vídeo. Embaixo, **Escolher entre os resultados**, **Tamanho e posição do logo** e, em um bloco da grade do início, o **Formato** e os **Cantos** |
| **Detalhes** | No topo, o **arquivo** e a **pasta** do jogo, para diferenciar dois com o mesmo nome (um rom hack ao lado do original); título, ano, gêneros, desenvolvedora, distribuidora, jogadores, nota e descrição; **Destravar tudo**; o **Manual** do jogo e a correspondência das **Conquistas** |
| **Jogar** | **Emulador**, **Inicialização própria**, **Compilar versão nativa** (jogos de Switch que o Peanuts Native consegue compilar), **Iniciar na**, **Tela inferior ao jogar**, **App companheiro** e **Fechar junto com o jogo** e, em portáteis AYN, **Modo de desempenho**, **Modo da ventoinha** e **Taxa de atualização** |
| **Organizar** | Favoritar, Status, Sua lista, Notas, Fixar no início, Ocultar este jogo, Sessões de jogo…. Em um bloco da grade do início: Mover para a pasta…, Adicionar também à pasta…, Tirar da pasta, Ordenar esta pasta…, Remover do início |
| **Redefinir e excluir** | **Redefinir detalhes**, **Redefinir histórico de jogo**, **Arquivar…**, **Excluir jogo…** (Desinstalar app… para um jogo Android) |

<kbd>B</kbd> volta um nível (uma escolha, a página de uma imagem, uma lista de pastas) e, a partir de uma seção, fecha a tela; <kbd>Y</kbd> fecha na hora. Uma escolha (Iniciar na…) lista as opções com <kbd>A</kbd>, com a atual marcada; <kbd>◀</kbd> / <kbd>▶</kbd> também passam por elas. **Emulador** abre o [seletor de emulador](#choosing-an-emulator). Um toque longo em uma linha explica o que ela é.

**Um jogo sem arte.** A tela abre em **Arte** com **Buscar arte** destacado, então <kbd>Y</kbd> › **Editar** › <kbd>A</kbd> é tudo o que precisa. O Tandem busca só esse jogo com as suas configurações de busca, sempre atrás de capa, arte principal e logo, sem mexer nas imagens travadas. O cartão é onde ele conta como a busca vai, e a informação fica ali: qual fonte está consultando (uma barra corre no rodapé), depois o que achou (as imagens encontradas, e os blocos se preenchem) ou que não achou nada, e onde procurou ("Nada encontrado para … em LaunchBox"). Ele também avisa quando achou só os detalhes do jogo, sem imagens, ou que nenhuma das suas fontes procura jogos desse sistema ainda. Quando o banco de dados do LaunchBox precisa ser preparado antes, ele mostra o andamento. Em um jogo assim, o **Editar** do menu do Y diz **Sem arte**. Um jogo que já tem arte também abre em **Arte**, com a capa selecionada.

**Arte que pode ficar mais nítida.** Imagens que um Tandem antigo baixou eram guardadas menores que as de hoje (capa com 640 pixels, arte principal com 1280), o que pode parecer borrado na tela inferior. Em um jogo assim, **Buscar arte** se acende e diz quais ("Capa e Arte principal pode ficar mais nítida agora", e o selo diz **Mais nítida**); <kbd>A</kbd> as baixa de novo nos tamanhos de hoje, só para esse jogo. Imagens que você mesmo escolheu (marcadas como **Sua**) ficam. Veja [Arte mais nítida](scraping.md#starting-a-scrape) para os tamanhos.

**Quando nada é encontrado.** Um jogo mais novo que as listas das suas fontes, ou com outro nome nelas, ganha os próximos passos logo abaixo do cartão:

- **Outro nome…** busca de novo por um nome que você digita (o nome da caixa, sem subtítulo, ou o nome em inglês). **Escolher entre os resultados** passa a usar esse nome também.
- **Escolher entre os resultados** e **Escolher uma imagem**, como no bloco de uma imagem.
- **Configurar SteamGridDB** (ou IGDB, ou ScreenScraper) quando uma fonte online ainda não está configurada. O LaunchBox e o libretro só conhecem jogos mais antigos; no SteamGridDB (chave gratuita) é onde a arte de jogos novos de PC e Switch costuma aparecer primeiro. Uma linha sob os passos lista as fontes que ainda esperam uma chave.

Sem internet, o cartão diz que só o que está no portátil foi pesquisado. No modo privado, ele diz que o Tandem fica offline.

![Buscar arte depois de uma busca sem resultado: o cartão diz que nada foi encontrado no LaunchBox, com Outro nome…, Escolher entre os resultados, Escolher uma imagem e Configurar SteamGridDB embaixo, e uma linha com as fontes que ainda esperam uma chave.](../../../../site/assets/screenshots/guide/game-edit-find-nothing.webp "Quando nada é encontrado (uma ilustração com um jogo inventado)")

![A tela de edição de Coral Quest em Arte: Nas telas, com a tela superior e a inferior mostrando a arte principal como Escolha do Tandem, e abaixo A arte do jogo com a capa, a arte principal e o logo.](../../../../site/assets/screenshots/guide/game-edit-art.webp "Arte, com todas as imagens")

**Uma imagem.** <kbd>A</kbd> em um bloco a mostra grande, diz de onde veio (você escolheu, uma busca achou, ou é da pasta de arte do jogo) e qual tela a mostra agora (**Na tela superior agora**), e oferece:

- **Escolher entre os resultados** (capa, arte principal e logo): o que cada fonte tem desse jogo, em uma grade. <kbd>L1</kbd> / <kbd>R1</kbd> alternam entre capa, arte principal e logo. A que você escolher é travada, então as próximas buscas a mantêm. As imagens do mesmo jogo que já estão no dispositivo, em outro sistema ou com um nome um pouco diferente, também aparecem. Abaixo das imagens ficam **Procurar com outro nome**, **Buscar arte** só para este jogo e cada fonte com o que deu: quantas imagens, nada, sem resposta, ou não consultada e por quê. <kbd>A</kbd> em uma fonte abre o cartão dela, onde você coloca a conta; com uma conta nova ou alterada, a página procura de novo sozinha. Uma fonte que não respondeu é consultada de novo, só ela; uma que chegou ao limite avisa e fica de fora até mais tarde. Aberta sem conexão, a página procura sozinha quando a conexão volta. Para um jogo de Switch, só o LaunchBox não pede conta, e o banco de dados dele (cerca de 105 MB) é baixado na linha dele; o libretro não tem imagens de Switch.
- **Escolher uma imagem** (**Escolher um vídeo** no bloco de vídeo): uma sua, pelo seletor de arquivos do Android. Também travada.
- **Remover**: esquece a imagem para a qual os detalhes do jogo apontam, e a imagem da pasta de arte volta a aparecer, se houver. Desfazer a traz de volta. O Tandem nunca apaga um arquivo que você colocou nas pastas de arte.

![Escolher a capa de Star Drift: deste aparelho e três capas, e embaixo a busca com outro nome e Buscar arte.](../../../../site/assets/screenshots/guide/choose-artwork.webp "Escolher a arte")

### Escolher um emulador

<kbd>A</kbd> na linha **Emulador** de um jogo (no cartão do <kbd>Y</kbd>, ou em **Editar** › **Jogar**) lista todos os emuladores instalados que podem rodá-lo. Cada linha tem o ícone e o nome do app, o que acontece ao escolhê-lo (**Inicia o jogo**, **Retoma um jogo em execução**, **Abre o menu do próprio emulador** ou, no Peanuts Native, **Antes, precisa de Prepare no Peanuts**, e no Asterwake, **Inicia o jogo de forma nativa ou abre o app para prepará-lo**), um selo pequeno dizendo de onde veio (**Embutido**, **Do Cocoon** ou **Seu platforms.json**), e **Padrão** ou **Este jogo** no que está em uso. Perfis do mesmo app ficam juntos sob o nome dele. <kbd>A</kbd> escolhe um para esse jogo; escolher o **Padrão** devolve o jogo ao sistema. O padrão do sistema em si é definido na página dele em **Sistemas e emuladores**.

- **Players do Cocoon.** Um arquivo de plataforma do Cocoon ou do Daijisho em `ROMs/platforms/` pode ter vários perfis de um emulador. Os nomes perdem os extras entre parênteses, e a linha diz o que cada um faz: o "Eden (Resume)" do Cocoon passa pelo Thor Reaper, que leva você de volta ao jogo se ele ainda estiver rodando. Um perfil que só repete um emulador embutido não é listado duas vezes, e um que começa pelo launcher do próprio Cocoon (que só funciona dentro do Cocoon) não é listado. Um perfil cujo app abre só um tipo próprio de arquivo, que nenhum emulador embutido do sistema lê, traz esse tipo para o sistema: esses arquivos viram jogos e abrem só nesse app. Como qualquer app com acesso ao armazenamento pode escrever nesses arquivos, o Tandem pergunta antes de abrir o primeiro jogo com um dos perfis deles (e de novo se o arquivo mudar o jeito de abrir), só aproveita dele como a janela abre e nunca deixa que ele chegue ao próprio Tandem ou a outros arquivos além do jogo.
- **Jogos de Switch.** O Peanuts Native e a versão personalizada dele aparecem em todo jogo de Switch enquanto instalados, e iniciam o jogo pelo title ID (da biblioteca do Peanuts, ou um `[0100…]` no nome do arquivo). O Tandem só sabe se o Peanuts preparou um jogo quando consegue ler a biblioteca do Peanuts (com o acesso ao dispositivo); até lá a linha diz **Antes, precisa de Prepare no Peanuts**, e o Peanuts nunca é o padrão para ele. O Asterwake também aparece: recebe o caminho do jogo, inicia um jogo que já preparou e, se não, abre a si mesmo para prepará-lo, então só é o padrão quando nada mais roda o jogo. Um jogo de Switch 2 roda na versão personalizada ou no Asterwake, a versão personalizada primeiro. O sistema `switch2` roda no Banana Native, com o Asterwake e a versão personalizada do Peanuts Native ao lado ([Jogos de Switch](switch.md)).
- **Jogos de Vita com port nativo.** Um port nativo para Android de um jogo de Vita (o jogo inteiro refeito para rodar sem emulador) aparece como **Port nativo** só para esse jogo, reconhecido pelo title ID do arquivo `.dpt`, e vira o padrão dele assim que é instalado; o Vita3K continua na lista. Ele abre antes a tela do próprio port, onde você inicia o jogo (a menos que o port esteja configurado para pular essa tela). Um jogo deixado aberto lá volta de onde você parou, e a tela de baixo funciona como em qualquer outro jogo.
- **Qualquer outro app.** A lista termina em **Outro app…**, que mostra seus apps instalados: qualquer um pode abrir o jogo, seja um port ou um emulador que o Tandem não conhece. Se o app diz que abre esse tipo de arquivo, ele recebe o jogo; se não, só abre, como um port que traz os próprios dados. A lista de um sistema em **Sistemas e emuladores** também termina nele.
- **Um comando de inicialização seu.** **Editar** › **Jogar** › **Inicialização própria** aceita uma linha `am start`, como no Pegasus, e abre o jogo com ela no lugar do emulador: `-n pacote/atividade`, `-a`, `-d`, `-t`, `-c`, `-f` e extras (`--es`, `--ez`, `--ei`, `--el`, `--ef`, `--eu`, `--esa`); colar com `adb shell am start` na frente não tem problema. `{file.uri}`, `{file.path}` e os outros [modelos](platforms.md) colocam o jogo. Um jogo que é só uma linha dessas, tipo um título de 3DS instalado dentro do Azahar depois que a ROM sumiu, entra por <kbd>Y</kbd> no sistema › **Mais** › **Adicionar um jogo por comando de inicialização**: um nome e a linha, salvos como `<name>.launch` na pasta do sistema (você também pode escrever esse arquivo). A linha é lida, nunca executada num shell; como um perfil do Cocoon, ela só define como a janela abre, nunca chega ao próprio Tandem nem a arquivos além do jogo, e o Tandem pergunta uma vez antes da primeira inicialização (e de novo se a linha mudar). Esvazie a linha para voltar ao emulador.

### As imagens nas telas

Um jogo tem imagens (capa, arte principal, logo, capturas de tela…), e cada tela mostra uma delas atrás do jogo. **Nas telas**, na seção **Arte** (onde <kbd>Y</kbd> no jogo › **Editar** já abre), mostra a **Tela superior** e a **Tela inferior** como vão ficar, cada uma com a imagem que mostra e quem a escolheu:

- **Escolha do Tandem**, com a marca do Pip: o Tandem escolhe a imagem mais nítida que cabe naquela tela (veja abaixo). Todo jogo começa assim.
- **Sua escolha**, com um alfinete: você escolheu, e ela fica até você escolher de novo.

<kbd>A</kbd> em uma tela abre a página dela.

![A página da tela superior de Coral Quest: a tela grande mostrando a arte principal (Escolha do Tandem, 1920×1080 da pasta de arte), depois Toda a arte: Deixar o Tandem escolher marcado e cada imagem em um bloco com tipo, tamanho e origem.](../../../../site/assets/screenshots/guide/game-edit-screen-art.webp "A página de uma tela")

- No alto, aquela tela grande, recortada como ela é de verdade (a inferior mostra uma imagem pequena demais para preenchê-la inteira e menor, sobre um desfoque dela mesma). Ela mostra a imagem destacada enquanto você se move, com **Prévia** e o que o <kbd>A</kbd> vai fazer.
- **Deixar o Tandem escolher** vem primeiro, mostrando a imagem que o Tandem escolheria. Fica marcado enquanto o Tandem escolhe; <kbd>A</kbd> devolve a tela a ele.
- Depois, **Toda a arte**: tudo o que o jogo tem, dos detalhes e de todas as pastas de arte (várias versões de um mesmo tipo também), cada uma com o tipo (Arte principal, Banner, Fanart, Tela de título, Captura de tela, Capa, Scan da caixa, Logo, Sua imagem), o tamanho em pixels e a origem (SteamGridDB, ScreenScraper, LaunchBox, IGDB, libretro, Steam, **Seu arquivo**, **Baixada** por um Tandem antigo, ou **Pasta de arte** para imagens que você ou outro frontend colocou lá). A que está na tela fica marcada, com **Escolha do Tandem** ou **Sua escolha**; a marca do Pip fica na que o Tandem escolheria. Um tamanho em laranja é pequeno demais para preencher a tela inferior. As que conseguem preencher uma tela vêm primeiro, da maior para a menor.
- <kbd>A</kbd> em uma imagem a mostra nesta tela na hora. Desfazer volta ao que estava. Para as duas telas, escolha em cada uma.
- <kbd>R2</kbd> em uma imagem é **Ajustar**: escolha que parte dela esta tela mostra. A outra tela traz a imagem inteira com uma moldura em volta dessa parte, e esta mostra o resultado na hora. O direcional ou o analógico movem a moldura, <kbd>L1</kbd> / <kbd>R1</kbd> afastam e aproximam (com uma paradinha onde a imagem preenche a tela na medida), e com o dedo você arrasta e faz pinça em qualquer uma das telas. <kbd>A</kbd> mantém, <kbd>Y</kbd> volta para **Automático** e <kbd>B</kbd> deixa como estava. Cada imagem lembra o ajuste dela em cada tela.
- **Conseguir mais arte**: **Buscar arte** (como acima), **Escolher entre as fontes** (o que SteamGridDB, ScreenScraper, IGDB e LaunchBox têm, conforme você os configurou), **Configurar SteamGridDB** enquanto ele não tem chave (uma chave gratuita traz artes principais grandes, logos e capas altas de Switch) e **Adicionar de um arquivo**: uma imagem do portátil, guardada em `ROMs/tandem/art/games/<system>/` e mostrada nesta tela. O Tandem também mostra qualquer imagem que você colocar em `ROMs/downloaded_media/<system>/fanart/` (com o nome do arquivo do jogo).

Mudar uma imagem na página dela (uma arte principal nova, por exemplo) aparece na hora em todo lugar: nos blocos, nas telas daqui e no início ao fundo. A arte principal que você escolhe é a que as duas telas mostram, menos uma com **Sua escolha**, que a mantém. A página da arte avisa e oferece **Usar também na tela superior** (ou na inferior).

**Como o Tandem escolhe.** Na tela superior, a arte principal do jogo lidera (arte principal ou fanart), depois uma tela de título, uma captura de tela e a capa, cada uma contando quanto dela um recorte 16:9 mantém e quão nítida fica. A tela inferior é quase quadrada e fica perto dos olhos, então é mais exigente com o tamanho: uma arte principal grande (a de 3840 × 1240 do SteamGridDB, guardada em 2560 × 827) ainda lidera ali, recortada na parte com mais coisa, mas uma imagem que precisaria ser ampliada mais de 1,5× seria mostrada pequena, então só conta por quanto da tela preenche. Um banner pequeno de 1920 × 620 vira uma faixa fina, então uma captura ou tela de título que preenche a tela ganha; entre imagens do mesmo tipo, a maior sempre ganha. A sua escolha pula tudo isso.

**Detalhes.**

- <kbd>A</kbd> em um campo digita um valor novo e o **trava**, para a busca não mexer.
- <kbd>X</kbd> trava ou destrava um campo.
- Limpar um campo o devolve à busca.
- A **Nota** vai até 5 (4,5, por exemplo).
- **Redefinir e excluir › Redefinir detalhes** (segure <kbd>A</kbd>) limpa todos os campos que você ou uma busca preencheu e os destrava, prontos para um novo **Buscar arte**. Desfazer os traz de volta.

Algumas coisas de cada jogo também ficam nas seções:

| Linha | O que faz |
| --- | --- |
| App companheiro (**Jogar**) | Um app Android (um guia, um mapa, um tocador de música) iniciado na tela inferior junto com o jogo, no lugar do companheiro do Tandem. **Fechar junto com o jogo** o fecha quando você volta ao Tandem (precisa de acesso ao dispositivo), ou o deixa rodando. |
| Conquistas (**Detalhes**) | O jogo do RetroAchievements ao qual este está ligado. A página lista os jogos mais próximos do RetroAchievements quando você está conectado, **Digitar ID** recebe o número do endereço da página do jogo, e **Sem conquistas** as desliga para esse jogo. **Automático** volta à correspondência do próprio Tandem por arquivo e título. |
| Manual (**Detalhes**) | O manual ou guia do jogo: o achado pelo nome em `ROMs/manuals`, ou um arquivo que você escolhe (**Escolher arquivo**), que é copiado e lembrado para esse jogo. **Ler** o abre. Veja [Manuais e guias](#manuals-and-guides). |
| Tamanho e posição do logo (**Arte**) | O **Tamanho** do logo (50–150%), a **Posição** (Auto, Esquerda, Centro, Direita, Topo ou Base) e um ajuste fino em cada direção, cada um mudado com <kbd>◀</kbd> / <kbd>▶</kbd>, sobre a arte do jogo. A outra tela e a miniatura à esquerda mostram cada mudança enquanto você a faz. |

Um app companheiro só começa com duas telas, quando o jogo começa na tela superior e o sistema dele não deixa a tela inferior para o emulador. A tela inferior mostra um selinho em um jogo que tem um.

Tudo isso fica nos detalhes do jogo, então acompanha o jogo entre subpastas e faz parte de todo backup.

## Status do jogo

Acompanhe em que ponto você está em cada jogo. <kbd>Y</kbd> › **Status** define um, e **Sem status** o limpa:

| Status | Significa |
| --- | --- |
| Na fila | Para jogar um dia |
| Jogando | Em andamento |
| Zerado | Viu os créditos |
| Completo | Tudo feito, 100% |
| Na gaveta | Deixado de lado por enquanto |
| Sem fim | Não tem final, jogado por diversão |

Um jogo na fila, ou sem status, vira **Jogando** sozinho depois de uma sessão de dez minutos ou mais; nada mais muda por conta própria. A primeira vez que um jogo é zerado fica registrada, mesmo que você volte para Jogando em uma segunda partida.

O status aparece na outra tela junto com o jogo, ao lado do tempo de jogo comparado à estimativa do HowLongToBeat (quando uma busca a trouxe) e do progresso no RetroAchievements. **Jogando**, **Na fila** e **Zerado** são coleções que você pode colocar na grade de ícones, e pastas inteligentes podem filtrar por status.

### Seus próprios status

**Novo status**, no fim da lista, cria um só seu: um nome (até 24 caracteres), um ícone e uma cor. <kbd>Start</kbd> salva e já coloca no jogo. Você pode ter doze. Em **Editar status** você muda ou exclui; o Tandem pergunta uma vez e diz quantos jogos vão ficar sem status.

Eles aparecem onde os outros aparecem: no jogo, na busca, nas pastas inteligentes, nas coleções e no Diário. Não contam como zerados nem como na fila, e o Tandem nunca muda um por conta própria.

### Conquistas

![A página de Conquistas: a imagem de Coral Quest na tela inteira com o nome, 12 de 30 e a próxima.](../../../../site/assets/screenshots/guide/achievements.webp "Conquistas")
![A tela de baixo das Conquistas: os jogos em uma lista, Coral Quest em destaque, cada um com quantas você tem e uma linha fina de progresso.](../../../../site/assets/screenshots/guide/achievements-bottom.webp "Os jogos na tela de baixo")

**Conquistas** reúne o que há para conquistar nos seus jogos no RetroAchievements e na Steam. A tela de baixo lista os jogos; a de cima mostra o jogo em que você está: quantas você tem e qual é a próxima. Em um portátil de uma tela só, as duas ficam lado a lado.

- <kbd>A</kbd> abre um jogo. A lista tem **Mais perto** (o que falta, começando pelas que mais jogadores têm), **Todas**, **Dá para perder** e **Conquistada**; <kbd>L1</kbd> e <kbd>R1</kbd> passam de uma para outra. A tela de cima mostra a conquista em que você está: como conseguir, quantos jogadores têm e os pontos. **Dá para perder** é o que o RetroAchievements marca assim, e nada mais.
- <kbd>A</kbd> em uma conquista do RetroAchievements mostra o que outros jogadores dizem. <kbd>X</kbd> abre o jogo.
- <kbd>Y</kbd> sobre os jogos tem **Ordenar por** (último jogado, mais conquistas, mais perto do fim ou últimas conquistas) e **Jogos zerados**, que abre esses jogos no Diário. **Origem** deixa na página só o RetroAchievements ou a Steam, quando você tem os dois.
- <kbd>Y</kbd> › **Mudar layout** tem três. **Lista** é o de cima. **Mural** mostra todos os emblemas do jogo na tela de cima, primeiro e em cores os que você conquistou. Em uma tela pequena, os emblemas são a página, e <kbd>L1</kbd> <kbd>R1</kbd> vão de um jogo a outro. **Últimas** mostra o que você conquistou dia a dia, em todos os seus jogos.
- <kbd>Y</kbd> dentro de um jogo tem outra ordem para a lista, os seus pontos, **Consultar de novo** e **Dias**, que abre o Diário no dia da conquista.
- <kbd>Y</kbd> › **Contas** tem as suas contas do RetroAchievements e da Steam (<kbd>A</kbd> entra na conta ou consulta de novo) e tudo o que você conquistou nos últimos 30 dias.

Os emblemas ficam no dispositivo depois de vistos (48 MB no máximo), então a página aparece completa mesmo sem rede. Uma conquista que o jogo esconde aparece como **Conquista secreta** até você conseguir; <kbd>Y</kbd> › **Secretas** mostra os nomes. Quando você volta de um jogo, o Tandem conta o que você conquistou. A mesma lista abre com <kbd>Y</kbd> › **Conquistas** em um jogo.

### RetroAchievements

Entre com o seu nome de usuário do RetroAchievements e a chave da API Web em **Configurações › Biblioteca e arte › Contas › RetroAchievements** (em retroachievements.org: **Settings › Keys**). Cada jogo é ligado ao conjunto do RetroAchievements na primeira vez que você o destaca:

- **Pelo hash do arquivo**, calculado no portátil como o RetroAchievements faz: para cartuchos e DS, e para discos: PlayStation, PlayStation 2 e PSP (os arquivos de boot), Sega CD e Saturn (o cabeçalho do disco) e PC Engine CD (o programa de boot), a partir de imagens `.cue`/`.bin`, `.iso`, `.img` e `.cso`. Um jogo de vários discos é reconhecido pelo disco 1. Imagens CHD, PBP e de Dreamcast ainda não são lidas; esses jogos são reconhecidos pelo título.
- **Senão, pelo título.** **Editar › Detalhes › Conquistas** escolhe outro conjunto na mão, ou nenhum.

Depois:

- **A tela inferior** mostra o seu progresso sob o tempo de jogo do jogo destacado.
- **<kbd>Y</kbd> › Conquistas** no jogo lista o conjunto inteiro: quantas você tem e os seus pontos (e quantas em hardcore e softcore), depois cada conquista com a insígnia (cinza enquanto bloqueada), a descrição, os pontos, a raridade (a parcela dos jogadores do jogo que a têm), quando você a ganhou e em qual modo, e um selo **Perdíveis** nas que dá para perder de vez. A outra tela mostra a destacada com a descrição inteira.

  | Botão | O que faz |
  | --- | --- |
  | <kbd>L1</kbd> / <kbd>R1</kbd> | Filtro: Todas, Bloqueadas, Desbloqueadas, Perdíveis (com quantas há em cada) |
  | <kbd>Y</kbd> | Ordem: a do conjunto, mais raras primeiro, mais pontos primeiro |
  | <kbd>A</kbd> | Dicas: comentários de jogadores sobre essa conquista, do RetroAchievements |
  | <kbd>X</kbd> | Consultar o RetroAchievements de novo |
  | <kbd>B</kbd> | Voltar das dicas e depois fechar |

  As dicas são baixadas quando você aperta <kbd>A</kbd>, e só então. Elas podem entregar o jogo, então ficam borradas até você apertar <kbd>A</kbd> de novo (ou tocar em uma); **Mais** (ou <kbd>X</kbd>) carrega as próximas. O filtro e a ordem ficam como você deixou até o Tandem fechar.
- **Enquanto você joga** (estilos Arte do jogo e Companheiro do Tandem na tela inferior), um selo **Conquistas** abre o conjunto sob o jogo: primeiro as que faltam, com **Bloqueadas**, **Perdíveis** e **Todas** para tocar. Toque em uma conquista para abrir a descrição e as dicas dos jogadores; esse toque é a única coisa que as baixa, e elas ficam borradas até você tocar nelas. O controle fica com o jogo. A página mostra o que foi guardado da última consulta; **Consultar de novo** pergunta ao RetroAchievements outra vez. Fora isso, nada é consultado enquanto você joga.

A lista fica no portátil depois de baixada, então abre na hora e no modo privado; **Sair** a apaga. Jogos ocultos nunca são reconhecidos, listados nem consultados. O que o RetroAchievements recebe está em [Privacidade](privacy.md#what-is-sent-and-to-whom).

### Conquistas da Steam

Um jogo da Steam (um atalho `.steam`, veja [Jogos de Windows e Steam](#windows-and-steam-games)) pode mostrar as conquistas da Steam, como o RetroAchievements faz com jogos de console. Configure em **Configurações › Biblioteca e arte › Contas › Steam**:

1. **Chave API da Steam**: a sua própria chave, de [steamcommunity.com/dev/apikey](https://steamcommunity.com/dev/apikey) (qualquer nome de domínio serve). Ela fica neste dispositivo, fora dos backups do Android, e só vai para a Steam.
2. **Conta da Steam**: o seu SteamID64, o endereço do perfil (`steamcommunity.com/profiles/…` ou `…/id/name`) ou o nome do perfil, que o Tandem resolve pela Steam. Ao entrar, cada jogo da Steam é consultado uma vez.
3. **Buscar conquistas** pergunta à Steam sobre todos os jogos da Steam de novo. Fora isso, um jogo é consultado quando você o destaca (no máximo a cada dez minutos) e quando volta de jogá-lo (na hora, ou depois que passarem dois minutos da última consulta). **Sair** esquece a chave, a conta e tudo o que foi baixado com elas.

> [!IMPORTANT]
> Os seus **Detalhes dos jogos** precisam estar como **Público** nas configurações de privacidade do perfil da Steam, senão a Steam se recusa a dizer o que você desbloqueou.

Depois:

- **A tela inferior** mostra um selo **Steam**, quantas você desbloqueou e as últimas desbloqueadas com as próximas a conseguir em cinza, sob o tempo de jogo.
- **<kbd>Y</kbd> › Conquistas** no jogo lista todas: o ícone (cinza enquanto bloqueada), o nome, a descrição (uma conquista oculta avisa isso até você desbloqueá-la), quando você desbloqueou e a raridade, como a parcela de jogadores que a têm. <kbd>A</kbd> diz a descrição; <kbd>X</kbd> consulta a Steam de novo.
- **Conquistas** tem os seus jogos da Steam ao lado dos do RetroAchievements, e <kbd>Y</kbd> › **Contas** tem a sua conta da Steam.
- **Quando você volta** de um jogo da Steam, o Tandem o consulta em segundo plano e o Pip conta o que você desbloqueou: uma mensagem por conquista, com o ícone e a raridade, para as três primeiras, e depois uma para o resto. Nada é dito na primeira vez que um jogo é consultado, então entrar com cem conquistas já ganhas não faz barulho.

Um jogo da Steam transmitido ([um arquivo `.moonlight`](streaming.md#a-tile-for-each-streamed-game)) participa quando o arquivo tem uma linha `[steam] <app id>`. Jogos ocultos nunca são consultados, e nada é enviado no modo privado. O que a Steam recebe está em [Privacidade](privacy.md#what-is-sent-and-to-whom).

## Sua nota

<kbd>Y</kbd> › **Sua nota** dá ao jogo de meia estrela a cinco. <kbd>◀</kbd> <kbd>▶</kbd> andam de meia em meia, ou deslize o dedo sobre as estrelas. <kbd>A</kbd> salva, <kbd>X</kbd> limpa e <kbd>B</kbd> deixa como estava. No Diário, <kbd>Y</kbd> › **Dar nota** dá nota ao jogo destacado.

Ela é só sua: a busca de dados nunca mexe nela, e a nota baixada continua no lugar dela. Ordene e filtre por ela, use nas pastas inteligentes e veja os melhores em **Suas melhores notas**, no Diário.

Seus status e notas ficam no portátil e nos seus [backups](#back-up-and-restore). Nunca vão no seu cartão do Esbarrão nem no Discord.

## Tempo de jogo

O Tandem registra quanto você joga cada jogo, do momento em que o inicia até voltar à tela.

Para cada jogo você tem o tempo total jogado, quantas vezes o iniciou e quando jogou pela última vez. A tela inferior mostra isso, e as pastas mostram o total de tudo o que há dentro. Para limpar o histórico de um jogo, <kbd>Y</kbd> › **Editar** › **Redefinir e excluir** › **Redefinir histórico de jogo**. O **Diário** guarda cada dia jogado como uma página, com as suas notas.

> [!NOTE]
> Uma sessão com menos de dez segundos é tratada como um começo em falso e não conta (o jogo ainda assim vira o último jogado, então aparece em Continuar), e uma única sessão conta no máximo seis horas, caso o dispositivo tenha dormido com um jogo aberto.

### Até onde você foi

**Tempo de jogo**, no menu <kbd>Y</kbd> de um jogo, é uma página para um só jogo: quando você jogou, por quanto tempo e até onde foi. O RetroAchievements e a duração normal do jogo dizem isso quando podem. **Progresso** é a sua própria marca: um capítulo ou as suas palavras.

**Duração** e **Tempo restante**, na busca, acham jogos por quanto duram ou quanto falta: **Uma noite**, **Um fim de semana**, **Algumas semanas** ou **Longo**. **Buscar as durações** pede as que faltam.

### O Diário

![O Diário na tela de cima: esta semana, 6 h 20 min, 2 h 10 min a mais que na semana passada, os quatro jogos com os tempos, e os dias como uma faixa com a arte dos jogos.](../../../../site/assets/screenshots/guide/journal.webp "O Diário")
![A tela de baixo do Diário: quinta-feira, 24 de dezembro, 1 h 20 min, as três sessões com os horários, e o botão para adicionar uma nota.](../../../../site/assets/screenshots/guide/journal-bottom.webp "O dia destacado")

O **Diário** tem cada vez que você jogou e quanto isso soma. Ele abre pela barra do sistema ou por <kbd>Start</kbd> › **Ferramentas** › **Diário**, e o selo **★ Estatísticas** na barra superior, quando ativado, abre no ano. A tela de cima tem uma semana, um mês ou um ano; a outra, o dia em que você está. Com uma tela só, elas dividem o espaço.

- <kbd>L1</kbd> e <kbd>R1</kbd> alternam entre **Semana**, **Mês** e **Ano**.
- O direcional vai de um dia a outro, e no ano, de um mês a outro. Depois da borda vem a semana, o mês ou o ano anterior.
- Na semana, cada sessão tem a largura do tempo que durou. No mês, um dia leva a capa do jogo que você mais jogou, e no ano, um mês leva a arte dele.
- <kbd>A</kbd> entra no dia: as sessões, as suas notas, o que você conquistou e as capturas que fez. Ali <kbd>A</kbd> abre o jogo ou escreve a nota, e <kbd>X</kbd> abre as conquistas do jogo.
- Toque em um jogo ao lado do total para ficar só com ele. <kbd>B</kbd> traz os outros de volta.

<kbd>Y</kbd> (**Mais**) tem **Nota**, **Nota do jogo**, **Dar nota** e **Só este jogo**, as listas **Desde sempre** (com o tempo de jogo importado), **Por sistema** e **Por status**, e depois **Mudar layout**, **Salvar imagem**, **Exportar estatísticas** e **Limpar todas as sessões**. **Mudar layout** desenha a semana, o mês ou o ano de um de três jeitos. **Arte** mostra o que você jogou com a arte de cada jogo. **Morros** tem um morro para cada jogo, o mais jogado mais alto. **Registro** mostra o seu tempo em barras, acima dos ícones dos seus jogos. **Salvar imagem** deixa a semana, o mês ou o ano em `ROMs/screenshots`, para a Galeria.

**Mudar layout** também tem em que o Diário abre (no começo, o mês), se ele compara com o período anterior, o dia em que a semana começa, se um dia do mês mostra o jogo principal ou todos, e um lápis nos dias com nota.

![Dezembro no Diário como um calendário em que os dias jogados levam a capa dos jogos.](../../../../site/assets/screenshots/guide/journal-month.webp "O mês")

No **Registro**, <kbd>◀</kbd> <kbd>▶</kbd> passam pelas barras, e <kbd>A</kbd> abre um dia hora a hora. <kbd>▼</kbd> desce para os jogos: o que estiver marcado mostra o tempo dele no período que você está vendo, quantas vezes você jogou, a média, e a primeira e a última vez. <kbd>X</kbd> ordena por mais tempo, mais vezes ou mais tempo seguido. Ali, <kbd>L1</kbd> e <kbd>R1</kbd> também têm **Dia** e **Desde sempre**.

![O Registro na tela de cima: Coral Quest com o tempo desta semana, as vezes jogadas, a média e a primeira e a última vez, sobre uma barra por dia com a sua parte em cor.](../../../../site/assets/screenshots/guide/journal-log.webp "O Registro")
![A tela de baixo do Registro: os jogos com mais tempo, quatro ícones com o tempo embaixo e Coral Quest em destaque.](../../../../site/assets/screenshots/guide/journal-log-bottom.webp "Os jogos, por mais tempo")

**Por status** lista os seus jogos: Jogando, Na fila, Zerados (os completos também), Na gaveta, Sem fim e os seus próprios status, e **Suas melhores notas** assim que você dá nota a um jogo. <kbd>A</kbd> em um deles lista os jogos dele, e <kbd>A</kbd> ali inicia o jogo. **Jogados, sem status** passa pelos jogos jogados que não têm status, um de cada vez, do mais jogado ao menos.

**Exportar estatísticas** (**Configurações › Tandem › Seus dados**) grava o tempo de jogo, o número de partidas e a última vez jogado de cada jogo em `ROMs/tandem/play-stats.csv`.

### Editar sessões

Conserte uma sessão que ficou longa demais ou una duas metades de uma mesma noite. As sessões ficam no **Diário**, no dia em que começaram. Ali, <kbd>Y</kbd> › **Só este jogo** deixa só os dias de um jogo. <kbd>Y</kbd> em um jogo › **Editar** › **Organizar** › **Sessões de jogo…** abre o Diário nesse jogo.

<kbd>Y</kbd> em uma sessão › **Editar esta sessão** abre o menu dela:

| Opção | O que faz |
| --- | --- |
| Editar duração | <kbd>◀</kbd> / <kbd>▶</kbd> muda de um em um minuto, <kbd>L1</kbd> / <kbd>R1</kbd> de dez em dez. De um minuto a 24 horas. |
| Mudar data e hora | <kbd>◀</kbd> / <kbd>▶</kbd> move o dia em um, ou a hora em um minuto; <kbd>L1</kbd> / <kbd>R1</kbd> em uma semana ou uma hora. Uma sessão não pode terminar no futuro. |
| Unir com a próxima | Aparece quando a próxima sessão é do mesmo jogo e começa até 10 minutos depois do fim desta. As duas viram uma, com as durações somadas. |
| Excluir | Remove a sessão. Segure <kbd>A</kbd> até o anel completar. |

**Limpar todas as sessões**, no menu <kbd>Y</kbd> do Diário, remove todas as sessões: segure **Limpar** na janela até o anel completar. **Exportar estatísticas** também fica ali.

> [!WARNING]
> Excluir e limpar sessões não pode ser desfeito.

Depois de qualquer mudança, o tempo de jogo, o número de partidas e a última vez jogado do jogo são recalculados a partir das sessões, e o Diário acompanha.

<details>
<summary>Tempo importado, notas do Diário, jogos excluídos e ocultos</summary>

- O tempo de jogo importado de outro frontend não tem sessões, então não pode ser editado aqui e fica como estava; **Redefinir histórico de jogo** o limpa. O Diário então mostra os dois: o tempo em sessões e o tempo no total.
- As notas do Diário acompanham a sessão, são juntadas quando duas sessões se unem e somem quando uma sessão é excluída.
- Sessões de um jogo que você excluiu com **Manter estatísticas, status e nota** continuam na lista com o título antigo, com a capa guardada quando houver.
- Sessões de jogos ocultos só aparecem enquanto os jogos ocultos estão à mostra, e no modo privado só enquanto estão revelados.

</details>

## Excluir um jogo

Libere espaço do sofá: <kbd>Y</kbd> em um jogo › **Editar** › **Redefinir e excluir** › **Excluir jogo…** o remove do armazenamento e do Tandem. Antes de qualquer coisa sumir, uma janela lista exatamente o que será removido, com os tamanhos:

- **Os arquivos do jogo,** com todas as partes (abaixo).
- **A arte baixada dele** (ligado por padrão): toda imagem e vídeo com o nome do jogo em `ROMs/downloaded_media/<system>/<kind>/`. Se outro jogo do mesmo sistema tiver o mesmo nome de arquivo, ele mostra a mesma arte, então a arte fica.
- **O registro do próprio Tandem**: detalhes, favorito, lugar na sua lista, bloco na grade do início, coleções e a memória de pasta oculta. **Manter estatísticas, status e nota** (ligado para os jogos que estão na Loja, desligado para os outros) guarda o tempo de jogo, as sessões, as notas do Diário, o status e a sua nota para o Diário.
- **Os saves ficam no emulador.** O Tandem não sabe onde cada emulador os guarda, então nunca mexe neles.

Segure **Excluir** (<kbd>A</kbd>, ou o dedo) até o anel completar; soltar antes cancela. Uma mensagem diz quanto espaço foi liberado.

> [!CAUTION]
> Excluir um jogo não pode ser desfeito.

Alguns jogos não estão de fato na sua pasta de jogos:

- **Jogos de PC** (`.pcgame`, `.desktop`, `.steam` e atalhos parecidos para GameNative, Winlator ou Steam pelo DroidDeck), arquivos `.dpt` de **Vita** e arquivos `.ps3` de title id de **PS3** são só atalhos. Excluir um remove o atalho; o jogo continua instalado no app dele, então desinstale por lá para liberar o espaço.
- **Jogos Android** mostram **Desinstalar app…** no lugar, que abre a tela de desinstalação do próprio Android. Depois que o app some, o Tandem o esquece.

<details>
<summary>Jogos de vários arquivos, e o que o Tandem nunca apaga</summary>

**Jogos de vários arquivos levam as partes junto:** um `.cue` leva as faixas `.bin`, um `.gdi` as faixas, uma playlist `.m3u` os discos (e as faixas deles), um [jogo de vários discos](#multi-disc-games) sem playlist todos os discos, um `.ccd` o `.img` e o `.sub`, um `.mds` o `.mdf`, e um jogo em pasta (uma pasta `Game.ps3` de PS3, por exemplo) tudo o que há dentro. Uma parte que outra playlist ou cue sheet da mesma pasta ainda usa fica, e a janela avisa.

**Segurança.** O Tandem só apaga dentro da pasta ROMs, das pastas que você adicionou em Sistemas e da `downloaded_media`. Ele confere onde cada arquivo está de verdade e se recusa quando um arquivo ou um link dentro de um jogo aponta para outro lugar. Nunca apaga a pasta inteira de um sistema, nem uma pasta com outros jogos. Um jogo em execução precisa ser fechado antes (a janela oferece fechá-lo). Um jogo oculto pode ser excluído enquanto os jogos ocultos estão à mostra; no modo privado, o nome dele nunca aparece em uma mensagem, e nada sobre ele é registrado em log.

</details>

## Arquivar um jogo

<kbd>Y</kbd> em um jogo › **Editar** › **Redefinir e excluir** › **Arquivar…** exclui os arquivos para liberar espaço e mantém o lugar: o bloco fica onde está, em cinza e com uma caixinha, com as imagens, o status, o tempo de jogo e as pastas. <kbd>A</kbd> nele é **Trazer de volta**.

![A tela de edição de Coral Quest em Redefinir e excluir: Redefinir detalhes, Redefinir histórico de jogo com 14 h ao lado, Arquivar… destacado, que apaga os arquivos e mantém o lugar, e Excluir jogo….](../../../../site/assets/screenshots/guide/archive.webp "Arquivar, em Redefinir e excluir")

- **Com seus jogos no seu PC,** o Tandem lê a cópia do PC do começo ao fim e a compara com os arquivos do jogo. Leva mais ou menos o tempo de baixá-lo. O jogo só sai se cada byte for igual. Se o PC parar de responder, um arquivo mudar ou algo for diferente, o jogo fica e o Tandem diz por quê. **Trazer de volta** baixa o jogo de novo.
- **Sem um PC,** o Tandem pergunta se você tem sua própria cópia, e você segura **Arquivar**. Sem ela, o jogo se perde para sempre. Para trazer o jogo de volta, copie o arquivo para a mesma pasta. Se ele tiver outro nome, o Tandem pergunta se é esse e devolve o nome antigo.

Os saves nunca são tocados. **Próximo jogo** e as outras sugestões deixam de fora os jogos arquivados. **Remover do Tandem…**, no menu <kbd>Y</kbd> do jogo, o esquece de vez. Jogos Android, atalhos e jogos que são uma pasta inteira não podem ser arquivados.

> [!CAUTION]
> Se um app de sincronização mantém iguais a sua pasta de jogos e a do PC, ele pode apagar também a cópia do PC quando um jogo sai daqui.

## Onde ficam os seus dados

O Tandem guarda tudo o que sabe em arquivos JSON simples no armazenamento privado do app.

> [!WARNING]
> Desinstalar o Tandem apaga esses arquivos. [Faça um backup](#back-up-and-restore) antes para mantê-los.

<details>
<summary>Os arquivos, um por um</summary>

- `library.json`: o que ele sabe sobre cada jogo: título, descrição, gêneros, desenvolvedora, distribuidora, ano, jogadores, nota, favorito, oculto, emulador escolhido, caminhos de arte e histórico de jogo.
- `settings.json`: as suas configurações, incluindo o visual, as pastas ocultas e a vigia de pastas.
- `icon-grid.json` (grade do início e pastas), `home.json` (dock e configurações do início), `widgets.json`, `tools.json` (os layouts das ferramentas), `playnext.json` (a sua lista do Próximo jogo), `sessions.json` (sessões de jogo), `journal.json`, `own.json` (seus status e notas), `extras.json`, `systems.json` (emuladores escolhidos, pastas de sistema e as pastas de jogos que você adicionou), `app-prefs.json` (as suas escolhas para apps Android, veja [Apps Android](apps.md)), `controllers.json`, `scraping.json` e `manual-pages.json` (a página em que cada manual parou).

</details>

## Backup e restauração

Salve favoritos, tempo de jogo, layout e configurações em uma pasta que você pode copiar para qualquer lugar, e traga tudo de volta depois.

**Fazer backup.** **Configurações › Tandem › Seus dados › Fazer backup** salva um backup novo em `ROMs/tandem/backup/<date_time>/`; os antigos ficam. Você escolhe o que entra, em quatro cartões que o <kbd>A</kbd> marca ou desmarca:

| Parte | Guarda |
|---|---|
| Dados dos jogos | Favoritos, detalhes, status, suas notas, tempo de jogo, sessões de jogo, diário, pastas ocultas, correspondências do RetroAchievements |
| Aparência | Tema, cores, papéis de parede, sons, animações, seus setups salvos |
| Layout e pastas | Grade de ícones, pastas, dock, widgets |
| Sistemas e emuladores | Emuladores escolhidos, pastas de sistema, escolhas de apps (tela, nome, ícone), controles, o Monitor e seus botões, configurações de busca |

> [!NOTE]
> Chaves e logins das fontes de busca e a sua chave do RetroAchievements ficam de fora, a menos que você ative **Chaves de contas e logins**. A pasta de backup fica no armazenamento compartilhado, onde outros apps com acesso ao armazenamento podem lê-la.

**Restaurar.** **Restaurar** lista os backups, do mais novo ao mais antigo, com um resumo como "1.204 jogos · 38 blocos · 6 pastas · há 2 dias", e se cada um foi feito na mão ou automaticamente.

1. Escolha um backup.
2. Marque as partes a restaurar (uma parte desmarcada mantém o que está no dispositivo agora).
3. Confirme. As telas se atualizam na hora.

<kbd>X</kbd> apaga o backup destacado.

<details>
<summary>Backups automáticos, o que um backup guarda e backups antigos</summary>

- **Backups automáticos.** O Tandem salva um antes de uma restauração, antes de **Importar configuração do Cocoon** e antes de **Redefinir aparência**. Ele mantém os cinco últimos automáticos; os que você mesmo faz ficam até você apagar.
- **O que há dentro.** Cada backup é uma pasta com os arquivos [acima](#where-your-data-lives) mais um `manifest.json` listando o conteúdo, as contagens (jogos, blocos, pastas, widgets, sessões) e a versão do Tandem.
- **Cada parte é restaurada por si:** se uma não puder ser lida, as outras voltam mesmo assim, e a mensagem diz qual falhou. Restaurar nunca desliga o modo privado, e as chaves que já estão no dispositivo ficam quando o backup não tem nenhuma. Se um setup salvo não puder ser lido, talvez por ser de um Tandem mais novo, só ele fica de fora, e a mensagem avisa.
- **Em outro portátil**, o que o Monitor mostra volta, mas os botões dele ficam como estão lá. Eles voltam no mesmo modelo, a não ser que o botão do backup ainda não funcione ali e o seu funcione.
- **Backups antigos.** Um backup feito por um Tandem antigo (`library.json` e `settings.json` direto em `ROMs/tandem/backup/`) aparece no fim da lista como **Backup antigo**.

</details>
