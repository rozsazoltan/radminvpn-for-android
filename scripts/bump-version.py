#!/usr/bin/env python3
"""Write the next CalVer version and Android version code."""

import argparse
import datetime as dt
import pathlib
import re
import sys

VERSION_NAME = re.compile(r'versionName = "(\d{4})\.(\d{1,2})\.(\d{1,3})"')
VERSION_CODE = re.compile(r"versionCode = \d+")
CALVER = re.compile(r"(\d{4})\.(\d{1,2})\.(\d{1,3})")


def next_version(current: str, today: dt.date) -> tuple[str, int]:
    match = CALVER.fullmatch(current)
    if match is None:
        raise ValueError(f"versionName is not CalVer: {current}")
    year, month, patch = (int(part) for part in match.groups())
    current_month = (year, month)
    release_month = (today.year, today.month)
    if release_month < current_month:
        raise ValueError(f"version {current} is newer than {today.isoformat()}")
    patch = patch + 1 if release_month == current_month else 0
    if patch > 999:
        raise ValueError("patch exceeds 999 releases in one month")
    version = f"{today.year}.{today.month}.{patch}"
    code = today.year * 100_000 + today.month * 1_000 + patch
    return version, code


def main() -> int:
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--file", type=pathlib.Path, default=pathlib.Path("app/build.gradle.kts"))
    parser.add_argument("--date", type=dt.date.fromisoformat, help="release date (UTC by default)")
    args = parser.parse_args()
    today = args.date or dt.datetime.now(dt.timezone.utc).date()
    with args.file.open("r", encoding="utf-8", newline="") as file:
        text = file.read()
    names = VERSION_NAME.findall(text)
    if len(names) != 1:
        raise ValueError(f"expected one versionName in {args.file}")
    version, code = next_version(".".join(names[0]), today)
    text, code_count = VERSION_CODE.subn(f"versionCode = {code}", text)
    if code_count != 1:
        raise ValueError(f"expected one versionCode in {args.file}")
    text = VERSION_NAME.sub(f'versionName = "{version}"', text, count=1)
    with args.file.open("w", encoding="utf-8", newline="") as file:
        file.write(text)
    print(f"{version} {code}")
    return 0


if __name__ == "__main__":
    try:
        raise SystemExit(main())
    except (OSError, ValueError) as error:
        print(f"error: {error}", file=sys.stderr)
        raise SystemExit(1)
