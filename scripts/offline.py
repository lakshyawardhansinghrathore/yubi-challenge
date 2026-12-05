"""Compile project sources and run sample audits offline using a verified dependency bundle."""
import hashlib
import os
from pathlib import Path
import shutil
import subprocess
import tempfile
import time
import zipfile

ROOT = Path(__file__).resolve().parents[1]
BUNDLE = ROOT / "distribution/runtime-libs.zip"

def binary(name):
    home = os.environ.get("JAVA_HOME")
    return str(Path(home) / "bin" / name) if home else name

def main():
    started = time.monotonic()
    expected = BUNDLE.with_suffix(".sha256").read_text().split()[0]
    digest = hashlib.sha256()
    with BUNDLE.open("rb") as archive:
        for chunk in iter(lambda: archive.read(1024 * 1024), b""):
            digest.update(chunk)
    actual = digest.hexdigest()
    if actual != expected:
        raise SystemExit("Runtime library checksum mismatch")
    target = ROOT / "target"
    target.mkdir(exist_ok=True)
    with tempfile.TemporaryDirectory(dir=target) as directory:
        work = Path(directory)
        libs = work / "lib"
        libs.mkdir()
        with zipfile.ZipFile(BUNDLE) as archive:
            for jar in archive.infolist():
                if Path(jar.filename).name != jar.filename or not jar.filename.endswith(".jar"):
                    raise SystemExit("Unexpected library entry")
                with archive.open(jar) as source, (libs/jar.filename).open("wb") as dest:
                    shutil.copyfileobj(source,dest)
        classes = work / "classes"
        shutil.copytree(ROOT / "src/main/resources", classes)
        files = sorted((ROOT / "src/main/java").rglob("*.java"))
        # Use javac's argument file so Windows command-line length and spaces are safe.
        sources = work / "sources.txt"
        sources.write_text("\n".join('"'+f.as_posix()+'"' for f in files),encoding="utf-8")
        subprocess.run([binary("javac"),"--release","21","-parameters","-encoding","UTF-8","-classpath",
                        str(libs/"*"),"-d",str(classes),"@"+str(sources)],check=True,cwd=ROOT)
        subprocess.run([binary("java"),"-cp",os.pathsep.join([str(classes),str(libs/"*")]),
                        "dev.voiceguard.VoiceGuard","--voiceguard.evaluate=true",
                        "--spring.main.web-application-type=none","--spring.datasource.url=jdbc:h2:mem:evaluation"],
                       check=True,cwd=ROOT)
    seconds=time.monotonic()-started
    print(f"Offline source build and persisted sample evaluation completed in {seconds:.2f} s")
    if seconds>180:
        raise SystemExit("Three-minute assessment budget exceeded.")

if __name__ == "__main__":
    main()

