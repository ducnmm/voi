-- Unify SkillLevel to Vietnamese 9-level ladder, support multi-skill arrays on
-- sessions & community listings, link listings strictly to canonical Venues
-- (with Strategy B draft backfill), normalize host_phone, and drop obsolete
-- normalization tables & redundant columns.

-- 1. Create new unified SkillLevel enum
CREATE TYPE "SkillLevel_new" AS ENUM (
  'OPEN',
  'NEWBIE',
  'YEU',
  'TBY',
  'TB_MINUS',
  'TB',
  'TB_PLUS',
  'TBK',
  'KHA'
);

-- 2. Migrate users.default_skill_level
ALTER TABLE "users"
  ALTER COLUMN "default_skill_level" DROP DEFAULT,
  ALTER COLUMN "default_skill_level" TYPE "SkillLevel_new" USING (
    CASE "default_skill_level"::text
      WHEN 'BEGINNER' THEN 'YEU'
      WHEN 'INTERMEDIATE' THEN 'TB'
      WHEN 'ADVANCED' THEN 'KHA'
      ELSE 'OPEN'
    END::"SkillLevel_new"
  ),
  ALTER COLUMN "default_skill_level" SET DEFAULT 'OPEN';

-- 3. Migrate groups.default_skill_level
ALTER TABLE "groups"
  ALTER COLUMN "default_skill_level" DROP DEFAULT,
  ALTER COLUMN "default_skill_level" TYPE "SkillLevel_new" USING (
    CASE "default_skill_level"::text
      WHEN 'BEGINNER' THEN 'YEU'
      WHEN 'INTERMEDIATE' THEN 'TB'
      WHEN 'ADVANCED' THEN 'KHA'
      ELSE 'OPEN'
    END::"SkillLevel_new"
  ),
  ALTER COLUMN "default_skill_level" SET DEFAULT 'OPEN';

-- 4. Migrate sessions.skill_level -> sessions.skill_levels[]
ALTER TABLE "sessions"
  ADD COLUMN "skill_levels" "SkillLevel_new"[] NOT NULL DEFAULT ARRAY['OPEN']::"SkillLevel_new"[];

UPDATE "sessions"
SET "skill_levels" = ARRAY[
  CASE "skill_level"::text
    WHEN 'BEGINNER' THEN 'YEU'
    WHEN 'INTERMEDIATE' THEN 'TB'
    WHEN 'ADVANCED' THEN 'KHA'
    ELSE 'OPEN'
  END::"SkillLevel_new"
];

ALTER TABLE "sessions" DROP COLUMN "skill_level";

-- 5. Swap enum name
DROP TYPE "SkillLevel";
ALTER TYPE "SkillLevel_new" RENAME TO "SkillLevel";

-- 6. Enrich venues with district + area foreign key
ALTER TABLE "venues" ADD COLUMN "district" TEXT;

UPDATE "venues" v
SET "area_code" = NULL
WHERE v."area_code" IS NOT NULL
  AND NOT EXISTS (SELECT 1 FROM "community_areas" a WHERE a."code" = v."area_code");

ALTER TABLE "venues"
  ADD CONSTRAINT "venues_area_code_fkey"
  FOREIGN KEY ("area_code") REFERENCES "community_areas"("code")
  ON DELETE SET NULL ON UPDATE CASCADE;

CREATE INDEX "venues_area_code_district_idx" ON "venues"("area_code", "district");

-- 7. Prepare community_listings new columns
ALTER TABLE "community_listings"
  ADD COLUMN "skill_levels" "SkillLevel"[] NOT NULL DEFAULT ARRAY['OPEN']::"SkillLevel"[],
  ADD COLUMN "host_phone" TEXT;

-- 8. Drop undated or venue-less community listings (startsAt & venue are required)
DELETE FROM "community_listings"
WHERE "starts_at" IS NULL
   OR ("venue_id" IS NULL AND ("venue_name" IS NULL OR btrim("venue_name") = ''));

