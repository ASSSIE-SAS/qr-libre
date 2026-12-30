#!/usr/bin/env bash
# Self-test of check-todos.sh: which markers pass and which do not.
set -euo pipefail
cd "$(dirname "$0")/.."
tmp="$(mktemp -d)"
trap 'rm -rf "$tmp"' EXIT

expect() {
  local want="$1" text="$2" got=pass
  printf '%s\n' "$text" > "$tmp/sample.txt"
  bash scripts/check-todos.sh "$tmp" >/dev/null 2>&1 || got=fail
  if [ "$got" != "$want" ]; then
    echo "ERROR: '$text' dio $got y se esperaba $want" >&2
    exit 1
  fi
}

expect fail '// TODO: later'
expect fail '// TODO(ana): later'
expect fail '// TODO #12 later'
expect fail '// FIXME'
expect fail '// HACK(#12): no'
expect fail '// XXX'
expect pass '// TODO(#123): later'
expect pass '# FIXME(#7): later'
expect pass '// todos los comercios'
expect pass 'nothing pending here'
echo "check-todos.sh: 10 casos OK"
