import type { FastifyInstance } from "fastify";
import type { Prisma } from "@prisma/client";
import {
  CommunityBatchSchema,
  CommunityFeedQuerySchema,
  CommunityRecheckQuerySchema,
  CommunityReportSchema,
  SKILL_LEVEL_LABELS,
  SKILL_LEVELS,
} from "@voi/shared";
import { z } from "zod";
import { env, publicApiOrigin } from "../config/env.js";
import { prisma } from "../db/prisma.js";
import {
  communityRateLimit,
  COMMUNITY_READ_SCOPE,
  COMMUNITY_WRITE_SCOPE,
  requireIntegrationScope,
} from "../plugins/integration-auth.js";
import { ingestCommunityBatch } from "../services/community-ingest.js";
import {
  communityListingInclude,
  presentCommunityListing,
  presentIntegrationListing,
} from "../services/community-presenter.js";
import {
  communityDateBounds,
  decodeCommunityCursor,
  encodeCommunityCursor,
} from "../services/community-validation.js";
import {
  normalizeVenueToken,
  presentVenue,
  venueInclude,
} from "../services/venue-catalog.js";
import { ApiError, forbidden, notFound } from "../utils/api-error.js";

const skillCatalog = () => ({
  levels: SKILL_LEVELS.map((code, index) => ({
    code,
    label: SKILL_LEVEL_LABELS[code],
    order: index,
  })),
});

function publicEnabled(): void {
  if (!env.COMMUNITY_LISTINGS_PUBLIC_ENABLED) throw notFound();
}

const publicWhere: Prisma.CommunityListingWhereInput = {
  publicationStatus: "PUBLISHED",
  sourceStatus: { not: "DELETED" },
  source: { publicEnabled: true },
};

