#!/usr/bin/env node
/**
 * Local Review Studio HTTP server for Voi UI Atlas.
 * Serves the interactive review board, captured screenshots, atlas manifest,
 * and persists review pins/approvals to `tools/ui-atlas/output/notes.json`.
 */
import http from "node:http";
import fs from "node:fs";
import path from "node:path";
import { fileURLToPath } from "node:url";
import { GROUPS, SCREENS, TARGETS, THEMES } from "./manifest.mjs";

const __dirname = path.dirname(fileURLToPath(import.meta.url));
const BOARD_DIR = path.join(__dirname, "board");
const OUTPUT_DIR = path.join(__dirname, "output");
const SCREENSHOTS_DIR = path.join(OUTPUT_DIR, "screenshots");
const REPORT_FILE = path.join(OUTPUT_DIR, "report.json");
const NOTES_FILE = path.join(OUTPUT_DIR, "notes.json");

const MIME = {
  ".html": "text/html; charset=utf-8",
  ".css": "text/css; charset=utf-8",
  ".js": "text/javascript; charset=utf-8",
  ".mjs": "text/javascript; charset=utf-8",
  ".json": "application/json; charset=utf-8",
  ".png": "image/png",
  ".jpg": "image/jpeg",
  ".svg": "image/svg+xml",
};

export function scanAtlasData() {
  fs.mkdirSync(SCREENSHOTS_DIR, { recursive: true });
  let report = {};
  if (fs.existsSync(REPORT_FILE)) {
    try {
      report = JSON.parse(fs.readFileSync(REPORT_FILE, "utf8"));
    } catch {
      report = {};
    }
  }

  // Scan actual PNGs on disk so the board always reflects latest captures
  const files = {};
  for (const target of TARGETS) {
    files[target.id] = {};
    for (const theme of THEMES) {
      const dir = path.join(SCREENSHOTS_DIR, target.id, theme.id);
      const map = {};
      if (fs.existsSync(dir)) {
        for (const entry of fs.readdirSync(dir)) {
          if (!entry.endsWith(".png")) continue;
          const screenId = entry.replace(/\.png$/, "");
          const stat = fs.statSync(path.join(dir, entry));
          map[screenId] = {
            url: `/screenshots/${target.id}/${theme.id}/${entry}?v=${Math.floor(stat.mtimeMs)}`,
            bytes: stat.size,
            updatedAt: stat.mtime.toISOString(),
          };
        }
      }
      files[target.id][theme.id] = map;
    }
  }

  const visibleScreens = TARGETS.some((t) => t.kind === "web")
    ? SCREENS
    : SCREENS.filter((s) => s.ios);
  const visibleGroupIds = new Set(visibleScreens.map((s) => s.group));

  return {
    generatedAt: report.generatedAt ?? new Date().toISOString(),
    language: report.language ?? "vi",
    groups: GROUPS.filter((g) => visibleGroupIds.has(g.id)),
    targets: TARGETS.map((t) => {
      const meta = report.targets?.[t.id] ?? {};
      const lightCount = Object.keys(files[t.id]?.light ?? {}).length;
      const darkCount = Object.keys(files[t.id]?.dark ?? {}).length;
      return {
        ...t,
        meta,
        capturedCount: lightCount + darkCount,
        lightCount,
        darkCount,
        hasScreenshots: lightCount + darkCount > 0,
      };
    }),
    themes: THEMES,
    screens: visibleScreens,
    files,
    iosRuntimes: report.iosRuntimes ?? [],
  };
}

function readNotes() {
  if (!fs.existsSync(NOTES_FILE)) {
    return { updatedAt: null, statuses: {}, pins: [], screenNotes: {}, cardNotes: {} };
  }
  try {
    const parsed = JSON.parse(fs.readFileSync(NOTES_FILE, "utf8"));
    return {
      updatedAt: parsed.updatedAt ?? null,
      statuses: parsed.statuses && typeof parsed.statuses === "object" ? parsed.statuses : {},
      pins: Array.isArray(parsed.pins) ? parsed.pins : [],
      screenNotes: parsed.screenNotes && typeof parsed.screenNotes === "object" ? parsed.screenNotes : {},
      cardNotes: parsed.cardNotes && typeof parsed.cardNotes === "object" ? parsed.cardNotes : {},
    };
  } catch {
    return { updatedAt: null, statuses: {}, pins: [], screenNotes: {}, cardNotes: {} };
  }
}

