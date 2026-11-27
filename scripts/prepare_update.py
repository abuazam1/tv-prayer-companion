import argparse
import hashlib
import json
import pathlib
import shutil

parser = argparse.ArgumentParser(description="Prepare an APK update for this repository")
parser.add_argument("apk", type=pathlib.Path)
parser.add_argument("version_code", type=int)
parser.add_argument("version_name")
args = parser.parse_args()
root = pathlib.Path(__file__).resolve().parent.parent
updates = root / "updates"
updates.mkdir(exist_ok=True)
name = f"companion-{args.version_code}.apk"
shutil.copy2(args.apk, updates / name)
metadata = {
    "versionCode": args.version_code,
    "versionName": args.version_name,
    "file": name,
    "sha256": hashlib.sha256((updates / name).read_bytes()).hexdigest(),
}
(updates / "latest.json").write_text(json.dumps(metadata, indent=2) + "\n", encoding="utf-8")
print(f"Prepared {name}; commit the APK and latest.json together.")
