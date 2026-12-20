#!/usr/bin/env bash
# Self-owned two-stage Nai -> Voi community scan runner:
#   Stage 1 (Host): Pre-fetch catalog, checkpoints & recheck queues into $CONFIG_DIR/run/
#   Stage 2 (Nai):  Wake persistent Nai box (~0.4s), run Codex/Claude read-only over Facebook
#                   to write validated batch-*.json files (agent never reads voi-key or POSTs!)
#   Stage 3 (Host): Deterministically dry-run & apply each batch-*.json with submit.py,
#                   updating checkpoints/run-log, then freeze Nai box back to 0 RAM.
set -euo pipefail

SCRIPT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
REPO_ROOT="$(cd "$SCRIPT_DIR/../../.." && pwd)"
SUBMIT="$REPO_ROOT/docs/integrations/nai-voi/submit.py"

BOX_NAME="${VOI_NAI_BOX:-voi-scanner}"
CONFIG_PATH="${VOI_NAI_CONFIG:-$HOME/.config/voi-nai/runtime.json}"
KEY_FILE="${VOI_NAI_KEY_FILE:-$HOME/.config/voi-nai/voi-key}"
CONFIG_DIR="$(dirname "$CONFIG_PATH")"
RUN_DIR="$CONFIG_DIR/run"
KEEP_RUNNING="${VOI_NAI_KEEP_RUNNING:-0}"
DRY_RUN_ONLY=0

while [ $# -gt 0 ]; do
  case "$1" in
    --dry-run) DRY_RUN_ONLY=1 ;;
    --keep-running) KEEP_RUNNING=1 ;;
    *) echo "Unknown option: $1" >&2; exit 2 ;;
  esac
  shift
done

if ! command -v nai >/dev/null 2>&1; then
  echo "nai binary not found in PATH. Install from https://github.com/ducnmm/nai" >&2
  exit 1
fi

if [ ! -f "$CONFIG_PATH" ]; then
  echo "Missing runtime config: $CONFIG_PATH (run bootstrap-nai-client.sh first)" >&2
  exit 1
fi

if [ ! -f "$KEY_FILE" ] && [ -z "${VOI_INTEGRATION_KEY:-}" ]; then
  echo "Missing key file: $KEY_FILE (and VOI_INTEGRATION_KEY is unset)" >&2
  exit 1
fi

MCP_CONFIG_FILE=""
LOCK_DIR="$CONFIG_DIR/.scan.lock"
LOCK_HELD=0
cleanup() {
  if [ -n "$MCP_CONFIG_FILE" ] && [ -f "$MCP_CONFIG_FILE" ]; then
    rm -f "$MCP_CONFIG_FILE"
  fi
  if [ "$LOCK_HELD" = "1" ]; then
    if [ "$KEEP_RUNNING" != "1" ]; then
      echo "Freezing Nai box '$BOX_NAME' back to 0 RAM..."
      nai stop "$BOX_NAME" >/dev/null 2>&1 || true
    fi
    rm -rf "$LOCK_DIR"
  fi
}
trap cleanup EXIT

# Prevent overlapping scheduled/manual runs on the same Nai box
mkdir -p "$CONFIG_DIR"
if ! mkdir "$LOCK_DIR" 2>/dev/null; then
  OLD_PID="$(cat "$LOCK_DIR/pid" 2>/dev/null || true)"
  if [ -n "$OLD_PID" ] && kill -0 "$OLD_PID" 2>/dev/null; then
    echo "Another Nai scan (PID $OLD_PID) is already running; skipping overlapping run." >&2
    exit 0
  fi
  rm -rf "$LOCK_DIR"
  mkdir "$LOCK_DIR"
fi
echo "$$" > "$LOCK_DIR/pid"
LOCK_HELD=1

# Stage 1: Deterministic host pre-fetch (keeps voi-key off the LLM path)
mkdir -p "$RUN_DIR"
chmod 700 "$RUN_DIR"
rm -f "$RUN_DIR"/batch-*.json

