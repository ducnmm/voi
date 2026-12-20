import { randomUUID } from "node:crypto";
import {
  Prisma,
  type CommunityListing,
  type CommunitySource,
  type IntegrationClient,
} from "@prisma/client";
import {
  CommunityIngestItemSchema,
  formatSkillLevels,
  normalizeSkillLevels,
  normalizeVnPhone,
  type CommunityBatchInput,
  type CommunityItemResult,
} from "@voi/shared";
import { prisma } from "../db/prisma.js";
import {
  communityEffectiveStatus,
  communityPublicUrl,
} from "./community-presenter.js";
import {
  communityPayloadHash,
  normalizeCommunitySourceUrl,
} from "./community-validation.js";
import {
  normalizeMapsUrl,
  normalizeVenueToken,
  resolveOrCreateCommunityVenue,
} from "./venue-catalog.js";
import { ingestCommunityImages } from "./community-images.js";
import { env } from "../config/env.js";

type Db = Prisma.TransactionClient;

function resultBase(index: number, operationId: string | null): CommunityItemResult {
  return {
    index,
    operationId,
    outcome: "rejected",
    replayed: false,
    listingId: null,
    venueId: null,
    publicationStatus: null,
    effectiveStatus: null,
    publicUrl: null,
    warnings: [],
    errors: [],
  };
}

function reject(
  result: CommunityItemResult,
  code: string,
  field: string | null = null,
  message = "Item cannot be applied"
): CommunityItemResult {
  return { ...result, outcome: "rejected", errors: [{ code, field, message }] };
}

function resultFor(
  result: CommunityItemResult,
  row: CommunityListing,
  source: CommunitySource,
  now: Date,
  exists = true
): CommunityItemResult {
  return {
    ...result,
    listingId: exists ? row.id : null,
    venueId: exists ? row.venueId : null,
    publicationStatus: row.publicationStatus,
    effectiveStatus: communityEffectiveStatus(row, now),
    publicUrl: exists ? communityPublicUrl(row, source.publicEnabled) : null,
    warnings:
      row.sourceStatus === "RECRUITING" || row.sourceStatus === "UNKNOWN"
        ? ["AVAILABILITY_UNCONFIRMED"]
        : [],
  };
}

function canonicalSnapshotHash(
  row: Pick<
    CommunityListing,
    | "title"
    | "description"
    | "startsAt"
    | "endsAt"
    | "timeZone"
    | "venueId"
    | "skillLevels"
    | "feeVnd"
    | "requestedPlayers"
    | "organizerName"
    | "hostPhone"
    | "imageUrls"
    | "sourceStatus"
    | "sourceUrl"
  >
): string {
  return communityPayloadHash({
    title: row.title,
    description: row.description,
    startsAt: row.startsAt.toISOString(),
    endsAt: row.endsAt?.toISOString() ?? null,
    timeZone: row.timeZone,
    venueId: row.venueId,
    skillLevels: row.skillLevels,
    feeVnd: row.feeVnd,
    requestedPlayers: row.requestedPlayers,
    organizerName: row.organizerName,
    hostPhone: row.hostPhone,
    imageUrls: row.imageUrls,
    sourceStatus: row.sourceStatus,
    sourceUrl: row.sourceUrl,
  });
}

const VENUE_NOISE_TOKENS = new Set([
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
]);

function significantVenueTokens(name: string | null | undefined): string[] {
  return normalizeVenueToken(name)
    .split(" ")
    .filter((token) => token.length > 0 && !VENUE_NOISE_TOKENS.has(token));
}

function venuesLikelySame(
  aVenueId: string,
  aName: string,
  bVenueId: string,
  bName: string
): boolean {
  if (aVenueId === bVenueId) return true;
  const aTokens = significantVenueTokens(aName);
  const bTokens = significantVenueTokens(bName);
  if (aTokens.length === 0 || bTokens.length === 0) return false;
  const setA = new Set(aTokens);
  const setB = new Set(bTokens);
  const [smaller, larger] = setA.size <= setB.size ? [setA, setB] : [setB, setA];
  if (![...smaller].some((token) => token.length >= 3)) return false;
  return [...smaller].every((token) => larger.has(token));
}

