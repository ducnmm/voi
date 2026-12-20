---
name: voi-community-scan
description: Scan configured Vietnamese badminton Facebook groups in persistent Nai Chromium via fast DOM extraction, normalize posts to Voi Contract v3, and write validated batch files for deterministic submission
match:
  origins: ["https://www.facebook.com", "https://m.facebook.com"]
  keywords: ["voi", "badminton", "cầu lông", "kèo", "community-listings", "vãng lai"]
secrets: ["fb_pw"]
version: 3
---

# Voi Community Scan Playbook (Nai Hot Skill v3)

Collect upcoming Vietnamese badminton drop-in posts from configured Facebook groups and produce validated **Contract v3** batch JSON files in `/home/nai/.config/voi-nai/run/batch-*.json`.

> **Two-stage security boundary:** `run-nai-scan.sh` pre-fetches the Voi catalog, checkpoint state, and recheck queue on the host BEFORE this skill runs, and performs the authenticated API `batch` / `--apply` upload AFTER this skill exits. This agent **never reads `voi-key`** and **never makes authenticated POSTs** — it only browses Facebook read-only, writes local batch JSON files, and runs offline `submit.py validate`.

## Mounted Paths Inside Nai Box

- Runtime config: `/home/nai/.config/voi-nai/runtime.json`
- Pre-fetched inputs (written by `run-nai-scan.sh`):
  - `/home/nai/.config/voi-nai/run/catalog.json` (9 `levels`, valid `areas`, 38+ `VERIFIED` `venues` with aliases)
  - `/home/nai/.config/voi-nai/run/state.json` (per-source `seenPostIds` and `lastPostId`)
  - `/home/nai/.config/voi-nai/run/recheck.json` (per-source listings needing freshness recheck)
- Output directory for validated batches:
  - `/home/nai/.config/voi-nai/run/batch-1.json`, `batch-2.json`, ... (max 25 items per file)
- Offline preflight validator: `/workspace/docs/integrations/nai-voi/submit.py validate`

## Hard Safety & Data Rules

- **Never** read or print `voi-key`, passwords, cookies, or personal tokens.
- **Never** attempt to solve or bypass a CAPTCHA, 2FA challenge, or Facebook security checkpoint. Immediately call `ask_human` so the operator completes it in Live Viewer / `Nai.app`, then resume on Hand Back.
- **Never** message, comment on, react to, or post in Facebook groups. Read-only browsing only.
- **Never** invent dates, skill levels, branches, or GPS coordinates.
- **Strictly respect configured `areas` in `runtime.json`:** If `runtime.json` limits `areas` (e.g. `["hcm"]` only), **SKIP** every post located outside those configured areas (for example, when `areas` is `hcm` only, keep only TP. Hồ Chí Minh / TP. Thủ Đức / districts of TP.HCM and skip Hà Nội, Đà Nẵng, Bình Dương, Đồng Nai, and other provinces). Always set `venue.areaCode` to a configured area code when proposing a new venue.
- **Deduplicate cross-posts before writing batches:** Hosts frequently cross-post the exact same session into multiple groups or re-post it in the same group. If two posts share the same `(hostPhone, venue, startsAt)` across any scanned groups or with an active item in `recheck.json`, keep **only ONE** canonical post (prefer the existing `recheck.json` post if already published, otherwise the richest/newest post) and skip the duplicate cross-posts.

## Step-by-Step Execution Loop

### 1. Read Pre-Fetched Catalog, Checkpoints & Recheck Queue (`shell`)

Read `/home/nai/.config/voi-nai/runtime.json` and `/home/nai/.config/voi-nai/run/{catalog,state,recheck}.json`.

### 2. Verify Authenticated Facebook Session (`pages` + `snapshot`)

1. Call `pages(action="list")` and select or open a tab on `https://www.facebook.com/`.
2. Call `snapshot(interactive_only=false, wait_ms=2000)`.
3. If a password prompt is shown and `fb_pw` secret is configured (`inspect(what="secrets")`), fill `$secret:fb_pw`. If 2FA, CAPTCHA, or checkpoint appears, **immediately call `ask_human`** and wait for Hand Back.

### 3. Fast Deep Group Scan via `inspect(what="eval")`

Facebook virtualizes its feed (removing earlier DOM nodes as you scroll) and often lazily binds numeric post IDs on timestamp links until hovered. Follow this exact loop for each source in `runtime.json`:

1. Navigate to `https://www.facebook.com/groups/<externalGroupId>/?sorting_setting=CHRONOLOGICAL` and wait ~2.5s.
2. Perform **4 incremental screen captures** (capture visible `[role="article"]` nodes BEFORE scrolling `window.scrollBy(0, 1400)` each time, accumulating into a `window.__voiPosts` map so virtualized earlier posts are never lost!).
3. On each screen before scrolling:
   - Click visible `"Xem thêm"` / `"See more"` buttons inside top-level `[role="article"]` elements so truncated addresses, fees, and phone numbers expand.
   - Dispatch `pointerover` / `mouseover` / `focus` on timestamp `a` elements inside each article to trigger Facebook's lazy `href` binding for `/posts/<id>/` or `/permalink/<id>/`.
   - Extract: `postId`, `author` (first header link/strong text), full expanded `text`, regex-matched Vietnamese mobile/Zalo `phones`, and up to 4 candidate court `imgs` (`scontent` URLs with `naturalWidth >= 380 && naturalHeight >= 250`, excluding QR/avatar images).
4. **Target coverage:** Collect **all** clear upcoming badminton recruitment posts per group **inside the configured `areas`** (typically 4–12 per active group). Skip posts already in `seenPostIds` unless they are in `recheck.json`, their status (`FULL`/`CANCELLED`) changed, or key public fields (`hostPhone`, `organizerName`, `feeVnd`, `imageUrls`) were missing on the previous pass.

### 4. Process Recheck Queue

For each listing in `/home/nai/.config/voi-nai/run/recheck.json`:
- Open its `sourceUrl` (or inspect it if already captured during the group scroll) and verify status (`RECRUITING`, `FULL`, `CANCELLED`) plus any previously missing public contact (`hostPhone`), `organizerName`, `feeVnd`, or court `imageUrls`.
- Emit an `UPSERT` item with a fresh `operationId` and current `observedAt`.
- Emit `"action": "SOURCE_DELETED"` **only** when Facebook explicitly confirms deletion while authenticated.

### 5. Normalize Strictly to Contract v3 (`docs/integrations/nai-voi/API-CONTRACT.md`)

For every valid badminton post:
- `sourcePostId`: exact numeric post ID (`[0-9]{1,40}`).
- `sourceUrl`: canonical `https://www.facebook.com/groups/<externalGroupId>/posts/<postId>/`.
- `observedAt`: current ISO-8601 timestamp with `+07:00`.
- `startsAt` **(REQUIRED)**: concrete future ISO-8601 datetime (`+07:00`) relative to current Vietnam time (`Asia/Ho_Chi_Minh`). For multi-slot posts, use the earliest upcoming concrete slot and note remaining slots in `description`. **Skip undated posts.**
- `endsAt`: ISO-8601 (`+07:00`) or `null`.
- **Venue (Strategy A → B):** Match against `catalog.json` `venues` (including `aliases`, `district`, `areaCode`) → set `venueId` and `venue: null`; else set `venueId: null` and `venue: { name, address, district, areaCode }`.
- `skillLevels`: non-empty array from `["OPEN", "NEWBIE", "YEU", "TBY", "TB_MINUS", "TB", "TB_PLUS", "TBK", "KHA"]` (`["OPEN"]` if unspecified).
- `hostPhone`: single Vietnamese mobile/Zalo number (`"0909123456"`) published in the recruitment post for players to contact the host, or `null` if none stated.
- `organizerName`: post author display name or `null`.
- `feeVnd`: integer VND when one clear per-player price exists; if male/female prices differ or split-at-court or omitted → `null`.
- `requestedPlayers`: integer slot count or `null`.
- `description`: concise clean summary (max 2,000 chars, stripped of Facebook UI labels).
- `imageUrls`: up to 4 real court/play HTTPS URLs (skip QR codes, bank screenshots, memes, text flyers).
- `sourceStatus`: `"RECRUITING"`, `"FULL"`, `"CANCELLED"`, or `"UNKNOWN"`.

### 6. Write & Offline-Validate Output Batches (`shell`)

Write chunked files (max **25 items** per file) to `/home/nai/.config/voi-nai/run/batch-1.json`, `batch-2.json`, ... with `schemaVersion: 3`, `runId: "nai-YYYY-MM-DDTHH:MM:SSZ"`, `dryRun: true`, and unique UUID `operationId` per item.

Validate every batch offline (no network call):

```sh
for f in /home/nai/.config/voi-nai/run/batch-*.json; do
  python3 /workspace/docs/integrations/nai-voi/submit.py validate \
    --config /home/nai/.config/voi-nai/runtime.json \
    --file "$f"
done
```

Fix any preflight validation error before finishing, then output a concise summary table (counts per group, verified venues, items with phone/fee/images, and any skipped posts — never print raw phone numbers or tokens). Do **NOT** call `submit.py batch`; `run-nai-scan.sh` will dry-run and apply the validated files on the host automatically.