echo "[1/3] Pre-fetching Voi catalog, checkpoints & recheck queues..."
KEY_ARGS=()
KEY_FILE_ARG=""
if [ -f "$KEY_FILE" ]; then
  KEY_ARGS=(--key-file "$KEY_FILE")
  KEY_FILE_ARG="$KEY_FILE"
fi
RAW_CATALOG="$RUN_DIR/catalog.raw.json"
python3 "$SUBMIT" catalog --config "$CONFIG_PATH" ${KEY_ARGS[@]+"${KEY_ARGS[@]}"} > "$RAW_CATALOG"
python3 "$SUBMIT" state --config "$CONFIG_PATH" > "$RUN_DIR/state.json"

python3 - "$CONFIG_PATH" "$SUBMIT" "$RAW_CATALOG" "$RUN_DIR/catalog.json" "$RUN_DIR/recheck.json" "$KEY_FILE_ARG" <<'PY'
import json, subprocess, sys
cfg_path, submit_path, raw_cat_path, out_cat_path, out_recheck_path, key_file = sys.argv[1:7]
cfg = json.load(open(cfg_path, encoding="utf-8"))
allowed_areas = {a["code"] for a in cfg.get("areas", []) if isinstance(a, dict) and a.get("code")}

catalog = json.load(open(raw_cat_path, encoding="utf-8"))
if allowed_areas:
    catalog["areas"] = [a for a in catalog.get("areas", []) if a.get("code") in allowed_areas]
    catalog["venues"] = [v for v in catalog.get("venues", []) if v.get("areaCode") in allowed_areas]
with open(out_cat_path, "w", encoding="utf-8") as fh:
    json.dump(catalog, fh, ensure_ascii=False, indent=2)
    fh.write("\n")

rechecks = {}
for src in cfg.get("sources", []):
    sid = src.get("sourceId")
    if not sid:
        continue
    cmd = ["python3", submit_path, "recheck", "--config", cfg_path, "--source-id", sid]
    if key_file:
        cmd += ["--key-file", key_file]
    res = subprocess.check_output(cmd, text=True)
    listings = json.loads(res).get("listings", [])
    if allowed_areas:
        listings = [
            it for it in listings
            if not (it.get("venue") or {}).get("areaCode")
            or (it.get("venue") or {}).get("areaCode") in allowed_areas
        ]
    rechecks[sid] = listings
with open(out_recheck_path, "w", encoding="utf-8") as fh:
    json.dump(rechecks, fh, ensure_ascii=False, indent=2)
    fh.write("\n")
total = sum(len(v) for v in rechecks.values())
area_label = ",".join(sorted(allowed_areas)) if allowed_areas else "all"
print(
    f"      Catalog ready ({len(catalog.get('venues', []))} venues in areas=[{area_label}]); "
    f"{total} listing(s) queued for recheck across {len(rechecks)} source(s)."
)
PY
rm -f "$RAW_CATALOG"
chmod 600 "$RUN_DIR/catalog.json" "$RUN_DIR/state.json" "$RUN_DIR/recheck.json"

# Stage 2: Wake Nai box and run browser extraction agent
echo "[2/3] Waking Nai box '$BOX_NAME' and scanning Facebook groups..."
if nai ls 2>/dev/null | awk 'NR>1 {print $1}' | grep -qx "$BOX_NAME"; then
  nai up "$BOX_NAME"
else
  nai up "$BOX_NAME" \
    --url "https://www.facebook.com" \
    --mount "$REPO_ROOT:/workspace" \
    --mount "$CONFIG_DIR:/home/nai/.config/voi-nai"
fi
nai skill add "$REPO_ROOT/.nai/skills/voi-community-scan" >/dev/null 2>&1 || true

