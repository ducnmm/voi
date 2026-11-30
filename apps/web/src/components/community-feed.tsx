"use client";
import Link from "next/link";
import { useEffect, useRef, useState } from "react";
import type { CommunityListingDTO } from "@voi/shared";
import { publicRequest } from "@/lib/api-client";
import { useAuth } from "@/lib/auth";
import {
  communityDate,
  communityFee,
  communityLocationText,
  communitySkillLabels,
  communitySkillSummary,
  communityStatusLabels,
  communityTime,
  courtCoverUrl,
  listingImageUrls,
} from "@/lib/community-listings";
import { useI18n } from "@/lib/i18n";
import { mediaSource } from "@/lib/media";
import { usePublicResource } from "@/lib/use-public-resource";
import { Icon } from "./icon";
import { Loading } from "./loading";
import { Empty, Title } from "./primitives";
import { Select } from "./select";

type Feed = { listings: CommunityListingDTO[]; nextCursor: string | null };

export function CommunityFeed() {
  const { t } = useI18n();
  const { ready } = useAuth();
  const [areaCode, setAreaCode] = useState("");
  const [date, setDate] = useState("");
  const [skill, setSkill] = useState("");
  const [revision, setRevision] = useState(0);
  const query = new URLSearchParams({
    limit: "20",
    ...(areaCode ? { areaCode } : {}),
    ...(date ? { date } : {}),
    ...(skill ? { skill } : {}),
  }).toString();
  const { data: areas, error: areaError, reload: reloadAreas } =
    usePublicResource<{ areas: { code: string; label: string }[] }>(
      ready ? "/community-listings/areas" : null
    );
  const [feed, setFeed] = useState<Feed | null>(null);
  const [loading, setLoading] = useState(true);
  const [loadingMore, setLoadingMore] = useState(false);
  const [error, setError] = useState(false);
  const generation = useRef(0);

  useEffect(() => {
    if (!ready) return;
    const current = ++generation.current;
    const controller = new AbortController();
    setFeed(null);
    setLoading(true);
    setLoadingMore(false);
    setError(false);
    void publicRequest<Feed>(`/community-listings?${query}`, {
      signal: controller.signal,
    })
      .then((result) => {
        if (current === generation.current) setFeed(result);
      })
      .catch(() => {
        if (current === generation.current) setError(true);
      })
      .finally(() => {
        if (current === generation.current) setLoading(false);
      });
    return () => {
      ++generation.current;
      controller.abort();
    };
  }, [query, revision, ready]);

  const loadMore = async () => {
    if (!feed?.nextCursor || loadingMore) return;
    const current = generation.current;
    setLoadingMore(true);
    setError(false);
    try {
      const result = await publicRequest<Feed>(
        `/community-listings?${query}&cursor=${encodeURIComponent(feed.nextCursor)}`
      );
      if (current !== generation.current) return;
      setFeed((previous) => ({
        listings: [...(previous?.listings ?? []), ...result.listings].filter(
          (item, index, items) =>
            items.findIndex((other) => other.id === item.id) === index
        ),
        nextCursor: result.nextCursor,
      }));
    } catch {
      if (current === generation.current) setError(true);
    } finally {
      if (current === generation.current) setLoadingMore(false);
    }
  };

  const hasFilters = Boolean(areaCode || date || skill);
  const reset = () => {
    setAreaCode("");
    setDate("");
    setSkill("");
  };

  return (
    <div className="community-feed community-surface">
      <Title
        title={t("Kèo cầu lông")}
        action={
          <button
            className="icon-btn"
            aria-label={t("Làm mới")}
            disabled={loading}
            onClick={() => {
              setRevision((value) => value + 1);
              if (areaError) reloadAreas();
            }}
          >
            <Icon name="refresh" size={18} />
          </button>
        }
      />
      <div className="community-layout">
        <aside className="community-filter-panel" aria-label={t("Lọc kèo")}>
          <div className="community-filter-heading">
            <Icon name="filter" size={17} />
            <h2>{t("Bộ lọc")}</h2>
          </div>
          <div className="community-filters">
            <label>
              <span>{t("Khu vực")}</span>
              <Select
                value={areaCode}
                onValueChange={setAreaCode}
                aria-label={t("Khu vực")}
                disabled={!areas}
              >
                <option value="">{t("Tất cả khu vực")}</option>
                {areas?.areas.map((area) => (
                  <option key={area.code} value={area.code}>
                    {area.label}
                  </option>
                ))}
              </Select>
            </label>
            <label>
              <span>{t("Ngày diễn ra")}</span>
              <input
                type="date"
                value={date}
                onChange={(event) => setDate(event.target.value)}
                aria-label={t("Ngày diễn ra")}
              />
            </label>
            <label>
              <span>{t("Trình độ")}</span>
              <Select
                value={skill}
                onValueChange={setSkill}
                aria-label={t("Trình độ")}
              >
                <option value="">{t("Tất cả trình độ")}</option>
                {Object.entries(communitySkillLabels).map(([value, label]) => (
                  <option key={value} value={value}>
                    {t(label)}
                  </option>
                ))}
              </Select>
            </label>
            {hasFilters && (
              <button className="btn btn-ghost community-clear" onClick={reset}>
                {t("Xóa bộ lọc")}
              </button>
            )}
          </div>
          {areaError && (
            <p className="community-inline-note" role="status">
              {t("Chưa tải được khu vực.")}{" "}
              <button className="community-text-button" onClick={reloadAreas}>
                {t("Thử lại")}
              </button>
            </p>
          )}
        </aside>
        <section className="community-results" aria-label={t("Kèo cầu lông")}>
          {loading && <Loading />}
          {!loading && !error && feed?.listings.length === 0 && (
            <Empty
              icon="badminton"
              title={t("Chưa có kèo phù hợp")}
              action={
                hasFilters ? (
                  <button className="btn btn-secondary" onClick={reset}>
                    {t("Xóa bộ lọc")}
                  </button>
                ) : undefined
              }
            >
              {t("Thử ngày hoặc khu vực khác, hoặc quay lại sau.")}
            </Empty>
          )}
          {feed && feed.listings.length > 0 && (
            <div className="community-grid">
              {feed.listings.map((listing) => (
                <CommunityListingCard key={listing.id} listing={listing} />
              ))}
            </div>
          )}
          {error && (
            <div className="community-error" role="alert">
              <p>{t("Không thể tải danh sách kèo. Vui lòng thử lại.")}</p>
              <button
                className="btn btn-secondary"
                onClick={() =>
                  feed ? void loadMore() : setRevision((value) => value + 1)
                }
              >
                {t("Thử lại")}
              </button>
            </div>
          )}
          {feed?.nextCursor && !error && (
            <div className="community-pagination">
              <button
                className="btn btn-secondary"
                disabled={loadingMore}
                onClick={() => void loadMore()}
              >
                {loadingMore ? (
                  <Loading variant="inline" label={t("Đang tải…")} />
                ) : (
                  t("Xem thêm kèo")
                )}
              </button>
            </div>
          )}
        </section>
      </div>
    </div>
  );
}

