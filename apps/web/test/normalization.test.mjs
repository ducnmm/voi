import { test } from "node:test";
import assert from "node:assert/strict";
import {
  sessionMapCoordinate,
  sessionMapsHref,
  validVenueCoordinate,
  venueMapsHref,
} from "../src/lib/normalization.ts";

const venue = {
  id: "venue-1",
  name: "The B – Hòa Bình",
  address: "316 Hòa Bình",
  district: "Tân Phú",
  areaCode: "hcm",
  areaLabel: "TP. Hồ Chí Minh",
  latitude: 10.7712,
  longitude: 106.6316,
  locationVerified: true,
  mapsUrl: "https://www.google.com/maps/search/?api=1&query=The+B",
  status: "VERIFIED",
};

test("a matched identity never revives expired or unverified location coordinates", () => {
  assert.equal(validVenueCoordinate(venue), true);
  assert.equal(validVenueCoordinate({ ...venue, locationVerified: false }), false);
  assert.equal(validVenueCoordinate({ ...venue, longitude: NaN }), false);
  assert.equal(validVenueCoordinate({ ...venue, latitude: 91 }), false);
  assert.equal(
    sessionMapCoordinate({
      venue: { ...venue, locationVerified: false },
      venueLat: 10.8,
      venueLng: 106.7,
    }),
    null
  );
  assert.deepEqual(
    sessionMapCoordinate({ venue, venueLat: 12, venueLng: 110 }),
    { lat: 10.7712, lng: 106.6316 }
  );
  assert.equal(sessionMapCoordinate({ venueLat: null, venueLng: null }), null);
  assert.deepEqual(sessionMapCoordinate({ venueLat: 10.8, venueLng: 106.7 }), {
    lat: 10.8,
    lng: 106.7,
  });
});

test("Maps actions use safe provider links or escaped source searches", () => {
  assert.equal(venueMapsHref(venue, "old source"), venue.mapsUrl);
  for (const mapsUrl of [
    "javascript:alert(1)",
    "https://www.google.com.evil.test/maps",
    "https://evil.test",
    "https://user:pass@www.google.com/maps",
  ])
    assert.match(
      venueMapsHref({ ...venue, mapsUrl }, "old source"),
      /^https:\/\/www\.google\.com\/maps\/search\/\?api=1&query=/
    );
  assert.equal(venueMapsHref(null, null), null);
  assert.match(
    sessionMapsHref({ venueLat: 10.8, venueLng: 106.7, venueName: "Source name" }),
    /query=10\.8%2C106\.7$/
  );
  assert.match(venueMapsHref(null, "Sân A & B", "123 Đường X"), /S%C3%A2n%20A%20%26%20B/);
});
