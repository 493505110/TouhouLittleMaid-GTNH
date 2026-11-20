#!/usr/bin/env bash
# Fetch the pinned upstream Touhou Little Maid sources into ref/ (gitignored).
set -euo pipefail

REF="${1:-1.20}"
SHA="${2:-8a3ac5e9eacf0c6d63adf8832949f3ce81484fe6}"
ROOT="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
DEST="$ROOT/ref/upstream-$REF"

if [ -d "$DEST" ]; then
    echo "Upstream reference already exists: $DEST"
    exit 0
fi

mkdir -p "$ROOT/ref"
echo "Fetching TartaricAcid/TouhouLittleMaid $REF @ $SHA"
git init --quiet "$DEST"
cd "$DEST"
git remote add origin https://github.com/TartaricAcid/TouhouLittleMaid.git
git fetch --depth 1 origin "$SHA"
git checkout --quiet FETCH_HEAD
echo "Done: $DEST"
echo "This directory is read-only reference material and is gitignored."
