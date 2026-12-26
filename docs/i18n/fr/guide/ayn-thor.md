# Installer Tandem sur l’AYN Thor

L’AYN Thor est une console à clapet avec un écran du haut en 1920×1080 et un écran tactile en 1080×1240 en dessous. Cette page part de zéro, avec les émulateurs que Tandem connaît d’emblée.

> [!TIP]
> Tu utilises déjà un autre frontend sur la Thor ? Va directement à [Les émulateurs sur la Thor](#emulators-on-the-thor) et [L’écran du bas](#the-bottom-screen).

## Avant de commencer

Deux petites choses avant d’installer quoi que ce soit.

- Mets à jour le système de la Thor depuis l’appli de réglages d’AYN.
- Copie tes jeux dans un dossier du **stockage interne** ou d’une carte SD (`ROMs` par défaut). Voir [Bien démarrer](getting-started.md#put-your-games-in-place) pour savoir comment Tandem les trouve.

## Les émulateurs sur la Thor

Installe les émulateurs des systèmes auxquels tu joues et **ouvre chacun une fois**, pour qu’il se configure et demande ses autorisations.

| Système | Émulateur | Notes |
| --- | --- | --- |
| Nintendo 3DS | Azahar | Indique-lui tes fichiers système à la première ouverture. |
| Nintendo DS | MelonDualDS | Une version de melonDS qui gère les deux écrans (`me.magnum.melondualds`). Active les deux écrans dans ses réglages. |
| Nintendo Switch | Eden Duo ou Eden | Installe d’abord les clés et le firmware. Eden Duo ajoute des compagnons de jeu sur l’écran du bas ; Peanuts Native fait tourner des jeux en natif. Voir [Jeux Switch](switch.md). |
| Nintendo Wii U | Cemu | Configure une fois ses chemins de jeux. |
| Game Boy, Color, Advance | RetroArch (64-bit) | Paquet `com.retroarch.aarch64`. Télécharge les cores **mGBA** et **Gambatte** depuis l’Online Updater. |

N’importe quel autre émulateur ou variante marche aussi, dès que Tandem sait comment le lancer : voir [Systèmes et émulateurs](platforms.md).

## Installer Tandem

Installe l’APK depuis la [page des versions](https://github.com/ZahakJ/tandem/releases/latest) sur GitHub ou via Obtainium, ouvre-le, et suis les deux [étapes du premier lancement](getting-started.md#first-launch).

## L’écran du bas

Tandem dessine sur les deux écrans : la bibliothèque en haut, les infos de l’élément sélectionné en bas. L’écran du bas ne prend jamais la main, donc la manette continue de piloter la bibliothèque.

![L’écran du bas sans rien de sélectionné : Pip, l’heure, un petit mot, le nombre de jeux prêts à jouer et le dernier jeu lancé.](../../site/assets/screenshots/home-bottom.webp "Rien de sélectionné : Pip te salue")
![L’écran du bas pendant que Pokémon Émeraude tourne encore en arrière-plan : ses visuels et son logo, En jeu et l’heure dans le coin, ses pastilles, et A Reprendre, Y Fermer et X Rechercher.](../../site/assets/screenshots/game-bottom.webp "Un jeu lancé, prêt à reprendre")

### Pendant que tu joues

Ce que fait l’écran du bas pendant qu’un jeu tourne en haut. Tandem le garde dans l’un de ces quatre styles (les jeux PC et en streaming en ont un cinquième, le [Deck](#the-deck)) :

| Style | Ce que tu obtiens |
| --- | --- |
| **Visuels du jeu** (par défaut) | Les visuels du jeu qui dérivent lentement, son logo, le temps de cette session et le temps de jeu total. Après une minute sans toucher l’écran, il s’assombrit et se décale de quelques pixels de temps en temps contre le marquage. Touche-le pour le réveiller. |
| **Acolyte Tandem** | Pip qui joue avec toi (son visage dit comment tourne le jeu), le nom du jeu, le temps de session et **Fermer le jeu**, la carte Moniteur, les outils, une courte rangée de tes applis avec **Toutes les applis** et **Choisir** au bout, et la luminosité, le volume et le Wi-Fi. Une appli que tu touches s’ouvre sur l’écran du bas. |
| **Écran éteint** | Noir et immobile dès le lancement du jeu : la plus grosse économie de batterie que l’écran du bas puisse t’offrir. Touche-le et les visuels du jeu s’allument une minute (avec leurs onglets **Jeu** et **Acolyte**), puis il se rendort tout seul. Ce premier toucher ne fait que le réveiller, donc tu n’appuies jamais sur un bouton par accident. |
| **Laisser à l’émulateur** | Tandem ne touche pas à l’écran du bas. C’est le choix par défaut pour la 3DS et la DS, dont les émulateurs utilisent les deux écrans. La Wii U a droit aux Visuels du jeu, puisque Cemu laisse l’écran du bas vide. |

![Le style Visuels du jeu pendant une partie de Pokémon Émeraude : les visuels et le logo du jeu, les pastilles GBA et En jeu avec le temps de cette session, le temps de jeu total, et les onglets Jeu et Acolyte en haut.](../../site/assets/screenshots/ingame-art.webp "Visuels du jeu, le style par défaut en jeu")

Tu peux choisir le style à trois niveaux ; le choix du jeu l’emporte sur celui du système, qui l’emporte sur le paramètre :

- **Tous les jeux :** **Paramètres › Deux écrans › Pendant le jeu › Écran du bas en jeu** (les émulateurs 3DS et DS gardent leur propre écran quoi qu’il dise).
- **Un système :** **Paramètres › Bibliothèque et visuels › Systèmes et émulateurs**, <kbd>A</kbd> sur le système › **Écran du bas pendant le jeu**.
- **Un jeu :** <kbd>Y</kbd> › **Modifier le jeu** › **Lancement** › **Écran du bas en jeu**.

Les jeux lancés sur l’écran du bas n’y ont jamais droit.

#### Le Moniteur dans l’acolyte

Pendant une partie, l’écran du bas a deux onglets : **Jeu** (l’écran du bas de l’émulateur quand il en dessine un,
comme Peanuts+ et les émulateurs 3DS et DS, sinon les visuels et les infos du jeu) et **Acolyte** (Pip, les outils, tes
applis et le [Moniteur](monitor.md)). Le bouton central ouvre l’acolyte depuis n’importe où, par-dessus l’écran de
l’émulateur aussi, avec la manette : la croix se déplace, <kbd>A</kbd> appuie, <kbd>Y</kbd> sur l’en-tête du jeu ferme
le jeu (en deux fois) et sur la rangée d’applis choisit ses applis (comme sa vignette **Choisir**). Le Moniteur est sa carte ; son bouton **Acolyte** (ou <kbd>B</kbd>) ramène ici.
<kbd>B</kbd> sur l’acolyte, ou à nouveau le bouton central, rend au jeu la manette et l’écran du bas.
Les applis ouvertes depuis l’acolyte (Discord, par exemple) s’affichent sur l’écran du bas ; par-dessus Peanuts+, son
second écran s’efface pour elles jusqu’à ce que tu choisisses à nouveau **Jeu**. Voir [le bouton central](monitor.md#the-middle-button).

![L’onglet Acolyte pendant une partie de Pokémon Émeraude : Pip, le nom du jeu, son temps et Fermer le jeu, la carte Moniteur ; sous Ce jeu, Capture, Clip, Notes et Succès ; sous Applis, Toutes les applis et Choisir ; et la luminosité, le volume et le Wi-Fi en bas.](../../site/assets/screenshots/guide/companion-panel-game.webp "L’acolyte")

**Éteindre après**, juste à côté, éteint n’importe quel style après 1, 2, 5 ou 10 minutes sans toucher l’écran du bas (Jamais, le choix par défaut, garde les visuels assombris ou l’acolyte affichés toute la partie). Avec Écran éteint, c’est aussi la durée pendant laquelle un toucher rallume l’écran.

<details>
<summary>Quand un écran noir se rallume, et ce que coûte le minuteur</summary>

Un écran noir se rallume quand tu le touches, quand le bouton Home d’une manette ramène le jeu et son acolyte de sous une autre appli, quand la console sort de veille, quand tu reviens dans Tandem et quand le jeu se termine.

Le minuteur n’est rien de plus qu’un délai dans l’acolyte tant qu’il est affiché : ni wake lock ni alarme, donc il n’empêche jamais la Thor de se mettre en veille, et un écran noir n’a aucun minuteur qui tourne.

</details>

<details>
<summary>Pourquoi Écran éteint utilise des pixels noirs au lieu d’éteindre la dalle</summary>

La dalle du bas de la Thor est un OLED : des pixels noirs sont des pixels éteints, et rien n’est dessiné ni chronométré tant qu’elle est noire.

Android 13 ne permet pas d’éteindre un écran intégré pendant que l’autre reste allumé (les deux sont dans le même groupe d’alimentation, et `cmd display` ne peut régler que la luminosité de l’écran principal), et le réglage de luminosité propre à une fenêtre est une seule valeur pour tous les écrans sur cette version d’Android : s’en servir sur l’écran du bas assombrirait le jeu. Sur un OLED, un pixel noir coûte la même chose à n’importe quelle luminosité, donc on ne perd rien.

La première fois qu’un panneau Écran éteint s’affiche avec Shizuku en marche, Tandem écrit ce que `dumpsys display` dit de l’écran du bas (son groupe d’alimentation, son état et sa luminosité) et les clés de réglages liées à l’affichage dans `adb logcat -s Tandem`, au cas où l’interrupteur de second écran d’AYN serait accessible par là.

</details>

#### Les boutons sur l’écran du bas

Les outils de l’acolyte, sous **Ce jeu** (depuis le style Visuels du jeu, son onglet **Acolyte** y mène) :

- **Capture** (demande [Shizuku](resume.md)) enregistre l’écran du jeu dans `ROMs/screenshots/`, où la Galerie l’affiche, et la copie dans le presse-papiers pour la coller dans une discussion. Une petite carte avec une miniature le signale un instant en haut de l’écran du bas, jamais par-dessus le jeu ; **Paramètres › Deux écrans › Acolyte et captures › Avis de capture** la désactive (une capture ratée dit toujours pourquoi).
- **Clip** enregistre les 15 secondes suivantes de l’image et du son du jeu, et ta voix sauf si **Paramètres › Deux écrans › Acolyte et captures › Ta voix dans les clips** est désactivé ; touche-le à nouveau pour arrêter plus tôt. Les clips vont dans `ROMs/clips/` et se lisent, avec le son, dans la Galerie, qui peut aussi partager une image ou un clip via le menu de partage d’Android.
- **Notes** ouvre le carnet du jeu, au tactile, avec les captures d’écran directement dans une note, des croquis, des listes à cocher et des glossaires. Voir [Notes](notes.md).
- **Notice**, quand le jeu a une notice ou un guide dans `ROMs/manuals` (ou un choisi dans son écran de modification). La notice s’affiche sur l’écran du bas, page par page, sous le jeu. Touche les bords d’une page pour la tourner, le milieu pour zoomer, et la barre en dessous pour sauter ; la page où tu en étais est mémorisée pour la prochaine fois. Voir [Notices et guides](library.md#manuals-and-guides).
- **Succès**, pour un jeu qui a une série de succès RetroAchievements une fois que tu es connecté, à côté de Notice : la série sous le jeu, ceux qui restent à obtenir en premier (**Verrouillés**, **Manquables**, **Tous**). Touche-en un pour sa description complète et les indices des joueurs, que ce toucher récupère et qui restent floutés tant que tu ne les touches pas. L’écran ne s’assombrit pas tant qu’il est ouvert. Voir [RetroAchievements](library.md#retroachievements).

#### Écran du jeu

Les jeux Switch se lancent dans [Eden Duo](https://github.com/igawa6/eden-duo) quand il est installé (Eden avec des compagnons par jeu). Le jeu s’ouvre comme d’habitude, avec Tandem en dessous. Quand son compagnon est prêt (un paquet installé pour cette version exacte du jeu), un bouton **Écran du jeu** le met sur l’écran du bas : la carte de l’île et les poches d’Animal Crossing, la carte de bataille et les unités de Fire Emblem, et ainsi de suite. Son bouton **Hide**, en haut à droite, rend l’écran à Tandem.

Tandem se donne l’autorisation de contrôle d’Eden Duo via Shizuku la première fois. Les jeux compilés par Peanuts Native dessinent leur propre compagnon ; voir [Jeux Switch](switch.md#peanuts-native).

#### Le Deck

Les jeux PC (GameNative, Winlator) et les [jeux en streaming](streaming.md) ont droit à un cinquième style : un clavier et un pavé tactile pour le jeu de l’écran du haut.

- **Ouvre-le** avec **Deck** parmi les outils de l’acolyte pendant une partie, ou fais-en le choix **Écran du bas en jeu** du jeu ou du système. Ses pastilles **Visuels du jeu** et **Acolyte** permettent de revenir.
- **Deux claviers**, qu’on change avec les pastilles du haut :
  - **Clavier complet :** lettres, chiffres, flèches, Entrée, Tab, Échap, Retour arrière. Sa touche **Fn** ajoute la rangée F1–F12 et **123** remplace les lettres par un pavé numérique avec Début, Fin, Page préc. et Page suiv.
  - **Touches de jeu :** le bloc WASD, Espace, Maj, Ctrl, Q, E, R, F, Tab, Échap, 1–6, Entrée, les flèches et les deux boutons de souris, qui restent enfoncés tant que ton doigt l’est.
- **Maj, Ctrl et Alt restent enfoncées :** touche-en une pour la touche suivante, maintiens-la pour la verrouiller jusqu’à ce que tu la touches à nouveau. Une touche maintenue se répète.
- **Le pavé tactile** déplace le pointeur du jeu comme celui d’un portable : glisser le déplace, un toucher clique, un toucher à deux doigts fait un clic droit, et glisser à deux doigts ou utiliser la bande du bord droit fait défiler.
- **Paramètres › Commandes › Deck** règle la sensibilité du pavé tactile, les sons et la vibration des touches, et le clavier avec lequel le Deck s’ouvre.

Le Deck ne s’assombrit ni ne s’éteint jamais tant qu’il est affiché, quoi que dise **Éteindre après**, pour qu’aucune touche ne se perde à le réveiller.

> [!NOTE]
> Le Deck a besoin de [l’accès à l’appareil](resume.md) : sans lui, la pastille du haut affiche **Accès à l’appareil requis**.

<details>
<summary>Direct ou Shell, et les jeux qui ignorent le Deck</summary>

Avec Shizuku, la pastille du haut indique comment les touches arrivent au jeu :

- **Direct** les envoie directement au service de saisie d’Android, en quelques millisecondes, et le pointeur suit ton doigt.
- **Shell** veut dire qu’Android a refusé ce service à Tandem, donc chaque touche passe par une commande `input` : une touche met un instant à arriver, les touches maintenues ne se répètent pas, et le pointeur ne bouge pas sur l’écran du jeu ; un toucher clique là où pointe la marque bleue du pavé.

Dans les deux cas, la manette reste au jeu. Un jeu qui lit le clavier et la souris directement (certaines configurations Winlator en raw input, un stream dont la souris est capturée) peut ignorer ce qu’envoie le Deck ; dans ce cas, passe le jeu en mode clavier et souris ordinaire.

</details>

#### Veille et notifications

- **Pause en veille** (**Paramètres › En jeu › Performances et veille**, activé par défaut, demande l’accès propre à la console, ou Shizuku lancé en root, et [Bouton Home des manettes](controls.md#the-controllers-home-guide-button) activé) : une minute après l’extinction de l’écran, les jeux restés ouverts sont mis en pause, pour que le son d’un émulateur ne garde pas la console éveillée. Ils reprennent là où ils en étaient quand tu la réveilles.
- **Mode immersion** (**Paramètres › En jeu**, activé par défaut) : pendant une partie, Ne pas déranger est activé avec les règles de Tandem, pour que rien d’Android ne vienne t’interrompre : ni notifications qui surgissent, ni sons, ni lumières, ni vibrations, seulement les alarmes et le son du jeu. Les notifications arrivent quand même dans le volet pour plus tard. En revenant dans Tandem, Ne pas déranger reprend son état d’avant, et celui que tu as activé toi-même n’est jamais touché.

<details>
<summary>Autoriser le Mode immersion</summary>

Il faut que Tandem soit autorisé dans l’accès Ne pas déranger d’Android. Laisser Pip afficher tes notifications compte déjà. Sinon, avec Shizuku, Tandem s’autorise lui-même au premier lancement d’un jeu (ou quand tu appuies sur <kbd>A</kbd> sur le paramètre) ; sans l’un ni l’autre, le paramètre t’ouvre la liste d’Android.

</details>

#### Le tactile et le bouton Home

L’écran du bas répond au toucher ; la manette reste au jeu jusqu’à ce que le bouton central la passe à l’acolyte. Toucher une appli lui donne les commandes jusqu’à ce que tu touches à nouveau l’écran du jeu, comme toujours sous Android. **Fermer le jeu**, dans l’en-tête du jeu, demande Shizuku et un second toucher.

Avec une appli ouverte sur l’écran du bas par-dessus le jeu, <kbd>Home</kbd> ramène le jeu et son acolyte sans mettre le jeu en pause ; rappuie pour aller dans Tandem. Depuis le jeu lui-même, <kbd>Home</kbd> va dans Tandem.

L’acolyte est conçu pour ne coûter presque rien : Pip, c’est quelques formes redessinées 30 fois par seconde tant que l’écran est allumé (immobile avec Réduire les animations), son humeur vient d’une lecture des images toutes les deux secondes, et une fois assombri, il ne se redessine que deux fois par minute.

### Quand une appli est ouverte

Quand Tandem est ton appli d’écran d’accueil, il remplit aussi l’écran du bas quand rien d’autre n’y est, pour que la liste d’applis d’Android n’apparaisse pas par accident :

- Avec une appli au premier plan sur l’écran du haut : l’icône et le nom de cette appli, l’horloge, la batterie et **Retour à Tandem**.
- Sinon : l’horloge et Pip sur une image fixe de ton fond d’écran du bas.

Il s’assombrit au bout d’une minute et ne prend jamais la manette. Avec Shizuku, il repère aussi les applis ouvertes depuis les applis récentes ou une notification.

Le lanceur d’Android est toujours là si tu en as besoin : **Toutes les applis › Accueil Android** ouvre l’écran d’accueil d’Android en haut, et le bouton **Applis Android** ouvre la liste d’applis d’Android en bas. Choisir une autre appli d’écran d’accueil rend à Android son écran du bas habituel.

<details>
<summary>L’écran du bas affiche la liste d’applis d’Android ou reste noir</summary>

Juste après l’installation ou la mise à jour de Tandem, Android peut garder son ancien écran du bas jusqu’au prochain redémarrage ; Tandem le recouvre la prochaine fois qu’il lance une appli ou un jeu.

Si l’écran du bas reste noir ou affiche autre chose pendant que Tandem est ouvert, vérifie que le second écran est activé dans les réglages d’affichage de la Thor, puis quitte Tandem avec <kbd>Home</kbd> et rouvre-le.

</details>

## Profils de performance

Fais tourner un jeu gourmand à fond (et bruyamment), et tout le reste au frais et en silence, sans toucher au centre de contrôle.

Le centre de contrôle de la Thor a un mode performance (Standard, Performance, Haute performance), un mode de ventilateur (Arrêt, Silencieux, Intelligent, Sport, ou une vitesse personnalisée) et une fréquence d’actualisation pour l’écran du haut (60 ou 120 Hz). Tandem peut les régler le temps d’une partie, et les remettre comme avant à ton retour :

- **Pour tous les jeux :** **Paramètres › En jeu › Performances et veille**, les lignes **Mode performance**, **Mode du ventilateur** et **Fréquence d’actualisation**. Chacune démarre sur **Ne pas changer**, qui la laisse comme tu l’as réglée dans le centre de contrôle.
- **Pour un jeu :** <kbd>Y</kbd> sur le jeu › **Modifier le jeu** › **Lancement**, les trois mêmes lignes ; <kbd>A</kbd> sur l’une d’elles liste ses options. **Par défaut** suit les paramètres ci-dessus, **Ne pas changer** n’y touche pas quoi que dise le réglage par défaut, et une valeur est propre à ce jeu.

Un jeu Switch gourmand peut avoir Haute performance, Sport et 120 Hz pendant que les jeux Game Boy gardent le mode Standard tout calme et 60 Hz. Le profil du jeu s’affiche sur une ligne de l’écran du bas pendant la partie (« Haute performance · Sport · 120 Hz »).

> [!NOTE]
> Il faut [l’accès à l’appareil](resume.md) : Android ne laisse que le shell écrire les clés d’AYN, quelles que soient les autorisations d’une appli. Le groupe En jeu le signale tant que ce n’est pas le cas.

<details>
<summary>Ce qui est remis en place, et sur les autres consoles</summary>

À la fin de la session, Tandem remet exactement ce qu’il a changé, et rien d’autre : un mode que tu changes toi-même dans le centre de contrôle en pleine partie reste comme tu l’as réglé, et un mode qui était déjà comme le voulait le profil n’est jamais touché. Une vitesse de ventilateur personnalisée appartient à AYN et reste telle quelle. Si Tandem est fermé ou redémarre pendant une partie, les modes reviennent une fois la session du jeu terminée.

Tandem change les modes comme le fait le centre de contrôle. Sur une console sans les modes d’AYN, les lignes laissent la place à une note, et rien n’est jamais écrit.

</details>

## Le Moniteur Tandem et le bouton central

Les chiffres du panneau d’AYN viennent de l’émulateur, qui peut compter des images qu’il n’a jamais affichées. Le [Moniteur Tandem](monitor.md) lit ce que l’écran a vraiment reçu et dit pourquoi un jeu rame (limité par le GPU, limité par le CPU, bridage thermique, mémoire sous pression, rythme irrégulier). En jeu, le bouton central fait apparaître l’acolyte avec la manette, par-dessus l’écran du bas de l’émulateur aussi, avec le Moniteur (et les réglages d’AYN à côté) à un appui de là ; <kbd>B</kbd> ou à nouveau le bouton central rend au jeu son écran du bas et la manette (voir [Le bouton central](monitor.md#the-middle-button)) ; maintiens le bouton pour éteindre l’écran du bas. **Fréquence d’images en jeu** (Paramètres › Deux écrans › Moniteur Tandem) ajoute les images par seconde à l’écran du bas du jeu : sur la carte Moniteur de l’acolyte, et en étiquette sur les visuels du jeu. Pour garder le panneau d’AYN, choisis-le sous **Bouton central** au même endroit : il prend aussi le relais dès que le panneau de Tandem ne répond plus.

## Reprendre avec Shizuku

[Reprendre](resume.md) ramène un jeu en plein niveau au lieu de le relancer. Il faut l’accès à l’appareil, et la Thor a le sien : active-le pendant la configuration, ou choisis **Intégré** dans **Paramètres › En jeu › En jeu › Accès à l’appareil**. Il n’y a rien à installer ([en savoir plus](resume.md#the-handhelds-own-device-access)).

Tu préfères Shizuku ? Alors :

1. Installe [Shizuku](https://shizuku.rikka.app/) et lance-le avec le **débogage sans fil** (il faut le Wi-Fi pour le lancer, pas pour qu’il continue de tourner).
2. Autorise Tandem, sur son écran de configuration ou plus tard dans la liste des applis autorisées de Shizuku.
3. **Paramètres › En jeu › En jeu › Accès à l’appareil** affiche **Shizuku** quand ça marche.

> [!IMPORTANT]
> Shizuku s’arrête quand la Thor redémarre ; relance-le après chaque redémarrage. D’ici là, les jeux démarrent simplement depuis le début.

![La page Reprendre après un appui sur Home en pleine partie : une grande carte Continuer pour Pokémon Émeraude avec Reprendre et Fermer, à côté des icônes des systèmes.](../../site/assets/screenshots/resume.webp "Home en pleine partie mène à la page Reprendre")

## Commandes

L’essentiel ; le tableau complet est dans la [référence des commandes](controls.md).

| Bouton | Ce qu’il fait |
| --- | --- |
| Croix ou stick gauche | Se déplacer |
| <kbd>A</kbd> | Ouvrir ou jouer |
| <kbd>B</kbd> | Retour |
| <kbd>X</kbd> | Rechercher (quelques dispositions de l’accueil s’en servent pour autre chose) |
| <kbd>Y</kbd> | Options |
| <kbd>Start</kbd> | Le panneau Start (les Paramètres sont dedans) |
| <kbd>Select</kbd> | [À jouer](library.md#play-next) : une idée de jeu pour maintenant. Maintiens-le pour le sélecteur de jeux |
| <kbd>L1</kbd> / <kbd>R1</kbd> | Sur l’accueil, les pages, onglets ou sections de la disposition ; dans un système, des cartes plus grandes ou plus petites |

Tandem suit ce qu’Android annonce comme A et B ; s’ils te semblent inversés, vérifie l’option de disposition de manette de l’appareil.

## Astuces

- **Garde les données de Tandem avec tes jeux.** **Paramètres › Tandem › Tes données › Sauvegarder** enregistre les favoris, le temps de jeu, l’apparence, la disposition de l’accueil et les choix d’émulateurs dans `ROMs/tandem/backup/` ; **Restaurer** les remet en place sur un nouvel appareil.
- **Masque ce à quoi tu ne joues pas :** <kbd>Y</kbd> sur un jeu › **Modifier le jeu** › **Ranger** › **Masquer ce jeu**.
- **Déjà scrapé avec ES-DE ?** Laisse les visuels où ils sont, dans `ES-DE/downloaded_media` ou `ROMs/downloaded_media` ; Tandem les utilise sur place.
