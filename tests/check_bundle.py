"""Compare the shipped offline runtime with a fresh Maven package using only stdlib."""
import hashlib
from pathlib import Path
from zipfile import ZipFile

ROOT = Path(__file__).resolve().parents[1]
def digests(archive, prefix):
    found = {}
    for name in archive.namelist():
        if name.startswith(prefix) and name.endswith(".jar"):
            lib = name[len(prefix):]
            if "/" in lib or lib in found:
                raise ValueError("Invalid library entry " + name)
            found[lib] = hashlib.sha256(archive.read(name)).hexdigest()
    return found

def main():
    with ZipFile(ROOT / "target/voiceguard-1.0.0.jar") as app:
        expected = digests(app, "BOOT-INF/lib/")
    with ZipFile(ROOT / "distribution/runtime-libs.zip") as bundle:
        actual = digests(bundle, "")
    if not expected or actual != expected:
        raise SystemExit("Maven and offline dependency sets or bytes differ")
    print(f"{len(actual)} runtime libraries match Maven packaging byte-for-byte")

if __name__ == "__main__":
    main()
