---
name: voi-community-scan
description: Scan configured Vietnamese badminton Facebook groups in persistent Nai Chromium, normalize posts to Voi Contract v3, and submit via submit.py with checkpointing
match:
  origins: ["https://www.facebook.com", "https://m.facebook.com"]
  keywords: ["voi", "badminton", "cầu lông", "kèo", "community-listings", "vãng lai"]
secrets: ["fb_pw"]
version: 1
---

# Voi Community Scan Playbook (Nai Hot Skill)

Collect upcoming Vietnamese badminton drop-in posts from configured Facebook groups and push normalized **Contract v3** batches to Voi API using `docs/integrations/nai-voi/submit.py`.

## Prerequisites

- Persistent Nai box (e.g. `voi-scanner`) logged into Facebook (cookies persist across `nai stop` / `nai up`).
- Optional blind Facebook password in Keychain:
  `nai secret set voi-scanner fb_pw --origin https://www.facebook.com/`
- Operator files (outside git, never printed or committed):
  - `VOI_NAI_CONFIG` (default `~/.config/voi-nai/runtime.json`)
  - `VOI_NAI_KEY_FILE` (default `~/.config/voi-nai/voi-key`, mode `0600`)
- Helper script: `docs/integrations/nai-voi/submit.py` (Python 3 stdlib only).

## Hard Safety & Data Rules

- **Never** print or echo `voi_int.*` tokens, passwords, cookies, or personal reporter contacts.
- **Never** attempt to solve or bypass a CAPTCHA, 2FA challenge, or Facebook security checkpoint. Immediately call `ask_human` so the operator completes it in Live Viewer / `Nai.app`, then resume on Hand Back.
- **Never** message, comment on, react to, or post in Facebook groups. Read-only browsing only.
- **Never** invent dates, skill levels, branches, or GPS coordinates.

## Step-by-Step Execution Loop

### 1. Load Catalog, Local Checkpoints & Recheck Queue (`shell`)

Run inside `shell`:

```sh
CFG="${VOI_NAI_CONFIG:-$HOME/.config/voi-nai/runtime.json}"
KEY="${VOI_NAI_KEY_FILE:-$HOME/.config/voi-nai/voi-key}"
SUBMIT="/workspace/docs/integrations/nai-voi/submit.py"
[ -f "$SUBMIT" ] || SUBMIT="docs/integrations/nai-voi/submit.py"

python3 "$SUBMIT" catalog --config "$CFG" --key-file "$KEY" > /tmp/voi-catalog.json
python3 "$SUBMIT" state --config "$CFG" > /tmp/voi-state.json
```

Read `/tmp/voi-catalog.json` (9 `levels`, valid `areas`, and canonical `VERIFIED` `venues` with `id`, `name`, `address`, `district`, `areaCode`, `aliases`) and `/tmp/voi-state.json` (`seenPostIds` and `lastPostId` per source).

For each `sourceId` in `runtime.json`:

```sh
python3 "$SUBMIT" recheck --config "$CFG" --key-file "$KEY" --source-id "<SOURCE_ID>"
```

Keep the returned listing URLs/post IDs that need freshness/status verification.

### 2. Verify Authenticated Facebook Session (`pages` + `snapshot`)

1. Call `pages(action="list")` and select or open a tab to `https://www.facebook.com/`.
2. Call `snapshot(interactive_only=false, wait_ms=2500)`.
3. Handle authentication states:
   - If a password field is shown and `fb_pw` secret is configured (`inspect(what="secrets")`), fill it with `act(op="fill", ref="@e...", value="$secret:fb_pw")` and click submit.
   - If 2FA, CAPTCHA, login approval, or account checkpoint appears, **immediately call `ask_human`** explaining that Facebook requires manual login/verification, and wait for Hand Back before continuing.

### 3. Scan Configured Groups Chronologically (`pages` + `snapshot` + `act`)

For each configured source in `runtime.json`:

1. Navigate to `https://www.facebook.com/groups/<externalGroupId>/?sorting_setting=CHRONOLOGICAL`.
2. Wait for feed hydration via `snapshot(interactive_only=false, wait_ms=2500)`.
3. Scroll cleanly (`act(op="scroll", ...)`) through recent posts until reaching already-seen `sourcePostId`s from `/tmp/voi-state.json` (keep a ~15-minute overlap window so edited posts are caught). Expand `"See more"` / `"Xem thêm"` when truncated.
4. For each candidate badminton recruitment post, extract strictly per **Contract v3** (`docs/integrations/nai-voi/API-CONTRACT.md`):
   - `sourcePostId`: numeric post ID from `/groups/<externalGroupId>/posts/<postId>/` or `/permalink/<postId>/`.
   - `sourceUrl`: canonical `https://www.facebook.com/groups/<externalGroupId>/posts/<postId>/`.
   - `observedAt`: current ISO-8601 timestamp with `+07:00` offset.
   - `startsAt` **(REQUIRED)**: concrete future ISO-8601 datetime (`+07:00`). **Skip posts without a concrete future date & time** (or unclear recurring schedules).
   - `endsAt`: ISO-8601 or `null`.
   - **Venue (Strategy A → B)**:
     - Match against `/tmp/voi-catalog.json` `venues` (by name/aliases/district/area) → set `venueId` and `venue: null`.
     - If unmatched → set `venueId: null` and `venue: { name, address, district, areaCode }` (Voi creates an `UNVERIFIED` venue cleanly without losing the listing).
   - `skillLevels`: non-empty array from `["OPEN", "NEWBIE", "YEU", "TBY", "TB_MINUS", "TB", "TB_PLUS", "TBK", "KHA"]` (`["OPEN"]` if unspecified).
   - `hostPhone`: single VN phone number string (e.g. `"0909123456"`) or `null`.
   - `organizerName`: author display name or `null`.
   - `feeVnd`: integer VND when one clear per-player price exists, else `null`.
   - `requestedPlayers`: integer count or `null`.
   - `imageUrls`: optional, up to 4 real court/play HTTPS image URLs (exclude QR codes, memes, text banners).
   - `sourceStatus`: `"RECRUITING"`, `"FULL"`, `"CANCELLED"`, or `"UNKNOWN"`.

### 4. Process Recheck Queue

For each listing returned by `recheck` in Step 1:
- Open its `sourceUrl` in the browser tab and `snapshot(wait_ms=2000)`.
- If updated (e.g. now `"FULL"` or `"CANCELLED"` or still `"RECRUITING"`), add an `UPSERT` item with a fresh `operationId` and current `observedAt`.
- Send `"action": "SOURCE_DELETED"` **only** when Facebook explicitly confirms the post was removed/unavailable while your session is authenticated (never on network timeout or login wall).

### 5. Validate, Dry-Run & Apply Batches (`shell`)

Split items into chunks of at most **25 items** per file (`/tmp/voi-batch-1.json`, etc.) with `schemaVersion: 3`, a run-level `runId` (`nai-YYYY-MM-DDTHH:MM:SSZ`), and a fresh UUID `operationId` per item.

For each batch file:

```sh
python3 "$SUBMIT" validate --config "$CFG" --file /tmp/voi-batch-1.json
python3 "$SUBMIT" batch --config "$CFG" --key-file "$KEY" --file /tmp/voi-batch-1.json
python3 "$SUBMIT" batch --config "$CFG" --key-file "$KEY" --file /tmp/voi-batch-1.json --apply
```

- Always review dry-run `results` before passing `--apply`.
- On transient failure/timeout, retry with the **exact same `operationId` and payload** so Voi's ledger replays idempotently.
- `--apply` automatically updates `~/.config/voi-nai/state.json` (checkpoints + run history, mode `0600`, zero PII/secrets).

### 6. Report Summary

Run `python3 "$SUBMIT" summary --config "$CFG"` and summarize counts per source (`created`, `updated`, `unchanged`, `needs_review`, `rejected`, rechecks handled, and any skipped undated posts). Never include tokens or raw personal phone numbers in the summary.
