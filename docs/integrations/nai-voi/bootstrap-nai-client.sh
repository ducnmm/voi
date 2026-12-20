#!/usr/bin/env bash
# Provisions the `nai-scanner` IntegrationClient, grants all active CommunitySources,
# issues a 90-day mode-0600 key, writes runtime.json, and verifies `/catalog`.
#
# Usage:
#   # Production (after `npx railway login`):
#   bash docs/integrations/nai-voi/bootstrap-nai-client.sh --railway
#
#   # Explicit DATABASE_URL / local dev:
#   DATABASE_URL="postgresql://..." API_ORIGIN="http://localhost:43187" \
#     bash docs/integrations/nai-voi/bootstrap-nai-client.sh
set -euo pipefail

SCRIPT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
REPO_ROOT="$(cd "$SCRIPT_DIR/../../.." && pwd)"
API_DIR="$REPO_ROOT/apps/api"

USE_RAILWAY=0
ACTOR="${VOI_OPERATOR:-ducnmm}"
CLIENT_NAME="${VOI_NAI_CLIENT_NAME:-nai-scanner}"
CONFIG_DIR="${VOI_NAI_CONFIG_DIR:-$HOME/.config/voi-nai}"
API_ORIGIN="${API_ORIGIN:-https://api-voi.up.railway.app}"
WEB_ORIGIN="${WEB_ORIGIN:-https://web-production-6ad62.up.railway.app}"
DAYS="${VOI_KEY_DAYS:-90}"
ROTATE=0

while [ $# -gt 0 ]; do
  case "$1" in
    --railway) USE_RAILWAY=1 ;;
    --rotate) ROTATE=1 ;;
    --actor) ACTOR="$2"; shift ;;
    --config-dir) CONFIG_DIR="$2"; shift ;;
    --api-origin) API_ORIGIN="$2"; shift ;;
    *) echo "Unknown option: $1" >&2; exit 2 ;;
  esac
  shift
done

SSH_KEY="${VOI_RAILWAY_SSH_KEY:-$HOME/.ssh/voi_railway_ed25519}"

run_admin() {
  if [ "$USE_RAILWAY" = "1" ]; then
    local ssh_args=(-s api)
    if [ -f "$SSH_KEY" ]; then
      ssh_args=(-i "$SSH_KEY" -s api)
    fi
    npx railway ssh "${ssh_args[@]}" -- node apps/api/scripts/community-admin.mjs "$@" | tr -d '\r' | sed -n '/^{/,/^}/p'
  else
    (cd "$API_DIR" && node scripts/community-admin.mjs "$@")
  fi
}

mkdir -p "$CONFIG_DIR"
chmod 700 "$CONFIG_DIR"

KEY_FILE="$CONFIG_DIR/voi-key"
RUNTIME_FILE="$CONFIG_DIR/runtime.json"
STATE_FILE="$CONFIG_DIR/state.json"

echo "1) Reading areas, sources, and existing clients..."
INVENTORY_JSON="$(run_admin list)"

CLIENT_ID="$(printf '%s' "$INVENTORY_JSON" | python3 -c '
import json, sys
data = json.load(sys.stdin)
for c in data.get("clients", []):
    if c.get("name") == sys.argv[1] and not c.get("disabledAt"):
        print(c["id"])
        break
' "$CLIENT_NAME")"

if [ -z "$CLIENT_ID" ]; then
  echo "2) Creating IntegrationClient '$CLIENT_NAME'..."
  CREATED="$(run_admin client:create --name "$CLIENT_NAME" --actor "$ACTOR")"
  CLIENT_ID="$(printf '%s' "$CREATED" | python3 -c 'import json, sys; print(json.load(sys.stdin)["id"])')"
  echo "   Created clientId=$CLIENT_ID"
else
  echo "2) Reusing active IntegrationClient '$CLIENT_NAME' (clientId=$CLIENT_ID)"
fi

echo "3) Granting all ingest-enabled sources to '$CLIENT_NAME'..."
SOURCE_IDS="$(printf '%s' "$INVENTORY_JSON" | python3 -c '
import json, sys
for s in json.load(sys.stdin).get("sources", []):
    if s.get("ingestEnabled"):
        print(s["id"])
