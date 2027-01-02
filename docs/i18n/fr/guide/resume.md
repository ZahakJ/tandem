# Reprendre et Shizuku

Tandem peut ramener un jeu en cours au lieu de le relancer de zéro. Il faut pour ça [l’accès propre à la console](#the-handhelds-own-device-access) ou Shizuku ; sans l’un ni l’autre, les jeux repartent du début, comme dans la plupart des frontends.

## Ce que fait la reprise

Quitte un jeu, flâne un peu, et reviens pile là où tu en étais.

Appuie sur <kbd>Home</kbd> en pleine partie, fais un tour, puis choisis de nouveau le même jeu : s’il est encore ouvert dans son émulateur, Tandem ramène l’émulateur au premier plan, exactement comme tu l’as laissé.

- Un jeu sélectionné qui tourne encore affiche un badge **● Lancé**, et l’aide de <kbd>A</kbd> indique **Reprendre**.
- Une reprise est rapide : un petit zoom au lieu de toute l’animation de lancement, et pas de question « fermer le jeu en cours ? », puisque rien n’est fermé.
- Une reprise compte dans le temps de jeu, mais pas comme une nouvelle partie.

## Pourquoi il faut un accès

Android ne laisse pas les applis voir quelles autres applis tournent. [Shizuku](https://shizuku.rikka.app/) permet à une appli que tu autorises de lancer quelques commandes avec les droits d’`adb`.

<details>
<summary>Les commandes qu’utilise la reprise</summary>

- `ps -A -o NAME` et `dumpsys activity activities`, pour voir quels émulateurs ont un jeu ouvert.
- `am force-stop <emulator package>`, pour fermer un émulateur avant de changer de jeu (voir [Comment Tandem décide](#how-tandem-decides)).

</details>

### Ce qui compte comme lancé

Un jeu ne compte comme lancé que si son émulateur a une fenêtre ouverte, au premier plan ou dans les applis récentes.

- Pour les émulateurs qui ont un écran de jeu à part (Eden, Azahar, Dolphin, Cemu, DuckStation, AetherSX2, melonDS, Winlator), cet écran de jeu doit être ouvert ; leur menu seul ne compte pas.
- Un processus qu’Android garde en vie après la fermeture d’un jeu n’est jamais montré comme lancé, et Tandem ne pose jamais de question à son sujet.

## L’accès propre à la console

Certaines consoles ont un accès prévu par leur fabricant ; celles d’AYN et de Retroid en ont un. Là, tout ce qui est sur cette page marche sans Shizuku : il n’y a rien à installer.

Il est désactivé tant que tu ne l’actives pas, pendant la configuration ou dans **Paramètres › En jeu › En jeu › Accès à l’appareil**. La configuration montre ce que ta console y gagne avant de te demander : reprendre les jeux, les captures et les clips, le volume d’un jeu à côté de ta musique, les boutons Wi-Fi et Bluetooth et, sur les consoles AYN, les performances de chaque jeu. Une ligne en dessous nomme le reste, et <kbd>Y</kbd> montre la liste complète.

| Choix | Ce que ça veut dire |
| --- | --- |
| **Intégré** | Affiché seulement si la console en a un. Tandem dit d’abord ce qu’il permet, puis demande. |
| **Shizuku** | L’appli décrite plus bas. Si tu l’utilises déjà, rien ne change tant que tu n’as pas choisi. |
| **Désactivé** | Les jeux repartent de zéro, et les fonctions ci-dessous sont indisponibles. |

![Paramètres › En jeu : la ligne Accès à l’appareil avec Intégré, Shizuku et Désactivé, Intégré choisi, et à côté ce que cet accès permet à Tandem.](../../../../site/assets/screenshots/guide/device-access.webp "Accès à l’appareil")

Tandem lance un petit assistant à lui, qui ne fait qu’une liste fixe de choses et ne répond à aucune autre appli. Choisis **Désactivé** et il s’arrête aussitôt.

Avec **Intégré**, le jeu a aussi son propre volume : baisse-le, ou coupe-le pour n’entendre que ta musique. Cela vaut pour le jeu à l’écran, et tout redevient normal quand le jeu se ferme, quand Tandem s’arrête ou quand tu choisis **Désactivé**. Dans quelques jeux Android, les effets courts ne peuvent pas être baissés ainsi.

**Si tu utilises déjà Shizuku** sur une de ces consoles, Tandem te parle d’**Intégré** une seule fois, à la fin des Nouveautés après une mise à jour. **Changer** montre ce que ça permet, puis demande ; **Pas maintenant** laisse tout en l’état, et il n’en est plus question. Tant que le volume du jeu n’est pas disponible, la [page de musique](music.md) de l’acolyte affiche **Nécessite l’accès intégré** à sa place ; choisis cette ligne pour l’activer sans quitter le jeu.

- **Redémarre la console** : le service du fabricant n’a pas répondu. Redémarre pour réessayer ; en attendant, Shizuku fonctionne.
- **Indisponible** : le système de la console ne le permet pas, par exemple après une mise à jour. Utilise Shizuku.

## À quoi sert Shizuku

La reprise est la raison principale, mais une fois Shizuku lancé ou l’accès propre à la console activé, d’autres fonctions s’en servent aussi. Sans lui, chacune est simplement indisponible (son paramètre indique **Accès à l’appareil requis**), et tout le reste marche.

| Fonction | Sans l’accès à l’appareil |
| --- | --- |
| La [reprise](#what-resume-does), le badge **● Lancé**, le sélecteur de jeux | Les jeux repartent du début |
| **Fermer le jeu précédent**, **Demander avant de fermer**, **Fermer le jeu** sur l’acolyte | Tandem ne ferme jamais les jeux |
| **Capture** sur l’acolyte, et **+ Capture** dans [Notes](notes.md) | Pas de captures depuis l’écran du bas |
| **Clip** sur l’acolyte, qui démarre sans demande d’autorisation | Android demande l’accès au micro et à la capture d’écran |
| Le clavier et le pavé tactile du [Deck](ayn-thor.md#while-you-play) | Le Deck indique **Accès à l’appareil requis** |
| Les [profils de performance](ayn-thor.md#performance-profiles) sur les consoles AYN | Les lignes indiquent **Accès à l’appareil requis** |
| [Déplacer des applis](apps.md#moving-an-open-app) d’un écran à l’autre en maintenant Retour | Indisponible |
| [Jouer avec une manette](controls.md#play-with-a-controller-passthrough) (ou le root) | Une nouvelle manette doit être configurée dans chaque émulateur |
| Wi-Fi, Bluetooth et Mode Avion qui s’activent sur place dans les réglages rapides | Les raccourcis ouvrent la page des paramètres d’Android |
| S’autoriser soi-même l’accès aux notifications et à Ne pas déranger | C’est toi qui les autorises dans les paramètres d’Android |
| Installer une mise à jour de Tandem sans poser de question | Android te demande de confirmer |
| Se donner l’autorisation de contrôle d’Eden Duo pour le bouton **Écran du jeu** | Tandem ne peut pas se l’accorder |
| [Peanuts Native](switch.md#peanuts-native) : les jeux Switch natifs et **Créer la version native** | Les jeux Switch tournent dans Eden Duo ou Eden |
| **La fermer avec le jeu**, pour l’appli acolyte d’un jeu | L’appli reste ouverte |
| **Jeux masqués hors ligne** ([mode privé](privacy.md#private-mode)) | Indisponible |
| **Pause en veille** (il faut l’accès propre à la console, ou Shizuku lancé **en root**) | Les jeux continuent de tourner écran éteint |
| La [synchro des sauvegardes Switch](switch.md#one-save-across-eden-duo-and-peanuts-native) (il faut l’accès propre à la console ou le root) | Chaque appli garde sa propre sauvegarde |

## Installer Shizuku

Inutile si la console a son propre accès. À faire une seule fois, plus un petit redémarrage de Shizuku après chaque redémarrage de la console.

1. Installe Shizuku et ouvre-le.
2. Démarre-le. Sans root, passe par **Démarrer via le débogage sans fil** et suis ses étapes d’association (il faut le Wi-Fi pour le démarrer, pas pour qu’il continue de tourner).
3. Autorise Tandem : sur l’écran de configuration de Tandem (**Autoriser l’accès à l’appareil ?**) si Shizuku tourne déjà, ou plus tard dans la liste des applis autorisées de Shizuku.
4. **Paramètres › En jeu › En jeu › Accès à l’appareil** affiche **Shizuku** une fois que tout marche.

> [!IMPORTANT]
> Sur la plupart des appareils, Shizuku ne survit pas à un redémarrage : relance-le après chaque redémarrage.

## Comment Tandem décide

Ce qui se passe quand tu lances un jeu alors qu’un autre est encore ouvert.

Un émulateur ne garde qu’un jeu à la fois, quel que soit le système : RetroArch fait tourner tous les cœurs, et GameNative ou Winlator tous les jeux PC. Des jeux dans des émulateurs **différents** peuvent rester ouverts côte à côte.

Quand tu appuies sur <kbd>A</kbd> sur un jeu, Tandem :

1. Vérifie si l’émulateur du jeu tourne.
2. Si oui, et que le dernier jeu que Tandem y a lancé est celui-ci, le ramène au premier plan. C’est une reprise.
3. S’il fait tourner un **autre** jeu, ferme d’abord l’émulateur, puis lance le nouveau jeu. Certains émulateurs ignorent un nouveau jeu tant qu’un autre est ouvert : c’est donc la seule façon fiable de changer.
4. Avec **Fermer le jeu précédent** activé, ferme aussi tous les autres émulateurs en cours.
5. Sinon, lance le jeu normalement.

> [!WARNING]
> Les étapes 3 et 4 ferment les émulateurs comme le fait **Forcer l’arrêt** dans Android. Tout ce qui n’est pas sauvegardé dans ces jeux est perdu.
> Sauvegarde d’abord, ou utilise les sauvegardes rapides de l’émulateur.

### Fermer le jeu précédent

**Paramètres › En jeu › En jeu › Fermer le jeu précédent** (activé par défaut) ferme les autres émulateurs quand tu lances un jeu, pour qu’un jeu oublié en arrière-plan ne gaspille ni mémoire ni batterie. Désactive-le pour garder ouverts des jeux dans différents émulateurs ; le [sélecteur de jeux](controls.md) (<kbd>Select</kbd> maintenu) les liste.

### Tandem demande d’abord

Avant de fermer un jeu qu’il a lancé, Tandem demande. Si un jeu lancé par Tandem tourne encore et que lancer celui que tu as choisi le fermerait, une question nomme le jeu en cours (ou chacun d’eux, avec sa jaquette et la durée de la session) :

| Bouton | Ce qu’il fait |
| --- | --- |
| **Reprendre** le jeu en cours (sélectionné d’abord) | Y retourne. Rien n’est fermé. |
| **Fermer et lancer** le nouveau jeu | Appuie deux fois sur <kbd>A</kbd>. Le jeu en cours est fermé et le nouveau démarre. |
| **Annuler** (<kbd>B</kbd>) | Retour à la bibliothèque. |
| **Ne plus demander** (<kbd>Y</kbd>) | Arrête de demander. Rien n’est fermé cette fois-ci ; appuie de nouveau sur <kbd>A</kbd> pour lancer. |

Ça vaut partout où tu lances un jeu : grilles, recherche, collections, À jouer, panneau Start, sélecteur de jeux et widgets. **Paramètres › En jeu › En jeu › Demander avant de fermer** fait revenir la question ou la désactive.

<details>
<summary>Quand Tandem ferme sans demander</summary>

Tandem ne pose la question que pour les jeux qu’il a lancés lui-même, puisque seuls ceux-là peuvent avoir une progression à perdre.

- Un émulateur que tu as ouvert tout seul, ou relancé depuis que Tandem y a lancé un jeu, est fermé en silence, sans question : son menu ou ses réglages n’ont rien à sauvegarder.
- Quand le fichier du jeu a été supprimé entre-temps, la question nomme plutôt l’émulateur, pour ne jamais citer un jeu qui n’est plus vraiment là.
- En mode privé, un jeu masqué apparaît seulement comme **Un jeu masqué tourne encore**.

</details>

## Dépannage

**Le badge n’apparaît jamais.** Regarde **Paramètres › En jeu › En jeu › Accès à l’appareil**. S’il indique **Désactivé** alors que tu utilises Shizuku, c’est que Shizuku ne tourne pas ou que Tandem n’y est pas autorisé.

**Le jeu a quand même redémarré.** Android a peut-être fermé l’émulateur en arrière-plan pour libérer de la mémoire, ou l’émulateur se ferme quand tu le quittes ; cherche dans ses réglages une option du genre « pause en arrière-plan ».

**Un jeu parti dans une petite fenêtre.** Une appli qui se réduit en fenêtre picture-in-picture quand tu appuies sur <kbd>Home</kbd> (Moonlight, avec ce réglage activé, garde ainsi un [jeu en streaming](streaming.md) connecté) tourne toujours. Appuyer sur <kbd>A</kbd> sur son jeu remet la fenêtre en plein écran ; rien ne redémarre.

**Il a repris le mauvais jeu.** Tandem ne connaît que le dernier jeu qu’il a lancé dans cet émulateur. Si tu as ouvert un autre jeu depuis l’émulateur lui-même, ferme l’émulateur et choisis de nouveau le jeu.
