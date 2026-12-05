"""Rebuild the portable runtime libraries from the Maven-packaged application."""
import hashlib
from pathlib import Path
import zipfile

ROOT=Path(__file__).resolve().parents[1]
def main():
    dest=ROOT / "distribution/runtime-libs.zip"
    dest.parent.mkdir(exist_ok=True)
    with zipfile.ZipFile(ROOT / "target/voiceguard-1.0.0.jar") as app, zipfile.ZipFile(dest,"w") as libs:
        for entry in sorted(app.namelist()):
            if entry.startswith("BOOT-INF/lib/") and entry.endswith(".jar"):
                info=zipfile.ZipInfo(Path(entry).name,(2026,1,1,0,0,0))
                libs.writestr(info,app.read(entry))
    digest=hashlib.sha256(dest.read_bytes()).hexdigest()
    dest.with_suffix(".sha256").write_text(digest+"  "+dest.name+"\n", encoding="ascii")
    print(f"{dest.stat().st_size:,} bytes, SHA-256 {digest}")
if __name__=="__main__":
    main()

