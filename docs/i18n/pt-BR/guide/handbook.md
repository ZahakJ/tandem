# O Guia

Este guia, dentro do Tandem: todas as páginas, lidas com o controle no portátil, sem precisar de internet. Ele é feito do mesmo Markdown do site quando o Tandem é compilado, então os dois dizem sempre a mesma coisa.

![O início do Guia: a barra de busca, Continuar de onde parou em Como configurar no AYN Thor, e os cartões da seção Primeiros passos: Primeiros passos, Todas as configurações, Perguntas e problemas, O Guia.](../../site/assets/screenshots/guide/handbook-home.webp "O início do Guia")

## Como abrir

- **O dock.** Um Tandem novo tem o Guia no dock: o bloco rosa com o Pip espiando por cima de um livro. No início do próprio Guia, <kbd>Y</kbd> o adiciona ao dock ou o tira.
- **Configurações › Jogo e sistema › Atualizações › Guia.**
- **Saiba mais** em qualquer configuração: destaque uma linha nas Configurações e aperte <kbd>Y</kbd>. O Guia abre na linha daquela configuração em [Todas as configurações](settings.md), acesa por um instante; <kbd>B</kbd> leva você de volta à linha.
- **A grade de ícones.** **Start › Novo › Adicionar ao início…** lista o Guia junto dos outros apps do Tandem.

## O início

As seções do guia (Primeiros passos, Jogando, Do seu jeito, Biblioteca, Dispositivo), cada uma com um cartão por página, na mesma ordem do site. O cartão de cima faz a busca; abaixo dele, **Continuar de onde parou** abre a última página que você leu, no ponto em que parou.

## Lendo uma página

A página se lê como aqui: títulos, listas, tabelas, as capturas de tela do guia, notas e dicas, trechos recolhidos que se abrem e cada botão desenhado como o próprio botão, no estilo que você escolheu (Xbox, PlayStation, Nintendo ou o do Tandem). Links para outras páginas e para partes de uma página ficam no Guia; links para a internet abrem o navegador.

| Botão | O que faz |
| --- | --- |
| <kbd>▲</kbd> / <kbd>▼</kbd> | Rolar |
| <kbd>◀</kbd> / <kbd>▶</kbd> | Escolher um link, trecho recolhido ou imagem na tela, um depois do outro |
| <kbd>A</kbd> | Abrir o que está escolhido: seguir o link, abrir ou recolher o trecho, ver a imagem grande |
| <kbd>L1</kbd> / <kbd>R1</kbd> | A página anterior ou a seguinte, na ordem do guia |
| <kbd>L2</kbd> / <kbd>R2</kbd> | Uma tela inteira para cima ou para baixo |
| <kbd>Start</kbd> (ou <kbd>Y</kbd>) | O sumário da página e, abaixo dele, os botões que a lateral não mostra; <kbd>A</kbd> em um título vai até ele |
| <kbd>X</kbd> | Buscar em todas as páginas |
| <kbd>Select</kbd> | A tela inferior: o sumário ou a imagem onde você está |
| <kbd>B</kbd> | Voltar para onde estava: a página antes do link, a busca, o início e depois sair |

O toque também funciona: toque em um link, trecho recolhido ou imagem.

![Todas as configurações aberta pelo Saiba mais de Trocar A e B: a linha dela na tabela de Controles, com os botões A, B, X e Y desenhados no texto, e a parte onde você está e os botões na lateral.](../../site/assets/screenshots/guide/handbook-page.webp "Uma página: tabelas, links e botões de verdade") ![A tela inferior durante a leitura de Todas as configurações: o sumário, com Controles aceso, e os chips Sumário e Imagem no alto.](../../site/assets/screenshots/guide/handbook-bottom.webp "A tela inferior: o sumário")

A lateral da tela mostra a parte em que você está, quanto da página já passou e quanto tempo a leitura leva, além de quatro botões: escolher um link (ou o que o <kbd>A</kbd> faz com ele), virar páginas, o sumário e voltar. Os outros ficam abaixo do sumário. Enquanto você lê, o <kbd>Start</kbd> é do próprio Guia: ele abre o sumário, como abre **Ir para a página** no manual de um jogo; no início do Guia e na busca ele abre o painel do Start, como nos outros apps do Tandem. Cada página guarda o lugar: saia e volte, mesmo depois de reiniciar, e ela abre onde você parou.

## A tela inferior

Enquanto você lê, a tela inferior mostra o sumário da página com a parte atual acesa, e um toque em um título leva até ele. Ou, com <kbd>Select</kbd> ou o botão **Imagem**, ela mostra grande a imagem ao lado do trecho que você está lendo, com a legenda, para a tela superior ficar só com o texto.

## Busca

<kbd>X</kbd> digita no teclado do controle; os resultados aparecem enquanto você digita. Cada palavra digitada precisa estar no título da página, no título da parte ou no texto. Maiúsculas e acentos não importam. Cada resultado diz a página e a parte, com as palavras em volta do que foi achado, e <kbd>A</kbd> abre a página bem ali.

## No seu idioma

Os botões, dicas e seções do Guia seguem o idioma do Tandem. Uma página traduzida para ele é lida no lugar da versão em inglês; as outras continuam em inglês. As traduções ficam em `docs/i18n/<language>/guide/`, ao lado das páginas em inglês em `docs/guide/` ([Translating](../../../TRANSLATING.md)). Uma página em árabe se lê da direita para a esquerda; uma página em inglês continua da esquerda, qualquer que seja o idioma.

![Esta página em árabe: o texto e a lista lidos da direita, o painel lateral à direita, com os botões Y e B desenhados dentro das frases em árabe.](../../site/assets/screenshots/guide/handbook-arabic.webp "العربية: uma página traduzida")

## Como é feito

Quando o Tandem é compilado, `docs/guide/*.md`, as traduções e as capturas de tela que elas mostram são copiados para o app, e o Tandem lê esse Markdown ele mesmo. Corrija uma página aqui e o próximo Tandem já vem com ela. As páginas e as imagens ocupam cerca de 3 MB do app (as imagens são reduzidas com o cwebp durante a compilação).
