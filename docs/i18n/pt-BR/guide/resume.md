# Retomar e Shizuku

O Tandem pode trazer de volta um jogo aberto em vez de começar de novo. Isso precisa do Shizuku; sem ele, os jogos começam do zero, como na maioria dos frontends.

## O que o Retomar faz

Saia de um jogo, navegue um pouco e volte exatamente para onde estava.

Aperte <kbd>Home</kbd> no meio do jogo, dê uma olhada e escolha o mesmo jogo: se ele ainda estiver aberto no emulador, o Tandem traz o emulador de volta para a frente, como você deixou.

- Um jogo destacado que ainda está aberto mostra o selo **● Em execução**, e a dica do <kbd>A</kbd> diz **Retomar**.
- Retomar é rápido: um zoom curto em vez da animação inteira de início, e sem a pergunta de fechar o jogo, já que nada é fechado.
- Retomar conta no tempo de jogo, mas não como uma nova partida.

## Por que precisa do Shizuku

O Android não deixa um app ver quais outros estão rodando. O [Shizuku](https://shizuku.rikka.app/) permite que um app autorizado por você rode alguns comandos com direitos de nível `adb`.

<details>
<summary>Os comandos que o Retomar usa</summary>

- `ps -A -o NAME` e `dumpsys activity activities`, para ver quais emuladores têm um jogo aberto.
- `am force-stop <emulator package>`, para fechar um emulador antes de trocar de jogo (veja [Como o Tandem decide](#how-tandem-decides)).

</details>

### O que conta como rodando

Um jogo conta como rodando só enquanto o emulador tem uma janela aberta, na frente ou nos Recentes.

- Nos emuladores com tela de jogo separada (Eden, Azahar, Dolphin, Cemu, DuckStation, AetherSX2, melonDS, Winlator), essa tela precisa estar aberta; só o menu não conta.
- Um processo que o Android mantém depois que você fecha um jogo nunca aparece como rodando nem gera pergunta.

## Para que o Shizuku é usado

O Retomar é o principal motivo, mas, com o Shizuku rodando e o Tandem autorizado, outros recursos também o usam. Sem ele, cada um simplesmente fica indisponível (a configuração diz **Requer Shizuku**), e o resto funciona.

| Recurso | Sem o Shizuku |
| --- | --- |
| [Retomar](#what-resume-does), o selo **● Em execução**, o seletor de jogos | Os jogos começam do zero |
| **Fechar o jogo anterior**, **Perguntar antes de fechar um jogo**, **Fechar jogo** no companheiro | O Tandem nunca fecha jogos |
| A **captura** do companheiro e a **+ Captura** nas [Notas](notes.md) | Sem capturas pela tela inferior |
| O **clipe** do companheiro começar sem pedir permissão | O Android pede o microfone e a captura de tela |
| O teclado e o trackpad do [Deck](ayn-thor.md#while-you-play) | O Deck diz **Requer Shizuku** |
| [Perfis de desempenho](ayn-thor.md#performance-profiles) nos portáteis AYN | As linhas dizem **Requer Shizuku** |
| [Mover apps](apps.md#moving-an-open-app) entre telas segurando Voltar | Indisponível |
| [Jogar com um controle](controls.md#play-with-a-controller-passthrough) (ou root) | Um controle novo precisa ser mapeado em cada emulador |
| Blocos de Wi-Fi, Bluetooth e modo avião alternados na hora nas configurações rápidas | Os blocos abrem a tela do Android |
| Dar a si mesmo o acesso a notificações e ao Não perturbe | Você permite nas configurações do Android |
| Instalar uma atualização do Tandem sem perguntar | O Android pede confirmação |
| Dar a si mesmo a permissão de controle do Eden Duo, para o botão **Tela do jogo** | O Tandem não consegue se conceder |
| [Peanuts Native](switch.md#peanuts-native): jogos de Switch nativos e **Compilar versão nativa** | Os jogos de Switch rodam no Eden Duo ou no Eden |
| O **Fechar junto com o jogo** de um app companheiro | O app continua aberto |
| **Offline para jogos ocultos** ([modo privado](privacy.md#private-mode)) | Indisponível |
| **Pausar jogos ao dormir** (precisa do Shizuku **como root**) | Os jogos continuam rodando com a tela apagada |
| A [sincronização de saves do Switch](switch.md#one-save-across-eden-duo-and-peanuts-native) (precisa de root) | Cada app guarda o próprio save |

## Como configurar

Uma configuração única, mais um reinício rápido do Shizuku depois de cada vez que o aparelho reinicia.

1. Instale o Shizuku e abra-o.
2. Inicie-o. Sem root, use a opção de início por depuração sem fio e siga o pareamento (o Wi-Fi é preciso para iniciar, não para continuar rodando).
3. Autorize o Tandem: na tela de configuração do Tandem (passo **Retomar jogos**), se o Shizuku já estiver rodando, ou depois, na lista de apps autorizados do Shizuku.
4. **Configurações › Jogo e sistema › Jogando › Retomar jogos em execução** mostra **Pronto** quando funcionar.

> [!IMPORTANT]
> Na maioria dos aparelhos o Shizuku não sobrevive a um reinício: inicie-o de novo depois de reiniciar.

## Como o Tandem decide

O que acontece quando você inicia um jogo com outro ainda aberto.

Um emulador segura um jogo por vez, qualquer que seja o sistema: o RetroArch roda todos os núcleos, e o GameNative ou o Winlator rodam todos os jogos de PC. Jogos em emuladores **diferentes** podem ficar abertos lado a lado.

Quando você aperta <kbd>A</kbd> em um jogo, o Tandem:

1. Pergunta ao Shizuku se o emulador do jogo está rodando.
2. Se estiver, e o último jogo que o Tandem abriu nele for este, traz para a frente. Isso é retomar.
3. Se estiver rodando um jogo **diferente**, fecha o emulador primeiro e depois inicia o novo. Alguns emuladores ignoram um jogo novo com outro aberto, então é o único jeito confiável de trocar.
4. Com **Fechar o jogo anterior** ativado, fecha também todos os outros emuladores abertos.
5. Senão, inicia o jogo normalmente.

> [!WARNING]
> Os passos 3 e 4 fecham emuladores como o **Forçar parada** do Android. O que não foi salvo nesses jogos se perde.
> Salve antes, ou use os save states do emulador.

### Fechar o jogo anterior

**Configurações › Jogo e sistema › Jogando › Fechar o jogo anterior** (ativado por padrão) fecha os outros emuladores quando você inicia um jogo, para que um jogo em segundo plano não gaste memória e bateria. Desative para manter jogos em emuladores diferentes abertos; o [seletor de jogos](controls.md) (segure <kbd>Select</kbd>) os lista.

### O Tandem pergunta antes

Antes de fechar um jogo que ele abriu, o Tandem pergunta. Se um jogo aberto por ele ainda roda e iniciar o escolhido o fecharia, uma pergunta nomeia o jogo aberto (ou cada um, com capa e tempo da sessão):

| Botão | O que faz |
| --- | --- |
| **Retomar** o jogo aberto (destacado primeiro) | Volta para ele. Nada é fechado. |
| **Fechar e iniciar** o jogo novo | Aperte <kbd>A</kbd> duas vezes. O aberto é fechado e o novo começa. |
| **Cancelar** (<kbd>B</kbd>) | Volta à biblioteca. |
| **Não perguntar de novo** (<kbd>Y</kbd>) | Para de perguntar. Nada é fechado desta vez; aperte <kbd>A</kbd> de novo para iniciar. |

Isso vale em qualquer lugar onde você inicia um jogo: grades, busca, coleções, Próximos, o painel do Start, o seletor de jogos e widgets. **Configurações › Jogo e sistema › Jogando › Perguntar antes de fechar um jogo** traz a pergunta de volta ou a desliga.

<details>
<summary>Quando o Tandem fecha sem perguntar</summary>

O Tandem só pergunta sobre jogos que ele mesmo abriu, pois só esses podem ter progresso a perder.

- Um emulador que você abriu por conta própria, ou reiniciou depois que o Tandem abriu um jogo nele, é fechado em silêncio: o menu ou as configurações não têm nada a salvar.
- Quando o arquivo do jogo foi apagado depois, a pergunta nomeia o emulador, para nunca citar um jogo que não existe.
- No modo privado, um jogo oculto aparece apenas como **Um jogo oculto ainda está em execução**.

</details>

## Solução de problemas

**O selo nunca aparece.** Se **Retomar jogos em execução** disser **Permitir no Shizuku**, o Shizuku não está rodando ou o Tandem não está autorizado nele.

**O jogo reiniciou mesmo assim.** O Android pode ter fechado o emulador em segundo plano para liberar memória, ou o emulador encerra quando você sai; procure nas configurações dele uma opção de pausar em segundo plano.

**Um jogo ficou em uma janela pequena.** Um app que encolhe para picture-in-picture quando você aperta <kbd>Home</kbd> (o Moonlight, com essa opção, mantém um [jogo transmitido](streaming.md) conectado assim) ainda está rodando. Apertar <kbd>A</kbd> no jogo reabre a janela em tela cheia; nada reinicia.

**Retomou a coisa errada.** O Tandem só conhece o último jogo que ele abriu naquele emulador. Se você abriu outro por dentro do emulador, feche o emulador e escolha o jogo de novo.
