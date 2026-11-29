#!/usr/bin/env node
/**
 * Captures every Voi Web screen & modal/sheet at Desktop (1440×900) and Mobile (390×844)
 * in Light & Dark modes (Vietnamese by default) using Playwright.
 */
import fs from "node:fs";
import path from "node:path";
import { createRequire } from "node:module";
import { fileURLToPath } from "node:url";

const __dirname = path.dirname(fileURLToPath(import.meta.url));
const ROOT = path.resolve(__dirname, "../..");
const OUTPUT_DIR = path.join(__dirname, "output");

// Resolve @playwright/test from apps/web/node_modules
const require = createRequire(path.join(ROOT, "apps/web/package.json"));
const { chromium } = require("@playwright/test");

const SEED_GROUP_ID = "seed-group-tuesday-night";
const SEED_SESSION_ID = "seed-session-tuesday-night";
const SEED_INVITE_TOKEN = "seed-tuesday-night";

const WEB_TARGETS = [
  {
    id: "web-mobile",
    viewport: { width: 390, height: 844 },
    isMobile: true,
    hasTouch: true,
  },
];

async function apiJson(apiBase, pathname, { method = "GET", token, body } = {}) {
  const res = await fetch(`${apiBase}${pathname}`, {
    method,
    headers: {
      accept: "application/json",
      ...(body ? { "content-type": "application/json" } : {}),
      ...(token ? { authorization: `Bearer ${token}` } : {}),
    },
    body: body ? JSON.stringify(body) : undefined,
  });
  const text = await res.text();
  let data = null;
  try {
    data = text ? JSON.parse(text) : null;
  } catch {
    data = text;
  }
  if (!res.ok) {
    throw new Error(`${method} ${pathname} -> ${res.status}: ${text.slice(0, 300)}`);
  }
  return data;
}

async function prepareAccountsAndData(apiBase) {
  const host = await apiJson(apiBase, "/auth/dev", {
    method: "POST",
    body: { email: "host@example.com", displayName: "Host" },
  });
  const player = await apiJson(apiBase, "/auth/dev", {
    method: "POST",
    body: { email: "an@example.com", displayName: "An" },
  });

  // Ensure Host is JOINED and checked-in on seed session so Review buttons render on Web
  try {
    const rsvp = await apiJson(apiBase, `/sessions/${SEED_SESSION_ID}/rsvp`, {
      method: "POST",
      token: host.accessToken,
      body: { status: "JOINED" },
    });
    const hostParticipant = rsvp.session?.participants?.find(
      (p) => p.userId === host.user.id,
    );
    if (hostParticipant && !hostParticipant.checkedInAt) {
      await apiJson(
        apiBase,
        `/sessions/${SEED_SESSION_ID}/participants/${hostParticipant.id}/checkin`,
        { method: "POST", token: host.accessToken },
      );
    }
  } catch (err) {
    console.warn("  ! Host RSVP/checkin prep skipped:", err.message);
  }

  // Ensure player An is JOINED & UNPAID so Payment QR button renders
  try {
    const sessionData = await apiJson(apiBase, `/sessions/${SEED_SESSION_ID}`, {
      token: host.accessToken,
    });
    const anPart = sessionData.session?.participants?.find(
      (p) => p.userId === player.user.id,
    );
    if (anPart && anPart.paymentStatus !== "UNPAID") {
      await apiJson(
        apiBase,
        `/sessions/${SEED_SESSION_ID}/participants/${anPart.id}/payment`,
        {
          method: "PATCH",
          token: host.accessToken,
          body: { paymentStatus: "UNPAID" },
        },
      );
    }
  } catch (err) {
    console.warn("  ! Player payment prep skipped:", err.message);
  }

  // Check if any public community listing exists
  let communityListingId = null;
  try {
    const feed = await apiJson(apiBase, "/community-listings?limit=5");
    communityListingId = feed?.listings?.[0]?.id ?? null;
  } catch {
    // Optional
  }

  return { host, player, communityListingId };
}

