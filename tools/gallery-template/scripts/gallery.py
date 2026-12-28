#!/usr/bin/env python3
"""The Tandem look gallery's checks and index, with Python's standard library only.

    gallery.py check FILE                     check one .tandem file, print what is wrong
    gallery.py check-all                      check every look in looks/ against its meta.json
    gallery.py intake --body FILE --issue N --submitter LOGIN --report FILE --pull FILE --out DIR
                                              read a share-look issue, download its file, check it, and write it again
                                              to DIR/looks/<id>/, with the pull request's words (a job that can't push)
    gallery.py take DIR/looks                 copy that one look to looks/ (the job that pushes)
    gallery.py looked --pull FILE --look ID   after a merge: the look is the file its pull request named
    gallery.py index                          write index.json from looks/*/meta.json

The checks are the ones Tandem itself makes when it imports a look (app/src/main/java/.../data/LookFile.kt in the
Tandem repository): the same size limits, the same allowed paths, real PNG, JPEG or WebP pictures of a sane size,
and a look.json of the format and a version Tandem knows. Nothing in a submitted file is ever run.
"""

import argparse
import datetime
import hashlib
import io
import json
import os
import re
import struct
import sys
import urllib.request
import zipfile
import zlib

ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
LOOKS = os.path.join(ROOT, "looks")
INDEX = os.path.join(ROOT, "index.json")

FORMAT = "tandem-look"
VERSION = 1
MAX_FILE = 24 << 20
MAX_UNPACKED = 48 << 20
MAX_ENTRIES = 1200
MAX_IMAGE = 8 << 20
MAX_JSON = 256 << 10
MAX_SIDE = 4096
MAX_PIXELS = 4096 * 4096
MAX_PREVIEW = 1 << 20

IMAGE = r"(png|jpg|jpeg|webp)"
ALLOWED = [re.compile(p) for p in (
    r"look\.json", r"theme\.json", r"tools\.json",
    r"preview\." + IMAGE,
    r"wallpapers/(top|bottom)\." + IMAGE,
    r"systems/[a-z0-9_]{1,48}/(icon|hero|logo)\." + IMAGE,
    r"collections/(favorites|most_played|newly_added|recent)/(icon|hero)\." + IMAGE,
    r"bottom\.json",
    r"bottom/pictures/[1-9][0-9]?\." + IMAGE,
)]

# What a file can hold for the bottom screen during a game (Tandem's bottom/BottomShare.kt), and the layouts of the
# tools with a look of the home (data/ToolStore.kt).
TOOLS = "tools"
HOLDS = ("bottom-setup", "bottom-theme", "bottom-piece", "bottom-move", TOOLS)
# A tool, a choice of it or a value: a short name, never words.
TOOL_NAME = re.compile(r"[A-Za-z0-9._/-]{1,60}")
MAX_TOOLS = 32
# The checks of bottom.json itself; Tandem reads it value by value and leaves out what it doesn't know.
MAX_DEPTH = 24
MAX_PAGES = 5
MAX_ON_PAGE = 42
MAX_PIECES = 40
MAX_PICTURES = 40
MOVING_SIDE = 320
MOVING_MS = 8100
MOVING_FRAMES = 97

# Where GitHub keeps files attached to an issue. Nothing else is downloaded.
ATTACHMENT = re.compile(r"https://github\.com/(?:user-attachments/files/\d+/|[A-Za-z0-9_.-]+/[A-Za-z0-9_.-]+/files/\d+/)[A-Za-z0-9_.%()+-]+\.(?:zip|tandem)")
ID = re.compile(r"[a-z0-9][a-z0-9-]{0,47}")
TAG = re.compile(r"[a-z0-9][a-z0-9-]{0,23}")
LICENSES = {"CC BY 4.0", "CC BY-SA 4.0", "CC0 1.0"}


class Bad(Exception):
    pass


def plain(name):
    """The bottom screen's files and the tools' are named with a dot in the zip, so that older Tandems step over them."""
    bare = name.replace("/.", "/").removeprefix(".")
    return bare if bare in ("bottom.json", "tools.json") or bare.startswith("bottom/pictures/") else name


