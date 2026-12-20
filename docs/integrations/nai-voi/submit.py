#!/usr/bin/env python3
"""Voi HTTP handoff client for Nai (schemaVersion 3) with local checkpoint & run log.

Zero external dependencies; never prints credentials or stores raw post content/PII in state.
"""
import argparse
import datetime as dt
import email.utils
import json
import os
from pathlib import Path
import random
import re
import sys
import time
import unicodedata
import urllib.error
import urllib.parse
import urllib.request

VALID_SKILL_LEVELS = {
    "OPEN",
    "NEWBIE",
    "YEU",
    "TBY",
    "TB_MINUS",
    "TB",
    "TB_PLUS",
    "TBK",
    "KHA",
}

MAX_SEEN_POSTS_PER_SOURCE = 200
MAX_RUN_HISTORY = 50

VENUE_NOISE_TOKENS = {
    "san",
    "cau",
    "long",
    "clb",
    "club",
    "badminton",
    "nha",
    "thi",
    "dau",
    "quan",
    "phuong",
    "duong",
    "tp",
    "hcm",
    "tphcm",
}


def normalize_vn_phone(raw):
    if not isinstance(raw, str):
        return None
    digits = re.sub(r"[^0-9+]", "", raw.strip())
    if digits.startswith("+84"):
        digits = "0" + digits[3:]
    elif digits.startswith("84") and len(digits) >= 10:
        digits = "0" + digits[2:]
    digits = re.sub(r"[^0-9]", "", digits)
    if re.fullmatch(r"0[0-9]{8,10}", digits):
        return digits
    return None


def normalize_venue_token(text):
    if not isinstance(text, str) or not text.strip():
        return ""
    decomposed = unicodedata.normalize("NFD", text)
    stripped = "".join(ch for ch in decomposed if unicodedata.category(ch) != "Mn")
    stripped = stripped.replace("đ", "d").replace("Đ", "D").lower()
    stripped = re.sub(r"\bthe\s*b\b", "theb", stripped)
    stripped = re.sub(r"^(?:san\s+)?cau\s+long\s+|^san\s+|^clb\s+cau\s+long\s+", "", stripped)
    stripped = re.sub(r"[^a-z0-9]+", " ", stripped).strip()
    return re.sub(r"\s+", " ", stripped)


def significant_venue_tokens(name):
    return [tok for tok in normalize_venue_token(name).split(" ") if tok and tok not in VENUE_NOISE_TOKENS]


def venues_likely_same(a_id, a_name, b_id, b_name):
    if a_id and b_id and a_id == b_id:
        return True
    a_tokens = significant_venue_tokens(a_name)
    b_tokens = significant_venue_tokens(b_name)
    if not a_tokens or not b_tokens:
        return False
    set_a, set_b = set(a_tokens), set(b_tokens)
    smaller, larger = (set_a, set_b) if len(set_a) <= len(set_b) else (set_b, set_a)
    if not any(len(tok) >= 3 for tok in smaller):
        return False
    return smaller.issubset(larger)


