# The Handbook

This guide, inside Tandem: every page of it, read with the pad on the handheld, no internet needed. It is made from the same Markdown as this website when Tandem is built, so the two always say the same thing.

![The Handbook's home: the search bar, Pick up where you left off on Setting up on the AYN Thor, and the Start section's cards: Getting started, Every setting, FAQ and troubleshooting, The Handbook.](../../site/assets/screenshots/guide/handbook-home.webp "The Handbook's home")

## Opening it

- **The dock.** A new Tandem has the Handbook in its dock: the pink tile with Pip peeking over a book. On the Handbook's own home, <kbd>Y</kbd> adds it to the dock or takes it off.
- **Settings › Play & system › Updates › Handbook.**
- **Learn more** from any setting: highlight a row in Settings and press <kbd>Y</kbd>. The Handbook opens on that setting's row in [Every setting](settings.md), lit for a moment; <kbd>B</kbd> takes you back to the row.
- **The icon grid.** **Start › New › Add to home…** lists the Handbook with Tandem's other apps.

## The home

The guide's sections (Start, Playing, Make it yours, Library, Device) each with a card per page, in the same order as the website. The top card searches; under it, **Pick up where you left off** opens the page you read last, where you stopped.

## Reading a page

A page reads the way it does here: headings, lists, tables, the guide's screenshots, notes and tips, folds that open, and every button drawn as the button itself, in the prompt style you chose (Xbox, PlayStation, Nintendo or Tandem's own). Links to other pages and to a part of a page stay in the Handbook; links to the web open the browser.

| Button | What it does |
| --- | --- |
| <kbd>▲</kbd> / <kbd>▼</kbd> | Scroll |
| <kbd>◀</kbd> / <kbd>▶</kbd> | Pick a link, fold or picture on the screen, one after another |
| <kbd>A</kbd> | Open what is picked: follow the link, open or fold the fold, show the picture big |
| <kbd>L1</kbd> / <kbd>R1</kbd> | The page before or after, in the guide's order |
| <kbd>L2</kbd> / <kbd>R2</kbd> | A whole screen up or down |
| <kbd>Start</kbd> (or <kbd>Y</kbd>) | The page's contents, and under them the buttons the side leaves out; <kbd>A</kbd> on a heading goes there |
| <kbd>X</kbd> | Search every page |
| <kbd>Select</kbd> | The bottom screen: the contents, or the picture you're on |
| <kbd>B</kbd> | Back where you were: the page before a link, the search, the home, then out |

Touch works too: tap a link, a fold or a picture.

![Every setting opened from Learn more on Swap A and B: its row in the Controls table, with the A, B, X and Y buttons drawn in the text, and the part you're in and the buttons at the side.](../../site/assets/screenshots/guide/handbook-page.webp "A page: tables, links and real buttons") ![The bottom screen while reading Every setting: its contents, Controls lit, with Contents and Picture chips at the top.](../../site/assets/screenshots/guide/handbook-bottom.webp "The bottom screen: the contents")

The side of the screen shows the part you're in, how far through the page you are and how long it takes to read, and four buttons: picking a link (or what <kbd>A</kbd> does with it), turning pages, the contents and back. The others wait under the contents. While you read, <kbd>Start</kbd> is the Handbook's own: it opens the contents, as it opens **Go to page** in a game's manual; on the Handbook's home and in search it opens the Start panel, as in Tandem's other apps. Each page keeps its place: leave it and come back, even after a restart, and it opens where you stopped.

## The bottom screen

While you read, the bottom screen shows the page's contents with the part you're in lit, and a tap on a heading goes there. Or, with <kbd>Select</kbd> or the **Picture** chip, it shows the picture you're reading next to, big, with its caption, so the top screen can stay on the words.

## Search

<kbd>X</kbd> types on the controller keyboard; results come as you type. Every word you type has to be somewhere in the page's title, the part's heading or its words. Case and accents don't matter. Each result names the page and the part, with the words around the match, and <kbd>A</kbd> opens the page right there.

## In your language

The Handbook's buttons, hints and sections are in Tandem's language. A page translated into it is read instead of the English one; every other page stays in English. Translated pages live in `docs/i18n/<language>/guide/` beside the English ones in `docs/guide/` ([Translating](../TRANSLATING.md)). A page in Arabic reads from the right; an English page keeps reading from the left, whatever the language.

![This page in Arabic: the text and its list read from the right, the side panel on the right, with the Y and B buttons drawn inside the Arabic sentences.](../../site/assets/screenshots/guide/handbook-arabic.webp "العربية: a translated page")

## How it's made

When Tandem is built, `docs/guide/*.md`, their translations and the screenshots they show are copied into the app, and Tandem reads that Markdown itself. Fix a page here and the next Tandem has it. The pages and their pictures take about 3 MB of the app (the pictures made smaller with cwebp as it is built).