def moving(data):
    """(frames, milliseconds) of a WebP; (0, 0) for a still picture."""
    frames = ms = 0
    i = 12
    while data[:4] == b"RIFF" and i + 8 <= len(data):
        size = struct.unpack("<I", data[i + 4:i + 8])[0]
        if data[i:i + 4] == b"ANMF":
            frames += 1
            ms += int.from_bytes(data[i + 20:i + 23], "little")
        i += 8 + size + (size & 1)
    return frames, ms


def depth(value, level=1):
    inner = value.values() if isinstance(value, dict) else value if isinstance(value, list) else ()
    return max((depth(v, level + 1) for v in inner), default=level)


def check_bottom(files, manifest):
    """What the file has for the bottom screen; raises Bad when it is over what Tandem opens."""
    pictures = [n for n in files if n.startswith("bottom/pictures/")]
    if "bottom.json" not in files:
        said = manifest.get("holds")
        if pictures or (isinstance(said, list) and any(h != TOOLS for h in said)):
            raise Bad("The bottom screen's part is missing: share it again from Tandem.")
        return []
    bottom = value(files["bottom.json"], "bottom.json")
    if bottom.get("format") != "tandem-bottom":
        raise Bad("bottom.json isn't for the bottom screen.")
    pages = bottom.get("pages") if isinstance(bottom.get("pages"), list) else []
    pieces = bottom.get("pieces")
    if len(pages) > MAX_PAGES or any(isinstance(p, dict) and isinstance(p.get("pieces"), list) and len(p["pieces"]) > MAX_ON_PAGE for p in pages):
        raise Bad("The setup has more pages or pieces than Tandem opens.")
    if (isinstance(pieces, (list, dict)) and len(pieces) > MAX_PIECES) or len(pictures) > MAX_PICTURES:
        raise Bad("The file has more pieces or pictures than Tandem opens.")
    for name in pictures:
        frames, ms = moving(files[name])
        if frames and (max(image_size(files[name])[1:]) > MOVING_SIDE or ms > MOVING_MS or frames > MOVING_FRAMES):
            raise Bad(f"`{name}` moves for too long or is too large.")
    # What it is comes from what is in it, never from what it says of itself.
    if any(isinstance(p, dict) for p in pages):
        return ["bottom-setup"]
    if isinstance(bottom.get("look"), dict) or isinstance(bottom.get("background"), dict):
        return ["bottom-theme"]
    if pieces:
        return ["bottom-piece"]
    return ["bottom-move" if bottom.get("moves") else "bottom-theme"]


def check_tools(files):
    """The layouts of the tools: short names and yes or no, and only with a look of the home."""
    if "tools.json" not in files:
        return []
    tools = value(files["tools.json"], "tools.json")
    if tools.get("format") != "tandem-tools" or "bottom.json" in files or len(tools) > MAX_TOOLS:
        raise Bad("tools.json isn't the layouts of Tandem's tools.")
    for name, tool in tools.items():
        if name in ("format", "version"):
            continue
        said = [name, *tool, *tool.values()] if isinstance(tool, dict) else [None]
        if not all(isinstance(v, bool) or (isinstance(v, str) and TOOL_NAME.fullmatch(v)) for v in said):
            raise Bad("tools.json holds something else than layouts.")
    return [TOOLS]


