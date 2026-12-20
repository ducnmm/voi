import { z } from "zod";
import { SkillLevelSchema, type SkillLevel } from "./skills.js";

export const CommunitySourceStatusSchema = z.enum([
  "RECRUITING",
  "FULL",
  "CANCELLED",
  "DELETED",
  "UNKNOWN",
]);
export const CommunityPublicationStatusSchema = z.enum([
  "PUBLISHED",
  "NEEDS_REVIEW",
  "SUPPRESSED",
]);
export const CommunityEffectiveStatusSchema = z.enum([
  "OPEN",
  "FULL",
  "CANCELLED",
  "EXPIRED",
  "UNAVAILABLE",
]);

const isoDate = z.string().datetime({ offset: true });
const nullableText = (max: number) => z.string().trim().min(1).max(max).nullable();

const timeZoneSchema = z.string().min(1).max(80).refine((zone) => {
  try {
    new Intl.DateTimeFormat("en", { timeZone: zone });
    return true;
  } catch {
    return false;
  }
}, "Invalid time zone");

/** Fallback venue proposal when a venue is not yet in the canonical verified catalog (Strategy B). */
export const CommunityVenueProposalSchema = z
  .object({
    name: z.string().trim().min(1).max(200),
    address: nullableText(500).optional().default(null),
    district: nullableText(120).optional().default(null),
    areaCode: nullableText(80).optional().default(null),
    mapsUrl: z.string().url().max(1000).nullable().optional().default(null),
  })
  .strict();

export const CommunitySnapshotSchema = z
  .object({
    title: nullableText(160).optional().default(null),
    description: nullableText(2000).optional().default(null),
    startsAt: isoDate,
    endsAt: isoDate.nullable().optional().default(null),
    timeZone: timeZoneSchema.default("Asia/Ho_Chi_Minh"),
    venueId: z.string().trim().min(1).max(128).nullable().optional().default(null),
    venue: CommunityVenueProposalSchema.nullable().optional().default(null),
    skillLevels: z.array(SkillLevelSchema).min(1).max(9).default(["OPEN"]),
    feeVnd: z.number().int().min(0).max(2147483647).nullable().optional().default(null),
    requestedPlayers: z.number().int().min(0).max(1000).nullable().optional().default(null),
    organizerName: nullableText(160).optional().default(null),
    hostPhone: nullableText(60).optional().default(null),
    imageUrls: z.array(z.string().url().max(2000)).max(4).optional(),
    sourceStatus: CommunitySourceStatusSchema.exclude(["DELETED"]).default("RECRUITING"),
  })
  .strict()
  .superRefine((value, ctx) => {
    if (value.endsAt && Date.parse(value.endsAt) <= Date.parse(value.startsAt)) {
      ctx.addIssue({
        code: "custom",
        path: ["endsAt"],
        message: "End must follow start",
      });
    }
    if (!value.venueId && !value.venue) {
      ctx.addIssue({
        code: "custom",
        path: ["venueId"],
        message: "Either venueId or venue proposal is required",
      });
    }
  });

const itemBase = {
  operationId: z.string().min(1).max(128),
  sourceId: z.string().min(1).max(128),
  sourcePostId: z.string().regex(/^\d{1,40}$/),
  sourceUrl: z.string().url().max(1000),
  observedAt: isoDate,
};

export const CommunityIngestItemSchema = z.discriminatedUnion("action", [
  z
    .object({
      ...itemBase,
      action: z.literal("UPSERT"),
      sourcePostedAt: isoDate.nullable().optional().default(null),
      sourceUpdatedAt: isoDate.nullable().optional().default(null),
      listing: CommunitySnapshotSchema,
    })
    .strict(),
  z
    .object({
      ...itemBase,
      action: z.literal("SOURCE_DELETED"),
    })
    .strict(),
]);

