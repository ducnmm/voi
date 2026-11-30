import { test, expect, type Page } from "@playwright/test";
import { SKILL_LEVEL_LABELS, SKILL_LEVELS } from "@voi/shared";

const BASE = process.env.WEB_UI_BASE_URL ?? "http://127.0.0.1:43388";
const venue = {
  id: "venue-normalized",
  name: "The B – Hòa Bình",
  address: "316 Hòa Bình, Tân Phú",
  district: "Tân Phú",
  areaCode: "hcm",
  areaLabel: "TP. Hồ Chí Minh",
  latitude: 10.7712,
  longitude: 106.6316,
  mapsUrl: "https://www.google.com/maps/search/?api=1&query=The+B+Hoa+Binh",
  imageUrl: null,
  locationVerified: true,
  status: "VERIFIED",
};
const user = {
  id: "normalization-ui-user",
  email: "normalization@example.test",
  displayName: "Normalization QA",
  avatarUrl: null,
  defaultSkillLevel: "OPEN",
};
const listing = {
  id: "normalized-listing",
  title: "Kèo giao lưu tại The B Hòa Bình",
  description: "Tuyển thêm 3 bạn đánh đôi vui vẻ.",
  startsAt: "2030-11-18T12:00:00Z",
  endsAt: "2030-11-18T14:00:00Z",
  timeZone: "Asia/Ho_Chi_Minh",
  venue,
  skillLevels: ["TBY", "TB_MINUS", "TB"],
  feeVnd: null,
  requestedPlayers: 3,
  organizerName: "Chủ kèo QA",
  hostPhone: "0909123456",
  source: {
    id: "source-normalized",
    name: "Nhóm QA",
    platform: "FACEBOOK",
    url: "https://www.facebook.com/groups/123",
  },
  sourceUrl: "https://www.facebook.com/groups/123/posts/456/",
  sourcePostedAt: "2030-11-17T12:00:00Z",
  lastVerifiedAt: "2030-11-18T09:00:00Z",
  effectiveStatus: "OPEN",
  stale: false,
  imageUrls: [],
};

async function mockApi(page: Page, authenticated = false) {
  await page.addInitScript(
    ({ authenticated, user }) => {
      localStorage.setItem("voi.language", "vi");
      localStorage.setItem("voi.theme", "light");
      if (authenticated) {
        localStorage.setItem("voi.token", "synthetic-normalization-ui-token");
        localStorage.setItem(`voi.onboarding.${user.id}`, "done");
      }
    },
    { authenticated, user }
  );
  await page.route("**/api/v1/**", async (route) => {
    const url = new URL(route.request().url());
    const path = url.pathname.replace(/^\/api\/v1/, "");
    const body =
      path === "/me"
        ? { user }
        : path === "/me/badges"
          ? { chats: [], alertsUnread: 0 }
          : path === "/community-listings/skills"
            ? {
                levels: SKILL_LEVELS.map((code, order) => ({
                  code,
                  label: SKILL_LEVEL_LABELS[code],
                  order,
                })),
              }
            : path === "/community-listings/areas"
              ? { areas: [{ code: "hcm", label: "TP. Hồ Chí Minh" }] }
              : path === "/venues"
                ? { venues: [venue] }
                : path === "/community-listings"
                  ? { listings: [listing], nextCursor: null }
                  : path === `/community-listings/${listing.id}`
                    ? { listing }
                    : path === "/groups"
                      ? {
                          groups: [
                            {
                              id: "group-normalization",
                              name: "Nhóm QA",
                              defaultSkillLevel: "OPEN",
                              defaultVenueName: null,
                              memberCount: 1,
                            },
                          ],
                        }
                      : path === "/sessions"
                        ? { sessions: [], nextCursor: null }
                        : {};
    await route.fulfill({
      status: 200,
      contentType: "application/json",
      body: JSON.stringify(body),
    });
  });
}

test("community feed displays multi-skill range, negotiable fee, and Zalo/Call buttons from hostPhone", async ({
  page,
}) => {
  await mockApi(page);
  await page.goto(`${BASE}/discover`);
  await expect(page.locator(".community-card h2")).toContainText(venue.name);
  await expect(page.locator(".community-skill")).toContainText("TBY – TB");
  await expect(page.locator(".community-card-fee")).toContainText("Thương lượng");
  await page.locator(".community-card").first().click();
  await expect(page.getByRole("link", { name: "Nhắn Zalo" })).toHaveAttribute(
    "href",
    "https://zalo.me/0909123456"
  );
  await expect(page.getByRole("link", { name: "Gọi 0909123456" })).toHaveAttribute(
    "href",
    "tel:0909123456"
  );
});

test("native session venue picker resolves a branch while allowing a return to free text", async ({
  page,
}) => {
  await mockApi(page, true);
  await page.goto(`${BASE}/sessions/new`);
  await page.getByRole("combobox", { name: "Chọn đúng chi nhánh sân", exact: true }).click();
  await page.getByRole("option", { name: `${venue.name} · ${venue.address}`, exact: true }).click();
  await expect(page.getByRole("textbox", { name: "Sân cầu lông", exact: true })).toHaveValue(
    venue.name
  );
  await page.getByRole("textbox", { name: "Sân cầu lông", exact: true }).fill("Sân tự nhập");
  await expect(
    page.getByRole("combobox", { name: "Chọn đúng chi nhánh sân", exact: true })
  ).toContainText("Dùng tên sân tự nhập");
});