export async function communityListingRoutes(app: FastifyInstance): Promise<void> {
  app.get("/community-listings/skills", async () => {
    publicEnabled();
    return skillCatalog();
  });

  app.get("/venues", async (request) => {
    publicEnabled();
    const query = z
      .object({
        q: z.string().max(120).optional(),
        areaCode: z.string().max(80).optional(),
        district: z.string().max(120).optional(),
        limit: z.coerce.number().int().min(1).max(200).default(100),
      })
      .strict()
      .parse(request.query);

    const venues = await prisma.venue.findMany({
      where: {
        status: "VERIFIED",
        ...(query.areaCode ? { areaCode: query.areaCode } : {}),
        ...(query.district
          ? { district: { contains: query.district, mode: "insensitive" } }
          : {}),
        ...(query.q
          ? {
              OR: [
                { name: { contains: query.q, mode: "insensitive" } },
                { address: { contains: query.q, mode: "insensitive" } },
                { district: { contains: query.q, mode: "insensitive" } },
                { aliases: { some: { name: { contains: query.q, mode: "insensitive" } } } },
                {
                  aliases: {
                    some: { normalizedName: { contains: normalizeVenueToken(query.q) } },
                  },
                },
              ],
            }
          : {}),
      },
      include: venueInclude,
      orderBy: [{ name: "asc" }, { id: "asc" }],
      take: query.limit,
    });

    return { venues: venues.map((venue) => presentVenue(venue)) };
  });

  app.get(
    "/integrations/community-listings/catalog",
    { onRequest: app.authenticateIntegration },
    async (request, reply) => {
      const client = requireIntegrationScope(request, COMMUNITY_READ_SCOPE);
      await communityRateLimit(`rl:community:read:${client.id}`, 120, 60, reply);
      const [areas, venues] = await Promise.all([
        prisma.communityArea.findMany({
          where: { enabled: true },
          select: { code: true, label: true },
          orderBy: { label: "asc" },
        }),
        prisma.venue.findMany({
          where: { status: "VERIFIED" },
          include: { ...venueInclude, aliases: { select: { name: true } } },
          orderBy: [{ areaCode: "asc" }, { name: "asc" }, { id: "asc" }],
          take: 1000,
        }),
      ]);

      return {
        ...skillCatalog(),
        areas,
        venues: venues.map((venue) => ({
          ...presentVenue(venue),
          aliases: [...new Set(venue.aliases.map((a) => a.name))],
        })),
      };
    }
  );

  app.get("/community-listings/statistics", async () => {
    publicEnabled();
    const where: Prisma.CommunityListingWhereInput = {
      AND: [
        publicWhere,
        { startsAt: { gt: new Date() }, sourceStatus: { in: ["RECRUITING", "UNKNOWN"] } },
      ],
    };
    const [total, verifiedVenuePosts, distinctVenues, skillDemand] = await Promise.all([
      prisma.communityListing.count({ where }),
      prisma.communityListing.count({
        where: { AND: [where, { venue: { status: "VERIFIED" } }] },
      }),
      prisma.communityListing.groupBy({ by: ["venueId"], where }),
      Promise.all(
        SKILL_LEVELS.map(async (level) => ({
          level,
          label: SKILL_LEVEL_LABELS[level],
          count: await prisma.communityListing.count({
            where: {
              AND: [
                where,
                level === "OPEN" ? {} : { skillLevels: { hasSome: [level, "OPEN"] } },
              ],
            },
          }),
        }))
      ),
    ]);

    return {
      totalPosts: total,
      verifiedVenuePosts,
      distinctVenues: distinctVenues.length,
      skillDemand,
    };
  });

  app.post(
    "/integrations/community-listings/batch",
    { bodyLimit: 1024 * 1024, onRequest: app.authenticateIntegration },
    async (request, reply) => {
      if (!env.COMMUNITY_LISTINGS_INGEST_ENABLED) {
        throw forbidden("Community ingest is disabled");
      }
      const batch = CommunityBatchSchema.parse(request.body);
      const sourceIds = [
        ...new Set(
          batch.items.flatMap((item) =>
            item &&
            typeof item === "object" &&
            "sourceId" in item &&
            typeof item.sourceId === "string"
              ? [item.sourceId]
              : []
          )
        ),
      ];
      const client = requireIntegrationScope(request, COMMUNITY_WRITE_SCOPE, sourceIds);
      const permitted = await prisma.communitySource.count({
        where: { id: { in: sourceIds }, ingestEnabled: true },
      });
      if (permitted !== sourceIds.length) {
        throw forbidden("One or more sources are unavailable for ingest");
      }
      await communityRateLimit(`rl:community:batch:${client.id}`, 30, 60, reply);
      const mediaOrigin = publicApiOrigin(request.protocol, request.host);
      const results = await ingestCommunityBatch(client, batch, mediaOrigin);
      request.log.info(
        {
          runId: batch.runId,
          schemaVersion: batch.schemaVersion,
          clientId: client.id,
          outcomes: results.map((r) => ({
            operationId: r.operationId,
            listingId: r.listingId,
            venueId: r.venueId,
            outcome: r.outcome,
            codes: r.errors.map((e) => e.code),
          })),
        },
        "Community ingest batch complete"
      );
      return { runId: batch.runId, dryRun: batch.dryRun, results };
    }
  );

  app.get(
    "/integrations/community-listings",
    { onRequest: app.authenticateIntegration },
    async (request, reply) => {
      const query = CommunityRecheckQuerySchema.parse(request.query);
      const client = requireIntegrationScope(request, COMMUNITY_READ_SCOPE, [
        query.sourceId,
      ]);
      await communityRateLimit(`rl:community:read:${client.id}`, 120, 60, reply);
      const now = new Date();
      const cursor = decodeCommunityCursor(query.cursor);
      const scanAt = cursor?.scanAt ?? now;
      const conditions: Prisma.CommunityListingWhereInput[] = [
        { sourceId: query.sourceId, receivedAt: { lte: scanAt } },
      ];
      if (query.needsRecheck === "true") {
        conditions.push({
          publicationStatus: { not: "SUPPRESSED" },
          sourceStatus: { not: "DELETED" },
          startsAt: { gt: now },
        });
      }
      if (cursor) {
        conditions.push({
          OR: [
            { lastVerifiedAt: { gt: cursor.at } },
            { lastVerifiedAt: cursor.at, id: { gt: cursor.id } },
          ],
        });
      }
      const rows = await prisma.communityListing.findMany({
        where: { AND: conditions },
        include: communityListingInclude,
        orderBy: [{ lastVerifiedAt: "asc" }, { id: "asc" }],
        take: query.limit + 1,
      });
      const more = rows.length > query.limit;
      const page = rows.slice(0, query.limit);
      const last = page.at(-1);
      return {
        listings: page.map((row) => presentIntegrationListing(row, now)),
        nextCursor:
          more && last ? encodeCommunityCursor(last.lastVerifiedAt, last.id, scanAt) : null,
      };
    }
  );

  app.get(
    "/integrations/community-listings/:id",
    { onRequest: app.authenticateIntegration },
    async (request, reply) => {
      const client = requireIntegrationScope(request, COMMUNITY_READ_SCOPE);
      await communityRateLimit(`rl:community:read:${client.id}`, 120, 60, reply);
      const { id } = request.params as { id: string };
      const row = await prisma.communityListing.findFirst({
        where: { id, sourceId: { in: client.sourceIds } },
        include: communityListingInclude,
      });
      if (!row) throw notFound("Listing not found");
      return { listing: presentIntegrationListing(row) };
    }
  );

  app.get("/community-listings/areas", async () => {
    publicEnabled();
    const areas = await prisma.communityArea.findMany({
      where: { enabled: true },
      select: { code: true, label: true },
      orderBy: { label: "asc" },
    });
    return { areas };
  });

  app.get("/community-listings", async (request) => {
    publicEnabled();
    const query = CommunityFeedQuerySchema.parse(request.query);
    const cursor = decodeCommunityCursor(query.cursor);
    const now = new Date();
    const conditions: Prisma.CommunityListingWhereInput[] = [
      publicWhere,
      { startsAt: { gt: now }, sourceStatus: { in: ["RECRUITING", "UNKNOWN"] } },
    ];
    if (query.areaCode) conditions.push({ venue: { areaCode: query.areaCode } });
    if (query.district) {
      conditions.push({
        venue: { district: { contains: query.district, mode: "insensitive" } },
      });
    }
    if (query.venueId) conditions.push({ venueId: query.venueId });
    if (query.skill && query.skill !== "OPEN") {
      conditions.push({ skillLevels: { hasSome: [query.skill, "OPEN"] } });
    }
    if (query.date) {
      conditions.push({ startsAt: communityDateBounds(query.date, query.timeZone) });
    }
    if (cursor) {
      conditions.push({
        OR: [
          { startsAt: { gt: cursor.at } },
          { startsAt: cursor.at, id: { gt: cursor.id } },
        ],
      });
    }

    const rows = await prisma.communityListing.findMany({
      where: { AND: conditions },
      include: communityListingInclude,
      orderBy: [{ startsAt: "asc" }, { id: "asc" }],
      take: query.limit + 1,
    });

    const more = rows.length > query.limit;
    const page = rows.slice(0, query.limit);
    const last = page.at(-1);
    return {
      listings: page.map((row) => presentCommunityListing(row, now)),
      nextCursor: more && last ? encodeCommunityCursor(last.startsAt, last.id) : null,
    };
  });

  app.get("/community-listings/:id", async (request) => {
    publicEnabled();
    const { id } = request.params as { id: string };
    const row = await prisma.communityListing.findFirst({
      where: { AND: [publicWhere, { id }] },
      include: communityListingInclude,
    });
    if (!row) throw notFound("Listing not found");
    return { listing: presentCommunityListing(row) };
  });

  app.post(
    "/community-listings/:id/reports",
    { bodyLimit: 8192 },
    async (request, reply) => {
      publicEnabled();
      await communityRateLimit(`rl:community:report:${request.ip}`, 10, 3600, reply);
      const input = CommunityReportSchema.parse(request.body);
      const { id } = request.params as { id: string };
      const row = await prisma.communityListing.findFirst({
        where: { AND: [publicWhere, { id }] },
        select: { id: true },
      });
      if (!row) throw notFound("Listing not found");
      try {
        const report = await prisma.communityListingReport.create({
          data: { listingId: row.id, ...input },
        });
        return reply.code(201).send({ reportId: report.id, status: report.status });
      } catch {
        throw new ApiError(
          500,
          "INTERNAL_SERVER_ERROR",
          "Unable to save report; please retry"
        );
      }
    }
  );
}