/** Native iOS-matched community session card (mirrors CommunityListingsView.swift). */
export function CommunityListingCard({ listing }: { listing: CommunityListingDTO }) {
  const { t, locale } = useI18n();
  const venue = listing.venue;
  const skillSummary = communitySkillSummary(listing.skillLevels);
  const locationText = communityLocationText(venue);
  const headline = venue.name || listing.title;
  const photos = listingImageUrls(listing);
  const primaryPhoto = photos[0] ? mediaSource(photos[0]) : null;
  const [brokenPhoto, setBrokenPhoto] = useState<string | null>(null);
  const coverSrc =
    primaryPhoto && brokenPhoto !== primaryPhoto
      ? primaryPhoto
      : courtCoverUrl(venue.id);
  const statusClass =
    listing.effectiveStatus === "OPEN"
      ? "is-open"
      : listing.effectiveStatus === "FULL"
        ? "is-full"
        : listing.effectiveStatus === "CANCELLED"
          ? "is-cancelled"
          : "";

  return (
    <Link
      href={`/community-listings/${listing.id}`}
      className="community-card"
      aria-label={`${headline} — ${listing.title}`}
    >
      <div className="community-card-cover">
        <img
          src={coverSrc}
          alt={headline}
          loading="lazy"
          onError={() => {
            if (primaryPhoto && brokenPhoto !== primaryPhoto) {
              setBrokenPhoto(primaryPhoto);
            }
          }}
        />
        <div className="community-card-cover-scrim" aria-hidden="true" />
        <div className="community-card-cover-top">
          <span className="community-source-pill">
            <Icon name="globe" size={13} />
            <span>{listing.source.name}</span>
          </span>
          <span className={`community-status-pill ${statusClass}`}>
            {t(communityStatusLabels[listing.effectiveStatus])}
          </span>
        </div>
        {photos.length > 1 && (
          <span className="community-photo-count">
            <Icon name="photo" size={12} />
            {photos.length}
          </span>
        )}
      </div>

      <div className="community-card-body">
        <div className="community-card-headline">
          <h2>{headline}</h2>
          {listing.organizerName && (
            <p className="community-card-organizer">
              {t("Chủ kèo")}: {listing.organizerName}
            </p>
          )}
        </div>

        <div className="community-card-pills">
          <span className="chip">
            <Icon name="clock" size={13} />
            {communityTime(listing, locale, t)}
          </span>
          <span className="chip">
            <Icon name="calendar" size={13} />
            {communityDate(listing.startsAt, listing.timeZone, locale)}
          </span>
          <span className="chip community-skill">
            <Icon name="badminton" size={13} />
            {skillSummary}
          </span>
        </div>

        {locationText && (
          <div className="community-card-location">
            <Icon name="pin" size={15} />
            <span>{locationText}</span>
          </div>
        )}

        <div className="community-card-divider" />

        <div className="community-card-bottom">
          <span className="community-card-fee-text community-card-fee">
            {communityFee(listing, locale, t)}
          </span>
          {listing.requestedPlayers !== null && (
            <span className="community-card-slots">
              <Icon name="people" size={14} />
              {t("Tuyển {0} người", [listing.requestedPlayers])}
            </span>
          )}
        </div>

        {listing.stale && (
          <span className="community-card-stale">
            <Icon name="clock" size={13} />
            {t("Thông tin chưa được cập nhật gần đây")}
          </span>
        )}
      </div>
    </Link>
  );
}
