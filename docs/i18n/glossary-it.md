# Italian glossary (Italiano)

The words Tandem uses in Italian, chosen once and used everywhere. Read this before translating or reviewing any
`values-it/strings_*.xml`. When a choice changes, change it here first, then in every file.

A starting point: whoever translates Tandem into Italian decides, and may change any word below. How to translate, and
when Italian shows up in Tandem's list of languages: [TRANSLATING.md](../TRANSLATING.md#for-translators).

## Voice

- The player is **tu**, everywhere: “Premi Y”, “La tua libreria”, “Puoi…”. Never *Lei*, never *voi*.
- **Register:** warm, plain and short, like the settings of a Nintendo console. One short sentence is enough.
- **Pip** says *io* and talks to *tu*, in short lines: “Ciao, sono Pip!”. Playful, never childish, no dialect.
- **Labels:** only the first word has a capital (“Modifica griglia”, never “Modifica Griglia”). Buttons and actions are
  the *tu* imperative, as Android has them: “Scegli”, “Nascondi questo gioco”, “Aggiungi a una cartella”.
- Italian runs 15–25 % longer than English: prefer the shorter natural word (*app* over *applicazione*).
- English words Italian players use stay in English and take no plural *s*: *i trailer*, *due widget*.

## Typography

- Accents, never apostrophes: “è”, “più”, “può”, “È” (not “E'”).
- An apostrophe is written `\'` in the XML: `un\'ora`.
- Quotation marks follow the English string. The ellipsis is the one character `…`, glued to the word.
- The path arrow `›` and the dot `·` stay as in English, with a space each side.
- Numbers: “12 giochi”, “87%” (no space), “1,5 GB”. Android formats sizes itself.
- Plurals: `one` and `other` (`many` is allowed, for “1.000.000 di giochi”). `one` is only 1: “0 giochi” is `other`.

## Never translated

Tandem, Pip, Shizuku, Cocoon, ES-DE, RetroAchievements, Steam, Discord, GitHub, LaunchBox, libretro, IGDB,
SteamGridDB, ScreenScraper, HowLongToBeat, Sunshine, Moonlight, Peanuts Native, the emulators, game titles, song and
soundtrack names, Tandem Monitor, Bump, Spotlight, Deck, Orbit, Prism, file paths and formats (ROMs/…, gamelist.xml,
PNG), button letters (A, B, X, Y, L1, R1, L2, R2, Start, Select, Home), Wi-Fi, Bluetooth, USB, PIN, root. System names
come from `platforms.json` and stay as they are there.

## Android's own words (match the device)

| English | Italian | Note |
| --- | --- | --- |
| Settings | Impostazioni | Android IT |
| Quick settings | Impostazioni rapide | |
| Home app | App Home | Android IT |
| Battery saver | Risparmio energetico | |
| Notifications | Notifiche | |
| Brightness / Volume / Muted | Luminosità / Volume / Muto | |
| Screensaver / Wallpaper | Salvaschermo / Sfondo | |
| Back up / Restore | Esegui il backup / Ripristina | |
| Language / System default | Lingua / Predefinita di sistema | |
| Auto-rotate / Refresh rate | Rotazione automatica / Frequenza di aggiornamento | |
| Uninstall / App info | Disinstalla / Informazioni app | |
| Permission / Allow | Autorizzazione / Consenti | |
| Undo / Search | Annulla / Cerca | |
| Back / Close / Cancel / Done / Choose / Clear | Indietro / Chiudi / Annulla / Fine / Scegli / Cancella | Undo and Cancel are both *Annulla*, as on Android |
| On / Off | Attivato / Disattivato | |
| Internal storage / SD card / free | Memoria interna / Scheda SD / liberi | “12 GB liberi” |
| Download / Screenshot | Scarica / Screenshot | |

## Tandem's words

| English | Italian | Why |
| --- | --- | --- |
| Home (Tandem's home) | Home | Feminine: *la Home* |
| Layout | Layout | |
| Library | Libreria | What Steam says; never *biblioteca* |
| System (a console or platform) | Sistema | |
| Game / Emulator | Gioco / Emulatore | |
| Handheld | Console | *la console* |
| Top screen / Bottom screen / Other screen | Schermo superiore / Schermo inferiore / Altro schermo | As on the Nintendo DS; tight labels: Sopra / Sotto |
| Make it yours | Fallo tuo | |
| Two screens | Due schermi | |
| Sound & music / Controls / Library & art | Suoni e musica / Comandi / Libreria e grafica | |
| Icon grid / Shelves / Carousel / Console / Stage / Library (layouts) | Griglia di icone / Scaffali / Carosello / Console / Palco / Libreria | |
| Theme / Theme pack / Accent color | Tema / Pacchetto di temi / Colore principale | |
| Tile | Riquadro | |
| Folder / Smart folder / Collection / Genre | Cartella / Cartella smart / Raccolta / Genere | |
| Pin / Unpin | Fissa / Non fissare più | |
| Art, artwork | Grafica | |
| Box art, cover | Copertina | |
| Hero (wide art) / Logo | Immagine larga / Logo | |
| Scrape | Cerca grafica e dettagli | *Scraping* only where the word itself is explained |
| Details | Dettagli | |
| Continue playing / Now playing | Continua a giocare / In gioco | |
| Resume | Riprendi | |
| Play | Gioca | |
| Favorites / Status | Preferiti / Stato | |
| Backlog / Playing / Finished / Completed / Shelved | Da giocare / In corso / Finiti / Completati / In pausa | |
| Up next / Play next | Prossimi giochi / Gioca dopo | |
| Hidden games / Hide / Private mode | Giochi nascosti / Nascondi / Modalità privata | |
| Archive / Get back (a game) | Archivia / Recupera | |
| Save, saves (a game's data) | Salvataggio, salvataggi | |
| Controller / D-pad / Hold | Controller / Croce direzionale / Tieni premuto | |
| Companion (bottom screen while playing) | Compagno | |
| Achievement / Trophy | Obiettivo / Trofeo | |
| Stats / Play time | Statistiche / Tempo di gioco | |
| Journal / Notes / Gallery | Diario / Note / Galleria | |
| the Plaza | la Piazza | |
| Handbook / Learn more | Guida / Scopri di più | |
| PC (the player's own) | il tuo PC | |

## Menu paths

Text that names a menu uses exactly the words of its rows: “Impostazioni › Fallo tuo”, “Y › Modifica”.
