#!/usr/bin/env python3
"""Layer and module boundaries for the Android app (#290).

Rules (see docs/architecture.md):
  domain-imports    domain code imports only the domain, java.*, kotlin.* and
                    kotlinx.*; no android.*, androidx.* or other app layers.
  domain-location   the domain package lives only in :core:domain.
  ui-data-detail    ui/ does not import persistence, the HTTP client, SQLite
                    or java.net directly; it goes through a repository or a
                    ViewModel.
  service-locator   no new static `get(context)` / `getInstance` accessors.
  global-state      no new top-level `object` holding mutable state.
  module-graph      a feature never depends on another feature; core modules
                    never depend on features or :app; :core:domain depends on
                    no other project module.

Findings present when the gate was introduced are frozen in
android/config/quality/boundaries-baseline.txt; new ones fail.

Usage:
    scripts/quality/check_boundaries.py            # check
    scripts/quality/check_boundaries.py --update   # rewrite the baseline
"""

from __future__ import annotations

import argparse
import os
import re
import sys
from pathlib import Path

sys.path.insert(0, str(Path(__file__).resolve().parent))
from kotlin_source import kotlin_files, mask  # noqa: E402

REPO = Path(__file__).resolve().parents[2]
ANDROID = REPO / "android"
BASELINE = ANDROID / "config" / "quality" / "boundaries-baseline.txt"
GITHUB = os.environ.get("GITHUB_ACTIONS") == "true"

DOMAIN_ALLOWED = re.compile(r"^(co\.asssie\.qrlibre\.domain\b|java\.|javax\.|kotlin\.|kotlinx\.)")
UI_FORBIDDEN = re.compile(
    r"^(co\.asssie\.qrlibre\.data\.persistence\.|co\.asssie\.qrlibre\.data\.network\.BackendClient\b"
    r"|android\.database\.|java\.net\.|javax\.net\.)"
)
LOCATOR = re.compile(r"\bfun\s+(get|getInstance)\s*\(\s*\w+\s*:\s*Context\b")
OBJECT = re.compile(r"^(?:(?:private|internal|public)\s+)?object\s+(\w+)", re.M)
MUTABLE = re.compile(r"^\s{4}(?:private\s+|internal\s+)?(?:var\s|val\s+\w+\s*(?::[^=]+)?=\s*(?:mutable\w*Of|MutableStateFlow|MutableSharedFlow|AtomicLong|AtomicInteger|HashMap|ArrayList)\b)", re.M)
PACKAGE = re.compile(r"^package\s+([\w.]+)", re.M)
IMPORT = re.compile(r"^import\s+([\w.`]+)", re.M)


def rel(path: Path) -> str:
    return path.relative_to(REPO).as_posix()


def source_findings() -> list[str]:
    findings = []
    for path in kotlin_files(ANDROID):
        text = path.read_text(encoding="utf-8")
        name = rel(path)
        pkg_match = PACKAGE.search(text)
        pkg = pkg_match.group(1) if pkg_match else ""
        imports = IMPORT.findall(text)
        in_domain_module = "/core/domain/" in name
        if pkg.startswith("co.asssie.qrlibre.domain"):
            if not in_domain_module:
                findings.append(f"domain-location {name} {pkg}")
            for imp in imports:
                if not DOMAIN_ALLOWED.match(imp):
                    findings.append(f"domain-imports {name} {imp}")
        if pkg.startswith("co.asssie.qrlibre.ui"):
            for imp in imports:
                if UI_FORBIDDEN.match(imp):
                    findings.append(f"ui-data-detail {name} {imp}")
        masked = mask(text)
        for m in LOCATOR.finditer(masked):
            findings.append(f"service-locator {name} {m.group(1)}(context)")
        for m in OBJECT.finditer(masked):
            body = _block_after(masked, m.end())
            if MUTABLE.search(body):
                findings.append(f"global-state {name} {m.group(1)}")
    return findings


def _block_after(masked: str, index: int) -> str:
    start = masked.find("{", index)
    newline = masked.find("\n", index)
    if start < 0 or (0 <= newline < start and masked[index:start].strip()):
        return ""
    level = 0
    for i in range(start, len(masked)):
        if masked[i] == "{":
            level += 1
        elif masked[i] == "}":
            level -= 1
            if level == 0:
                # Keep only the object's own top level (four-space indent).
                return masked[start:i]
    return masked[start:]


def module_findings() -> list[str]:
    settings = (ANDROID / "settings.gradle.kts").read_text(encoding="utf-8")
    modules = re.findall(r'include\(\s*"(:[\w:-]+)"\s*\)', settings)
    findings = []
    for module in modules:
        build = ANDROID / module.strip(":").replace(":", "/") / "build.gradle.kts"
        if not build.exists():
            continue
        deps = re.findall(r'project\(\s*"(:[\w:-]+)"\s*\)', build.read_text(encoding="utf-8"))
        for dep in deps:
            bad = (
                (module.startswith(":feature:") and dep.startswith(":feature:"))
                or (module.startswith(":core:") and (dep.startswith(":feature:") or dep == ":app"))
                or module == ":core:domain"
            )
            if bad:
                findings.append(f"module-graph {rel(build)} {module}->{dep}")
    return findings


def read_baseline() -> set[str]:
    if not BASELINE.exists():
        return set()
    lines = BASELINE.read_text(encoding="utf-8").splitlines()
    return {line.strip() for line in lines if line.strip() and not line.startswith("#")}


def report(finding: str) -> None:
    rule, path, detail = finding.split(" ", 2)
    message = f"{rule}: {detail}. See docs/architecture.md"
    print(f"::error file={path}::{message}" if GITHUB else f"ERROR: {path}: {message}")


def main() -> int:
    parser = argparse.ArgumentParser(description=__doc__.splitlines()[0])
    parser.add_argument("--update", action="store_true", help="rewrite the baseline")
    args = parser.parse_args()
    findings = sorted(set(source_findings() + module_findings()))
    if args.update:
        frozen = [f for f in findings if not f.startswith(("domain-", "module-graph"))]
        BASELINE.parent.mkdir(parents=True, exist_ok=True)
        BASELINE.write_text(
            "# Boundary findings frozen when the gate was introduced (#290).\n"
            "# Remove a line when the code stops needing it; never add one by hand.\n"
            "# Domain and module-graph rules have no baseline: they must always pass.\n"
            + "".join(f"{f}\n" for f in frozen),
            encoding="utf-8",
        )
        print(f"Baseline written: {len(frozen)} entries in {rel(BASELINE)}")
        return 0
    baseline = read_baseline()
    new = [f for f in findings if f not in baseline]
    for finding in new:
        report(finding)
    for stale in sorted(baseline - set(findings)):
        print(f"::notice::{stale} is fixed; remove it from the baseline" if GITHUB else f"NOTICE: fixed, remove from baseline: {stale}")
    if new:
        print(f"{len(new)} boundary violation(s).")
        return 1
    print("Boundary gate passed.")
    return 0


if __name__ == "__main__":
    sys.exit(main())