def words(files, manifest):
    """Every name and word of its maker's in the file, a line each: what a maintainer reads before it is added."""
    out = []

    def say(what, v):
        v = " ".join(clean(v, 400).split()) if isinstance(v, str) else ""
        if v:
            out.append(f"{what}: {v}")

    def each(v):
        return [x for x in (v.values() if isinstance(v, dict) else v if isinstance(v, list) else []) if isinstance(x, dict)]
    for key in ("name", "author", "description"):
        say(key, manifest.get(key))
    theme = json.loads(files["theme.json"])
    say("theme", theme.get("name"))
    say("theme author", theme.get("author"))
    say("theme description", theme.get("description"))
    if isinstance(theme.get("bottom"), dict):
        say("look", theme["bottom"].get("name"))
    bottom = json.loads(files["bottom.json"]) if "bottom.json" in files else {}
    say("bottom screen", bottom.get("name"))
    for p in each(bottom.get("pages")):
        say("page", p.get("name"))
    for p in each(bottom.get("pieces")):
        say("piece", p.get("name"))
        for part in each(p.get("parts")):
            for line in part.get("lines") if isinstance(part.get("lines"), list) else []:
                say("words", line)
            say("label", part.get("label"))
    for m in each(bottom.get("moves")):
        say("move", m.get("name"))
    for name, tool in (json.loads(files["tools.json"]) if "tools.json" in files else {}).items():
        for k, v in tool.items() if isinstance(tool, dict) else ():
            say("tool", f"{name} {k} {v}")
    # Anything else that reads like words, wherever it was put.
    known = "\n".join(out)

    def rest(v):
        if isinstance(v, str):
            v = " ".join(clean(v, 400).split())
            if (" " in v or len(v) > 40) and v not in known:
                out.append(f"other: {v}")
        else:
            for x in v.values() if isinstance(v, dict) else v if isinstance(v, list) else ():
                rest(x)
    for name in ("look.json", "theme.json", "bottom.json"):
        if name in files:
            rest(json.loads(files[name]))
    return out


def pictures(files):
    """Every picture in the file, a line each."""
    out = []
    for name in sorted(n for n in files if not n.endswith(".json")):
        _, w, h = image_size(files[name])
        frames, _ = moving(files[name])
        out.append(f"{name}, {w}×{h}, {-(-len(files[name]) // 1024)} KB" + (", moves" if frames else ""))
    return out


def repack(files, manifest):
    """The file written again from what was checked, and nothing else: what the gallery stores."""
    out = io.BytesIO()
    order = ["look.json", "theme.json"] + [n for n in ("tools.json", "bottom.json") if n in files]
    with zipfile.ZipFile(out, "w", zipfile.ZIP_DEFLATED) as z:
        for name in order + sorted(set(files) - set(order)):
            body = files[name]
            if name.endswith(".json"):
                v = json.loads(body)
                if name == "look.json":
                    v.pop("holds", None)
                    if manifest["holds"]:
                        v["holds"] = manifest["holds"]
                try:
                    body = json.dumps(v, ensure_ascii=False, separators=(",", ":")).encode("utf-8")
                except UnicodeEncodeError:
                    raise Bad(f"{name} isn't valid.")
            folder, _, last = name.rpartition("/")
            dotted = (folder + "/" if folder else "") + "." + last if name in ("bottom.json", "tools.json") or folder == "bottom/pictures" else name
            info = zipfile.ZipInfo(dotted, (2020, 1, 1, 0, 0, 0))
            info.compress_type = zipfile.ZIP_DEFLATED
            z.writestr(info, body)
    data = out.getvalue()
    check(data)
    return data


def shown(name):
    """A name out of a submitted file, for a reply: letters, digits, dots, dashes and slashes only."""
    return re.sub(r"[^A-Za-z0-9._/-]", "", name)[:60] or "a file"


def quiet(name):
    """A name for a reply, a title or a commit: nothing GitHub reads as a mention, a reference, a link or a style."""
    name = re.sub(r"[`@#\[\]<>*\\|~_]|://", "", " ".join(str(name).split()))
    return re.sub(r"(?i)\b(gh)-(?=\d)", r"\1 ", re.sub(r"(?i)\bwww\.", "", name)).strip() or "a look"


