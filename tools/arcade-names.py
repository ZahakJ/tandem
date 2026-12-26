"""Makes the arcade names Tandem carries: the title of each arcade set name (mslug: Metal Slug).

    git clone --depth 1 --branch mame0289 https://github.com/mamedev/mame.git
    python3 tools/arcade-names.py <the mame checkout> 0.289

Writes app/src/main/assets/arcade-names.tsv and app/src/main/assets/licenses/BSD-3-Clause-MAME.txt.

MAME as a whole is GPL-2.0-or-later, but every source file names its own licence. Only the lists of games in files
marked BSD-3-Clause are read (files under any other licence are left out, whole: Naomi, Atomiswave and most of ST-V
among them), and their copyright holders are named in the notice. Pinball tables and gambling machines are left out for
their size. The titles for all of those come from LaunchBox's database once it is downloaded (ArcadeNames.kt).

One line per set, sorted by its name: set, parent set, title, version, separated by tabs, with empty ones at the end of a
line left off. An empty title means the parent's.
"""
import re
import sys
from pathlib import Path

ASSETS = Path(__file__).resolve().parent.parent / "app/src/main/assets"
LICENCE = "BSD-3-Clause"
# Makers whose files hold slot machines, quiz machines and pinball tables.
SKIP = {"ace", "aristocrat", "barcrest", "bfm", "fruitmachine", "igt", "jpm", "maygay", "pinball", "skeleton"}
GAME = re.compile(r"\s*GAMEL?\s*\(\s*[\d?+]+\s*,\s*(\w+)\s*,\s*(\w+)\s*,(.*)")
TEXT = re.compile(r'"((?:[^"\\]|\\.)*)"')
TAIL = re.compile(r"^(.*?)\s*(\(.*\))$")


def header(text, name):
    """A field of the comment at the top of a file; holders sometimes go on in the comment lines after it."""
    m = re.search(r"^[ \t/*]*" + name + r":[ \t]*(.*(?:,[ \t]*\n//.*|(?<=:)[ \t]*\n//.*)*)", text[:4000], re.M)
    return re.sub(r"\s*\n//\s*", " ", m.group(1)).strip(" */") if m else ""


def main(mame, version):
    sets, holders = {}, set()
    base = Path(mame) / "src/mame"
    for f in sorted(base.rglob("*.cpp")):
        if f.relative_to(base).parts[0] in SKIP:
            continue
        text = f.read_text("utf-8", "replace")
        if header(text, "license") != LICENCE:
            continue
        who = {h.strip() for h in header(text, "copyright-holders").split(",") if h.strip()}
        if not who:
            continue  # nobody to name in the notice
        found = False
        for line in text.split("\n"):
            m = GAME.match(line)
            words = TEXT.findall(m.group(3)) if m else []
            if len(words) < 2 or "IS_BIOS_ROOT" in line or "MECHANICAL" in line:
                continue
            full = re.sub(r"\s+", " ", words[1].replace('\\"', '"').replace("\\\\", "\\")).strip()
            tail = TAIL.match(full)
            title, more = (tail.group(1), tail.group(2)) if tail and tail.group(1) else (full, "")
            sets[m.group(1)] = (m.group(2), title, more)
            found = True
        if found:
            holders |= who

    lines = []
    for name in sorted(sets):
        parent, title, more = sets[name]
        if parent not in sets:
            parent = ""
        if parent and sets[parent][1] == title:
            title = ""
        lines.append("\t".join((name, parent, title, more)).rstrip("\t"))
    (ASSETS / "arcade-names.tsv").write_text(
        f"# MAME {version}: {LICENCE} files only, see licenses/BSD-3-Clause-MAME.txt; made by tools/arcade-names.py\n"
        + "\n".join(lines) + "\n", "utf-8")

    terms = (Path(mame) / "docs/legal" / LICENCE).read_text("utf-8").split("\n", 1)[1].strip()
    (ASSETS / "licenses/BSD-3-Clause-MAME.txt").write_text(
        f"arcade-names.tsv: the set names, titles, versions and parent sets of arcade games, taken from the source files of\n"
        f"MAME {version} (https://www.mamedev.org) that are marked {LICENCE}. MAME is a registered trademark of Gregory Ember.\n"
        f"Tandem is not affiliated with MAME.\n\n"
        f"Copyright (c) 1997-2026 the copyright holders those files name:\n"
        + ", ".join(sorted(holders, key=str.lower)) + "\n\n" + terms + "\n", "utf-8")
    print(f"{len(lines)} sets, {len(holders)} copyright holders")


if __name__ == "__main__":
    main(*sys.argv[1:])
