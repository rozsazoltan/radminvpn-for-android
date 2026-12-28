#!/usr/bin/env python3
"""Write the next CalVer version and Android version code."""

import argparse
import datetime as dt
import pathlib
import re
import sys

VERSION_NAME = re.compile(r'versionName = "([^"]+)"')
VERSION_CODE = re.compile(r"versionCode = (\d+)")
CALVER = re.compile(r"(\d{4})\.(\d{1,2})\.(\d{1,3})(?:-([1-9]\d{0,8}))?")


def next_version(current: str, today: dt.date, prerelease: bool = False) -> tuple[str, int]:
    match = CALVER.fullmatch(current)
    if match is None:
        raise ValueError(f"versionName is not CalVer: {current}")
    year, month, patch, preview = map(int, match.groups("0"))
    current_month = (year, month)
    release_month = (today.year, today.month)
    if release_month < current_month:
        raise ValueError(f"version {current} is newer than {today.isoformat()}")
    if release_month != current_month:
        patch = preview = 0
    elif not preview:
        patch += 1
    if patch > 999:
        raise ValueError("patch exceeds 999 releases in one month")
    version = f"{today.year}.{today.month}.{patch}"
    if prerelease:
        if preview == 999_999_999:
            raise ValueError("prerelease number exhausted")
        version += f"-{preview + 1}"
    code = today.year * 100_000 + today.month * 1_000 + patch
    return version, code


def main() -> int:
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--prerelease", action="store_true")
    parser.add_argument("--file", type=pathlib.Path, default=pathlib.Path("app/build.gradle.kts"))
    parser.add_argument("--date", type=dt.date.fromisoformat, help="release date (UTC by default)")
    args = parser.parse_args()
    today = args.date or dt.datetime.now(dt.timezone.utc).date()
    with args.file.open("r", encoding="utf-8", newline="") as file:
        text = file.read()
    names = VERSION_NAME.findall(text)
    if len(names) != 1:
        raise ValueError(f"expected one versionName in {args.file}")
    version, base_code = next_version(names[0], today, args.prerelease)
    codes = VERSION_CODE.findall(text)
    if len(codes) != 1:
        raise ValueError(f"expected one versionCode in {args.file}")
    # Previews and their stable release share a CalVer base, never an install code.
    code = max(base_code, int(codes[0]) + 1)
    if code > 2_100_000_000:
        raise ValueError("Android versionCode exhausted")
    text = VERSION_CODE.sub(f"versionCode = {code}", text)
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