export const CommunityBatchSchema = z
  .object({
    schemaVersion: z.literal(3),
    runId: z.string().min(1).max(128),
    dryRun: z.boolean().default(false),
    items: z.array(z.unknown()).min(1).max(25),
  })
  .strict()
  .superRefine((batch, ctx) => {
    const ids = new Set<string>();
    batch.items.forEach((item, index) => {
      const id =
        item && typeof item === "object" && "operationId" in item
          ? item.operationId
          : undefined;
      if (typeof id === "string") {
        if (ids.has(id)) {
          ctx.addIssue({
            code: "custom",
            path: ["items", index, "operationId"],
            message: "Duplicate operationId",
          });
        }
        ids.add(id);
      }
    });
  });

export const CommunityFeedQuerySchema = z
  .object({
    areaCode: z.string().min(1).max(80).optional(),
    district: z.string().trim().min(1).max(120).optional(),
    venueId: z.string().min(1).max(128).optional(),
    skill: SkillLevelSchema.optional(),
    date: z.string().regex(/^\d{4}-\d{2}-\d{2}$/).optional(),
    timeZone: timeZoneSchema.default("Asia/Ho_Chi_Minh"),
    cursor: z.string().min(1).max(1000).optional(),
    limit: z.coerce.number().int().min(1).max(50).default(20),
  })
  .strict();

export const CommunityRecheckQuerySchema = z
  .object({
    sourceId: z.string().min(1).max(128),
    needsRecheck: z.enum(["true", "false"]).default("true"),
    cursor: z.string().min(1).max(1000).optional(),
    limit: z.coerce.number().int().min(1).max(50).default(25),
  })
  .strict();

export const CommunityReportSchema = z
  .object({
    type: z.enum(["WRONG_INFO", "FULL", "CANCELLED", "REMOVAL_REQUEST"]),
    note: z.string().trim().max(1000).optional(),
    reporterContact: z.string().trim().max(200).optional(),
  })
  .strict();

export type CommunityVenueProposal = z.infer<typeof CommunityVenueProposalSchema>;
export type CommunitySnapshot = z.infer<typeof CommunitySnapshotSchema>;
export type CommunityIngestItem = z.infer<typeof CommunityIngestItemSchema>;
export type CommunityBatchInput = z.infer<typeof CommunityBatchSchema>;
export type CommunityFeedQuery = z.infer<typeof CommunityFeedQuerySchema>;
export type CommunityReportInput = z.infer<typeof CommunityReportSchema>;
export type CommunityEffectiveStatus = z.infer<typeof CommunityEffectiveStatusSchema>;
export type CommunityPublicationStatus = z.infer<typeof CommunityPublicationStatusSchema>;

export type CommunityItemResult = {
  index: number;
  operationId: string | null;
  outcome:
    | "created"
    | "updated"
    | "unchanged"
    | "ignored_stale"
    | "needs_review"
    | "rejected"
    | "retryable_error";
  replayed: boolean;
  listingId: string | null;
  venueId: string | null;
  publicationStatus: CommunityPublicationStatus | null;
  effectiveStatus: CommunityEffectiveStatus | null;
  publicUrl: string | null;
  warnings: string[];
  errors: { code: string; field: string | null; message: string }[];
};

export type CommunityBatchResponse = {
  runId: string;
  dryRun: boolean;
  results: CommunityItemResult[];
};

export type VenueDTO = {
  id: string;
  name: string;
  address: string | null;
  district: string | null;
  areaCode: string | null;
  areaLabel: string | null;
  latitude: number | null;
  longitude: number | null;
  mapsUrl: string;
  imageUrl: string | null;
  locationVerified: boolean;
  status: string;
};

export type CommunityListingDTO = {
  id: string;
  title: string;
  description: string | null;
  startsAt: string;
  endsAt: string | null;
  timeZone: string;
  venue: VenueDTO;
  skillLevels: SkillLevel[];
  feeVnd: number | null;
  requestedPlayers: number | null;
  organizerName: string | null;
  hostPhone: string | null;
  imageUrls: string[];
  source: { id: string; name: string; platform: "FACEBOOK"; url: string };
  sourceUrl: string;
  sourcePostedAt: string | null;
  lastVerifiedAt: string;
  effectiveStatus: CommunityEffectiveStatus;
  stale: boolean;
};

export type CommunityListingFeedResponse = {
  listings: CommunityListingDTO[];
  nextCursor: string | null;
};

export type CommunityListingDetailResponse = {
  listing: CommunityListingDTO;
};