async function applyItem(
  db: Db,
  raw: unknown,
  base: CommunityItemResult,
  dryRun: boolean,
  allowedSourceIds: readonly string[],
  persistedImageUrls?: string[]
): Promise<CommunityItemResult> {
  const parsed = CommunityIngestItemSchema.safeParse(raw);
  if (!parsed.success) {
    return {
      ...base,
      errors: parsed.error.issues.map((issue) => ({
        code: "INVALID_ITEM",
        field: issue.path.join(".") || null,
        message: issue.message || "Invalid or missing field",
      })),
    };
  }

  const item = parsed.data;
  const now = new Date();
  const observedAt = new Date(item.observedAt);
  if (observedAt.getTime() > now.getTime() + 300000) {
    return reject(
      base,
      "FUTURE_OBSERVATION",
      "observedAt",
      "Observation must not be more than five minutes in the future"
    );
  }

  const source = await db.communitySource.findUnique({ where: { id: item.sourceId } });
  if (!source || !source.ingestEnabled) {
    return reject(base, "SOURCE_DISABLED", "sourceId");
  }

  const sourceUrl = normalizeCommunitySourceUrl(
    item.sourceUrl,
    source.externalGroupId,
    item.sourcePostId
  );
  if (!sourceUrl) {
    return reject(
      base,
      "INVALID_SOURCE_URL",
      "sourceUrl",
      "Permalink must identify the configured group and post"
    );
  }

  if (!dryRun) {
    await db.$queryRaw`SELECT pg_advisory_xact_lock(hashtextextended(${`community-listing:${source.platform}:${item.sourcePostId}`}, 0))::text`;
    await db.$queryRaw`SELECT id FROM community_listings WHERE platform = CAST(${source.platform} AS "CommunityPlatform") AND source_post_id = ${item.sourcePostId} FOR UPDATE`;
  }

  const existing = await db.communityListing.findUnique({
    where: {
      platform_sourcePostId: {
        platform: source.platform,
        sourcePostId: item.sourcePostId,
      },
    },
  });

  if (existing && existing.sourceId !== source.id) {
    return reject(base, "SOURCE_MISMATCH", "sourceId");
  }

  let result = existing ? resultFor(base, existing, source, now) : base;

  if (
    item.action === "UPSERT" &&
    existing &&
    (existing.publicationStatus === "SUPPRESSED" || existing.sourceStatus === "DELETED")
  ) {
    return reject(
      result,
      "RESTORE_REQUIRES_OPERATOR",
      null,
      "An operator must restore this listing"
    );
  }

  if (existing && observedAt < existing.observedAt) {
    return { ...result, outcome: "ignored_stale" };
  }

  if (
    item.action === "UPSERT" &&
    item.sourceUpdatedAt &&
    existing?.sourceUpdatedAt &&
    new Date(item.sourceUpdatedAt) < existing.sourceUpdatedAt
  ) {
    return { ...result, outcome: "ignored_stale" };
  }

  if (item.action === "SOURCE_DELETED") {
    if (!existing) {
      return { ...base, outcome: "unchanged" };
    }
    if (
      existing.sourceStatus === "DELETED" &&
      observedAt.getTime() === existing.observedAt.getTime()
    ) {
      return { ...result, outcome: "unchanged" };
    }
    const next: CommunityListing = {
      ...existing,
      sourceStatus: "DELETED",
      sourceUrl,
      observedAt,
      lastVerifiedAt: observedAt,
      receivedAt: now,
      updatedAt: now,
      version: existing.version + 1,
    };
    if (!dryRun) {
      await db.communityListing.update({
        where: { id: existing.id },
        data: {
          sourceStatus: "DELETED",
          sourceUrl,
          observedAt,
          lastVerifiedAt: observedAt,
          receivedAt: now,
          updatedAt: now,
          version: next.version,
        },
      });
    }
    return { ...resultFor(base, next, source, now, true), outcome: "updated" };
  }

  // UPSERT path
  const snapshot = item.listing;
  for (const field of ["sourcePostedAt", "sourceUpdatedAt"] as const) {
    if (item[field] && Date.parse(item[field]!) > observedAt.getTime() + 300000) {
      return reject(result, "INVALID_SOURCE_TIMESTAMP", field);
    }
  }

  const startsAt = new Date(snapshot.startsAt);
  const endsAt = snapshot.endsAt ? new Date(snapshot.endsAt) : null;
  if (!existing && startsAt <= now) {
    return reject(
      result,
      "START_NOT_IN_FUTURE",
      "listing.startsAt",
      "New listing start time must be in the future"
    );
  }

  if (snapshot.venue?.mapsUrl && !normalizeMapsUrl(snapshot.venue.mapsUrl)) {
    return reject(result, "INVALID_MAPS_URL", "listing.venue.mapsUrl");
  }

  let normalizedPhone: string | null = null;
  if (snapshot.hostPhone) {
    normalizedPhone = normalizeVnPhone(snapshot.hostPhone);
    if (!normalizedPhone) {
      return reject(
        result,
        "INVALID_PHONE",
        "listing.hostPhone",
        "Phone must be a valid Vietnamese mobile or landline number"
      );
    }
  }

  let resolvedVenue: Awaited<ReturnType<typeof resolveOrCreateCommunityVenue>>;
  try {
    resolvedVenue = await resolveOrCreateCommunityVenue(
      db,
      {
        venueId: snapshot.venueId,
        venue: snapshot.venue,
        sourceId: source.id,
      },
      { dryRun }
    );
  } catch {
    return reject(result, "INVALID_AREA", "listing.venue.areaCode", "Area is not configured");
  }

  if (!resolvedVenue) {
    return reject(
      result,
      "INVALID_VENUE",
      snapshot.venueId ? "listing.venueId" : "listing.venue",
      "Venue not found or invalid"
    );
  }

  // Deduplicate cross-posts / re-posts by the same host at the same venue & start time.
  if (!existing && normalizedPhone) {
    if (!dryRun) {
      await db.$queryRaw`SELECT pg_advisory_xact_lock(hashtextextended(${`community-dedupe:${normalizedPhone}:${startsAt.toISOString()}`}, 0))::text`;
    }
    const candidates = await db.communityListing.findMany({
      where: {
        publicationStatus: "PUBLISHED",
        sourceStatus: { in: ["RECRUITING", "UNKNOWN", "FULL"] },
        hostPhone: normalizedPhone,
        startsAt,
      },
      include: { source: true, venue: true },
      orderBy: [{ firstSeenAt: "asc" }, { id: "asc" }],
      take: 20,
    });
    const duplicate = candidates.find((candidate) =>
      venuesLikelySame(
        resolvedVenue.venue.id,
        resolvedVenue.venue.name,
        candidate.venueId,
        candidate.venue.name
      )
    );
    if (duplicate) {
      if (resolvedVenue.created && !dryRun) {
        await db.venue.delete({ where: { id: resolvedVenue.venue.id } });
      }
      const visibleToClient = allowedSourceIds.includes(duplicate.sourceId);
      const deduped = resultFor(base, duplicate, duplicate.source, now, visibleToClient);
      deduped.warnings.push("DUPLICATE_CROSS_POST");
      return { ...deduped, outcome: "unchanged" };
    }
  }

  const skillLevels = normalizeSkillLevels(snapshot.skillLevels);
  const title =
    snapshot.title ?? `${resolvedVenue.venue.name} · ${formatSkillLevels(skillLevels)}`;
  const publicationStatus = source.publicEnabled ? "PUBLISHED" : "NEEDS_REVIEW";
  const publishedAt =
    existing?.publishedAt ?? (publicationStatus === "PUBLISHED" ? now : null);
  const sourcePostedAt = item.sourcePostedAt
    ? new Date(item.sourcePostedAt)
    : existing?.sourcePostedAt ?? null;
  const sourceUpdatedAt = item.sourceUpdatedAt
    ? new Date(item.sourceUpdatedAt)
    : existing?.sourceUpdatedAt ?? null;

  const imageUrls =
    persistedImageUrls !== undefined
      ? persistedImageUrls
      : snapshot.imageUrls !== undefined
        ? snapshot.imageUrls
        : (existing?.imageUrls ?? []);

  const next: CommunityListing = {
    id: existing?.id ?? randomUUID(),
    platform: source.platform,
    sourceId: source.id,
    sourcePostId: item.sourcePostId,
    sourceUrl,
    title,
    description: snapshot.description ?? null,
    startsAt,
    endsAt,
    timeZone: snapshot.timeZone,
    venueId: resolvedVenue.venue.id,
    skillLevels,
    feeVnd: snapshot.feeVnd ?? null,
    requestedPlayers: snapshot.requestedPlayers ?? null,
    organizerName: snapshot.organizerName ?? null,
    hostPhone: normalizedPhone,
    imageUrls,
    sourcePostedAt,
    sourceUpdatedAt,
    observedAt,
    receivedAt: now,
    lastVerifiedAt: observedAt,
    firstSeenAt: existing?.firstSeenAt ?? now,
    publishedAt,
    publicationStatus,
    sourceStatus: snapshot.sourceStatus,
    version: existing ? existing.version + 1 : 1,
    createdAt: existing?.createdAt ?? now,
    updatedAt: now,
  };

  const prevHash = existing ? canonicalSnapshotHash(existing) : null;
  const nextHash = canonicalSnapshotHash(next);

  if (existing && observedAt.getTime() === existing.observedAt.getTime()) {
    if (prevHash !== nextHash) {
      return reject(
        result,
        "OBSERVATION_CONFLICT",
        "observedAt",
        "Different snapshots have the same observation time"
      );
    }
    return { ...result, outcome: "unchanged" };
  }

  const outcome =
    next.publicationStatus === "NEEDS_REVIEW"
      ? "needs_review"
      : !existing
        ? "created"
        : prevHash === nextHash
          ? "unchanged"
          : "updated";

  if (!dryRun) {
    const data = {
      platform: next.platform,
      sourceId: next.sourceId,
      sourcePostId: next.sourcePostId,
      sourceUrl: next.sourceUrl,
      title: next.title,
      description: next.description,
      startsAt: next.startsAt,
      endsAt: next.endsAt,
      timeZone: next.timeZone,
      venueId: next.venueId,
      skillLevels: next.skillLevels,
      feeVnd: next.feeVnd,
      requestedPlayers: next.requestedPlayers,
      organizerName: next.organizerName,
      hostPhone: next.hostPhone,
      imageUrls: next.imageUrls,
      sourcePostedAt: next.sourcePostedAt,
      sourceUpdatedAt: next.sourceUpdatedAt,
      observedAt: next.observedAt,
      receivedAt: next.receivedAt,
      lastVerifiedAt: next.lastVerifiedAt,
      publishedAt: next.publishedAt,
      publicationStatus: next.publicationStatus,
      sourceStatus: next.sourceStatus,
      version: next.version,
      updatedAt: next.updatedAt,
    };

    if (existing) {
      await db.communityListing.update({ where: { id: existing.id }, data });
    } else {
      await db.communityListing.create({
        data: { id: next.id, firstSeenAt: next.firstSeenAt, ...data },
      });
    }
  }

  result = resultFor(base, next, source, now, Boolean(existing) || !dryRun);
  if (resolvedVenue.created) {
    result.warnings.push("DRAFT_VENUE_CREATED");
  }
  return { ...result, outcome };
}

