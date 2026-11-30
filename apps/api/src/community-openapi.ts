import { z } from "zod";
import {
  CommunityEffectiveStatusSchema,
  CommunityIngestItemSchema,
  CommunityPublicationStatusSchema,
  CommunityReportSchema,
  CommunitySourceStatusSchema,
  SkillLevelSchema,
} from "@voi/shared";

const ref = (name: string) => ({ $ref: `#/components/schemas/${name}` });
const json = (schema: unknown) => ({ "application/json": { schema } });
const string = { type: "string" };
const nullableString = { type: ["string", "null"] };
const date = { type: "string", format: "date-time" };
const nullableDate = { type: ["string", "null"], format: "date-time" };
const nullableInt = { type: ["integer", "null"], minimum: 0 };
const generated = (schema: z.ZodType) =>
  z.toJSONSchema(schema, { io: "input", unrepresentable: "any" });
const object = (
  properties: Record<string, unknown>,
  required = Object.keys(properties)
) => ({ type: "object", additionalProperties: false, properties, required });

const errors = Object.fromEntries(
  [400, 401, 403, 404, 413, 429, 500].map((code) => [
    String(code),
    {
      description: (
        {
          400: "Invalid envelope or query",
          401: "Missing, invalid, expired, or revoked integration key",
          403: "Scope or source denied; batch has no mutations",
          404: "Listing is unavailable",
          413: "Body exceeds configured limit",
          429: "Rate limit exceeded; retry with the same operation IDs",
          500: "Temporary failure; retry with the same operation IDs",
        } as Record<number, string>
      )[code],
      content: json(ref("ErrorResponse")),
      ...(code === 429
        ? {
            headers: {
              "Retry-After": {
                schema: { type: "integer" },
                description: "Seconds before retry",
              },
            },
          }
        : {}),
    },
  ])
);

const integrationSecurity = [{ integrationKey: [] }];
const idParameter = { name: "id", in: "path", required: true, schema: string };
const queryParameter = (name: string, schema: unknown, required = false) => ({
  name,
  in: "query",
  required,
  schema,
});

const listingProperties = {
  id: string,
  title: string,
  description: nullableString,
  startsAt: date,
  endsAt: nullableDate,
  timeZone: string,
  venue: ref("Venue"),
  skillLevels: { type: "array", minItems: 1, items: ref("SkillLevel") },
  feeVnd: nullableInt,
  requestedPlayers: nullableInt,
  organizerName: nullableString,
  hostPhone: nullableString,
  imageUrls: { type: "array", maxItems: 4, items: { type: "string", format: "uri" } },
  source: object({
    id: string,
    name: string,
    platform: { const: "FACEBOOK" },
    url: { type: "string", format: "uri" },
  }),
  sourceUrl: { type: "string", format: "uri" },
  sourcePostedAt: nullableDate,
  lastVerifiedAt: date,
  effectiveStatus: ref("CommunityEffectiveStatus"),
  stale: { type: "boolean" },
};

