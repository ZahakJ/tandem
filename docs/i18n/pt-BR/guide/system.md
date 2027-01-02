# Sistema: memória e armazenamento

**Sistema** mostra o que está rodando no portátil e o que ocupa o armazenamento, e deixa você fechar apps e apagar
arquivos. É útil quando algo que você abriu fora do Tandem continua rodando: a página Retomar do Tandem só conhece os
jogos que ele iniciou, o Sistema vê tudo.

Abra com <kbd>A</kbd> no widget **Armazenamento** ou **Monitor do sistema** (cada um abre a própria aba), por **Start ›
Memória e armazenamento**, ou busque por ele (<kbd>X</kbd> e depois "system", "ram" ou "storage"). Ele não vem na
grade do início: <kbd>Y</kbd> em um espaço vazio › **Novo ›** › **App do Tandem…** o coloca lá.

<kbd>L1</kbd> e <kbd>R1</kbd> alternam entre as três abas: Memória, Armazenamento e **Monitor**, o [Monitor do Tandem](monitor.md) (a taxa de quadros real e o que segura um jogo). A tela inferior mostra o app ou arquivo destacado, ou um
resumo da aba inteira; no Monitor, um panorama ao vivo da memória livre, dos apps que mais ocupam e do espaço livre.

O Sistema vê os outros apps pelo [acesso ao dispositivo](resume.md), como o Retomar. Sem ele, a Memória mostra só o Tandem e o
Armazenamento não mede apps nem dados de emuladores; os dois avisam.

## Memória

![Sistema na aba Memória: um anel com 60% em uso e 4,9 GB livres de 12 GB, um gráfico do último minuto, a memória usada, o cache e o swap; à direita o que está aberto: Coral Quest em segundo plano, Tandem na frente, o próprio Android e dois apps.](../../../../site/assets/screenshots/guide/system-memory.webp "Memória")

- **Memória livre** é o que os apps podem usar agora (o número "disponível" do próprio Android, incluindo o cache que
  ele pode devolver). O gráfico mostra o último minuto. Atualiza cerca de uma vez por segundo enquanto você usa o
  Tandem e pausa quando você o deixa quieto, então não custa nada em segundo plano.
- **A lista** traz todos os apps abertos, do maior para o menor: jogos e emuladores com a arte do jogo, apps que você
  abriu fora do Tandem e serviços do próprio Android. Cada um mostra se está **Em primeiro plano**, **Rodando** (visto
  ou ouvido, como música), **Em segundo plano** ou **Em cache** (guardado só para abrir mais rápido).
- **Os tamanhos** são a parte justa de cada app: o que vários apps usam juntos é dividido entre eles, então a lista soma
  o que está mesmo em uso. **Núcleo do sistema** é o que o kernel e os drivers do Android ocupam, e não pertence a nenhum
  app. Medir leva até um segundo, então isso é feito ao abrir a página e depois cerca de uma vez por minuto;
  <kbd>Select</kbd> mede de novo.
- <kbd>A</kbd> traz um app de volta para a frente, na janela dele.
- <kbd>Y</kbd> o fecha. Aperte duas vezes: fechar um jogo perde o que não foi salvo.
- <kbd>X</kbd> fecha todo app em segundo plano que não seja jogo nem emulador. Os apps em uso (na frente, tocando
  música) continuam abertos.
- Um cadeado marca o que o Tandem nunca fecha: o próprio Tandem, partes do Android (interface do sistema, Google Play
  Services, Shizuku), o seu teclado e o seu app de início. A tela inferior diz o motivo.

## Armazenamento

![O Sistema na aba Armazenamento: 113 GB livres com uma barra colorida e a lista do que ocupa o espaço (Jogos, Jogos de PC, Arte e vídeos, Dados de emuladores, Tandem); à direita os Locais: Armazenamento interno, ROMs, Maiores arquivos, Caches de emuladores e Caches de shaders antigos, cada um com o tamanho.](../../../../site/assets/screenshots/guide/system-storage.webp "Armazenamento")

- **Espaço livre** e uma barra do que ocupa o resto: **Jogos** (as pastas de jogos, por sistema), **Jogos de PC**,
  **Arte e vídeos** (o que o Tandem baixou), **Dados de emuladores**, **Tandem**, **Apps** e **Outros**. <kbd>A</kbd> em
  um deles vai até onde o espaço está.
- Os tamanhos são medidos em segundo plano com a aba aberta e guardados para a próxima vez. <kbd>Select</kbd> mede de novo.
- **Locais**: o armazenamento inteiro e a pasta de jogos para navegar, **Maiores arquivos**, **Caches de emuladores**,
  **caches antigos de shaders** (sem uso há 30 dias) e **Cache do Tandem**.
- **Navegação**: pastas primeiro, com os tamanhos conforme são medidos. <kbd>A</kbd> abre uma pasta, <kbd>B</kbd>
  volta, <kbd>X</kbd> ordena por tamanho, nome ou data.
- **Exclusão**: <kbd>Y</kbd> › **Excluir…** e depois segure <kbd>A</kbd>. A pergunta diz o que vai embora e quanto
  espaço libera. O arquivo de um jogo é apagado como na exclusão de jogo, então ele sai da biblioteca com as partes dele.

Algumas coisas não podem ser apagadas aqui: o armazenamento inteiro, uma pasta de jogos que o Tandem lê (ou uma pasta
que contenha uma), as pastas do próprio Android (DCIM, Download e afins: o conteúdo delas pode), os dados do Tandem e
tudo o que os apps guardam em `Android/`, exceto caches de emuladores. Limpar um cache pergunta mais uma vez: o
emulador o recria, então um jogo pode engasgar um pouco na primeira vez depois.
