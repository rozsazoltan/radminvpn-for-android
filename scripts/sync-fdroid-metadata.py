#!/usr/bin/env python3
"""Sync the F-Droid metadata draft with a release version."""
import pathlib
import re
import sys

METADATA = pathlib.Path(__file__).resolve().parent.parent / "fdroid" / "metadata" / "com.rozsazoltan.radminvpn.yml"
VERSION_RE = re.compile(r"\d+\.\d+\.\d+")
CODE_RE = re.compile(r"\d+")


def replace(pattern: str, replacement: str, text: str) -> str:
    updated, count = re.subn(pattern, lambda _: replacement, text, count=1, flags=re.MULTILINE)
    if count != 1:
        raise SystemExit(f"metadata pattern not found: {pattern}")
    return updated


def main() -> None:
    if len(sys.argv) != 3:
        raise SystemExit("usage: sync-fdroid-metadata.py VERSION VERSION_CODE")
    version, code = sys.argv[1], sys.argv[2]
    if not VERSION_RE.fullmatch(version):
        raise SystemExit(f"invalid version: {version}")
    if not CODE_RE.fullmatch(code):
        raise SystemExit(f"invalid version code: {code}")
    text = METADATA.read_text(encoding="utf-8")
    text = replace(r"^  - versionName: '[^']+'$", f"  - versionName: '{version}'", text)
    text = replace(r"^    versionCode: \d+$", f"    versionCode: {code}", text)
    text = replace(r"^    commit: v\S+$", f"    commit: v{version}", text)
    text = replace(r"^CurrentVersion: '[^']+'$", f"CurrentVersion: '{version}'", text)
    text = replace(r"^CurrentVersionCode: \d+$", f"CurrentVersionCode: {code}", text)
    METADATA.write_text(text, encoding="utf-8")


if __name__ == "__main__":
    main()
