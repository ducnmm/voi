"use client";
import { Select } from "@/components/select";
import { useI18n } from "@/lib/i18n";
import Link from "next/link";
import { useEffect, useRef, useState } from "react";
import { formatSkillLevels, type CommunityListingDTO } from "@voi/shared";
import { useResource } from "@/lib/use-resource";
import { useCommunityFeed } from "@/lib/use-community-feed";
import { useAuth } from "@/lib/auth";
import { request } from "@/lib/api-client";
import type { SessionCard } from "@/lib/api-types";
import { formatSessionTime, formatVnd } from "@/lib/format";
import { Icon } from "./icon";
import { Cover, Empty, Title, skillLabels } from "./primitives";
import { Dialog } from "./dialog";
import { Loading } from "./loading";
import { ErrorNote } from "./ui";
import { CommunityListingCard } from "./community-feed";

type UnifiedFeedItem =
  | { kind: "native"; id: string; startsAt: string; priceVnd: number | null; spots: number; session: SessionCard }
  | { kind: "community"; id: string; startsAt: string; priceVnd: number | null; spots: number; listing: CommunityListingDTO };

export function SessionsFeed({ manage = false }: { manage?: boolean }) {
  const { t } = useI18n();

  const [scope, setScope] = useState("upcoming");
  useEffect(() => {
    if (new URLSearchParams(window.location.search).get("scope") === "past")
      setScope("past");
  }, []);
  const [saved, setSaved] = useState(false);
  const [search, setSearch] = useState("");
  const filterTrigger = useRef<HTMLButtonElement>(null);
  const [filters, setFilters] = useState(false);
  const [skill, setSkill] = useState("");
  const [venue, setVenue] = useState("");
  const [venues, setVenues] = useState<string[]>([]);
  const [sort, setSort] = useState("date");
  const [available, setAvailable] = useState(false);
  const query = new URLSearchParams({
    scope,
    sort,
    savedOnly: String(saved),
    availableOnly: String(available),
    ...(skill ? { skill } : {}),
    ...(venue ? { venue } : {}),
  }).toString();
  const { data, error, loading, reload } = useResource<{
    sessions: SessionCard[];
    nextCursor?: string | null;
  }>(`/sessions?${query}`);
  const [extra, setExtra] = useState<SessionCard[]>([]);
  const [cursor, setCursor] = useState<string | null>(null);
  const [moreBusy, setMoreBusy] = useState(false);
  const [moreError, setMoreError] = useState("");
  const { token, user } = useAuth();
  const nativeGeneration = useRef(0);
  const nativeMorePending = useRef(false);
  const communityEnabled = !manage && scope === "upcoming" && !saved;
  const community = useCommunityFeed(communityEnabled, skill);

  useEffect(() => {
    ++nativeGeneration.current;
    nativeMorePending.current = false;
    setExtra([]);
    setCursor(null);
    setMoreBusy(false);
    setMoreError("");
    return () => {
      ++nativeGeneration.current;
    };
  }, [query, token]);

  useEffect(() => {
    if (data)
      setVenues((current) =>
        [...new Set([...current, ...data.sessions.map((item) => item.venueName)])].sort()
      );
  }, [data]);

  useEffect(() => {
    if (community.listings.length)
      setVenues((current) =>
        [...new Set([...current, ...community.listings.map((item) => item.venue.name)])].sort()
      );
  }, [community.listings]);

  const venueOptions = [...new Set([...venues, ...(venue ? [venue] : [])])].sort();

  const items = [...(data?.sessions ?? []), ...extra]
    .filter((item) => !manage || item.hostUserId === user?.id)
    .filter(
      (item, index, list) => list.findIndex((other) => other.id === item.id) === index
    )
    .filter((session) =>
      `${session.title ?? ""} ${session.venueName}`
        .toLocaleLowerCase("vi")
        .includes(search.toLocaleLowerCase("vi"))
    );

  const communityItems = communityEnabled
    ? community.listings
        .filter((listing) => !available || listing.effectiveStatus === "OPEN")
        .filter(
          (listing) =>
            !skill ||
            skill === "OPEN" ||
            listing.skillLevels.includes("OPEN") ||
            listing.skillLevels.includes(skill as (typeof listing.skillLevels)[number])
        )
        .filter(
          (listing) =>
            !venue ||
            listing.venue.name.toLocaleLowerCase("vi").includes(venue.toLocaleLowerCase("vi"))
        )
        .filter((listing) =>
          `${listing.title} ${listing.venue.name} ${listing.venue.address ?? ""} ${listing.venue.district ?? ""} ${listing.venue.areaLabel ?? ""} ${listing.source.name}`
            .toLocaleLowerCase("vi")
            .includes(search.toLocaleLowerCase("vi"))
        )
    : [];

  // Unified chronological / price / spots feed matching iOS HomeView.swift
  const unifiedFeed: UnifiedFeedItem[] = [
    ...items.map<UnifiedFeedItem>((session) => ({
      kind: "native",
      id: `native-${session.id}`,
      startsAt: session.startsAt,
      priceVnd: session.summary.perPlayerCostVnd,
      spots: session.summary.availableSlots,
      session,
    })),
    ...communityItems.map<UnifiedFeedItem>((listing) => ({
      kind: "community",
      id: `community-${listing.id}`,
      startsAt: listing.startsAt,
      priceVnd: listing.feeVnd,
      spots: listing.requestedPlayers ?? 0,
      listing,
    })),
  ].sort((left, right) => {
    if (sort === "price") {
      if (left.priceVnd !== right.priceVnd) {
        if (left.priceVnd === null) return 1;
        if (right.priceVnd === null) return -1;
        return left.priceVnd - right.priceVnd;
      }
    } else if (sort === "spots") {
      if (left.spots !== right.spots) return right.spots - left.spots;
    }
    return scope === "past"
      ? right.startsAt.localeCompare(left.startsAt)
      : left.startsAt.localeCompare(right.startsAt) || left.id.localeCompare(right.id);
  });

  const reset = () => {
    ++nativeGeneration.current;
    nativeMorePending.current = false;
    setExtra([]);
    setCursor(null);
    setMoreBusy(false);
    setMoreError("");
  };

  const initialLoading = loading && (communityEnabled ? community.loading : true) && unifiedFeed.length === 0;

  return (
    <div className="community-surface">
      <Title
        title={manage ? t("Kèo tôi tổ chức") : t("Kèo cầu lông")}
        action={
          <Link className="btn btn-primary" href="/sessions/new">
            <Icon name="plus" size={17} />
            {t("Tạo kèo")}
          </Link>
        }
      />
      <div className="feed-tools">
        <div className="search-box">
          <Icon name="search" size={17} />
          <input
            aria-label={t("Tìm kèo hoặc sân")}
            placeholder={t("Tìm kèo, sân cầu lông…")}
            value={search}
            onChange={(event) => setSearch(event.target.value)}
          />
        </div>
        <div className="segmented" aria-label={t("Loại kèo")}>
          <button
            className={scope === "upcoming" && !saved ? "active" : ""}
            onClick={() => {
              reset();
              setScope("upcoming");
              setSaved(false);
            }}
          >
            {t("Sắp diễn ra")}
          </button>
          <button
            className={saved ? "active" : ""}
            onClick={() => {
              reset();
              setSaved(true);
              setScope("upcoming");
            }}
          >
            {t("Đã lưu")}
          </button>
          <button
            className={scope === "past" ? "active" : ""}
            onClick={() => {
              reset();
              setScope("past");
              setSaved(false);
            }}
          >
            {t("Đã qua")}
          </button>
        </div>
        <div className="view-actions">
          <Link href="/map" className="icon-btn" aria-label={t("Xem bản đồ")}>
            <Icon name="map" size={18} />
          </Link>
          <button
            className="icon-btn"
            ref={filterTrigger}
            aria-label={t("Bộ lọc")}
            aria-expanded={filters}
            onClick={() => setFilters(!filters)}
            style={{
              background: skill || venue || available ? "var(--color-sage)" : undefined,
              color: skill || venue || available ? "var(--color-brand)" : undefined,
            }}
          >
            <Icon name="filter" size={18} />
          </button>
          <button
            className="icon-btn"
            aria-label={t("Làm mới")}
            disabled={loading || community.loading}
            onClick={() => {
              reset();
              void reload();
              community.reload();
            }}
          >
            <Icon name="refresh" size={17} />
          </button>
        </div>
      </div>

      <Dialog
        open={filters}
        onClose={() => setFilters(false)}
        title={t("Lọc kèo")}
        returnFocusRef={filterTrigger}
      >
        <div className="filters">
          <label>
            {t("Trình độ")}
            <Select
              value={skill}
              onValueChange={(value) => {
                reset();
                setSkill(value);
              }}
              style={{ marginTop: 6 }}
            >
              <option value="">{t("Tất cả trình độ")}</option>
              {Object.entries(skillLabels).map(([value, label]) => (
                <option key={value} value={value}>
                  {t(String(label))}
                </option>
              ))}
            </Select>
          </label>
          <label>
            {t("Sắp xếp")}
            <Select
              value={sort}
              onValueChange={(value) => {
                reset();
                setSort(value);
              }}
              style={{ marginTop: 6 }}
            >
              <option value="date">{t("Ngày diễn ra")}</option>
              <option value="price">{t("Giá tăng dần")}</option>
              <option value="spots">{t("Nhiều chỗ trống")}</option>
            </Select>
          </label>
          <label className="toggle-row">
            <span>
              <strong>{t("Chỉ kèo còn chỗ")}</strong>
            </span>
            <input
              className="switch"
              type="checkbox"
              role="switch"
              checked={available}
              onChange={(e) => {
                reset();
                setAvailable(e.target.checked);
              }}
            />
          </label>
          <label>
            {t("Sân")}
            <Select
              value={venue}
              onValueChange={(value) => {
                reset();
                setVenue(value);
              }}
              style={{ marginTop: 6 }}
            >
              <option value="">{t("Tất cả sân")}</option>
              {venueOptions.map((name) => (
                <option value={name} key={name}>
                  {name}
                </option>
              ))}
            </Select>
          </label>
          <div className="share-actions">
            <button
              className="btn btn-secondary"
              onClick={() => {
                reset();
                setSkill("");
                setVenue("");
                setAvailable(false);
                setSort("date");
              }}
            >
              {t("Đặt lại")}
            </button>
            <button className="btn btn-primary" onClick={() => setFilters(false)}>
              {t("Xem kết quả")}
            </button>
          </div>
        </div>
      </Dialog>

      {error && unifiedFeed.length === 0 ? (
        <div className="stack">
          <ErrorNote message={error} />
          <button className="btn btn-secondary" onClick={() => void reload()}>
            {t("Thử lại")}
          </button>
        </div>
      ) : initialLoading ? (
        <Loading />
      ) : unifiedFeed.length > 0 ? (
        <>
          <div className="row spread feed-summary">
            <span className="muted">
              {unifiedFeed.length} {t("kèo")}
              {scope === "past" ? t(" đã diễn ra") : t(" dành cho bạn")}
            </span>
            <Link
              href="/people"
              className="row"
              style={{ color: "var(--color-brand)", gap: 4, fontWeight: 500 }}
            >
              {t("Gặp gỡ người chơi")}
              <Icon name="chevron" size={14} />
            </Link>
          </div>
          <div className="feed-grid">
            {unifiedFeed.map((entry) =>
              entry.kind === "native" ? (
                <SessionTile key={entry.id} session={entry.session} />
              ) : (
                <CommunityListingCard key={entry.id} listing={entry.listing} />
              )
            )}
          </div>
          {(moreError || community.moreError) && (
            <div style={{ marginTop: 16 }}>
              <ErrorNote
                message={moreError || t("Không thể tải thêm kèo. Vui lòng thử lại.")}
              />
            </div>
          )}
          <div className="row" style={{ justifyContent: "center", marginTop: 22 }}>
            {(cursor ?? data?.nextCursor) && (
              <button
                className="btn btn-secondary"
                disabled={moreBusy}
                onClick={async () => {
                  if (nativeMorePending.current) return;
                  const current = nativeGeneration.current;
                  nativeMorePending.current = true;
                  setMoreBusy(true);
                  setMoreError("");
                  try {
                    const next = await request<{
                      sessions: SessionCard[];
                      nextCursor: string | null;
                    }>(
                      `/sessions?${query}&cursor=${encodeURIComponent(cursor ?? data?.nextCursor ?? "")}`,
                      { token }
                    );
                    if (current !== nativeGeneration.current) return;
                    setExtra((previous) => [...previous, ...next.sessions]);
                    setCursor(next.nextCursor ?? "");
                  } catch (err) {
                    if (current === nativeGeneration.current)
                      setMoreError(
                        err instanceof Error ? err.message : t("Không tải được kèo.")
                      );
                  } finally {
                    if (current === nativeGeneration.current) {
                      nativeMorePending.current = false;
                      setMoreBusy(false);
                    }
                  }
                }}
              >
                {moreBusy ? (
                  <Loading variant="inline" label={t("Đang tải…")} />
                ) : (
                  t("Xem thêm kèo")
                )}
              </button>
            )}
            {communityEnabled && community.nextCursor && (
              <button
                className="btn btn-secondary"
                disabled={community.loadingMore}
                onClick={() => void community.loadMore()}
              >
                {community.loadingMore ? (
                  <Loading variant="inline" label={t("Đang tải…")} />
                ) : (
                  t("Xem thêm kèo")
                )}
              </button>
            )}
          </div>
        </>
      ) : (
        <Empty
          icon={saved ? "bookmark" : "badminton"}
          title={
            search || skill || venue || available
              ? t("Chưa tìm thấy kèo phù hợp")
              : saved
                ? t("Những kèo bạn muốn quay lại")
                : scope === "past"
                  ? t("Chưa có kèo đã qua")
                  : t("Kèo đầu tiên bắt đầu từ bạn")
          }
          action={
            <Link className="btn btn-primary" href="/sessions/new">
              <Icon name="plus" size={16} />
              {t("Tạo kèo mới")}
            </Link>
          }
        >
          {saved
            ? t("Lưu kèo trong trang chi tiết để dễ dàng tìm lại ở đây.")
            : t("Rủ bạn bè cùng tham gia, chọn một giờ đẹp và hẹn nhau ra sân.")}
        </Empty>
      )}
    </div>
  );
}

