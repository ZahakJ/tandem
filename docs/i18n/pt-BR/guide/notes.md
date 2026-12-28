# Notas

As Notas servem para anotar coisas enquanto você joga: o que um símbolo significa, onde estava a chave, o que falta fazer. Cada jogo ganha o próprio caderno, e cada nota é um arquivo Markdown simples em `ROMs/notes`, seu para ler e editar em qualquer lugar.

## Abrir as notas

Há três entradas, conforme onde você está.

- **A partir de um jogo:** <kbd>Y</kbd> › **Notas** em qualquer jogo abre o caderno dele.
- **Durante o jogo:** toque em **Notas** entre as ferramentas do companheiro na tela inferior (a partir da arte do jogo, primeiro a aba **Companheiro**). O caderno do jogo aparece ali, por toque, enquanto o jogo continua com o controle. Veja [Durante o jogo](#while-playing).
- **O app Notas**, na grade do início, lista todos os cadernos: **Geral** primeiro, depois o jogo que você está jogando, depois cada jogo com notas (os mais recentes primeiro) e então os seus próprios cadernos.

## Uma nota

Uma nota pode juntar texto, listas de tarefas, glossários, desenhos e imagens.

| Parte | O que é | No arquivo |
| --- | --- | --- |
| Texto | Parágrafos, títulos, listas, citações, código: qualquer Markdown | Como escrito |
| Itens de tarefa | Marque conforme avança | `- [ ] item`, `- [x] feito` |
| Glossário | Uma tabela, de início com Símbolo e Significado; cada símbolo pode ser desenhado | Uma tabela Markdown, com os desenhos como imagens nas células |
| Desenhos | Um desenho no papel | Uma imagem: `![](Name.assets/sketch-….png)` |
| Capturas de tela e imagens | A tela do jogo, ou uma imagem da Galeria, riscada e recortada se quiser | Uma imagem |

**+ Nota**, **+ Lista**, **+ Glossário** e **+ Desenho** começam uma nota daquele tipo, mas qualquer nota pode ter todos. Notas novas recebem o nome do que são e de quando foram feitas; renomeie quando quiser.

## Na tela superior

Na tela superior você anda por cadernos e notas com o controle.

| Onde | Botão | O que faz |
| --- | --- | --- |
| Cadernos | <kbd>A</kbd> | Abre o caderno |
|  | <kbd>X</kbd> | Nova nota em Geral, ou um novo caderno |
|  | <kbd>Y</kbd> | Abrir, nova nota aqui, renomear (os seus cadernos), excluir caderno (só vazio, segure <kbd>A</kbd>) |
|  | <kbd>Select</kbd> | Buscar em todas as notas (títulos e texto); o botão no alto limpa |
| Um caderno | <kbd>A</kbd> | Abre a nota |
|  | <kbd>X</kbd> | Nova nota: nota, lista, glossário ou desenho (também nos botões do alto) |
|  | <kbd>Y</kbd> | Renomear, mover para outro caderno, excluir (segure <kbd>A</kbd>) |
|  | <kbd>B</kbd> | Voltar aos cadernos |
| Uma nota | <kbd>A</kbd> | Edita a parte destacada: o texto abre o teclado, um item é marcado, uma imagem abre para riscar, uma entrada do glossário abre as células; no título, renomeia a nota |
|  | <kbd>X</kbd> | Adiciona texto, itens, uma entrada de glossário, um desenho ou uma imagem da Galeria, depois da parte destacada |
|  | <kbd>Y</kbd> | Opções da parte: editar, legenda, subir ou descer, excluir (Desfazer por 6 segundos); em um glossário, também os cabeçalhos, uma nova coluna ou excluí-lo; no título, excluir a nota (segure <kbd>A</kbd>) |
|  | <kbd>B</kbd> | Voltar ao caderno |

**A digitação** usa o teclado do Android.

- <kbd>Start</kbd> (ou o Concluído do teclado) guarda o que você digitou.
- <kbd>B</kbd> guarda o texto de uma nota e deixa um nome como estava.
- Ao adicionar itens de tarefa, cada Concluído pede o próximo; deixe um vazio para parar.

**Os glossários** são feitos para símbolos: desenhe o símbolo, digite o que acha que significa e corrija quando descobrir mais. Uma entrada abre as células: <kbd>A</kbd> digita em uma, <kbd>Y</kbd> (ou um toque longo) desenha nela, em uma folha quadrada.

**O toque** funciona em tudo: toque para destacar, toque de novo para editar, segure para as opções.

## Desenhar

Desenhos, símbolos de glossário e riscos em capturas usam o mesmo bloco. O dedo desenha em qualquer tela; com o controle:

| Botão | O que faz |
| --- | --- |
| Direcional | Move o cursor (mais rápido se segurado) |
| <kbd>A</kbd> | Encosta a caneta, ou levanta |
| <kbd>Y</kbd> | Próxima ferramenta: caneta, borracha (apaga traços inteiros), recorte (arraste a parte a manter) |
| <kbd>L1</kbd> / <kbd>R1</kbd> | Tinta: preto, vermelho, azul, verde, dourado |
| <kbd>L2</kbd> / <kbd>R2</kbd> | Mais fino ou mais grosso |
| <kbd>X</kbd> / <kbd>Select</kbd> | Desfazer / Refazer |
| <kbd>Start</kbd> ou <kbd>B</kbd> | Salva e fecha |

Toque em **Descartar** para sair sem salvar.

<details>
<summary>O que acontece com a imagem original e com os seus traços</summary>

Riscar uma captura ou imagem mantém a original como estava: a cópia riscada (`…-marked.png`) a substitui na nota, e a original fica na pasta da nota. Cada desenho guarda os traços ao lado (`….strokes.json`), então ele abre de novo para continuar, com o desfazer, e o recorte ainda ajustável (**Imagem inteira** o remove).

</details>

## Durante o jogo

Na tela inferior, **Notas** mostra as notas do jogo por toque, então o jogo fica com o controle.

- **+ Captura** cria uma nota com uma captura de tela do jogo, tirada naquele momento; dentro de uma nota, **+ Captura** adiciona uma. Toque na captura para circular a pista ou recortar. Isso precisa de [acesso ao dispositivo](resume.md), como o botão de captura do companheiro.
- **+ Nota**, **+ Lista**, **+ Glossário** e **+ Desenho** começam notas; dentro de uma, **+ Texto**, **+ Item**, **+ Entrada** e **+ Desenho** acrescentam.
- **Toque** em um texto para editar, em um item para marcar, em uma imagem para riscar. Em um glossário, toque em um símbolo para desenhar e em um significado para digitar (segure a célula para o outro). Segure qualquer parte para **Subir**, **Descer**, **Excluir** e mais.
- Toque no nome da nota para renomear. **‹** volta um passo; **‹ Companheiro** volta ao companheiro.

> [!NOTE]
> Digitar abre o teclado do Android, que precisa do controle enquanto está aberto. Quando você termina, o Tandem devolve o controle ao jogo (com o acesso ao dispositivo; sem ele, toque na tela do jogo).

A tela inferior não escurece com as notas abertas.

## Onde ficam guardadas

Cada caderno é uma pasta em `ROMs/notes`, e cada nota um arquivo Markdown com uma pasta `.assets` para as imagens:

```text
ROMs/notes/
  General/
    Shopping.md
  Chants of Sennaar/
    .game                     which game this notebook belongs to
    Glyphs.md
    Glyphs.assets/            the note's pictures
      shot-2026-11-03_14-02-11.png
      symbol-2026-11-03_14-05-40.png
      symbol-2026-11-03_14-05-40.strokes.json
```

Os links para as imagens são relativos, então um caderno pode ser copiado para qualquer lugar e ainda abrir em qualquer app de Markdown (Obsidian, Markor, um editor de texto).

> [!IMPORTANT]
> As notas não entram nos backups do Tandem (já são arquivos seus), e desinstalar o Tandem as deixa onde estão. As notas do diário são outra coisa: uma linha por sessão ou jogo, guardada com os dados do Tandem. Veja [Privacidade](privacy.md).

<details>
<summary>Renomear, editar na mão e jogos ocultos</summary>

- O caderno de um jogo leva o nome do jogo (com o sistema, quando dois jogos têm o mesmo título) e é reencontrado pelo arquivo `.game`, então você pode renomear a pasta. Uma pasta que você criou na mão com o nome do jogo é aproveitada.
- Renomear ou mover uma nota leva a pasta `.assets` e os links junto. Excluir uma nota exclui a pasta `.assets` também.
- Arquivos que você adicionar ou mudar aparecem na próxima vez que a lista for aberta. O Markdown para o qual o Tandem não tem uma visão especial fica como você escreveu; ao salvar, ele só arruma o espaçamento entre partes, as marcas de tarefa (`- [ ]`) e as tabelas.
- Notas de jogos ocultos ficam fora do app Notas enquanto os ocultos estão escondidos, como os jogos. Os arquivos continuam em `ROMs/notes`, onde qualquer app com acesso ao armazenamento pode lê-los.

</details>
