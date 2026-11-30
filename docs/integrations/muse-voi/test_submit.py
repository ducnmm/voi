"""Offline preflight tests for the Muse v3 handoff client."""
import copy
import importlib.util
from pathlib import Path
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
            "runId": "test-run",
            "dryRun": True,
            "items": [
                {
                    "operationId": "test-op",
                    "sourceId": "test-source",
                    "sourcePostId": "67890",
                    "sourceUrl": "https://www.facebook.com/groups/12345/posts/67890/",
                    "observedAt": "2026-12-01T09:00:00+07:00",
                    "action": "UPSERT",
                    "listing": {
                        "startsAt": "2026-12-01T19:00:00+07:00",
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


if __name__ == "__main__":
    unittest.main()