export function SessionTile({ session }: { session: SessionCard }) {
  const { t } = useI18n();

  const full = session.summary.availableSlots === 0;
  const cancelled = session.status === "CANCELLED";
  return (
    <Link prefetch={false} className="card session-card" href={`/sessions/${session.id}`}>
      <div style={{ position: "relative" }}>
        <Cover
          images={session.imageUrls}
          title={session.title ?? session.venueName}
          fallbackSeed={session.venueId ?? session.venueName}
        />
        {(cancelled || full) && (
          <span
            className={`chip ${cancelled ? "chip-red" : "chip-orange"}`}
            style={{
              position: "absolute",
              left: 12,
              top: 12,
              backdropFilter: "blur(12px)",
              background: "var(--glass)",
            }}
          >
            {cancelled ? t("Đã hủy") : t("Đã đủ người")}
          </span>
        )}
      </div>
      <div className="session-body">
        <div className="row spread" style={{ alignItems: "flex-start" }}>
          <div style={{ minWidth: 0 }}>
            <h2>{session.title || session.venueName}</h2>
            <p className="venue muted">{session.venueName}</p>
          </div>
          <strong
            style={{
              color: "var(--color-brand)",
              fontSize: "var(--type-callout)",
              whiteSpace: "nowrap",
            }}
          >
            {session.summary.joinedPlayerCount}
            <span className="muted" style={{ fontWeight: 500 }}>
              /{session.maxPlayers}
            </span>
          </strong>
        </div>
        <div className="meta">
          <span className="chip">
            <Icon name="court" size={13} />
            {session.courtCount} {t("sân")}
          </span>
          <span className="chip">
            <Icon name="badminton" size={13} />
            {formatSkillLevels(session.skillLevels ?? [session.skillLevel])}
          </span>
        </div>
        <div className="row spread time">
          <span className="row" style={{ gap: 6 }}>
            <Icon name="clock" size={14} />
            {formatSessionTime(session.startsAt, session.endsAt)}
          </span>
          <strong style={{ color: "var(--color-ink)", fontSize: "var(--type-callout)" }}>
            {session.summary.perPlayerCostVnd === null
              ? t("Thương lượng")
              : formatVnd(session.summary.perPlayerCostVnd)}
          </strong>
        </div>
        <div className="row spread session-footer">
          <span className="muted">{session.group.name}</span>
          <span
            style={{
              color: full ? "var(--color-accent)" : "var(--color-brand)",
              fontSize: "var(--type-caption)",
              fontWeight: 600,
            }}
          >
            {full
              ? t("Danh sách chờ · {0}", [session.summary.waitlistCount])
              : t("Còn {0} chỗ trống", [session.summary.availableSlots])}
          </span>
        </div>
      </div>
    </Link>
  );
}
