# Importar do Cocoon e do ES-DE

Mudar para o Tandem não deve custar os títulos, descrições, favoritos e tempo de jogo que você juntou em outro lugar. O Tandem lê os arquivos `gamelist.xml` que o ES-DE grava e o Cocoon exporta, e os junta à própria biblioteca.

## Quando acontece

A importação roda sozinha uma vez, e de novo sempre que você pedir:

- **Automaticamente, uma vez,** na primeira vez que o Tandem verifica os jogos.
- **Quando você pedir,** em **Configurações › Tandem › Seus dados › Importar detalhes dos jogos**. Rode de novo depois de buscar arte de mais jogos no ES-DE ou de fazer um novo backup no Cocoon.

A importação nunca altera os arquivos que lê, e o seu frontend antigo continua funcionando.

## Onde o Tandem procura

Para cada sistema, o Tandem olha estes lugares e usa todos os arquivos que achar:

| Origem | Local |
| --- | --- |
| Uma gamelist ao lado dos jogos | `ROMs/<system folder>/gamelist.xml` |
| ES-DE | `ES-DE/gamelists/<system>/gamelist.xml` no armazenamento interno ou em um cartão SD |
| Cocoon | A pasta `ROMs/backups/cocoon_backup_*` mais nova, em `categories/metadata/<system>/gamelist.xml` |

`<system>` é o `id` do sistema ou um dos nomes `art` dele no [`platforms.json`](platforms.md), então para o 3DS tanto `n3ds` quanto `3ds` funcionam.

> [!TIP]
> Para importar do Cocoon, faça primeiro um backup no Cocoon e confira que ele foi salvo em `ROMs/backups/`.

## A arte do ES-DE fica onde está

O Tandem mostra as imagens, os vídeos e os manuais que o ES-DE buscou direto da pasta do ES-DE. Nada é copiado, e o Tandem nunca grava, renomeia nem apaga nada lá.

- **Onde:** `ES-DE/downloaded_media` na raiz do armazenamento interno ou de um cartão SD, ou a pasta definida no ES-DE como **Game media directory**.
- **O que você buscar depois no ES-DE** aparece após a próxima verificação, sem importar nada.
- **O que é seu vem primeiro:** a arte que você escolheu no Tandem, depois a das suas pastas de jogos e de `ROMs/downloaded_media`, e então a do ES-DE.

Não quer tudo? **ES-DE e Cocoon**, nos ajustes da biblioteca, tem um botão para as imagens, os vídeos e os detalhes de cada app. O que está desligado não é lido nem mostrado; nada é apagado e ligar de novo traz tudo de volta. Favoritos e tempo de jogo ficam.

## O que vem junto

Cada entrada `<game>` é associada a um jogo da biblioteca pelo **nome do arquivo**, então os arquivos precisam ser os mesmos que o outro frontend viu. Títulos, descrições, gêneros, favoritos, histórico de jogo e arte vêm juntos.

<details>
<summary>Qual campo da gamelist preenche qual campo do Tandem</summary>

| Campo do Tandem | Lido de |
| --- | --- |
| Título | O título do Cocoon, ou `name` |
| Descrição | `desc` |
| Gêneros | `genre`, separado em `;`, `,` e `/` |
| Desenvolvedora, distribuidora | `developer`, `publisher` |
| Ano | os quatro primeiros dígitos de `releasedate` |
| Jogadores, nota | `players`, `rating` |
| Favorito, oculto | `favorite`, `hidden` |
| Vezes jogado, jogado por último | `playcount`, `lastplayed` |
| Tempo de jogo | O tempo de jogo do Cocoon |
| Capa | A capa local do Cocoon, ou `image`, ou `thumbnail` |
| Arte principal | A arte principal local do Cocoon, ou `fanart` |
| Logo | O logo local do Cocoon, ou `marquee` |
| Captura de tela | A captura de jogo ou de título do Cocoon, ou `screenshot` |

Os caminhos de arte podem ser relativos à gamelist (`./media/…`), começar com `~/`, ser absolutos ou ser links de conteúdo no armazenamento interno. O Tandem só guarda um caminho se o arquivo existir de fato.

</details>

## O que vale quando os dois têm um valor

O Tandem nunca sobrescreve o que já tem:

- **Texto e arte** (títulos, descrições, gêneros e assim por diante): o valor do Tandem fica, se existir; a importação só preenche lacunas.
- **Favorito e oculto**: um jogo é favorito se qualquer um dos lados disser isso na primeira importação; as seguintes deixam os favoritos como você marcou no Tandem. O oculto funciona assim em toda importação: uma gamelist pode ocultar um jogo, mas nunca reexibir.
- **Vezes jogado, tempo de jogo e jogado por último**: vale o maior, então o histórico dos dois lugares não é contado em dobro nem se perde.

## Temas do Cocoon

O visual do Cocoon também pode vir junto.

Pacotes de tema que você baixou no Cocoon (em `ROMs/themes`) aparecem sozinhos em **Configurações › Do seu jeito › Descobrir › Pacotes de tema**, com papéis de parede, ícones de sistema, artes e logos. Você também pode importar um pacote de uma pasta ou de um `.zip`. Veja [Temas](themes.md) para saber o que o Tandem lê de um pacote, e o [exemplo do formato](../../../example-cocoon-theme.json).

**Configurações › Tandem › Seus dados › Importar configuração do Cocoon** vai além: do backup mais novo do Cocoon, traz a arrumação da grade do início, as pastas, o pacote de tema e os valores de aparência. **Desfazer importação do Cocoon** põe tudo de volta como estava.

## O caminho inverso

Sair é igualmente fácil. Os dados do Tandem são JSON puro: **Configurações › Tandem › Seus dados › Fazer backup** os grava em uma pasta com data em `ROMs/tandem/backup/`, e qualquer ferramenta consegue ler. Veja [Backup e restauração](library.md#back-up-and-restore).