async function createContext(
  browser,
  { baseURL, target, theme, language, auth, skipOnboarding = true },
) {
  const context = await browser.newContext({
    baseURL,
    viewport: target.viewport,
    deviceScaleFactor: 2,
    isMobile: target.isMobile,
    hasTouch: target.hasTouch,
    colorScheme: theme,
    reducedMotion: "reduce",
    locale: language === "vi" ? "vi-VN" : "en-US",
  });

  await context.addInitScript(
    ({ authData, themeName, lang, skip }) => {
      localStorage.setItem("voi.language", lang);
      localStorage.setItem("voi.theme", themeName);
      if (authData) {
        const access = authData.accessToken ?? authData.token;
        if (access) localStorage.setItem("voi.token", access);
        if (authData.refreshToken) localStorage.setItem("voi.refresh", authData.refreshToken);
        if (authData.user) localStorage.setItem("voi.user", JSON.stringify(authData.user));
        if (skip) {
          localStorage.setItem(`voi.onboarding.${authData.user.id}`, "done");
        } else {
          localStorage.removeItem(`voi.onboarding.${authData.user.id}`);
        }
      } else {
        localStorage.removeItem("voi.token");
        localStorage.removeItem("voi.refresh");
        localStorage.removeItem("voi.user");
      }
      if (document.documentElement) {
        document.documentElement.dataset.theme = themeName;
      }
    },
    { authData: auth, themeName: theme, lang: language, skip: skipOnboarding },
  );

  const page = await context.newPage();
  page.setDefaultTimeout(10_000);
  return { context, page };
}

async function waitSettled(page, { expectShell = true, extraMs = 350 } = {}) {
  if (expectShell) {
    await page
      .locator("[data-app-shell]")
      .waitFor({ state: "visible", timeout: 15_000 })
      .catch(() => {});
    await page
      .locator("main#main .loading")
      .waitFor({ state: "hidden", timeout: 15_000 })
      .catch(() => {});
  }
  await page.waitForLoadState("networkidle", { timeout: 10_000 }).catch(() => {});
  await page.evaluate(() => document.fonts?.ready).catch(() => {});
  if (extraMs > 0) await page.waitForTimeout(extraMs);
}

async function safeCapture(name, outDir, captured, fn) {
  try {
    const file = path.join(outDir, `${name}.png`);
    await fn(file);
    if (fs.existsSync(file)) {
      captured.push(name);
    }
  } catch (err) {
    console.warn(`    ! Skipped ${name}: ${err.message}`);
  }
}