export async function ingestCommunityBatch(
  client: IntegrationClient,
  batch: CommunityBatchInput,
  mediaOrigin = env.PUBLIC_API_URL ?? `http://localhost:${env.API_PORT}`
): Promise<CommunityItemResult[]> {
  const results: CommunityItemResult[] = [];
  for (const [index, raw] of batch.items.entries()) {
    const candidate =
      raw && typeof raw === "object" && "operationId" in raw ? raw.operationId : null;
    const operationId =
      typeof candidate === "string" && candidate.length > 0 && candidate.length <= 128
        ? candidate
        : null;
    const base = resultBase(index, operationId);
    const payloadHash = communityPayloadHash(raw);
    try {
      // Download external post images outside the DB transaction so slow CDNs never hold locks.
      let persistedImageUrls: string[] | undefined;
      if (!batch.dryRun) {
        const preParsed = CommunityIngestItemSchema.safeParse(raw);
        if (
          preParsed.success &&
          preParsed.data.action === "UPSERT" &&
          preParsed.data.listing.imageUrls !== undefined
        ) {
          persistedImageUrls = await ingestCommunityImages(
            preParsed.data.listing.imageUrls,
            mediaOrigin
          );
        }
      }

      const result = await prisma.$transaction(
        async (tx) => {
          if (operationId) {
            if (!batch.dryRun) {
              await tx.$queryRaw`SELECT pg_advisory_xact_lock(hashtextextended(${`community-operation:${client.id}:${operationId}`}, 0))::text`;
            }
            const previous = await tx.communityIngestOperation.findUnique({
              where: {
                integrationClientId_operationId: {
                  integrationClientId: client.id,
                  operationId,
                },
              },
            });
            if (previous) {
              if (previous.payloadHash !== payloadHash) {
                return reject(
                  base,
                  "IDEMPOTENCY_CONFLICT",
                  "operationId",
                  "Operation ID was used with a different payload"
                );
              }
              return {
                ...(previous.result as unknown as CommunityItemResult),
                index,
                replayed: true,
              };
            }
          }
          const applied = await applyItem(
            tx,
            raw,
            base,
            batch.dryRun,
            client.sourceIds,
            persistedImageUrls
          );
          if (!batch.dryRun && operationId) {
            await tx.communityIngestOperation.create({
              data: {
                integrationClientId: client.id,
                operationId,
                payloadHash,
                result: applied as unknown as Prisma.InputJsonValue,
                listingId: applied.listingId,
              },
            });
          }
          return applied;
        },
        { timeout: 15000 }
      );
      results.push(result);
    } catch {
      results.push({
        ...base,
        outcome: "retryable_error",
        errors: [
          {
            code: "TEMPORARY_FAILURE",
            field: null,
            message: "Retry this operation with its original payload",
          },
        ],
      });
    }
  }
  return results;
}
