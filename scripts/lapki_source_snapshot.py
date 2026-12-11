"""Make an immutable local source snapshot for a future signed Lapki APK."""
import argparse
import hashlib
import json
import re
import zipfile
from pathlib import Path

root = Path(__file__).resolve().parents[1]
p = argparse.ArgumentParser()
p.add_argument("version")
ns = p.parse_args()
version = ns.version
if not re.fullmatch(r"0\.1\.0-alpha\.\d+", version):
    raise SystemExit("Expected an exact Lapki alpha version")
build = (root / "fairy/build.gradle.kts").read_text(encoding="utf-8")
if not re.search(r'versionName\s*=\s*"' + re.escape(version) + '"', build):
    raise SystemExit("Source version does not match the snapshot name")
out = root / "delivery" / ("lapki-release-source-" + version)
out.mkdir(exist_ok=True)
archive = out / ("Lapki-Evy-" + version + "-source.zip")
manifest = archive.with_suffix(".manifest.json")
blocked = {".git", ".gradle", ".kotlin", ".idea", "build", "target", "delivery", "__pycache__",
           ".venv", "node_modules", "local.properties", "private.json", "state.json"}
private_ext = {".jks", ".keystore", ".p12", ".pfx", ".pem", ".key", ".apk", ".aab", ".idsig", ".dpapi"}
modules = ("fairy", "embedded-keyboard", "product-ui", "gradle", "scripts", "evabag")
explicit = ("settings.gradle.kts", "build.gradle.kts", "gradle.properties", "gradlew", "LICENSE", "FAIRY-KEYBOARD.md")
files = {root/item for item in explicit}
for mod in modules:
    for item in (root/mod).rglob("*"):
        rel = item.relative_to(root)
        if any(part in blocked or part.startswith(".env") for part in rel.parts):
            continue
        if item.is_file() and item.suffix.lower() not in private_ext:
            if not item.resolve().is_relative_to(root) or item.is_symlink():
                raise SystemExit("Unsafe linked input: " + rel.as_posix())
            files.add(item)
temporary = archive.with_suffix(".part")
if archive.exists() or manifest.exists():
    raise SystemExit("Existing snapshot is immutable")
entries = {}
with zipfile.ZipFile(temporary, "x", compression=zipfile.ZIP_DEFLATED, compresslevel=3) as z:
    for f in sorted(files):
        name = f.relative_to(root).as_posix()
        raw = f.read_bytes()
        entries[name] = hashlib.sha256(raw).hexdigest()
        z.writestr(name, raw)
    z.writestr("SOURCE-MANIFEST.json", json.dumps({"version": version, "files": entries}, indent=2))
with zipfile.ZipFile(temporary) as z:
    if z.testzip() is not None: raise SystemExit("ZIP validation failed")
    if not all(hashlib.sha256(z.read(name)).hexdigest() == digest for name,digest in entries.items()):
        raise SystemExit("Source checksum mismatch")
temporary.rename(archive)
with archive.open("rb") as f: digest=hashlib.file_digest(f,"sha256").hexdigest()
manifest.write_text(json.dumps({"version":version,"archive":archive.name,"bytes":archive.stat().st_size,
    "sha256":digest,"fileCount":len(entries)}, indent=2)+"\n",encoding="utf-8")
print(manifest.read_text(encoding="utf-8"))
