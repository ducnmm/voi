import { createHash } from "node:crypto";
import { lookup } from "node:dns/promises";
import { access, mkdir, writeFile } from "node:fs/promises";
import net from "node:net";
import path from "node:path";
import { UPLOADS_DIR } from "../config/uploads.js";

const MAX_EXTERNAL_IMAGE_BYTES = 5 * 1024 * 1024; // 5 MB
const FETCH_TIMEOUT_MS = 8000;
const MAX_REDIRECTS = 3;

function isPrivateIPv4(ip: string): boolean {
  const parts = ip.split(".").map(Number);
  if (parts.length !== 4 || parts.some((n) => !Number.isInteger(n) || n < 0 || n > 255)) {
    return true;
  }
  const a = parts[0]!;
  const b = parts[1]!;
  return (
    a === 0 ||
    a === 10 ||
    a === 127 ||
    (a === 100 && b >= 64 && b <= 127) ||
    (a === 169 && b === 254) ||
    (a === 172 && b >= 16 && b <= 31) ||
    (a === 192 && b === 168) ||
    a >= 224
  );
}

function isPrivateIPv6(ip: string): boolean {
  const normalized = ip.toLowerCase();
  if (normalized === "::" || normalized === "::1") return true;
  if (normalized.startsWith("::ffff:")) {
    const mapped = normalized.slice(7);
    if (net.isIPv4(mapped)) return isPrivateIPv4(mapped);
  }
  return (
    normalized.startsWith("fc") ||
    normalized.startsWith("fd") ||
    normalized.startsWith("fe8") ||
    normalized.startsWith("fe9") ||
    normalized.startsWith("fea") ||
    normalized.startsWith("feb") ||
    normalized.startsWith("ff")
  );
}

function isPrivateIp(ip: string): boolean {
  if (net.isIPv4(ip)) return isPrivateIPv4(ip);
  if (net.isIPv6(ip)) return isPrivateIPv6(ip);
  return true;
}

async function assertSafeExternalHttpsUrl(rawUrl: string): Promise<URL> {
  const parsed = new URL(rawUrl);
  if (parsed.protocol !== "https:" || parsed.username || parsed.password) {
    throw new Error("Only public HTTPS image URLs are allowed");
  }
  const host = parsed.hostname.toLowerCase();
  if (
    !host ||
    host === "localhost" ||
    host.endsWith(".local") ||
    host.endsWith(".internal")
  ) {
    throw new Error("Disallowed image host");
  }
  if (net.isIP(host)) {
    if (isPrivateIp(host)) throw new Error("Private IP disallowed");
    return parsed;
  }
  const addresses = await lookup(host, { all: true });
  if (addresses.length === 0 || addresses.some((entry) => isPrivateIp(entry.address))) {
    throw new Error("Resolved to private or empty IP");
  }
  return parsed;
}

function detectImageExtension(buffer: Buffer, contentType: string | null): string | null {
  const mime = (contentType ?? "").split(";")[0]?.trim().toLowerCase() ?? "";
  // JPEG magic: FF D8 FF
  if (buffer.length >= 3 && buffer[0] === 0xff && buffer[1] === 0xd8 && buffer[2] === 0xff) {
    return "jpg";
  }
  // PNG magic: 89 50 4E 47 0D 0A 1A 0A
  if (
    buffer.length >= 8 &&
    buffer[0] === 0x89 &&
    buffer[1] === 0x50 &&
    buffer[2] === 0x4e &&
    buffer[3] === 0x47
  ) {
    return "png";
  }
  // WebP magic: RIFF....WEBP
  if (
    buffer.length >= 12 &&
    buffer.subarray(0, 4).toString("ascii") === "RIFF" &&
    buffer.subarray(8, 12).toString("ascii") === "WEBP"
  ) {
    return "webp";
  }
  if (mime === "image/jpeg") return null;
  return null;
}

