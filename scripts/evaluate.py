"""Build the jar, execute tests and audit the bundled examples. Python 3.8+, standard library."""
from pathlib import Path
import argparse
import os
import shutil
import subprocess
import time

ROOT = Path(__file__).resolve().parents[1]

def main():
    parser = argparse.ArgumentParser()
    parser.add_argument("--offline", action="store_true", help="require a populated Maven repository")
    args = parser.parse_args()
    command = "mvn.cmd" if os.name == "nt" else "mvn"
    local = ROOT / ".local-tools" / "apache-maven-3.9.9" / "bin" / command
    maven = str(local) if local.is_file() else shutil.which(command)
    if not maven:
        raise SystemExit("Install Maven 3.9.9 and Java 21, then run again.")
    options = ["-B", "-ntp"]
    cache = ROOT / ".local-tools" / "repository"
    if cache.is_dir():
        options.append("-Dmaven.repo.local=" + str(cache))
    if args.offline:
        options.append("-o")
    start = time.monotonic()
    subprocess.run([maven, *options, "package"], cwd=ROOT, check=True)
    java_home = os.environ.get("JAVA_HOME")
    java = str(Path(java_home) / "bin" / "java") if java_home else "java"
    subprocess.run([java, "-jar", "target/voiceguard-1.0.0.jar",
                    "--spring.main.web-application-type=none", "--spring.datasource.url=jdbc:h2:mem:evaluation",
                    "--voiceguard.evaluate=true"], cwd=ROOT, check=True)
    elapsed = time.monotonic() - start
    print(f"Build, tests and sample evaluation completed in {elapsed:.2f} s", flush=True)
    if elapsed > 180:
        raise SystemExit("Three-minute assessment budget exceeded.")

if __name__ == "__main__":
    main()

