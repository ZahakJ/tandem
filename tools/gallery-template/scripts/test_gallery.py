#!/usr/bin/env python3
"""Files and forms made to cause harm, against gallery.py: python3 scripts/test_gallery.py"""

import argparse
import contextlib
import io
import json
import os
import struct
import sys
import tempfile
import unittest
import zipfile

sys.dont_write_bytecode = True
sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
import gallery as g  # noqa: E402

BITS = b"\x2f" + ((639) | (359 << 14)).to_bytes(4, "little") + b"\7" * 21
CHUNK = b"WEBPVP8L" + len(BITS).to_bytes(4, "little") + BITS
PICTURE = b"RIFF" + len(CHUNK).to_bytes(4, "little") + CHUNK
LOOK = ("look.json", '{"format":"tandem-look","version":1,"name":"Dusk"}')
BASE = [LOOK, ("theme.json", '{"name":"Dusk"}'), ("preview.webp", PICTURE)]


def made(*entries):
    b = io.BytesIO()
    with zipfile.ZipFile(b, "w", zipfile.ZIP_DEFLATED) as z:
        for n, x in entries:
            z.writestr(n, x)
    return b.getvalue()


def bottom(**parts):
    return (".bottom.json", json.dumps({"format": "tandem-bottom", "version": 1, **parts}))


def moved(z, by):
    """A zip's list with every place in it put [by] bytes further."""
    z = bytearray(z)
    at = struct.unpack("<I", z[-6:-2])[0]
    z[-6:-2] = struct.pack("<I", at + by)
    while at < len(z) - 22:
        z[at + 42:at + 46] = struct.pack("<I", struct.unpack("<I", z[at + 42:at + 46])[0] + by)
        at += 46 + sum(struct.unpack("<HHH", z[at + 28:at + 34]))
    return bytes(z)


