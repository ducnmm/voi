import {
  formatSkillLevels,
  SKILL_LEVEL_LABELS,
  type CommunityListingDTO,
  type SkillLevel,
} from "@voi/shared";

type Translate = (text: string, values?: unknown[]) => string;

export const communitySkillLabels: Record<SkillLevel, string> = SKILL_LEVEL_LABELS;

export const communityStatusLabels: Record<
  CommunityListingDTO["effectiveStatus"],
  string
> = {
  OPEN: "Liên hệ xác nhận",
  FULL: "Đã đủ người",
  CANCELLED: "Đã hủy",
  EXPIRED: "Đã qua giờ bắt đầu",
  UNAVAILABLE: "Không còn hiển thị",
};

export function phoneTelHref(hostPhone: string | null | undefined): string | null {
  if (!hostPhone) return null;
  const clean = hostPhone.replace(/[\s().-]/g, "");
  return /^\+?\d{8,15}$/.test(clean) ? `tel:${clean}` : null;
}

export function phoneZaloHref(hostPhone: string | null | undefined): string | null {
  if (!hostPhone) return null;
  const clean = hostPhone.replace(/[\s().-]/g, "").replace(/^\+/, "");
  return /^\d{8,15}$/.test(clean) ? `https://zalo.me/${clean}` : null;
}

export function communitySourceHref(
  value: string,
  hosts = ["facebook.com", "www.facebook.com", "m.facebook.com", "mbasic.facebook.com"]
): string | null {
  try {
    const url = new URL(value);
    return url.protocol === "https:" &&
      !url.username &&
      !url.password &&
      !url.port &&
      hosts.includes(url.hostname)
      ? url.href
      : null;
  } catch {
    return null;
  }
}

export function communitySkillSummary(skillLevels: readonly SkillLevel[]): string {
  return formatSkillLevels(skillLevels);
}

export function communityFee(
  listing: Pick<CommunityListingDTO, "feeVnd">,
  locale: string,
  t: Translate
): string {
  if (listing.feeVnd === null) return t("Thương lượng");
  if (listing.feeVnd === 0) return t("Miễn phí");
  return new Intl.NumberFormat(locale, {
    style: "currency",
    currency: "VND",
    maximumFractionDigits: 0,
  }).format(listing.feeVnd);
}

export function communityDate(
  value: string,
  timeZone: string,
  locale: string,
  withTime = false
): string {
  return new Intl.DateTimeFormat(locale, {
    timeZone,
    day: "numeric",
    month: "short",
    year: "numeric",
    ...(withTime
      ? { hour: "2-digit", minute: "2-digit", hourCycle: "h23" as const }
      : { weekday: "short" as const }),
  }).format(new Date(value));
}

export function communityTime(
  listing: Pick<CommunityListingDTO, "startsAt" | "endsAt" | "timeZone">,
  locale: string,
  t: Translate
): string {
  const time = (value: string) =>
    new Intl.DateTimeFormat(locale, {
      timeZone: listing.timeZone,
      hour: "2-digit",
      minute: "2-digit",
      hourCycle: "h23",
    }).format(new Date(value));
  const start = time(listing.startsAt);
  if (!listing.endsAt) return t("Từ {0}", [start]);
  const sameDay =
    communityDate(listing.startsAt, listing.timeZone, locale) ===
    communityDate(listing.endsAt, listing.timeZone, locale);
  return `${start} – ${time(listing.endsAt)}${
    sameDay ? "" : ` (${communityDate(listing.endsAt, listing.timeZone, locale)})`
  }`;
}

const COURT_COVER_COUNT = 4;

/** Deterministic Tier 2 court cover URL (FNV-1a 32-bit hash shared with iOS CourtCoverAsset). */
export function courtCoverUrl(seed?: string | null): string {
  if (!seed) return "/courts/court-1.jpg";
  const bytes = new TextEncoder().encode(seed);
  let hash = 2166136261;
  for (const byte of bytes) {
    hash ^= byte;
    hash = Math.imul(hash, 16777619) >>> 0;
  }
  return `/courts/court-${(hash % COURT_COVER_COUNT) + 1}.jpg`;
}

/** Resolves Tier 0 (post photos) → Tier 1 (venue photo); empty means use Tier 2 courtCoverUrl. */
export function listingImageUrls(listing: {
  imageUrls?: readonly string[] | null;
  venue?: { imageUrl?: string | null } | null;
}): string[] {
  const postPhotos = (listing.imageUrls ?? []).filter(
    (url): url is string => typeof url === "string" && url.length > 0
  );
  if (postPhotos.length > 0) return postPhotos;
  const venuePhoto = listing.venue?.imageUrl?.trim();
  return venuePhoto ? [venuePhoto] : [];
}

/** Deduplicated single-string location (avoids repeating district/city already in address). */
export function communityLocationText(venue: {
  address?: string | null;
  district?: string | null;
  areaLabel?: string | null;
  areaCode?: string | null;
}): string {
  const rawAddress = venue.address?.trim() ?? "";
  const lowerAddress = rawAddress.toLowerCase();
  const areaText = venue.areaLabel ?? venue.areaCode ?? "";
  const parts: string[] = [];
  if (rawAddress) parts.push(rawAddress);
  if (venue.district && !lowerAddress.includes(venue.district.toLowerCase())) {
    parts.push(venue.district);
  }
  const hasCityInAddress =
    lowerAddress.includes("tp.hcm") ||
    lowerAddress.includes("hồ chí minh") ||
    lowerAddress.includes("hà nội") ||
    lowerAddress.includes("đà nẵng") ||
    (areaText && lowerAddress.includes(areaText.toLowerCase()));
  if (areaText && !hasCityInAddress && !parts.includes(areaText)) {
    parts.push(areaText);
  }
  return parts.join(" · ");
}
