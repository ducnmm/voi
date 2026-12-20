import assert from "node:assert/strict";
import test from "node:test";
import {
  CommunityBatchSchema,
  CommunityIngestItemSchema,
  CreateSessionSchema,
  formatFeeVnd,
  formatSkillLevels,
  normalizeSkillLevels,
  normalizeVnPhone,
  RegisterPushDeviceSchema,
  SKILL_LEVELS,
} from "../dist/index.js";

test("skill level normalization and range formatting", () => {
  assert.equal(SKILL_LEVELS.length, 9);
  assert.deepEqual(normalizeSkillLevels(["TB", "TBY", "TB_MINUS", "TB"]), [
    "TBY",
    "TB_MINUS",
    "TB",
  ]);
  assert.deepEqual(normalizeSkillLevels(["OPEN", "TB"]), ["OPEN"]);
  assert.equal(formatSkillLevels(["OPEN"]), "Mọi trình độ");
  assert.equal(formatSkillLevels(["TBY", "TB_MINUS", "TB"]), "TBY – TB");
  assert.equal(formatSkillLevels(["TB_PLUS", "TBK"]), "TB+ – TBK");
  assert.equal(formatSkillLevels(["YEU", "TB", "KHA"]), "Yếu · TB · Khá");
});

test("phone normalization and fee formatting", () => {
  assert.equal(normalizeVnPhone("0901 234 567"), "0901234567");
  assert.equal(normalizeVnPhone("+84 901.234.567"), "0901234567");
  assert.equal(normalizeVnPhone("https://zalo.me/0912345678"), "0912345678");
  assert.equal(normalizeVnPhone("not-a-phone"), null);
  assert.equal(formatFeeVnd(null), "Thương lượng");
  assert.equal(formatFeeVnd(0), "Miễn phí");
  assert.match(formatFeeVnd(75000), /75[.,]000 đ/);
});

test("CreateSessionSchema accepts multi-skill and legacy single skill", () => {
  const multi = CreateSessionSchema.parse({
    startsAt: "2026-12-01T12:00:00Z",
    endsAt: "2026-12-01T14:00:00Z",
    venueName: "Sân Kỳ Hòa",
    courtCount: 2,
    skillLevels: ["TB_PLUS", "TBK"],
  });
  assert.deepEqual(multi.skillLevels, ["TB_PLUS", "TBK"]);

  const single = CreateSessionSchema.parse({
    startsAt: "2026-12-01T12:00:00Z",
    endsAt: "2026-12-01T14:00:00Z",
    venueName: "Sân Kỳ Hòa",
    courtCount: 1,
    skillLevel: "TB",
  });
  assert.deepEqual(single.skillLevels, ["TB"]);
});

test("Community v3 ingest schema requires startsAt and venueId or venue proposal", () => {
  const valid = CommunityIngestItemSchema.safeParse({
    operationId: "op-1",
    sourceId: "src-1",
    sourcePostId: "123456",
    sourceUrl: "https://www.facebook.com/groups/1/posts/123456/",
    observedAt: "2026-12-01T10:00:00+07:00",
    action: "UPSERT",
    listing: {
      startsAt: "2026-12-01T19:00:00+07:00",
      venueId: "venue-hcm-ky-hoa",
      skillLevels: ["TBY", "TB_MINUS", "TB"],
      hostPhone: "0909123456",
    },
  });
  assert.equal(valid.success, true);

  const missingVenue = CommunityIngestItemSchema.safeParse({
    operationId: "op-2",
    sourceId: "src-1",
    sourcePostId: "123456",
    sourceUrl: "https://www.facebook.com/groups/1/posts/123456/",
    observedAt: "2026-12-01T10:00:00+07:00",
    action: "UPSERT",
    listing: {
      startsAt: "2026-12-01T19:00:00+07:00",
      skillLevels: ["TB"],
    },
  });
  assert.equal(missingVenue.success, false);

  const batch = CommunityBatchSchema.safeParse({
    schemaVersion: 3,
    runId: "run-1",
    items: [{}],
  });
  assert.equal(batch.success, true);
});

test("RegisterPushDeviceSchema supports IOS and ANDROID platforms", () => {
  const defaulted = RegisterPushDeviceSchema.parse({
    deviceToken: "device-token-1234567890",
  });
  assert.equal(defaulted.platform, "IOS");

  const android = RegisterPushDeviceSchema.parse({
    deviceToken: "fcm-android-token-1234567890",
    platform: "ANDROID",
    appVersion: "1.0.0",
  });
  assert.equal(android.platform, "ANDROID");
});
