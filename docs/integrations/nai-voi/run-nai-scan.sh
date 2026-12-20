#!/usr/bin/env bash
# Self-owned Nai -> Voi community scan runner.
# Wakes the persistent Nai box (~0.4s), runs the configured agent harness with
# hot skill `voi-community-scan`, and freezes the box back to 0 RAM on exit.
set -euo pipefail

SCRIPT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
REPO_ROOT="$(cd "$SCRIPT_DIR/../../.." && pwd)"

BOX_NAME="${VOI_NAI_BOX:-voi-scanner}"
CONFIG_PATH="${VOI_NAI_CONFIG:-$HOME/.config/voi-nai/runtime.json}"
KEY_FILE="${VOI_NAI_KEY_FILE:-$HOME/.config/voi-nai/voi-key}"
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
  echo "Missing runtime config: $CONFIG_PATH (copy from docs/integrations/nai-voi/runtime.example.json)" >&2
  exit 1
fi

if [ ! -f "$KEY_FILE" ] && [ -z "${VOI_INTEGRATION_KEY:-}" ]; then
  echo "Missing key file: $KEY_FILE (and VOI_INTEGRATION_KEY is unset)" >&2
  exit 1
fi

cleanup() {
  if [ "$KEEP_RUNNING" != "1" ]; then
    echo "Freezing Nai box '$BOX_NAME' back to 0 RAM..."
    nai stop "$BOX_NAME" >/dev/null 2>&1 || true
  fi
}
trap cleanup EXIT

echo "Waking Nai box '$BOX_NAME'..."
nai up "$BOX_NAME"
nai skill add "$REPO_ROOT/.nai/skills/voi-community-scan" >/dev/null 2>&1 || true

export VOI_NAI_CONFIG="$CONFIG_PATH"
export VOI_NAI_KEY_FILE="$KEY_FILE"

PROMPT="Follow hot skill voi-community-scan in $REPO_ROOT/.nai/skills/voi-community-scan/SKILL.md using config $CONFIG_PATH and key file $KEY_FILE."
if [ "$DRY_RUN_ONLY" = "1" ]; then
  PROMPT="$PROMPT Stop after running dry-run (do NOT pass --apply)."
fi

MCP_CONFIG_FILE="$(mktemp -t voi-nai-mcp.XXXXXX.json)"
trap 'rm -f "$MCP_CONFIG_FILE"; cleanup' EXIT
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

if [ -n "${NAI_AGENT_CMD:-}" ]; then
  NAI_MCP_CONFIG="$MCP_CONFIG_FILE" NAI_SCAN_PROMPT="$PROMPT" eval "$NAI_AGENT_CMD"
elif command -v claude >/dev/null 2>&1; then
  claude -p "$PROMPT" --mcp-config "$MCP_CONFIG_FILE"
else
  echo "No agent harness detected (set NAI_AGENT_CMD or install 'claude' CLI)." >&2
  echo "Box '$BOX_NAME' is ready; connect your MCP client with: nai mcp --box $BOX_NAME" >&2
  exit 1
fi

echo "Current checkpoint & recent run summary:"
python3 "$REPO_ROOT/docs/integrations/nai-voi/submit.py" summary --config "$CONFIG_PATH"
