#!/usr/bin/env bash
# Every pending marker names the issue that closes it: TODO(#N): or FIXME(#N):.
# HACK and XXX are never accepted. Needs no network. With --online and an
# authenticated gh, it also fails when an issue is closed or does not exist.
#
#   scripts/check-todos.sh [--online] [path...]     (default: code paths)
set -euo pipefail
cd "$(dirname "$0")/.."

online=0
if [ "${1:-}" = "--online" ]; then
  online=1
  shift
fi
paths=("$@")
if [ "${#paths[@]}" -eq 0 ]; then
  paths=(android/app/src android/ext/src android/scripts scripts .github)
fi

# Uppercase whole words only, so prose such as "todos" never matches. This
# script and its test hold the words on purpose.
markers="$(grep -rnIEw 'TODO|FIXME|HACK|XXX' \
  --exclude=check-todos.sh --exclude=test-check-todos.sh -- "${paths[@]}" || true)"

anonymous="$(printf '%s\n' "$markers" | grep -vE '^$' \
  | grep -vE '\b(TODO|FIXME)\(#[0-9]+\):' || true)"
if [ -n "$anonymous" ]; then
  echo "ERROR: pendientes sin issue. Escribe TODO(#N): o FIXME(#N): con la issue que lo cierra:" >&2
  printf '%s\n' "$anonymous" >&2
  exit 1
fi

issues="$(printf '%s\n' "$markers" | grep -oE '\(#[0-9]+\)' | tr -dc '0-9\n' | sort -un || true)"
if [ "$online" -eq 1 ]; then
  for issue in $issues; do
    state="$(gh api "repos/{owner}/{repo}/issues/$issue" --jq .state 2>/dev/null || echo missing)"
    if [ "$state" != "open" ]; then
      echo "ERROR: hay un pendiente que apunta a #$issue, que no está abierta ($state)" >&2
      exit 1
    fi
  done
fi
echo "Pendientes OK ($(printf '%s' "$issues" | grep -c . || true) issues citadas)"
