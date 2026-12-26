# Seus jogos no seu PC: a Loja

Guarde seus próprios jogos no PC, veja-os no portátil como numa loja e baixe os que quiser, quando quiser. Nada está à venda: a Loja só mostra os jogos que você colocou no seu PC.

> [!NOTE]
> Desativado até você conectar um PC. Até lá, o Tandem não pede nada a ninguém por causa disso, e nada fica rodando.

Há dois jeitos de conectar. **Uma pasta no seu PC** é o simples: um programa gratuito e um comando. **RomM** é para quem já tem um servidor [RomM](https://romm.app).

## Conectar uma pasta do seu PC

1. No PC, instale o [rclone](https://rclone.org/install/) (um programa pequeno para Windows, macOS e Linux; sem conta).
2. Coloque seus jogos numa pasta só, com uma pasta para cada sistema: `Games/snes`, `Games/psx`… Os nomes são os que o Tandem conhece da pasta `ROMs` ([todos os sistemas e seus nomes](platforms.md)).
3. No portátil, abra a Loja e aperte **Conectar** (ou **Configurações › Biblioteca e arte › Jogos do PC › Conectar seu PC**), e escolha **Em uma pasta do meu PC**. O Tandem guia você passo a passo: <kbd>A</kbd> avança e <kbd>B</kbd> volta.
4. No PC, abra o Terminal e digite o comando que o Tandem mostra, com a sua pasta de jogos no lugar de `"Games"`. Você pode arrastar a pasta para o Terminal em vez de digitar onde ela fica.

   ```sh
   rclone serve webdav "Games" --read-only --dir-cache-time 10s --addr :8080 --user tandem --pass <a senha que o Tandem mostra>
   ```

   Deixe rodando enquanto quiser acessar seus jogos. No Windows, permita em redes privadas quando o firewall perguntar.
5. O Tandem procura seu PC no seu Wi-Fi. Escolha-o quando aparecer, ou use **Digitar o endereço**, com a porta: `192.168.1.20:8080`. (Windows: `ipconfig`; macOS e Linux: as configurações de rede, ou `ip addr`.)
6. O Tandem avisa uma vez que o endereço não tem criptografia, depois conecta e diz quantos jogos encontrou.

O Tandem cria uma senha só para isso. **Nome e senha**, na página do comando, muda a senha, ou a porta se outro programa já usa a 8080.

Com `--read-only`, nada no seu PC pode ser alterado ou apagado por essa conexão, nem pelo Tandem nem por mais ninguém.

Jogos novos aparecem quando o rclone percebe, até cinco minutos depois de copiados. Acrescente `--dir-cache-time 10s` ao comando para vê-los antes.

### Se o firewall do PC atrapalhar

O Tandem diz **Seu PC não responde** quando o PC descarta a conexão. Libere a porta só para a sua rede de casa. Use a porta do seu comando, ou a do RomM.

**Windows:** confira se a sua rede de casa está como **Privada** (Configurações › Rede e Internet). Depois, no PowerShell aberto como administrador:

```powershell
New-NetFirewallRule -DisplayName "Tandem games" -Direction Inbound -Action Allow -Protocol TCP -LocalPort 8080 -Profile Private -RemoteAddress LocalSubnet
```

Se um dia você clicou em **Cancelar** quando o firewall perguntou, o Windows continua bloqueando o rclone: em **Permitir um aplicativo pelo Firewall do Windows**, marque **Privada** para o rclone e deixe **Pública** desmarcada.

**macOS:** só se o firewall estiver ligado. Em **Ajustes do Sistema › Rede › Firewall › Opções**, adicione o rclone e escolha **Permitir conexões de entrada**. O macOS libera um programa em todas as redes, então feche o rclone quando levar o Mac para outro lugar.

**Linux:** troque `192.168.1.0/24` pela sua rede e use as linhas do firewall que você tem.

```sh
# ufw (Ubuntu, Mint…)
sudo ufw allow from 192.168.1.0/24 to any port 8080 proto tcp
# firewalld (Fedora…)
sudo firewall-cmd --permanent --add-rich-rule='rule family="ipv4" source address="192.168.1.0/24" port port="8080" protocol="tcp" accept'
sudo firewall-cmd --reload
```

```nix
# NixOS, configuration.nix
networking.firewall.extraCommands = "iptables -A nixos-fw -p tcp -s 192.168.1.0/24 --dport 8080 -j nixos-fw-accept";
```

Tem uma VPN ligada no portátil ou no PC? Ative a opção dela para a rede local (costuma se chamar **acesso à LAN** ou **descoberta de rede local**).

### Com criptografia

Na rede da sua casa, uma senha que você não usa em nenhum outro lugar costuma bastar. Para criptografar tudo também, crie um certificado uma vez e entregue-o ao rclone:

```sh
openssl req -x509 -newkey rsa:2048 -nodes -days 3650 -subj "/CN=my-pc" -keyout key.pem -out cert.pem
openssl x509 -in cert.pem -noout -fingerprint -sha256
rclone serve webdav . --read-only --dir-cache-time 10s --addr :8443 --user tandem --pass <senha> --cert cert.pem --key key.pem
```

Digite o endereço com `https://` na frente. O Tandem mostra o código do certificado: aceite se for o mesmo que o segundo comando mostrou. A partir daí, o Tandem só fala com esse certificado, e para se um dia ele mudar.

## Conectar o RomM

RomM 4.8 ou mais novo.

1. Na Loja, aperte **Conectar** (ou **Configurações › Biblioteca e arte › Jogos do PC › Conectar seu PC**), escolha **RomM** e digite o endereço.
2. RomM 5.4 e mais novos: escaneie a imagem com um celular conectado ao RomM, ou abra a página que o Tandem mostra e digite o código. Versões anteriores, ou se preferir: **De outro jeito** e depois **Digitar um código do RomM** (seu perfil › **Client API Tokens** › **Pair device**), ou **Colar uma chave** criada ali.

O Tandem só pede permissão para ler seus jogos, as imagens deles, suas plataformas e suas coleções. Nunca pede sua senha do RomM. Títulos, descrições e capas vêm do RomM; o que você muda ou busca no Tandem vem primeiro.

## A Loja

Abra pela barra do sistema no alto da tela inicial, por **Configurações › Biblioteca e arte › Jogos do PC › Abrir a Loja**, ou pelas ferramentas do menu Start.

![A Loja com um PC inventado: primeiro Adicionados há pouco, depois uma fileira de jogos por sistema.](../../../../site/assets/screenshots/guide/shop.webp "A Loja")
![A tela de baixo da Loja: a arte e os detalhes do jogo destacado.](../../../../site/assets/screenshots/guide/shop-bottom.webp "Um jogo do seu PC")

| Botão | O que faz |
| --- | --- |
| <kbd>A</kbd> | Baixa o jogo, joga se ele já estiver no dispositivo, ou mostra o download |
| <kbd>X</kbd> | Procura |
| <kbd>L1</kbd> / <kbd>R1</kbd> | Passa de um sistema para outro |
| <kbd>Y</kbd> | O menu de um download, na página Downloads |
| <kbd>B</kbd> | Voltar |

O jogo em destaque ocupa o alto da página com a arte, o tamanho e se ele já está aqui. **Adicionados há pouco** vem primeiro, depois uma fileira por sistema; **Ver tudo** abre o resto. Os botões acima das fileiras mostram todos os jogos, só os que ainda estão no PC, ou os do dispositivo.

Os jogos mostram as capas sozinhos: a arte que já está no dispositivo ou, se não houver, a imagem que o seu PC tem (uma capa do RomM, ou uma guardada com os jogos: `Some Game.png` ao lado do jogo, `cover.jpg` na pasta dele, o `downloaded_media` do ES-DE ou o que um `gamelist.xml` indicar). Para os outros, o Tandem pergunta uma vez se as suas [fontes de imagens](scraping.md) podem procurar; **Configurações › Biblioteca e arte › Jogos do PC › Buscar capas** muda isso depois. A capa vem junto quando você baixa o jogo. **Buscar arte e detalhes** encontra todo o resto, como nos jogos do dispositivo.

## Na sua biblioteca

Os jogos do seu PC também aparecem nos sistemas deles, nas coleções e na busca, em todos os layouts, com uma nuvenzinha. Um jogo que está nos dois lugares aparece uma vez só, como o do dispositivo: o Tandem se guia pelo nome do arquivo no mesmo sistema, pelo ID do título, pelo hash quando o servidor informa, ou pelo nome, se a região, o disco e afins não disserem outra coisa.

- <kbd>Y</kbd> numa lista › **Na biblioteca** mostra todos os jogos, os deste dispositivo ou os do PC, até o Tandem fechar.
- **Jogos do PC na biblioteca** desativado deixa os jogos que você não tem só na Loja.
- Enquanto o PC não puder ser alcançado, os jogos dele ficam apagados, com a nuvem riscada. Os jogos do dispositivo nunca são afetados.

## Baixar um jogo

<kbd>A</kbd> mostra o tamanho, quanto sobra livre e para onde vai; **Baixar** começa. Um anel no bloco do jogo vai se enchendo enquanto ele chega. Um download por vez; os outros esperam na ordem.

- Os downloads continuam enquanto você joga ou usa outros apps, e seguem de onde pararam depois de uma queda ou de reiniciar. Você pode desligar as telas e deixar o portátil de lado. Se o seu PC sumir por alguns minutos, eles esperam e continuam quando o Tandem o encontrar de novo; com 15% de bateria ou menos, esperam o carregador.
- **Downloads** (pela Loja) diz de cada jogo o que está acontecendo, e por quê se ele parar. <kbd>A</kbd> sempre faz o que ajuda: pausar, continuar, liberar espaço, conectar de novo. <kbd>Y</kbd> tem o resto, como passar um para a frente.
- Tudo o que o jogo precisa vem junto: discos, faixas, pastas. Um `.zip` de um sistema cujos emuladores não sabem ler é descompactado. Arquivos `.7z` e `.rar` ficam como estão, e só aparecem nos sistemas que os aceitam.
- Nada que já está no dispositivo é substituído. Se houver um arquivo com aquele nome, o Tandem avisa e para.
- 200 MB ficam sempre livres.

**Salvar jogos em** escolhe para qual pasta vão os jogos novos: a `ROMs` do Tandem, ou uma que você adicionou, como num cartão SD.

Para tirar um jogo do dispositivo, <kbd>Y</kbd> › **Editar jogo** › **Remover deste dispositivo**. Ele continua no PC e volta a aparecer com a nuvem. Para manter o ícone, o tempo de jogo e as pastas como estão, [arquive-o](library.md#archiving-a-game).

## Guarde seus saves no PC

Seus saves podem ser os mesmos em todos os dispositivos, com uma pasta no seu próprio PC. Fica desativado até você ativar.

1. Crie no PC uma pasta vazia para os saves. Não use a dos seus jogos.
2. Rode o comando que o Tandem mostra, ao lado do comando dos jogos:

   ```
   rclone serve webdav "Saves" --addr :8081 --user tandem --pass <a senha que o Tandem mostra>
   ```

3. Ative os saves no Tandem. Ele encontra a pasta no mesmo PC.

Dá para escrever nesta pasta, por isso ela tem senha própria. Seus jogos continuam só para leitura. Antes de um jogo começar, o Tandem procura por um instante um save mais novo; se o PC estiver desligado, o jogo simplesmente começa. Se um save mais novo levar mais de uns três segundos para chegar, o Tandem mostra quanto já veio: espere, ou aperte <kbd>A</kbd> para jogar com o save deste dispositivo. Ao fechar, o save vai para o PC. Se os dois mudaram, o Tandem pergunta qual manter, marca o mais recente e guarda o outro também. Dois dispositivos com o mesmo nome se distinguem por um código curto; dê um nome a cada um nas configurações do Android para vê-lo no lugar.

![As duas telas quando um save mudou em dois lugares: Qual save você quer manter? para Coral Quest, com Este dispositivo e Outro dispositivo lado a lado, cada um com data e tamanho, o mais novo marcado, e Decidir depois embaixo.](../../../../site/assets/screenshots/guide/save-question.webp "Qual save você quer manter? (ilustração)")
![Saves anteriores de Coral Quest: três saves numa lista, cada um com a data, o dispositivo de onde veio e o tamanho.](../../../../site/assets/screenshots/guide/save-earlier.webp "Saves anteriores (ilustração)")

| Compatível | |
|---|---|
| RetroArch | mGBA, Gambatte, Gearboy, SameBoy, gpSP, VBA-M, Snes9x, bsnes, FCEUmm, Nestopia, Mesen, Mesen-S, Genesis Plus GX, PicoDrive, Mupen64Plus-Next, ParaLLEl N64, PCSX-ReARMed. Jogos em disco não, exceto PlayStation |
| melonDS | Saves ao lado do jogo |

Outros emuladores e save states não são compatíveis. O Tandem avisa no jogo. O RomM ainda não guarda estes saves.

## Se algo der errado

| O Tandem diz | O que fazer |
| --- | --- |
| Nada compartilhado aí | O PC está ligado e o rclone ainda rodando? Os dois estão na mesma rede? O firewall deixa o rclone passar? |
| Seu PC não responde | O mais provável é o firewall: [libere a porta](#if-your-pcs-firewall-is-in-the-way). Uma VPN pode causar o mesmo |
| A senha não confere | Copie o comando de novo: cada conexão nova tem a própria senha |
| Essa não é a sua pasta de jogos | Outra coisa usa essa porta. Escolha outra em `--addr`, e no endereço |
| Sem criptografia, só funcionam endereços da sua rede | Fora de casa, use `https://`, ou uma rede privada como o Tailscale |
| Arquivos ignorados | O nome não pode ser usado no Android ou num cartão SD (`:`, `?`, um nome que termina em ponto…). Renomeie no PC |
| Alguns jogos não foram encontrados | Seu PC está ligado, mas o disco com esses jogos não. Quando ele voltar, os jogos e os downloads continuam sozinhos. Se você os apagou, escolha **Jogos não encontrados** › **Tirar da lista**; depois de 7 dias eles saem sozinhos |

O PC mudou de endereço? Abra a Loja: o Tandem procura na mesma rede e pergunta **Este é o seu PC?** Aperte **Conectar** e tudo continua. Senha nova? **Configurações › Biblioteca e arte › Jogos do PC › Conectar de novo** mostra seu comando de novo. Sua lista e seus downloads ficam.

## O que o Tandem envia, e guarda

O Tandem só fala com o endereço que você digitou ou escolheu, e só enquanto um PC está conectado: quando você abre o Tandem (no máximo a cada 15 minutos), quando pede para ele olhar, e quando baixa um jogo. Ele não segue nenhum endereço que leve a outro lugar. A senha ou a chave é selada com o keystore do Android num arquivo que nunca entra nos backups do Tandem nem do Android, e é retirada dos relatórios de erro. No [modo privado](privacy.md#private-mode) nada é enviado, e um download em andamento para onde está.

**Procurar seu PC** só acontece enquanto essa página está aberta, ou enquanto a Loja está aberta e o PC não está onde estava. O Tandem pergunta aos endereços da sua própria rede Wi-Fi (254 no máximo, por 25 segundos no máximo, e só na porta do comando) se eles compartilham uma pasta. Ele não envia nome nem senha, nunca passa por uma VPN, e no modo privado não procura nada. Sem criptografia, nenhuma resposta prova que vem do seu PC, então um endereço novo só recebe sua senha depois que você diz sim; um PC com certificado que você aceitou prova isso antes. E um endereço que não responde mais como o seu PC não recebe nada.

**Desconectar seu PC** esquece o endereço, a senha, a lista e as imagens. Os jogos do dispositivo ficam.
