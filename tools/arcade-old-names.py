"""Makes the old arcade set names Tandem knows: the name a set has today, for each it had once (moonwalk: mwalk).

    git clone --depth 1 --branch mame0289 https://github.com/mamedev/mame.git
    python3 tools/arcade-old-names.py <the mame checkout> <a folder with old lists of sets>

Writes app/src/main/assets/arcade-old-names.tsv: "old<tab>today's", sorted by name, nothing else.

MAME renames sets, and people keep collections made for the version their emulator is based on. Which set is which is
found by comparing the checksums of their ROMs:
- today's sets: the ROM_START and GAME lines of MAME's source;
- old sets: the lists of MAME 0.37b5, 0.78 (and MAME 2003-Plus), 0.139, 0.159 and 0.174 that the libretro cores mame2000,
  mame2003, mame2003-plus, mame2010, mame2015 and mame2016 keep in their metadata folders (.xml, .dat, or either in a
  .zip). They are read for comparison, nothing is copied: keep them outside this repository.

A checksum counts for less the more games share it, and those of a board's own programs not at all. A pair is written
only when
- the old name is no set's name today: one used again for another game means that game;
- one game holds at least half of the set and no other more than a third of that, or, among sequels that share their ROMs,
  one has a set nearly the same (85 %) and no other comes within 10 % of it, or it alone has them all and the title;
- at least half of the ROMs that are the set's own (not its parent's) are that game's;
- of that game's sets the closest is nearly the same (85 %), or clearly close (40 %) and under the same title.
Every other old name is left out, and counted. So are pinball tables, gambling machines, and names that two versions used
for different games.
"""
import difflib
import random
import re
import sys
import zipfile
from collections import Counter, defaultdict
from pathlib import Path

OUT = Path(__file__).resolve().parent.parent / "app/src/main/assets/arcade-old-names.tsv"
# As in arcade-names.py: makers whose files hold slot machines, quiz machines and pinball tables.
SKIP = {"ace", "aristocrat", "barcrest", "bfm", "fruitmachine", "igt", "jpm", "maygay", "pinball", "skeleton"}
CRC = re.compile(r"CRC\(\s*([0-9a-fA-F]{8})\s*\)")
WORD = re.compile(r"\b[A-Z_][A-Z_0-9]{3,}\b")
GAME = re.compile(r"^\s*(GAMEL?|SYST|CONS|COMP)\s*\(\s*[^,]*,\s*(\w+)\s*,\s*(\w+)\s*,([^\n]*)", re.M)


def field(name, text):
    m = re.search(r"\b" + name + r'="([^"]*)"', text)
    return m.group(1) if m else ""


def old_sets(text):
    """name: (title, parent, checksums, the checksums it doesn't say are another set's)"""
    out = {}
    for m in re.finditer(r"<(game|machine) ([^>]*)>(.*?)</\1>", text, re.S):
        head, body = m.group(2), m.group(3)
        if "yes" in (field("isbios", head), field("isdevice", head), field("ismechanical", head)) or field("runnable", head) == "no":
            continue
        roms = [(field("crc", r).lower(), field("merge", r)) for r in re.findall(r"<rom ([^>]*?)/?>", body)]
        roms = [(c, merged) for c, merged in roms if c.strip("0")]
        title = re.search("<description>(.*?)</description>", body, re.S)
        out[field("name", head)] = (title.group(1) if title else "", field("cloneof", head), {c for c, _ in roms}, {c for c, merged in roms if not merged})
    return out


def old_lists(folder):
    for f in sorted(Path(folder).iterdir()):
        if f.suffix == ".zip":
            with zipfile.ZipFile(f) as z:
                yield f.name, z.read(z.namelist()[0]).decode("utf-8", "replace")
        elif f.suffix in (".xml", ".dat"):
            yield f.name, f.read_text("utf-8", "replace")


def todays(mame):
    """name: checksums, and name: (parent, title, is a board's own program, is wanted)"""
    roms, sets = {}, {}
    for f in sorted((Path(mame) / "src").rglob("*.[ch]*")):
        text = f.read_text("utf-8", "replace")
        if "ROM_START" not in text and "GAME(" not in text:
            continue
        text = re.sub(r"//[^\n]*", "", re.sub(r"/\*.*?\*/", "", text, flags=re.S))
        macros = {m.group(1): m.group(2) for m in re.finditer(r"#define\s+(\w+)(?:\([^)]*\))?((?:[^\n]*\\\n)*[^\n]*)", text)}

        def checksums(part, depth=0):
            found = {c.lower() for c in CRC.findall(part)}
            if depth < 5:
                for w in set(WORD.findall(part)):
                    if w in macros:
                        found |= checksums(macros[w], depth + 1)
            return found

        for m in re.finditer(r"ROM_START\(\s*(\w+)\s*\)(.*?)ROM_END", text, re.S):
            roms[m.group(1)] = checksums(m.group(2))
        for m in GAME.finditer(text):
            words = re.findall(r'"((?:[^"\\]|\\.)*)"', m.group(4))
            game = m.group(1).startswith("GAME") and "MECHANICAL" not in m.group(4) and not SKIP & set(f.parts)
            sets[m.group(2)] = (m.group(3), words[1] if len(words) > 1 else "", "IS_BIOS_ROOT" in m.group(4), game)
    return roms, sets


