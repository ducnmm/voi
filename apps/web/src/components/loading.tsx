"use client";
import Image from "next/image";
import { usePathname, useSearchParams } from "next/navigation";
import { Suspense, useEffect, useRef, useState } from "react";
import { useI18n } from "@/lib/i18n";

export type LoadingVariant =
  | "section"
  | "compact"
  | "page"
  | "screen"
  | "inline";

function LoadingRing({ size = 24 }: { size?: number }) {
  return (
    <svg
      className="loading-ring"
      width={size}
      height={size}
      viewBox="0 0 24 24"
      fill="none"
      aria-hidden="true"
    >
      <circle
        className="loading-ring-track"
        cx="12"
        cy="12"
        r="9.5"
        strokeWidth="2.25"
      />
      <path
        className="loading-ring-arc"
        d="M12 2.5a9.5 9.5 0 0 1 9.5 9.5"
        strokeWidth="2.25"
        strokeLinecap="round"
      />
    </svg>
  );
}

export function Loading({
  variant = "section",
  label,
  className = "",
}: {
  variant?: LoadingVariant;
  label?: string;
  className?: string;
}) {
  const { t } = useI18n();
  const text = label ?? t("Đang tải…");

  if (variant === "inline") {
    return (
      <span className={`loading-inline ${className}`.trim()}>
        <LoadingRing size={16} />
        {text && <span>{text}</span>}
      </span>
    );
  }

  if (variant === "screen") {
    return (
      <main className={`launch-screen ${className}`.trim()}>
        <div className="brand">
          <Image
            src="/voi-app-icon.png"
            alt=""
            width={40}
            height={40}
            className="app-icon"
            priority
          />
          voi
        </div>
        <div className="loading loading-compact" role="status" aria-live="polite">
          <LoadingRing size={24} />
          {text && <span>{text}</span>}
        </div>
      </main>
    );
  }

  const size = variant === "compact" ? 22 : variant === "page" ? 28 : 24;
  return (
    <div
      className={`loading loading-${variant} ${className}`.trim()}
      role="status"
      aria-live="polite"
    >
      <LoadingRing size={size} />
      {text && <span>{text}</span>}
    </div>
  );
}

function NavigationProgressBar() {
  const pathname = usePathname();
  const searchParams = useSearchParams();
  const routeKey = `${pathname}?${searchParams.toString()}`;
  const [phase, setPhase] = useState<"idle" | "active" | "finishing">("idle");
  const delayRef = useRef<number | null>(null);
  const doneRef = useRef<number | null>(null);
  const safetyRef = useRef<number | null>(null);
  const activeRef = useRef(false);

  useEffect(() => {
    const clearTimers = () => {
      if (delayRef.current) window.clearTimeout(delayRef.current);
      if (doneRef.current) window.clearTimeout(doneRef.current);
      if (safetyRef.current) window.clearTimeout(safetyRef.current);
      delayRef.current = null;
      doneRef.current = null;
      safetyRef.current = null;
    };

    if (activeRef.current) {
      clearTimers();
      activeRef.current = false;
      setPhase("finishing");
      doneRef.current = window.setTimeout(() => setPhase("idle"), 240);
    }

    return clearTimers;
  }, [routeKey]);

  useEffect(() => {
    const start = () => {
      if (delayRef.current) window.clearTimeout(delayRef.current);
      if (doneRef.current) window.clearTimeout(doneRef.current);
      if (safetyRef.current) window.clearTimeout(safetyRef.current);
      activeRef.current = true;
      delayRef.current = window.setTimeout(() => setPhase("active"), 100);
      safetyRef.current = window.setTimeout(() => {
        activeRef.current = false;
        setPhase("idle");
      }, 12000);
    };

    const onClick = (event: MouseEvent) => {
      if (
        event.defaultPrevented ||
        event.button !== 0 ||
        event.metaKey ||
        event.ctrlKey ||
        event.shiftKey ||
        event.altKey
      ) {
        return;
      }
      const anchor = (event.target as Element | null)?.closest("a[href]");
      if (!(anchor instanceof HTMLAnchorElement)) return;
      if (
        anchor.target &&
        anchor.target !== "_self"
      ) {
        return;
      }
      if (anchor.hasAttribute("download")) return;
      const href = anchor.getAttribute("href");
      if (!href || href.startsWith("#") || href.startsWith("mailto:") || href.startsWith("tel:")) {
        return;
      }
      let url: URL;
      try {
        url = new URL(anchor.href, window.location.href);
      } catch {
        return;
      }
      if (url.origin !== window.location.origin) return;
      if (
        url.pathname === window.location.pathname &&
        url.search === window.location.search
      ) {
        return;
      }
      start();
    };

    document.addEventListener("click", onClick, true);
    return () => {
      document.removeEventListener("click", onClick, true);
      if (delayRef.current) window.clearTimeout(delayRef.current);
      if (doneRef.current) window.clearTimeout(doneRef.current);
      if (safetyRef.current) window.clearTimeout(safetyRef.current);
    };
  }, []);

  if (phase === "idle") return null;

  return (
    <div className={`nav-progress is-${phase}`} aria-hidden="true">
      <div className="nav-progress-bar" />
    </div>
  );
}

export function NavigationProgress() {
  return (
    <Suspense fallback={null}>
      <NavigationProgressBar />
    </Suspense>
  );
}
