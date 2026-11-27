#!/usr/bin/env bash
set -euo pipefail
cd -- "$(dirname -- "$0")"
git pull --ff-only
exec python3 tools/tv.py "$@" install
