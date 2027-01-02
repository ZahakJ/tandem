# Système : mémoire et stockage

**Système** montre ce qui tourne sur ta console et ce qui remplit son stockage, et te permet de fermer des applis et de supprimer des fichiers. Bien pratique quand un truc ouvert hors de Tandem continue de tourner : la page Reprendre de Tandem ne connaît que les jeux qu’il a lancés, Système, lui, voit tout.

Ouvre-le avec <kbd>A</kbd> sur le widget **Stockage** ou **Moniteur système** (chacun ouvre son propre onglet), depuis **Start › Mémoire et stockage**, ou cherche-le (<kbd>X</kbd>, puis « system », « ram » ou « storage »). Il n’est pas sur la grille de l’accueil par défaut : <kbd>Y</kbd> sur une case vide › **Nouveau ›** › **Appli Tandem…** l’y ajoute.

<kbd>L1</kbd> et <kbd>R1</kbd> passent d’un onglet à l’autre parmi les trois : Mémoire, Stockage et **Moniteur**, [Moniteur Tandem](monitor.md) (la vraie fréquence d’images et ce qui freine un jeu). L’écran du bas montre l’appli ou le fichier sélectionné, ou le détail de tout l’onglet ; sur Moniteur, un coup d’œil en direct sur la mémoire libre, les applis qui en prennent le plus et le stockage libre.

Système voit les autres applis grâce à [l’accès à l’appareil](resume.md), comme Reprendre. Sans lui, Mémoire ne montre que Tandem et Stockage ne peut pas mesurer les applis ni les données des émulateurs ; les deux le signalent.

## Mémoire

![Système sur l’onglet Mémoire : un anneau avec 60 % utilisés et 4,9 Go libres sur 12 Go, un graphique de la dernière minute, la mémoire utilisée, le cache et le swap ; à droite ce qui tourne : Coral Quest en arrière-plan, Tandem au premier plan, Android lui-même et deux applis.](../../../../site/assets/screenshots/guide/system-memory.webp "Mémoire")

- **La mémoire libre** est ce que les applis peuvent avoir tout de suite (le chiffre « disponible » d’Android, cache qu’il peut rendre compris). Le graphique montre la dernière minute. Il se met à jour environ une fois par seconde quand tu utilises Tandem et se met en pause dès que tu le laisses tranquille : il ne coûte donc rien en arrière-plan.
- **La liste** contient toutes les applis en cours, les plus gourmandes d’abord : jeux et émulateurs avec le visuel de leur jeu, applis ouvertes hors de Tandem, et services d’Android. Chacune indique si elle est **Au premier plan**, **Active** (visible ou audible, comme de la musique), en **Arrière-plan** ou **En cache** (gardée seulement pour s’ouvrir plus vite).
- **Les tailles** sont la juste part de chaque appli : ce que plusieurs applis utilisent ensemble est partagé entre elles, si bien que le total de la liste correspond à ce qui est vraiment utilisé. **Cœur du système**, c’est ce qu’occupent le noyau et les pilotes d’Android, et qui n’appartient à aucune appli. La mesure prend jusqu’à une seconde : elle se fait donc à l’ouverture de la page, puis environ une fois par minute ; <kbd>Select</kbd> la refait.
- <kbd>A</kbd> ramène une appli au premier plan, dans sa propre fenêtre.
- <kbd>Y</kbd> la ferme. Appuie deux fois : fermer un jeu fait perdre tout ce qui n’est pas sauvegardé.
- <kbd>X</kbd> ferme toutes les applis en arrière-plan qui ne sont ni un jeu ni un émulateur. Les applis que tu utilises (au premier plan, qui jouent de la musique) restent ouvertes.
- Un cadenas marque ce que Tandem ne ferme jamais : Tandem lui-même, les composants d’Android (System UI, Services Google Play, Shizuku), ton clavier et ton appli d’écran d’accueil. L’écran du bas explique pourquoi.

## Stockage

![Système sur l’onglet Stockage : 113 Go libres avec une barre colorée et la liste de ce qui le remplit (Jeux, Jeux PC, Images et vidéos, Données des émulateurs, Tandem) ; à droite les Emplacements : Stockage interne, ROMs, Plus gros fichiers, Caches des émulateurs et Vieux caches de shaders, chacun avec sa taille.](../../../../site/assets/screenshots/guide/system-storage.webp "Stockage")

- **L’espace libre** et une barre de ce qui remplit le reste : **Jeux** (tes dossiers de jeux, par système), **Jeux PC**, **Images et vidéos** (ce que Tandem a téléchargé), **Données des émulateurs**, **Tandem**, **Applis** et **Autre**. <kbd>A</kbd> sur l’un d’eux t’emmène là où se trouve son espace.
- Les tailles sont mesurées en arrière-plan tant que l’onglet est ouvert, et gardées pour la prochaine fois. <kbd>Select</kbd> les remesure.
- **Emplacements** : tout ton stockage et ton dossier de jeux à parcourir, **Plus gros fichiers**, **Caches des émulateurs**, **Vieux caches de shaders** (inutilisés depuis 30 jours) et **Cache de Tandem**.
- **Parcourir** : les dossiers d’abord, avec leurs tailles au fur et à mesure qu’elles sont mesurées. <kbd>A</kbd> ouvre un dossier, <kbd>B</kbd> revient en arrière, <kbd>X</kbd> trie par taille, nom ou date.
- **Supprimer** : <kbd>Y</kbd> › **Supprimer…**, puis maintiens <kbd>A</kbd>. La question dit ce qui part et combien de place ça libère. Le fichier d’un jeu est supprimé comme le fait **Supprimer le jeu**, donc il quitte ta bibliothèque avec toutes ses parties.

Certaines choses ne peuvent pas être supprimées ici : tout ton stockage, un dossier de jeux que lit Tandem (ou un dossier qui en contient un), les dossiers propres à Android (DCIM, Download et compagnie : ce qu’il y a dedans peut partir), les données de Tandem, et tout ce que les applis gardent dans `Android/`, sauf les caches des émulateurs. Vider un cache demande une confirmation de plus : l’émulateur le reconstruit, donc un jeu peut saccader un peu la première fois après.