def alike(a, b):
    def plain(s):
        s = re.sub(r"\(.*?\)|\[.*?\]", "", re.sub(r"&(amp;)?", "and", s.replace("&apos;", "'")))
        return re.sub(r"[^a-z0-9]", "", s.lower())
    return difflib.SequenceMatcher(None, plain(a), plain(b)).ratio()


def country(title):
    places = {"us": "usa", "uk": "uk", "euro": "europe"}
    words = {w for part in re.findall(r"\((.*?)\)", title) for w in re.findall("[a-z]+", part.lower())}
    return {places.get(w, w) for w in words} & {"usa", "japan", "world", "europe", "asia", "korea", "taiwan", "china", "brazil", "germany", "uk", "bootleg"}


def main(mame, folder):
    roms, sets = todays(mame)
    boards = {c for n, s in sets.items() if s[2] for c in roms.get(n, ())}

    def game(name):
        seen = {name}
        while (up := sets[name][0]) in sets and not sets[up][2] and up not in seen:
            seen.add(up)
            name = up
        return name

    holding = defaultdict(set)
    for name, checksums in roms.items():
        if name in sets and not sets[name][2]:
            for c in checksums - boards:
                holding[c].add(name)
    games = {c: {game(n) for n in names} for c, names in holding.items()}
    weight = {c: 1 / len(g) for c, g in games.items()}

    def total(checksums):
        return sum(weight.get(c, 1) for c in checksums)

    def closest(title, checksums, own):
        """(today's set, None) or (None, why not)"""
        checksums, own = checksums - boards, own - boards
        if not checksums:
            return None, "only a board's own ROMs"
        by_game, near = Counter(), {}
        for c in checksums:
            for g in games.get(c, ()):
                by_game[g] += weight[c]
        if not by_game:
            return None, "none of its ROMs is known today"
        for name in {n for c in checksums for n in holding.get(c, ())}:
            now = roms[name] - boards
            near.setdefault(game(name), []).append(
                (len(checksums & now) / len(checksums | now), difflib.SequenceMatcher(None, title.lower(), sets[name][1].lower()).ratio(), name))
        # Sequels share most of their ROMs: then the game with by far the closest set is the one.
        ranks = sorted(((max(n)[0], g) for g, n in near.items()), reverse=True)
        (best, share), *rest = by_game.most_common(2)
        if rest and rest[0][1] > share / 3:
            named = {g for g, n in near.items() if any(alike(title, sets[m][1]) > 0.95 for _, _, m in n)}
            if ranks[0][0] >= 0.85 and ranks[1][0] <= ranks[0][0] - 0.1:
                best = ranks[0][1]
            elif named != {best} or share < total(checksums) * 0.95:
                return None, "no one game clearly holds its ROMs"
        elif share < total(checksums) / 2:
            return None, "no one game clearly holds its ROMs"
        if own and total(c for c in own if best in games.get(c, ())) < total(own) / 2:
            return None, "only its parent's ROMs are known today"
        near = near[best]
        # The same ROMs first; else among much alike sets the one for the same country.
        near.sort(key=lambda n: (n[0] > 0.999, n[0] + (0.2 if country(title) & country(sets[n[2]][1]) else 0), n), reverse=True)
        if near[0][0] < 0.85:
            near = [n for n in near if n[0] >= 0.4 and alike(title, sets[n[2]][1]) > 0.75]
        if not near:
            return None, "no set of that game is close enough"
        return (near[0][2], None) if sets[near[0][2]][3] else (None, "a gambling or mechanical machine")

    found, titles, left = defaultdict(Counter), {}, {}
    reused = set()
    for file, text in old_lists(folder):
        old = old_sets(text)
        print(f"{file}: {len(old)} sets, {sum(n not in sets for n in old)} of them under no name of today")
        for name, (title, parent, checksums, own) in old.items():
            name = name.lower()
            own = own - old[parent][2] if parent in old else own
            to, why = closest(title, checksums, own)
            if name in sets:
                if to and game(to) != game(name) and alike(title, sets[name][1]) < 0.75:
                    reused.add(name)
            elif to:
                found[name][to] += 1
                titles[name] = title
            else:
                left[name] = why
    pairs = {}
    for name, to in found.items():
        if len({game(t) for t in to}) > 1:
            left[name] = "two versions used it for different games"
        else:
            left.pop(name, None)
            pairs[name] = to.most_common(1)[0][0]
    OUT.write_text(f"# MAME 0.289, {len(pairs)} old names; made by tools/arcade-old-names.py\n" + "".join(f"{n}\t{pairs[n]}\n" for n in sorted(pairs)), "utf-8")
    print(f"{len(pairs)} pairs, {len(left)} old names left out:")
    for why, n in Counter(left.values()).most_common():
        some = sorted(k for k, w in left.items() if w == why)[:12]
        print(f"  {n}: {why} ({', '.join(some)}...)")
    print(f"{len(reused)} names of today meant another game once; today's wins")
    print("Some to look at:")
    for name in random.Random().sample(sorted(pairs), 30):
        print(f"  {name} ({titles[name]}) -> {pairs[name]} ({sets[pairs[name]][1]})")


if __name__ == "__main__":
    main(*sys.argv[1:])