def image_size(data):
    """(kind, width, height) from a picture's first bytes, or None: PNG, JPEG and WebP only."""
    if len(data) >= 24 and data[:8] == b"\x89PNG\r\n\x1a\n" and data[12:16] == b"IHDR":
        w, h = struct.unpack(">II", data[16:24])
        return ("png", w, h)
    if len(data) >= 30 and data[:4] == b"RIFF" and data[8:12] == b"WEBP":
        chunk = data[12:16]
        if chunk == b"VP8 ":
            w, h = struct.unpack("<HH", data[26:30])
            return ("webp", w & 0x3FFF, h & 0x3FFF)
        if chunk == b"VP8L" and data[20] == 0x2F:
            bits = struct.unpack("<I", data[21:25])[0]
            return ("webp", (bits & 0x3FFF) + 1, ((bits >> 14) & 0x3FFF) + 1)
        if chunk == b"VP8X":
            w = int.from_bytes(data[24:27], "little") + 1
            h = int.from_bytes(data[27:30], "little") + 1
            return ("webp", w, h)
        return None
    if data[:2] == b"\xff\xd8":
        i = 2
        while i + 4 <= len(data):
            if data[i] != 0xFF:
                return None
            while i < len(data) and data[i] == 0xFF:
                i += 1
            if i >= len(data):
                return None
            marker = data[i]
            i += 1
            if marker in (0xD9, 0xDA):
                return None
            if 0xD0 <= marker <= 0xD7 or marker == 0x01:
                continue
            seg = struct.unpack(">H", data[i:i + 2])[0]
            if 0xC0 <= marker <= 0xCF and marker not in (0xC4, 0xC8, 0xCC):
                h, w = struct.unpack(">HH", data[i + 3:i + 7])
                return ("jpeg", w, h)
            i += seg
    return None


def matches(kind, name):
    ext = name.rsplit(".", 1)[-1].lower()
    return {"png": "png", "jpg": "jpeg", "jpeg": "jpeg", "webp": "webp"}.get(ext) == kind


def unzip(data):
    """[(name, contents)] of a zip that is one zip and nothing else, folders left out; raises Bad.

    The list at a zip's end and the files themselves can say different things, and readers go by one or the other. Only
    a zip where both agree is taken: its first file at the first byte, every file named in the list, one after the
    other up to the list, and nothing after the end. Tandem does the same (data/ZipShape.kt).
    """
    odd = Bad("The file isn't one whole zip: share it again from Tandem.")
    if data[:2] != b"PK":
        raise Bad("That isn't a .tandem file (it isn't a zip).")
    end = len(data) - 22
    if end < 0 or data[end:end + 4] != b"PK\x05\x06":
        raise odd
    disk, start, here, count, size, listed, remark = struct.unpack("<HHHHIIH", data[end + 4:])
    if disk or start or remark or here != count or listed + size != end:
        raise odd
    if count > MAX_ENTRIES:
        raise Bad("Too many files.")
    out = []
    at, place, total = listed, 0, 0
    try:
        for _ in range(count):
            sig, _made, _needs, flags, method, _time, crc, packed, size, n, extra, remark, disk, _in, _ex, offset = struct.unpack("<4sHHHHIIIIHHHHHII", data[at:at + 46])
            raw = data[at + 46:at + 46 + n]
            if sig != b"PK\x01\x02" or flags & 0x2041 or method not in (0, 8) or disk or offset != place:
                raise odd
            f_sig, _needs, f_flags, f_method, _time, f_crc, f_packed, f_size, f_n, f_extra = struct.unpack("<4sHHHIIIIHH", data[place:place + 30])
            if f_sig != b"PK\x03\x04" or f_flags != flags or f_method != method or data[place + 30:place + 30 + f_n] != raw:
                raise odd
            after = flags & 8
            if (method == 0 and (packed != size or after)) or (not after and (f_crc, f_packed, f_size) != (crc, packed, size)):
                raise odd
            body_at = place + 30 + f_n + f_extra
            place = body_at + packed
            if place > listed:
                raise odd
            if after:
                said = struct.pack("<III", crc, packed, size)
                if data[place:place + 16] == b"PK\x07\x08" + said:
                    place += 16
                elif data[place:place + 12] == said:
                    place += 12
                else:
                    raise odd
            at += 46 + n + extra + remark
            name = raw.decode("utf-8")
            if name.endswith("/"):
                if size or packed > 2:
                    raise Bad("A folder in the file isn't empty.")
                out.append((name, b""))
                continue
            cap = min(MAX_JSON if name.endswith(".json") else MAX_IMAGE, MAX_UNPACKED - total)
            if size > cap:
                raise Bad(f"`{shown(name)}` is too big.")
            body = data[body_at:body_at + packed]
            if method == 8:
                z = zlib.decompressobj(-15)
                body = z.decompress(body, size + 1)
                if not z.eof or z.unused_data or z.unconsumed_tail:
                    raise odd
            if len(body) != size or zlib.crc32(body) != crc:
                raise odd
            total += size
            out.append((name, body))
    except (struct.error, zlib.error, UnicodeDecodeError):
        raise odd
    if at != end or place != listed:
        raise odd
    return out


