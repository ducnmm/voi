"use client";
import Link from "next/link";
import { useEffect, useRef, useState, type FormEvent } from "react";
import type { CommunityListingDTO } from "@voi/shared";
import { ApiError, publicRequest } from "@/lib/api-client";
import {
  communityDate,
  communityFee,
  communitySkillSummary,
  communitySourceHref,
  communityStatusLabels,
  communityTime,
  phoneTelHref,
  phoneZaloHref,
} from "@/lib/community-listings";
import { useI18n } from "@/lib/i18n";
import { usePublicResource } from "@/lib/use-public-resource";
import { validVenueCoordinate, venueMapsHref } from "@/lib/normalization";
import { Dialog } from "./dialog";
import { Icon } from "./icon";
import { Loading } from "./loading";
import { Empty } from "./primitives";
import { Select } from "./select";

const reportTypes = {
  WRONG_INFO: "Thông tin không đúng",
  FULL: "Đã đủ người",
  CANCELLED: "Kèo đã hủy",
  REMOVAL_REQUEST: "Yêu cầu gỡ bài",
};

export function CommunityListingView({ id }: { id: string }) {
  const { t } = useI18n();
  const { data, error, loading, reload } = usePublicResource<{
    listing: CommunityListingDTO;
  }>(`/community-listings/${encodeURIComponent(id)}`);
  return (
    <div className="community-surface">
      <Link className="community-back" href="/">
        <Icon name="chevron" size={14} />
        {t("Kèo cầu lông")}
      </Link>
      {loading && <Loading />}
      {error?.status === 404 ? (
        <Empty
          icon="search"
          title={t("Kèo không còn hiển thị")}
          action={
            <Link className="btn btn-primary" href="/">
              {t("Khám phá kèo khác")}
            </Link>
          }
        >
          {t("Bài này đã được gỡ hoặc không còn được chia sẻ công khai.")}
        </Empty>
      ) : (
        error && (
          <div className="community-error" role="alert">
            <p>{t("Không thể tải thông tin kèo. Vui lòng thử lại.")}</p>
            <button className="btn btn-secondary" onClick={reload}>
              {t("Thử lại")}
            </button>
          </div>
        )
      )}
      {data && <ListingContent listing={data.listing} />}
    </div>
  );
}