export const communityOpenApiSchemas = {
  CommunitySourceStatus: generated(CommunitySourceStatusSchema),
  CommunityPublicationStatus: generated(CommunityPublicationStatusSchema),
  CommunityEffectiveStatus: generated(CommunityEffectiveStatusSchema),
  Venue: object({
    id: string,
    name: string,
    address: nullableString,
    district: nullableString,
    areaCode: nullableString,
    areaLabel: nullableString,
    latitude: { type: ["number", "null"] },
    longitude: { type: ["number", "null"] },
    mapsUrl: { type: "string", format: "uri" },
    imageUrl: nullableString,
    locationVerified: { type: "boolean" },
    status: string,
  }),
  SkillCatalog: object({
    levels: {
      type: "array",
      items: object({
        code: ref("SkillLevel"),
        label: string,
        order: { type: "integer" },
      }),
    },
  }),
  CommunityIngestItem: generated(CommunityIngestItemSchema),
  CommunityBatch: object(
    {
      schemaVersion: { const: 3 },
      runId: { type: "string", minLength: 1, maxLength: 128 },
      dryRun: { type: "boolean", default: false },
      items: {
        type: "array",
        minItems: 1,
        maxItems: 25,
        items: ref("CommunityIngestItem"),
      },
    },
    ["schemaVersion", "runId", "items"]
  ),
  CommunityItemError: object({
    code: {
      type: "string",
      enum: [
        "INVALID_ITEM",
        "FUTURE_OBSERVATION",
        "SOURCE_DISABLED",
        "INVALID_SOURCE_URL",
        "SOURCE_MISMATCH",
        "RESTORE_REQUIRES_OPERATOR",
        "INVALID_PHONE",
        "INVALID_AREA",
        "INVALID_VENUE",
        "INVALID_MAPS_URL",
        "INVALID_SOURCE_TIMESTAMP",
        "START_NOT_IN_FUTURE",
        "OBSERVATION_CONFLICT",
        "IDEMPOTENCY_CONFLICT",
        "TEMPORARY_FAILURE",
      ],
    },
    field: nullableString,
    message: string,
  }),
  CommunityItemResult: object({
    index: { type: "integer", minimum: 0 },
    operationId: nullableString,
    outcome: {
      type: "string",
      enum: [
        "created",
        "updated",
        "unchanged",
        "ignored_stale",
        "needs_review",
        "rejected",
        "retryable_error",
      ],
    },
    replayed: { type: "boolean" },
    listingId: nullableString,
    venueId: nullableString,
    publicationStatus: {
      anyOf: [ref("CommunityPublicationStatus"), { type: "null" }],
    },
    effectiveStatus: {
      anyOf: [ref("CommunityEffectiveStatus"), { type: "null" }],
    },
    publicUrl: nullableString,
    warnings: {
      type: "array",
      items: {
        type: "string",
        enum: ["AVAILABILITY_UNCONFIRMED", "DRAFT_VENUE_CREATED"],
      },
    },
    errors: { type: "array", items: ref("CommunityItemError") },
  }),
  CommunityBatchResponse: object({
    runId: string,
    dryRun: { type: "boolean" },
    results: { type: "array", items: ref("CommunityItemResult") },
  }),
  CommunityListing: object(listingProperties),
  CommunityListingFeed: object({
    listings: { type: "array", items: ref("CommunityListing") },
    nextCursor: nullableString,
  }),
  CommunityListingDetail: object({ listing: ref("CommunityListing") }),
  CommunityIntegrationListing: object({
    id: string,
    sourceId: string,
    sourcePostId: string,
    sourceUrl: string,
    publicationStatus: ref("CommunityPublicationStatus"),
    sourceStatus: ref("CommunitySourceStatus"),
    effectiveStatus: ref("CommunityEffectiveStatus"),
    startsAt: date,
    observedAt: date,
    sourceUpdatedAt: nullableDate,
    firstSeenAt: date,
    lastVerifiedAt: date,
    version: { type: "integer" },
    venue: ref("Venue"),
    skillLevels: { type: "array", items: ref("SkillLevel") },
    hostPhone: nullableString,
    publicUrl: nullableString,
  }),
  CommunityIntegrationFeed: object({
    listings: { type: "array", items: ref("CommunityIntegrationListing") },
    nextCursor: nullableString,
  }),
  CommunityReport: generated(CommunityReportSchema),
  CommunityReportResponse: object({ reportId: string, status: { const: "OPEN" } }),
  CommunityAreas: object({
    areas: { type: "array", items: object({ code: string, label: string }) },
  }),
};

