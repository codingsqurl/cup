#!/usr/bin/env bash
# Local preview: fetch live Discord counts with the Java backend, then serve the site.
#
# Usage:
#   ./run.sh [dev] [port]   fetch status, then serve the site (default port 8000)
#   ./run.sh fetch          only refresh status.json, don't serve
set -euo pipefail
cd "$(dirname "$0")"

usage() { sed -n '4,6p' "$0" | sed 's/^# \{0,1\}//' >&2; exit 2; }

MODE="dev"
case "${1:-}" in
  dev|fetch) MODE="$1"; shift ;;
  -h|--help) usage ;;
esac

PORT="${1:-8000}"
if ! [[ "$PORT" =~ ^[0-9]+$ ]] || (( PORT < 1 || PORT > 65535 )); then
  echo "run.sh: '$PORT' isn't a mode or a port number." >&2
  usage
fi
INVITE_CODE="$(sed -n 's/^  INVITE_CODE: *//p' .github/workflows/pages.yml)"

# Find a JDK 21+: JAVA_HOME, then Homebrew (keg-only, so not on PATH), then PATH.
JAVA_BIN=""
for dir in "${JAVA_HOME:-}/bin" /opt/homebrew/opt/openjdk@21/bin /opt/homebrew/opt/openjdk/bin /usr/local/opt/openjdk/bin; do
  if [[ -x "$dir/java" ]]; then JAVA_BIN="$dir"; break; fi
done
if [[ -z "$JAVA_BIN" ]] && java -version >/dev/null 2>&1; then
  JAVA_BIN="$(dirname "$(command -v java)")"
fi
if [[ -z "$JAVA_BIN" ]]; then
  echo "No Java found. Install one with: brew install openjdk@21" >&2
  exit 1
fi

echo "→ Fetching Discord status for invite $INVITE_CODE"
"$JAVA_BIN/java" backend/StatusFetcher.java "$INVITE_CODE" status.json \
  || echo "  (fetch failed; page will show without the server card)"

[[ "$MODE" == "fetch" ]] && exit 0

echo "→ Serving on http://localhost:$PORT  (Ctrl+C to stop)"
exec "$JAVA_BIN/jwebserver" --port "$PORT" --bind-address 127.0.0.1 --directory "$PWD"
