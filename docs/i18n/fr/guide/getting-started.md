# Bien démarrer

Installe Tandem, montre-lui où sont tes jeux et réponds à quelques questions au premier lancement. Quelques minutes, pas plus.

## Ce qu’il te faut

Quatre choses, dont seules les trois premières sont obligatoires.

- Une console portable Android sous **Android 11 ou plus récent**. Tandem est pensé pour les appareils à deux écrans comme l’AYN Thor, mais marche aussi très bien sur un seul.
- Tes jeux, dans n’importe quel dossier de l’appareil ou d’une carte SD (voir [plus bas](#put-your-games-in-place)).
- Les émulateurs que tu veux utiliser, installés et ouverts une fois. Ceux que Tandem connaît d’office sont listés dans [Systèmes et émulateurs](platforms.md#what-comes-built-in).
- En option : [Shizuku](https://shizuku.rikka.app/), si tu veux [reprendre](resume.md) tes jeux là où tu les as laissés.

> [!NOTE]
> Tandem ne fournit ni jeux, ni fichiers BIOS, ni émulateurs. Il ne va chercher un émulateur que si tu le lui demandes, directement chez son créateur, et ne télécharge des jeux que depuis ton propre PC, si tu le connectes.

## Installer l’appli

- **GitHub Releases.** Télécharge le dernier `tandem-<version>.apk` depuis la [page des versions](https://github.com/ZahakJ/tandem/releases/latest) sur ta console et ouvre-le. Android demande une fois si ton navigateur ou ton gestionnaire de fichiers a le droit d’installer des applis : autorise-le.
- **Obtainium.** [Obtainium](https://obtainium.imranr.dev/) installe les applis directement depuis GitHub et les tient à jour. Touche **Ajouter une application**, colle `https://github.com/ZahakJ/tandem` et touche **Ajouter**. Il te prévient ensuite à chaque nouvelle version.

Chaque APK publié est signé avec la même clé : les mises à jour s’installent par-dessus l’ancienne version et gardent tes données.

### Mises à jour

Installé depuis GitHub Releases, Tandem se tient à jour tout seul, et **rien ne s’installe sans ton feu vert**.

Toutes les trois heures, quand Tandem est ouvert, il demande à GitHub le numéro de sa dernière version (rien d’autre ne part). Quand une plus récente est sortie :

- un message te prévient une fois (**Tandem 0.6.1 est sorti · ouvre Start pour le mettre à jour**), jamais par-dessus un jeu ;
- une ligne discrète, **Tandem 0.6.1 est sorti**, t’attend dans le panneau Start jusqu’à la mise à jour.

![Le panneau Start avec une ligne annonçant qu’un nouveau Tandem est sorti.](../../../../site/assets/screenshots/guide/update-start-row.webp "Une nouvelle version dans le panneau Start")

Pour mettre à jour :

1. Appuie sur <kbd>A</kbd> sur cette ligne pour voir ce qui arrive : le passage de ta version à la nouvelle, la taille du téléchargement, la date de sortie et les notes de version. Si la version a des images, elles s’affichent à côté des notes : <kbd>L1</kbd> et <kbd>R1</kbd> (ou un glissement) les font défiler. <kbd>▲</kbd> <kbd>▼</kbd> font défiler les notes.
2. Choisis **Mettre à jour** (ou **Plus tard**).
3. Tandem télécharge l’APK, le vérifie et l’installe. Avec [l’accès à l’appareil](resume.md) activé, l’installation se fait d’un coup ; sinon Android te demande une fois d’autoriser les installations depuis Tandem, puis de confirmer.

Tandem redémarre sur la nouvelle version, avec tes données telles quelles.

**Vérifier à la main.** Dans **Paramètres › Tandem › Mises à jour**, <kbd>A</kbd> sur **Mises à jour** interroge GitHub tout de suite et te dit où on en est : *À jour*, *0.6.1 disponible* (<kbd>A</kbd> ouvre les notes et Mettre à jour), la progression du téléchargement, ou ce qui a coincé.

![Paramètres › Tandem › Mises à jour : Mises à jour sélectionné, avec Vérifier automatiquement et Nouveautés dessous.](../../../../site/assets/screenshots/guide/about-updates.webp "Les mises à jour dans les Paramètres")

<details>
<summary>Comment le téléchargement est vérifié, et couper la vérification automatique</summary>

Avant d’installer, Tandem compare l’APK au fichier `SHA256SUMS` de la version et à la clé de signature de Tandem : seule une version authentique passe.

Désactive **Paramètres › Tandem › Mises à jour › Vérifier automatiquement** et Tandem ne contacte plus jamais GitHub de lui-même : pas de message, pas de ligne dans le panneau Start, et il ne se met à jour que quand tu appuies sur <kbd>A</kbd> sur **Mises à jour**, puis sur **Mettre à jour**. Le mode privé saute aussi la vérification automatique.

Tu peux aussi mettre à jour à la main : télécharge le nouveau `tandem-<version>.apk` depuis la [page des versions](https://github.com/ZahakJ/tandem/releases/latest) et ouvre-le, ou laisse [Obtainium](https://obtainium.imranr.dev/) s’en charger. Les versions compilées sans le module de mise à jour n’en ont pas du tout.

</details>

### Les nouveautés après une mise à jour

La première fois que tu ouvres une nouvelle version (0.14, 0.15, 0.16…), Pip te montre ce qu’elle apporte : quelques diapos sur l’écran du haut, chacune avec la nouveauté en action sur des systèmes d’exemple et une ligne ou deux d’explication. L’écran du bas liste les diapos et met en avant celle qui est affichée.

- <kbd>◀</kbd> <kbd>▶</kbd>, <kbd>L1</kbd> <kbd>R1</kbd> ou un glissement font avancer et reculer (en arabe, <kbd>◀</kbd> passe à la diapo suivante) ; <kbd>A</kbd> fait **Suivant**, puis **À toi de jouer !** sur la dernière ; <kbd>B</kbd> ferme. Touche un point ou un nom sur l’écran du bas pour y sauter directement.
- Ça s’affiche une fois par version. Une mise à jour corrective (0.9.1, 0.9.2) ne montre rien ; si tu sautes des versions, tu ne vois que celle que tu as maintenant. Une nouvelle installation n’en montre pas (sa première configuration te fait déjà visiter).
- **Paramètres › Tandem › Mises à jour › Nouveautés de la …** (ta version) les remontre quand tu veux, et **Afficher les nouveautés** (juste à côté) coupe l’affichage automatique.
- Avec **Réduire les animations** activé, les diapos se succèdent en fondu et les images restent immobiles.

## Ranger tes jeux

Tes jeux peuvent rester où ils sont. Tu indiques le dossier à Tandem pendant la configuration, et il peut porter n’importe quel nom et être organisé comme tu veux.

L’organisation classique, c’est un dossier par système, et Tandem est arrangeant sur les noms (`n3ds`, `3DS`, `Nintendo 3DS` et `3DS ROMs` marchent tous) :

```text
Games/
├─ 3DS/           Nintendo 3DS
├─ nds/           Nintendo DS
├─ Switch/        Nintendo Switch
├─ GBA/           Game Boy Advance
└─ PlayStation 2/
```

D’autres organisations marchent aussi :

- **Le dossier d’un seul système** (`Games/3DS`), tout seul.
- **Tout mélangé dans un seul dossier.** Un fichier qu’un seul système lit (`.3ds`, `.nsp`, `.gba`, `.sfc`…) est trouvé où qu’il soit. Les images disque et les archives (`.iso`, `.chd`, `.zip`…) ont besoin d’un dossier au nom de leur système.
- **Des sous-dossiers** dans un dossier de système (par exemple `3DS/RPG/`) apparaissent dans Tandem comme des dossiers, jusqu’à trois niveaux de profondeur.

La liste complète des noms et des types de fichiers par système est dans [Systèmes et émulateurs](platforms.md#what-comes-built-in).

> [!TIP]
> Des jeux à plusieurs endroits, ou sur une carte SD ? Ajoute chaque dossier dans **Paramètres › Bibliothèque et visuels › Dossiers de jeux**. Leurs jeux rejoignent les mêmes systèmes. Voir [Ton propre dossier de jeux](library.md#your-own-games-folder).

<details>
<summary>Le dossier ROMs, et ce qui n’est jamais pris pour un jeu</summary>

`ROMs`, à la racine du stockage interne (`/storage/emulated/0/ROMs`), est le dossier de Tandem, où il range ses données. Il y cherche toujours des jeux aussi, mais seulement avec un dossier par système (`ROMs/3ds`, `ROMs/switch`… ; les fichiers posés directement dans `ROMs` ne sont pas des jeux). Si tu utilises déjà ES-DE ou Cocoon, tes jeux y sont sûrement déjà.

Les dossiers de mises à jour, DLC, patchs ou mods ne sont jamais pris pour des jeux.

</details>

Les visuels sont facultatifs. Si tu as déjà scrapé avec un autre frontend, ils sont très probablement dans `ROMs/downloaded_media/`, et Tandem les utilise tels quels ; si tu viens de Cocoon, la première analyse récupère aussi les visuels vers lesquels pointent ses gamelists. [Ta bibliothèque](library.md#artwork) explique quels dossiers il lit, et [Récupérer des visuels](#get-artwork), plus bas, va chercher le reste.

## Premier lancement

Une étincelle de lumière s’ouvre sur le nom de Tandem, avec une seule ligne dessous : appuie sur <kbd>A</kbd> pour commencer. <kbd>◀</kbd> <kbd>▶</kbd> y changent la langue, sur les deux écrans à la fois.

Il pose ensuite une question à la fois : sur l’écran du bas s’il y en a deux, à côté de ton accueil s’il n’y en a qu’un. Tu ne vois que celles dont ta console a besoin.

- <kbd>A</kbd> choisit la réponse sélectionnée, <kbd>B</kbd> revient d’une question.
- **Pas maintenant**, ou <kbd>Y</kbd> là où il s’affiche, continue sans réponse.
- <kbd>Start</kbd> laisse le reste pour plus tard. **Finir la configuration**, dans le panneau Start, reprend à cet endroit. Si Tandem est fermé en cours de route, il se rouvre à la même question.

### Les questions

1. **Autoriser Tandem à lire tes jeux ?** Android ouvre **Accès à tous les fichiers** : active Tandem, puis appuie sur <kbd>B</kbd> pour revenir.
2. **Utiliser le dossier ROMs pour tes jeux ?** Android montre le dossier : touche **Utiliser ce dossier**, puis **Autoriser**. **En choisir un autre** si tes jeux sont ailleurs. Certains émulateurs (dont Eden, Cemu et melonDS) n’ouvrent que les jeux qu’on leur partage de cette façon.
3. **Reprendre ton accueil Cocoon ?** Seulement si Tandem trouve une sauvegarde de Cocoon. Il reprend la disposition, le thème et le dock, et les Paramètres peuvent l’annuler.
4. **Choisis ta disposition et ton thème** : Grille, Rayons, Orbite ou Minimal, et six thèmes. Ton propre accueil change pendant que tu te déplaces, et <kbd>A</kbd> le garde. **Paramètres › À ta façon** a tous les autres.
5. **Télécharger les jaquettes de tes jeux ?** Environ 105 Mo, de préférence en Wi-Fi, sans compte. Ça continue derrière les questions suivantes. [Récupérer des visuels](#get-artwork) en dit plus.
6. **Obtenir des émulateurs pour tes jeux ?** Chaque système en a un qui convient à ta console. <kbd>A</kbd> sur un système montre les autres, et **Aucun**. Chacun est téléchargé directement chez son créateur, dans Tandem, et Android demande avant de l’installer. RetroArch a aussi besoin d’un cœur pour chaque système : voir [Obtenir des émulateurs](platforms.md#get-emulators).
7. **Autoriser l’accès à l’appareil ?** Les lignes en dessous montrent ce que ta console y gagne, et celle qui les suit dit ce qu’il permet d’autre ; <kbd>Y</kbd> montre la liste complète là où l’accès est intégré. Sur les consoles AYN et Retroid, et partout où Shizuku est lancé. [Reprendre et Shizuku](resume.md) explique ce que ça fait.
8. **Quel panneau s’ouvre pendant que tu joues ?** Sur les consoles AYN et Retroid : celui du fabricant ou celui de Tandem.
9. **Utiliser Tandem comme écran d’accueil ?** <kbd>Home</kbd> te ramène alors toujours à Tandem. Android te demande de confirmer.

![L’écran du haut pendant la première configuration : l’accueil lui-même, en grille de jeux inventés.](../../../../site/assets/screenshots/guide/setup-layout.webp "La première configuration : ton propre accueil change pendant que tu choisis")
![L’écran du bas : Choisis ta disposition et ton thème, avec quatre dispositions, six thèmes et les boutons pour valider, revenir et finir plus tard.](../../../../site/assets/screenshots/guide/setup-layout-bottom.webp "La question sur l’écran du bas")
![La même question sur une console à un écran : l’accueil à côté, les dispositions et les thèmes dans un panneau.](../../../../site/assets/screenshots/guide/setup-layout-one.webp "Sur un seul écran, la question se place à côté de ton accueil")

Tandem analyse tes dossiers pendant que tu réponds. La première fois, il cherche aussi les gamelists ES-DE et les sauvegardes Cocoon, et récupère ce qu’il trouve : titres, descriptions, genres, favoris, temps de jeu et chemins des visuels. Les visuels du dossier d’ES-DE sont utilisés là où ils sont. Un message de Pip te dit combien de jeux il a mis à jour. [Importer](importing.md) donne tous les détails.

Rien n’est définitif : chaque réponse se retrouve dans les Paramètres, et **Paramètres › Tandem › Refaire la configuration** repose toutes les questions. Rien ne change tant que tu ne l’as pas choisi.

## Récupérer des visuels

Tu peux obtenir la plupart des jaquettes, logos et descriptions sans aucun compte.

> [!TIP]
> **Des visuels sans compte :**
>
> 1. **Paramètres › Bibliothèque et visuels › Configurer les sources › LaunchBox › Télécharger** (un téléchargement unique de l’index de LaunchBox, environ 105 Mo).
> 2. **Paramètres › Bibliothèque et visuels › Scraper la bibliothèque › Lancer le scraping**.
>
> C’est ce qui se rapproche le plus du scraper sans configuration de Cocoon : pas de compte, pas de clé, et les jeux sont recherchés directement sur la console.

Ça donne à la plupart des systèmes jaquettes, logos, bannières, captures et descriptions. Pour aller plus loin, des clés gratuites à ton nom pour SteamGridDB (idéal pour le PC et la Switch) et IGDB sont en option, tout comme iiDB avec un compte iiSU (c’est lui qui fournit aussi les sons d’**Extraits sonores**). [Visuels et scraping](scraping.md) détaille chaque étape, avec un exemple complet et quoi faire quand un scraping ne trouve rien.

<details>
<summary>Pourquoi Tandem ne peut pas fournir de clés intégrées</summary>

Chaque service confie ses clés à une personne, avec des conditions qui interdisent de les publier, et tout ce qui est intégré à une appli open source peut être lu par n’importe qui.

</details>

## Trouver ses repères

Petit tour des deux écrans et des boutons dont tu te serviras le plus.

L’écran du haut, c’est ta bibliothèque. L’allure de l’accueil dépend de la disposition choisie (voir [Dispositions de l’accueil](themes.md#home-layouts)) ; l’accueil Rayons a jusqu’à trois rangées :

- **Continuer à jouer**, les jeux auxquels tu as joué le plus récemment (un jeu encore lancé passe en premier).
- **Systèmes**, une carte par système qui a au moins un jeu.
- **Collections** : [Cette semaine](library.md#this-week) d’abord, puis En cours, À jouer, Terminés, Favoris, Les plus joués, Ajoutés récemment, Jamais joués et Genres. Une collection apparaît dès qu’elle contient quelque chose.

![L’écran du haut : l’accueil de Tandem en grille d’icônes, avec une carte Dernière partie pour Coral Quest à côté des vignettes de systèmes et d’applis, la Super Nintendo sélectionnée, les boutons ronds de la barre système au milieu en haut et un dock d’applis en bas.](../../../../site/assets/screenshots/home-top.webp "Écran du haut : l’accueil, ici en disposition grille d’icônes")
![L’écran du bas au même moment : une grande vignette Super Nintendo avec son nombre de jeux et son temps de jeu.](../../../../site/assets/screenshots/home-bottom-system.webp "Écran du bas : les infos de ce qui est sélectionné")

L’écran du bas affiche les infos de ce qui est sélectionné. L’essentiel :

| Bouton | Ce qu’il fait |
| --- | --- |
| Croix directionnelle ou stick gauche | Déplacer le curseur |
| <kbd>A</kbd> | Ouvrir, ou lancer le jeu sélectionné |
| <kbd>B</kbd> | Revenir en arrière |
| <kbd>Y</kbd> | Le menu du jeu sélectionné |
| <kbd>X</kbd> | Rechercher |
| <kbd>Start</kbd> | Le panneau Start, où se trouvent les Paramètres |

La [référence des commandes](controls.md) liste tous les boutons.

En haut de la plupart des écrans court la **barre du haut** : où tu es, une pastille **✦ Scraping** pendant un scraping, **● 2 ouverts** quand des jeux tournent (le [sélecteur de jeux](controls.md#the-game-switcher)), la pastille de vue des jeux dans un système (plus **★ Stats** et **◐ Réglages** si tu les actives), la batterie et l’heure. Appuie sur <kbd>▲</kbd> pour l’atteindre et sur <kbd>▼</kbd> pour revenir à la page. (La grille d’icônes n’a pas de barre du haut : elle laisse tout l’écran à ses icônes.) Sur l’accueil, la **barre système** se place au milieu de la barre du haut, ou du bandeau de titre de la grille d’icônes : des boutons ronds pour la Place, les Succès, le Journal, la Galerie et À jouer, avec l’aperçu de celui en surbrillance sur l’autre écran (voir [La barre du haut](controls.md#the-top-bar)).

![Le menu Y sur Coral Quest : Jouer, Ajouter aux favoris, Statut, Ta note, Ajouter à ta liste, Notes, Temps de jeu, Masquer ce jeu, Modifier et Personnaliser ceci…](../../../../site/assets/screenshots/guide/game-menu.webp "Y sur un jeu")

Pour jouer, sélectionne un jeu et appuie sur <kbd>A</kbd>. Tandem le lance dans l’émulateur du système. Quand tu reviens dans Tandem (avec <kbd>Home</kbd>, ou en quittant l’émulateur), tu retrouves ta bibliothèque exactement là où tu l’avais laissée.

## Et ensuite ?

- Sur AYN Thor ? [Installer Tandem sur l’AYN Thor](ayn-thor.md) regorge d’astuces propres à la console.
- Ce que fait chaque réglage, avec sa valeur par défaut : [Tous les paramètres](settings.md).
- Des visuels pour tes jeux : [Visuels et scraping](scraping.md).
- Ajouter un système ou un autre émulateur : [Systèmes et émulateurs](platforms.md).
- Les jeux Switch dans Eden Duo et Peanuts Native, avec une seule sauvegarde : [Jeux Switch](switch.md).
- Retrouver tes jeux là où tu les as laissés : [Reprendre et Shizuku](resume.md).
- Créer ton personnage et rencontrer d’autres Tandem en les croisant : [Bump et la Place](plaza.md).
- Quelque chose ne marche pas : [FAQ et dépannage](faq.md).
