"""Offline preflight, checkpoint, and run-log tests for the Nai v3 handoff client."""
import copy
import importlib.util
import os
from pathlib import Path
import stat
import tempfile
import unittest

spec = importlib.util.spec_from_file_location("voi_submit", Path(__file__).with_name("submit.py"))
client = importlib.util.module_from_spec(spec)
spec.loader.exec_module(client)


class PreflightTests(unittest.TestCase):
    def setUp(self):
        self.config = {
            "sources": [{"sourceId": "test-source", "externalGroupId": "12345"}],
            "areas": [{"code": "hcm"}],
        }
        self.payload = {
            "schemaVersion": 3,
            "runId": "nai-test-run",
            "dryRun": True,
            "items": [
                {
                    "operationId": "test-op",
                    "sourceId": "test-source",
                    "sourcePostId": "67890",
                    "sourceUrl": "https://www.facebook.com/groups/12345/posts/67890/",
                    "observedAt": "2026-12-20T09:00:00+07:00",
                    "action": "UPSERT",
                    "listing": {
                        "startsAt": "2026-12-21T19:00:00+07:00",
                        "venueId": "venue-hcm-the-b-hoa-binh",
                        "skillLevels": ["TBY", "TB_MINUS", "TB"],
                        "hostPhone": "0909123456",
                    },
                }
            ],
        }

    def test_v3_strategy_a_valid(self):
        client.check_payload(self.payload, self.config)

    def test_v3_strategy_b_venue_proposal_valid(self):
        self.payload["items"][0]["listing"]["venueId"] = None
        self.payload["items"][0]["listing"]["venue"] = {
            "name": "Sân Cầu Lông Mới",
            "district": "Quận 7",
            "areaCode": "hcm",
        }
        client.check_payload(self.payload, self.config)

    def test_missing_starts_at_is_rejected(self):
        self.payload["items"][0]["listing"]["startsAt"] = None
        with self.assertRaisesRegex(ValueError, "startsAt"):
            client.check_payload(self.payload, self.config)

    def test_missing_venue_is_rejected(self):
        self.payload["items"][0]["listing"]["venueId"] = None
        with self.assertRaisesRegex(ValueError, "venueId"):
            client.check_payload(self.payload, self.config)

    def test_invalid_skill_level_is_rejected(self):
        self.payload["items"][0]["listing"]["skillLevels"] = ["INTERMEDIATE"]
        with self.assertRaisesRegex(ValueError, "skillLevels"):
            client.check_payload(self.payload, self.config)

    def test_old_schema_versions_rejected(self):
        for version in [1, 2, True, "3", None]:
            payload = copy.deepcopy(self.payload)
            payload["schemaVersion"] = version
            with self.assertRaises(ValueError):
                client.check_payload(payload, self.config)

    def test_optional_image_urls_validation(self):
        self.payload["items"][0]["listing"]["imageUrls"] = [
            "https://scontent.example.com/court-1.jpg",
            "https://scontent.example.com/court-2.jpg",
        ]
        client.check_payload(self.payload, self.config)

        too_many = copy.deepcopy(self.payload)
        too_many["items"][0]["listing"]["imageUrls"] = [
            f"https://scontent.example.com/{i}.jpg" for i in range(5)
        ]
        with self.assertRaisesRegex(ValueError, "imageUrls"):
            client.check_payload(too_many, self.config)

        insecure = copy.deepcopy(self.payload)
        insecure["items"][0]["listing"]["imageUrls"] = ["http://insecure.example.com/a.jpg"]
        with self.assertRaisesRegex(ValueError, "imageUrls"):
            client.check_payload(insecure, self.config)


class CheckpointAndRunLogTests(unittest.TestCase):
    def test_record_batch_run_tracks_checkpoint_and_failures_without_pii(self):
        state = {"version": 1, "sources": {}, "runs": []}
        payload = {
            "schemaVersion": 3,
            "runId": "nai-run-1",
            "items": [
                {
                    "operationId": "op-1",
                    "sourceId": "src-hcm",
                    "sourcePostId": "111",
                    "listing": {"hostPhone": "0909123456", "description": "Private note"},
                },
                {
                    "operationId": "op-2",
                    "sourceId": "src-hcm",
                    "sourcePostId": "222",
                    "listing": {"hostPhone": "0912345678"},
                },
            ],
        }
        results = [
            {"index": 0, "operationId": "op-1", "outcome": "created"},
            {"index": 1, "operationId": "op-2", "outcome": "updated"},
        ]

        run = client.record_batch_run(state, payload, results, now_iso="2026-12-20T07:00:00Z")
        self.assertEqual(run["outcomes"], {"created": 1, "updated": 1})
        cp = state["sources"]["src-hcm"]
        self.assertEqual(cp["lastPostId"], "222")
        self.assertEqual(cp["seenPostIds"], ["111", "222"])
        self.assertEqual(cp["consecutiveFailures"], 0)
        self.assertEqual(cp["lastSuccessAt"], "2026-12-20T07:00:00Z")

        # Never stores phone numbers or raw descriptions in state
        serialized = str(state)
        self.assertNotIn("0909123456", serialized)
        self.assertNotIn("Private note", serialized)

        # Consecutive failure increments counter without overwriting lastSuccessAt
        fail_results = [{"index": 0, "operationId": "op-1", "outcome": "rejected"}]
        client.record_batch_run(state, {"runId": "nai-run-2", "items": [payload["items"][0]]}, fail_results, now_iso="2026-12-20T09:00:00Z")
        self.assertEqual(state["sources"]["src-hcm"]["consecutiveFailures"], 1)
        self.assertEqual(state["sources"]["src-hcm"]["lastSuccessAt"], "2026-12-20T07:00:00Z")

    def test_save_and_load_state_enforces_0600_and_summary(self):
        with tempfile.TemporaryDirectory() as tmp:
            state_path = Path(tmp) / "nested" / "state.json"
            state = {"version": 1, "sources": {}, "runs": []}
            client.record_batch_run(
                state,
                {
                    "runId": "nai-run-ok",
                    "items": [{"operationId": "op-9", "sourceId": "src-1", "sourcePostId": "999"}],
                },
                [{"index": 0, "operationId": "op-9", "outcome": "created"}],
                now_iso="2026-12-20T10:00:00Z",
            )
            client.save_state(state_path, state)
            mode = stat.S_IMODE(os.stat(state_path).st_mode)
            self.assertEqual(mode, 0o600)

            reloaded = client.load_state(state_path)
            summary = client.build_summary(reloaded, {"sources": [{"sourceId": "src-1"}]})
            self.assertEqual(summary["configuredSources"], 1)
            self.assertEqual(summary["sources"][0]["lastPostId"], "999")
            self.assertEqual(summary["sources"][0]["seenCount"], 1)
            self.assertEqual(len(summary["recentRuns"]), 1)