def value(body, name):
    """A JSON file's value, the way Tandem reads it: an object, not too deep, no NaN."""
    def no(_):
        raise ValueError
    try:
        v = json.loads(body.decode("utf-8"), parse_constant=no)
        if not isinstance(v, dict) or depth(v) > MAX_DEPTH:
            raise ValueError
        return v
    except (ValueError, RecursionError):
        raise Bad(f"{name} isn't valid.")


def check(data):
    """Checks a .tandem file's bytes. Returns (manifest, files); raises Bad with what is wrong."""
    if len(data) > MAX_FILE:
        raise Bad(f"The file is {len(data) >> 20} MB; looks are at most {MAX_FILE >> 20} MB.")
    files = {}
    for name, body in unzip(data):
        if "\\" in name or name.startswith("/") or any(p in ("..", ".") for p in name.split("/")):
            raise Bad(f"`{shown(name)}` tries to leave the look's folder.")
        if name.endswith("/"):
            continue
        name = plain(name)
        if name.startswith("__MACOSX/") or name.rsplit("/", 1)[-1].startswith("."):
            continue
        if not any(p.fullmatch(name) for p in ALLOWED):
            raise Bad(f"`{shown(name)}` isn't something a look can hold.")
        if name in files:
            raise Bad(f"`{shown(name)}` is in the file twice.")
        files[name] = body
    if "look.json" not in files or "theme.json" not in files:
        raise Bad("A look needs look.json and theme.json: make it with Tandem's Share my look.")
    manifest = value(files["look.json"], "look.json")
    value(files["theme.json"], "theme.json")
    if manifest.get("format") != FORMAT:
        raise Bad("look.json isn't a Tandem look.")
    version = manifest.get("version")
    if type(version) is not int or version < 1 or version > VERSION:
        raise Bad("look.json's version isn't one this gallery knows.")
    for name, body in files.items():
        if name.endswith(".json"):
            continue
        size = image_size(body)
        if not size or not matches(size[0], name):
            raise Bad(f"`{name}` isn't a real {name.rsplit('.', 1)[-1].upper()} picture.")
        _, w, h = size
        if w <= 0 or h <= 0 or w > MAX_SIDE or h > MAX_SIDE or w * h > MAX_PIXELS:
            raise Bad(f"`{name}` is {w}×{h}; pictures are at most {MAX_SIDE}×{MAX_SIDE}.")
    manifest["holds"] = check_bottom(files, manifest) + check_tools(files)
    preview = next((n for n in files if n.startswith("preview.")), None)
    if not preview:
        raise Bad("The look has no preview picture: make it again with Share my look.")
    if len(files[preview]) > MAX_PREVIEW:
        raise Bad("The preview picture is over 1 MB.")
    return manifest, files


def sha256(data):
    return hashlib.sha256(data).hexdigest()


def clean(s, size):
    s = "".join(c for c in (s if isinstance(s, str) else "") if c == "\n" or (c.isprintable() and c not in "‪‫‬‭‮⁦⁧⁨⁩"))
    return s.strip()[:size].strip()


def slug(name):
    s = re.sub(r"[^a-z0-9]+", "-", name.lower()).strip("-")[:40].strip("-")
    return s or "look"


