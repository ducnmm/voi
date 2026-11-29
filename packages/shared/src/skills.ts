import { z } from "zod";

export const SKILL_LEVELS = [
  "OPEN",
  "NEWBIE",
  "YEU",
  "TBY",
  "TB_MINUS",
  "TB",
  "TB_PLUS",
  "TBK",
  "KHA",
] as const;

export const SKILL_LEVEL_LADDER = [
  "NEWBIE",
  "YEU",
  "TBY",
  "TB_MINUS",
  "TB",
  "TB_PLUS",
  "TBK",
  "KHA",
] as const;

export const SkillLevelSchema = z.enum(SKILL_LEVELS);
export type SkillLevel = z.infer<typeof SkillLevelSchema>;

export const SKILL_LEVEL_LABELS: Record<SkillLevel, string> = {
  OPEN: "Mọi trình độ",
  NEWBIE: "Mới chơi",
  YEU: "Yếu",
  TBY: "TBY",
  TB_MINUS: "TB-",
  TB: "TB",
  TB_PLUS: "TB+",
  TBK: "TBK",
  KHA: "Khá",
};

export const FEE_NEGOTIABLE_LABEL = "Thương lượng";

export function normalizeSkillLevels(levels?: readonly SkillLevel[] | null): SkillLevel[] {
  if (!levels || levels.length === 0 || levels.includes("OPEN")) {
    return ["OPEN"];
  }
  const unique = new Set<SkillLevel>(levels);
  const sorted = SKILL_LEVEL_LADDER.filter((level) => unique.has(level));
  return sorted.length > 0 ? sorted : ["OPEN"];
}

export function formatSkillLevels(levels?: readonly SkillLevel[] | null): string {
  const normalized = normalizeSkillLevels(levels);
  if (normalized.length === 1) {
    return SKILL_LEVEL_LABELS[normalized[0]!];
  }
  const indices = normalized.map((level) =>
    SKILL_LEVEL_LADDER.indexOf(level as (typeof SKILL_LEVEL_LADDER)[number])
  );
  const first = indices[0]!;
  const last = indices[indices.length - 1]!;
  if (first >= 0 && last - first === indices.length - 1) {
    return `${SKILL_LEVEL_LABELS[normalized[0]!]} – ${SKILL_LEVEL_LABELS[normalized[normalized.length - 1]!]}`;
  }
  return normalized.map((level) => SKILL_LEVEL_LABELS[level]).join(" · ");
}

export function formatFeeVnd(feeVnd?: number | null): string {
  if (feeVnd === null || feeVnd === undefined) return FEE_NEGOTIABLE_LABEL;
  if (feeVnd === 0) return "Miễn phí";
  return `${feeVnd.toLocaleString("vi-VN")} đ`;
}

/** Normalize a Vietnamese mobile/landline phone number (or zalo.me link) to local 0xxxxxxxxx digits. */
export function normalizeVnPhone(raw?: string | null): string | null {
  if (!raw) return null;
  let value = raw.trim();
  const zaloMatch = /^(?:https?:\/\/)?(?:www\.)?zalo\.me\/([+0-9]+)\/?$/i.exec(value);
  if (zaloMatch) {
    value = zaloMatch[1]!;
  }
  value = value.replace(/[\s().-]/g, "");
  if (value.startsWith("+84")) {
    value = `0${value.slice(3)}`;
  } else if (value.startsWith("84") && (value.length === 11 || value.length === 12)) {
    value = `0${value.slice(2)}`;
  }
  return /^(?:0[35789]\d{8}|02\d{9})$/.test(value) ? value : null;
}
