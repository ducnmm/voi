#!/usr/bin/env node
/**
 * Unified 1-command runner for Voi UI Atlas:
 *   pnpm ui:atlas                 -> capture Web + all installed iOS runtimes (Light + Dark, VI)
 *   pnpm ui:atlas --only web      -> capture Web only (Desktop + Mobile)
 *   pnpm ui:atlas --only ios      -> capture all installed iOS runtimes
 *   pnpm ui:atlas --only ios18    -> capture iOS 18 only
 *   pnpm ui:atlas --only ios26    -> capture iOS 26 only
 *   pnpm ui:atlas --only ios27    -> capture iOS 27 only
 *   pnpm ui:atlas --themes light  -> single theme
 *   pnpm ui:atlas --serve         -> keep the interactive Review Board server running afterward
 */
import { execFileSync, spawn } from "node:child_process";
import fs from "node:fs";
import path from "node:path";
import { fileURLToPath } from "node:url";
import { captureWeb } from "./capture-web.mjs";
import { captureIos, discoverIosRuntimes } from "./capture-ios.mjs";
import { scanAtlasData, startBoardServer } from "./server.mjs";

const __dirname = path.dirname(fileURLToPath(import.meta.url));
const ROOT = path.resolve(__dirname, "../..");
const OUTPUT_DIR = path.join(__dirname, "output");
const REPORT_FILE = path.join(OUTPUT_DIR, "report.json");

const API_PORT = Number(process.env.API_PORT || 43187);
const WEB_PORT = Number(process.env.WEB_PORT || 43188);
const API_HEALTH = `http://127.0.0.1:${API_PORT}/health`;
const API_BASE = `http://127.0.0.1:${API_PORT}/v1`;
const WEB_BASE = `http://localhost:${WEB_PORT}`;

const DATABASE_URL =
  process.env.DATABASE_URL ||
  "postgresql://voi:voi@localhost:55487/voi_dev?schema=public";

function parseArgs(argv) {
  const opts = {
    only: "ios",
    themes: ["light", "dark"],
    language: "vi",
    serve: false,
    skipSeed: false,
    skipDesignSeed: false,
    skipIosBuild: false,
  };
  for (let i = 0; i < argv.length; i++) {
    const a = argv[i];
    if (a === "--only" && argv[i + 1]) opts.only = argv[++i];
    else if (a.startsWith("--only=")) opts.only = a.slice("--only=".length);
    else if (a === "--themes" && argv[i + 1]) opts.themes = argv[++i].split(",").filter(Boolean);
    else if (a.startsWith("--themes=")) opts.themes = a.slice("--themes=".length).split(",").filter(Boolean);
    else if (a === "--lang" && argv[i + 1]) opts.language = argv[++i];
    else if (a.startsWith("--lang=")) opts.language = a.slice("--lang=".length);
    else if (a === "--serve") opts.serve = true;
    else if (a === "--skip-seed") opts.skipSeed = true;
    else if (a === "--skip-design-seed") opts.skipDesignSeed = true;
    else if (a === "--skip-ios-build") opts.skipIosBuild = true;
  }
  return opts;
}

async function isUp(url) {
  try {
    const res = await fetch(url, { signal: AbortSignal.timeout(2000) });
    return res.ok;
  } catch {
    return false;
  }
}

async function waitForUrl(url, label, maxMs = 45_000) {
  const start = Date.now();
  while (Date.now() - start < maxMs) {
    if (await isUp(url)) return true;
    await new Promise((r) => setTimeout(r, 600));
  }
  throw new Error(`${label} did not respond at ${url} within ${maxMs}ms`);
}

function runSync(cmd, args, extraEnv = {}) {
  execFileSync(cmd, args, {
    cwd: ROOT,
    stdio: "inherit",
    env: { ...process.env, DATABASE_URL, ...extraEnv },
  });
}

function startBackground(cmd, args, logPath, extraEnv = {}) {
  fs.mkdirSync(path.dirname(logPath), { recursive: true });
  const fd = fs.openSync(logPath, "w");
  const child = spawn(cmd, args, {
    cwd: ROOT,
    stdio: ["ignore", fd, fd],
    env: { ...process.env, DATABASE_URL, ...extraEnv },
  });
  return child;
}

async function ensureBackendAndSeed({ skipSeed, skipDesignSeed }) {
  const startedChildren = [];

  if (!skipSeed) {
    console.log("==> Ensuring Postgres + seed data...");
    try {
      runSync("docker", ["compose", "up", "-d", "postgres"]);
    } catch {
      // Postgres may already be running without docker CLI
    }
    runSync("pnpm", ["db:generate"]);
    runSync("pnpm", ["db:deploy"]);
    runSync("pnpm", ["db:seed"]);
  }

  if (!(await isUp(API_HEALTH))) {
    console.log(`==> Starting local API on :${API_PORT}...`);
    if (!fs.existsSync(path.join(ROOT, "apps/api/dist/server.js"))) {
      runSync("pnpm", ["--filter", "@voi/shared", "build"]);
      runSync("pnpm", ["--filter", "@voi/api", "build"]);
    }
    const apiChild = startBackground(
      "pnpm",
      ["--filter", "@voi/api", "start"],
      path.join(OUTPUT_DIR, "api.log"),
      {
        API_PORT: String(API_PORT),
        JWT_SECRET: process.env.JWT_SECRET || "replace-with-a-long-random-secret",
        RATE_LIMIT_MAX: "5000",
        APP_BASE_URL: WEB_BASE,
      },
    );
    startedChildren.push(apiChild);
    await waitForUrl(API_HEALTH, "Voi API");
    console.log("    ✓ API ready.");
  } else {
    console.log(`==> API already running on :${API_PORT}`);
  }

  if (!skipSeed && !skipDesignSeed) {
    console.log("==> Seeding design sessions (full / waitlist / open / past)...");
    try {
      runSync("node", ["apps/api/scripts/seed-design.mjs"], {
        VOI_API_BASE: API_BASE,
      });
    } catch (err) {
      console.warn("  ! seed-design.mjs warning:", err.message);
    }
    try {
      runSync("node", ["tools/ui-atlas/seed-community.mjs"]);
    } catch (err) {
      console.warn("  ! seed-community.mjs warning:", err.message);
    }
  }

  return startedChildren;
}

