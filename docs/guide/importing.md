# Importing from Cocoon and ES-DE

Switching to Tandem shouldn't cost you the titles, descriptions, favorites and play time you built up somewhere else. Tandem reads the `gamelist.xml` files ES-DE writes and Cocoon exports, and merges them into its own library.

## When it happens

Importing runs on its own once, and again whenever you ask:

- **Automatically, once,** the first time Tandem scans your games.
- **Whenever you ask,** with **Settings › Tandem › Your data › Import game details**. Run it again after scraping more games in ES-DE, or after making a new Cocoon backup.

Importing never touches the files it reads, and your old frontend keeps working.

## Where Tandem looks

For each system, Tandem checks these places and uses every file it finds:

| Source | Location |
| --- | --- |
| A gamelist next to the games | `ROMs/<system folder>/gamelist.xml` |
| ES-DE | `ES-DE/gamelists/<system>/gamelist.xml` in internal storage or on an SD card |
| Cocoon | The newest `ROMs/backups/cocoon_backup_*` folder, in `categories/metadata/<system>/gamelist.xml` |

`<system>` is the system's `id` or one of its `art` names from [`platforms.json`](platforms.md), so for the 3DS both `n3ds` and `3ds` work.

> [!TIP]
> To import from Cocoon, make a backup in Cocoon first and make sure it is saved under `ROMs/backups/`.

## ES-DE's artwork stays where it is

Tandem shows the pictures, clips and manuals ES-DE scraped straight from ES-DE's own folder. Nothing is copied, and Tandem never writes, renames or deletes anything there.

- **Where:** `ES-DE/downloaded_media` at the top of internal storage or an SD card, or the folder set in ES-DE as **Game media directory**.
- **New scrapes** show after the next scan, without an import.
- **Your own come first:** art you picked in Tandem, then art in your game folders and `ROMs/downloaded_media`, then ES-DE's.

Don’t want some of it? **Settings › Library & art › ES-DE & Cocoon** has a switch for each app’s pictures, videos and details. Off is no longer read or shown; nothing is deleted, art you chose stays, and on again brings all of it back. Favorites and play time are yours and stay either way. To stop every game video, set **Settings › Screens › Art & video › Video snaps** to **Off**.

## What comes across

Each `<game>` entry is matched to a game in your library by **file name**, so the files need to be the same ones the other frontend saw. Titles, descriptions, genres, favorites, play history and artwork all come across.

<details>
<summary>Which gamelist field fills which Tandem field</summary>

| Tandem field | Read from |
| --- | --- |
| Title | Cocoon's own title, or `name` |
| Description | `desc` |
| Genres | `genre`, split on `;`, `,` and `/` |
| Developer, publisher | `developer`, `publisher` |
| Year | the first four digits of `releasedate` |
| Players, rating | `players`, `rating` |
| Favorite, hidden | `favorite`, `hidden` |
| Play count, last played | `playcount`, `lastplayed` |
| Play time | Cocoon's play time |
| Cover | Cocoon's local box art, or `image`, or `thumbnail` |
| Hero | Cocoon's local hero, or `fanart` |
| Logo | Cocoon's local logo, or `marquee` |
| Screenshot | Cocoon's gameplay or title screenshot, or `screenshot` |

Artwork paths can be relative to the gamelist (`./media/…`), start with `~/`, be absolute, or be content links into internal storage. Tandem only keeps a path if the file is actually there.

</details>

## What wins when both have a value

Tandem never overwrites what it already has:

- **Text and artwork** (titles, descriptions, genres and so on): Tandem's value stays if it has one; the import only fills gaps.
- **Favorite and hidden**: a game is a favorite if either side says so on the first import; later imports leave favorites as you set them in Tandem. Hidden works the same way on every import: a gamelist can hide a game, but never unhides one.
- **Play count, play time and last played**: the larger value wins, so history from both places isn't double counted, and isn't lost.

## Themes from Cocoon

Your Cocoon look can come along too.

Theme packs you downloaded in Cocoon (in `ROMs/themes`) show up in **Settings › Make it yours › Discover › Theme packs** by themselves, with their wallpapers, system icons, heroes and logos. You can also import a pack from a folder or a `.zip`. See [Themes](themes.md) for what Tandem reads from a pack, and the [example of the format](../example-cocoon-theme.json).

**Settings › Tandem › Your data › Import Cocoon setup** goes further: from your newest Cocoon backup it brings over the home grid arrangement, folders, the theme pack and appearance values. **Undo Cocoon import** puts everything back as it was.

## Going the other way

Leaving is just as easy. Tandem's own data is plain JSON: **Settings › Tandem › Your data › Back up** writes it to a dated folder in `ROMs/tandem/backup/`, and any tool can read it. See [Back up and restore](library.md#back-up-and-restore).
