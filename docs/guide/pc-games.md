# Your games on your PC: the Shop

Keep your own games on your PC, browse them on the handheld like a console's store, and get the ones you want when you want them. Nothing is for sale: the Shop only ever shows games you put on your own PC.

> [!NOTE]
> Off until you connect a PC. Until then Tandem asks nothing of anyone for this, and nothing runs for it.

There are two ways to connect. **A folder on your PC** is the simple one: one free program and one command. **RomM** is for people who already run a [RomM](https://romm.app) server.

## Connect a folder on your PC

1. On the PC, install [rclone](https://rclone.org/install/) (one small program for Windows, macOS and Linux; no account needed).
2. Put your games in one folder, with a folder of its own for each system: `Games/snes`, `Games/psx`… The names are the ones Tandem knows from the `ROMs` folder ([every system and its names](platforms.md)).
3. On the handheld, open the Shop and press **Connect** (or **Settings › Library & art › PC games › Connect your PC**), then choose **A folder on my PC**. Tandem guides you one step at a time: <kbd>A</kbd> goes on, <kbd>B</kbd> goes back.
4. On the PC, open Terminal and type the command Tandem shows, with your own games folder in place of `"Games"`. You can drag the folder into Terminal instead of typing where it is.

   ```sh
   rclone serve webdav "Games" --read-only --dir-cache-time 10s --addr :8080 --user tandem --pass <the password Tandem shows>
   ```

   Leave it running while you want to reach your games. On Windows, allow it on private networks when the firewall asks.
5. Tandem looks for your PC on your Wi-Fi. Choose it when it shows up, or **Type the address** yourself, with the port: `192.168.1.20:8080`. (Windows: `ipconfig`; macOS and Linux: your network settings, or `ip addr`.)
6. Tandem warns once that the address has no encryption, then connects and says how many games it found.

Tandem makes a password for this alone. **Name and password**, on the command’s page, changes it, or the port if another program already uses 8080.

`--read-only` means nothing can be changed or deleted on your PC over this connection, by Tandem or by anyone else.

New games show after rclone notices them, up to five minutes after you copy them in. Add `--dir-cache-time 10s` to the command to have them sooner.

### If your PC’s firewall is in the way

Tandem says **Your PC doesn’t answer** when the PC drops the connection. Let the port in, from your home network only. Use the port of your own command, or RomM’s.

**Windows:** make sure your home network is set to **Private** (Settings › Network & internet). Then, in PowerShell opened as administrator:

```powershell
New-NetFirewallRule -DisplayName "Tandem games" -Direction Inbound -Action Allow -Protocol TCP -LocalPort 8080 -Profile Private -RemoteAddress LocalSubnet
```

If you once pressed **Cancel** when the firewall asked, Windows blocks rclone all the same: in **Allow an app through Windows Firewall**, tick **Private** for rclone and leave **Public** empty.

**macOS:** only if the firewall is on. **System Settings › Network › Firewall › Options**, add rclone and choose **Allow incoming connections**. macOS allows a program on every network, so stop rclone when you take your Mac elsewhere.

**Linux:** put your own network in place of `192.168.1.0/24`, and use the lines for the firewall you have.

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

Is a VPN on, on the handheld or the PC? Turn on its setting for the local network (often **LAN access** or **local network discovery**).

### With encryption

On your own home network, a password you use nowhere else is usually enough. To encrypt everything as well, make a certificate once and give it to rclone:

```sh
openssl req -x509 -newkey rsa:2048 -nodes -days 3650 -subj "/CN=my-pc" -keyout key.pem -out cert.pem
openssl x509 -in cert.pem -noout -fingerprint -sha256
rclone serve webdav . --read-only --dir-cache-time 10s --addr :8443 --user tandem --pass <password> --cert cert.pem --key key.pem
```

Type the address with `https://` in front. Tandem shows the certificate's code: accept it when it is the one the second command printed. From then on Tandem talks to that certificate only, and stops if it ever changes.

## Connect RomM

RomM 4.8 or later.

1. In the Shop, press **Connect** (or **Settings › Library & art › PC games › Connect your PC**), choose **RomM** and type its address.
2. RomM 5.4 and later: scan the picture with a phone signed in to RomM, or open the page Tandem shows and enter the code. Earlier versions, or if you prefer: **Another way**, then **Type a code from RomM** (your profile › **Client API Tokens** › **Pair device**), or **Paste a key** you made there.

Tandem asks only for permission to read your games, their pictures, your platforms and your collections. It never asks for your RomM password. Titles, descriptions and covers come from RomM; what you change or scrape in Tandem goes first.

## The Shop

Open it from the system bar at the top of the home, from **Settings › Library & art › PC games › Open the Shop**, or from the tools on the Start menu.

![The Shop with a made-up PC: Recently added first, then a row of games for each system.](../../site/assets/screenshots/guide/shop.webp "The Shop")
![The bottom screen of the Shop: the highlighted game's art and details.](../../site/assets/screenshots/guide/shop-bottom.webp "A game on your PC")

| Button | What it does |
| --- | --- |
| <kbd>A</kbd> | Gets the game, plays it if it is already on this device, or shows its download |
| <kbd>X</kbd> | Searches |
| <kbd>L1</kbd> / <kbd>R1</kbd> | Steps through the systems |
| <kbd>Y</kbd> | A download's menu, on the Downloads page |
| <kbd>B</kbd> | Back |

The highlighted game fills the top with its art, how big it is and whether it is here. **Recently added** leads, then a row for each system; **See all** opens everything in it. The buttons above the rows show all games, only those still on your PC, or those on this device.

Games show their covers by themselves: the art already on the device, else the picture your PC has (a RomM cover, or one kept with the games: `Some Game.png` beside the game, `cover.jpg` in its folder, ES-DE’s `downloaded_media`, or what a `gamelist.xml` names). For the rest, Tandem asks once whether your [artwork sources](scraping.md) may look; **Settings › Library & art › PC games › Find covers** changes that later. A cover comes along when you get the game. **Scrape library** finds everything else, as for games on the device.

## In your library

Games on your PC also show in their systems, in collections and in search, in every layout, with a small cloud. A game that is on both shows once, as the one on the device: Tandem goes by the file's name in the same system, by its title ID, by its hash when the server gives one, or by its name when region, disc and the like don’t say otherwise.

- <kbd>Y</kbd> on a list › **In the library** shows all games, those on this device, or those on your PC, until Tandem closes.
- **PC games in the library** off keeps games you haven't got in the Shop only.
- While your PC can't be reached, its games are dimmed with a crossed-out cloud. Games on the device are never affected.

## Getting a game

<kbd>A</kbd> shows how big it is, what stays free and where it goes; **Get** starts it. A ring on its tile fills while it comes. One download runs at a time, the rest wait in order.

- Downloads go on while you play or use other apps, and pick up where they stopped after a lost connection or a restart. You can turn the screens off and put the handheld down. If your PC stays away for a few minutes they wait, and go on when Tandem next finds it; with 15% of battery or less they wait for the charger.
- **Downloads** (from the Shop) says of each game what happens now, and why when it stops. <kbd>A</kbd> always does what helps: pause, resume, free up space, connect again. <kbd>Y</kbd> has the rest, such as moving one to the front.
- Everything a game needs comes with it: discs, tracks, folders. A `.zip` for a system whose emulators can't read one is unpacked. `.7z` and `.rar` files are left as they are, and only show for systems that take them.
- Nothing already on the device is ever replaced. If a file of that name is there, Tandem says so and stops.
- 200 MB are always left free.

**Save games to** chooses which game folder new games go into: Tandem's `ROMs`, or one you added, such as on an SD card.

To take a game off the device, <kbd>Y</kbd> › **Edit game** › **Remove from this device**. It stays on your PC, and shows with its cloud again. To keep its tile, play time and folders as they are, [archive it](library.md#archiving-a-game) instead.

## Keep your saves on your PC

Your saves can stay the same on every device, through a folder on your own PC. It is off until you turn it on.

1. Make an empty folder on your PC for saves. Don't use your games folder.
2. Run the command Tandem shows, beside the one for your games:

   ```
   rclone serve webdav "Saves" --addr :8081 --user tandem --pass <the password Tandem shows>
   ```

3. Turn saves on in Tandem. It finds the folder on the same PC.

This folder can be written to, so it has its own password. Your games stay read-only. Before a game starts, Tandem looks for a newer save for a moment; if your PC is off, the game just starts. If a newer save takes more than about three seconds to come, Tandem shows how far it is: wait, or press A to play with the save on this device. After you close it, the save goes to your PC. If both changed, Tandem asks which to keep, marks the newer one, and keeps the other too. Two devices with the same name are told apart by a short code; give each its own name in Android's settings to see that instead.

![Both screens when a save changed in two places: Which save do you want to keep? for Coral Quest, with This device and Other device side by side, each with its date and size, the newer one marked, and Decide later below.](../../site/assets/screenshots/guide/save-question.webp "Which save do you want to keep? (an illustration)")
![Earlier saves for Coral Quest: three saves in a list, each with its date, the device it came from and its size.](../../site/assets/screenshots/guide/save-earlier.webp "Earlier saves (an illustration)")

| Covered | |
|---|---|
| RetroArch | mGBA, Gambatte, Gearboy, SameBoy, gpSP, VBA-M, Snes9x, bsnes, FCEUmm, Nestopia, Mesen, Mesen-S, Genesis Plus GX, PicoDrive, Mupen64Plus-Next, ParaLLEl N64, PCSX-ReARMed. Not disc games, except PlayStation |
| melonDS | Saves kept beside the game |

Other emulators and save states aren't covered. Tandem says so on the game. RomM can't hold these saves yet.

## If something goes wrong

| Tandem says | What to do |
| --- | --- |
| Nothing is shared there | Is the PC on, and rclone still running? Are both on the same network? Is the firewall letting rclone through? |
| Your PC doesn’t answer | Its firewall is the likely reason: [let the port in](#if-your-pcs-firewall-is-in-the-way). A VPN can do the same |
| The password didn’t match | Copy the command again: each new connection has its own password |
| That isn’t your games folder | Something else uses that port. Choose another in `--addr`, and in the address |
| Without encryption, only addresses on your own network work | Outside your home, use `https://`, or a private network such as Tailscale |
| Some files were left out | Their names can't be kept on Android or on an SD card (`:`, `?`, a name ending in a dot…). Rename them on the PC |
| Some games can’t be found | Your PC is on, but the drive with those games isn't. Once it is back, the games and their downloads go on by themselves. If you deleted them, choose **Games not found** › **Remove from the list**; after 7 days they go by themselves |

Did your PC get a new address? Open the Shop: Tandem looks for it on the same network and asks **Is this your PC?** Press **Connect** and everything goes on. A new password? **Settings › Library & art › PC games › Connect again** shows your command again. Your list and downloads stay.

## What Tandem sends, and keeps

Tandem talks only to the address you typed or picked, only while a PC is connected: when you open Tandem (at most every 15 minutes), when you ask it to look, and when you get a game. It follows no address the server points elsewhere. The password or key is sealed with the Android keystore in a file that is never in Tandem's or Android's backups, and is taken out of bug reports. In [private mode](privacy.md#private-mode) nothing is sent, and a download under way stops where it is.

**Looking for your PC** happens only while that page is open, or while the Shop is open and your PC isn’t where it was. Tandem asks the addresses of your own Wi-Fi network (254 at most, for 25 seconds at most, on the command’s port alone) whether they share a folder. It sends no name and no password, never goes through a VPN, and doesn’t look at all in private mode. Without encryption no answer can prove that it comes from your PC, so a new address gets your password only after you say yes; one with a certificate you accepted proves itself first. And an address that no longer answers like your PC gets nothing.

**Disconnect your PC** forgets the address, the password, the list and the pictures. Games on the device stay.