class Gallery(unittest.TestCase):
    def setUp(self):
        self.tmp = tempfile.TemporaryDirectory()
        self.addCleanup(self.tmp.cleanup)
        g.LOOKS = os.path.join(self.tmp.name, "repo", "looks")

    def refused(self, data, what=""):
        with self.assertRaises(g.Bad, msg=what) as e:
            g.check(data)
        return str(e.exception)

    def test_one_zip_and_nothing_else(self):
        a, b = made(*BASE, bottom(pieces={"a": {"name": "hidden"}})), made(*BASE, bottom(pieces={"a": {"name": "nice"}}))
        g.check(a)
        self.refused(a + b, "two zips")
        self.refused(a + moved(b, len(a)), "two zips, places right")
        self.refused(b"\0" * 9 + moved(b, 9), "something first")
        self.refused(b + b"more", "something after")
        self.refused(b[:-2] + b"\4\0note", "a remark")
        at = struct.unpack("<I", b[-6:-2])[0]
        self.refused(b[:at] + b"\0" * 12 + b[at:-6] + struct.pack("<I", at + 12) + b[-2:], "something between")
        fewer = bytearray(b)
        fewer[-14] -= 1
        fewer[-12] -= 1
        self.refused(bytes(fewer), "one not listed")
        for n in range(0, len(b), 7):
            self.refused(b[:n], "cut short")

    def test_folders_hold_nothing(self):
        g.check(made(*BASE, ("wallpapers/", "")))
        self.refused(made(*BASE, ("x/", b"\0" * (64 << 20))), "a full folder")
        self.refused(made(*BASE, *[(f"f{i}/", "") for i in range(1300)]), "folders without end")

    def test_a_file_that_is_not_the_size_it_says(self):
        z = bytearray(made(*BASE[:1], ("theme.json", b" " * (200 << 10) + b"{}"), BASE[2]))
        at = struct.unpack("<I", z[-6:-2])[0]
        second = at + 46 + sum(struct.unpack("<HHH", z[at + 28:at + 34]))
        place = struct.unpack("<I", z[second + 42:second + 46])[0]
        z[second + 24:second + 28] = z[place + 22:place + 26] = struct.pack("<I", 2)
        self.refused(bytes(z))

    def test_what_it_holds_comes_from_what_is_in_it(self):
        def holds(*more, says="bottom-piece"):
            return g.check(made(("look.json", json.dumps({"format": "tandem-look", "version": 1, "holds": [says]})), *BASE[1:], *more))[0]["holds"]
        self.assertEqual(["bottom-setup"], holds(bottom(pages=[{"pieces": []}])))
        self.assertEqual(["bottom-theme"], holds(bottom(look={"theme": "tandem/oled"})))
        self.assertEqual(["bottom-piece"], holds(bottom(pieces={"a": {}}), says="bottom-setup"))
        self.assertEqual(["bottom-move"], holds(bottom(moves={"a": {}})))
        self.assertEqual([], g.check(made(*BASE))[0]["holds"])
        self.refused(made(*BASE, (".bottom.json", '{"format":"nonsense","pages":[{}]}')))
        self.refused(made(*BASE[:1], ("theme.json", '{"x":NaN}'), BASE[2]))

    def test_the_layouts_of_the_tools_go_with_a_look(self):
        tools = {"format": "tandem-tools", "version": 1, "playNext": {"layout": "tandem/list", "lengths": "short", "reasons": False}}
        look = ("look.json", '{"format":"tandem-look","version":1,"name":"Dusk","holds":["tools"]}')
        for name in (".tools.json", "tools.json"):
            manifest, files = g.check(made(look, *BASE[1:], (name, json.dumps(tools))))
            self.assertEqual(["tools"], manifest["holds"])
            self.assertIn("tool: playNext layout tandem/list", g.words(files, manifest))
            with zipfile.ZipFile(io.BytesIO(g.repack(files, manifest))) as z:
                self.assertEqual(tools, json.loads(z.read(".tools.json")))
                self.assertEqual(["tools"], json.loads(z.read("look.json"))["holds"])
        self.assertEqual([], g.check(made(look, *BASE[1:]))[0]["holds"])
        self.refused(made(*BASE, (".tools.json", json.dumps(tools)), ("tools.json", json.dumps(tools))), "twice")
        self.refused(made(*BASE, (".tools.json", json.dumps({**tools, "playNext": {"layout": "call me on friday"}}))), "tools.json")
        self.refused(made(*BASE, (".tools.json", json.dumps({**tools, "mine": ["a"]}))), "tools.json")
        self.refused(made(*BASE, (".tools.json", '{"format":"other"}')), "tools.json")
        self.refused(made(*BASE, (".tools.json", json.dumps(tools)), bottom(pages=[{"pieces": []}])), "tools.json")

    def test_names_out_of_a_file_are_not_repeated(self):
        said = self.refused(made(*BASE, ("a` @someone [click](https://evil.example) `\n# x", "x")))
        for c in "@[]()#<>*\n":
            self.assertNotIn(c, said)
        self.assertEqual("x Closes 1 someone GH 2 evil.example", g.quiet("x** Closes #1\n@someone GH-2 <https://evil.example>").replace("https", ""))

    def intake(self, name, data):
        g.download = lambda _url: data
        out = os.path.join(self.tmp.name, "out")
        os.makedirs(out)
        body = os.path.join(self.tmp.name, "body")
        with open(body, "w", encoding="utf-8") as f:
            f.write(f"### Look name\n\n{name}\n\n### The look file\n\nhttps://github.com/user-attachments/files/1/x.zip\n\n### License\n\nCC0 1.0\n\n### Rules\n\n- [x] a\n")
        pull, report = os.path.join(out, "pull.md"), os.path.join(out, "report.md")
        with contextlib.redirect_stdout(io.StringIO()):
            code = g.intake(argparse.Namespace(body=body, issue=7, submitter="fern", report=report, pull=pull, out=out))
        return code, out, open(report, encoding="utf-8").read(), open(pull, encoding="utf-8").read() if os.path.exists(pull) else ""

    def test_a_submission_from_the_form_to_the_index(self):
        spare = json.dumps({"format": "tandem-look", "version": 1, "name": "Dusk", "holds": ["bottom-setup"], "x": "tucked away here"})
        data = made(("look.json", spare), *BASE[1:], ("__MACOSX/x", "left out"), bottom(
            pages=[{"name": "Race page"}], moves={"m": {"name": "Hop"}}, pieces={"a": {"name": "Laps", "parts": [{"type": "words", "lines": ["go ``` @fern"]}, {"label": "Load"}]}},
        ), ("bottom/pictures/.1.webp", PICTURE))
        code, out, report, pull = self.intake("x** Closes #1 @someone **", data)
        self.assertEqual(0, code)
        self.assertNotIn("@", report)
        for w in ("page: Race page", "piece: Laps", "words: go " + "'" * 3 + " @fern", "label: Load", "move: Hop", "other: tucked away here", "bottom/pictures/1.webp, 640×360", "preview.webp, 640×360"):
            self.assertIn(w, pull)
        # No mark of the file's own ends the block its words are in.
        self.assertEqual(4, pull.count("```"))
        self.assertIn("Adds **x Closes 1 someone**", pull)
        self.assertTrue(os.path.isfile(os.path.join(out, "pictures/bottom/pictures/1.webp")))
        self.assertFalse(os.path.exists(g.LOOKS), "nothing in the repository yet")

        # What is stored was written here: none of the clutter, and the same to everyone who opens it.
        look = os.listdir(os.path.join(out, "looks"))[0]
        stored = open(os.path.join(out, "looks", look, f"{look}.tandem"), "rb").read()
        self.assertNotEqual(data, stored)
        self.assertEqual(["look.json", "theme.json", ".bottom.json", "bottom/pictures/.1.webp", "preview.webp"], zipfile.ZipFile(io.BytesIO(stored)).namelist())
        self.assertIn(g.sha256(stored), pull)

        quiet = contextlib.redirect_stdout(io.StringIO())
        with quiet:
            self.assertEqual(0, g.take(argparse.Namespace(source=os.path.join(out, "looks"))))
            self.assertEqual(0, g.check_all(None))
            self.assertEqual(0, g.looked(argparse.Namespace(pull=os.path.join(out, "pull.md"), look=look)))
            self.assertEqual(1, g.take(argparse.Namespace(source=os.path.join(out, "looks"))), "never over one that is there")
            # Changed after it was looked at: another good file in its place, even with its own sha256 beside it.
            path = os.path.join(g.LOOKS, look)
            other = g.repack(*reversed(g.check(made(*BASE, bottom(pages=[{"name": "Other"}])))))
            with open(os.path.join(path, f"{look}.tandem"), "wb") as f:
                f.write(other)
            self.assertEqual(1, g.check_all(None))
            meta = json.load(open(os.path.join(path, "meta.json"), encoding="utf-8"))
            with open(os.path.join(path, "meta.json"), "w", encoding="utf-8") as f:
                json.dump({**meta, "sha256": g.sha256(other)}, f)
            self.assertEqual(0, g.check_all(None))
            self.assertEqual(1, g.looked(argparse.Namespace(pull=os.path.join(out, "pull.md"), look=look)))

    def test_only_a_looks_three_files_are_taken(self):
        code, out, _, _ = self.intake("Dusk", made(*BASE))
        self.assertEqual(0, code)
        source = os.path.join(out, "looks")
        extra = os.path.join(source, "dusk", "run.sh")
        open(extra, "w").close()
        with contextlib.redirect_stdout(io.StringIO()):
            self.assertEqual(1, g.take(argparse.Namespace(source=source)))
            os.remove(extra)
            os.rename(os.path.join(source, "dusk"), os.path.join(source, "..x"))
            self.assertEqual(1, g.take(argparse.Namespace(source=source)))
        self.assertFalse(os.path.exists(g.LOOKS))


if __name__ == "__main__":
    unittest.main(warnings="ignore")
