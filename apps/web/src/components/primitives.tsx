"use client";
import { SKILL_LEVEL_LABELS } from "@voi/shared";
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
}: {
  images?: string[];
  title?: string;
}) {
  const [broken, setBroken] = useState<string | null>(null);
  return (
    <div className="cover">
      {images.length && broken !== images[0] ? (
        <img
          src={mediaSource(images[0]!)}
          alt={title}
          onError={() => {
            setBroken(images[0] ?? null);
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
