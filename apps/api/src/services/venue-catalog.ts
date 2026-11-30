import type {
  CommunityArea,
  Prisma,
  Venue,
  VenueAlias,
  VenueExternalRef,
} from "@prisma/client";
import type { CommunityVenueProposal, VenueDTO } from "@voi/shared";
import { badRequest } from "../utils/api-error.js";

export type VenueWithRefs = Venue & {
  externalRefs?: VenueExternalRef[];
  aliases?: { name: string }[];
  area?: CommunityArea | null;
};

export const venueInclude = {
  externalRefs: true,
  area: true,
} as const;

export function normalizeVenueToken(text: string | null | undefined): string {
  return (text ?? "")
    .normalize("NFD")
    .replace(/[\u0300-\u036f]/g, "")
    .replace(/đ/g, "d")
    .replace(/Đ/g, "D")
    .toLowerCase()
    .replace(/\bthe\s*b\b/g, "theb")
    .replace(/^(?:san\s+)?cau\s+long\s+|^san\s+|^clb\s+cau\s+long\s+/g, "")
    .replace(/[^a-z0-9]+/g, " ")
    .trim()
    .replace(/\s+/g, " ");
}

export function normalizeMapsUrl(raw: string | null | undefined): string | null {
  if (!raw) return null;
  try {
    const url = new URL(raw);
    if (url.protocol !== "https:" || url.username || url.password || url.port) return null;
    if (
      ["www.google.com", "google.com", "maps.google.com"].includes(url.hostname) &&
      /^\/maps(?:\/|$)/.test(url.pathname)
    ) {
      return url.href;
    }
    if (url.hostname === "maps.app.goo.gl" && /^\/[A-Za-z0-9_-]+\/?$/.test(url.pathname)) {
      return url.href;
    }
  } catch {
    // Source URLs are never fetched by this resolver.
  }
  return null;
}

export function venueSearchUrl(
  name: string | null,
  address: string | null,
  district?: string | null,
  areaLabel?: string | null
): string {
  return `https://www.google.com/maps/search/?api=1&query=${encodeURIComponent(
    [name, address, district, areaLabel].filter(Boolean).join(", ")
  )}`;
}

export function presentVenue(venue: VenueWithRefs, now = new Date()): VenueDTO {
  const valid =
    venue.status === "VERIFIED" &&
    venue.latitude !== null &&
    venue.longitude !== null &&
    Boolean(venue.locationVerifiedAt) &&
    ["OWNER", "MANUAL", "OSM_LICENSED"].includes(venue.locationSource ?? "") &&
    (!venue.locationExpiresAt || venue.locationExpiresAt > now);

  const google = venue.externalRefs?.find(
    (ref) => ref.provider === "GOOGLE" && (!ref.expiresAt || ref.expiresAt > now)
  );
  const mapsUrl = google
    ? `https://www.google.com/maps/search/?api=1&query=${encodeURIComponent(
        [venue.name, venue.address].filter(Boolean).join(", ")
      )}&query_place_id=${encodeURIComponent(google.placeId)}`
    : venueSearchUrl(
        venue.name,
        venue.address,
        venue.district,
        venue.area?.label ?? venue.areaCode
      );

  return {
    id: venue.id,
    name: venue.name,
    address: venue.address,
    district: venue.district,
    areaCode: venue.areaCode,
    areaLabel: venue.area?.label ?? null,
    latitude: valid ? venue.latitude : null,
    longitude: valid ? venue.longitude : null,
    mapsUrl,
    imageUrl: venue.imageUrl ?? null,
    locationVerified: valid,
    status: venue.status,
  };
}

type Db = Prisma.TransactionClient;

/**
 * Resolve a community listing's venue using Strategy A (canonical venueId or alias match)
 * with Strategy B fallback (auto-create a draft UNVERIFIED Venue so new courts aren't dropped).
 */
export async function resolveOrCreateCommunityVenue(
  db: Db,
  input: {
    venueId?: string | null;
    venue?: CommunityVenueProposal | null;
    sourceId: string;
  },
  options: { dryRun: boolean }
): Promise<{ venue: VenueWithRefs; created: boolean } | null> {
  // Strategy A: Direct canonical venueId lookup
  if (input.venueId) {
    const existing = await db.venue.findUnique({
      where: { id: input.venueId },
      include: venueInclude,
    });
    if (!existing) return null;
    return { venue: existing, created: false };
  }

  const proposal = input.venue;
  if (!proposal) return null;

  const normalizedName = normalizeVenueToken(proposal.name);
  if (!normalizedName) return null;

  const areaCode = proposal.areaCode ?? null;
  if (areaCode) {
    const area = await db.communityArea.findUnique({ where: { code: areaCode } });
    if (!area || !area.enabled) {
      throw badRequest("Area is not configured");
    }
  }

  // Strategy A (by alias): check verified aliases first, then draft aliases in the same area
  const aliasMatches = await db.venueAlias.findMany({
    where: {
      normalizedName,
      areaCode: areaCode ?? "",
      OR: [{ sourceId: "" }, { sourceId: input.sourceId }],
    },
    include: { venue: { include: venueInclude } },
    take: 10,
  });

  const verifiedAlias = aliasMatches.find((m) => m.venue.status === "VERIFIED");
  if (verifiedAlias) return { venue: verifiedAlias.venue, created: false };

  const anyAlias = aliasMatches[0];
  if (anyAlias) return { venue: anyAlias.venue, created: false };

  // Check exact case-insensitive venue name match in same area
  const exactVenue = await db.venue.findFirst({
    where: {
      name: { equals: proposal.name, mode: "insensitive" },
      ...(areaCode ? { areaCode } : {}),
    },
    include: venueInclude,
    orderBy: [{ status: "desc" }, { createdAt: "asc" }], // VERIFIED > UNVERIFIED
  });
  if (exactVenue) return { venue: exactVenue, created: false };

  // Strategy B: auto-create draft UNVERIFIED venue + alias so future posts auto-link
  if (options.dryRun) {
    const area = areaCode
      ? await db.communityArea.findUnique({ where: { code: areaCode } })
      : null;
    const now = new Date();
    return {
      venue: {
        id: "dry-run-venue",
        name: proposal.name,
        address: proposal.address ?? null,
        district: proposal.district ?? null,
        areaCode,
        area,
        status: "UNVERIFIED",
        imageUrl: null,
        latitude: null,
        longitude: null,
        locationSource: null,
        locationVerifiedAt: null,
        locationExpiresAt: null,
        verifiedAt: null,
        createdAt: now,
        updatedAt: now,
        externalRefs: [],
      },
      created: true,
    };
  }

  const created = await db.venue.create({
    data: {
      name: proposal.name,
      address: proposal.address ?? null,
      district: proposal.district ?? null,
      areaCode,
      status: "UNVERIFIED",
      aliases: {
        create: {
          name: proposal.name,
          normalizedName,
          normalizedAddress: normalizeVenueToken(proposal.address),
          areaCode: areaCode ?? "",
          sourceId: "",
        },
      },
    },
    include: venueInclude,
  });

  return { venue: created, created: true };
}

export async function selectedNativeVenue(db: Db, id: string | null | undefined) {
  if (!id) return null;
  const venue = await db.venue.findFirst({
    where: { id, status: "VERIFIED" },
    include: venueInclude,
  });
  if (!venue) throw badRequest("Select an existing verified venue");
  return venue;
}
