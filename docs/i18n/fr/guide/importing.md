# Importer depuis Cocoon et ES-DE

Passer à Tandem ne devrait pas te coûter les titres, descriptions, favoris et heures de jeu accumulés ailleurs. Tandem lit les fichiers `gamelist.xml` qu’écrit ES-DE et qu’exporte Cocoon, et les fusionne avec sa propre bibliothèque.

## Quand ça se passe

L’import se lance tout seul une fois, puis chaque fois que tu le demandes :

- **Automatiquement, une fois,** la première fois que Tandem analyse tes jeux.
- **Quand tu veux,** avec **Paramètres › Tandem › Tes données › Importer les infos des jeux**. Relance-le après avoir scrapé d’autres jeux dans ES-DE, ou après une nouvelle sauvegarde Cocoon.

L’import ne touche jamais aux fichiers qu’il lit, et ton ancien frontend continue de marcher.

## Où Tandem regarde

Pour chaque système, Tandem vérifie ces emplacements et utilise tous les fichiers qu’il trouve :

| Source | Emplacement |
| --- | --- |
| Un gamelist à côté des jeux | `ROMs/<system folder>/gamelist.xml` |
| ES-DE | `ES-DE/gamelists/<system>/gamelist.xml` sur le stockage interne ou une carte SD |
| Cocoon | Le dossier `ROMs/backups/cocoon_backup_*` le plus récent, dans `categories/metadata/<system>/gamelist.xml` |

`<system>` est l’`id` du système ou l’un de ses noms `art` dans [`platforms.json`](platforms.md) : pour la 3DS, `n3ds` et `3ds` marchent tous les deux.

> [!TIP]
> Pour importer depuis Cocoon, fais d’abord une sauvegarde dans Cocoon et vérifie qu’elle est bien enregistrée dans `ROMs/backups/`.

## Les visuels d’ES-DE restent où ils sont

Tandem affiche les images, vidéos et manuels scrapés par ES-DE directement depuis le dossier d’ES-DE. Rien n’est copié, et Tandem n’y écrit, n’y renomme et n’y supprime jamais rien.

- **Où :** `ES-DE/downloaded_media` à la racine du stockage interne ou d’une carte SD, ou le dossier choisi dans ES-DE sous **Game media directory**.
- **Ce que tu scrapes ensuite dans ES-DE** apparaît après l’analyse suivante, sans import.
- **Les tiens passent d’abord :** les visuels choisis dans Tandem, puis ceux de tes dossiers de jeux et de `ROMs/downloaded_media`, puis ceux d’ES-DE.

Tu ne veux pas tout ? **ES-DE et Cocoon**, dans les réglages de la bibliothèque, a un interrupteur pour les images, les vidéos et les infos de chaque appli. Ce qui est désactivé n’est plus lu ni affiché ; rien n’est supprimé et tout revient quand tu réactives. Les favoris et le temps de jeu restent.

## Ce qui est repris

Chaque entrée `<game>` est associée à un jeu de ta bibliothèque par son **nom de fichier** : il faut donc que ce soient les mêmes fichiers que ceux qu’a vus l’autre frontend. Titres, descriptions, genres, favoris, historique de jeu et visuels, tout est repris.

<details>
<summary>Quel champ du gamelist remplit quel champ de Tandem</summary>

| Champ de Tandem | Lu dans |
| --- | --- |
| Titre | Le titre propre à Cocoon, ou `name` |
| Description | `desc` |
| Genres | `genre`, découpé sur `;`, `,` et `/` |
| Développeur, éditeur | `developer`, `publisher` |
| Année | les quatre premiers chiffres de `releasedate` |
| Joueurs, note | `players`, `rating` |
| Favori, masqué | `favorite`, `hidden` |
| Nombre de parties, dernière partie | `playcount`, `lastplayed` |
| Temps de jeu | Le temps de jeu de Cocoon |
| Jaquette | La jaquette locale de Cocoon, ou `image`, ou `thumbnail` |
| Bannière | La bannière locale de Cocoon, ou `fanart` |
| Logo | Le logo local de Cocoon, ou `marquee` |
| Capture | La capture de jeu ou d’écran titre de Cocoon, ou `screenshot` |

Les chemins des visuels peuvent être relatifs au gamelist (`./media/…`), commencer par `~/`, être absolus, ou être des liens de contenu vers le stockage interne. Tandem ne garde un chemin que si le fichier est vraiment là.

</details>

## Qui l’emporte quand les deux ont une valeur

Tandem n’écrase jamais ce qu’il a déjà :

- **Texte et visuels** (titres, descriptions, genres, etc.) : la valeur de Tandem reste s’il en a une ; l’import ne fait que combler les trous.
- **Favori et masqué** : au premier import, un jeu est favori si l’un des deux côtés le dit ; les imports suivants laissent les favoris tels que tu les as réglés dans Tandem. Masqué marche de la même façon à chaque import : un gamelist peut masquer un jeu, mais jamais le réafficher.
- **Nombre de parties, temps de jeu et dernière partie** : la plus grande valeur gagne, pour que l’historique des deux côtés ne soit ni compté deux fois, ni perdu.

## Les thèmes de Cocoon

Ton look Cocoon peut venir aussi.

Les packs de thèmes téléchargés dans Cocoon (dans `ROMs/themes`) apparaissent d’eux-mêmes dans **Paramètres › À ta façon › Découvrir › Packs de thèmes**, avec leurs fonds d’écran, icônes des systèmes, bannières et logos. Tu peux aussi importer un pack depuis un dossier ou un `.zip`. Ce que Tandem lit dans un pack est dans [Thèmes](themes.md), avec l’[exemple du format](../../../example-cocoon-theme.json).

**Paramètres › Tandem › Tes données › Importer la config Cocoon** va plus loin : depuis ta sauvegarde Cocoon la plus récente, il reprend l’agencement de la grille de l’accueil, les dossiers, le pack de thème et les réglages d’apparence. **Annuler l’import Cocoon** remet tout comme avant.

## Dans l’autre sens

Partir est tout aussi simple. Les données de Tandem sont du JSON tout bête : **Paramètres › Tandem › Tes données › Sauvegarder** les écrit dans un dossier daté de `ROMs/tandem/backup/`, et n’importe quel outil peut les lire. Voir [Sauvegarder et restaurer](library.md#back-up-and-restore).
