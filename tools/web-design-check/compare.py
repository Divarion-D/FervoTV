#!/usr/bin/env python3
"""Compare the original site's runtime files with an unpacked web-ui directory."""

import argparse
import hashlib
import json
from pathlib import Path


ENTRYPOINTS = ("index.html", "styles.css", "app.js", "playback.js", "demo-data.js")
MANIFEST = Path(__file__).with_name("evidence") / "2026-12-12" / "resources.json"


def inventory(root):
    root = Path(root).resolve()
    if not root.is_dir():
        raise ValueError(f"Site directory does not exist: {root}")
    for name in ENTRYPOINTS:
        if not (root / name).is_file():
            raise ValueError(f"Required entrypoint is missing: {root / name}")
    assets = root / "assets"
    if not assets.is_dir() or not any(p.is_file() for p in assets.rglob("*")):
        raise ValueError(f"Assets directory is empty or missing: {assets}")
    paths = [root / name for name in ENTRYPOINTS]
    paths += [p for p in assets.rglob("*") if p.is_file()]
    result = {}
    for path in sorted(paths):
        if not path.resolve().is_relative_to(root):
            raise ValueError(f"Resource points outside the site: {path}")
        data = path.read_bytes()
        result[path.relative_to(root).as_posix()] = {
            "bytes": len(data), "sha256": hashlib.sha256(data).hexdigest()
        }
    return result


def compare(original, packaged):
    # Inventory the original first: two incomplete directories must never pass.
    reference = inventory(original)
    manifest = json.loads(MANIFEST.read_text(encoding="utf-8"))
    expected = manifest.get("reference") if isinstance(manifest, dict) else None
    if not isinstance(expected, dict) or not expected:
        raise ValueError("Pinned resource manifest is empty or invalid")
    if reference != expected:
        return {"status": "not_checked", "reason": "Original differs from pinned resource manifest",
                "original_missing": sorted(expected.keys() - reference.keys()),
                "original_changed": sorted(name for name in expected.keys() & reference.keys()
                                           if expected[name] != reference[name]),
                "original_extra": sorted(reference.keys() - expected.keys()), "reference": reference}
    target = Path(packaged).resolve()
    if not target.is_dir():
        return {"status": "not_checked", "reason": f"Package directory is missing: {target}",
                "reference": reference}
    actual = {}
    for name in reference:
        path = target / name
        if path.is_file():
            if not path.resolve().is_relative_to(target):
                raise ValueError(f"Resource points outside the package: {path}")
            data = path.read_bytes()
            actual[name] = {"bytes": len(data), "sha256": hashlib.sha256(data).hexdigest()}
    missing = sorted(reference.keys() - actual.keys())
    changed = sorted(name for name in actual if reference[name] != actual[name])
    return {"status": "different" if missing or changed else "equal",
            "missing": missing, "changed": changed, "reference": reference}


def main(argv=None):
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("original", type=Path)
    parser.add_argument("packaged", type=Path)
    args = parser.parse_args(argv)
    try:
        result = compare(args.original, args.packaged)
    except (OSError, ValueError) as error:
        result = {"status": "not_checked", "reason": str(error)}
    print(json.dumps(result, ensure_ascii=False, indent=2))
    return {"equal": 0, "different": 1, "not_checked": 2}[result["status"]]


if __name__ == "__main__":
    raise SystemExit(main())
