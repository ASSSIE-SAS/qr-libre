#!/usr/bin/env python3
"""Size ratchet for the Android Kotlin sources (#290).

Rules (see docs/architecture.md):
- A Kotlin file in src/main should stay at or under 300 lines. Above 400 the
  script warns; above 600 a file that is not in the baseline fails.
- A @Composable function should stay at or under 80 lines. Above 120 a
  composable that is not in the baseline fails.
- Anything listed in the baseline may shrink but never grow.

Plain functions and classes are measured by Detekt (LongMethod, LargeClass).

Usage:
    scripts/quality/kotlin_size.py            # check, exit 1 on violations
    scripts/quality/kotlin_size.py --update   # rewrite the baseline
"""

from __future__ import annotations

import argparse
import os
import sys
from pathlib import Path

sys.path.insert(0, str(Path(__file__).resolve().parent))
from kotlin_source import functions, kotlin_files  # noqa: E402

REPO = Path(__file__).resolve().parents[2]
ANDROID = REPO / "android"
BASELINE = ANDROID / "config" / "quality" / "size-baseline.txt"

FILE_GOAL, FILE_REVIEW, FILE_MAX = 300, 400, 600
COMPOSABLE_GOAL, COMPOSABLE_MAX = 80, 120

GITHUB = os.environ.get("GITHUB_ACTIONS") == "true"


def measure() -> dict[str, int]:
    sizes: dict[str, int] = {}
    for path in kotlin_files(ANDROID):
        rel = path.relative_to(REPO).as_posix()
        source = path.read_text(encoding="utf-8")
        sizes[rel] = source.count("\n") + (0 if source.endswith("\n") else 1)
        for fn in functions(source):
            if fn.composable:
                key = f"{rel}::{fn.name}"
                sizes[key] = max(sizes.get(key, 0), fn.lines)
    return sizes


def limit_for(key: str) -> int:
    return COMPOSABLE_MAX if "::" in key else FILE_MAX


def read_baseline() -> dict[str, int]:
    if not BASELINE.exists():
        return {}
    result = {}
    for line in BASELINE.read_text(encoding="utf-8").splitlines():
        line = line.strip()
        if line and not line.startswith("#"):
            key, value = line.rsplit(maxsplit=1)
            result[key] = int(value)
    return result


def write_baseline(sizes: dict[str, int]) -> None:
    over = {k: v for k, v in sizes.items() if v > limit_for(k)}
    BASELINE.parent.mkdir(parents=True, exist_ok=True)
    header = (
        "# Kotlin sources over the hard cap when the size gate was introduced (#290).\n"
        "# Each entry may shrink but never grow; remove it once it is under the cap.\n"
        "# Regenerate with: scripts/quality/kotlin_size.py --update\n"
    )
    body = "".join(f"{k} {v}\n" for k, v in sorted(over.items()))
    BASELINE.write_text(header + body, encoding="utf-8")
    print(f"Baseline written: {len(over)} entries in {BASELINE.relative_to(REPO)}")


def annotate(kind: str, key: str, message: str) -> None:
    path = key.split("::")[0]
    if GITHUB:
        print(f"::{kind} file={path}::{message}")
    else:
        print(f"{kind.upper()}: {key}: {message}")


def check(sizes: dict[str, int], baseline: dict[str, int]) -> int:
    failures = 0
    for key, value in sorted(sizes.items()):
        what = "composable" if "::" in key else "file"
        cap = limit_for(key)
        if key in baseline:
            if value > baseline[key]:
                annotate("error", key, f"{what} grew from {baseline[key]} to {value} lines; frozen files may only shrink")
                failures += 1
            elif value <= cap:
                annotate("notice", key, f"{what} is now {value} lines, under the cap: remove it from the baseline")
        elif value > cap:
            annotate("error", key, f"{what} has {value} lines; the hard cap is {cap}. Split it before merging")
            failures += 1
        elif "::" not in key and value > FILE_REVIEW:
            annotate("warning", key, f"file has {value} lines; review above {FILE_REVIEW}, goal {FILE_GOAL}")
        elif "::" in key and value > COMPOSABLE_GOAL:
            annotate("warning", key, f"composable has {value} lines; goal {COMPOSABLE_GOAL}")
    for key in sorted(set(baseline) - set(sizes)):
        annotate("notice", key, "no longer exists: remove it from the baseline")
    return failures


def main() -> int:
    parser = argparse.ArgumentParser(description=__doc__.splitlines()[0])
    parser.add_argument("--update", action="store_true", help="rewrite the baseline")
    args = parser.parse_args()
    sizes = measure()
    if args.update:
        write_baseline(sizes)
        return 0
    failures = check(sizes, read_baseline())
    if failures:
        print(f"{failures} size violation(s). See docs/architecture.md.")
        return 1
    print("Kotlin size gate passed.")
    return 0


if __name__ == "__main__":
    sys.exit(main())