function ListingContent({ listing }: { listing: CommunityListingDTO }) {
  const { t, locale } = useI18n();
  const [reportOpen, setReportOpen] = useState(false);
  const reportTrigger = useRef<HTMLButtonElement>(null);
  const viewed = useRef<string | null>(null);
  const track = (
    event:
      | { type: "VIEW" }
      | { type: "CONTACT"; contactType: "SOURCE" | "ZALO" | "PHONE" | "FACEBOOK" }
  ) => {
    void publicRequest(`/community-listings/${encodeURIComponent(listing.id)}/events`, {
      method: "POST",
      body: event,
    }).catch(() => {});
  };

  useEffect(() => {
    if (viewed.current === listing.id) return;
    viewed.current = listing.id;
    void publicRequest(`/community-listings/${encodeURIComponent(listing.id)}/events`, {
      method: "POST",
      body: { type: "VIEW" },
    }).catch(() => {});
  }, [listing.id]);

  const sourceUrl = communitySourceHref(listing.sourceUrl);
  const telHref = phoneTelHref(listing.hostPhone);
  const zaloHref = phoneZaloHref(listing.hostPhone);
  const active = listing.effectiveStatus === "OPEN";
  const venue = listing.venue;
  const areaLine = [venue.district, venue.areaLabel ?? venue.areaCode]
    .filter(Boolean)
    .join(", ");
  const mapsHref = venueMapsHref(venue, venue.name, venue.address, venue.areaLabel);
  const statusClass =
    listing.effectiveStatus === "OPEN"
      ? "is-open"
      : listing.effectiveStatus === "FULL"
        ? "is-full"
        : listing.effectiveStatus === "CANCELLED"
          ? "is-cancelled"
          : "";

  return (
    <article className="community-detail">
      <div className="community-detail-grid">
        <div className="stack">
          <section className="card community-detail-hero">
            <div className="community-card-top">
              <span className="community-source-pill">
                <Icon name="globe" size={14} />
                <span>{listing.source.name}</span>
              </span>
              <span className={`community-status-pill ${statusClass}`}>
                {t(communityStatusLabels[listing.effectiveStatus])}
              </span>
            </div>
            <h1>{listing.title || venue.name}</h1>
            <div className="community-card-pills">
              <span className="chip">
                <Icon name="badminton" size={13} />
                {communitySkillSummary(listing.skillLevels)}
              </span>
              {listing.requestedPlayers !== null && (
                <span className="chip chip-green">
                  <Icon name="people" size={13} />
                  {t("Tuyển {0} người", [listing.requestedPlayers])}
                </span>
              )}
            </div>
          </section>

          {listing.stale && (
            <div className="community-stale">
              <Icon name="clock" size={18} />
              <span>
                {t("Thông tin chưa được cập nhật gần đây. Bạn nên xác nhận lại với chủ kèo trước khi ra sân.")}
              </span>
            </div>
          )}

          <section className="card community-details" aria-label={t("Thông tin kèo")}>
            <dl>
              <div>
                <dt>
                  <Icon name="calendar" size={14} />
                  {t("Thời gian")}
                </dt>
                <dd>
                  {communityDate(listing.startsAt, listing.timeZone, locale)} ·{" "}
                  {communityTime(listing, locale, t)}
                </dd>
              </div>
              <div>
                <dt>
                  <Icon name="info" size={14} />
                  {t("Chi phí")}
                </dt>
                <dd>{communityFee(listing, locale, t)}</dd>
              </div>
              <div className="community-venue-row">
                <div>
                  <dt>
                    <Icon name="pin" size={14} />
                    {t("Sân")}
                  </dt>
                  <dd>
                    {venue.name}
                    {venue.address && <span>{venue.address}</span>}
                    {areaLine && <small>{areaLine}</small>}
                  </dd>
                </div>
                {mapsHref && (
                  <a
                    className="community-text-button"
                    href={mapsHref}
                    target="_blank"
                    rel="noopener noreferrer"
                    style={{ whiteSpace: "nowrap" }}
                  >
                    {validVenueCoordinate(venue) ? t("Chỉ đường") : t("Tìm sân")}
                  </a>
                )}
              </div>
            </dl>
          </section>

          {listing.description && (
            <section className="card community-description">
              <h2>{t("Chi tiết bài đăng")}</h2>
              <p>{listing.description}</p>
            </section>
          )}

          <section className="card community-provenance">
            <h2>{t("Nguồn bài đăng")}</h2>
            <p>{listing.source.name}</p>
            {listing.sourcePostedAt && (
              <p>
                {t("Đăng {0}", [
                  communityDate(listing.sourcePostedAt, listing.timeZone, locale, true),
                ])}
              </p>
            )}
            <p>
              {t("Kiểm tra gần nhất {0}", [
                communityDate(listing.lastVerifiedAt, listing.timeZone, locale, true),
              ])}
            </p>
            <button
              className="btn-destructive-text"
              ref={reportTrigger}
              onClick={() => setReportOpen(true)}
            >
              {t("Báo sai hoặc yêu cầu gỡ")}
            </button>
          </section>
        </div>

        <aside className="community-contact card">
          <h2>{t("Liên hệ chủ kèo")}</h2>
          <p className="community-organizer">
            {listing.organizerName || t("Chủ kèo")}
          </p>
          <p className="muted">
            {t("Liên hệ trực tiếp chủ kèo để xác nhận còn chỗ.")}
          </p>
          <div className="community-contact-actions">
            {zaloHref && (
              <a
                className={`btn ${active ? "btn-primary" : "btn-secondary"}`}
                href={zaloHref}
                onClick={() => track({ type: "CONTACT", contactType: "ZALO" })}
                target="_blank"
                rel="noopener noreferrer"
              >
                <Icon name="chat" size={17} />
                {t("Nhắn Zalo")}
              </a>
            )}
            {telHref && listing.hostPhone && (
              <a
                className={`btn ${active && !zaloHref ? "btn-primary" : "btn-secondary"}`}
                href={telHref}
                onClick={() => track({ type: "CONTACT", contactType: "PHONE" })}
              >
                {t("Gọi {0}", [listing.hostPhone])}
              </a>
            )}
            {sourceUrl && (
              <a
                className={`btn ${active && !zaloHref && !telHref ? "btn-primary" : "btn-secondary"}`}
                href={sourceUrl}
                onClick={() => track({ type: "CONTACT", contactType: "SOURCE" })}
                target="_blank"
                rel="noopener noreferrer"
              >
                <Icon name="globe" size={17} />
                {t("Mở bài gốc")}
              </a>
            )}
          </div>
        </aside>
      </div>

      <Dialog
        open={reportOpen}
        onClose={() => setReportOpen(false)}
        title={t("Báo sai hoặc yêu cầu gỡ")}
        returnFocusRef={reportTrigger}
      >
        {reportOpen && (
          <CommunityReportForm
            listingId={listing.id}
            onClose={() => setReportOpen(false)}
          />
        )}
      </Dialog>
    </article>
  );
}