def sections(body):
    """An issue form's answers: {heading: text}."""
    out = {}
    for part in re.split(r"^### ", body or "", flags=re.M)[1:]:
        head, _, text = part.partition("\n")
        text = text.strip()
        out[head.strip().lower()] = "" if text == "_No response_" else text
    return out


def download(url):
    req = urllib.request.Request(url, headers={"User-Agent": "tandem-gallery-intake"})
    with urllib.request.urlopen(req, timeout=60) as r:
        if not r.geturl().startswith("https://"):
            raise Bad("The attachment moved somewhere that isn't https.")
        data = r.read(MAX_FILE + 1)
    if len(data) > MAX_FILE:
        raise Bad(f"The file is over {MAX_FILE >> 20} MB.")
    return data


def intake(args):
    report = []
    try:
        answers = sections(open(args.body, encoding="utf-8").read())
        name = " ".join(clean(answers.get("look name") or answers.get("name"), 60).split())
        if not name:
            raise Bad("The form has no name for the look.")
        found = ATTACHMENT.findall(answers.get("the look file") or answers.get("file") or "")
        if len(found) != 1:
            raise Bad("Attach exactly one file to **The look file**: the `.tandem.zip` Tandem saved (GitHub doesn't take `.tandem`, so the name ends in `.zip`).")
        license_ = (answers.get("license") or "").strip()
        if license_ not in LICENSES:
            raise Bad("Choose a license for the look.")
        if "[x]" not in (answers.get("rules") or "").lower():
            raise Bad("Please tick the rules.")
        data = download(found[0])
        manifest, files = check(data)
        # What is stored is written here, from what was checked.
        data = repack(files, manifest)
        base = slug(name)
        look_id, n = base, 2
        while os.path.exists(os.path.join(LOOKS, look_id)):
            look_id, n = f"{base}-{n}", n + 1
        folder = os.path.join(args.out or ROOT, "looks", look_id)
        os.makedirs(folder)
        if args.out:
            for n in (n for n in files if not n.endswith(".json")):
                to = os.path.join(args.out, "pictures", n)
                os.makedirs(os.path.dirname(to), exist_ok=True)
                with open(to, "wb") as f:
                    f.write(files[n])
        with open(os.path.join(folder, f"{look_id}.tandem"), "wb") as f:
            f.write(data)
        preview = next(n for n in files if n.startswith("preview."))
        ext = preview.rsplit(".", 1)[-1].lower()
        with open(os.path.join(folder, f"preview.{ext}"), "wb") as f:
            f.write(files[preview])
        tags = [t for t in (re.sub(r"[^a-z0-9-]", "", t.strip().lower()) for t in (answers.get("tags") or "").split(",")) if TAG.fullmatch(t)][:8]
        meta = {
            "id": look_id,
            "name": name,
            "author": clean(answers.get("made by") or answers.get("author") or manifest.get("author"), 40),
            "description": clean(answers.get("description") or manifest.get("description"), 300),
            "version": manifest["version"],
            "tags": tags,
            "license": license_,
            "added": datetime.date.today().isoformat(),
            "holds": manifest["holds"],
            "sha256": sha256(data),
            "issue": args.issue,
            "submitter": args.submitter,
        }
        with open(os.path.join(folder, "meta.json"), "w", encoding="utf-8") as f:
            json.dump(meta, f, ensure_ascii=False, indent=2)
            f.write("\n")
        if args.pull:
            with open(args.pull, "w", encoding="utf-8") as f:
                f.write(pull_text(look_id, quiet(name), args, sha256(data), words(files, manifest), pictures(files)))
        write_outputs(id=look_id, name=quiet(name))
        report.append(f"Thanks! **{quiet(name)}** passed the checks ({len(data) // 1024} KB). A pull request adds it as `looks/{look_id}/`; it shows up in Tandem once a maintainer has looked at it and merged it.")
        code = 0
    except Bad as e:
        report.append(f"This look couldn't be added yet: {e}\n\nEdit the issue to fix it, and the checks run again.")
        code = 1
    except Exception as e:  # a network error, a GitHub hiccup
        report.append(f"Something went wrong while checking the look ({type(e).__name__}). Edit the issue to try again.")
        code = 1
    if args.report:
        with open(args.report, "w", encoding="utf-8") as f:
            f.write("\n".join(report) + "\n")
    print("\n".join(report))
    return code


