"use client";
import { SKILL_LEVEL_LABELS } from "@voi/shared";
import { courtCoverUrl } from "@/lib/community-listings";
import { mediaSource } from "@/lib/media";
import { useState } from "react";
import type { ReactNode } from "react";
import { Icon, type IconName } from "./icon";
export function Avatar({
  name,
  url,
  size = 38,
}: {
  name: string;
  url?: string | null;
  size?: number;
}) {
  const [broken, setBroken] = useState<string | null>(null);
  return (
    <span
      className="avatar"
      style={{ width: size, height: size, fontSize: size * 0.35 }}
    >
      {url && broken !== url ? (
        <img
          src={mediaSource(url)}
          alt={name}
          onError={() => {
            setBroken(url);
          }}
        />
      ) : (
        name.trim().slice(0, 1).toUpperCase()
      )}
    </span>
  );
}
export function Empty({
  icon = "court",
  title,
  children,
  action,
}: {
  icon?: IconName;
  title: string;
  children?: ReactNode;
  action?: ReactNode;
}) {
  return (
    <div className="empty card">
      <div className="empty-icon">
        <Icon name={icon} size={28} />
      </div>
      <h2>{title}</h2>
      <p>{children}</p>
      {action}
    </div>
  );
}
export const skillLabels: Record<string, string> = SKILL_LEVEL_LABELS;
export function Cover({
  images = [],
  title = "Sân cầu lông",
  fallbackSeed,
}: {
  images?: string[];
  title?: string;
  fallbackSeed?: string | null;
}) {
  const [broken, setBroken] = useState<string | null>(null);
  const [fallbackBroken, setFallbackBroken] = useState(false);
  const primary = images.length && broken !== images[0] ? mediaSource(images[0]!) : null;
  const fallback = courtCoverUrl(fallbackSeed ?? title);
  return (
    <div className="cover">
      {primary ? (
        <img
          src={primary}
          alt={title}
          onError={() => {
            setBroken(images[0] ?? null);
          }}
        />
      ) : !fallbackBroken ? (
        <img
          src={fallback}
          alt={title}
          onError={() => {
            setFallbackBroken(true);
          }}
        />
      ) : (
        <CourtArt />
      )}
    </div>
  );
}
export function CourtArt() {
  return (
    <div className="cover-placeholder" aria-hidden="true">
      <div className="cover-placeholder-icon">
        <Icon name="badminton" size={48} />
      </div>
    </div>
  );
}
export function Title({
  title,
  subtitle,
  eyebrow,
  action,
}: {
  title: string;
  subtitle?: string;
  eyebrow?: string;
  action?: ReactNode;
}) {
  return (
    <header className="page-title">
      <div>
        {eyebrow && <div className="eyebrow">{eyebrow}</div>}
        <h1>{title}</h1>
        {subtitle && <p>{subtitle}</p>}
      </div>
      {action}
    </header>
  );
}
