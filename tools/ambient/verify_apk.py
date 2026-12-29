"""Check the streaming catalog and ensure no Ambient media was packaged."""

import hashlib
import json
import re
import sys
from pathlib import Path
from zipfile import ZipFile

BASE = "https://zxnemprmiumfahvuzyux.supabase.co/storage/v1/object/public/akmusic-ambient/v1/"


def verify(path):
    with ZipFile(path) as apk:
        names = apk.namelist()
        leaks = [name for name in names if re.search(
            r"(?:/ambient_|/ambient/).*\.(?:ogg|opus|mp3|wav|mp4|webp)$", name, re.I
        )]
        if leaks:
            raise ValueError(f"Bundled Ambient media: {leaks[:5]}")
        manifests = {}
        size = 0
        for name in ("audio", "art", "graphics"):
            member = f"assets/ambient/{name}.json"
            data = apk.read(member)
            if data != Path("app/src/main", member).read_bytes():
                raise ValueError(f"Stale packaged manifest: {member}")
            size += apk.getinfo(member).compress_size
            manifests[name] = json.loads(data)
        if len(manifests["audio"]) != 250 or len(manifests["art"]) != 222:
            raise ValueError("Unexpected media catalog")
        for group in ("audio", "art"):
            for row in manifests[group]:
                identifier = row["id"]
                if group == "audio":
                    asset = f"audio/ambient_{identifier}.ogg"
                elif identifier.endswith("_motion"):
                    asset = f"motion/ambient_{identifier[:-7]}.mp4"
                else:
                    asset = f"art/ambient_{identifier}.webp"
                if row["downloadUrl"] != BASE + asset:
                    raise ValueError(f"Incorrect public URL for {identifier}")
        if not any(BASE.encode() in apk.read(name) for name in names if name.endswith(".dex")):
            raise ValueError("Compiled app does not reference the expected streaming host")
        print(f"{path.name} ({path.stat().st_size:,} bytes) has 250 streaming sounds, "
              f"{size:,} bytes of compressed manifests and no bundled Ambient media.")
    with path.open("rb") as stream:
        print("SHA-256", hashlib.file_digest(stream, "sha256").hexdigest())


if __name__ == "__main__":
    verify(Path(sys.argv[1]))
