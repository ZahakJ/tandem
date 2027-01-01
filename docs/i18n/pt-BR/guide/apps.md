# Apps do Android

Os seus outros apps ficam no dock, na gaveta **Todos os apps** (o último bloco do dock), nos resultados de busca, em widgets e, na grade de ícones, em blocos próprios. Eles se comportam igual em todo lugar: abrem na tela que você escolheu, e <kbd>Y</kbd> em qualquer um abre o mesmo menu.

## O menu do app

Aperte <kbd>Y</kbd> em qualquer app para abrir, mover, renomear ou ocultar.

| Ação | O que faz |
| --- | --- |
| Abrir | Abre o app na tela dele (mostrada à direita) |
| Abrir na tela superior / Abrir na tela inferior | Abre na outra tela só desta vez |
| Sempre abrir na | Padrão, tela superior ou tela inferior; <kbd>A</kbd> mostra as três, <kbd>◀</kbd> / <kbd>▶</kbd> passam por elas |
| Adicionar ao início / Remover do início | Coloca o app na grade de ícones, ou o tira |
| Fixar no dock / Desafixar do dock | O mesmo para o dock |
| Renomear | Um nome seu; apague para voltar ao nome do app |
| Escolher ícone | Uma imagem de Arquivos ou da Galeria do Tandem, ou um ícone de sistema dos pacotes de tema |
| Tratar como jogo | Adiciona o app ao sistema Jogos Android (tempo de jogo, arte, Continuar jogando) |
| Ocultar da gaveta | Deixa o app fora de Todos os apps |
| Informações do app, Desinstalar… | Telas do próprio Android |

O menu do dock também move o app para a esquerda ou para a direita. Os nomes e ícones que você escolher valem em todo lugar onde o app aparece, inclusive em Jogos Android.

## Todos os apps

Todos os seus apps em um lugar só deles: o último bloco do dock. O app em que você está aparece grande na outra tela.

- **Buscar**, no alto (ou <kbd>X</kbd>), abre o teclado na tela; a lista diminui conforme você digita.
- **Fixados** e **Recentes** vêm primeiro; depois, o resto em grupos: vídeo e música, web e redes sociais, emuladores e mais.
- **Mostrar apps ocultos** aparece quando você ocultou algum; os ocultos aparecem esmaecidos até você desligar de novo.
- Quando a busca não acha nada, um botão a limpa (ou mostra os apps ocultos, se um deles combinar).

## Escolher a tela dos apps

Sem uma escolha própria, o app abre na tela de onde você o inicia:

- tocado na tela inferior, abre na inferior; tocado na superior, na superior;
- com o controle, abre na tela em que a biblioteca está (a inferior enquanto as telas estão trocadas).

Para mudar isso:

- **Configurações › Duas telas › Apps abrem na** define outro padrão (superior ou inferior) para todos os apps.
- **Sempre abrir na**, no menu de um app, vale acima dos dois.

Os jogos têm regras próprias: um jogo Android abre na tela definida para o jogo (<kbd>Y</kbd> › **Editar** › **Jogar** › **Iniciar na**), senão na definida no menu do app, senão na do sistema.

### Mover um app aberto

O Android traz um app já aberto de volta na tela em que ele está, então movê-lo exige um destes caminhos:

- **Segure Voltar** por um instante (cerca de 0,6 s) com o app na frente. Ele vai para a outra tela e passa a abrir lá; segure Voltar de novo em até 10 segundos para desfazer as duas coisas. Um toque curto é um Voltar comum.
- No painel da própria tela inferior (mostrado quando a biblioteca não pode aparecer, veja abaixo), toque no botão para trazer o *app* para cá.
- **Abrir na tela superior** (ou **inferior**), ou uma tela que você escolheu, move o app se ele estava aberto na errada.

Mover é uma **troca**. Um app levado para cima põe na tela inferior o que estava em cima: outro app desce, e a biblioteca do Tandem aparece lá embaixo, pronta para uso. Levado para baixo, o app traz a biblioteca de volta para cima.

> [!IMPORTANT]
> Mover precisa de [acesso ao dispositivo](resume.md), e segurar Voltar precisa do serviço do botão Home do controle (**Configurações › Controles › Controles conectados**).

Jogos nunca são movidos ao segurar Voltar, a não ser que **Configurações › Duas telas › Segurar Voltar para mover** esteja em **Apps + jogos**; **Desativado** desliga o atalho.

### A biblioteca na tela inferior

Enquanto um app ocupa a tela superior, a inferior mostra a biblioteca do Tandem (o Tandem precisa ser o app de início). Toque nela para levar o controle até lá.

- O que você iniciar por ela segue as regras de sempre: um jogo toma a tela superior por cima do app, e um app abre na inferior, a não ser que a tela dele seja a superior.
- **Segurar Voltar** destroca, e <kbd>Home</kbd> põe tudo de volta como de costume.
- Sem a biblioteca (o Tandem não está rodando), a tela inferior oferece **Voltar ao Tandem**, que desce o app em vez de fechá-lo, e **Apps do Android**.

## Onde isso fica guardado

As escolhas por app ficam em `app-prefs.json`, ao lado dos outros dados do Tandem. **Configurações › Tandem › Seus dados › Fazer backup** as salva junto de **Sistemas e emuladores**.
