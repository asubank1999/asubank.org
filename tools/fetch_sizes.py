"""Write assets/app/sizes.json: {drive file id: bytes} for the files in materials.json.

Only response headers are read (HEAD), so nothing is downloaded. Folders, Google Docs
and private files have no size and are left out. Run again after adding materials:
already known ids are skipped.
"""
import collections
import json
import re
import sys
import time
import urllib.request
from concurrent.futures import ThreadPoolExecutor
from pathlib import Path

ROOT = Path(__file__).resolve().parent.parent
OUT = ROOT / "assets" / "app" / "sizes.json"
ID = re.compile(r"/file/d/([\w-]{20,})|[?&]id=([\w-]{20,})")


def load(path, default):
    try:
        return json.loads(path.read_text(encoding="utf-8"))
    except FileNotFoundError:
        return default


def size_of(target):
    url = "https://drive.usercontent.google.com/download?id=%s&export=download&confirm=t" % target
    for attempt in range(3):
        try:
            req = urllib.request.Request(url, method="HEAD", headers={"User-Agent": "unihub-sizes"})
            with urllib.request.urlopen(req, timeout=30) as r:
                kind = r.headers.get("Content-Type", "")
                n = r.headers.get("Content-Length")
                if "text/html" in kind or not n:
                    return 0, "no-size"
                return int(n), "ok"
        except urllib.error.HTTPError as e:
            if e.code != 429:
                return 0, "http %d" % e.code
            time.sleep(10 * (attempt + 1))
        except Exception as e:  # network hiccup: try again
            time.sleep(2)
            last = type(e).__name__
    return 0, "failed"


def main():
    items = load(ROOT / "assets" / "app" / "materials.json", {"items": []})["items"]
    drive_map = load(ROOT / "assets" / "app" / "drive-map.json", {})
    sizes = load(OUT, {})
    todo = {}
    for item in items:
        m = ID.search(item.get("u", ""))
        if not m or "/folders/" in item["u"] or "google.com" not in item["u"]:
            continue
        fid = m.group(1) or m.group(2)
        if fid in sizes:
            continue
        mapped = drive_map.get(fid)
        if mapped and len(mapped) > 1 and mapped[1] == "folder":
            continue
        todo[fid] = mapped[0] if mapped else fid
    if "--limit" in sys.argv:
        todo = dict(list(todo.items())[: int(sys.argv[sys.argv.index("--limit") + 1])])
    print("to check:", len(todo), flush=True)
    results = collections.Counter()
    with ThreadPoolExecutor(max_workers=6) as pool:
        for fid, (n, why) in zip(todo, pool.map(size_of, todo.values())):
            results[why] += 1
            if n:
                sizes[fid] = n
    OUT.write_bytes(json.dumps(sizes, separators=(",", ":"), sort_keys=True).encode())
    print("results:", dict(results), "known sizes:", len(sizes))


if __name__ == "__main__":
    main()