-- 9. Auto-create draft UNVERIFIED venues for listings with venue_id IS NULL
INSERT INTO "venues" ("id", "name", "address", "area_code", "status", "created_at", "updated_at")
SELECT DISTINCT ON (lower(btrim(cl."venue_name")), COALESCE(cl."area_code", ''))
  'venue-draft-' || substr(md5(lower(btrim(cl."venue_name")) || '|' || COALESCE(cl."area_code", '')), 1, 16) AS id,
  btrim(cl."venue_name") AS name,
  NULLIF(btrim(cl."venue_address"), '') AS address,
  CASE
    WHEN cl."area_code" IS NOT NULL AND EXISTS (SELECT 1 FROM "community_areas" a WHERE a."code" = cl."area_code")
    THEN cl."area_code"
    ELSE NULL
  END AS area_code,
  'UNVERIFIED' AS status,
  NOW(),
  NOW()
FROM "community_listings" cl
WHERE cl."venue_id" IS NULL
  AND cl."venue_name" IS NOT NULL
  AND btrim(cl."venue_name") <> ''
ORDER BY lower(btrim(cl."venue_name")), COALESCE(cl."area_code", ''), cl."created_at" ASC
ON CONFLICT ("id") DO NOTHING;

UPDATE "community_listings" cl
SET "venue_id" = 'venue-draft-' || substr(md5(lower(btrim(cl."venue_name")) || '|' || COALESCE(cl."area_code", '')), 1, 16)
WHERE cl."venue_id" IS NULL
  AND cl."venue_name" IS NOT NULL
  AND btrim(cl."venue_name") <> '';

-- Ensure non-empty title
UPDATE "community_listings" cl
SET "title" = COALESCE(
  NULLIF(btrim(cl."title"), ''),
  (SELECT v."name" FROM "venues" v WHERE v."id" = cl."venue_id"),
  'Kèo cầu lông'
)
WHERE cl."title" IS NULL OR btrim(cl."title") = '';

-- 10. Backfill host_phone from contacts JSON array (PHONE preferred over ZALO)
UPDATE "community_listings" cl
SET "host_phone" = extracted.phone
FROM (
  SELECT
    c_row.id,
    (
      SELECT
        CASE
          WHEN norm ~ '^\+84' THEN '0' || substr(norm, 4)
          WHEN norm ~ '^84[0-9]{9,10}$' THEN '0' || substr(norm, 3)
          ELSE norm
        END
      FROM (
        SELECT
          regexp_replace(
            regexp_replace(elem->>'value', '^https?://(?:www\.)?zalo\.me/', '', 'i'),
            '[^+0-9]', '', 'g'
          ) AS norm,
          CASE elem->>'type' WHEN 'PHONE' THEN 1 WHEN 'ZALO' THEN 2 ELSE 3 END AS prio
        FROM jsonb_array_elements(
          CASE WHEN jsonb_typeof(c_row.contacts::jsonb) = 'array' THEN c_row.contacts::jsonb ELSE '[]'::jsonb END
        ) AS elem
        WHERE elem->>'type' IN ('PHONE', 'ZALO')
      ) cleaned
      WHERE (
        CASE
          WHEN norm ~ '^\+84' THEN '0' || substr(norm, 4)
          WHEN norm ~ '^84[0-9]{9,10}$' THEN '0' || substr(norm, 3)
          ELSE norm
        END
      ) ~ '^(0[35789][0-9]{8}|02[0-9]{9})$'
      ORDER BY prio ASC
      LIMIT 1
    ) AS phone
  FROM "community_listings" c_row
) AS extracted
WHERE cl.id = extracted.id AND extracted.phone IS NOT NULL;

-- 11. Backfill skill_levels from community_skill_requirements (expanding ranges)
WITH rank_map(code, pos) AS (
  VALUES
    ('NEWBIE', 1),
    ('YEU', 2),
    ('YEU_PLUS', 2),
    ('TBY', 3),
    ('TBY_PLUS', 3),
    ('TB_MINUS', 4),
    ('TB', 5),
    ('TB_PLUS', 6),
    ('TBK', 7),
    ('KHA', 8),
    ('KHA_PLUS', 8),
    ('CHUYEN', 8)
),
ladder(pos, lvl) AS (
  VALUES
    (1, 'NEWBIE'::"SkillLevel"),
    (2, 'YEU'::"SkillLevel"),
    (3, 'TBY'::"SkillLevel"),
    (4, 'TB_MINUS'::"SkillLevel"),
    (5, 'TB'::"SkillLevel"),
    (6, 'TB_PLUS'::"SkillLevel"),
    (7, 'TBK'::"SkillLevel"),
    (8, 'KHA'::"SkillLevel")
),
expanded AS (
  SELECT
    r."listing_id",
    ARRAY_AGG(DISTINCT l.lvl ORDER BY l.lvl) AS levels
  FROM "community_skill_requirements" r
  LEFT JOIN rank_map mn ON mn.code = r."min_rank"
  LEFT JOIN rank_map mx ON mx.code = r."max_rank"
  JOIN ladder l
    ON r."mode" = 'RANGE'
   AND l.pos >= COALESCE(mn.pos, 1)
   AND l.pos <= COALESCE(mx.pos, 8)
  WHERE mn.pos IS NOT NULL OR mx.pos IS NOT NULL
  GROUP BY r."listing_id"
)
UPDATE "community_listings" cl
SET "skill_levels" = expanded.levels
FROM expanded
WHERE cl.id = expanded."listing_id"
  AND array_length(expanded.levels, 1) > 0;