def pull_text(look_id, name, args, sha, said, shots):
    """The pull request's words: everything a maintainer has to look at, as the file has it."""
    def block(lines, most=300):
        more = [f"... and {len(lines) - most} more: open the file before merging"] if len(lines) > most else []
        # Inside a block nothing is a link or a mention; the marks that would end it are taken out.
        return "```text\n" + "\n".join(line.replace("`", "'")[:160] for line in lines[:most] + more) + "\n```\n"
    run = os.environ.get("RUN_URL")
    return (
        f"Adds **{name}** as `looks/{look_id}/`, from #{args.issue}.\n\n"
        "Before merging, read its words and look at its pictures: original or properly licensed art only, nothing from commercial games, family-friendly.\n\n"
        "**Names and words**\n" + block(said) + "\n**Pictures**\n" + block(shots)
        + (f"\nThe pictures themselves are in `pictures/` of the artifact of [this run]({run}).\n" if run else "")
        + f"\nsha256: `{sha}`\n\nEditing the issue changes nothing here. To check it again, put the label **check again** on it.\n\nCloses #{args.issue}.\n"
    )


def take(args):
    """Copies the one look in FROM (made by `intake` in a job that can't write) to looks/, by name: nothing else in it is touched."""
    found = sorted(os.listdir(args.source)) if os.path.isdir(args.source) else []
    if len(found) != 1 or not ID.fullmatch(found[0]):
        print("not one look")
        return 1
    look_id = found[0]
    folder, to = os.path.join(args.source, look_id), os.path.join(LOOKS, look_id)
    names = sorted(os.listdir(folder))
    previews = [n for n in names if re.fullmatch(r"preview\." + IMAGE, n)]
    whole = len(names) == 3 and len(previews) == 1 and set(names) == {"meta.json", f"{look_id}.tandem", previews[0]}
    if not whole or os.path.exists(to) or any(os.path.islink(p) or not os.path.isfile(p) or os.path.getsize(p) > MAX_FILE for p in [os.path.join(folder, n) for n in names]):
        print("not a look's three files")
        return 1
    os.makedirs(to)
    for n in names:
        with open(os.path.join(folder, n), "rb") as a, open(os.path.join(to, n), "wb") as b:
            b.write(a.read())
    write_outputs(id=look_id)
    return 0


def looked(args):
    """After a merge: the look is, to the byte, the file its pull request named when a maintainer read it."""
    said = re.findall(r"sha256: `([0-9a-f]{64})`", open(args.pull, encoding="utf-8").read())
    path = os.path.join(LOOKS, args.look, f"{args.look}.tandem")
    if not ID.fullmatch(args.look) or not os.path.isfile(path) or sha256(open(path, "rb").read()) not in said:
        print(f"FAIL {shown(args.look)}: it isn't the file its pull request names")
        return 1
    return 0


def write_outputs(**values):
    out = os.environ.get("GITHUB_OUTPUT")
    if not out:
        return
    with open(out, "a", encoding="utf-8") as f:
        for k, v in values.items():
            f.write(f"{k}={str(v).replace(chr(10), ' ')}\n")


def looks():
    for look_id in sorted(os.listdir(LOOKS)) if os.path.isdir(LOOKS) else []:
        folder = os.path.join(LOOKS, look_id)
        if os.path.isdir(folder):
            yield look_id, folder


