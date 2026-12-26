#!/usr/bin/env python3
"""Finds java.* calls in a built APK that the oldest Android Tandem supports doesn't have.

Such a call compiles and passes every test on a computer, then crashes on the device (InputStream.readNBytes came with
Android 13, say). Run: python3 tools/api-check.py app/build/outputs/apk/debug/app-debug.apk

Reads the SDK's own list of what came when (platforms/*/data/api-versions.xml) and its dexdump, from ANDROID_HOME. Only
calls from Tandem's own classes count: libraries ask for the version first. --all shows theirs too, and is the one for a
release APK, where class names may be shortened. android.* calls are left to the eye: many are asked for behind a check.
"""
import os, pathlib, re, subprocess, sys, tempfile, zipfile
import xml.etree.ElementTree as ET

OWN = "Lio/github/zahakj/tandem/"
CALL = re.compile(r"invoke-\S+ \{[^}]*\}, L(javax?/[^;]+);\.([^:]+):(\S+)")


def newest(paths):
    paths = sorted(paths, key=lambda p: [int(n) for n in re.findall(r"\d+", str(p.relative_to(sdk)))])
    return paths[-1] if paths else sys.exit(f"api-check: ANDROID_HOME ({sdk}) lacks a platform or build-tools")


def read_versions(path):
    """Each class: when it came, what it extends, when each method came."""
    out = {}
    for c in ET.parse(path).getroot().iter("class"):
        since = lambda e, d: int(float(e.get("since", d)))
        own = since(c, "1")
        out[c.get("name")] = (own, [e.get("name") for e in c if e.tag in ("extends", "implements")], {e.get("name"): since(e, str(own)) for e in c if e.tag == "method"})
    return out


def came(cls, method, seen=()):
    """The first Android with [method] on [cls] or on anything it extends; None when the list doesn't know it."""
    if cls not in versions or cls in seen:
        return None
    since, above, methods = versions[cls]
    found = [max(methods[method], since)] if method in methods else []
    found += [v for v in (came(p, method, seen + (cls,)) for p in above) if v is not None]
    return min(found) if found else None


args = [a for a in sys.argv[1:] if a != "--all"]
everyone = "--all" in sys.argv
if len(args) != 1:
    sys.exit(__doc__)
sdk = pathlib.Path(os.environ.get("ANDROID_HOME") or sys.exit("api-check: ANDROID_HOME isn't set"))
versions = read_versions(newest(sdk.glob("platforms/*/data/api-versions.xml")))
dexdump = newest(sdk.glob("build-tools/*/dexdump"))
gradle = (pathlib.Path(__file__).parent.parent / "app/build.gradle.kts").read_text()
oldest = int(re.search(r"minSdk\s*=\s*(\d+)", gradle).group(1))

calls, late = 0, {}
with tempfile.TemporaryDirectory() as tmp, zipfile.ZipFile(args[0]) as apk:
    for name in [n for n in apk.namelist() if re.fullmatch(r"classes\d*\.dex", n)]:
        caller = ""
        with subprocess.Popen([dexdump, "-d", apk.extract(name, tmp)], stdout=subprocess.PIPE, text=True, errors="replace") as p:
            for line in p.stdout:
                if line.startswith("  Class descriptor"):
                    caller = line.split("'")[1]
                elif (everyone or caller.startswith(OWN)) and (m := CALL.search(line)):
                    calls += 1
                    since = came(m[1], m[2] + m[3])
                    if since and since > oldest:
                        late.setdefault((since, f"{m[1]}.{m[2]}{m[3]}"), set()).add(caller)
        if p.returncode:
            sys.exit(f"api-check: dexdump failed on {name}")

# Nothing found because nothing was read is no pass.
if calls == 0:
    sys.exit("api-check: no java.* calls found at all; is this Tandem's APK?")
for (since, call), callers in sorted(late.items()):
    print(f"{call} needs API {since}, Tandem runs from {oldest}: {', '.join(sorted(callers)[:4])}")
print(f"api-check: {calls} calls, {len(late)} too new")
sys.exit(1 if late else 0)
