#!/usr/bin/env python3
"""Ratchet de tamano de archivos Kotlin (issue #290).

- Los archivos grandes existentes estan congelados en el baseline: no pueden crecer.
- Cualquier archivo nuevo o no listado no puede superar HARD_CAP lineas.
- Objetivo: <= SOFT_CAP lineas; por encima se reporta para dividir al tocarlo.
"""
from __future__ import annotations
import sys
from pathlib import Path

ANDROID = Path(__file__).resolve().parents[1]
# Every module's sources count: :app, :ext and the :core:* modules.
MODULE_SOURCES = ("app/src", "ext/src", "core/*/src", "feature/*/src")
BASELINE = Path(__file__).resolve().parents[1] / "config" / "quality" / "line-baseline.txt"
SOFT_CAP = 300
HARD_CAP = 600
FREEZE_THRESHOLD = 400


def kotlin_files() -> list[Path]:
    files = []
    for pattern in MODULE_SOURCES:
        for src in sorted(ANDROID.glob(pattern)):
            for base in (src / "main" / "java", src / "test" / "java"):
                if base.is_dir():
                    files.extend(sorted(base.rglob("*.kt")))
    return files


def rel(path: Path) -> str:
    return path.relative_to(Path(__file__).resolve().parents[1]).as_posix()


def count(path: Path) -> int:
    return len(path.read_text(encoding="utf-8").splitlines())


def load_baseline() -> dict[str, int]:
    if not BASELINE.is_file():
        return {}
    entries = {}
    for line in BASELINE.read_text(encoding="utf-8").splitlines():
        line = line.strip()
        if not line or line.startswith("#"):
            continue
        name, value = line.rsplit(" ", 1)
        entries[name] = int(value)
    return entries


def main() -> int:
    force_baseline = "--update-baseline" in sys.argv
    files = kotlin_files()
    if force_baseline:
        big = [(rel(p), count(p)) for p in files if count(p) > FREEZE_THRESHOLD]
        BASELINE.write_text(
            "# Congelado por #290: estos archivos no pueden crecer; al tocarlos, reducir.\n"
            + "".join(f"{name} {lines}\n" for name, lines in big),
            encoding="utf-8",
        )
        print(f"Baseline actualizado con {len(big)} archivos > {FREEZE_THRESHOLD} lineas")
        return 0

    baseline = load_baseline()
    failures = []
    warnings = []
    for path in files:
        lines = count(path)
        name = rel(path)
        if name in baseline:
            if lines > baseline[name]:
                failures.append(f"{name}: crecio {baseline[name]} -> {lines}; dividilo o reduci antes de agregar")
            continue
        if lines > HARD_CAP:
            failures.append(f"{name}: {lines} lineas supera el limite duro {HARD_CAP}")
        elif lines > SOFT_CAP:
            warnings.append(f"{name}: {lines} lineas (objetivo <= {SOFT_CAP}, dividir > {HARD_CAP})")

    for warning in warnings[:20]:
        print(f"AVISO: {warning}")
    if len(warnings) > 20:
        print(f"AVISO: ... y {len(warnings) - 20} archivos mas por encima del objetivo")
    if failures:
        for failure in failures:
            print(f"ERROR: {failure}", file=sys.stderr)
        return 1
    print(f"Tamano de archivos OK ({len(files)} archivos Kotlin, {len(baseline)} congelados)")
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