export const communityOpenApiPaths = {
  "/community-listings/skills": {
    get: {
      summary: "Read the unified 9-level Vietnamese skill catalog",
      security: [],
      responses: {
        "200": {
          description: "Unified skill levels shared across native and community sessions",
          content: json(ref("SkillCatalog")),
        },
        ...errors,
      },
    },
  },
  "/venues": {
    get: {
      summary: "Search canonical verified venues",
      security: [],
      parameters: [
        queryParameter("q", string),
        queryParameter("areaCode", string),
        queryParameter("district", string),
        queryParameter("limit", {
          type: "integer",
          minimum: 1,
          maximum: 200,
          default: 100,
        }),
      ],
      responses: {
        "200": {
          description: "Canonical verified venues with district and map coordinates",
          content: json(object({ venues: { type: "array", items: ref("Venue") } })),
        },
        ...errors,
      },
    },
  },
  "/integrations/community-listings/catalog": {
    get: {
      summary: "Read skill levels, areas, and canonical verified venues for extraction",
      security: integrationSecurity,
      responses: {
        "200": {
          description: "Skill levels, enabled areas, and verified venues with aliases",
          content: json({
            type: "object",
            properties: {
              levels: { type: "array", items: { type: "object" } },
              areas: { type: "array", items: { type: "object" } },
              venues: { type: "array", items: ref("Venue") },
            },
          }),
        },
        ...errors,
      },
    },
  },
  "/community-listings/statistics": {
    get: {
      summary: "Read active community listing statistics",
      security: [],
      responses: {
        "200": {
          description: "Counts of upcoming published posts by skill and venue",
          content: json({ type: "object" }),
        },
        ...errors,
      },
    },
  },
  "/community-listings/{id}/events": {
    post: {
      summary: "Record a public listing view or contact click",
      security: [],
      parameters: [idParameter],
      requestBody: {
        required: true,
        content: json({
          oneOf: [
            object({ type: { const: "VIEW" } }),
            object({
              type: { const: "CONTACT" },
              contactType: {
                type: "string",
                enum: ["SOURCE", "ZALO", "PHONE", "FACEBOOK"],
              },
            }),
          ],
        }),
      },
      responses: { "204": { description: "Event recorded" }, ...errors },
    },
  },
  "/integrations/community-listings/batch": {
    post: {
      summary: "Import clean v3 community listing snapshots or deletion tombstones",
      security: integrationSecurity,
      description:
        "Schema v3: requires non-null startsAt, canonical venueId (or fallback venue proposal creating a draft Venue), skillLevels[] from the unified 9-level VN enum, and optional normalized hostPhone.",
      requestBody: { required: true, content: json(ref("CommunityBatch")) },
      responses: {
        "200": {
          description: "Per-item outcomes",
          content: json(ref("CommunityBatchResponse")),
        },
        ...errors,
      },
    },
  },
  "/integrations/community-listings": {
    get: {
      summary: "Read source-scoped recheck queue",
      security: integrationSecurity,
      parameters: [
        queryParameter("sourceId", string, true),
        queryParameter("needsRecheck", { type: "boolean", default: true }),
        queryParameter("cursor", string),
        queryParameter("limit", {
          type: "integer",
          default: 25,
          minimum: 1,
          maximum: 50,
        }),
      ],
      responses: {
        "200": {
          description: "Source-scoped listing status",
          content: json(ref("CommunityIntegrationFeed")),
        },
        ...errors,
      },
    },
  },
  "/integrations/community-listings/{id}": {
    get: {
      summary: "Read current source-scoped listing status",
      security: integrationSecurity,
      parameters: [idParameter],
      responses: {
        "200": {
          description: "Current listing status",
          content: json(object({ listing: ref("CommunityIntegrationListing") })),
        },
        ...errors,
      },
    },
  },
  "/community-listings": {
    get: {
      summary: "Discover public community listings",
      security: [],
      parameters: [
        queryParameter("areaCode", string),
        queryParameter("district", string),
        queryParameter("venueId", string),
        queryParameter("skill", generated(SkillLevelSchema)),
        queryParameter("date", { type: "string", format: "date" }),
        queryParameter("timeZone", { type: "string", default: "Asia/Ho_Chi_Minh" }),
        queryParameter("cursor", string),
        queryParameter("limit", {
          type: "integer",
          minimum: 1,
          maximum: 50,
          default: 20,
        }),
      ],
      responses: {
        "200": {
          description: "Anonymous allowlisted feed",
          content: json(ref("CommunityListingFeed")),
        },
        ...errors,
      },
    },
  },
  "/community-listings/areas": {
    get: {
      summary: "List configured public area filters",
      security: [],
      responses: {
        "200": {
          description: "Enabled areas",
          content: json(ref("CommunityAreas")),
        },
        ...errors,
      },
    },
  },
  "/community-listings/{id}": {
    get: {
      summary: "Read public listing detail",
      security: [],
      parameters: [idParameter],
      responses: {
        "200": {
          description: "Public listing",
          content: json(ref("CommunityListingDetail")),
        },
        ...errors,
      },
    },
  },
  "/community-listings/{id}/reports": {
    post: {
      summary: "Report an issue with a public listing",
      security: [],
      parameters: [idParameter],
      requestBody: { required: true, content: json(ref("CommunityReport")) },
      responses: {
        "201": {
          description: "Report queued for operator review",
          content: json(ref("CommunityReportResponse")),
        },
        ...errors,
      },
    },
  },
};
