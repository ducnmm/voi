-- Add optional image support on Venues (Tier 1) and CommunityListings (Tier 0)
ALTER TABLE "venues"
  ADD COLUMN "image_url" TEXT;

ALTER TABLE "community_listings"
  ADD COLUMN "image_urls" TEXT[] NOT NULL DEFAULT ARRAY[]::TEXT[];