export async function captureWeb({
  webBase = "http://127.0.0.1:43188",
  apiBase = "http://127.0.0.1:43187/v1",
  themes = ["light", "dark"],
  language = "vi",
  onlyTargets = null,
} = {}) {
  const { host, player, communityListingId } = await prepareAccountsAndData(apiBase);
  const targets = onlyTargets?.length
    ? WEB_TARGETS.filter((t) => onlyTargets.includes(t.id))
    : WEB_TARGETS;

  const browser = await chromium.launch({ headless: true });
  const summary = { capturedTargets: {}, communityListingId };

  try {
    for (const target of targets) {
      const targetThemes = {};
      for (const theme of themes) {
        const outDir = path.join(OUTPUT_DIR, "screenshots", target.id, theme);
        fs.mkdirSync(outDir, { recursive: true });
        const captured = [];
        console.log(`==> Capturing ${target.id} [${theme} / ${language}]...`);

        // 1. Logged-out pages (login, discover-public, community-detail)
        {
          const { context, page } = await createContext(browser, {
            baseURL: webBase,
            target,
            theme,
            language,
            auth: null,
          });
          try {
            await safeCapture("login", outDir, captured, async (file) => {
              await page.goto("/login");
              await waitSettled(page, { expectShell: false, extraMs: 400 });
              await page.screenshot({ path: file });
            });

            await safeCapture("discover-public", outDir, captured, async (file) => {
              await page.goto("/");
              await waitSettled(page, { expectShell: false, extraMs: 600 });
              await page.screenshot({ path: file });
            });

            if (communityListingId) {
              await safeCapture("community-detail", outDir, captured, async (file) => {
                await page.goto(`/community-listings/${communityListingId}`);
                await waitSettled(page, { expectShell: false, extraMs: 500 });
                await page.screenshot({ path: file });
              });
            }
          } finally {
            await context.close();
          }
        }

        // 2. Onboarding modal (authenticated with onboarding NOT dismissed)
        {
          const { context, page } = await createContext(browser, {
            baseURL: webBase,
            target,
            theme,
            language,
            auth: host,
            skipOnboarding: false,
          });
          try {
            await safeCapture("onboarding", outDir, captured, async (file) => {
              await page.goto("/");
              await waitSettled(page, { expectShell: true, extraMs: 450 });
              await page.getByRole("dialog").waitFor({ state: "visible", timeout: 8000 });
              await page.screenshot({ path: file });
            });
          } finally {
            await context.close();
          }
        }

        // 3. Authenticated Host flows
        {
          const { context, page } = await createContext(browser, {
            baseURL: webBase,
            target,
            theme,
            language,
            auth: host,
            skipOnboarding: true,
          });
          try {
            // Home upcoming + filter dialog
            await safeCapture("home-upcoming", outDir, captured, async (file) => {
              await page.goto("/");
              await waitSettled(page, { extraMs: 500 });
              await page.screenshot({ path: file });
            });

            await safeCapture("home-filter", outDir, captured, async (file) => {
              const filterBtn = page.getByRole("button", { name: "Bộ lọc", exact: true });
              await filterBtn.click();
              await page.getByRole("dialog").waitFor({ state: "visible", timeout: 5000 });
              await page.waitForTimeout(300);
              await page.screenshot({ path: file });
              await page.keyboard.press("Escape");
            });

            // Past sessions
            await safeCapture("home-past", outDir, captured, async (file) => {
              await page.goto("/?scope=past");
              await waitSettled(page, { extraMs: 400 });
              await page.screenshot({ path: file });
            });

            // Map
            await safeCapture("map", outDir, captured, async (file) => {
              await page.goto("/map");
              await waitSettled(page, { extraMs: 900 });
              await page.screenshot({ path: file });
            });

            // Create session
            await safeCapture("session-create", outDir, captured, async (file) => {
              await page.goto("/sessions/new");
              await waitSettled(page, { extraMs: 400 });
              await page.screenshot({ path: file });
            });

            // Session detail (Host top, lower, share, score, review, edit)
            await safeCapture("session-detail-host", outDir, captured, async (file) => {
              await page.goto(`/sessions/${SEED_SESSION_ID}`);
              await waitSettled(page, { extraMs: 500 });
              await page.screenshot({ path: file });
            });

            await safeCapture("session-detail-host-lower", outDir, captured, async (file) => {
              await page.locator("#main").evaluate((el) => {
                el.scrollTop = Math.round(el.scrollHeight * 0.45);
              });
              await page.waitForTimeout(350);
              await page.screenshot({ path: file });
            });

            await safeCapture("session-share", outDir, captured, async (file) => {
              const shareBtn = page.getByRole("button", { name: /Mã QR & chia sẻ/ });
              await shareBtn.scrollIntoViewIfNeeded();
              await shareBtn.click();
              await page.getByRole("dialog").waitFor({ state: "visible", timeout: 5000 });
              await page.waitForTimeout(350);
              await page.screenshot({ path: file });
              await page.keyboard.press("Escape");
              await page.waitForTimeout(200);
            });

            await safeCapture("session-score", outDir, captured, async (file) => {
              const addBtn = page.getByRole("button", { name: "Thêm", exact: true });
              await addBtn.scrollIntoViewIfNeeded();
              await addBtn.click();
              const input = page.getByRole("textbox", { name: "Tên trận" });
              await input.waitFor({ state: "visible", timeout: 5000 });
              await input.scrollIntoViewIfNeeded();
              await page.waitForTimeout(250);
              await page.screenshot({ path: file });
            });

            await safeCapture("session-review", outDir, captured, async (file) => {
              const reviewBtn = page.getByRole("button", { name: /^Đánh giá / }).first();
              await reviewBtn.scrollIntoViewIfNeeded();
              await reviewBtn.click();
              const textarea = page.getByRole("textbox", { name: "Nhận xét" });
              await textarea.waitFor({ state: "visible", timeout: 5000 });
              await textarea.scrollIntoViewIfNeeded();
              await page.waitForTimeout(250);
              await page.screenshot({ path: file });
            });

            await safeCapture("session-edit", outDir, captured, async (file) => {
              const editBtn = page.getByRole("button", { name: "Chỉnh sửa thông tin" });
              await editBtn.scrollIntoViewIfNeeded();
              await editBtn.click();
              await page.locator("#main").evaluate((el) => {
                el.scrollTop = 0;
              });
              await page.waitForTimeout(400);
              await page.screenshot({ path: file });
            });

            // Messages list & Chat room
            await safeCapture("messages-list", outDir, captured, async (file) => {
              await page.goto("/messages");
              await waitSettled(page, { extraMs: 450 });
              await page.screenshot({ path: file });
            });

            await safeCapture("chat-room", outDir, captured, async (file) => {
              await page.goto(`/messages?group=${SEED_GROUP_ID}`);
              await waitSettled(page, { extraMs: 500 });
              await page.screenshot({ path: file });
            });

            // Alerts & Invite
            await safeCapture("alerts", outDir, captured, async (file) => {
              await page.goto("/notifications");
              await waitSettled(page, { extraMs: 400 });
              await page.screenshot({ path: file });
            });

            await safeCapture("invite", outDir, captured, async (file) => {
              await page.goto(`/invites/${SEED_INVITE_TOKEN}`);
              await waitSettled(page, { extraMs: 400 });
              await page.screenshot({ path: file });
            });

            // Groups & Group detail
            await safeCapture("groups", outDir, captured, async (file) => {
              await page.goto("/groups");
              await waitSettled(page, { extraMs: 400 });
              await page.screenshot({ path: file });
            });

            await safeCapture("group-detail", outDir, captured, async (file) => {
              await page.goto(`/groups/${SEED_GROUP_ID}`);
              await waitSettled(page, { extraMs: 400 });
              await page.screenshot({ path: file });
            });

            // People (Hosts, Players, Person Detail)
            await safeCapture("people-hosts", outDir, captured, async (file) => {
              await page.goto("/people");
              await waitSettled(page, { extraMs: 350 });
              await page.getByRole("button", { name: "Chủ kèo", exact: true }).click();
              await waitSettled(page, { extraMs: 350 });
              await page.screenshot({ path: file });
            });

            await safeCapture("people-players", outDir, captured, async (file) => {
              await page.getByRole("button", { name: "Người chơi", exact: true }).click();
              await waitSettled(page, { extraMs: 350 });
              await page.screenshot({ path: file });
            });

            await safeCapture("person-detail", outDir, captured, async (file) => {
              await page.goto(`/people/${player.user.id}`);
              await waitSettled(page, { extraMs: 400 });
              await page.screenshot({ path: file });
            });

            // Profile, Manage Events, Settings
            await safeCapture("profile", outDir, captured, async (file) => {
              await page.goto("/profile");
              await waitSettled(page, { extraMs: 400 });
              await page.screenshot({ path: file });
            });

            await safeCapture("manage-events", outDir, captured, async (file) => {
              await page.goto("/sessions/manage");
              await waitSettled(page, { extraMs: 400 });
              await page.screenshot({ path: file });
            });

            await safeCapture("settings", outDir, captured, async (file) => {
              await page.goto("/settings");
              await waitSettled(page, { extraMs: 400 });
              await page.screenshot({ path: file });
            });
          } finally {
            await context.close();
          }
        }

        // 4. Authenticated Player flows (Session Detail Player + Payment QR Dialog)
        {
          const { context, page } = await createContext(browser, {
            baseURL: webBase,
            target,
            theme,
            language,
            auth: player,
            skipOnboarding: true,
          });
          try {
            await safeCapture("session-detail-player", outDir, captured, async (file) => {
              await page.goto(`/sessions/${SEED_SESSION_ID}`);
              await waitSettled(page, { extraMs: 500 });
              await page.screenshot({ path: file });
            });

            await safeCapture("session-payment", outDir, captured, async (file) => {
              const payBtn = page.getByRole("button", { name: /Xem thanh toán của tôi/ });
              await payBtn.scrollIntoViewIfNeeded();
              await payBtn.click();
              await page.getByRole("dialog").waitFor({ state: "visible", timeout: 5000 });
              await page.waitForTimeout(400);
              await page.screenshot({ path: file });
            });
          } finally {
            await context.close();
          }
        }

        console.log(`    ✓ Captured ${captured.length} screens in ${outDir}`);
        targetThemes[theme] = captured;
      }

      summary.capturedTargets[target.id] = {
        viewport: target.viewport,
        themes: targetThemes,
      };
    }
  } finally {
    await browser.close();
  }

  return summary;
}

if (process.argv[1] === fileURLToPath(import.meta.url)) {
  const args = process.argv.slice(2);
  const themesArg = args.find((a) => a.startsWith("--themes="));
  const themes = themesArg
    ? themesArg.slice("--themes=".length).split(",").filter(Boolean)
    : ["light", "dark"];
  captureWeb({ themes })
    .then((summary) => console.log(JSON.stringify(summary, null, 2)))
    .catch((err) => {
      console.error(err);
      process.exit(1);
    });
}