async function fetchImageBuffer(rawUrl: string): Promise<{ buffer: Buffer; ext: string }> {
  let currentUrl = rawUrl;
  for (let hop = 0; hop <= MAX_REDIRECTS; hop++) {
    const safeUrl = await assertSafeExternalHttpsUrl(currentUrl);
    const response = await fetch(safeUrl.href, {
      method: "GET",
      redirect: "manual",
      signal: AbortSignal.timeout(FETCH_TIMEOUT_MS),
      headers: {
        Accept: "image/webp,image/jpeg,image/png,*/*;q=0.5",
        "User-Agent": "VoiBadmintonBot/1.0 (+https://api-voi.up.railway.app)",
      },
    });

    if (response.status >= 300 && response.status < 400) {
      const location = response.headers.get("location");
      if (!location || hop === MAX_REDIRECTS) {
        throw new Error("Redirect limit reached");
      }
      currentUrl = new URL(location, safeUrl).href;
      continue;
    }

    if (!response.ok) {
      throw new Error(`Image fetch HTTP ${response.status}`);
    }

    const contentLength = Number(response.headers.get("content-length") ?? "0");
    if (Number.isFinite(contentLength) && contentLength > MAX_EXTERNAL_IMAGE_BYTES) {
      throw new Error("Image exceeds 5 MB limit");
    }

    const reader = response.body?.getReader();
    if (!reader) throw new Error("Empty response body");
    const chunks: Uint8Array[] = [];
    let total = 0;
    while (true) {
      const { done, value } = await reader.read();
      if (done) break;
      if (!value) continue;
      total += value.byteLength;
      if (total > MAX_EXTERNAL_IMAGE_BYTES) {
        await reader.cancel().catch(() => undefined);
        throw new Error("Image exceeds 5 MB limit");
      }
      chunks.push(value);
    }

    const buffer = Buffer.concat(chunks, total);
    const ext = detectImageExtension(buffer, response.headers.get("content-type"));
    if (!ext) {
      throw new Error("Unsupported or non-image payload");
    }
    return { buffer, ext };
  }
  throw new Error("Failed to fetch image");
}

function isLocalHostedUpload(url: string, baseOrigin: string): boolean {
  try {
    const parsed = new URL(url);
    const base = new URL(baseOrigin);
    return (
      parsed.origin === base.origin &&
      /^\/uploads\/[a-zA-Z0-9._-]+$/.test(parsed.pathname)
    );
  } catch {
    return false;
  }
}

export async function downloadAndPersistImage(
  rawUrl: string,
  prefix: "community" | "venue",
  baseOrigin: string
): Promise<string | null> {
  const trimmed = rawUrl.trim();
  if (!trimmed) return null;
  if (isLocalHostedUpload(trimmed, baseOrigin)) {
    return trimmed;
  }
  try {
    const { buffer, ext } = await fetchImageBuffer(trimmed);
    const digest = createHash("sha256").update(buffer).digest("hex").slice(0, 24);
    const filename = `${prefix}-${digest}.${ext}`;
    const dest = path.join(UPLOADS_DIR, filename);
    await mkdir(UPLOADS_DIR, { recursive: true });
    try {
      await access(dest);
    } catch {
      await writeFile(dest, buffer);
    }
    return `${baseOrigin.replace(/\/$/, "")}/uploads/${filename}`;
  } catch {
    return null;
  }
}

/**
 * Best-effort ingest of external post images (e.g. Facebook CDN URLs) into Voi's
 * permanent `/uploads` volume so images never expire. Invalid/unreachable URLs
 * are skipped without failing the listing.
 */
export async function ingestCommunityImages(
  urls: string[] | undefined,
  baseOrigin: string
): Promise<string[] | undefined> {
  if (urls === undefined) return undefined;
  const unique = [...new Set(urls.map((u) => u.trim()).filter(Boolean))].slice(0, 4);
  if (unique.length === 0) return [];
  const stored = await Promise.all(
    unique.map((url) => downloadAndPersistImage(url, "community", baseOrigin))
  );
  return stored.filter((url): url is string => Boolean(url));
}
