# Themes

Tandem ships with six themes (Pastel Night, Coral, Paper, Mist, OLED Black and Hearth) and reads theme packs from your ROMs folder: its own, and packs in the Cocoon theme format. Pick one in **Settings › Make it yours**; it applies instantly with a short cross-fade. Everything a theme sets (accent, corners, highlight, surface, motion, wallpapers, icon style) can be overridden there too.

## Built-in themes

Five themes are built in. All their art is original and drawn by Tandem.

| Theme | Look | Backdrop | Icon style |
| --- | --- | --- | --- |
| Pastel Night (`pastel-night`) | The default: soft night sky, candy colors | Blobs | Glossy bubble |
| Paper (`paper`) | Light and warm: ivory paper, deep pigment colors | Blobs | Flat |
| Mist (`mist`) | Light and cool: blue-gray daylight, outline highlight | Waves | Flat |
| OLED Black (`oled`) | True black, cyan accent, outline highlight | Plain | Flat |
| Coral (`coral`) | Dark: a lake after sunset over both screens, coral accent | Its own pictures | Glossy bubble |
| Hearth (`hearth`) | Warm dark: brown-black, amber accent | Fireflies | Glossy bubble |

Tandem used to ship 21 more (Cartridge, Neon Arcade, Cozy Farm and the rest). Their backdrops are all still there as
wallpapers (`backdrop` below, and **Make it yours › Wallpaper**), and their icon styles under **Icon art**. A saved
theme or a pack's `base` that names one of them becomes the built-in theme closest to it (`BuiltInThemes.renamed`):
light ones Paper, the darkest OLED Black, the rest Pastel Night.

A chosen accent color is shifted towards the theme's text color until it stands out from the background (a contrast
of 3:1, `Themes.readableOn`), so an accent picked on a dark theme still shows on Paper, and a dark one on OLED Black.

### System icons

