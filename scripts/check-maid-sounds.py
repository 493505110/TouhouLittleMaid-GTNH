# MIT. Decode shipped audio and resolve the static sound registry; this does not replace a listening test.
import argparse
import concurrent.futures
import hashlib
import json
import pathlib
import shutil
import subprocess
import time


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--resources", type=pathlib.Path, default=pathlib.Path("src/main/resources"))
    parser.add_argument("--ffmpeg", default=shutil.which("ffmpeg"))
    parser.add_argument("--output", type=pathlib.Path, required=True)
    parser.add_argument("--jobs", type=int, default=4)
    args = parser.parse_args()
    if not args.ffmpeg:
        parser.error("ffmpeg is required for actual audio decoding")
    if not 1 <= args.jobs <= 16:
        parser.error("--jobs must be between 1 and 16")
    resources = args.resources.resolve(strict=True)
    assets = resources / "assets"
    namespace = "touhou_little_maid"
    base = assets / namespace
    registry_path = base / "sounds.json"
    registry = json.loads(registry_path.read_text(encoding="utf-8"))
    errors = []
    referenced = set()
    references = 0
    for event, definition in registry.items():
        for sound in definition.get("sounds", []):
            references += 1
            name = sound if isinstance(sound, str) else sound["name"]
            owner, path = name.split(":", 1) if ":" in name else (namespace, name)
            if isinstance(sound, dict) and sound.get("type") == "event":
                if owner != namespace or path not in registry:
                    errors.append({"event": event, "error": "unresolved sound event", "name": name})
                continue
            target = (assets / owner / "sounds" / (path + ".ogg")).resolve()
            if not target.is_relative_to(assets) or not target.is_file():
                errors.append({"event": event, "error": "missing or unsafe audio path", "name": name})
            else:
                referenced.add(target)
    files = sorted((base / "sounds").rglob("*.ogg"))
    if not files:
        errors.append({"error": "no shipped OGG files found"})
    started = time.monotonic()

    def decode(path):
        result = subprocess.run(
            [args.ffmpeg, "-nostdin", "-hide_banner", "-v", "error", "-xerror", "-i", str(path), "-f", "null", "-"],
            capture_output=True, text=True, encoding="utf-8", errors="replace", timeout=60,
        )
        return {
            "file": path.relative_to(resources).as_posix(),
            "sha256": hashlib.sha256(path.read_bytes()).hexdigest(),
            "bytes": path.stat().st_size,
            "decoded": result.returncode == 0,
            "error": result.stderr.strip() if result.returncode else "",
        }

    decoded = []
    with concurrent.futures.ThreadPoolExecutor(max_workers=args.jobs) as pool:
        pending = {pool.submit(decode, path): path for path in files}
        for future in concurrent.futures.as_completed(pending):
            try:
                entry = future.result()
                decoded.append(entry)
                if not entry["decoded"]:
                    errors.append(entry)
            except Exception as failure:
                errors.append({"file": str(pending[future]), "error": str(failure)})
    summary = {
        "passed": not errors,
        "events": len(registry),
        "sampleReferences": references,
        "uniqueReferencedFiles": len(referenced),
        "shippedFiles": len(files),
        "decodedFiles": sum(entry["decoded"] for entry in decoded),
        "elapsedSeconds": round(time.monotonic() - started, 3),
        "decoder": args.ffmpeg,
        "registrySha256": hashlib.sha256(registry_path.read_bytes()).hexdigest(),
        "listeningTest": "NOT_PERFORMED",
        "errors": errors,
        "files": sorted(decoded, key=lambda entry: entry["file"]),
    }
    args.output.parent.mkdir(parents=True, exist_ok=True)
    args.output.write_text(json.dumps(summary, ensure_ascii=False, indent=2) + "\n", encoding="utf-8")
    print(json.dumps({key: value for key, value in summary.items() if key != "files"}, ensure_ascii=False))
    return 0 if summary["passed"] else 1


if __name__ == "__main__":
    raise SystemExit(main())