function CommunityReportForm({
  listingId,
  onClose,
}: {
  listingId: string;
  onClose: () => void;
}) {
  const { t } = useI18n();
  const [type, setType] = useState<keyof typeof reportTypes>("WRONG_INFO");
  const [note, setNote] = useState("");
  const [reporterContact, setReporterContact] = useState("");
  const [busy, setBusy] = useState(false);
  const [sent, setSent] = useState(false);
  const [error, setError] = useState("");
  const submit = async (event: FormEvent) => {
    event.preventDefault();
    if (busy) return;
    setBusy(true);
    setError("");
    try {
      await publicRequest(
        `/community-listings/${encodeURIComponent(listingId)}/reports`,
        {
          method: "POST",
          body: {
            type,
            ...(note.trim() ? { note: note.trim() } : {}),
            ...(reporterContact.trim()
              ? { reporterContact: reporterContact.trim() }
              : {}),
          },
        }
      );
      setSent(true);
    } catch (reason) {
      setError(
        reason instanceof ApiError && reason.status === 429
          ? "Bạn đã gửi nhiều báo cáo. Vui lòng thử lại sau."
          : reason instanceof ApiError && reason.status === 404
            ? "Kèo không còn hiển thị."
            : "Không thể gửi báo cáo. Vui lòng thử lại."
      );
    } finally {
      setBusy(false);
    }
  };
  if (sent)
    return (
      <div className="community-report-success" role="status">
        <Icon name="check" size={30} />
        <h3>{t("Đã nhận báo cáo")}</h3>
        <p>{t("Voi sẽ xem xét báo cáo.")}</p>
        <button className="btn btn-primary" onClick={onClose}>
          {t("Đóng")}
        </button>
      </div>
    );
  return (
    <form className="community-report-form" onSubmit={(event) => void submit(event)}>
      <label>
        <span>{t("Lý do")}</span>
        <Select
          value={type}
          onValueChange={(value) => setType(value as keyof typeof reportTypes)}
          aria-label={t("Lý do")}
          disabled={busy}
        >
          {Object.entries(reportTypes).map(([value, label]) => (
            <option key={value} value={value}>
              {t(label)}
            </option>
          ))}
        </Select>
      </label>
      <label>
        <span>{t("Ghi chú (không bắt buộc)")}</span>
        <textarea
          value={note}
          onChange={(event) => setNote(event.target.value)}
          maxLength={1000}
          rows={4}
          disabled={busy}
        />
      </label>
      <label>
        <span>{t("Liên hệ của bạn (không bắt buộc)")}</span>
        <input
          value={reporterContact}
          onChange={(event) => setReporterContact(event.target.value)}
          maxLength={200}
          disabled={busy}
        />
        <small>{t("Chỉ dùng để xử lý báo cáo, không hiển thị công khai.")}</small>
      </label>
      {error && (
        <p className="error" role="alert">
          {t(error)}
        </p>
      )}
      <button className="btn btn-primary" type="submit" disabled={busy}>
        {busy ? <Loading variant="inline" label={t("Đang gửi…")} /> : t("Gửi báo cáo")}
      </button>
    </form>
  );
}
