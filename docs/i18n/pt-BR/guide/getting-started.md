# Primeiros passos

Instale o Tandem, aponte para os seus jogos e responda a algumas perguntas na primeira abertura. Leva poucos minutos.

## O que você precisa

Quatro coisas, e só as três primeiras são obrigatórias.

- Um portátil Android com **Android 11 ou mais novo**. O Tandem foi pensado para aparelhos de duas telas, como o AYN Thor, e também funciona com uma tela só.
- Os seus jogos, em qualquer pasta do dispositivo ou de um cartão SD (veja [abaixo](#put-your-games-in-place)).
- Os emuladores que você quer usar, instalados e abertos uma vez. Os que o Tandem já conhece estão em [Sistemas e emuladores](platforms.md#what-comes-built-in).
- Opcional: o [Shizuku](https://shizuku.rikka.app/), se você quer [retomar](resume.md) os jogos de onde parou.

> [!NOTE]
> O Tandem não vem com jogos, arquivos de BIOS nem emuladores. Ele só busca um emulador quando você pede, direto de quem o faz, e só baixa jogos do seu próprio PC, se você conectar um.

## Instalar o app

- **GitHub Releases.** Baixe no portátil o `tandem-<version>.apk` mais novo na [página de lançamentos](https://github.com/ZahakJ/tandem/releases/latest) e abra-o. O Android pergunta uma vez se o navegador ou o gerenciador de arquivos pode instalar apps; permita.
- **Obtainium.** O [Obtainium](https://obtainium.imranr.dev/) instala apps direto do GitHub e os mantém atualizados. Toque em **Adicionar app**, cole `https://github.com/ZahakJ/tandem` e toque em **Adicionar**. Depois ele avisa quando sair um lançamento novo.

Todo APK lançado é assinado com a mesma chave, então a atualização se instala por cima da versão antiga e mantém os seus dados.

### Atualizações do app

Instalado pelo GitHub Releases, o Tandem se mantém em dia, e **nada é instalado sem você mandar**.

A cada poucas horas, com o Tandem aberto, ele pergunta ao GitHub o número do último lançamento (nada mais é enviado). Quando há um mais novo:

- uma mensagem avisa uma vez (**O Tandem 0.6.1 chegou · abra o Start para atualizar**), nunca por cima de um jogo;
- uma linha discreta **O Tandem 0.6.1 chegou** fica no painel do Start até você atualizar.

![O painel Start com uma linha avisando que saiu um novo Tandem.](../../../../site/assets/screenshots/guide/update-start-row.webp "Uma versão nova no painel do Start")

Para atualizar:

1. Aperte <kbd>A</kbd> nessa linha para ver o que vem: o salto da sua versão para a nova, o tamanho do download, o dia do lançamento e as notas. Se o lançamento tiver imagens, elas aparecem ao lado das notas: <kbd>L1</kbd> e <kbd>R1</kbd> (ou deslizar) passam por elas. <kbd>▲</kbd> <kbd>▼</kbd> rolam as notas.
2. Escolha **Atualizar** (ou **Agora não**).
3. O Tandem baixa o APK, confere e instala. Com o [acesso ao dispositivo](resume.md) ativado, instala na hora; senão, o Android pergunta uma vez se permite instalações pelo Tandem e depois pede confirmação.

O Tandem reinicia na versão nova com os seus dados como estavam.

**Verificar na mão.** Em **Configurações › Tandem › Atualizações**, <kbd>A</kbd> em **Atualizações** pergunta ao GitHub na hora e mostra a situação: *Atualizado*, *0.6.1 disponível* (<kbd>A</kbd> abre as notas e o Atualizar), o andamento do download ou o que deu errado.

![Configurações › Tandem › Atualizações: Atualizações destacado, com Verificar automaticamente e Novidades abaixo.](../../../../site/assets/screenshots/guide/about-updates.webp "Atualizações nas Configurações")

<details>
<summary>Como o download é conferido e como desligar a verificação automática</summary>

Antes de instalar, o Tandem confere o APK com o `SHA256SUMS` do lançamento e com a chave de assinatura do próprio Tandem, então só um lançamento verdadeiro é instalado.

Desative **Configurações › Tandem › Atualizações › Verificar automaticamente** e o Tandem nunca pergunta ao GitHub por conta própria: sem mensagem, sem linha no painel do Start, e ele só atualiza quando você aperta <kbd>A</kbd> em **Atualizações** e depois em **Atualizar**. O modo privado também pula a verificação automática.

Você também pode atualizar na mão: baixe o novo `tandem-<version>.apk` na [página de lançamentos](https://github.com/ZahakJ/tandem/releases/latest) e abra-o, ou deixe o [Obtainium](https://obtainium.imranr.dev/) fazer isso. Versões compiladas sem o atualizador não têm nada disso.

</details>

### Novidades depois de atualizar

Na primeira vez que você abre uma versão nova (0.14, 0.15, 0.16…), o Pip mostra o que ela trouxe: alguns slides na tela superior, cada um com a novidade rodando ao vivo em sistemas de exemplo e uma ou duas linhas sobre ela. A tela inferior lista os slides, com o atual aceso.

- <kbd>◀</kbd> <kbd>▶</kbd>, <kbd>L1</kbd> <kbd>R1</kbd> ou deslizar vão e voltam (em árabe, <kbd>◀</kbd> é o próximo slide); <kbd>A</kbd> é **Próximo** e, no último, **Bora jogar!**; <kbd>B</kbd> fecha. Um toque em um ponto ou em um nome na tela inferior vai direto até ele.
- Aparece uma vez por versão. Uma atualização só de correções (0.9.1, 0.9.2) não mostra nada novo; se você pular versões, vê só a que tem agora. Uma instalação nova não mostra (a primeira configuração é o seu passeio).
- **Configurações › Tandem › Atualizações › Novidades da …** (a sua versão) mostra de novo quando você quiser, e **Mostrar as novidades** (ao lado) desliga a exibição automática.
- Com **Reduzir animações** ativado, os slides trocam com um esmaecimento e as imagens ficam paradas.

## Coloque os seus jogos no lugar

Os seus jogos podem ficar onde estão. Você aponta o Tandem para a pasta durante a configuração, e ela pode ter qualquer nome e qualquer organização.

A organização comum é uma pasta por sistema, e os nomes são flexíveis (`n3ds`, `3DS`, `Nintendo 3DS` e `3DS ROMs` funcionam):

```text
Games/
├─ 3DS/           Nintendo 3DS
├─ nds/           Nintendo DS
├─ Switch/        Nintendo Switch
├─ GBA/           Game Boy Advance
└─ PlayStation 2/
```

Outras organizações também funcionam:

- **A pasta de um só sistema** (`Games/3DS`) sozinha.
- **Tudo misturado em uma pasta.** Um arquivo que só um sistema roda (`.3ds`, `.nsp`, `.gba`, `.sfc`…) é achado onde estiver. Imagens de disco e arquivos compactados (`.iso`, `.chd`, `.zip`…) precisam de uma pasta com o nome do sistema.
- **Subpastas** dentro da pasta de um sistema (por exemplo `3DS/RPG/`) aparecem no Tandem como pastas, até três níveis.

A lista completa de nomes e tipos de arquivo por sistema está em [Sistemas e emuladores](platforms.md#what-comes-built-in).

> [!TIP]
> Jogos em mais de um lugar, ou em um cartão SD? Adicione cada pasta em **Configurações › Biblioteca e arte › Pastas de jogos**. Os jogos entram nos mesmos sistemas. Veja [A sua pasta de jogos](library.md#your-own-games-folder).

<details>
<summary>A pasta ROMs e o que nunca é tratado como jogo</summary>

`ROMs`, na raiz do armazenamento interno (`/storage/emulated/0/ROMs`), é a pasta do próprio Tandem, onde ele guarda os dados. Ela também é sempre lida em busca de jogos, só na organização de uma pasta por sistema (`ROMs/3ds`, `ROMs/switch`…; arquivos soltos na própria `ROMs` não são jogos). Se você já usa o ES-DE ou o Cocoon, os seus jogos provavelmente já estão lá.

Pastas de atualizações, DLC, patches ou mods nunca são tratadas como jogos.

</details>

A arte é opcional. Se você já buscou arte com outro frontend, ela provavelmente está em `ROMs/downloaded_media/`, e o Tandem a usa como está; vindo do Cocoon, a primeira verificação também traz a arte para a qual as gamelists dele apontam. [Sua biblioteca](library.md#artwork) explica quais pastas são lidas, e [Buscar a arte](#get-artwork), abaixo, traz o resto.

## Primeira abertura

Uma faísca de luz se abre no nome do Tandem, com uma linha só embaixo: aperte <kbd>A</kbd> para começar. Ali, <kbd>◀</kbd> <kbd>▶</kbd> trocam o idioma nas duas telas de uma vez.

Depois ele faz uma pergunta por vez: na tela de baixo quando há duas, ou ao lado do seu início quando há uma. Você só vê as que o seu portátil precisa.

- <kbd>A</kbd> escolhe a resposta destacada, <kbd>B</kbd> volta uma pergunta.
- **Agora não**, ou <kbd>Y</kbd> onde ele aparece, segue sem resposta.
- <kbd>Start</kbd> deixa o resto para depois. **Terminar a configuração**, no painel do Start, continua dali. Se o Tandem for fechado no meio, ele abre de novo na mesma pergunta.

### As perguntas

1. **Permitir que o Tandem leia os seus jogos?** O Android abre **Acesso a todos os arquivos**: ative o Tandem e aperte <kbd>B</kbd> para voltar.
2. **Usar a pasta ROMs para os seus jogos?** O Android mostra a pasta: toque em **Usar esta pasta** e depois em **Permitir**. **Escolher outra**, se os seus jogos estão em outro lugar. Alguns emuladores (como Eden, Cemu e melonDS) só abrem jogos compartilhados assim.
3. **Trazer a sua tela inicial do Cocoon?** Só quando o Tandem encontra um backup do Cocoon. Traz o layout, o tema e o dock, e dá para desfazer nas Configurações.
4. **Escolha o layout e o tema**: Grade, Prateleiras, Órbita ou Minimalista, e seis temas. O seu próprio início muda enquanto você se move, e <kbd>A</kbd> fica com ele. **Configurações › Do seu jeito** tem todos os outros.
5. **Baixar capas para os seus jogos?** Cerca de 105 MB, de preferência no Wi-Fi, sem conta. Continua por trás das próximas perguntas. [Buscar a arte](#get-artwork) tem mais.
6. **Baixar emuladores para os seus jogos agora?** Cada sistema tem um que combina com o seu portátil. <kbd>A</kbd> em um sistema mostra os outros, e **Nenhum**. Cada um é baixado direto de quem o faz, dentro do Tandem, e o Android pergunta antes de instalar. O RetroArch também precisa de um núcleo para cada sistema: veja [Baixar emuladores](platforms.md#get-emulators).
7. **Permitir o acesso ao dispositivo?** As linhas logo abaixo são o que o seu portátil ganha com ele, e a linha depois delas diz o que mais ele permite; <kbd>Y</kbd> mostra a lista completa onde o acesso é integrado. Nos portáteis da AYN e da Retroid, e onde o Shizuku estiver rodando. [Retomar e Shizuku](resume.md) conta o que isso faz.
8. **Qual painel abre enquanto você joga?** Nos portáteis da AYN e da Retroid: o painel do fabricante ou o do Tandem.
9. **Usar o Tandem como tela inicial?** Assim o <kbd>Home</kbd> sempre traz você de volta ao Tandem. O Android pede confirmação.

![A tela de cima durante a primeira configuração: o próprio início, em grade, com jogos inventados.](../../../../site/assets/screenshots/guide/setup-layout.webp "A primeira configuração: o seu próprio início muda enquanto você escolhe")
![A tela de baixo: Escolha o layout e o tema, com quatro layouts, seis temas e os botões para confirmar, voltar e terminar depois.](../../../../site/assets/screenshots/guide/setup-layout-bottom.webp "A pergunta na tela de baixo")
![A mesma pergunta em um portátil de uma tela: o início ao lado, e os layouts e temas em um painel.](../../../../site/assets/screenshots/guide/setup-layout-one.webp "Em uma tela só, a pergunta fica ao lado do seu início")

O Tandem verifica as pastas enquanto você responde. Na primeira vez, ele também procura gamelists do ES-DE e backups do Cocoon e traz o que encontrar: títulos, descrições, gêneros, favoritos, tempo de jogo e caminhos de arte. A arte na pasta do ES-DE é usada onde está. Uma mensagem do Pip diz quantos jogos foram atualizados. [Importar](importing.md) tem os detalhes.

Nada aqui é definitivo: cada resposta também está nas Configurações, e **Configurações › Tandem › Refazer a configuração** pergunta tudo de novo. Nada muda até você escolher.

## Buscar a arte

Dá para conseguir a maioria das capas, logos e descrições sem conta.

> [!TIP]
> **Arte sem conta:**
>
> 1. **Configurações › Biblioteca e arte › Configurar fontes › LaunchBox › Baixar** (um download único do índice do LaunchBox, cerca de 105 MB).
> 2. **Configurações › Biblioteca e arte › Buscar arte e detalhes › Iniciar a busca**.
>
> É o mais próximo da busca sem configuração do Cocoon: sem conta, sem chave, e os jogos são procurados no próprio portátil.

Isso dá à maioria dos sistemas capas, logos, arte principal, capturas de tela e descrições. Para ter mais, chaves gratuitas suas para SteamGridDB (melhor para PC e Switch) e IGDB são opcionais, assim como o iiDB, com uma conta do iiSU (é dele também que vem o som de **Trechos de áudio**). [Arte e busca de detalhes](scraping.md) tem todos os passos, um exemplo completo e o que fazer quando a busca não acha nada.

<details>
<summary>Por que o Tandem não vem com chaves embutidas</summary>

Cada serviço entrega chaves a uma pessoa, em termos que não permitem publicá-las, e tudo o que está embutido em um app de código aberto pode ser lido por qualquer um.

</details>

## Como se achar

Um passeio rápido pelas duas telas e pelos botões que você mais vai usar.

A tela superior é a sua biblioteca. A aparência do início depende do layout escolhido (veja [Layouts do início](themes.md#home-layouts)); o início em Prateleiras tem até três linhas:

- **Continuar jogando**, os jogos mais recentes (um jogo ainda aberto vem primeiro).
- **Sistemas**, um cartão por sistema com pelo menos um jogo.
- **Coleções**: primeiro [Esta semana](library.md#this-week), depois Jogando, Na fila, Zerado, Favoritos, Mais jogados, Adicionados recentemente, Nunca jogados e Gêneros. Uma coleção aparece quando tem algo dentro.

![A tela superior: o início do Tandem como grade de ícones, com um cartão de Última vez jogado para Coral Quest ao lado dos blocos de sistemas e apps, o Super Nintendo destacado, os botões redondos da barra do sistema no meio do alto e um dock de apps embaixo.](../../../../site/assets/screenshots/home-top.webp "Tela superior: o início, aqui no layout de grade de ícones")
![A tela inferior no mesmo momento: um bloco grande do Super Nintendo com o número de jogos e o tempo de jogo.](../../../../site/assets/screenshots/home-bottom-system.webp "Tela inferior: detalhes do que está destacado")

A tela inferior mostra detalhes do que estiver destacado. O básico:

| Botão | O que faz |
| --- | --- |
| Direcional ou analógico esquerdo | Mover o cursor |
| <kbd>A</kbd> | Abrir, ou jogar o jogo destacado |
| <kbd>B</kbd> | Voltar |
| <kbd>Y</kbd> | O menu do jogo destacado |
| <kbd>X</kbd> | Buscar |
| <kbd>Start</kbd> | O painel do Start, onde ficam as Configurações |

A [referência dos botões](controls.md) lista todos.

No alto da maioria das telas fica a **barra superior**: onde você está, um aviso **✦ Buscando…** enquanto uma busca roda, **● 2 abertos** enquanto há jogos abertos (o [seletor de jogos](controls.md#the-game-switcher)), o botão de visualização dentro de um sistema (e **★ Estatísticas** e **◐ Rápido**, se você ativar), a bateria e o relógio. Aperte <kbd>▲</kbd> para chegar até ela e <kbd>▼</kbd> para voltar à página. (A grade de ícones não tem barra superior: os ícones ficam com a tela inteira.) Na tela inicial, a **barra do sistema** fica no meio da barra superior, ou da faixa do título na grade de ícones: botões redondos para Plaza, Conquistas, Diário, Galeria e Próximo jogo, com uma prévia do destacado na outra tela (veja [A barra superior](controls.md#the-top-bar)).

![O menu do Y em Coral Quest: Jogar, Favoritar, Status, Sua nota, Adicionar à sua lista, Notas, Tempo de jogo, Ocultar este jogo, Editar e Personalizar isto…](../../../../site/assets/screenshots/guide/game-menu.webp "Y em um jogo")

Para jogar, destaque um jogo e aperte <kbd>A</kbd>. O Tandem o inicia no emulador do sistema. Quando você volta ao Tandem (com o <kbd>Home</kbd> ou fechando o emulador), o seu lugar na biblioteca está como você deixou.

## Próximos passos

- Tem um AYN Thor? [Configurar no AYN Thor](ayn-thor.md) tem dicas específicas.
- O que cada configuração faz, com o padrão: [Todas as configurações](settings.md).
- Arte para os seus jogos: [Arte e busca de detalhes](scraping.md).
- Adicionar um sistema ou outro emulador: [Sistemas e emuladores](platforms.md).
- Jogos de Switch no Eden Duo e no Peanuts Native, com um só save: [Jogos de Switch](switch.md).
- Fazer os jogos voltarem de onde pararam: [Retomar e Shizuku](resume.md).
- Criar um personagem e encontrar outros Tandems ao esbarrar neles: [Esbarrão e a Plaza](plaza.md).
- Algo não funciona: [Perguntas e problemas](faq.md).
