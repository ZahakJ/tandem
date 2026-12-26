# Tes jeux sur ton PC : la Boutique

Garde tes propres jeux sur ton PC, parcours-les sur la console comme dans une boutique, et récupère ceux que tu veux quand tu veux. Rien n’est à vendre : la Boutique ne montre que les jeux que tu as mis toi-même sur ton PC.

> [!NOTE]
> Désactivé tant que tu n’as pas connecté de PC. Jusque-là, Tandem ne demande rien à personne pour ça, et rien ne tourne.

Il y a deux façons de se connecter. **Un dossier sur ton PC** est la plus simple : un programme gratuit et une commande. **RomM** est pour qui fait déjà tourner un serveur [RomM](https://romm.app).

## Connecter un dossier de ton PC

1. Sur le PC, installe [rclone](https://rclone.org/install/) (un petit programme pour Windows, macOS et Linux ; aucun compte à créer).
2. Mets tes jeux dans un seul dossier, avec un dossier par système : `Games/snes`, `Games/psx`… Les noms sont ceux que Tandem connaît du dossier `ROMs` ([tous les systèmes et leurs noms](platforms.md)).
3. Sur la console, ouvre la Boutique et appuie sur **Connecter** (ou **Paramètres › Bibliothèque et visuels › Jeux du PC › Connecter ton PC**), puis choisis **Dans un dossier de mon PC**. Tandem te guide étape par étape : <kbd>A</kbd> pour avancer, <kbd>B</kbd> pour revenir.
4. Sur le PC, ouvre le Terminal et tape la commande affichée par Tandem, avec ton dossier de jeux à la place de `"Games"`. Tu peux glisser le dossier dans le Terminal au lieu de taper où il se trouve.

   ```sh
   rclone serve webdav "Games" --read-only --dir-cache-time 10s --addr :8080 --user tandem --pass <le mot de passe affiché par Tandem>
   ```

   Laisse-la tourner tant que tu veux accéder à tes jeux. Sous Windows, autorise-la sur les réseaux privés quand le pare-feu le demande.
5. Tandem cherche ton PC sur ton Wi-Fi. Choisis-le quand il apparaît, ou utilise **Taper l’adresse**, avec le port : `192.168.1.20:8080`. (Windows : `ipconfig` ; macOS et Linux : tes réglages réseau, ou `ip addr`.)
6. Tandem prévient une fois que l’adresse n’est pas chiffrée, puis se connecte et dit combien de jeux il a trouvés.

Tandem crée un mot de passe rien que pour ça. **Nom et mot de passe**, sur la page de la commande, le change, ou change le port si un autre programme utilise déjà 8080.

Avec `--read-only`, rien ne peut être modifié ni supprimé sur ton PC par cette connexion, ni par Tandem ni par personne.

Les nouveaux jeux apparaissent quand rclone les remarque, jusqu’à cinq minutes après la copie. Ajoute `--dir-cache-time 10s` à la commande pour les voir plus vite.

### Si le pare-feu de ton PC bloque

Tandem dit **Ton PC ne répond pas** quand le PC ignore la connexion. Ouvre le port, pour ton réseau domestique seulement. Prends le port de ta commande, ou celui de RomM.

**Windows :** vérifie que ton réseau domestique est réglé sur **Privé** (Paramètres › Réseau et Internet). Puis, dans PowerShell ouvert en administrateur :

```powershell
New-NetFirewallRule -DisplayName "Tandem games" -Direction Inbound -Action Allow -Protocol TCP -LocalPort 8080 -Profile Private -RemoteAddress LocalSubnet
```

Si tu as un jour choisi **Annuler** quand le pare-feu a demandé, Windows bloque quand même rclone : dans **Autoriser une application via le Pare-feu Windows**, coche **Privé** pour rclone et laisse **Public** décoché.

**macOS :** seulement si le pare-feu est activé. Dans **Réglages Système › Réseau › Coupe-feu › Options**, ajoute rclone et choisis **Autoriser les connexions entrantes**. macOS autorise un programme sur tous les réseaux : arrête rclone quand tu emportes ton Mac ailleurs.

**Linux :** mets ton propre réseau à la place de `192.168.1.0/24`, et prends les lignes du pare-feu que tu as.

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

Un VPN est actif sur la console ou le PC ? Active son réglage pour le réseau local (souvent **accès LAN** ou **découverte du réseau local**).

### Avec chiffrement

Sur ton réseau à la maison, un mot de passe qui ne sert nulle part ailleurs suffit en général. Pour tout chiffrer aussi, crée un certificat une fois et donne-le à rclone :

```sh
openssl req -x509 -newkey rsa:2048 -nodes -days 3650 -subj "/CN=my-pc" -keyout key.pem -out cert.pem
openssl x509 -in cert.pem -noout -fingerprint -sha256
rclone serve webdav . --read-only --dir-cache-time 10s --addr :8443 --user tandem --pass <mot de passe> --cert cert.pem --key key.pem
```

Tape l’adresse avec `https://` devant. Tandem montre le code du certificat : accepte-le s’il est le même que celui affiché par la deuxième commande. Ensuite, Tandem ne parle qu’à ce certificat, et s’arrête s’il change un jour.

## Connecter RomM

RomM 4.8 ou plus récent.

1. Dans la Boutique, appuie sur **Connecter** (ou **Paramètres › Bibliothèque et visuels › Jeux du PC › Connecter ton PC**), choisis **RomM** et tape son adresse.
2. RomM 5.4 et plus récent : scanne l’image avec un téléphone connecté à RomM, ou ouvre la page indiquée par Tandem et entre le code. Versions plus anciennes, ou si tu préfères : **Autrement**, puis **Taper un code de RomM** (ton profil › **Client API Tokens** › **Pair device**), ou **Coller une clé** créée au même endroit.

Tandem demande seulement le droit de lire tes jeux, leurs images, tes plateformes et tes collections. Il ne demande jamais ton mot de passe RomM. Titres, descriptions et jaquettes viennent de RomM ; ce que tu modifies ou scrapes dans Tandem passe avant.

## La Boutique

Ouvre-la depuis la barre système en haut de l’accueil, depuis **Paramètres › Bibliothèque et visuels › Jeux du PC › Ouvrir la Boutique**, ou depuis les outils du menu Start.

![La Boutique avec un PC inventé : Ajouts récents d’abord, puis une rangée de jeux par système.](../../../../site/assets/screenshots/guide/shop.webp "La Boutique")
![L’écran du bas de la Boutique : le visuel et les infos du jeu sélectionné.](../../../../site/assets/screenshots/guide/shop-bottom.webp "Un jeu de ton PC")

| Bouton | Ce qu’il fait |
| --- | --- |
| <kbd>A</kbd> | Récupère le jeu, le lance s’il est déjà sur la console, ou montre son téléchargement |
| <kbd>X</kbd> | Cherche |
| <kbd>L1</kbd> / <kbd>R1</kbd> | Passe d’un système à l’autre |
| <kbd>Y</kbd> | Le menu d’un téléchargement, sur la page Téléchargements |
| <kbd>B</kbd> | Retour |

Le jeu en surbrillance occupe le haut de la page avec ses visuels, sa taille et s’il est déjà là. **Ajouts récents** vient en premier, puis une rangée par système ; **Tout voir** ouvre la suite. Les boutons au-dessus des rangées montrent tous les jeux, ceux qui sont seulement sur ton PC, ou ceux de la console.

Les jeux montrent leurs jaquettes tout seuls : les visuels déjà sur la console, sinon l’image que ton PC possède (une jaquette de RomM, ou une image rangée avec les jeux : `Some Game.png` à côté du jeu, `cover.jpg` dans son dossier, le `downloaded_media` d’ES-DE, ou ce qu’indique un `gamelist.xml`). Pour les autres, Tandem demande une fois si tes [sources d’images](scraping.md) peuvent chercher ; **Paramètres › Bibliothèque et visuels › Jeux du PC › Chercher les jaquettes** permet de changer d’avis. La jaquette vient avec le jeu quand tu le récupères. **Scraper la bibliothèque** trouve tout le reste, comme pour les jeux de la console.

## Dans ta bibliothèque

Les jeux de ton PC apparaissent aussi dans leurs systèmes, dans les collections et dans la recherche, dans chaque disposition, avec un petit nuage. Un jeu présent aux deux endroits n’apparaît qu’une fois, comme celui de la console : Tandem se fie au nom du fichier dans le même système, à son identifiant de titre, à son hash quand le serveur le donne, ou à son nom si la région, le disque et autres ne disent pas le contraire.

- <kbd>Y</kbd> sur une liste › **Dans la bibliothèque** montre tous les jeux, ceux de la console, ou ceux de ton PC, jusqu’à la fermeture de Tandem.
- **Jeux du PC dans la bibliothèque** désactivé garde les jeux que tu n’as pas dans la Boutique seulement.
- Quand ton PC est injoignable, ses jeux sont assombris avec un nuage barré. Les jeux de la console ne changent jamais.

## Récupérer un jeu

<kbd>A</kbd> montre sa taille, la place qui restera et où il ira ; **Récupérer** le lance. Un anneau sur sa tuile se remplit pendant qu’il arrive. Un téléchargement à la fois, les autres attendent leur tour.

- Les téléchargements continuent pendant que tu joues ou utilises d’autres applis, et reprennent où ils en étaient après une coupure ou un redémarrage. Tu peux éteindre les écrans et poser la console. Si ton PC reste injoignable quelques minutes, ils attendent et reprennent dès que Tandem le retrouve ; à 15 % de batterie ou moins, ils attendent le chargeur.
- **Téléchargements** (depuis la Boutique) dit pour chaque jeu ce qui se passe, et pourquoi s’il s’arrête. <kbd>A</kbd> fait toujours ce qui aide : mettre en pause, reprendre, libérer de la place, reconnecter. <kbd>Y</kbd> a le reste, comme faire passer un jeu en premier.
- Tout ce qu’il faut au jeu vient avec : disques, pistes, dossiers. Un `.zip` pour un système dont les émulateurs ne savent pas le lire est décompressé. Les `.7z` et `.rar` restent tels quels, et n’apparaissent que pour les systèmes qui les acceptent.
- Rien de ce qui est déjà sur la console n’est jamais remplacé. Si un fichier de ce nom existe, Tandem le dit et s’arrête.
- 200 Mo restent toujours libres.

**Enregistrer les jeux dans** choisit le dossier où vont les nouveaux jeux : `ROMs` de Tandem, ou un dossier que tu as ajouté, par exemple sur une carte SD.

Pour retirer un jeu de la console, <kbd>Y</kbd> › **Modifier le jeu** › **Retirer de cette console**. Il reste sur ton PC, et retrouve son nuage. Pour garder sa vignette, son temps de jeu et ses dossiers tels quels, [archive-le](library.md#archiving-a-game) plutôt.

## Garde tes sauvegardes sur ton PC

Tes sauvegardes peuvent être les mêmes sur tous tes appareils, grâce à un dossier sur ton propre PC. C’est désactivé tant que tu ne l’actives pas.

1. Crée sur ton PC un dossier vide pour les sauvegardes. N’utilise pas celui de tes jeux.
2. Lance la commande que Tandem affiche, à côté de celle de tes jeux :

   ```
   rclone serve webdav "Saves" --addr :8081 --user tandem --pass <le mot de passe affiché par Tandem>
   ```

3. Active les sauvegardes dans Tandem. Il trouve le dossier sur le même PC.

On peut écrire dans ce dossier, il a donc son propre mot de passe. Tes jeux restent en lecture seule. Avant de lancer un jeu, Tandem cherche un instant une sauvegarde plus récente ; si ton PC est éteint, le jeu démarre simplement. Si une sauvegarde plus récente met plus de trois secondes environ à arriver, Tandem montre où elle en est : attends, ou appuie sur <kbd>A</kbd> pour jouer avec la sauvegarde de cet appareil. Quand tu le fermes, la sauvegarde part vers ton PC. Si les deux ont changé, Tandem demande laquelle garder, signale la plus récente, et garde aussi l’autre. Deux appareils du même nom se distinguent par un petit code ; donne à chacun son nom dans les paramètres d’Android pour le voir à la place.

![Les deux écrans quand une sauvegarde a changé à deux endroits : Quelle sauvegarde veux-tu garder ? pour Coral Quest, avec Cet appareil et Autre appareil côte à côte, chacune avec sa date et sa taille, la plus récente signalée, et Décider plus tard en dessous.](../../../../site/assets/screenshots/guide/save-question.webp "Quelle sauvegarde veux-tu garder ? (illustration)")
![Sauvegardes précédentes de Coral Quest : trois sauvegardes en liste, chacune avec sa date, l’appareil d’où elle vient et sa taille.](../../../../site/assets/screenshots/guide/save-earlier.webp "Sauvegardes précédentes (illustration)")

| Pris en charge | |
|---|---|
| RetroArch | mGBA, Gambatte, Gearboy, SameBoy, gpSP, VBA-M, Snes9x, bsnes, FCEUmm, Nestopia, Mesen, Mesen-S, Genesis Plus GX, PicoDrive, Mupen64Plus-Next, ParaLLEl N64, PCSX-ReARMed. Pas les jeux sur disque, sauf PlayStation |
| melonDS | Sauvegardes à côté du jeu |

Les autres émulateurs et les états sauvegardés ne sont pas pris en charge. Tandem le dit sur le jeu. RomM ne peut pas encore garder ces sauvegardes.

## En cas de problème

| Tandem dit | Que faire |
| --- | --- |
| Rien n’est partagé là | Le PC est-il allumé, et rclone toujours lancé ? Sont-ils sur le même réseau ? Le pare-feu laisse-t-il passer rclone ? |
| Ton PC ne répond pas | C’est sans doute son pare-feu : [ouvre le port](#if-your-pcs-firewall-is-in-the-way). Un VPN peut faire pareil |
| Le mot de passe ne correspond pas | Recopie la commande : chaque nouvelle connexion a son propre mot de passe |
| Ce n’est pas ton dossier de jeux | Autre chose utilise ce port. Choisis-en un autre dans `--addr`, et dans l’adresse |
| Sans chiffrement, seules les adresses de ton réseau marchent | Hors de chez toi, utilise `https://`, ou un réseau privé comme Tailscale |
| Des fichiers ignorés | Leur nom est impossible sur Android ou sur une carte SD (`:`, `?`, un nom qui finit par un point…). Renomme-les sur le PC |
| Des jeux sont introuvables | Ton PC est allumé, mais le disque de ces jeux n’est pas là. À son retour, les jeux et leurs téléchargements reprennent tout seuls. Si tu les as supprimés, choisis **Jeux introuvables** › **Retirer de la liste** ; après 7 jours, ils partent tout seuls |

Ton PC a changé d’adresse ? Ouvre la Boutique : Tandem le cherche sur le même réseau et demande **Est-ce ton PC ?** Appuie sur **Connecter** et tout continue. Un nouveau mot de passe ? **Paramètres › Bibliothèque et visuels › Jeux du PC › Reconnecter** montre à nouveau ta commande. Ta liste et tes téléchargements restent.

## Ce que Tandem envoie, et garde

Tandem ne parle qu’à l’adresse que tu as tapée ou choisie, et seulement tant qu’un PC est connecté : quand tu ouvres Tandem (au plus toutes les 15 minutes), quand tu lui demandes de regarder, et quand tu récupères un jeu. Il ne suit aucune adresse vers laquelle le serveur l’enverrait ailleurs. Le mot de passe ou la clé est scellé avec le keystore d’Android dans un fichier qui n’est jamais dans les sauvegardes de Tandem ni d’Android, et il est retiré des rapports de bug. En [mode privé](privacy.md#private-mode), rien n’est envoyé, et un téléchargement en cours s’arrête où il en est.

**La recherche de ton PC** n’a lieu que tant que cette page est ouverte, ou tant que la Boutique est ouverte et que ton PC n’est plus où il était. Tandem demande aux adresses de ton propre réseau Wi-Fi (254 au plus, pendant 25 secondes au plus, et sur le seul port de la commande) si elles partagent un dossier. Il n’envoie ni nom ni mot de passe, ne passe jamais par un VPN, et ne cherche rien en mode privé. Sans chiffrement, aucune réponse ne peut prouver qu’elle vient de ton PC : une nouvelle adresse ne reçoit donc ton mot de passe qu’après ton accord ; un PC dont tu as accepté le certificat le prouve d’abord. Et une adresse qui ne répond plus comme ton PC ne reçoit rien.

**Déconnecter ton PC** oublie l’adresse, le mot de passe, la liste et les images. Les jeux de la console restent.
