# Como configurar no AYN Thor

O AYN Thor é um portátil tipo concha, com uma tela superior de 1920×1080 e uma tela sensível ao toque de 1080×1240 embaixo. Esta página mostra uma configuração do zero com os emuladores que o Tandem já conhece.

> [!TIP]
> Já usa outro frontend no Thor? Passe direto para [Emuladores no Thor](#emulators-on-the-thor) e [A tela inferior](#the-bottom-screen).

## Antes de começar

Duas coisas rápidas antes de instalar qualquer coisa.

- Atualize o sistema do Thor pelo app de configurações da AYN.
- Copie seus jogos para uma pasta no **armazenamento interno** ou em um cartão SD (`ROMs` é o padrão). Veja em [Primeiros passos](getting-started.md#put-your-games-in-place) como o Tandem os encontra.

## Emuladores no Thor

Instale os emuladores dos sistemas que você joga e **abra cada um uma vez**, para ele se configurar e pedir as permissões.

| Sistema | Emulador | Observações |
| --- | --- | --- |
| Nintendo 3DS | Azahar | Aponte para os seus arquivos de sistema na primeira vez que abrir. |
| Nintendo DS | MelonDualDS | Uma versão do melonDS com suporte a duas telas (`me.magnum.melondualds`). Ative as duas telas nas configurações dele. |
| Nintendo Switch | Eden Duo ou Eden | Instale as chaves e o firmware antes. O Eden Duo adiciona companheiros dos jogos na tela inferior; o Peanuts Native pode rodar jogos de forma nativa. Veja [Jogos de Switch](switch.md). |
| Nintendo Wii U | Cemu | Configure uma vez os caminhos dos jogos. |
| Game Boy, Color, Advance | RetroArch (64 bits) | Pacote `com.retroarch.aarch64`. Baixe os cores **mGBA** e **Gambatte** pelo Online Updater. |

Qualquer outro emulador ou versão também funciona, desde que o Tandem saiba como iniciá-lo: veja [Sistemas e emuladores](platforms.md).

## Instalar o Tandem

Instale o APK pelo [GitHub Releases](https://github.com/ZahakJ/tandem/releases/latest) ou pelo Obtainium, abra e siga os dois [passos da primeira abertura](getting-started.md#first-launch).

## A tela inferior

O Tandem desenha nas duas telas: a biblioteca em cima, os detalhes do item destacado embaixo. A tela inferior nunca recebe o foco dos botões, então o controle continua comandando a biblioteca.

![A tela inferior sem nada destacado: o Pip, a hora, uma saudação, o número de jogos prontos para jogar e o último jogo jogado.](../../site/assets/screenshots/home-bottom.webp "Nada destacado: a saudação do Pip")
![A tela inferior com Pokémon Emerald ainda rodando em segundo plano: a arte e o logo, Jogando e o tempo no canto, os selos, e A Retomar, Y Fechar e X Buscar.](../../site/assets/screenshots/game-bottom.webp "Um jogo rodando, pronto para retomar")

### Enquanto você joga

O que a tela inferior faz enquanto um jogo roda em cima. O Tandem a mantém em um de quatro estilos (jogos de PC e streaming têm um quinto, o [Deck](#the-deck)):

| Estilo | O que você tem |
| --- | --- |
| **Arte do jogo** (o padrão) | A arte do jogo se movendo devagar, o logo, o tempo desta sessão e o tempo total. Depois de um minuto sem toque, ela escurece e se desloca alguns pixels de vez em quando contra burn-in. Toque para acordar. |
| **Companheiro do Tandem** | O Pip jogando junto (a cara dele diz como o jogo está rodando), o nome do jogo, o tempo da sessão e **Fechar jogo**, o cartão do Monitor, as ferramentas, uma fileira curta dos seus apps com **Todos os apps** e **Escolher** no fim, e brilho, volume e Wi-Fi. Um app em que você toca abre na tela inferior. |
| **Tela apagada** | Preta e parada desde o início do jogo: a maior economia de bateria que a tela inferior pode dar. Toque e a arte do jogo acende por um minuto (com as abas **Jogo** e **Companheiro**), depois escurece sozinha. Esse primeiro toque só acorda a tela, então você nunca aperta um botão sem querer. |
| **Deixar com o emulador** | O Tandem fica fora da tela inferior. É o padrão para 3DS e DS, cujos emuladores usam as duas telas. O Wii U recebe Arte do jogo, já que o Cemu deixa a tela inferior vazia. |

![O estilo Arte do jogo com Pokémon Emerald rodando: a arte e o logo do jogo, os selos GBA e Jogando com o tempo desta sessão, o tempo total e as abas Jogo e Companheiro no alto.](../../site/assets/screenshots/ingame-art.webp "Arte do jogo, o padrão enquanto você joga")

Você pode escolher o estilo em três níveis; a escolha do jogo vence a do sistema, que vence a configuração:

- **Todos os jogos:** **Configurações › Duas telas › Ao jogar › Tela inferior ao jogar** (os emuladores de 3DS e DS mantêm a própria tela, não importa o que esteja escolhido).
- **Um sistema:** **Configurações › Biblioteca e arte › Sistemas e emuladores**, <kbd>A</kbd> no sistema › **Tela inferior ao jogar**.
- **Um jogo:** <kbd>Y</kbd> › **Editar jogo** › **Jogar** › **Tela inferior ao jogar**.

Jogos iniciados na tela inferior nunca a recebem.

#### O Monitor no companheiro

Durante o jogo, a tela inferior tem duas abas: **Jogo** (a tela inferior do próprio emulador quando ele desenha uma, como
fazem a versão personalizada do Peanuts Native e os emuladores de 3DS e DS; senão, a arte e os detalhes do jogo) e **Companheiro** (o Pip, as ferramentas, seus apps e
o [Monitor](monitor.md)). O botão do meio abre o companheiro de qualquer lugar, inclusive sobre a tela do emulador, com
o controle: o direcional move, <kbd>A</kbd> aperta, <kbd>Y</kbd> no cabeçalho do jogo fecha o jogo (duas vezes) e
na fileira de apps escolhe os apps dela (como faz o bloco **Escolher**). O Monitor é o cartão dele; o botão **Companheiro** (ou <kbd>B</kbd>) volta.
<kbd>B</kbd> no companheiro, ou o botão do meio de novo, devolve ao jogo o controle e a tela inferior.
Apps abertos pelo companheiro (o Discord, por exemplo) abrem na tela inferior; sobre a versão personalizada do Peanuts Native, a segunda tela dela dá lugar a eles
até você escolher **Jogo** de novo. Veja [o botão do meio](monitor.md#the-middle-button).

![A aba Companheiro com Pokémon Emerald rodando: o Pip, o nome do jogo, o tempo e Fechar jogo, o cartão do Monitor; em Este jogo, Captura, Clipe, Notas e Conquistas; em Apps, Todos os apps e Escolher; e brilho, volume e Wi-Fi embaixo.](../../site/assets/screenshots/guide/companion-panel-game.webp "O companheiro")

**Apagar após**, ao lado, escurece qualquer estilo depois de 1, 2, 5 ou 10 minutos sem toque na tela inferior (Nunca, o padrão, mantém a arte escurecida ou o companheiro o jogo inteiro). Com Tela apagada, é também o tempo que um toque acende a tela.

<details>
<summary>Quando uma tela escura volta, e quanto custa o temporizador</summary>

Uma tela escura volta com um toque, quando o botão Home de um controle traz o jogo e o companheiro de volta por baixo de outro app, quando o portátil acorda, quando você volta ao Tandem e quando o jogo termina.

O temporizador é só um atraso dentro do companheiro enquanto ele está à mostra: sem wake lock e sem alarme, então nunca impede o Thor de dormir, e uma tela escura não tem temporizador nenhum rodando.

</details>

<details>
<summary>Por que Tela apagada usa pixels pretos em vez de desligar o painel</summary>

O painel de baixo do Thor é OLED, então pixels pretos são pixels desligados, e nada é desenhado nem cronometrado enquanto está escuro.

O Android 13 não tem como desligar uma tela embutida enquanto a outra continua ligada (as duas estão no mesmo grupo de energia, e o `cmd display` só consegue ajustar o brilho da tela principal), e o ajuste de brilho de uma janela é um valor único para todas as telas nesta versão do Android, então usá-lo na tela inferior escureceria o jogo. Num OLED, um pixel preto gasta o mesmo em qualquer brilho, então nada se perde.

Na primeira vez que um painel de Tela apagada aparece com o Shizuku rodando, o Tandem escreve em `adb logcat -s Tandem` o que o `dumpsys display` diz sobre a tela inferior (grupo de energia, estado e brilho) e as chaves de configuração relacionadas a telas, caso a opção de segunda tela da própria AYN possa ser alcançada por esse caminho.

</details>

#### Botões na tela inferior

As ferramentas do companheiro, em **Este jogo** (no estilo Arte do jogo, a aba **Companheiro** leva até elas):

- **Captura** (precisa do [Shizuku](resume.md)) salva a tela do jogo em `ROMs/screenshots/`, onde a Galeria a mostra, e a copia para a área de transferência, para colar em uma conversa. Um pequeno cartão com miniatura avisa no alto da tela inferior por um instante, nunca sobre o jogo; **Configurações › Duas telas › Companheiro e capturas › Aviso de captura** o desativa (uma captura que falha ainda diz o motivo).
- **Clipe** grava os próximos 15 segundos da tela e do som do jogo, e a sua voz, a menos que **Configurações › Duas telas › Companheiro e capturas › Voz nos clipes** esteja desativada; toque de novo para parar antes. Os clipes vão para `ROMs/clips/` e tocam, com som, na Galeria, que também compartilha uma imagem ou clipe pelo menu de compartilhamento do Android.
- **Notas** abre o caderno do jogo, pelo toque, com capturas de tela direto numa nota, esboços, listas de tarefas e glossários. Veja [Notas](notes.md).
- **Manual**, quando o jogo tem um manual ou guia em `ROMs/manuals` (ou um escolhido na tela de edição). Mostra o manual na tela inferior, página por página, abaixo do jogo. Toque nas laterais de uma página para virar, no meio para ampliar e na barra de baixo para pular; a página em que você estava é lembrada para a próxima vez. Veja [Manuais e guias](library.md#manuals-and-guides).
- **Conquistas**, para um jogo com um conjunto do RetroAchievements, depois que você entra na conta, ao lado de Manual: o conjunto abaixo do jogo, primeiro as que faltam (**Bloqueadas**, **Perdíveis**, **Todas**). Toque em uma para ver a descrição inteira e as dicas de jogadores, que são buscadas nesse toque e ficam borradas até você tocar nelas. A tela não escurece enquanto está aberta. Veja [RetroAchievements](library.md#retroachievements).

#### Tela do jogo

Jogos de Switch abrem no [Eden Duo](https://github.com/igawa6/eden-duo) quando ele está instalado (o Eden com companheiros por jogo). O jogo abre como sempre, com o Tandem embaixo. Quando o companheiro dele está pronto (um pacote instalado para aquela versão exata do jogo), um botão **Tela do jogo** o coloca na tela inferior: o mapa da ilha e os bolsos do Animal Crossing, o mapa de guerra e as unidades do Fire Emblem, e assim por diante. O botão **Ocultar** dele, no alto à direita, devolve a tela ao Tandem.

O Tandem concede a si mesmo a permissão de controle do Eden Duo pelo Shizuku na primeira vez. Jogos criados pelo Peanuts Native desenham o próprio companheiro; veja [Jogos de Switch](switch.md#peanuts-native).

#### O Deck

Jogos de PC (GameNative, Winlator) e [jogos por streaming](streaming.md) têm um quinto estilo: um teclado e um trackpad para o jogo na tela superior.

- **Abra** com **Deck**, entre as ferramentas do companheiro, enquanto um jogo roda, ou escolha-o em **Tela inferior ao jogar** do jogo ou do sistema. Os selos **Arte do jogo** e **Companheiro** levam de volta.
- **Dois teclados**, alternados pelos selos no alto:
  - **Teclado completo:** letras, números, setas, Enter, Tab, Esc, Backspace. A tecla **Fn** adiciona a fileira F1–F12 e **123** troca as letras por um teclado numérico com Home, End, Page Up e Down.
  - **Teclas de jogo:** o conjunto WASD, Espaço, Shift, Ctrl, Q, E, R, F, Tab, Esc, 1–6, Enter, setas e os dois botões do mouse, que ficam pressionados enquanto seu dedo estiver neles.
- **Shift, Ctrl e Alt ficam presas:** toque em uma para a próxima tecla, segure para travar até tocar de novo. Uma tecla segurada se repete.
- **O trackpad** move o ponteiro do jogo como o de um notebook: arrastar move, um toque clica, um toque com dois dedos clica com o botão direito, e arrastar dois dedos ou usar a faixa na borda direita rola.
- **Configurações › Controles › Deck** ajusta a sensibilidade do trackpad, os sons e a vibração das teclas e o teclado com que o Deck abre.

O Deck nunca escurece nem apaga enquanto está aberto, não importa o que **Apagar após** diga, para nenhuma tecla se perder acordando a tela.

> [!NOTE]
> O Deck precisa de [acesso ao dispositivo](resume.md): sem ele, o selo no alto diz **Requer acesso ao dispositivo**.

<details>
<summary>Direto ou Shell, e jogos que ignoram o Deck</summary>

Com o Shizuku, o selo no alto diz como as teclas chegam ao jogo:

- **Direto** as coloca direto no serviço de entrada do Android, em poucos milissegundos, e o ponteiro segue o seu dedo.
- **Shell** significa que o Android não deixou o Tandem usar esse serviço, então cada tecla é um comando `input`: uma tecla demora um instante para chegar, teclas seguradas não se repetem e o ponteiro na tela do jogo não se move; em vez disso, um toque clica onde a marca azul do pad aponta.

De qualquer forma, o controle continua com o jogo. Um jogo que lê o teclado e o mouse diretamente (algumas configurações do Winlator com entrada bruta, um streaming com o mouse em modo capturado) pode ignorar o que o Deck envia; nesse caso, mude o jogo para o modo comum de teclado e mouse.

</details>

#### Suspensão e notificações

- **Pausar na suspensão** (**Configurações › Jogando › Desempenho e suspensão**, ativado por padrão, precisa do acesso do próprio portátil, ou do Shizuku como root, e do [Botão Home do controle](controls.md#the-controllers-home-guide-button) ativado): um minuto depois de a tela apagar, os jogos deixados abertos são pausados, para o áudio de um emulador não manter o portátil acordado. Eles continuam de onde estavam quando você o acorda.
- **Modo imersão** (**Configurações › Jogando**, ativado por padrão): enquanto um jogo roda, o Não perturbe fica ativado com regras próprias do Tandem, então nada do Android atrapalha: sem pop-ups de notificação, sons, luzes ou vibrações, só alarmes e o som do próprio jogo. As notificações continuam chegando à barra para depois. Voltar ao Tandem devolve o Não perturbe como estava, e um que você ativou nunca é tocado.

<details>
<summary>Como permitir o Modo imersão</summary>

Ele precisa que o Tandem esteja permitido no acesso ao Não perturbe do Android. Deixar o Pip mostrar suas notificações já conta. Senão, com o Shizuku, o Tandem se permite sozinho na primeira vez que um jogo inicia (ou quando você aperta <kbd>A</kbd> na configuração); sem nenhum dos dois, a configuração abre a lista do Android para você.

</details>

#### Toque e o botão Home

A tela inferior responde ao toque; o controle fica com o jogo até o botão do meio passá-lo ao companheiro. Tocar em um app dá a ele os controles até você tocar na tela do jogo de novo, como o Android sempre faz. **Fechar jogo**, no cabeçalho do jogo, precisa do Shizuku e pede um segundo toque.

Com um app aberto na tela inferior sobre o jogo, <kbd>Home</kbd> traz o jogo e o companheiro de volta sem pausar o jogo; aperte de novo para ir ao Tandem. De dentro do jogo, <kbd>Home</kbd> vai para o Tandem.

O companheiro foi feito para não custar quase nada: o Pip são algumas formas redesenhadas 30 vezes por segundo enquanto a tela está clara (parado com Reduzir movimento), o humor dele vem de uma leitura de quadros a cada dois segundos e, depois de escurecido, ele se redesenha só duas vezes por minuto.

### Enquanto um app está aberto

Quando o Tandem é o seu app de Início, ele também preenche a tela inferior quando não há mais nada lá, para a lista de apps do Android não aparecer sem querer:

- Com um app na frente na tela superior: o ícone e o nome do app, relógio, bateria e **Voltar ao Tandem**.
- Senão: o relógio e o Pip sobre uma imagem parada do papel de parede da tela inferior.

Ela escurece depois de um minuto e nunca pega o controle. Com o Shizuku, ela também percebe apps abertos pelos Recentes ou por uma notificação.

O launcher do próprio Android continua lá quando você quiser: **Todos os apps › Início do Android** abre a tela inicial do Android em cima, e o botão **Apps Android** abre a lista de apps do Android embaixo. Escolher outro app de Início devolve ao Android a tela inferior de sempre.

<details>
<summary>A tela inferior mostra a lista de apps do Android ou fica preta</summary>

Logo depois de instalar ou atualizar o Tandem, o Android pode manter a tela inferior antiga até o próximo reinício; o Tandem a cobre na próxima vez que iniciar um app ou jogo.

Se a tela inferior ficar preta ou mostrar outra coisa com o Tandem aberto, confira se a segunda tela está ligada nas configurações de tela do Thor, saia do Tandem com <kbd>Home</kbd> e abra-o de novo.

</details>

## Perfis de desempenho

Rode um jogo pesado rápido e com a ventoinha forte, e todo o resto frio e silencioso, sem mexer na central de controle.

A central de controle do Thor tem um modo de desempenho (Padrão, Desempenho, Alto desempenho), um modo de ventoinha (Desligado, Silencioso, Inteligente, Esportivo ou uma velocidade personalizada) e uma taxa de atualização da tela superior (60 ou 120 Hz). O Tandem pode ajustá-los enquanto um jogo roda e devolver tudo quando você volta:

- **Para todos os jogos:** **Configurações › Jogando › Desempenho e suspensão**, as linhas **Modo de desempenho**, **Modo da ventoinha** e **Taxa de atualização**. Cada uma começa em **Não mudar**, que deixa como você ajustou na central de controle.
- **Para um jogo:** <kbd>Y</kbd> no jogo › **Editar jogo** › **Jogar**, as mesmas três linhas; <kbd>A</kbd> em uma lista as opções. **Padrão** segue as configurações acima, **Não mudar** não mexe naquela, não importa o que o padrão diga, e um valor é exclusivo deste jogo.

Um jogo pesado de Switch pode ter Alto desempenho, Esportivo e 120 Hz enquanto os de Game Boy ficam no modo Padrão, silencioso, e em 60 Hz. O perfil do jogo aparece como uma linha na tela inferior enquanto ele roda (“Alto desempenho · Esportivo · 120 Hz”).

> [!NOTE]
> Isso precisa de [acesso ao dispositivo](resume.md): o Android só deixa o shell gravar as chaves da AYN, não importa as permissões que um app tenha. O grupo Jogando avisa até isso estar pronto.

<details>
<summary>O que é devolvido, e em outros portáteis</summary>

Quando a sessão termina, o Tandem devolve exatamente o que mudou, e nada mais: um modo que você mudar na central de controle no meio do jogo fica como você deixou, e um modo que já estava como o perfil queria nunca é tocado. Uma velocidade personalizada da ventoinha é da própria AYN e fica como está. Se o Tandem for fechado ou reiniciar enquanto um jogo roda, os modos voltam quando a sessão do jogo acabar.

O Tandem muda os modos do mesmo jeito que a central de controle. Em um portátil sem os modos da AYN, as linhas dão lugar a um aviso, e nada nunca é gravado.

</details>

## Tandem Monitor e o botão do meio

Os números que o painel da AYN mostra vêm do emulador, que pode contar quadros que nunca exibiu. O [Tandem Monitor](monitor.md) lê o que a tela realmente recebeu e diz por que um jogo está lento (limitado pela GPU, limitado pela CPU, redução por temperatura, pressão de memória, ritmo irregular). Em um jogo, o botão do meio levanta o companheiro com o controle, inclusive sobre a tela inferior do próprio emulador, com o Monitor (e os botões da AYN ao lado) a um toque dali; <kbd>B</kbd> ou o botão do meio de novo devolve ao jogo a tela inferior e o controle (veja [O botão do meio](monitor.md#the-middle-button)); segure o botão para apagar a tela inferior. **Taxa de quadros ao jogar** (Configurações › Duas telas › Tandem Monitor) adiciona a taxa de quadros à tela inferior do jogo: no cartão do Monitor do companheiro e como uma etiqueta sobre a arte do jogo. Para manter o painel da AYN, escolha-o em **Botão do meio** ali: ele também assume sempre que o painel do Tandem não responde.

## Retomar com o Shizuku

O [Retomar](resume.md) traz um jogo de volta no meio da fase em vez de reiniciá-lo. Ele precisa de acesso ao dispositivo, e o Thor tem o seu: ative-o na configuração inicial ou escolha **Integrado** em **Configurações › Jogando › Jogando › Acesso ao dispositivo**. Não há nada para instalar ([mais](resume.md#the-handhelds-own-device-access)).

Prefere o Shizuku? Então:

1. Instale o [Shizuku](https://shizuku.rikka.app/) e inicie-o com a **depuração por Wi-Fi** (precisa de Wi-Fi para iniciar, não para continuar rodando).
2. Autorize o Tandem, na tela de configuração dele ou depois na lista de apps autorizados do Shizuku.
3. **Configurações › Jogando › Jogando › Acesso ao dispositivo** mostra **Shizuku** quando funciona.

> [!IMPORTANT]
> O Shizuku para quando o Thor reinicia; inicie-o de novo depois de reiniciar. Até lá, os jogos simplesmente começam do zero.

![A página Retomar depois de apertar Home no meio do jogo: um grande cartão Continuar de Pokémon Emerald com Retomar e Fechar, ao lado dos ícones dos sistemas.](../../site/assets/screenshots/resume.webp "Home no meio do jogo leva à página Retomar")

## Controles

O essencial; a tabela completa está na [referência do controle](controls.md).

| Botão | O que faz |
| --- | --- |
| Direcional ou analógico esquerdo | Mover |
| <kbd>A</kbd> | Abrir ou jogar |
| <kbd>B</kbd> | Voltar |
| <kbd>X</kbd> | Buscar (alguns layouts do início usam para outra coisa) |
| <kbd>Y</kbd> | Opções |
| <kbd>Start</kbd> | O painel do Start (as Configurações ficam nele) |
| <kbd>Select</kbd> | [Próximo jogo](library.md#play-next): uma ideia do que jogar agora. Segure para o seletor de jogos |
| <kbd>L1</kbd> / <kbd>R1</kbd> | No início, as páginas, abas ou seções do layout; dentro de um sistema, cards maiores ou menores |

O Tandem segue o que o Android informa como A e B; se parecerem trocados, confira a opção de layout do controle no aparelho.

## Dicas

- **Guarde os dados do Tandem junto com seus jogos.** **Configurações › Tandem › Seus dados › Fazer backup** salva favoritos, tempo de jogo, a aparência, o layout do Início e as escolhas de emulador em `ROMs/tandem/backup/`; **Restaurar** devolve tudo em um aparelho novo.
- **Oculte o que você não joga:** <kbd>Y</kbd> em um jogo › **Editar jogo** › **Organizar** › **Ocultar este jogo**.
- **Já buscou arte com o ES-DE?** Deixe a arte onde está, em `ES-DE/downloaded_media` ou `ROMs/downloaded_media`; o Tandem a usa de lá.
