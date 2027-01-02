# Themes

How to change Tandem's look: themes, home layouts, the icon grid, theme packs, sharing looks, wallpapers, and sounds and music. You'll find it all in the **Themes** app on the home grid and in **Settings › Make it yours** and **Settings › Sound & music**. Every change shows at once, with a short cross-fade; changes in Make it yours stay once you [save them](controls.md#make-it-yours).

## Built-in themes

Tandem comes with six themes of its own; everything else comes from [theme packs](#theme-packs).

- **Pastel Night**, the default
- **Coral**, a lake after sunset that runs over both screens
- **Paper**, a warm light theme
- **Mist**, a cool light theme
- **OLED Black**
- **Hearth**, a warm dark theme

![The icon grid home wearing Coral: a mountain lake after sunset behind the Last played card and the system tiles.](../../site/assets/screenshots/guide/coral.webp "Coral, on the icon grid")
![The bottom screen with Coral: the clock, the date and the last played game on a card over the same lake.](../../site/assets/screenshots/guide/coral-bottom.webp "The lake on the bottom screen")

Any theme can wear Tandem's extras: its animated backdrops (pixels, an LCD, cubes, a marquee, a road into the sun, a farm, torchlight and more) are all there as wallpapers, and its drawn system icon styles (pixel, neon, LCD, chrome, plastic, sticker, rune…) are under **Icon art**. With a built-in theme, system tiles show Tandem's own drawn icons, unless **Settings › Make it yours › Layout & icons › Icon art** picks something else: real art, an [art set](#art-sets), a pack's art or a drawn style.

**Adjusting a theme.** Anything a theme sets can be changed on top of it in **Settings › Make it yours**:

- the **accent color**, which the highlight glows in too
- the **highlight style**: glow, outline, lift or pulse
- the **surface**: solid, frosted or outlined
- the **wallpaper** for each screen
- the **icon art** of your systems and the **animation style**

**Reduce motion** calms everything down, and **Reset look** goes back to the theme as it came, keeping your buttons, screens, sounds and music.

<details>
<summary>Why a pale accent still shows on Paper</summary>

When the accent you pick would be hard to see on the theme, Tandem nudges it towards the theme's text color, so a pale accent still shows on a light theme like Paper.

</details>

## Art sets

No pack needed for good-looking systems: Tandem draws a matching **icon**, **hero** (the big picture on the other screen) and **logo** (the title over the hero) for every system it knows, in one of four styles. Pick one in **Settings › Make it yours › Layout & icons › Icon art**; the picker shows each set on your own systems, hero and logo above, icons below.

![Icon art picked up in Make it yours: its choices in a row, each shown as a picture.](../../site/assets/screenshots/guide/art-sets-picker.webp "Icon art")
![The bottom screen with a system highlighted, in the Neon Arcade set: a glowing scene and the system's name in neon.](../../site/assets/screenshots/guide/art-sets-bottom.webp "Neon Arcade")

| Set | Looks like |
| --- | --- |
| **Pastel Pop** | A soft color block with confetti and the machine as a sticker; the name as a fat outlined sticker. Softer on a light theme, deeper on a dark one |
| **Neon Arcade** | An arcade night: scanlines, stars, the machine and its place in light tubes, the name in neon |
| **Paper Cartridge** | A cartridge with a paper label in the system's colors; the hero is a print in a few inks with halftone and a border, the name on a paper plate |
| **Minimal Mono** | A thin outline of the machine in your accent color on the theme's own background, the name spaced out in capitals. It follows the theme and the accent |

Every picture is Tandem's own drawing: each system's own machine, simplified, in the colors of the hardware, with its plain name; behind it on the hero, a place from its time (a wood-paneled den, an arcade, a train window, a desk with tapes) and what its games came on. No logos, box art or console photos are copied, so the sets are safe in screenshots you share.

- **One system, another set.** <kbd>Y</kbd> on a system › **Edit** › **Look** › **Artwork**: the studio lists **Tandem sets** for that system on its Icon, Hero and Title pages. A system's own set wins over the one for every system, and **Pack art** keeps the pack's art (or Tandem's drawn icon) for just that system. **Theme** follows the set for every system again.
- **Console, games or controller.** **Drawings show**, under **Icon art**, picks what the drawings are of, for every system; **Tandem's drawings** on a system's Icon page picks it for that one. A system without a famous controller shows its machine. A pack's own art stays as it is.
- **Your own pictures come first.** A picture you upload as a system's icon, hero or logo shows instead of any set, for that part only.
- **Everywhere.** The grid, Spotlight, the bottom screen, the Systems page, search and the other menus all show the set.
- **Or real art.** For real console photos, logos and backdrops instead of drawings, choose **Console photos**, **Logos** or **Fanart backdrops** in **Icon art** (or one picture per system under **From the web** in its studio). Real art comes before the set for every system where a system has a fitting picture; a system's own set still wins. It stays on the handheld and never goes in a shared look. See [System art](scraping.md#system-art).

<details>
<summary>Where it is kept, and what travels</summary>

- The set for every system is a look setting, so it is in **Backup › Look** and in a shared look. Each system's own choice and your uploads are kept with the icon grid (**Backup › Layout & folders**); the uploaded pictures themselves live in `ROMs/tandem/art/folders/`.
- A shared look carries only the set names, for every system and for systems with their own. Your uploaded pictures never leave the handheld.
- The pictures are drawn on the handheld the first time they are needed (a moment per system) and kept in Tandem's cache, redrawn after a theme change from light to dark (and for Minimal Mono, after an accent change). Clearing the cache only means they are drawn again. Rescans don't touch any of it.

</details>

## Home layouts

**Settings › Make it yours › Layout & icons › Home layout** picks how your home screen looks. Try them all: switching back is one press. Quicker still, <kbd>Start</kbd> › **Layout** tries each one live over your home, with its size beside it, and <kbd>B</kbd> puts back the one you had (see [Switching layouts](controls.md#switching-layouts)).

| Layout | What it is |
| --- | --- |
| **Shelves** | Continue playing, your systems and collections on shelves, cases at their real shapes; <kbd>L1</kbd> / <kbd>R1</kbd> a shelf |
| **Library** | Every game in one fast list, with filters, orders and Find, the details beside it ([more](#library)) |
| **Carousel** | The cinema: one game at a time, its art across the screen and its box turning round to its back ([more](#carousel)) |
| **Console** | A dashboard: tabs for Continue, Systems and Collections, the highlighted game big over its art, one row per tab ([more](#console)) |
| **Icon grid** | Systems, folders, Android apps and Tandem's own apps as big tiles, with a dock along the bottom ([more](#the-icon-grid)) |
| **Orbit** | Tandem's own home: a ring of round icons with a fan of games above ([more](#orbit)) |
| **Spotlight** | One game's art across the whole screen, with a rail of covers ([more](#spotlight)) |
| **Stage** | A page for each group, a row of covers on each, the highlighted game's art behind; <kbd>L1</kbd> / <kbd>R1</kbd> slide the pages ([more](#stage)) |
| **Prism** | Move across categories and down through their items. Open a system to browse games beneath its icon ([more](#prism)) |

**Inside a system or collection**, games show as a grid, a list, a carousel, spines on a bookshelf (**Shelf**) or cartridges in a case (**Case**). Each home layout opens them its own way (Shelves on a shelf, Carousel in a carousel, Library in a list, Console as the system's [world](#console), the others as a grid) and remembers what you pick for it with **Games view**, or step through them with the view chip in the top bar (**▦ Grid**; beside **Sort** in the header when folders open as popups). You also choose the grid size, the card shape (rounded, square, circle, tall box art or wide) and whether titles show.

### Prism

Move left or right to **Systems**, then up or down to a console. Press <kbd>A</kbd> to see its games. Move up or down to highlight a game and press <kbd>A</kbd> to play it. Move left or right to switch systems without leaving the list. Prism remembers your place in each system.

Highlight a game to see its artwork and logo when available. Press <kbd>B</kbd> to return to the systems and your theme's wallpaper. For the regular folder view, choose **Browse library** at the end of the game list.

### The icon grid

The icon grid is the home most like a console menu: big tiles you arrange yourself.

![The icon grid in the default Pastel Night theme: rounded system icons in three rows and a dock of Tandem's apps.](../../site/assets/screenshots/home-top.webp "The icon grid in Pastel Night, the default theme")

- **Size:** **Icon size** (5 to 9 across). <kbd>L1</kbd> / <kbd>R1</kbd> change it on the grid itself, and <kbd>L1</kbd> past the biggest fixes the rows, 1 to 5 (1 to 3 on the bottom screen).
- **Scrolling** sideways, by pages, or up and down; plus icon roundness (from Sharp to Circle, shown live; one tile can keep its own, see [Corners](controls.md#corners)), the space between icons, and names under icons.
- **Folders** of your own: <kbd>Y</kbd> on a tile › **Edit** › **Organize** › **Move to folder…**. Folders open as a popup or a full page, and you can [design each one](#folder-design). <kbd>Y</kbd> lifts a tile where it sits with **Open** and **Edit** beside it; holding <kbd>Y</kbd> picks it up to move it (see [the lift](controls.md#y-on-the-icon-grid-the-lift)).
- **Empty spots** sit after the last icon and wherever one was taken away. <kbd>A</kbd> or <kbd>Y</kbd> on one opens a small card with Pip (New ›, Sort ›, Search, Edit grid ›, Settings) to make a folder or add something right there, and moved icons can be dropped into them. <kbd>Start</kbd> › **Sort** › **Home: close the gaps** (or <kbd>Y</kbd> on an empty spot › **Sort ›** › **Tidy up**) closes them. See [Controls](controls.md#empty-spots).
- **The other screen** shows a spotlight of the highlighted tile, or the classic details. A highlighted game gets a title card, like the 3DS menu's banners.
- **One big picture above:** **Settings › Make it yours › Wallpaper & screens › Other screen** › **Picture**. The art of the game you are on fills that screen, with its logo and one short line. Press <kbd>X</kbd> if you want your games below and the picture above.
- **The bar in the edge:** **Bar style** (in **Top bar**) and **Dock style** (in **Dock**) have **Screen edge**. The bar and the dock are then part of the screen’s edge instead of floating over the wallpaper. Icons can have [a frame, or no tile at all](controls.md#frames-and-pictures-without-a-tile).
- <kbd>X</kbd> **swaps the screens** here and on Orbit (Spotlight, Carousel, Stage and Library use it for their own thing, below; the other homes search). To make <kbd>X</kbd> always search, or always swap, use **Settings › Controls**.

![Comet Courier’s art fills the top screen, with its logo and one short line at the foot.](../../site/assets/screenshots/guide/big-picture.webp "One big picture above")
![The icon grid on the bottom screen: games in thick frames of their own colors, Comet Courier highlighted, and a kite without a tile.](../../site/assets/screenshots/guide/big-picture-bottom.webp "The games below")

![The icon grid on one screen: the top bar and the dock are part of the screen’s edge, and the icons have thick frames in their own colors.](../../site/assets/screenshots/guide/screen-edge.webp "The bar in the screen’s edge")

<details>
<summary>What's on a game's title card</summary>

The game's art covers the whole screen: key art if it has some, else a title screen or gameplay shot, else the box, cropped on the busy part of the picture. Its logo pops in and sways with a shine now and then, and one quiet line of facts (system, year, genre, rating) and a few lines from its description introduce it in the lower left. Only its play status keeps a pill.

</details>

### Orbit

Orbit is Tandem's own home: your systems, then your collections, then Tandem's apps ride a ring of round icons in the lower part of the top screen, like planets seen from a little above.

- **The orbit.** The orbs ride a softly glowing ring seen in perspective. The highlighted orb sits at the front, lowest and biggest, with its name and a line about it underneath ("132 games · 3 playing"); the others get smaller and darker as they go round towards the back, and the ring takes the highlighted orb's color. Holding <kbd>◀</kbd> or <kbd>▶</kbd> spins it in one smooth glide.
- **The covers.** Inside the ring, the highlighted system's or collection's games stand as a row of covers on a lit floor: the one you played last in the middle and biggest, then the most recently and most played, smaller and turned slightly away. The name under the orbit follows the highlight, so on a cover it names that game. The **All apps** orb shows your dock apps, and Tandem's own apps (Gallery, Journal…) show what they are.
- **The Continue card**, apart to the left of the covers, holds the game running right now, labeled **Resume** (it changes as soon as a game starts or closes), or else the last game you played anywhere.
- **The dock**, a quiet row of round app icons under the orbit, lights up when you go down to it; the highlighted icon shows its name.

| Press | On the orbit | On the covers, the Continue card or the dock |
| --- | --- | --- |
| <kbd>◀</kbd> / <kbd>▶</kbd> (or the left stick) | Spin the orbit; hold to skim through it | Move along (<kbd>◀</kbd> from the leftmost cover reaches the Continue card) |
| <kbd>▲</kbd> / <kbd>▼</kbd> | <kbd>▲</kbd> to the covers (or the Continue card), <kbd>▼</kbd> to the dock | Back to the orbit |
| <kbd>A</kbd> | Open the system, collection or app | Play the game (a running one comes back where it is), open the app |
| <kbd>B</kbd> | Back round to the first orb | Back to the orbit |
| <kbd>Y</kbd> | The system's or collection's view menu | The game menu, or the app's options. On a game still running, press it twice to close the game (a long press on the Continue card opens the game menu) |
| <kbd>L1</kbd> / <kbd>R1</kbd> | Turn the ring one orb | The same, and back to the orbit |
| <kbd>L2</kbd> / <kbd>R2</kbd> | Jump to the first system, collection or app before or after | <kbd>L2</kbd> a page up, <kbd>R2</kbd> the side panel |
| <kbd>X</kbd> | Swap the two screens (as on the icon grid; **Settings › Controls › X button** changes it) | |

<kbd>Start</kbd>, the quick panel (hold <kbd>Start</kbd>) and the side panel (<kbd>R2</kbd> off the ring) work as on every home. The other screen shows the highlighted system, collection or game as usual (**Settings › Two screens › Other screen**).

**Settings for Orbit.** Two rows in **Settings › Make it yours** shape it while Orbit is in use: **Orbit holds** (systems, collections and apps; systems and collections; or systems only) and **Continue card**.

<details>
<summary>Touch, hidden games and Reduce motion</summary>

- **By touch:** drag the orbit to spin it (a quick flick carries it further), tap an orb to bring it to the front, and tap the front orb to open it. A long press does what <kbd>Y</kbd> does.
- **Hidden games and systems** stay out of the orbit and the fan unless hidden games are showing.
- **With Reduce motion** the orbit moves straight to each orb without spinning.

</details>

### Spotlight

Spotlight is the quiet, game-first home: the highlighted game's art fills the screen, and a rail of covers lets you pick the next one.

- **The art** is the game's key art, else a screenshot, else its cover blurred. It shows whole above the words and fades softly into the theme's background under the rail.
- **The rail** of covers runs down one side, with the highlighted game a little above the middle, half as big again as the rest and ringed, its whole name under it (on two lines when it is long), the next ones under it, and the name of its group over it (a system, a collection, or Apps). Every cover in a group has the same shape, so the rail is one even column.
- **The game's side** fills the rest of the screen. Its logo (or name) stands on the art with up to three of its screenshots beside it. Under them the words sit right on the art, which darkens and falls softly into the theme's background from a little above where they begin (on a light theme it pales), so they stay easy to read over any picture: one quiet line of facts (system, year, rating), its story with its **details** beside it (its genres, developer, publisher, players, each in full), and what you've played of it: time, last played, sessions, status and achievements, whichever there are. The buttons and the play time always fit; a long story gives up lines to them. A game with no story says how to get one.
- **The bottom screen** belongs to the game too: its art fills the screen, with its logo, a line of facts, play time and description.

![Spotlight on Meadow Makers: covers in a rail on the left, the highlighted one big and named, its art behind, and on the art its logo, story, details and play time.](../../site/assets/screenshots/guide/spotlight-layout.webp "Spotlight")

<kbd>L1</kbd> / <kbd>R1</kbd> go through the groups: each system with games, then the collections (Recently played, with the last game you played at the top, Favorites, Most played and your own), then Apps, Tandem's and your dock's. A game that is still open has a mint dot on its cover and says Resume.

| Press | Does |
| --- | --- |
| <kbd>▲</kbd> / <kbd>▼</kbd> | Move along the rail; hold to skim (it speeds up the longer you hold). With the story open, scroll it |
| <kbd>A</kbd> | Play the game (or Resume it), open the app |
| <kbd>Y</kbd> | The game menu, or the app's options |
| <kbd>X</kbd> | The whole story, scrolling; <kbd>X</kbd> again (or <kbd>B</kbd>) closes it |
| <kbd>R3</kbd> | The whole story in a reader of its own (see [Long stories](controls.md#long-stories)) |
| <kbd>▶</kbd> (<kbd>◀</kbd> with the rail on the right) | Only the art: the rail and the panel fade away; any button brings them back |
| <kbd>L1</kbd> / <kbd>R1</kbd> | The group before or after, from its top |
| <kbd>B</kbd> | Back to the top of the rail; from the top, back to Recently played |

**Settings for Spotlight.** Three rows in **Settings › Make it yours** shape it while Spotlight is in use:

- **Spotlight rail:** left or right; the whole layout mirrors.
- **Spotlight backdrop:** the art, the cover blurred, or just the theme's color.
- **Spotlight motion:** the art drifts and zooms in very slowly (never with **Reduce motion**).

<details>
<summary>The scrolling story, touch, and the X button</summary>

- **A long story scrolls by itself:** rest on the game a couple of seconds and it slides slowly to its end, waits, and comes back to the top. Any button stops it; with **Reduce motion** it stays put (<kbd>X</kbd> still opens it all).
- **By touch:** tap a cover to highlight it and tap it again to play; drag the rail to scroll it (a flick carries it further); a long press does what <kbd>Y</kbd> does. Tap the game's name or story to open or close the story, and tap the art to see only the art.
- **The X button setting:** if you set **Settings › Controls › X button** to swap everywhere or to search, <kbd>X</kbd> does that here too, and the story opens by touch.

</details>

### Stage

Stage is horizontal both ways: each group is a page of its own, and each page is a row of covers.

- **The pages:** Continue (the game running now and the last ones you played) first, then each system with games, each collection, and the apps. <kbd>L1</kbd> / <kbd>R1</kbd> slide the whole page out the way you pressed and the next one in, landing on the game you last had there (else the one you played last, else the first).
- **The row** of covers runs along the bottom: the highlighted one is bigger and ringed in the highlight's color, a running game carries a mint dot, and once you're a third of the way along the row scrolls so the highlight stays put. A system's or collection's row ends with **See all**, which opens it.
- **The game** takes over the backdrop (its key art, slowly moving if **Moving art** is on, reaching up under the top bar), with its logo, a line of facts, its story and its play time above the row. When the room is short (large covers) the story gives way first, then the logo shrinks; the play time always shows. A story longer than its lines scrolls by itself once you rest on the game, and <kbd>R3</kbd> or a tap on it reads it all (see [Long stories](controls.md#long-stories)).
- **The strip** of short names along the top shows where you are among the pages; the group's name and size sit bottom left, what <kbd>A</kbd> and <kbd>Y</kbd> do bottom right.
- **The bottom screen** shows the game as on every layout; on a page turn it shows the group's own card for a moment first.

![Stage on Continue: the strip of groups along the top, Meadow Makers' logo and facts over its art, a row of covers, and the dock.](../../site/assets/screenshots/guide/stage.webp "Stage")

![Find on Stage's Super Nintendo page: "la" typed on the keyboard, and only that system's games beside it.](../../site/assets/screenshots/guide/stage-find.webp "X on Stage: Find in Super Nintendo")

| Press | Does |
| --- | --- |
| <kbd>◀</kbd> / <kbd>▶</kbd> | Move along the row; hold to skim (faster the longer you hold). It stops at the ends |
| <kbd>L1</kbd> / <kbd>R1</kbd> | The page before or after, wrapping round, from anywhere on the home |
| <kbd>L2</kbd> / <kbd>R2</kbd> | The letter before or after in the row (in a short row, its first or last cover) |
| <kbd>▲</kbd> | Onto the strip: <kbd>◀</kbd> / <kbd>▶</kbd> flip pages there, <kbd>A</kbd> or <kbd>▼</kbd> comes back down; <kbd>▲</kbd> again reaches the top bar |
| <kbd>▼</kbd> | The dock |
| <kbd>A</kbd> | Play (or Resume), open **See all** or the app |
| <kbd>Y</kbd> | The game menu; on a running game, press it twice to close it |
| <kbd>B</kbd> | Back to the first cover; from there, to Continue |
| <kbd>Select</kbd> | Play next: a game for the time you have |
| <kbd>X</kbd> | **Find** on this page: the search keyboard and filters over this page's games only; <kbd>A</kbd> on a result lands on it here instead of starting it (with **Settings › Controls › X button** on **Swap everywhere**, it swaps the screens) |

**Settings for Stage.** Three rows in **Settings › Make it yours** shape it while Stage is in use: **Stage holds** (systems, collections and apps; systems and collections; or systems only), **Cover size** (small, medium, large; <kbd>L2</kbd> / <kbd>R2</kbd> while trying layouts from <kbd>Start</kbd>) and **Stage backdrop** (the art, the cover blurred, or the theme's color). By touch, drag sideways to turn the page, tap a cover to highlight it and again to play, tap a name on the strip to go there. With **Reduce motion** pages cross-fade instead of sliding.

### Carousel

Carousel is the cinema: one game at a time. Its key art fills the screen, its box stands in the middle of a turning reel of boxes, and its logo and facts sit under it.

- **Reels, not folders.** The reel is always games. <kbd>L1</kbd> / <kbd>R1</kbd> spin it to the next reel, named on the strip above: **Recent** (the games you played last), **All games**, each system, then each collection. A new reel starts on its first game. Tap a name on the strip to go there.
- **The back of the box.** <kbd>X</kbd> turns the box round: its story, year, maker, genres and players, two screenshots and what you've played of it. <kbd>X</kbd> or <kbd>B</kbd> turns it back; moving to another game does too. A long story scrolls by itself on the back, and <kbd>R3</kbd> or a tap on it reads it all.
- <kbd>A</kbd> plays, <kbd>Y</kbd> opens the game's options, <kbd>▼</kbd> reaches the dock.

![Carousel on the Recent reel: Lantern Bay's box in the middle, the boxes either side turning away, its art behind, the reels Recent, All games and the systems above, its logo and facts below.](../../site/assets/screenshots/guide/carousel.webp "Carousel")

![Carousel with Comet Courier's box turned round: its name, facts, story and play time on the back.](../../site/assets/screenshots/guide/carousel-back.webp "The back of the box")

### Library

Library is the power view, for big collections: every game in one list, cut down and ordered your way. (This home layout used to be called List; **List** is still one of the views inside a system or collection.)

- **Filters** along the top: system, genre, decade, rating, status, played and favorites. <kbd>▲</kbd> from the first game reaches them; <kbd>A</kbd> on one lists its values. They are search's own filters, so what you set here is set there too.
- **Orders**: <kbd>L1</kbd> / <kbd>R1</kbd> go through name, recently played, most played, year, rating, recently added and system. The value at the end of each row follows the order: play time, when you last played, the year or the rating.
- <kbd>L2</kbd> / <kbd>R2</kbd> jump to the letter before or after (by name; by ten games in the other orders). <kbd>X</kbd> types to find a game among those shown, and <kbd>A</kbd> on a result lands on it in the list.
- **The pane** beside the list shows the highlighted game: its art and logo, its system, year, maker, genres and players, its story (scrolling by itself when it is long; <kbd>R3</kbd> or a tap reads it all) and what you've played of it.

![Library: the filters along the top, a list of games with their play time, and Drift Island's art, facts and story beside it.](../../site/assets/screenshots/guide/library.webp "Library")

### Console

Console is a dashboard. Tabs along the top name the home's sections: **Continue**, **Systems** and **Collections**. The highlighted game or system speaks for itself: its key art fills the screen behind, a game's system sits beside the tabs with a dot in its color (Super Nintendo), and its logo or name stands large over one line of facts. No story: <kbd>R3</kbd> reads it, and on two screens the details on the other screen tell it.

- **One row per tab** runs along the bottom. On Continue the last games you played, newest first, every cover the same size (only the highlighted one grows); on Systems and Collections each one is a tile in its color with a fan of its covers.
- <kbd>L1</kbd> / <kbd>R1</kbd> go to the tab before or after, from anywhere on the home. <kbd>◀</kbd> / <kbd>▶</kbd> move along the row and carry on into the next tab past its end, so the D-pad alone reaches everything.
- Tap a tab to go there; a game that is still open has a mint dot.

**A game still running** greets you. Coming back to Tandem lands on its card, the first on Continue (or the first on Recent in its system's world, when that world is open), and it shows it is live: a pulsing mint dot on the card and beside the Continue tab, and in place of the facts, **Playing now** with the time it has been open, counting, and the emulator it runs in. Under that sit its two buttons: <kbd>A</kbd> **Resume** brings it straight back, <kbd>Y</kbd> **Close game** closes it. Closing asks once, in the button itself: the first <kbd>Y</kbd> turns it into **Again to close** with a line that runs out in four seconds, and the card says **Close it?**; a second <kbd>Y</kbd> in that time closes the game, anything else leaves it be. Both buttons can be tapped. A long press on the card opens the game's options (with **Close game** under Resume), never Close. The bottom screen shows the same: the game's picture with **Playing** and the time, and <kbd>Y</kbd> Close that asks the same way.

**System worlds.** <kbd>A</kbd> on a system turns the whole Console into that system's world: the ground takes the system's color, its art fills the back, its logo (or name) heads the screen, and the tabs become its own: **Recent**, **Most played**, **All games** and **More** (its folders, **System options** with the emulator, and **Every game, as a page**). <kbd>L1</kbd> / <kbd>R1</kbd> step through them, <kbd>B</kbd> goes back to Systems on the same system. A world opens on **Recent** once you've played something there; **Settings › Make it yours › Games › Systems open on** makes it **All games**, or **Where I left off** (the tab you were on last time). Continue stays on the Console itself, across every system. To open systems as a page instead, set **Games view** to another view while Console is your layout.

![The Super Nintendo's world on the Console: its name on top, its tabs Recent, Most played, All games and More, Comet Courier's logo and facts over its art, and a row of its games.](../../site/assets/screenshots/guide/console-world.webp "A system's world")

![Console on Continue: the tabs along the top, Thunder Pass's logo and facts over its art, a row of recent games, every cover the same size, and the dock.](../../site/assets/screenshots/guide/console.webp "Console")

### Folder design

Give any folder, system, collection or genre on the icon grid a look of its own: <kbd>Y</kbd> on it › **Edit** › **Look**, then **Artwork**, **Color**, **Hero** or **Logo**. Each opens the artwork studio straight on that page; **Name card**, **Shape**, **Corners** and **Cover frame** change right there on the edit screen (see [Controls](controls.md#the-edit-screen)).

1. The studio's pages (**Icon**, **Color**, **Hero**, **Title**) sit as tabs at the top; <kbd>L1</kbd> / <kbd>R1</kbd> slide from one to the next.
2. **Upload your own** comes first, a card across the page with every kind of picture it takes and how big; then the choices in groups: what's made from the folder's own contents, covers and icons (or game art), Tandem's glyphs, emoji and your pictures.
3. Highlight a choice to preview it beside the grid and on the other screen; <kbd>A</kbd> keeps it and takes you back to the edit screen, <kbd>B</kbd> goes back without changing anything. Each choice is saved as you make it.

| Part | Choices |
| --- | --- |
| Icon | **Theme** (the pack's art, else Tandem's drawn art), for a system one of the [Tandem sets](#art-sets), a picture fetched **From the web** ([System art](scraping.md#system-art)), a game's cover or an app's icon from inside, a cover **Mosaic** of four, a **Fan** of three, a **Genre** look (its glyph on a badge over a fan of covers), one of Tandem's glyphs or an emoji on the folder color, or a picture |
| Color | **Theme**, **From the art** (the main color of the icon's picture), or a swatch. It colors the tile, its highlight ring and the sweep on the other screen |
| Hero | **Theme** (the pack's hero; a folder of games uses the hero of its favorite or most played game), for a system a Tandem set's hero or a fetched backdrop or photo, a game's hero, a picture, a **Color sweep**, or a **Cover wall** (rows of the covers inside drifting past) |
| Title | **Theme** (the pack's logo, else the icon), for a system a Tandem set's logo or a fetched logo, the name as text in three weights and three sizes, a game's logo, or a picture |
| Shape | The grid's, a rounded square or a circle |
| Corners | **Grid** (Icon roundness), or this tile's own, from square to round. See [Corners](controls.md#corners) |
| Cover frame | Whether a game cover used as the icon wears the theme's cover frame (when the theme has frames) |

**Reset look** puts everything back, and Undo in the message takes that back. Apps, games and Tandem's own apps get **Shape** and **Corners** too.

**Your own pictures** come from `ROMs/tandem/art/` (and one folder below it), or **Upload your own** opens the system picker and copies the picture into `ROMs/tandem/art/folders/`:

- PNG, JPEG, WebP and HEIC up to 24 MB. They are scaled down as they come in (768 pixels on the longest side for an icon or a logo, 1920 for a hero) and saved as PNG (icons, logos) or JPEG (heroes).
- **GIF and animated WebP move.** Up to 8 MB and 1024 pixels on the longest side, kept as they are. They play on the tile only while it is on screen and Tandem is in front, never while a game runs, never with Reduce motion, and hold their frame once nobody has touched Tandem for half a minute. **Settings › Make it yours › Layout & icons › GIF icons**: **Always**, **While highlighted** (only the tile the highlight is on) or **Off**. A moving picture as a hero or logo shows its first frame.

Covers, mosaics and pictures always show whole inside the tile, on the folder color, and a circle leaves room so nothing is cut off.

<details>
<summary>Where a design is kept, and folders without one</summary>

- The look is kept with the folder in Tandem's icon grid settings, so it stays when you rename the folder; deleting a folder deletes its look.
- A new folder made from a game starts with that game's cover (a favorite or the most played, if you made it from a system) and the cover's color.
- Without a design, folders follow the theme. When the theme pack has no art for the built-in folders (**Apps**, **Android Games**, **Emulators**, or any folder that holds only apps), Tandem draws them itself in the theme's colors: a glyph on a two-tone tile, and on the other screen a color sweep with the glyph and the name card. A pack's own art for them always comes first, and switching themes repaints them at once.

</details>

## Theme packs

A theme pack is a folder with a `theme.json` and, if it likes, wallpapers and art for each system (icon, hero image and logo). Tandem reads packs from `ROMs/tandem/themes/`, and also understands the packs made for some other Android launchers, reading them in place without changing them.

**Adding packs.** **Manage packs** in the Themes app shows every pack as a card with a live preview and its author, two to a line. Three buttons above them add packs:

- **Import a folder** or **Import a .zip**: the pack is copied into `ROMs/tandem/themes/<name>/`.
- **Look again**: read the themes folder again.

**Using a pack.** <kbd>A</kbd> on a pack offers:

- **Use this theme:** its colors, wallpapers, icons, heroes and logos, and its music and sounds if it has any.
- **Use its icons with my theme:** keep your theme and borrow the pack's art.
- **What it brings:** a chip for each part (its **colors**, **wallpaper**, **system icons**, **heroes and logos**, **cover frames**, **music** and **sounds**), ticked while it is on; <kbd>A</kbd> switches one.

A Cocoon theme brings the music and sound packs it links to in `ROMs/assets/music` and `ROMs/assets/sounds` (its `asset_refs`), so those play with it too.

> [!NOTE]
> Tandem downloads nothing for Manage packs; only [Get a look](#sharing-looks) reads the community gallery. Packs belong to their authors: keep their names and credits, and share them the way the author asks.

Making your own pack? [The theme format](../THEMES.md) documents every key in `theme.json` and the folder layout.

## App icon packs

Tandem wears Android icon packs too: the free and paid packs made for Nova, Lawnchair and other launchers, from the Play Store, F-Droid or GitHub. Install one, then pick it in **Settings › Make it yours › Layout & icons › Icon pack**. Every Android app icon changes: the dock, All apps, the icon grid, Android Games and the companion.

- **Apps the pack doesn't cover** keep their own icon. Turn on **Fit other apps** and they get the pack's backdrop, mask and frame instead, when the pack has them.
- **Your own picture wins.** An icon you chose for an app (**Choose icon** in its menu) shows instead of the pack's.
- **System icons are separate.** Theme packs and **Icon art** dress your systems; an icon pack dresses Android apps only.
- **Android's own** puts every app's own icon back. A new app, or an update to the pack, shows up by itself.
- The pack is a setting of this handheld: it never goes in a shared look.

## Setups

A setup is your whole home saved under a name, to come back to with one press. The **Setups** tab of
**Settings › Make it yours** has three kinds of card, each a live miniature of the home it brings
in its own theme:

- **Save this setup** keeps the home as it is now: the layout, the theme and every look setting, the wallpapers, the
  icons (system art and the app icon pack), the other screen's style, the dock (its apps, and whether it shows) and
  the widgets. Give it a name, or keep the one offered.
- **Your setups.** <kbd>A</kbd> asks, then puts one on; <kbd>X</kbd> saves, <kbd>Y</kbd> undoes. **Manage** in that
  question saves the home as it is now over it, or removes it. A dot marks the one in use.
- **Starting points**: the homes from the first setup (Cozy shelves, Icon grid look, Orbit, Minimal) and **Pocket**, here any time.
  <kbd>A</kbd> puts one on, <kbd>Y</kbd> undoes it.
- **Pocket** is the icon grid with thick frames and one bar in the screen's upper edge. Your games come first, the one you played last twice as wide.
  With two screens the icons are below and one big picture above. Each part is a setting you can change afterwards. Save it, and the home you had stays among your setups as **Before Pocket**.

![Pocket on the lower screen: one bar in the upper edge, the last played game as a wide tile, a folder, a tall tile and a cut-out kite among framed games.](../../site/assets/screenshots/guide/pocket.webp "Pocket")

Putting a setup on never touches your games, buttons, the screens' roles, sounds or music. Tandem makes an automatic
backup first. Setups are kept on the handheld (`setups.json`) and in [Tandem's backups](library.md#back-up-and-restore), under Look; they
are not in a shared look. Restoring a backup adds its setups to yours and replaces none. Search finds them by name.

## In game

What the bottom screen shows while you play is yours to build. **Settings › Two screens › Companion & captures › In game** opens it, and
<kbd>L1</kbd> / <kbd>R1</kbd> turn its five tabs:

![In game on the top screen: five tabs, Setups, Pieces, Looks, Motion and My things; the setup Race night drawn large with a picture, the play time, a clock and the game; and other setups beside it.](../../site/assets/screenshots/guide/ingame-setups.webp "In game: your setups")

- **Setups**: whole bottom screens, ready to use. <kbd>A</kbd> puts one on.
- **Pieces**: move, resize and add what is on the page: a clock, your notes, achievements, the frame rate, or a piece you
  make yourself.
- **Looks**: colors, edges, letters and the background.
- **Motion**: how pages come and go, with moves you can make yourself.
- **My things**: what you made or got from others.
- **The Game page** and **the Monitor** are made of pieces too: put **Game page and Monitor** on in Setups, then change what you like.
- **Back to the original**, in <kbd>Y</kbd> on a page or a piece you changed, brings back how it came.

You see every change at once. It stays when you press <kbd>X</kbd>, **Save**.

### Sharing from In game

**Give.** Press <kbd>Y</kbd> on a setup, or on a look, a piece or a move of your own, and choose **Share**. It becomes one
`.tandem` file, sent the same ways as [a look](#sharing-looks). For a setup, **Only the look** sends just its colors and
background. The card lists what goes into the file and what stays here: your games, notes, play time, apps and
accounts never go.
Names and words you typed into it do go, and the card shows them; of a picture, only the part you see.

**Get.** **Get more** in My things opens **Get a look**, where such files open too. The card shows what is inside, and
the bottom screen shows it at full size. Nothing changes until you choose:

![The card for somebody’s setup, Race night by Mossfern: its picture, what’s inside, and four tiles: Use, Only the look, Keep and Not now.](../../site/assets/screenshots/guide/ingame-share.webp "A setup somebody shared")

- **Use** puts it on. A piece goes on your page, a move between your pages.
- **Only the look** takes its colors and background and keeps your pieces.
- **Keep** puts it in My things for later. A look keeps its background.

**Undo** (<kbd>Select</kbd>) takes it all back. If a file was made with a newer Tandem, the pieces yours doesn't know are
left out, and the card says how many.

**One screen.** Tandem uses the colors, and the card says what only shows on a second screen.

## Sharing looks

Your look is everything above together: the theme and its colors, your accent and highlight, the wallpaper pictures,
the system and collection icons, the home layout, motion and the sound pack. **Settings › Make it yours › Share › Get a look** gets other people's; **Share my look**, beside it, packs yours into one `.tandem` file anyone can use.

**Share my look.** Give it a **Name** and, if you like, **Made by** and a **Description**. Then:

- **Save to my looks** writes `ROMs/tandem/looks/<name>.tandem`; **Save somewhere else…** picks a place with the file
  picker. Send the file however you like: it works offline.
- **Show QR on the other screen** puts a QR code on the bottom screen. A phone's camera opens the look's page, which has
  **Open in Tandem**. A QR code needs a link, so it works for looks in the gallery; for your own look, share it to the
  gallery first.
- **Share to the gallery** saves the file and opens the gallery's share form in the browser, with the name filled in.
  Attach the file there. You need a GitHub account only for this.

What goes in is only how Tandem looks. **Never** your games or their names, play time, saves, hidden games, your PIN,
accounts and keys, or folder paths. Pictures are re-encoded, which drops their hidden details (like where a photo was
taken). Video wallpapers stay on your handheld, and so do your own music and recorded sounds.

**Get a look.** Three tiles come first: **From a file** (a `.tandem` file you have), **From a link** (a web address)
and **Search**. Below them is the **Community gallery**: looks shared by other players, as cards with tags to filter
by. <kbd>A</kbd> on a look shows a preview card: its picture, name, who made it, its colors and what it changes.
Nothing changes until **Use this look**. Then:

- the look installs as a theme pack (it shows up in **Manage packs**) and its settings go on; your games, buttons,
  accounts and screens stay as they are;
- the message that says so has **Undo** (<kbd>Select</kbd>), and **Put my old look back** stays at the top of Get a
  look until Tandem restarts;
- Tandem makes an automatic backup first, so **Settings › Tandem › Your data › Restore** can bring back the
  look from before, too.

**Tandem's own looks.** While the community gallery is empty (or Tandem is offline), Get a look shows six looks put
together from what ships with Tandem: **Candy Night**, **Neon Arcade**, **Paper Afternoon**, **Midnight Mono**,
**Pixel Picnic** and **Starry Glass**, each a live miniature in its own colors. <kbd>A</kbd> wears one at once on both
screens (theme, accent, wallpapers, art set, icon style, highlight and surface); <kbd>A</kbd> on it again takes it off and
puts back what you had. Nothing is downloaded.

Opening **Get a look** is the only time Tandem reads the gallery, and private mode keeps it offline (a file you pick
still works). See [Privacy](privacy.md).

<details>
<summary>The gallery, and the checks every look goes through</summary>

The gallery is a public GitHub repository, [ZahakJ/tandem-gallery](https://github.com/ZahakJ/tandem-gallery): no
account is needed to browse or download. Every look there was checked by a bot and looked at by a maintainer:
original or properly licensed art only, nothing from commercial games, family-friendly. Tandem checks each download
against the gallery's checksum before using it.

Whatever its source, a look file is checked before its preview shows: at most 24 MB, only the files a look can have
(no programs, nothing that tries to write outside its folder), and real pictures of a sane size. A file made by a newer
Tandem says so and asks you to update. Nothing in a look is ever run.

A `.tandem` file is a theme pack zip, so **Manage packs › Import a .zip** installs one as a plain theme too. The
format is in [the theme format](../THEMES.md#shared-looks-tandem).

</details>

## Fonts

**Make it yours › Font** shows every font in its own letters, and both screens change as you move through them.

| Font | Its letters |
|---|---|
| **Tandem** | Tandem's own, clear and round |
| **Bubble** | Chunky and soft |
| **Storybook** | A warm book face |
| **Racer** | Square and fast |
| **Pixel** | Built from small squares |
| **Easy reading** | Plain letters, wide apart |
| **Clean**, **Book**, **Terminal**, **Narrow**, **Handwritten** | The ones your device brings |

Letters a font doesn't have, such as Arabic or Japanese, come from Android.

## Wallpapers

Each screen can have a wallpaper of your own: a picture, a GIF or a video. In **Settings › Make it yours › Wallpaper & screens**, open **Top screen** or **Bottom screen** and choose **Your own picture or video…**. Tandem's browser shows what it can play (PNG, JPG, WebP, GIF, BMP, MP4, WebM, MKV, 3GP), copies the one you pick into `ROMs/tandem/wallpapers/` and puts it on that screen. **Files app** and **Photos** in the browser reach files elsewhere.

Files you copy into `ROMs/tandem/wallpapers/` yourself appear in the same list, next to the animated backdrops and **Game art (blurred)**.

<kbd>R2</kbd> on a picture or a GIF in that list is **Adjust**: choose which part of it shows, as for [a game's pictures](library.md#the-pictures-on-the-screens). Videos always fill the screen from their middle.

Videos and GIFs play silent and looping. They hold still under a menu, in Settings and with **Reduce motion**, and stop whenever Tandem isn't on screen, so they never run while you play.

## Sounds and music

**Settings › Sound & music** sets what Tandem sounds like: the theme pack's own audio first, then UI sounds and music.

- **Theme pack:** when your theme pack brings music or recorded sounds of its own (Cocoon themes link theirs from `ROMs/assets/music` and `ROMs/assets/sounds`), **Theme pack music** and **Theme pack sounds** switch them on or off. The same switches are on the pack in **Manage packs**. While they're on, they play instead of the choices below.
- **Sounds:** **UI sounds** is Off, one of Tandem's nine packs (Modern, Playful, Chiptune, Bubbly, Minimal, Studio, Glass, Air, and **Thock**: deep, muted keyboard thocks with a thud under every sound), or **Custom**, which picks among every recorded pack you have (Cocoon's in `ROMs/assets/sounds`, or a theme pack's own). Sounds a recorded pack doesn't have come from Tandem's pack. With **Pip's voice** on (and UI sounds on), Pip hums a few soft notes when it has something to tell you.
- **Music:** **Music** is Off, **My music** (your own MP3, OGG, Opus, FLAC, M4A or WAV files from `ROMs/tandem/music/`), or one of Tandem's own soundtracks:
  - **Cloud** (what a new Tandem starts with): soft pads that swell into each other, a deep bass and a glassy note now and then, in D, a chord every eight seconds and no beat at all.
  - **Lamp**: a soft electric piano, a low chord left to ring and two notes that answer it, over a round bass, in A-flat at 63 BPM.
  - **Shore**: long glassy notes that grow and fade like breath, a low pad and a distant wave from one side, then the other, in E, in three at 66 BPM.
  - **Plaza**: soft marimba chords on a swinging two-bar "took took" figure, a plucked bass and brushes, in B-flat at 104 BPM.
  - **Terrace**: a fingerpicked nylon guitar letting each chord ring, a round bass, a shaker and a soft rim, in G at 100 BPM.

  Cloud, Lamp and Shore are calm and airy: slow, wide chords in a long hall, with hardly a rhythm and no tune. Plaza and Terrace are rhythm beds, like a console menu's idle music: the same small rhythm every bar on a few slowly changing chords, with no tune, no ornaments and no fills. All five loop without a seam. A Tandem set up before Cloud keeps playing Plaza until you pick another. The one you pick plays everywhere: on the home screen, in Settings and under the screensaver (quieter there). **Passby**, a short, soft tune, rings out for good news (new games found, a new achievement, somebody you bump into), at most once a minute. It plays over the soundtrack, in its key and with its sound; the music only steps back a little and goes on.

  **Music volume** and **Next song** sit below it. **Next song** moves on to the next groove for a while; picking a soundtrack again goes back to it. **Shuffle my music** mixes up your own. Music fades out when a game starts and back in when you return.

> [!TIP]
> To save battery, **Battery saver** in Quick settings (hold <kbd>Start</kbd>) stills the screens and turns the music off in one go, and puts back exactly what it changed when you turn it off.

<details>
<summary>Sound files and jingles</summary>

- Tandem's nine sound packs are made by Tandem as it starts, so there are no sound files.
- There are no system or game jingles any more: a game starts with the launch sound of the sound pack that's playing.

</details>