')"

if [ -z "$SOURCE_IDS" ]; then
  echo "   Warning: no ingestEnabled sources found in DB yet."
else
  while IFS= read -r sid; do
    [ -z "$sid" ] && continue
    run_admin client:grant --client "$CLIENT_ID" --source "$sid" --actor "$ACTOR" >/dev/null
    echo "   Granted source: $sid"
  done <<< "$SOURCE_IDS"
fi

if [ ! -f "$KEY_FILE" ] || [ "$ROTATE" = "1" ]; then
  echo "4) Issuing ${DAYS}-day integration key -> $KEY_FILE (mode 0600)..."
  TARGET_KEY="$KEY_FILE"
  if [ -f "$KEY_FILE" ]; then
    TARGET_KEY="$KEY_FILE.new"
    rm -f "$TARGET_KEY"
  fi
  if [ "$USE_RAILWAY" = "1" ]; then
    REMOTE_TMP="/tmp/voi-nai-key-$$"
    run_admin key:issue --client "$CLIENT_ID" --out "$REMOTE_TMP" --days "$DAYS" --actor "$ACTOR"
    ssh_args=(-s api)
    if [ -f "$SSH_KEY" ]; then
      ssh_args=(-i "$SSH_KEY" -s api)
    fi
    umask 077
    npx railway ssh "${ssh_args[@]}" -- sh -c "cat '$REMOTE_TMP' && rm -f '$REMOTE_TMP'" \
      | tr -d '\r' | grep -E '^voi_int\.' > "$TARGET_KEY"
    chmod 600 "$TARGET_KEY"
  else
    run_admin key:issue --client "$CLIENT_ID" --out "$TARGET_KEY" --days "$DAYS" --actor "$ACTOR"
  fi
  if [ "$TARGET_KEY" != "$KEY_FILE" ]; then
    mv "$TARGET_KEY" "$KEY_FILE"
    chmod 600 "$KEY_FILE"
  fi
else
  echo "4) Keeping existing key file $KEY_FILE (pass --rotate to issue a new key)"
fi

echo "5) Writing $RUNTIME_FILE (mode 0600)..."
printf '%s' "$INVENTORY_JSON" | python3 -c '
import json, os, sys
from pathlib import Path

inv = json.load(sys.stdin)
api_origin, web_origin, state_file, out_file = sys.argv[1:5]
sources = [
    {
        "sourceId": s["id"],
        "externalGroupId": s["externalGroupId"],
        "name": s["name"],
    }
    for s in inv.get("sources", [])
    if s.get("ingestEnabled")
]
areas = [
    {"code": a["code"], "label": a["label"]}
    for a in inv.get("areas", [])
    if a.get("enabled", True)
]
cfg = {
    "apiOrigin": api_origin,
    "webOrigin": web_origin,
    "stateFile": state_file,
    "sources": sources,
    "areas": areas,
}
p = Path(out_file)
fd = os.open(p, os.O_WRONLY | os.O_CREAT | os.O_TRUNC, 0o600)
with os.fdopen(fd, "w", encoding="utf-8") as f:
    json.dump(cfg, f, ensure_ascii=False, indent=2)
    f.write("\n")
print(f"   Wrote {len(sources)} source(s) and {len(areas)} area(s).")
' "$API_ORIGIN" "$WEB_ORIGIN" "$STATE_FILE" "$RUNTIME_FILE"

echo "6) Verifying live /catalog access with submit.py..."
CATALOG_OUT="$(python3 "$SCRIPT_DIR/submit.py" catalog --config "$RUNTIME_FILE" --key-file "$KEY_FILE")"
printf '%s' "$CATALOG_OUT" | python3 -c '
import json, sys
c = json.load(sys.stdin)
levels = len(c.get("levels", []))
areas = len(c.get("areas", []))
venues = len(c.get("venues", []))
print(f"   OK: {levels} skill levels, {areas} areas, {venues} verified venues")
'

echo "Done! Next step: log into Facebook once via \`nai open voi-scanner\`, then run:"
echo "  bash docs/integrations/nai-voi/run-nai-scan.sh --dry-run"
