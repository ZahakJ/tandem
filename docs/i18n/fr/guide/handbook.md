# Le Guide

Ce guide, dans Tandem : toutes ses pages, à lire à la manette sur la console, sans connexion Internet. Il est fabriqué à partir du même Markdown que ce site au moment où Tandem est compilé, donc les deux disent toujours la même chose.

![L’accueil du Guide : la barre de recherche, Reprendre là où tu t’es arrêté sur Installer Tandem sur l’AYN Thor, et les cartes de la rubrique Démarrer : Bien démarrer, Tous les paramètres, FAQ et dépannage, Le Guide.](../../site/assets/screenshots/guide/handbook-home.webp "L’accueil du Guide")

## L’ouvrir

- **Le dock.** Un Tandem tout neuf a le Guide dans son dock : la vignette rose avec Pip qui jette un œil par-dessus un livre. Sur l’accueil du Guide lui-même, <kbd>Y</kbd> l’ajoute au dock ou l’en retire.
- **Paramètres › Jeu et système › Mises à jour › Guide.**
- **En savoir plus** depuis n’importe quel paramètre : sélectionne une ligne dans les Paramètres et appuie sur <kbd>Y</kbd>. Le Guide s’ouvre sur la ligne de ce paramètre dans [Tous les paramètres](settings.md), en surbrillance un instant ; <kbd>B</kbd> te ramène à la ligne.
- **La grille d’icônes.** **Start › Nouveau › Ajouter à l’accueil…** propose le Guide avec les autres applis de Tandem.

## L’accueil

Les rubriques du guide (Démarrer, Jouer, À ton goût, Bibliothèque, Appareil), chacune avec une carte par page, dans le même ordre que sur le site. La carte du haut sert à chercher ; en dessous, **Reprendre là où tu t’es arrêté** ouvre la dernière page lue, à l’endroit où tu t’es arrêté.

## Lire une page

Une page se lit comme ici : titres, listes, tableaux, captures d’écran du guide, notes et astuces, blocs dépliables, et chaque bouton dessiné comme le vrai bouton, dans le style d’icônes que tu as choisi (Xbox, PlayStation, Nintendo ou celui de Tandem). Les liens vers d’autres pages et vers une partie de page restent dans le Guide ; les liens vers le web ouvrent le navigateur.

| Bouton | Ce qu’il fait |
| --- | --- |
| <kbd>▲</kbd> / <kbd>▼</kbd> | Fait défiler |
| <kbd>◀</kbd> / <kbd>▶</kbd> | Choisit un lien, un bloc dépliable ou une image à l’écran, l’un après l’autre |
| <kbd>A</kbd> | Ouvre ce qui est choisi : suit le lien, déplie ou replie le bloc, montre l’image en grand |
| <kbd>L1</kbd> / <kbd>R1</kbd> | La page d’avant ou d’après, dans l’ordre du guide |
| <kbd>L2</kbd> / <kbd>R2</kbd> | Un écran entier plus haut ou plus bas |
| <kbd>Start</kbd> (ou <kbd>Y</kbd>) | Le sommaire de la page, et en dessous les boutons que le côté ne montre pas ; <kbd>A</kbd> sur un titre y va |
| <kbd>X</kbd> | Cherche dans toutes les pages |
| <kbd>Select</kbd> | L’écran du bas : le sommaire, ou l’image où tu en es |
| <kbd>B</kbd> | Revient là où tu étais : la page d’avant un lien, la recherche, l’accueil, puis la sortie |

Le tactile marche aussi : touche un lien, un bloc dépliable ou une image.

![Tous les paramètres ouvert via En savoir plus sur Inverser A et B : sa ligne dans le tableau Commandes, avec les boutons A, B, X et Y dessinés dans le texte, et sur le côté la partie où tu es et les boutons.](../../site/assets/screenshots/guide/handbook-page.webp "Une page : tableaux, liens et vrais boutons") ![L’écran du bas pendant la lecture de Tous les paramètres : son sommaire, Commandes en surbrillance, avec les étiquettes Sommaire et Image en haut.](../../site/assets/screenshots/guide/handbook-bottom.webp "L’écran du bas : le sommaire")

Le côté de l’écran montre la partie où tu es, où tu en es dans la page et le temps de lecture, et quatre boutons : choisir un lien (ou ce que <kbd>A</kbd> en fait), tourner les pages, le sommaire et le retour. Les autres attendent sous le sommaire. Pendant la lecture, <kbd>Start</kbd> appartient au Guide : il ouvre le sommaire, comme il ouvre **Aller à la page** dans la notice d’un jeu ; sur l’accueil du Guide et dans la recherche, il ouvre le panneau Start, comme dans les autres applis de Tandem. Chaque page garde ta place : quitte-la et reviens, même après un redémarrage, elle s’ouvre là où tu t’es arrêté.

## L’écran du bas

Pendant la lecture, l’écran du bas montre le sommaire de la page, la partie où tu es en surbrillance, et toucher un titre t’y emmène. Ou bien, avec <kbd>Select</kbd> ou l’étiquette **Image**, il montre en grand l’image près de laquelle tu lis, avec sa légende, pour que l’écran du haut reste sur le texte.

## Rechercher

<kbd>X</kbd> tape sur le clavier à la manette ; les résultats arrivent à mesure que tu tapes. Chaque mot tapé doit se trouver quelque part dans le titre de la page, le titre de la partie ou son texte. Majuscules et accents ne comptent pas. Chaque résultat nomme la page et la partie, avec les mots autour de la correspondance, et <kbd>A</kbd> ouvre la page pile à cet endroit.

## Dans ta langue

Les boutons, l’aide et les rubriques du Guide sont dans la langue de Tandem. Une page traduite dans cette langue remplace la version anglaise ; toutes les autres pages restent en anglais. Les pages traduites vivent dans `docs/i18n/<language>/guide/`, à côté des pages anglaises de `docs/guide/` ([Traduire](../../../TRANSLATING.md)). Une page en arabe se lit de droite à gauche ; une page anglaise se lit toujours de gauche à droite, quelle que soit la langue.

![Cette page en arabe : le texte et sa liste se lisent de droite à gauche, le panneau latéral est à droite, avec les boutons Y et B dessinés au milieu des phrases en arabe.](../../site/assets/screenshots/guide/handbook-arabic.webp "العربية : une page traduite")

## Comment il est fait

Quand Tandem est compilé, `docs/guide/*.md`, leurs traductions et les captures d’écran qu’elles montrent sont copiés dans l’appli, et Tandem lit lui-même ce Markdown. Corrige une page ici, et le prochain Tandem l’aura. Les pages et leurs images pèsent environ 3 Mo dans l’appli (les images sont allégées avec cwebp à la compilation).
