# Applis Android

Tes autres applis vivent dans le dock, dans le tiroir **Toutes les applis** (la dernière vignette du dock, **Applis**), dans les résultats de recherche, dans les widgets et, sur la grille d’icônes, sous forme de vignettes à part entière. Elles se comportent pareil partout : elles s’ouvrent sur l’écran que tu as choisi, et <kbd>Y</kbd> sur n’importe laquelle ouvre le même menu.

## Le menu des applis

Appuie sur <kbd>Y</kbd> sur n’importe quelle appli pour l’ouvrir, la déplacer, la renommer ou la masquer.

| Action | Ce qu’elle fait |
| --- | --- |
| Ouvrir | Ouvre l’appli sur son écran (indiqué à droite) |
| Ouvrir sur l’écran du haut / Ouvrir sur l’écran du bas | L’ouvre sur l’autre écran, juste pour cette fois |
| Toujours ouvrir sur | Par défaut, Écran du haut ou Écran du bas ; <kbd>A</kbd> affiche les trois, <kbd>◀</kbd> / <kbd>▶</kbd> les font défiler |
| Ajouter à l’accueil / Retirer de l’accueil | Met l’appli sur la grille d’icônes, ou l’en retire |
| Épingler au dock / Retirer du dock | Pareil, pour le dock |
| Renommer | Un nom à toi ; efface-le pour revenir au nom de l’appli |
| Choisir l’icône | Une image tirée des Fichiers ou de la Galerie de Tandem, ou une icône de système de tes packs de thèmes |
| Traiter comme un jeu | Ajoute l’appli au système Jeux Android (temps de jeu, visuels, Continuer à jouer) |
| Masquer du tiroir | La garde hors de Toutes les applis |
| Infos sur l’appli, Désinstaller… | Les écrans d’Android lui-même |

Le menu du dock peut aussi déplacer l’appli vers la gauche ou la droite. Les noms et icônes que tu choisis s’affichent partout où l’appli apparaît, Jeux Android compris.

## Toutes les applis

Toutes tes applis dans un lieu à elles : la dernière vignette du dock. L’appli où tu te trouves s’affiche en grand sur l’autre écran.

- **Rechercher**, en haut (ou <kbd>X</kbd>), ouvre le clavier à l’écran ; la liste se resserre à mesure que tu tapes.
- **Épinglées** et **Récentes** viennent en premier, puis le reste par groupes : vidéo et musique, web et réseaux, émulateurs et plus.
- **Afficher les applis masquées** apparaît dès que tu en as masqué une ; les applis masquées s’affichent en transparence jusqu’à ce que tu le désactives.
- Quand une recherche ne trouve rien, un bouton l’efface (ou affiche les applis masquées, quand l’une d’elles correspond).

## Choisir un écran pour les applis

Sans choix qui lui soit propre, une appli s’ouvre sur l’écran depuis lequel tu la lances :

- touchée sur l’écran du bas, elle s’ouvre sur l’écran du bas ; touchée sur celui du haut, en haut ;
- à la manette, elle s’ouvre sur l’écran où se trouve la bibliothèque (celui du bas quand les écrans sont inversés).

Pour changer ça :

- **Paramètres › Deux écrans › Ouvrir les applis sur** définit un autre réglage par défaut (Haut ou Bas) pour toutes les applis.
- **Toujours ouvrir sur**, dans le menu d’une appli, passe avant les deux.

Les jeux ont leurs propres règles : un jeu Android s’ouvre sur l’écran réglé pour le jeu (<kbd>Y</kbd> › **Modifier** › **Lancement** › **Démarrer sur**), sinon sur celui réglé dans son menu d’appli, sinon sur celui de son système.

### Déplacer une appli ouverte

Android ramène une appli déjà ouverte sur l’écran où elle se trouve, donc pour la déplacer, il faut l’une de ces solutions :

- **Maintiens Retour** un instant (environ 0,6 s) pendant que l’appli est au premier plan. Elle passe sur l’autre écran et s’y ouvre désormais ; maintiens à nouveau Retour dans les 10 secondes pour annuler les deux. Un appui court reste un Retour ordinaire.
- Sur le panneau propre à l’écran du bas (affiché quand la bibliothèque ne peut pas l’être, voir plus bas), touche **Amener *appli* ici**.
- **Ouvrir sur l’écran du haut** (ou **l’écran du bas**), ou un écran que tu as choisi, fait passer l’appli de l’autre côté si elle était ouverte sur le mauvais.

Déplacer, c’est **échanger**. Une appli montée en haut envoie sur l’écran du bas ce qui était en haut : une autre appli descend, et la bibliothèque de Tandem s’affiche en bas, prête à servir. Descendue en bas, l’appli ramène la bibliothèque en haut.

> [!IMPORTANT]
> Le déplacement a besoin de [l’accès à l’appareil](resume.md), et maintenir Retour a besoin du service Bouton Home des manettes (**Paramètres › Commandes › Manettes connectées**).

Les jeux ne sont jamais déplacés en maintenant Retour, sauf si **Paramètres › Deux écrans › Maintenir Retour pour déplacer** est réglé sur **Applis + jeux** ; **Non** désactive le raccourci.

### La bibliothèque sur l’écran du bas

Tant qu’une appli occupe l’écran du haut, l’écran du bas affiche la bibliothèque de Tandem (Tandem doit être l’appli d’écran d’accueil). Touche-la pour y amener la manette.

- Ce que tu lances depuis là suit les règles habituelles : un jeu prend l’écran du haut à la place de l’appli, et une appli s’ouvre sur l’écran du bas, sauf si son propre écran est réglé sur Haut.
- **Maintenir Retour** fait l’échange inverse, et <kbd>Home</kbd> remet tout en place comme d’habitude.
- Sans la bibliothèque (Tandem n’est pas lancé), l’écran du bas propose **Retour à Tandem**, qui descend l’appli au lieu de la fermer, et **Applis Android**.

## Où c’est gardé

Les choix propres à chaque appli sont gardés dans `app-prefs.json`, à côté des autres données de Tandem. **Paramètres › Tandem › Tes données › Sauvegarder** les enregistre avec **Systèmes et émulateurs**.