PROMPT="Follow hot skill voi-community-scan (/workspace/.nai/skills/voi-community-scan/SKILL.md). Read pre-fetched /home/nai/.config/voi-nai/run/{catalog,state,recheck}.json and /home/nai/.config/voi-nai/runtime.json, scan only the configured sources and keep ONLY posts inside the configured areas in runtime.json, enrich recheck items with any missing public hostPhone/organizerName/feeVnd/imageUrls, write validated Contract v3 batch files to /home/nai/.config/voi-nai/run/batch-1.json (and batch-2.json if >25 items), and validate them offline with /workspace/docs/integrations/nai-voi/submit.py validate. Do NOT call submit.py batch or read voi-key."

if [ -n "${NAI_AGENT_CMD:-}" ]; then
  MCP_CONFIG_FILE="$(mktemp -t voi-nai-mcp.XXXXXX.json)"
  cat >"$MCP_CONFIG_FILE" <<EOF
{
  "mcpServers": {
    "nai": {
      "command": "nai",
      "args": ["mcp", "--box", "$BOX_NAME"]
    }
  }
}
EOF
  NAI_MCP_CONFIG="$MCP_CONFIG_FILE" NAI_SCAN_PROMPT="$PROMPT" eval "$NAI_AGENT_CMD"
elif command -v codex >/dev/null 2>&1; then
  codex exec \
    --ignore-user-config \
    --ephemeral \
    --approve-for-me \
    -C "$REPO_ROOT" \
    -c 'mcp_servers.nai.command="nai"' \
    -c "mcp_servers.nai.args=[\"mcp\",\"--box\",\"$BOX_NAME\"]" \
    "$PROMPT"
elif command -v claude >/dev/null 2>&1; then
  MCP_CONFIG_FILE="$(mktemp -t voi-nai-mcp.XXXXXX.json)"
  cat >"$MCP_CONFIG_FILE" <<EOF
{
  "mcpServers": {
    "nai": {
      "command": "nai",
      "args": ["mcp", "--box", "$BOX_NAME"]
    }
  }
}
EOF
  claude -p "$PROMPT" --mcp-config "$MCP_CONFIG_FILE"
else
  echo "No agent harness detected (set NAI_AGENT_CMD, or install 'codex' or 'claude')." >&2
  exit 1
fi

# Stage 3: Deterministic host dry-run & apply
echo "[3/3] Submitting validated batch files from $RUN_DIR..."
shopt -s nullglob
BATCH_FILES=("$RUN_DIR"/batch-*.json)
shopt -u nullglob

if [ "${#BATCH_FILES[@]}" -eq 0 ]; then
  echo "No new batch-*.json files produced in this scan."
else
  echo "  -> Deduplicating cross-posts across ${#BATCH_FILES[@]} batch file(s)..."
  python3 "$SUBMIT" dedupe \
    --config "$CONFIG_PATH" \
    --catalog-file "$RUN_DIR/catalog.json" \
    --recheck-file "$RUN_DIR/recheck.json" \
    --files "${BATCH_FILES[@]}"
  shopt -s nullglob
  BATCH_FILES=("$RUN_DIR"/batch-*.json)
  shopt -u nullglob
  for batch_file in ${BATCH_FILES[@]+"${BATCH_FILES[@]}"}; do
    echo "  -> Validating $(basename "$batch_file")..."
    python3 "$SUBMIT" validate --config "$CONFIG_PATH" --file "$batch_file"
    echo "  -> API dry-run $(basename "$batch_file")..."
    python3 "$SUBMIT" batch --config "$CONFIG_PATH" ${KEY_ARGS[@]+"${KEY_ARGS[@]}"} --file "$batch_file"
    if [ "$DRY_RUN_ONLY" != "1" ]; then
      echo "  -> Applying $(basename "$batch_file")..."
      python3 "$SUBMIT" batch --config "$CONFIG_PATH" ${KEY_ARGS[@]+"${KEY_ARGS[@]}"} --file "$batch_file" --apply
    fi
  done
fi

echo "Current checkpoint & recent run summary:"
python3 "$SUBMIT" summary --config "$CONFIG_PATH"
