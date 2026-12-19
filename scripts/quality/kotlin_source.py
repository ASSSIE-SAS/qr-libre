"""Small Kotlin source helpers shared by the quality scripts (#290).

The scripts only need two things from a Kotlin file: its text with strings and
comments blanked out (so braces inside them do not count), and the line span
of each function. A full parser would be overkill for that.
"""

from __future__ import annotations

import re
from dataclasses import dataclass
from pathlib import Path


def mask(source: str) -> str:
    """Return `source` with comments, strings and char literals blanked.

    Newlines are kept, so line numbers stay valid. Code inside string
    templates (`${...}`) is kept, because it can contain lambdas.
    """
    out = list(source)
    n = len(source)

    def blank(a: int, b: int) -> None:
        for k in range(a, min(b, n)):
            if out[k] != "\n":
                out[k] = " "

    def code(i: int, until_brace: bool) -> int:
        depth = 0
        while i < n:
            c = source[i]
            if source.startswith("//", i):
                j = source.find("\n", i)
                j = n if j < 0 else j
                blank(i, j)
                i = j
            elif source.startswith("/*", i):
                j, level = i + 2, 1
                while j < n and level:
                    if source.startswith("/*", j):
                        level, j = level + 1, j + 2
                    elif source.startswith("*/", j):
                        level, j = level - 1, j + 2
                    else:
                        j += 1
                blank(i, j)
                i = j
            elif source.startswith('"""', i):
                i = string(i + 3, raw=True)
            elif c == '"':
                i = string(i + 1, raw=False)
            elif c == "'":
                m = re.match(r"'(\\u[0-9a-fA-F]{4}|\\.|[^'\\])'", source[i:])
                if m:
                    blank(i, i + m.end())
                    i += m.end()
                else:
                    i += 1
            elif c == "{":
                depth += 1
                i += 1
            elif c == "}":
                if until_brace and depth == 0:
                    return i
                depth -= 1
                i += 1
            else:
                i += 1
        return i

    def string(i: int, raw: bool) -> int:
        start = i
        while i < n:
            if raw and source.startswith('"""', i):
                while source.startswith('""""', i):
                    i += 1
                blank(start, i)
                return i + 3
            c = source[i]
            if not raw and c == "\\":
                i += 2
                continue
            if not raw and c == '"':
                blank(start, i)
                return i + 1
            if c == "$" and source.startswith("${", i):
                blank(start, i)
                end = code(i + 2, until_brace=True)
                i = start = end + 1
                continue
            i += 1
        blank(start, i)
        return i

    code(0, until_brace=False)
    return "".join(out)


@dataclass(frozen=True)
class Function:
    name: str
    start_line: int
    end_line: int
    composable: bool

    @property
    def lines(self) -> int:
        return self.end_line - self.start_line + 1


_FUN = re.compile(r"\bfun\s+(?:<[^>]*>\s*)?(?:[\w.]+\.)?(`[^`]+`|\w+)\s*\(")


def functions(source: str) -> list[Function]:
    """Every function with a block body, with its line span."""
    masked = mask(source)
    n = len(masked)
    result = []
    for m in _FUN.finditer(masked):
        # Closing parenthesis of the parameter list.
        i, depth = m.end(), 1
        while i < n and depth:
            if masked[i] == "(":
                depth += 1
            elif masked[i] == ")":
                depth -= 1
            i += 1
        # Skip an optional return type or where-clause up to the body.
        j = i
        while j < n and masked[j] not in "{=;":
            if masked[j] == "\n":
                rest = masked[j:].lstrip()
                if not rest.startswith(("{", ":", "where")):
                    break
            j += 1
        if j >= n or masked[j] != "{":
            continue
        level, e = 0, j
        while e < n:
            if masked[e] == "{":
                level += 1
            elif masked[e] == "}":
                level -= 1
                if level == 0:
                    break
            e += 1
        head = source[_annotation_start(source, m.start()) : m.start()]
        result.append(
            Function(
                name=m.group(1).strip("`"),
                start_line=masked.count("\n", 0, m.start()) + 1,
                end_line=masked.count("\n", 0, e) + 1,
                composable="@Composable" in head,
            )
        )
    return result


def _annotation_start(source: str, fun_index: int) -> int:
    """Index where the annotation lines right above a declaration begin."""
    i = source.rfind("\n", 0, fun_index) + 1
    while i > 0:
        prev_start = source.rfind("\n", 0, i - 1) + 1
        if source[prev_start : i - 1].strip().startswith("@"):
            i = prev_start
        else:
            break
    return i


def kotlin_files(root: Path, include_tests: bool = False) -> list[Path]:
    files = []
    for path in sorted(root.rglob("*.kt")):
        parts = path.parts
        if "build" in parts or ".gradle" in parts:
            continue
        if not include_tests and ("test" in parts or "androidTest" in parts):
            continue
        if "src" not in parts:
            continue
        files.append(path)
    return files