function writeNotes(payload) {
  fs.mkdirSync(OUTPUT_DIR, { recursive: true });
  const next = {
    updatedAt: new Date().toISOString(),
    statuses: payload.statuses && typeof payload.statuses === "object" ? payload.statuses : {},
    pins: Array.isArray(payload.pins) ? payload.pins : [],
    screenNotes: payload.screenNotes && typeof payload.screenNotes === "object" ? payload.screenNotes : {},
    cardNotes: payload.cardNotes && typeof payload.cardNotes === "object" ? payload.cardNotes : {},
  };
  fs.writeFileSync(NOTES_FILE, JSON.stringify(next, null, 2));
  return next;
}

function sendJson(res, status, data) {
  const body = JSON.stringify(data);
  res.writeHead(status, {
    "content-type": "application/json; charset=utf-8",
    "cache-control": "no-store",
  });
  res.end(body);
}

function serveStatic(res, filePath) {
  if (!fs.existsSync(filePath) || !fs.statSync(filePath).isFile()) {
    res.writeHead(404, { "content-type": "text/plain; charset=utf-8" });
    res.end("Not found");
    return;
  }
  const ext = path.extname(filePath).toLowerCase();
  res.writeHead(200, {
    "content-type": MIME[ext] ?? "application/octet-stream",
    "cache-control": ext === ".png" ? "no-cache" : "no-store",
  });
  fs.createReadStream(filePath).pipe(res);
}

export function startBoardServer({ port = Number(process.env.ATLAS_PORT || 43199) } = {}) {
  const server = http.createServer(async (req, res) => {
    const url = new URL(req.url || "/", `http://127.0.0.1:${port}`);
    const pathname = decodeURIComponent(url.pathname);

    if (pathname === "/api/atlas" && req.method === "GET") {
      sendJson(res, 200, scanAtlasData());
      return;
    }

    if (pathname === "/api/notes" && req.method === "GET") {
      sendJson(res, 200, readNotes());
      return;
    }

    if (pathname === "/api/notes" && req.method === "POST") {
      let body = "";
      for await (const chunk of req) body += chunk;
      try {
        const parsed = JSON.parse(body || "{}");
        const saved = writeNotes(parsed);
        sendJson(res, 200, saved);
      } catch (err) {
        sendJson(res, 400, { error: err.message });
      }
      return;
    }

    if (pathname.startsWith("/screenshots/")) {
      const rel = pathname.slice("/screenshots/".length);
      const targetPath = path.resolve(SCREENSHOTS_DIR, rel);
      if (!targetPath.startsWith(SCREENSHOTS_DIR)) {
        res.writeHead(403);
        res.end("Forbidden");
        return;
      }
      serveStatic(res, targetPath);
      return;
    }

    const relBoard = pathname === "/" ? "index.html" : pathname.replace(/^\/+/, "");
    const boardPath = path.resolve(BOARD_DIR, relBoard);
    if (!boardPath.startsWith(BOARD_DIR)) {
      res.writeHead(403);
      res.end("Forbidden");
      return;
    }
    serveStatic(res, boardPath);
  });

  return new Promise((resolve, reject) => {
    server.on("error", reject);
    server.listen(port, "127.0.0.1", () => {
      console.log(`\n✨ Voi UI Review Board đang chạy tại: http://127.0.0.1:${port}`);
      console.log(`   Notes được tự động lưu tại: tools/ui-atlas/output/notes.json\n`);
      resolve({ server, port, url: `http://127.0.0.1:${port}` });
    });
  });
}

if (process.argv[1] === fileURLToPath(import.meta.url)) {
  startBoardServer().catch((err) => {
    console.error(err);
    process.exit(1);
  });
}