def check_all(_args):
    bad = 0
    for look_id, folder in looks():
        try:
            if not ID.fullmatch(look_id):
                raise Bad("the folder name must be lowercase letters, digits and dashes")
            meta = json.load(open(os.path.join(folder, "meta.json"), encoding="utf-8"))
            if meta.get("id") != look_id:
                raise Bad("meta.json's id isn't the folder's name")
            data = open(os.path.join(folder, f"{look_id}.tandem"), "rb").read()
            manifest, files = check(data)
            if meta.get("sha256") != sha256(data) or (meta.get("holds") or []) != manifest["holds"]:
                raise Bad("meta.json says something else than the file")
            previews = [n for n in os.listdir(folder) if n.startswith("preview.")]
            if len(previews) != 1:
                raise Bad("needs exactly one preview picture")
            p = open(os.path.join(folder, previews[0]), "rb").read()
            size = image_size(p)
            if len(p) > MAX_PREVIEW or not size or not matches(size[0], previews[0]) or size[1] > 2048 or size[2] > 2048:
                raise Bad("the preview isn't a picture under 1 MB and 2048 pixels")
            if p not in [b for n, b in files.items() if n.startswith("preview.")]:
                raise Bad("the preview isn't the one in the file")
            extra = set(os.listdir(folder)) - {"meta.json", f"{look_id}.tandem", previews[0]}
            if extra:
                raise Bad(f"unexpected files: {sorted(extra)}")
            print(f"ok   {look_id}")
        except (Bad, OSError, ValueError) as e:
            print(f"FAIL {look_id}: {e}")
            bad += 1
    return 1 if bad else 0


def index(_args):
    entries = []
    for look_id, folder in looks():
        meta = json.load(open(os.path.join(folder, "meta.json"), encoding="utf-8"))
        data = open(os.path.join(folder, f"{look_id}.tandem"), "rb").read()
        preview = next(n for n in sorted(os.listdir(folder)) if n.startswith("preview."))
        entry = {
            "id": look_id,
            "name": clean(meta.get("name"), 60),
            "author": clean(meta.get("author"), 40),
            "description": clean(meta.get("description"), 300),
            "version": int(meta.get("version", 1)),
            "preview": f"looks/{look_id}/{preview}",
            "file": f"looks/{look_id}/{look_id}.tandem",
            "sha256": sha256(data),
            "size": len(data),
            "tags": [t for t in meta.get("tags", []) if TAG.fullmatch(str(t))][:8],
            "license": meta.get("license", ""),
            "added": meta.get("added", ""),
        }
        holds = [h for h in meta.get("holds", []) if h in HOLDS]
        if holds:
            entry["holds"] = holds
        entries.append(entry)
    entries.sort(key=lambda e: (e["added"], e["id"]), reverse=True)
    with open(INDEX, "w", encoding="utf-8") as f:
        json.dump({"format": "tandem-gallery", "version": 1, "looks": entries}, f, ensure_ascii=False, indent=2)
        f.write("\n")
    print(f"index.json: {len(entries)} looks")
    return 0


def main():
    p = argparse.ArgumentParser()
    sub = p.add_subparsers(dest="cmd", required=True)
    c = sub.add_parser("check")
    c.add_argument("file")
    sub.add_parser("check-all")
    i = sub.add_parser("intake")
    i.add_argument("--body", required=True)
    i.add_argument("--issue", type=int, required=True)
    i.add_argument("--submitter", required=True)
    i.add_argument("--report")
    i.add_argument("--pull", help="where to write the pull request's words")
    i.add_argument("--out", help="write looks/<id>/ here instead of the repository, and its pictures beside it")
    t = sub.add_parser("take")
    t.add_argument("source")
    m = sub.add_parser("looked")
    m.add_argument("--pull", required=True)
    m.add_argument("--look", required=True)
    sub.add_parser("index")
    args = p.parse_args()
    if args.cmd == "check":
        try:
            m, files = check(open(args.file, "rb").read())
            print(f"ok: {m.get('name', '')!r}, {len(files)} files")
            return 0
        except Bad as e:
            print(f"not ok: {e}")
            return 1
    return {"check-all": check_all, "intake": intake, "index": index, "take": take, "looked": looked}[args.cmd](args)


if __name__ == "__main__":
    sys.exit(main())