class CrossPostDedupeTests(unittest.TestCase):
    def test_dedupes_cross_posts_and_aliases_while_preserving_recheck_and_distinct_branches(self):
        with tempfile.TemporaryDirectory() as tmp:
            b1 = Path(tmp) / "batch-1.json"
            b2 = Path(tmp) / "batch-2.json"
            catalog = {
                "venues": [
                    {"id": "v-theb-hb", "name": "The B – Hòa Bình"},
                    {"id": "v-theb-uvk", "name": "The B – Ung Văn Khiêm"},
                ]
            }
            recheck = {
                "src-a": [
                    {
                        "sourcePostId": "1001",
                        "sourceStatus": "RECRUITING",
                        "startsAt": "2026-12-20T12:00:00.000Z",
                        "hostPhone": "0911872016",
                        "venue": {"id": "v-genz", "name": "Sân Cầu Lông GENZ"},
                    }
                ]
            }
            client.save_state(
                b1,
                {
                    "schemaVersion": 3,
                    "runId": "nai-dedupe-test",
                    "dryRun": True,
                    "items": [
                        # Recheck update for existing post 1001 -> MUST KEEP
                        {
                            "operationId": "op-recheck",
                            "sourceId": "src-a",
                            "sourcePostId": "1001",
                            "action": "UPSERT",
                            "listing": {
                                "startsAt": "2026-12-20T19:00:00+07:00",
                                "venueId": "v-genz",
                                "hostPhone": "0911872016",
                            },
                        },
                        # Cross-post of same host/time/alias venue -> MUST DROP
                        {
                            "operationId": "op-dup-recheck",
                            "sourceId": "src-b",
                            "sourcePostId": "2002",
                            "action": "UPSERT",
                            "listing": {
                                "startsAt": "2026-12-20T19:00:00+07:00",
                                "venueId": None,
                                "venue": {"name": "GENZ PHẠM VĂN CHIÊU", "areaCode": "hcm"},
                                "hostPhone": "+84 911.872.016",
                            },
                        },
                        # Distinct host at same venue & time -> MUST KEEP
                        {
                            "operationId": "op-other-host",
                            "sourceId": "src-a",
                            "sourcePostId": "1003",
                            "action": "UPSERT",
                            "listing": {
                                "startsAt": "2026-12-20T19:00:00+07:00",
                                "venueId": "v-genz",
                                "hostPhone": "0988111222",
                            },
                        },
                        # Same host at branch 1 -> MUST KEEP
                        {
                            "operationId": "op-branch-1",
                            "sourceId": "src-a",
                            "sourcePostId": "1004",
                            "action": "UPSERT",
                            "listing": {
                                "startsAt": "2026-12-20T20:00:00+07:00",
                                "venueId": "v-theb-hb",
                                "hostPhone": "0977000111",
                            },
                        },
                        # Same host at DIFFERENT branch at same time -> MUST KEEP
                        {
                            "operationId": "op-branch-2",
                            "sourceId": "src-b",
                            "sourcePostId": "2005",
                            "action": "UPSERT",
                            "listing": {
                                "startsAt": "2026-12-20T20:00:00+07:00",
                                "venueId": "v-theb-uvk",
                                "hostPhone": "0977000111",
                            },
                        },
                    ],
                },
            )
            # Second batch contains only a duplicate of branch 1 -> whole file removed
            client.save_state(
                b2,
                {
                    "schemaVersion": 3,
                    "runId": "nai-dedupe-test",
                    "dryRun": True,
                    "items": [
                        {
                            "operationId": "op-dup-batch",
                            "sourceId": "src-b",
                            "sourcePostId": "2006",
                            "action": "UPSERT",
                            "listing": {
                                "startsAt": "2026-12-20T13:00:00.000Z",
                                "venueId": "v-theb-hb",
                                "hostPhone": "0977 000 111",
                            },
                        }
                    ],
                },
            )
            state = {"version": 1, "sources": {}, "runs": []}
            report = client.dedupe_batch_files([b1, b2], catalog=catalog, recheck=recheck, state=state)
            self.assertEqual(report, {"kept": 4, "dropped": 2, "filesRemaining": 1})
            self.assertTrue(b1.exists())
            self.assertFalse(b2.exists())
            remaining_ops = [it["operationId"] for it in client.load_json(b1)["items"]]
            self.assertEqual(remaining_ops, ["op-recheck", "op-other-host", "op-branch-1", "op-branch-2"])
            self.assertEqual(state["sources"]["src-b"]["seenPostIds"], ["2002", "2006"])


if __name__ == "__main__":
    unittest.main()