Without a pack, every system tile shows a little original drawing of that system's own machine (or, with **Drawings show**, what its games come on, its controller or a simple shape) with the system's short name, in the theme's icon style: glossy bubble, neon outline, pixel, flat, clear plastic, chrome, LCD, sticker or carved. **Make it yours › Layout & icons › Icon art** picks a drawn style, one pack's icons, an art set or real art, with any theme. On **Theme**, a theme pack shows its own art and a built-in theme shows Tandem's drawn icons; a pack's art (a theme pack, or a Cocoon smart-folder pack in `ROMs/assets/smart_folders`) shows with a built-in theme only when you pick it there. The art sets (Tandem's own drawn sets: Pastel Pop, Neon Arcade, Paper Cartridge, Minimal Mono; see the [guide](guide/themes.md#art-sets)) come before any pack's system art, and a system can pick its own set or keep the pack's art in its artwork studio. A shared look carries the set ids in `look.json` (`artSet`, `systemArtSets`), never pictures. Real art (`Look.systemArt`) and a system's **From the web** picks use system art fetched from the web ([guide](guide/scraping.md#system-art)); it comes before the art set for every system and never travel in a shared look.

## Theme packs

| Folder | What |
| --- | --- |
| `ROMs/tandem/themes/<pack>/` | Tandem packs, and every pack you import |
| `ROMs/themes/<pack>/theme.json` | Packs Cocoon downloaded (read in place, never changed) |
| `ROMs/assets/smart_folders/<pack>/`, `ROMs/assets/icon_overlays/<pack>/` | Cocoon's icon packs, found through the theme's `asset_refs` |
| `ROMs/assets/music/<pack>/`, `ROMs/assets/sounds/<pack>/` | Cocoon's music and UI sound packs, found the same way; every sound pack here is also offered on its own under **Custom sounds** |

**Make it yours › Theme packs › Manage packs** lists every pack with a live preview, its author and what it brings. Press A on a pack to:

- **Use this theme**: its colors, wallpapers, icons, heroes and logos.
- **Use its icons with my theme**: keep your theme, borrow the pack's art.
- Switch **Colors**, **Wallpaper**, **System icons**, **Heroes & logos**, **Cover frames**, **Music** and **Sounds** on or off independently (the last two only for a pack that has them; they are `PackParts.music` and `sounds`, also switched in **Sound & music › Theme pack**). With colors off the pack sits on top of the theme it builds on.
- **Remove pack** (only packs in `ROMs/tandem/themes`; Cocoon's own are left alone).

### Importing Cocoon packs

Android launcher icon packs (Nova, ADW and the like) are a different thing: they dress Android app icons, not systems, and are picked in **Make it yours › App icons** ([guide](guide/themes.md#app-icon-packs)).

Packs you already downloaded in Cocoon show up by themselves, with their art, music and sounds: Tandem reads the theme's `asset_refs`, finds the smart folder, icon overlay, music and sound packs in `ROMs/assets/<category>/` by the `id` in their `metadata.json` (else by `name`, else by folder name), and credits the icon packs' authors.

To keep a pack (or bring one from another device), use **Import a folder** or **Import a .zip** in Manage packs and pick the pack folder, or a zip of it. Tandem copies it into `ROMs/tandem/themes/<name>/`. A zip may hold the theme folder itself or put it one or two levels down; it can also include the asset packs (`smart_folders/...`, `icon_overlays/...`) next to `theme.json`. An icon pack on its own (a `smart_folders` pack without a theme) imports too and shows up under **Icon art**.

Tandem never downloads packs and never talks to Cocoon's catalog. Packs belong to their authors: keep their names and credits, and share them the way the author asks.

What Tandem reads from a Cocoon theme (see `docs/example-cocoon-theme.json`):

| Cocoon key | Becomes |
| --- | --- |
| `theme_mode` (`dark`, `oled`, `light`) | The base theme (Pastel Night, OLED Black or Paper) |
| `background_gradient_start` / `_end` | Background and deep background |
| `card_gradient_start` (or `tile_background`) | Card color; the raised card is a touch lighter |
| `text_primary`, `text_secondary` | Text and muted text |
| `accent_gradient_start` / `_end` | Accent (and lavender) / sky |
| `accent_glow` | Highlight glow color (made opaque) |
| `success`, `warning` | Mint, butter |
| `settings.icon_roundness` | Corner radius (a share of a 104 dp card) |
| `settings.hover_scale` | Focus zoom |
| `settings.icon_scale` | Grid size multiplier |
| `settings.hero_logo_scale` | Logo size on the bottom screen |
| `settings.hero_gradient_style` | Art fade (`NONE` turns it off) |
| `wallpaper_main` / `wallpaper_external` | Top / bottom screen wallpaper (picture or video) |
| `asset_refs` (`smart_folders`) | `by_platform/<id>/icon.png`, `hero.png`, `logo.png` per system; `favorites`, `most_played`, `newly_added`, `recent` icons |
| `asset_refs` (`icon_overlays`) | `<id>/overlay.png` frames over game covers (off until switched on) |
| `asset_refs` (`music`) | Every audio file in the pack (three folders deep, by path), played as the theme's music |
| `asset_refs` (`sounds`) | The pack's recorded UI sounds (its `sounds/` folder, or the pack folder itself) |

System folders are matched by Tandem's system id, its aliases, folder names and common other names (`3ds`, `megadrive`, `ps1`, `gamecube`, ...).

## Tandem pack format

A Tandem pack is a folder; everything but `theme.json` is optional. It is a superset of the Cocoon layout, so a Cocoon pack with its asset folders copied in is also a valid Tandem pack.

```
my-pack/
  theme.json
  preview.png              shown in the galleries (16:10 works best)
  top.mp4, bottom.jpg      wallpapers named in theme.json
  systems/<id>/icon.png    square system icon (1024 px is plenty)
  systems/<id>/hero.png    16:9 art for the bottom screen and the grid banner
  systems/<id>/logo.png    wide transparent logo drawn over the hero
  collections/<kind>/icon.png   favorites, most_played, newly_added, recent
  overlays/<id>/overlay.png     a frame drawn over that system's game covers
  music/*.mp3                   the theme's music, played in name order (bgm/ works too)
  sounds/navigate.ogg ...       recorded UI sounds, named as below
```

`smart_folders/.../by_platform/<id>/` and `icon_overlays/<id>/` (Cocoon's names) work in place of `systems/` and `overlays/`. `<id>` is Tandem's system id (`n3ds`, `gba`, `psx`... see `assets/platforms.json`) or any alias. PNG, WebP and JPG are read; audio can be MP3, OGG, Opus, FLAC, M4A, AAC or WAV.

`theme.json`: every key is optional; anything left out comes from the `base` theme.

```json
{
  "name": "Midnight Mango",
  "author": "you",
  "version": "1.0",
  "description": "Warm orange on deep blue",
  "base": "pastel-night",
  "mode": "dark",
  "colors": {
    "background": "#101426",
    "background_deep": "#080A16",
    "card": "#1B2140",
    "card_high": "#252C52",
    "text": "#F4F6FF",
    "muted": "#9AA3C7",
    "on_accent": "#101426",
    "accent": "#FFB347",
    "glow": "#FFB347",
    "mint": "#8EECC8",
    "peach": "#FFB347",
    "lavender": "#B8A8FF",
    "sky": "#8FD3FF",
    "butter": "#FFE49A"
  },
  "shape": {
    "corner": 18,
    "focus_scale": 1.1,
    "highlight": "glow",
    "highlight_thickness": 4
  },
  "material": "frosted",
  "motion": "smooth",
  "font": "racer",
  "backdrop": "starfield",
  "overlay": "none",
  "icon_style": "neon",
  "wallpaper": { "top": "top.mp4", "bottom": "bottom.jpg" }
}
```

| Key | Values |
| --- | --- |
| `base` | `pastel-night`, `coral`, `paper`, `mist`, `oled` or `hearth` (an old theme id still works, as above) |
| `mode` | `dark`, `oled` or `light` (used when there is no `base`) |
| colors | `#RRGGBB`, `#AARRGGBB` or `rgba(r,g,b,a)`. `mint`, `peach`, `lavender`, `sky` and `butter` are the five colors Tandem uses for systems and collections; `on_accent` is text drawn on top of them |
| `shape.corner` | Card corner radius in dp (0 to 60) |
| `shape.focus_scale` | How much the highlighted card grows, 1.0 to 1.3 (large items always grow less) |
| `shape.highlight` | `glow`, `outline`, `lift` or `pulse` |
| `shape.highlight_thickness` | Ring width in dp (0 to 10; Tandem always draws at least 2) |
| `material` | `solid`, `frosted` or `outlined` |
| `motion` | `bouncy`, `smooth`, `minimal` or `off` |
| `font` | `tandem`, `bubble`, `story`, `racer`, `pixel` or `easy`; or one of the device's: `clean`, `book`, `terminal`, `narrow`, `hand`. A pack can't bring a font file |
| `backdrop` | `blobs`, `starfield`, `waves`, `synthwave`, `bubbles`, `petals`, `fireflies`, `pixels`, `lcd`, `cubes`, `towers`, `marquee`, `shell`, `disc`, `visor`, `road`, `shooter`, `farm`, `meadow`, `torch`, `rainbow` or `plain` |
| `overlay` | `none`, `scanlines` or `dot_matrix` |
| `icon_style` | `bubble`, `neon`, `pixel`, `flat`, `plastic`, `chrome`, `lcd`, `sticker` or `rune` (carved) |
| `wallpaper.top` / `wallpaper.bottom` | A picture (PNG, JPG, WebP) or video (MP4, WebM, MKV) in the pack folder |
| `wallpaper.top_frame` / `wallpaper.bottom_frame` | Optional, for a picture: which part of it shows, as `{ "x": 0.5, "y": 0.4, "zoom": 1.2 }`. `x` and `y` are the point of the picture at the middle of the screen (0 to 1), `zoom` how close it is: 1 just fills the screen, less shows more of the picture, 4 is the closest. Without it the middle shows. **Adjust** in Tandem writes the same numbers when you share a look |
| `music` | Optional list of audio files in the pack, in play order. Without it, every file in `music/` plays, by name |
| `icon_scale` | Grid size multiplier, 0.6 to 1.6 (1 by default) |
| `hero_logo_scale` | Logo width over a system's hero, as a share of it (0.2 to 1) |
| `hero_gradient` | `fade`, `strong`, `vignette` or `none` |

A bright or busy wallpaper is fine: help lines, empty pages and prompts sit on a card of the pack's `card` color,
made opaque enough (whatever its alpha) that `text` reaches a contrast of 4.5:1 over any picture, and `muted` is
shifted towards `text` where it would read less than that.

To publish a pack, zip the folder. Use only art you made or may share, and put your name in `author`.

## Shared looks (`.tandem`)

**Share my look** (Settings › Make it yours › Share) writes the whole look as one `.tandem` file: a pack zip in the format above
with a `look.json` beside `theme.json`, so **Import a .zip** still installs it as a theme. **Get a look** installs it
as a pack and also applies `look.json`. The code is `data/LookFile.kt` (the format and its checks, unit tested in
`LookFileTest`) and `ui/LookShare.kt` (making one from the current look, applying one).

```
look.json                          {"format": "tandem-look", "version": 1, "name", "author", "description",
                                    "created": "YYYY-MM-DD", "app", "parts": [...], "holds": [...], "look": {...}}
theme.json                         the theme, as above (colours, shape, motion, backdrop, wallpaper names)
.tools.json                        the layouts of the tools (below), only when they are not the defaults
preview.png                        640×360, drawn from the look for galleries
wallpapers/top.webp, bottom.webp   wallpaper pictures, re-encoded (no metadata); videos are left out
systems/<id>/icon.png, hero.webp, logo.png       the art in use (Icon art), re-encoded
collections/<kind>/icon.png, hero.webp           favorites, most_played, newly_added, recent
```

`look.look` holds only the fields of `SharedLook`, an allow-list of look settings (accent, highlight, surface, icon
style, motion, wallpaper choice as `theme`/`hero`/a backdrop id, home layout and its options, the dock's look, the
other screen's art style, a built-in sound pack and soundtrack); every value is checked against Tandem's own ids and
ranges on import, and an unknown one is ignored. Nothing else from the settings ever goes in: no theme or pack ids,
no paths, no games, play data, hidden games, PIN, accounts or keys.

`.tools.json` holds the layout and the choices of each tool that has them, and nothing about what is in it: no games, no
list, no notes, no "Ideas from", no "Week starts".

```json
{
  "format": "tandem-tools",
  "version": 1,
  "playNext": { "layout": "tandem/windows", "lengths": "evening", "reasons": true },
  "journal": { "layout": "tandem/month", "dayShows": "main", "noteMarks": true }
}
```

`playNext.layout` is `tandem/windows`, `tandem/one` or `tandem/list`; `lengths` is `evening` or `short`; `reasons` is
`true` or `false`. `journal.layout` is `tandem/month`, `tandem/day` or `tandem/played`; `dayShows` is `main` or `all`;
`noteMarks` is `true` or `false`. The day weeks start on stays on the handheld. Every field is optional. A tool, layout or value this Tandem doesn't have shows as the default and is
named on the preview card; using the look asks once whether to use its tool layouts as well. The code is
`data/ToolStore.kt`. The name starts with a dot because older versions of Tandem skip such a file and refuse any other
they don't know, so they open the look without it. `tools.json` is read as well.

Limits on import: 24 MB per file, 48 MB unpacked, 1200 files, JSON under 256 KB, pictures under 8 MB and at most
4096 × 4096, real PNG, JPEG or WebP whose kind matches the extension (read from the header, then by Android's decoder);
only the paths above, nothing with `..`, `\` or a leading `/`. A `look.json` with a newer `version` is refused with
"needs a newer Tandem".

### What the bottom screen shows

**Share** in the **Y** menu of a setup, or of a look, a piece or a move of one's own (In game), writes the same kind of file, with the
bottom screen's part beside the theme. The code is `bottom/BottomShare.kt` (the format and its limits, plain Kotlin,
tested in `BottomShareTest`) and `ui/BottomSharing.kt` (the player's folders, pictures and Undo).

```
.bottom.json                       {"format": "tandem-bottom", "version": 1, "name", "pages": [...], "look": {...},
                                    "background": {...}, "motion", "pieces": {"<id>": ...}, "moves": {"<id>": ...}}
bottom/pictures/.1.webp ...        the pictures it shows, numbered; moving ones are WebP too
```

`look.json` says what is in it with `holds`: `bottom-setup`, `bottom-theme`, `bottom-piece`, `bottom-move`. The names
start with a dot because Tandem up to 0.16.0 refuses a file with a path it doesn't know but steps over dotted ones: it
opens the file as a plain theme in the look's colours. This Tandem reads the names with and without the dot.

Only what is drawn goes in. A piece's kind and dials are checked against Tandem's own lists, words lose control
characters and bidirectional marks, a button keeps its action only when it is one of Tandem's own (never an app), and
pictures are re-encoded, cut to what is seen of them (`bottom/PictureCut.kt`) and renamed to numbers. Neither the day
nor the Tandem it was made with is in `look.json`. The preview is drawn from the same data with a made-up game
(`ui/StandIn.kt`), never taken from the screen.

A `.tandem` file is one zip and nothing else (`data/ZipShape.kt`): the list at its end names every file, in order,
from the first byte on, and nothing follows it. A folder entry holds nothing. The gallery checks the same and stores the
file written again from what it checked.

Limits besides those above, each checked before anything is written: 5 pages, 30 pieces and 12 stickers a page, 40 own
pieces, 8 looks, 12 moves, 40 pictures; a moving picture 320 pixels, 8 seconds and 12 frames a second; words 3 lines of 40
letters. Over a limit the whole file is refused. A piece, value or part this Tandem doesn't know is left out and the
preview says so; the pieces beside one that is missing take its room (`BottomShare.closed`), so no hole is left.

## Wallpapers without a theme

Copy pictures, GIFs or videos (PNG, JPG, WebP, GIF, BMP, MP4, WebM, MKV, 3GP) to `ROMs/tandem/wallpapers/`, or choose **Your own picture or video…** on a screen's wallpaper row, which copies the file there. They show up in **Make it yours › Wallpaper** for either screen, next to the animated backdrops and **Game art (blurred)**.

Videos play muted, looping and hardware decoded. The player is released whenever Tandem is not on screen, so a video wallpaper never runs while you play. A GIF (or an animated WebP) is read a frame at a time and holds still whenever a video would.

## Sounds and music

Tandem's UI sounds (nine packs: Modern, Playful, Chiptune, Bubbly, Minimal, Studio, Glass, Air and Thock) and its five
built-in soundtracks, background music with no tune at all (three calm and airy: Cloud, the default of a new
setup: slow pads and no beat; Lamp: a soft electric piano; Shore: glassy notes over a far sea; and two rhythm
beds: Plaza: marimba and brushes; Terrace: fingerpicked guitar for the morning; the
chosen one plays everywhere, with a short tune, Passby, for good news that rings over it in its own key), are synthesized by Tandem as it runs, so there are no sound files. Pip's voice is synthesized too: two to four soft, hummed notes with Pip's messages. Your own
music goes in `ROMs/tandem/music/` (MP3, OGG, Opus, FLAC, M4A, WAV), picked with **Sound & music › Music** (My music).
There are no system or game jingles: a game starts with the launch sound of whatever sound pack is playing.

**A theme pack's music.** A `music/` folder in the pack (`bgm/` also works), a `music` list in `theme.json`, or, for
Cocoon packs, the music asset packs its `asset_refs` name (in `ROMs/assets/music/`). While that pack is the theme and
its **Music** part is on, its music plays in order instead of the music chosen in Sound & music, and switching to
another theme goes back. Importing a pack copies its own `music/` with everything else; linked Cocoon packs stay in
`ROMs/assets`.

**Recorded UI sounds.** A `sounds/` folder in the pack, or the Cocoon sound asset pack its `asset_refs` name (in
`ROMs/assets/sounds/`). Files are named for what they play: `navigate` (or `move`), `select`, `confirm`, `back`,
`launch`, `notification`, `folder_open` / `menu_open`, `folder_close` / `menu_close`, `grid_zoom_in`,
`grid_zoom_out`, `page`, `favorite`, `error` and `saving_end` (`ui/SoundFiles.kt`). While the pack is the theme
and its **Sounds** part is on, they play; sounds a pack doesn't have come from the chosen synthesized pack.

Any recorded pack can also be used with any theme: **Sound & music › UI sounds › Custom**, then **Custom sounds**
picks among every Cocoon sound pack in `ROMs/assets/sounds` and every theme pack with sounds of its own. The Start
panel's **Sounds & music** page lists them too.
