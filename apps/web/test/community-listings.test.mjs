import { test } from "node:test";
import assert from "node:assert/strict";
import {
  communityDate,
  communityFee,
  communitySkillSummary,
  communitySourceHref,
  communityTime,
  phoneTelHref,
  phoneZaloHref,
} from "../src/lib/community-listings.ts";

const t = (text, values = []) =>
  text.replace(/\{(\d+)\}/g, (_, index) => String(values[Number(index)]));

test("canonical hostPhone safely derives both tel: and zalo.me links", () => {
  assert.equal(phoneTelHref("0901 234 567"), "tel:0901234567");
  assert.equal(phoneZaloHref("0901 234 567"), "https://zalo.me/0901234567");
  assert.equal(phoneTelHref("javascript:alert(1)"), null);
  assert.equal(phoneZaloHref("not-a-phone"), null);
  assert.equal(communitySourceHref("data:text/html,<script>alert(1)</script>"), null);
});

test("fees render Thương lượng for null, Miễn phí for zero, and VND otherwise", () => {
  assert.equal(communityFee({ feeVnd: null }, "vi-VN", t), "Thương lượng");
  assert.equal(communityFee({ feeVnd: 0 }, "vi-VN", t), "Miễn phí");
  assert.match(communityFee({ feeVnd: 80000 }, "vi-VN", t), /80[.,]000/);
});

test("multi-skill ranges format cleanly", () => {
  assert.equal(communitySkillSummary(["TBY", "TB_MINUS", "TB"]), "TBY – TB");
  assert.equal(communitySkillSummary(["TB_PLUS", "TBK"]), "TB+ – TBK");
  assert.equal(communitySkillSummary(["OPEN"]), "Mọi trình độ");
});

test("date and time use the source timezone across midnight", () => {
  const listing = {
    startsAt: "2026-11-10T17:30:00Z",
    endsAt: "2026-11-10T19:00:00Z",
    timeZone: "Asia/Ho_Chi_Minh",
  };
  assert.match(communityDate(listing.startsAt, listing.timeZone, "en-GB"), /11 Nov 2026/);
  assert.equal(communityTime(listing, "en-GB", t), "00:30 – 02:00");
  assert.equal(communityTime({ ...listing, endsAt: null }, "en-GB", t), "Từ 00:30");
});
