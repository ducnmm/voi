import type { VenueDTO } from "@voi/shared";

export type VenueSummary = VenueDTO;

export function validVenueCoordinate(
  venue: VenueSummary | null | undefined
): venue is VenueSummary & { latitude: number; longitude: number } {
  return Boolean(
    venue?.locationVerified &&
      venue.latitude !== null &&
      venue.longitude !== null &&
      Number.isFinite(venue.latitude) &&
      Number.isFinite(venue.longitude) &&
      Math.abs(venue.latitude) <= 90 &&
      Math.abs(venue.longitude) <= 180
  );
}

export function sessionMapCoordinate(session: {
  venue?: VenueSummary | null;
  venueLat: number | null;
  venueLng: number | null;
}): { lat: number; lng: number } | null {
  if (session.venue) {
    return validVenueCoordinate(session.venue)
      ? { lat: session.venue.latitude, lng: session.venue.longitude }
      : null;
  }
  const { venueLat: lat, venueLng: lng } = session;
  return lat !== null &&
    lng !== null &&
    Number.isFinite(lat) &&
    Number.isFinite(lng) &&
    Math.abs(lat) <= 90 &&
    Math.abs(lng) <= 180
    ? { lat, lng }
    : null;
}

export function venueMapsHref(
  venue: VenueSummary | null | undefined,
  name: string | null,
  address?: string | null,
  area?: string | null
): string | null {
  if (venue?.mapsUrl) {
    try {
      const url = new URL(venue.mapsUrl);
      if (
        url.protocol === "https:" &&
        !url.username &&
        !url.password &&
        !url.port &&
        ((["www.google.com", "google.com", "maps.google.com"].includes(url.hostname) &&
          url.pathname.startsWith("/maps")) ||
          url.hostname === "maps.app.goo.gl")
      ) {
        return url.href;
      }
    } catch {
      // Fall through to search URL
    }
  }
  const query = [venue?.name || name, venue?.address || address, venue?.district, area]
    .filter(Boolean)
    .join(", ");
  return query
    ? `https://www.google.com/maps/search/?api=1&query=${encodeURIComponent(query)}`
    : null;
}

export function sessionMapsHref(session: {
  venue?: VenueSummary | null;
  venueName: string;
  venueLat: number | null;
  venueLng: number | null;
}): string | null {
  const location = sessionMapCoordinate(session);
  return venueMapsHref(
    session.venue,
    !session.venue && location ? `${location.lat},${location.lng}` : session.venueName
  );
}