def canonical_start_minute(iso_str):
    if not isinstance(iso_str, str) or not iso_str.strip():
        return None
    raw = iso_str.strip()
    if raw.endswith("Z"):
        raw = raw[:-1] + "+00:00"
    try:
        parsed = dt.datetime.fromisoformat(raw)
    except ValueError:
        return None
    if parsed.tzinfo is None:
        parsed = parsed.replace(tzinfo=dt.timezone.utc)
    return int(parsed.astimezone(dt.timezone.utc).timestamp() // 60)


def dedupe_batch_files(batch_paths, *, catalog=None, recheck=None, state=None):
    """Deduplicates cross-posts/re-posts by (hostPhone, venue, startsAt) across batch files.

    Preserves updates to already-published post IDs from recheck, drops duplicate cross-posts
    (recording their post IDs in state.seenPostIds without storing any PII), and rewrites or
    removes emptied batch files atomically with mode 0600.
    """
    venue_names = {}
    if isinstance(catalog, dict):
        for v in catalog.get("venues", []):
            if isinstance(v, dict) and v.get("id") and v.get("name"):
                venue_names[v["id"]] = v["name"]

    known_posts = set()
    active_sessions = []
    if isinstance(recheck, dict):
        for sid, listings in recheck.items():
            if not isinstance(listings, list):
                continue
            for entry in listings:
                if not isinstance(entry, dict):
                    continue
                pid = entry.get("sourcePostId")
                if sid and pid:
                    known_posts.add((str(sid), str(pid)))
                if entry.get("sourceStatus") in {"DELETED", "CANCELLED"}:
                    continue
                phone = normalize_vn_phone(entry.get("hostPhone"))
                start_min = canonical_start_minute(entry.get("startsAt"))
                v = entry.get("venue") or {}
                vid = v.get("id")
                vname = v.get("name") or (venue_names.get(vid) if vid else "")
                if phone and start_min is not None and (vid or vname):
                    active_sessions.append((phone, start_min, vid, vname))

    kept_total = 0
    dropped_total = 0
    remaining_files = 0
    dropped_posts_by_source = {}

    for raw_path in batch_paths:
        path = Path(raw_path).expanduser()
        payload = load_json(path)
        items = payload.get("items", [])
        kept_items = []
        for item in items:
            if not isinstance(item, dict) or item.get("action") != "UPSERT":
                kept_items.append(item)
                continue
            sid = str(item.get("sourceId") or "")
            pid = str(item.get("sourcePostId") or "")
            listing = item.get("listing") or {}
            phone = normalize_vn_phone(listing.get("hostPhone"))
            start_min = canonical_start_minute(listing.get("startsAt"))
            vid = listing.get("venueId")
            vobj = listing.get("venue") if isinstance(listing.get("venue"), dict) else {}
            vname = vobj.get("name") or (venue_names.get(vid) if vid else "")

            if (sid, pid) in known_posts:
                kept_items.append(item)
                if phone and start_min is not None and (vid or vname):
                    active_sessions.append((phone, start_min, vid, vname))
                continue

            is_dup = False
            if phone and start_min is not None and (vid or vname):
                for s_phone, s_min, s_vid, s_vname in active_sessions:
                    if s_phone == phone and s_min == start_min and venues_likely_same(vid, vname, s_vid, s_vname):
                        is_dup = True
                        break
            if is_dup:
                dropped_total += 1
                if sid and pid:
                    dropped_posts_by_source.setdefault(sid, []).append(pid)
            else:
                kept_items.append(item)
                if phone and start_min is not None and (vid or vname):
                    active_sessions.append((phone, start_min, vid, vname))

        kept_total += len(kept_items)
        if not kept_items:
            path.unlink(missing_ok=True)
        else:
            remaining_files += 1
            if len(kept_items) != len(items):
                payload["items"] = kept_items
                save_state(path, payload)

    if isinstance(state, dict) and dropped_posts_by_source:
        sources_state = state.setdefault("sources", {})
        for sid, pids in dropped_posts_by_source.items():
            entry = sources_state.setdefault(
                sid,
                {
                    "lastRunAt": None,
                    "lastSuccessAt": None,
                    "lastRunId": None,
                    "lastPostId": None,
                    "seenPostIds": [],
                    "consecutiveFailures": 0,
                },
            )
            existing = [p for p in entry.get("seenPostIds", []) if p not in pids]
            entry["seenPostIds"] = (existing + list(dict.fromkeys(pids)))[-MAX_SEEN_POSTS_PER_SOURCE:]

    return {"kept": kept_total, "dropped": dropped_total, "filesRemaining": remaining_files}


class NoRedirect(urllib.request.HTTPRedirectHandler):
    def redirect_request(self, req, fp, code, msg, headers, newurl):
        return None


def utc_now_iso():
    return dt.datetime.now(dt.timezone.utc).replace(microsecond=0).isoformat().replace("+00:00", "Z")


def load_json(path):
    with open(Path(path).expanduser(), encoding="utf-8") as stream:
        return json.load(stream)


def resolve_state_path(args, config):
    raw = getattr(args, "state_file", None) or config.get("stateFile")
    return Path(raw).expanduser() if raw else None


def load_state(state_path):
    if not state_path or not state_path.exists():
        return {"version": 1, "sources": {}, "runs": []}
    data = load_json(state_path)
    if not isinstance(data, dict):
        return {"version": 1, "sources": {}, "runs": []}
    data.setdefault("version", 1)
    data.setdefault("sources", {})
    data.setdefault("runs", [])
    return data


def save_state(state_path, state):
    """Atomically writes mode-0600 local checkpoint/run-log JSON (never stores secrets or PII)."""
    state_path.parent.mkdir(parents=True, exist_ok=True)
    tmp_path = state_path.with_suffix(state_path.suffix + ".tmp")
    encoded = json.dumps(state, ensure_ascii=False, indent=2) + "\n"
    fd = os.open(tmp_path, os.O_WRONLY | os.O_CREAT | os.O_TRUNC, 0o600)
    try:
        with os.fdopen(fd, "w", encoding="utf-8") as handle:
            handle.write(encoded)
    except Exception:
        tmp_path.unlink(missing_ok=True)
        raise
    os.replace(tmp_path, state_path)
    try:
        os.chmod(state_path, 0o600)
    except OSError:
        pass


def record_batch_run(state, payload, results, *, verification_errors=False, now_iso=None):
    """Updates per-source checkpoints and bounded run history after an applied batch."""
    now = now_iso or utc_now_iso()
    items = payload.get("items", [])
    items_by_index = {idx: item for idx, item in enumerate(items)}
    items_by_op = {item.get("operationId"): item for item in items if item.get("operationId")}

    outcome_counts = {}
    per_source_posts = {}
    per_source_failures = {}

    for res in results:
        outcome = str(res.get("outcome") or "unknown")
        outcome_counts[outcome] = outcome_counts.get(outcome, 0) + 1
        item = items_by_op.get(res.get("operationId")) or items_by_index.get(res.get("index"))
        if not item:
            continue
        source_id = item.get("sourceId")
        post_id = item.get("sourcePostId")
        if not source_id:
            continue
        if outcome in {"rejected", "retryable_error"}:
            per_source_failures[source_id] = per_source_failures.get(source_id, 0) + 1
        elif post_id:
            per_source_posts.setdefault(source_id, []).append(str(post_id))

    sources_state = state.setdefault("sources", {})
    touched_sources = sorted({item.get("sourceId") for item in items if item.get("sourceId")})
    for source_id in touched_sources:
        entry = sources_state.setdefault(
            source_id,
            {
                "lastRunAt": None,
                "lastSuccessAt": None,
                "lastRunId": None,
                "lastPostId": None,
                "seenPostIds": [],
                "consecutiveFailures": 0,
            },
        )
        entry["lastRunAt"] = now
        entry["lastRunId"] = payload.get("runId")
        new_posts = per_source_posts.get(source_id, [])
        if new_posts:
            # Preserve newest posts in a bounded deduplicated ring buffer
            existing = [p for p in entry.get("seenPostIds", []) if p not in new_posts]
            combined = (existing + list(dict.fromkeys(new_posts)))[-MAX_SEEN_POSTS_PER_SOURCE:]
            entry["seenPostIds"] = combined
            entry["lastPostId"] = combined[-1]
        if per_source_failures.get(source_id, 0) > 0:
            entry["consecutiveFailures"] = int(entry.get("consecutiveFailures", 0)) + 1
        else:
            entry["lastSuccessAt"] = now
            entry["consecutiveFailures"] = 0

    run_record = {
        "runId": payload.get("runId"),
        "at": now,
        "itemCount": len(items),
        "sources": touched_sources,
        "outcomes": outcome_counts,
        "verificationErrors": bool(verification_errors),
    }
    runs = state.setdefault("runs", [])
    runs.append(run_record)
    if len(runs) > MAX_RUN_HISTORY:
        del runs[:-MAX_RUN_HISTORY]
    return run_record


def build_summary(state, config):
    configured = [source["sourceId"] for source in config.get("sources", []) if source.get("sourceId")]
    sources_state = state.get("sources", {})
    sources_report = []
    for source_id in configured:
        entry = sources_state.get(source_id) or {}
        sources_report.append(
            {
                "sourceId": source_id,
                "lastRunAt": entry.get("lastRunAt"),
                "lastSuccessAt": entry.get("lastSuccessAt"),
                "lastPostId": entry.get("lastPostId"),
                "seenCount": len(entry.get("seenPostIds", [])),
                "consecutiveFailures": entry.get("consecutiveFailures", 0),
            }
        )
    recent_runs = state.get("runs", [])[-10:]
    return {
        "configuredSources": len(configured),
        "sources": sources_report,
        "recentRuns": recent_runs,
    }


def origin_url(value):
    parsed = urllib.parse.urlsplit(value)
    local = parsed.scheme == "http" and parsed.hostname in {"localhost", "127.0.0.1", "::1"}
    if (
        (parsed.scheme != "https" and not local)
        or not parsed.hostname
        or parsed.username
        or parsed.password
        or parsed.path not in {"", "/"}
        or parsed.query
        or parsed.fragment
    ):
        raise ValueError("apiOrigin must be an HTTPS origin (HTTP localhost allowed for development)")
    return value.rstrip("/")


def check_payload(payload, config):
    """Preflight identity/scope checks for Voi schemaVersion 3."""
    version = payload.get("schemaVersion")
    if set(payload) - {"schemaVersion", "runId", "dryRun", "items"} or type(version) is not int or version != 3:
        raise ValueError("Use a Voi schemaVersion=3 batch envelope")
    if not isinstance(payload.get("runId"), str) or not 1 <= len(payload["runId"]) <= 128:
        raise ValueError("runId is required (1..128 characters)")
    items = payload.get("items")
    if not isinstance(items, list) or not 1 <= len(items) <= 25:
        raise ValueError("Each payload must contain 1..25 items")
    sources = {source["sourceId"]: source for source in config.get("sources", [])}
    areas = {area["code"] for area in config.get("areas", [])}
    operations = set()
    for index, item in enumerate(items):
        if not isinstance(item, dict):
            raise ValueError(f"Item {index}: object required")
        operation = item.get("operationId")
        if not isinstance(operation, str) or not 1 <= len(operation) <= 128 or operation in operations:
            raise ValueError(f"Item {index}: operationId missing, too long, or duplicated")
        operations.add(operation)
        source = sources.get(item.get("sourceId"))
        if not source or not re.fullmatch(r"[0-9]+", str(source.get("externalGroupId", ""))):
            raise ValueError(f"Item {index}: source missing from runtime config, or group ID is not numeric")
        post = item.get("sourcePostId", "")
        if not isinstance(post, str) or not re.fullmatch(r"[0-9]{1,40}", post):
            raise ValueError(f"Item {index}: numeric sourcePostId required")
        expected_path = f"/groups/{source['externalGroupId']}/posts/{post}/"
        url = urllib.parse.urlsplit(item.get("sourceUrl", ""))
        alternate = expected_path.replace("/posts/", "/permalink/")
        if (
            url.scheme != "https"
            or url.hostname not in {"facebook.com", "www.facebook.com", "m.facebook.com", "mbasic.facebook.com"}
            or url.username
            or url.password
            or url.port
            or url.path.rstrip("/") not in {expected_path.rstrip("/"), alternate.rstrip("/")}
        ):
            raise ValueError(f"Item {index}: sourceUrl must use configured numeric group ID and matching post ID")
        action = item.get("action")
        if action not in {"UPSERT", "SOURCE_DELETED"}:
            raise ValueError(f"Item {index}: invalid action")
        if action == "UPSERT":
            listing = item.get("listing")
            if not isinstance(listing, dict):
                raise ValueError(f"Item {index}: listing object required")
            if not isinstance(listing.get("startsAt"), str) or not listing["startsAt"].strip():
                raise ValueError(f"Item {index}: startsAt is required (skip undated posts)")
            venue_id = listing.get("venueId")
            venue_obj = listing.get("venue")
            if not venue_id and not isinstance(venue_obj, dict):
                raise ValueError(f"Item {index}: either venueId or venue proposal object is required")
            if venue_obj is not None:
                if not isinstance(venue_obj, dict) or not isinstance(venue_obj.get("name"), str) or not venue_obj["name"].strip():
                    raise ValueError(f"Item {index}: venue.name is required when proposing a new venue")
                area_code = venue_obj.get("areaCode")
                if area_code is not None and areas and area_code not in areas:
                    raise ValueError(f"Item {index}: venue.areaCode not configured")
            skill_levels = listing.get("skillLevels")
            if not isinstance(skill_levels, list) or not skill_levels or not all(s in VALID_SKILL_LEVELS for s in skill_levels):
                raise ValueError(f"Item {index}: skillLevels must be a non-empty list of valid VN skill codes")
            image_urls = listing.get("imageUrls")
            if image_urls is not None:
                if not isinstance(image_urls, list) or len(image_urls) > 4:
                    raise ValueError(f"Item {index}: imageUrls must be a list of at most 4 HTTPS URLs")
                for img in image_urls:
                    if not isinstance(img, str) or not 1 <= len(img) <= 2000:
                        raise ValueError(f"Item {index}: imageUrls entries must be non-empty HTTPS URLs")
                    parsed_img = urllib.parse.urlsplit(img)
                    if parsed_img.scheme != "https" or not parsed_img.hostname or parsed_img.username or parsed_img.password:
                        raise ValueError(f"Item {index}: imageUrls must contain valid HTTPS URLs without credentials")
    if len(json.dumps(payload, ensure_ascii=False).encode()) > 1024 * 1024:
        raise ValueError("Payload exceeds API's 1 MiB limit")


def retry_delay(attempt, retry_after):
    delays = (2, 5, 15, 30, 60)
    delay = delays[min(attempt, 4)] + random.uniform(0, 1)
    if retry_after:
        try:
            server_delay = float(retry_after)
        except ValueError:
            try:
                when = email.utils.parsedate_to_datetime(retry_after)
                server_delay = (when - dt.datetime.now(dt.timezone.utc)).total_seconds()
            except (ValueError, TypeError, OverflowError):
                server_delay = 0
        delay = max(delay, server_delay)
    return max(0, delay)


def request_json(origin, token, method, path, payload=None):
    data = None if payload is None else json.dumps(payload, ensure_ascii=False, separators=(",", ":")).encode()
    opener = urllib.request.build_opener(NoRedirect)
    for attempt in range(6):
        retry_after = None
        transient = False
        req = urllib.request.Request(
            origin + path,
            data=data,
            method=method,
            headers={
                "Authorization": f"Bearer {token}",
                "Content-Type": "application/json",
                "Accept": "application/json",
            },
        )
        try:
            with opener.open(req, timeout=35) as response:
                body = json.load(response)
            transient = isinstance(body, dict) and any(
                item.get("outcome") == "retryable_error" for item in body.get("results", [])
            )
            if not transient or attempt == 5:
                return body
        except urllib.error.HTTPError as error:
            transient = error.code == 429 or 500 <= error.code <= 599
            retry_after = error.headers.get("Retry-After")
            if not transient or attempt == 5:
                raise ValueError(f"API HTTP {error.code}; no credentials or response body printed") from None
        except (urllib.error.URLError, TimeoutError, ConnectionError, OSError):
            transient = True
            if attempt == 5:
                raise ValueError("Network failure after bounded retries; keep original payload for later replay") from None
        if transient:
            delay = retry_delay(attempt, retry_after)
            print(f"Transient API result; retry {attempt + 1}/5 after {delay:.1f}s using unchanged payload", file=sys.stderr)
            time.sleep(delay)
    raise ValueError("Retry limit reached")


def read_token(args):
    token = (
        Path(args.key_file).expanduser().read_text(encoding="utf-8").strip()
        if args.key_file
        else os.environ.get("VOI_INTEGRATION_KEY", "").strip()
    )
    if not re.fullmatch(r"voi_int\.[\w-]+\.[\w-]+", token):
        raise ValueError("A valid --key-file or VOI_INTEGRATION_KEY is required")
    return token


def print_result(value):
    print(json.dumps(value, ensure_ascii=False, indent=2))


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("command", choices=["validate", "dedupe", "batch", "get", "recheck", "catalog", "state", "summary"])
    parser.add_argument("--config", required=True)
    parser.add_argument("--key-file", help="Secret file; alternatively VOI_INTEGRATION_KEY")
    parser.add_argument("--state-file", help="Local checkpoint & run-log JSON path (overrides config.stateFile)")
    parser.add_argument("--file", help="Prepared Voi batch JSON")
    parser.add_argument("--files", nargs="+", help="Prepared Voi batch JSON files for dedupe")
    parser.add_argument("--catalog-file", help="Pre-fetched catalog.json path for dedupe")
    parser.add_argument("--recheck-file", help="Pre-fetched recheck.json path for dedupe")
    parser.add_argument("--apply", action="store_true", help="Apply batch; default is dryRun")
    parser.add_argument("--id", help="Voi listing ID for get")
    parser.add_argument("--source-id", help="Configured source ID for recheck/state")
    parser.add_argument("--last-post-id", help="Manually record last seen numeric post ID for --source-id in state")
    parser.add_argument("--cursor", help="Unmodified nextCursor for recheck pagination")
    args = parser.parse_args()
    config = load_json(args.config)
    state_path = resolve_state_path(args, config)

    if args.command == "state":
        state = load_state(state_path)
        if args.last_post_id:
            if not args.source_id:
                raise ValueError("--source-id required with --last-post-id")
            if not re.fullmatch(r"[0-9]{1,40}", args.last_post_id):
                raise ValueError("--last-post-id must be numeric")
            if not state_path:
                raise ValueError("--state-file or config.stateFile required to write state")
            entry = state.setdefault("sources", {}).setdefault(
                args.source_id,
                {"lastRunAt": None, "lastSuccessAt": None, "lastRunId": None, "lastPostId": None, "seenPostIds": [], "consecutiveFailures": 0},
            )
            entry["lastPostId"] = args.last_post_id
            if args.last_post_id not in entry["seenPostIds"]:
                entry["seenPostIds"] = (entry["seenPostIds"] + [args.last_post_id])[-MAX_SEEN_POSTS_PER_SOURCE:]
            entry["lastRunAt"] = utc_now_iso()
            save_state(state_path, state)
        if args.source_id:
            print_result({"sourceId": args.source_id, "checkpoint": state.get("sources", {}).get(args.source_id)})
        else:
            print_result(state)
        return 0

    if args.command == "summary":
        state = load_state(state_path)
        print_result(build_summary(state, config))
        return 0

    if args.command == "dedupe":
        batch_files = args.files or ([args.file] if args.file else [])
        if not batch_files:
            raise ValueError("--files or --file required for dedupe")
        catalog = load_json(args.catalog_file) if args.catalog_file and Path(args.catalog_file).expanduser().exists() else None
        recheck = load_json(args.recheck_file) if args.recheck_file and Path(args.recheck_file).expanduser().exists() else None
        state = load_state(state_path) if state_path is not None else None
        report = dedupe_batch_files(batch_files, catalog=catalog, recheck=recheck, state=state)
        if state_path is not None and report["dropped"] > 0:
            save_state(state_path, state)
        print_result(report)
        return 0

    origin = origin_url(config.get("apiOrigin", "https://api-voi.up.railway.app"))
    if args.command in {"batch", "validate"}:
        if not args.file:
            raise ValueError("--file required")
        payload = load_json(args.file)
        check_payload(payload, config)
        if args.command == "validate":
            print_result({"preflightValid": True, "items": len(payload["items"]), "note": "No network call; full validation happens during API dryRun"})
            return 0
    token = read_token(args)
    base = "/v1/integrations/community-listings"
    if args.command == "catalog":
        print_result(request_json(origin, token, "GET", base + "/catalog"))
        return 0
    if args.command == "get":
        if not args.id:
            raise ValueError("--id required")
        print_result(request_json(origin, token, "GET", base + "/" + urllib.parse.quote(args.id, safe="")))
        return 0
    if args.command == "recheck":
        if args.source_id not in {source["sourceId"] for source in config.get("sources", [])}:
            raise ValueError("--source-id must be in runtime config")
        query = {"sourceId": args.source_id, "needsRecheck": "true", "limit": "25"}
        if args.cursor:
            query["cursor"] = args.cursor
        print_result(request_json(origin, token, "GET", base + "?" + urllib.parse.urlencode(query)))
        return 0
    payload["dryRun"] = not args.apply
    response = request_json(origin, token, "POST", base + "/batch", payload)
    if not isinstance(response, dict) or not isinstance(response.get("results"), list):
        raise ValueError("Unexpected API response shape; no response body printed")
    safe_keys = {
        "index",
        "operationId",
        "outcome",
        "replayed",
        "listingId",
        "venueId",
        "publicationStatus",
        "effectiveStatus",
        "publicUrl",
        "warnings",
        "errors",
    }
    results = [{key: value for key, value in item.items() if key in safe_keys} for item in response["results"]]
    print_result({"runId": response.get("runId"), "dryRun": response.get("dryRun"), "results": results})
    verification_errors = False
    if args.apply:
        for listing_id in dict.fromkeys(item.get("listingId") for item in results if item.get("listingId")):
            try:
                detail = request_json(origin, token, "GET", base + "/" + urllib.parse.quote(listing_id, safe=""))
                print_result({"verified": detail.get("listing", {})})
            except ValueError as error:
                verification_errors = True
                print(f"Listing {listing_id}: verification pending ({error})", file=sys.stderr)
        if state_path is not None:
            state = load_state(state_path)
            record_batch_run(state, payload, results, verification_errors=verification_errors)
            save_state(state_path, state)
    return int(verification_errors or any(item.get("outcome") in {"rejected", "retryable_error"} for item in results))


if __name__ == "__main__":
    try:
        sys.exit(main())
    except (ValueError, KeyError, TypeError, OSError, json.JSONDecodeError) as error:
        print(f"Voi client: {error}", file=sys.stderr)
        sys.exit(1)