-- Fallback for listings without structured requirements: map legacy skill_level
UPDATE "community_listings"
SET "skill_levels" = ARRAY[
  CASE "skill_level"::text
    WHEN 'BEGINNER' THEN 'YEU'
    WHEN 'INTERMEDIATE' THEN 'TB'
    WHEN 'ADVANCED' THEN 'KHA'
    ELSE 'OPEN'
  END::"SkillLevel"
]
WHERE "skill_levels" = ARRAY['OPEN']::"SkillLevel"[]
  AND "skill_level"::text IN ('BEGINNER', 'INTERMEDIATE', 'ADVANCED');

-- 12. Tighten constraints & drop obsolete columns/tables/enums
ALTER TABLE "community_listings"
  DROP CONSTRAINT IF EXISTS "community_listings_area_code_fkey",
  DROP CONSTRAINT IF EXISTS "community_listings_venue_id_fkey";

DROP INDEX IF EXISTS "community_listings_raw_retained_until_idx";

ALTER TABLE "community_listings"
  ALTER COLUMN "title" SET NOT NULL,
  ALTER COLUMN "starts_at" SET NOT NULL,
  ALTER COLUMN "venue_id" SET NOT NULL,
  ALTER COLUMN "publication_status" SET DEFAULT 'PUBLISHED',
  ALTER COLUMN "source_status" SET DEFAULT 'RECRUITING',
  DROP COLUMN "venue_name",
  DROP COLUMN "venue_address",
  DROP COLUMN "area_code",
  DROP COLUMN "venue_maps_url",
  DROP COLUMN "venue_resolution_status",
  DROP COLUMN "venue_resolver_version",
  DROP COLUMN "venue_resolution_input_hash",
  DROP COLUMN "venue_resolved_at",
  DROP COLUMN "venue_candidate_ids",
  DROP COLUMN "venue_resolution_manual",
  DROP COLUMN "skill_level",
  DROP COLUMN "skill_text",
  DROP COLUMN "skill_normalization_status",
  DROP COLUMN "skill_normalization_version",
  DROP COLUMN "skill_normalization_input_hash",
  DROP COLUMN "skill_normalized_at",
  DROP COLUMN "skill_recruitment_audience",
  DROP COLUMN "skill_normalization_notes",
  DROP COLUMN "skill_normalization_reasons",
  DROP COLUMN "skill_normalization_manual",
  DROP COLUMN "fee_basis",
  DROP COLUMN "fee_text",
  DROP COLUMN "contacts",
  DROP COLUMN "schedule_kind",
  DROP COLUMN "raw_text",
  DROP COLUMN "evidence",
  DROP COLUMN "raw_retained_until",
  DROP COLUMN "review_reasons",
  DROP COLUMN "suppression_reason",
  DROP COLUMN "duplicate_candidate_ids",
  DROP COLUMN "snapshot_hash",
  DROP COLUMN "anonymized_at";

ALTER TABLE "community_listings"
  ADD CONSTRAINT "community_listings_venue_id_fkey"
  FOREIGN KEY ("venue_id") REFERENCES "venues"("id")
  ON DELETE RESTRICT ON UPDATE CASCADE;

CREATE INDEX "community_listings_venue_id_idx" ON "community_listings"("venue_id");

DROP TABLE IF EXISTS "community_skill_requirements";
DROP TABLE IF EXISTS "skill_aliases";
DROP TABLE IF EXISTS "skill_ranks";
DROP TABLE IF EXISTS "skill_scales";

DROP TYPE IF EXISTS "CommunitySkillLevel";
DROP TYPE IF EXISTS "CommunityFeeBasis";