async function ensureWeb() {
  if (await isUp(`${WEB_BASE}/health`)) {
    console.log(`==> Web already running on :${WEB_PORT}`);
    return [];
  }
  console.log(`==> Starting local Web on :${WEB_PORT}...`);
  const hasBuild = fs.existsSync(path.join(ROOT, "apps/web/.next/BUILD_ID"));
  const webCmd = hasBuild ? "start" : "dev";
  const webChild = startBackground(
    "pnpm",
    ["--filter", "@voi/web", webCmd],
    path.join(OUTPUT_DIR, "web.log"),
    {
      PORT: String(WEB_PORT),
      VOI_API_ORIGIN: `http://127.0.0.1:${API_PORT}`,
    },
  );
  await waitForUrl(`${WEB_BASE}/health`, "Voi Web", 60_000);
  console.log("    ✓ Web ready.");
  return [webChild];
}

function mergeReport(patch) {
  fs.mkdirSync(OUTPUT_DIR, { recursive: true });
  let prev = { targets: {}, iosRuntimes: [] };
  if (fs.existsSync(REPORT_FILE)) {
    try {
      prev = JSON.parse(fs.readFileSync(REPORT_FILE, "utf8"));
    } catch {
      prev = { targets: {}, iosRuntimes: [] };
    }
  }
  const next = {
    ...prev,
    ...patch,
    generatedAt: new Date().toISOString(),
    targets: { ...(prev.targets ?? {}), ...(patch.targets ?? {}) },
  };
  fs.writeFileSync(REPORT_FILE, JSON.stringify(next, null, 2));
  return next;
}

async function main() {
  const opts = parseArgs(process.argv.slice(2));
  fs.mkdirSync(OUTPUT_DIR, { recursive: true });

  const wantWeb = opts.only === "all" || opts.only === "web";
  const wantIos =
    opts.only === "all" ||
    opts.only === "ios" ||
    /^ios\d+$/i.test(opts.only);
  const iosMajors = /^ios(\d+)$/i.test(opts.only)
    ? [Number(opts.only.match(/^ios(\d+)$/i)[1])]
    : null;

  const children = [];
  const cleanup = () => {
    for (const c of children) {
      try {
        c.kill("SIGTERM");
      } catch {
        // ignore
      }
    }
  };
  process.on("SIGINT", () => {
    cleanup();
    process.exit(130);
  });
  process.on("SIGTERM", () => {
    cleanup();
    process.exit(143);
  });

  try {
    children.push(
      ...(await ensureBackendAndSeed({
        skipSeed: opts.skipSeed,
        skipDesignSeed: opts.skipDesignSeed,
      })),
    );

    const targetsMeta = {};
    const discoveredRuntimes = discoverIosRuntimes().map((r) => ({
      targetId: r.targetId,
      major: r.major,
      version: r.version,
      build: r.build,
    }));

    if (wantWeb) {
      children.push(...(await ensureWeb()));
      const webRes = await captureWeb({
        webBase: WEB_BASE,
        apiBase: API_BASE,
        themes: opts.themes,
        language: opts.language,
      });
      Object.assign(targetsMeta, webRes.capturedTargets);
    }

    if (wantIos) {
      const iosRes = await captureIos({
        apiBase: API_BASE,
        themes: opts.themes,
        language: opts.language,
        onlyMajors: iosMajors,
        skipBuild: opts.skipIosBuild,
      });
      Object.assign(targetsMeta, iosRes.capturedTargets);
    }

    mergeReport({
      language: opts.language,
      themes: opts.themes,
      iosRuntimes: discoveredRuntimes,
      targets: targetsMeta,
    });

    const data = scanAtlasData();
    console.log("\n=== Voi UI Atlas Summary ===");
    for (const t of data.targets) {
      console.log(
        `  ${t.id.padEnd(13)} -> Light: ${String(t.lightCount).padStart(2)} | Dark: ${String(t.darkCount).padStart(2)} ${t.meta?.deviceModel ? `(${t.meta.deviceModel} · iOS ${t.meta.version})` : ""}`,
      );
    }
    console.log("\nMở Review Board bằng lệnh: pnpm ui:atlas:board");
  } finally {
    cleanup();
  }

  if (opts.serve) {
    await startBoardServer();
  }
}

main().catch((err) => {
  console.error("\nUI Atlas failed:", err);
  process.exit(1);
});
