# Notes

Les notes servent à garder une trace pendant que tu joues : ce que veut dire un glyphe, où était la clé, ce qu’il reste à faire. Chaque jeu a son propre carnet, et chaque note est un simple fichier Markdown dans `ROMs/notes`, à toi de le lire et de le modifier où tu veux.

## Ouvrir les notes

Trois façons d’y entrer, selon l’endroit où tu es.

- **Depuis un jeu :** <kbd>Y</kbd> › **Notes** sur n’importe quel jeu ouvre son carnet.
- **En jeu :** touche **Notes** parmi les outils de l’acolyte sur l’écran du bas (depuis le visuel du jeu, passe d’abord par son onglet **Acolyte**). Le carnet du jeu s’affiche là, au toucher, pendant que le jeu garde la manette. Voir [Pendant le jeu](#while-playing).
- **L’appli Notes** sur la grille d’accueil liste tous les carnets : **Général** d’abord, puis le jeu en cours, puis chaque jeu qui a des notes (les plus récents en premier), puis tes propres carnets.

## Une note

Une note peut mélanger texte, listes, glossaires, croquis et images, comme tu veux.

| Élément | Ce que c’est | Dans le fichier |
| --- | --- | --- |
| Texte | Paragraphes, titres, listes, citations, code : n’importe quel Markdown | Tel quel |
| Éléments de liste | À cocher au fur et à mesure | `- [ ] item`, `- [x] done` |
| Glossaire | Un tableau, Symbole et Sens pour commencer ; chaque symbole peut être dessiné | Un tableau Markdown, les dessins en images dans ses cases |
| Croquis | Un dessin sur papier | Une image : `![](Name.assets/sketch-….png)` |
| Captures et images | L’écran du jeu, ou une image de la Galerie, annotée et recadrée si tu veux | Une image |

**+ Note**, **+ Liste**, **+ Glossaire** et **+ Croquis** lancent chacun une note de ce type, mais n’importe quelle note peut tout contenir. Les nouvelles notes sont nommées d’après leur type et leur date (« Glossaire 3 nov. 14.02 ») ; renomme-les quand tu veux.

## Sur l’écran du haut

Sur l’écran du haut, tu passes d’un carnet et d’une note à l’autre à la manette.

| Où | Bouton | Ce que ça fait |
| --- | --- | --- |
| Carnets | <kbd>A</kbd> | Ouvre le carnet |
|  | <kbd>X</kbd> | Nouvelle note dans Général, ou nouveau carnet |
|  | <kbd>Y</kbd> | Ouvrir, Nouvelle note ici, Renommer (tes propres carnets), Supprimer le carnet (seulement s’il est vide, maintiens <kbd>A</kbd>) |
|  | <kbd>Select</kbd> | Cherche dans toutes les notes (titres et texte) ; la pastille en haut efface la recherche |
| Un carnet | <kbd>A</kbd> | Ouvre la note |
|  | <kbd>X</kbd> | Nouvelle note : Note, Liste, Glossaire ou Croquis (aussi les pastilles en haut) |
|  | <kbd>Y</kbd> | Renommer, Déplacer vers un autre carnet, Supprimer (maintiens <kbd>A</kbd>) |
|  | <kbd>B</kbd> | Retour aux carnets |
| Une note | <kbd>A</kbd> | Modifie l’élément sélectionné : un texte ouvre le clavier, un élément de liste se coche, une image s’ouvre pour dessiner dessus, une entrée de glossaire ouvre ses cases ; sur le titre, renomme la note |
|  | <kbd>X</kbd> | Ajoute du texte, des éléments de liste, une entrée de glossaire, un croquis ou une image de la Galerie, après l’élément sélectionné |
|  | <kbd>Y</kbd> | Les options de cet élément : modifier, légende, monter ou descendre, supprimer (Annuler pendant 6 secondes) ; pour un glossaire, aussi ses en-têtes, une nouvelle colonne, ou le supprimer ; sur le titre, Supprimer la note (maintiens <kbd>A</kbd>) |
|  | <kbd>B</kbd> | Retour au carnet |

**Pour écrire**, c’est le clavier d’Android.

- <kbd>Start</kbd> (ou le bouton OK du clavier) garde ce que tu as tapé.
- <kbd>B</kbd> garde le texte d’une note, et laisse un nom tel qu’il était.
- Quand tu ajoutes des éléments de liste, chaque OK en demande un nouveau ; laisse-en un vide pour arrêter.

**Les glossaires** sont faits pour les symboles : dessine le glyphe, écris ce que tu crois qu’il veut dire, et corrige quand tu en sais plus. Une entrée de glossaire ouvre ses cases : <kbd>A</kbd> écrit dans l’une, <kbd>Y</kbd> (ou un appui long) dessine dedans, sur une feuille carrée.

**Le tactile** marche partout : touche pour sélectionner, touche encore pour modifier, appui long pour les options.

## Dessiner

Croquis, symboles de glossaire et annotations sur les captures utilisent tous la même ardoise. Un doigt dessine sur l’un ou l’autre écran ; à la manette :

| Bouton | Ce que ça fait |
| --- | --- |
| Croix | Déplace le curseur (plus vite en maintenant) |
| <kbd>A</kbd> | Pose le stylo, ou le lève |
| <kbd>Y</kbd> | Outil suivant : Stylo, Gomme (efface des traits entiers), Recadrer (trace la zone à garder) |
| <kbd>L1</kbd> / <kbd>R1</kbd> | Encre : noir, rouge, bleu, vert, or |
| <kbd>L2</kbd> / <kbd>R2</kbd> | Plus fin ou plus épais |
| <kbd>X</kbd> / <kbd>Select</kbd> | Annuler / Rétablir |
| <kbd>Start</kbd> ou <kbd>B</kbd> | Enregistre et ferme |

Touche **Abandonner** pour sortir sans enregistrer.

<details>
<summary>Ce que devient l’image d’origine, et tes traits</summary>

Dessiner sur une capture ou une image garde l’original intact : la copie annotée (`…-marked.png`) le remplace dans la note, et l’original reste dans le dossier de la note. Chaque dessin garde ses traits à côté de lui (`….strokes.json`), pour qu’il se rouvre et que tu continues, annulation comprise, avec le recadrage toujours réglable (**Image entière** l’enlève).

</details>

## Pendant le jeu

Sur l’écran du bas, **Notes** affiche les notes du jeu au toucher, pour que le jeu garde la manette.

- **+ Capture** crée une nouvelle note avec une capture d’écran du jeu, prise à cet instant ; dans une note, **+ Capture** en ajoute une. Touche la capture pour entourer l’indice ou la recadrer. Il faut [l’accès à l’appareil](resume.md), comme pour le bouton Capture de l’acolyte.
- **+ Note**, **+ Liste**, **+ Glossaire** et **+ Croquis** lancent des notes ; dans une note, **+ Texte**, **+ Élément**, **+ Entrée** et **+ Croquis** y ajoutent quelque chose.
- **Touche** un texte pour le modifier, un élément de liste pour le cocher, une image pour dessiner dessus. Dans un glossaire, touche un symbole pour le dessiner et un sens pour l’écrire (maintiens une case pour l’autre). Maintiens n’importe quel élément pour **Monter**, **Descendre**, **Supprimer** et plus.
- Touche le nom de la note pour la renommer. **‹** revient en arrière ; **‹ Acolyte** retourne à l’acolyte.

> [!NOTE]
> Écrire fait apparaître le clavier d’Android, qui a besoin de la manette tant qu’il est affiché. Une fois que tu as fini, Tandem rend la manette au jeu (avec l’accès à l’appareil ; sans, touche l’écran du jeu).

L’écran du bas ne s’assombrit pas tant que les notes sont ouvertes.

## Où elles sont rangées

Chaque carnet est un dossier dans `ROMs/notes`, et chaque note un fichier Markdown avec un dossier `.assets` pour ses images :

```text
ROMs/notes/
  General/
    Shopping.md
  Chants of Sennaar/
    .game                     which game this notebook belongs to
    Glyphs.md
    Glyphs.assets/            the note's pictures
      shot-2026-11-03_14-02-11.png
      symbol-2026-11-03_14-05-40.png
      symbol-2026-11-03_14-05-40.strokes.json
```

Les liens vers les images sont relatifs : un carnet peut être copié n’importe où et s’ouvrir quand même dans n’importe quelle appli Markdown (Obsidian, Markor, un éditeur de texte).

> [!IMPORTANT]
> Les notes ne font pas partie des sauvegardes de Tandem (ce sont déjà tes propres fichiers), et désinstaller Tandem les laisse où elles sont. Les notes du journal, c’est autre chose : une ligne par session de jeu ou par jeu, gardée avec les données de Tandem. Voir [Confidentialité](privacy.md).

<details>
<summary>Renommer, modifier à la main, et jeux masqués</summary>

- Le carnet d’un jeu porte le nom du jeu (avec son système quand deux jeux ont le même titre) et se retrouve grâce à son fichier `.game` : tu peux donc renommer le dossier. Un dossier que tu as créé à la main avec le nom du jeu est repris tel quel.
- Renommer ou déplacer une note emporte son dossier `.assets` et ses liens avec elle. Supprimer une note supprime aussi son dossier `.assets`.
- Les fichiers que tu ajoutes ou modifies toi-même apparaissent à la prochaine ouverture de la liste. Le Markdown que Tandem n’affiche pas de façon spéciale reste tel que tu l’as écrit ; quand Tandem enregistre une note, il ne fait que ranger les espaces entre les éléments, les cases à cocher (`- [ ]`) et les tableaux.
- Les notes des jeux masqués restent hors de l’appli Notes tant que les jeux masqués sont cachés, comme les jeux eux-mêmes. Les fichiers sont toujours dans `ROMs/notes`, où toute appli qui a accès au stockage peut les lire.

</details>
