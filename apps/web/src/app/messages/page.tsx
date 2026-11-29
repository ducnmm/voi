"use client";
import { useI18n } from "@/lib/i18n";
import { useEffect, useLayoutEffect, useMemo, useRef, useState } from "react";
import {
  markChatRead,
  unreadChatRooms,
  type ChatBadges,
} from "@/lib/chat-read";
import { ShareSheet } from "@/components/share-sheet";
import { useAuth } from "@/lib/auth";
import { API_BASE_URL, request } from "@/lib/api-client";
import { useResource } from "@/lib/use-resource";
import type { ChatMessage, GroupSummary, SessionCard } from "@/lib/api-types";
import { RequireAuth } from "@/components/require-auth";
import { Title, Avatar, Empty } from "@/components/primitives";
import { Icon } from "@/components/icon";
import { Loading } from "@/components/loading";
import { ErrorNote } from "@/components/ui";

type Room = {
  id: string;
  name: string;
  kind: "groups" | "sessions";
  subtitle: string;
  ended?: boolean;
};

export default function MessagesPage() {
  return (
    <RequireAuth>
      <Messages />
    </RequireAuth>
  );
}

function Messages() {
  const { t, locale } = useI18n();

  const groups = useResource<{ groups: GroupSummary[] }>("/groups");
  const sessions = useResource<{ sessions: SessionCard[] }>(
    "/sessions?limit=100",
  );
  const past = useResource<{ sessions: SessionCard[] }>(
    "/sessions?scope=past&limit=100",
  );
  const [selectedRef, setSelectedRef] = useState<{
    id: string;
    kind: "groups" | "sessions";
    fallbackName: string;
  } | null>(null);

  const { groupRooms, sessionRooms, rooms } = useMemo(() => {
    const now = Date.now();
    const shortDate = new Intl.DateTimeFormat(locale, {
      day: "2-digit",
      month: "2-digit",
      hour: "2-digit",
      minute: "2-digit",
    });

    const gRooms: Room[] = (groups.data?.groups ?? []).map((g) => {
      const members = t("{0} thành viên", [g.memberCount]);
      const subtitle =
        g.upcomingSessionCount && g.upcomingSessionCount > 0
          ? `${members} · ${t("{0} kèo sắp tới", [g.upcomingSessionCount])}`
          : members;
      return {
        id: g.id,
        name: g.name,
        kind: "groups" as const,
        subtitle,
      };
    });

    const seen = new Set<string>();
    const combinedSessions: SessionCard[] = [];
    for (const s of [
      ...(sessions.data?.sessions ?? []),
      ...(past.data?.sessions ?? []),
    ]) {
      if (!seen.has(s.id)) {
        seen.add(s.id);
        combinedSessions.push(s);
      }
    }
    combinedSessions.sort((a, b) => {
      const aUp = new Date(a.endsAt).getTime() >= now;
      const bUp = new Date(b.endsAt).getTime() >= now;
      if (aUp !== bUp) return aUp ? -1 : 1;
      const aStart = new Date(a.startsAt).getTime();
      const bStart = new Date(b.startsAt).getTime();
      return aUp ? aStart - bStart : bStart - aStart;
    });

    const sRooms: Room[] = combinedSessions.map((s) => {
      const ended = new Date(s.endsAt).getTime() < now;
      const dateLabel = shortDate.format(new Date(s.startsAt));
      return {
        id: s.id,
        name: s.title || s.venueName,
        kind: "sessions" as const,
        subtitle: `${dateLabel} · ${s.venueName}`,
        ended,
      };
    });

    return {
      groupRooms: gRooms,
      sessionRooms: sRooms,
      rooms: [...gRooms, ...sRooms],
    };
  }, [groups.data, sessions.data, past.data, locale, t]);

  useEffect(() => {
    const params = new URLSearchParams(window.location.search);
    const group = params.get("group");
    if (group) {
      setSelectedRef({
        id: group,
        kind: "groups",
        fallbackName: t("Trò chuyện trong nhóm"),
      });
    }
    const id = params.get("session");
    if (id) {
      setSelectedRef({
        id,
        kind: "sessions",
        fallbackName: t("Trò chuyện trong kèo"),
      });
    }
  }, [t]);

  const resolvedSelected: Room | null = useMemo(() => {
    if (!selectedRef) return null;
    const match = rooms.find(
      (item) => item.kind === selectedRef.kind && item.id === selectedRef.id,
    );
    return (
      match ?? {
        id: selectedRef.id,
        kind: selectedRef.kind,
        name: selectedRef.fallbackName,
        subtitle:
          selectedRef.kind === "groups"
            ? t("Nhóm cầu lông")
            : t("Trò chuyện trong kèo"),
      }
    );
  }, [selectedRef, rooms, t]);

  const room = resolvedSelected ?? rooms[0] ?? null;
  const { user } = useAuth();
  const [search, setSearch] = useState("");
  const [unread, setUnread] = useState<Set<string>>(new Set());
  const badges = useResource<ChatBadges>("/me/badges");

  useEffect(() => {
    if (user && badges.data)
      setUnread(unreadChatRooms(user.id, badges.data.chats));
  }, [user, badges.data]);
  useEffect(() => {
    const timer = setInterval(() => void badges.reload(), 30000);
    return () => clearInterval(timer);
  }, [badges.reload]);

  const query = search.trim().toLowerCase();
  const visibleGroups = useMemo(
    () =>
      groupRooms.filter(
        (item) =>
          !query ||
          item.name.toLowerCase().includes(query) ||
          item.subtitle.toLowerCase().includes(query),
      ),
    [groupRooms, query],
  );
  const visibleSessions = useMemo(
    () =>
      sessionRooms.filter(
        (item) =>
          !query ||
          item.name.toLowerCase().includes(query) ||
          item.subtitle.toLowerCase().includes(query),
      ),
    [sessionRooms, query],
  );

  const selectRoom = (item: Room) => {
    setSelectedRef({
      id: item.id,
      kind: item.kind,
      fallbackName: item.name,
    });
    if (user) {
      const key = `${item.kind === "groups" ? "group" : "session"}:${item.id}`;
      markChatRead(user.id, key);
      setUnread((current) => {
        const next = new Set(current);
        next.delete(key);
        return next;
      });
    }
  };

  const renderRoomButton = (item: Room) => {
    const isActive = room?.kind === item.kind && room?.id === item.id;
    const isUnread = unread.has(
      `${item.kind === "groups" ? "group" : "session"}:${item.id}`,
    );
    return (
      <button
        key={`${item.kind}:${item.id}`}
        className={`room ${isActive ? "active" : ""} ${item.ended ? "is-ended" : ""}`}
        onClick={() => selectRoom(item)}
      >
        <span className={`room-icon ${item.kind === "groups" ? "is-group" : "is-session"}`}>
          <Icon name={item.kind === "groups" ? "people" : "badminton"} size={18} />
        </span>
        <div className="room-meta">
          <strong>{item.name}</strong>
          <p>{item.subtitle}</p>
        </div>
        {isUnread && (
          <span className="room-unread" aria-label={t("Tin nhắn chưa đọc")} />
        )}
        <span className="room-chevron" aria-hidden="true">
          <Icon name="chevron" size={14} />
        </span>
      </button>
    );
  };

  return (
    <>
      {(groups.loading || !room) && <Title title={t("Tin nhắn")} />}
      {groups.error && <ErrorNote message={groups.error} />}
      {sessions.error && <ErrorNote message={sessions.error} />}
      {groups.loading ? (
        <Loading />
      ) : !room ? (
        <Empty icon="chat" title={t("Câu chuyện bắt đầu từ một kèo")}>
          {t("Tham gia nhóm hoặc kèo để trò chuyện cùng mọi người.")}
        </Empty>
      ) : (
        <div
          className={`chat-layout ${resolvedSelected ? "has-selection" : ""}`}
        >
          <nav className="rooms" aria-label={t("Hội thoại")}>
            <header className="rooms-header">
              <h1>{t("Tin nhắn")}</h1>
            </header>
            <div className="chat-search">
              <div className="search-box">
                <Icon name="search" size={16} />
                <input
                  value={search}
                  onChange={(event) => setSearch(event.target.value)}
                  placeholder={t("Tìm cuộc trò chuyện…")}
                  aria-label={t("Tìm cuộc trò chuyện")}
                />
              </div>
            </div>
            <div className="rooms-list">
              {visibleGroups.length > 0 && (
                <div className="rooms-section">
                  <div className="rooms-section-title">{t("Nhóm")}</div>
                  {visibleGroups.map(renderRoomButton)}
                </div>
              )}
              {visibleSessions.length > 0 && (
                <div className="rooms-section">
                  <div className="rooms-section-title">{t("Kèo cầu lông")}</div>
                  {visibleSessions.map(renderRoomButton)}
                </div>
              )}
              {visibleGroups.length === 0 && visibleSessions.length === 0 && (
                <p className="rooms-empty">{t("Không tìm thấy cuộc trò chuyện.")}</p>
              )}
            </div>
          </nav>
          <Conversation
            key={`${room.kind}:${room.id}`}
            room={room}
            visible={Boolean(resolvedSelected)}
            onBack={() => setSelectedRef(null)}
          />
        </div>
      )}
    </>
  );
}

function Conversation({
  room,
  onBack,
  visible,
}: {
  room: Room;
  onBack: () => void;
  visible: boolean;
}) {
  const { t, locale } = useI18n();

  const { token, user } = useAuth();
  const path = `/${room.kind}/${room.id}/messages`;
  const resource = useResource<{
    messages: ChatMessage[];
    olderCursor: string | null;
  }>(path);
  const [draft, setDraft] = useState("");
  const [busy, setBusy] = useState(false);
  const [live, setLive] = useState(false);
  const history = useRef<HTMLDivElement>(null);
  const follow = useRef(true);
  const previousHeight = useRef<number | null>(null);
  const [older, setOlder] = useState<ChatMessage[]>([]);
  const [historyCursor, setHistoryCursor] = useState<string | null | undefined>(
    undefined,
  );
  const messages = useMemo(() => {
    const items = new Map<string, ChatMessage>();
    for (const message of [...older, ...(resource.data?.messages ?? [])])
      items.set(message.id, message);
    return [...items.values()].sort((a, b) =>
      a.createdAt.localeCompare(b.createdAt),
    );
  }, [older, resource.data]);
  const olderCursor =
    historyCursor === undefined ? resource.data?.olderCursor : historyCursor;
  const [shareUrl, setShareUrl] = useState("");
  const [sharing, setSharing] = useState(false);
  const [reconnect, setReconnect] = useState(0);

  useEffect(() => {
    if (
      user &&
      resource.data &&
      (visible || window.matchMedia("(min-width: 768px)").matches)
    )
      markChatRead(
        user.id,
        `${room.kind === "groups" ? "group" : "session"}:${room.id}`,
      );
  }, [user, room.id, room.kind, resource.data, visible]);

  useLayoutEffect(() => {
    const node = history.current;
    if (!node) return;
    if (previousHeight.current !== null) {
      node.scrollTop += node.scrollHeight - previousHeight.current;
      previousHeight.current = null;
    } else if (follow.current) {
      node.scrollTop = node.scrollHeight;
    }
  }, [messages.length]);

  useEffect(() => {
    if (!token) return;
    let stopped = false;
    let retry: ReturnType<typeof setTimeout>;
    const url = new URL(
      `${API_BASE_URL}/ws/${room.kind}/${room.id}`,
      window.location.origin,
    );
    url.protocol = url.protocol === "https:" ? "wss:" : "ws:";
    url.searchParams.set("token", localStorage.getItem("voi.token") ?? token);
    const socket = new WebSocket(url);
    socket.onmessage = (event) => {
      try {
        const payload = JSON.parse(event.data);
        if (payload.type === "ready") {
          setLive(true);
          void resource.reload();
        }
        if (payload.type === "message")
          resource.setData((current) => ({
            messages: [
              ...(current?.messages ?? []).filter(
                (m) => m.id !== payload.message.id,
              ),
              payload.message,
            ].sort((a, b) => a.createdAt.localeCompare(b.createdAt)),
            olderCursor: current?.olderCursor ?? null,
          }));
      } catch {
        /* ignore malformed frames */
      }
    };
    socket.onclose = (event) => {
      setLive(false);
      if (event.code === 4003) {
        resource.setError(t("Bạn chưa có quyền vào cuộc trò chuyện này."));
        return;
      }
      if (!stopped)
        retry = setTimeout(() => setReconnect((value) => value + 1), 5000);
    };
    socket.onerror = () => {
      setLive(false);
    };
    return () => {
      stopped = true;
      clearTimeout(retry);
      socket.close();
    };
  }, [room.id, room.kind, token, reconnect, resource.reload, resource.setData]);

  // HTTP refresh keeps messages usable when a proxy does not support WebSocket upgrades.
  useEffect(() => {
    if (live) return;
    const timer = setInterval(() => void resource.reload(), 10000);
    return () => clearInterval(timer);
  }, [live, resource.reload]);

  const timeFmt = useMemo(
    () =>
      new Intl.DateTimeFormat(locale, {
        hour: "2-digit",
        minute: "2-digit",
      }),
    [locale],
  );

  return (
    <section className="chat-pane">
      <header className="chat-head row">
        <button
          className="icon-btn chat-back"
          onClick={onBack}
          aria-label={t("Quay lại hội thoại")}
        >
          <Icon name="arrow" size={18} />
        </button>
        <span className={`room-icon ${room.kind === "groups" ? "is-group" : "is-session"}`}>
          <Icon name={room.kind === "groups" ? "people" : "badminton"} size={18} />
        </span>
        <div className="chat-head-meta">
          <h3>{room.name}</h3>
          <p className="muted chat-head-status">
            <span className={`chat-live-dot ${live ? "is-live" : ""}`} aria-hidden="true" />
            <span>
              {live ? t("Đã kết nối trực tiếp") : t("Đang đồng bộ tin nhắn")}
            </span>
          </p>
        </div>
        {room.kind === "groups" && (
          <button
            className="icon-btn chat-share-btn"
            aria-label={t("Mời bạn vào nhóm")}
            disabled={busy}
            onClick={async () => {
              setBusy(true);
              try {
                const result = await request<{ invite: { token: string } }>(
                  `/groups/${room.id}/invites`,
                  { token, method: "POST" },
                );
                setShareUrl(
                  `${window.location.origin}/invites/${result.invite.token}`,
                );
                setSharing(true);
              } catch (err) {
                resource.setError(
                  err instanceof Error
                    ? err.message
                    : t("Không tạo được lời mời."),
                );
              } finally {
                setBusy(false);
              }
            }}
          >
            <Icon name="share" size={18} />
          </button>
        )}
      </header>
      {resource.error && (
        <div className="chat-error-wrap">
          <ErrorNote message={resource.error} />
        </div>
      )}
      <div
        className="chat-history"
        ref={history}
        onScroll={() => {
          const node = history.current;
          if (node)
            follow.current =
              node.scrollHeight - node.scrollTop - node.clientHeight < 80;
        }}
        role="log"
        aria-label={t("Nội dung hội thoại")}
      >
        {resource.loading && !resource.data ? (
          <Loading variant="compact" />
        ) : messages.length === 0 ? (
          <div className="empty">
            <Icon name="chat" size={32} />
            <p>{t("Gửi lời chào đầu tiên đến mọi người nhé.")}</p>
          </div>
        ) : (
          <>
            {olderCursor && (
              <button
                className="btn btn-ghost chat-load-older"
                disabled={busy}
                onClick={async () => {
                  setBusy(true);
                  try {
                    const result = await request<{
                      messages: ChatMessage[];
                      olderCursor: string | null;
                    }>(`${path}?before=${encodeURIComponent(olderCursor)}`, {
                      token,
                    });
                    previousHeight.current =
                      history.current?.scrollHeight ?? null;
                    setOlder((current) => [...result.messages, ...current]);
                    setHistoryCursor(result.olderCursor);
                  } catch (err) {
                    resource.setError(
                      err instanceof Error
                        ? err.message
                        : t("Không thể tải tin nhắn."),
                    );
                  } finally {
                    setBusy(false);
                  }
                }}
              >
                {t("Tin nhắn trước đó")}
              </button>
            )}
            <div className="chat-spacer" aria-hidden="true" />
            {messages.map((message, index) => {
              const isMine = message.author.id === user?.id;
              const prev = messages[index - 1];
              const next = messages[index + 1];
              const curMs = new Date(message.createdAt).getTime();
              const prevSame =
                prev &&
                prev.author.id === message.author.id &&
                curMs - new Date(prev.createdAt).getTime() < 5 * 60 * 1000;
              const nextSame =
                next &&
                next.author.id === message.author.id &&
                new Date(next.createdAt).getTime() - curMs < 5 * 60 * 1000;

              return (
                <div
                  key={message.id}
                  className={`msg-row ${isMine ? "mine" : "theirs"} ${prevSame ? "is-grouped" : ""}`}
                >
                  {!isMine && (
                    <div className="msg-avatar-slot">
                      {!nextSame && (
                        <Avatar
                          name={message.author.displayName}
                          url={message.author.avatarUrl}
                          size={32}
                        />
                      )}
                    </div>
                  )}
                  <div className="msg-col">
                    {!isMine && !prevSame && (
                      <span className="msg-sender">
                        {message.author.displayName}
                      </span>
                    )}
                    <div className={`bubble ${isMine ? "mine" : ""}`}>
                      {message.body}
                    </div>
                    {!nextSame && (
                      <time
                        className="msg-time"
                        dateTime={message.createdAt}
                      >
                        {timeFmt.format(new Date(message.createdAt))}
                      </time>
                    )}
                  </div>
                </div>
              );
            })}
          </>
        )}
      </div>
      <form
        className="chat-compose"
        onSubmit={async (event) => {
          event.preventDefault();
          if (!draft.trim() || busy) return;
          follow.current = true;
          setBusy(true);
          resource.setError("");
          try {
            const result = await request<{ message: ChatMessage }>(path, {
              token,
              method: "POST",
              body: { body: draft.trim() },
            });
            resource.setData((current) => ({
              messages: [
                ...(current?.messages ?? []).filter(
                  (m) => m.id !== result.message.id,
                ),
                result.message,
              ].sort((a, b) => a.createdAt.localeCompare(b.createdAt)),
              olderCursor: current?.olderCursor ?? null,
            }));
            setDraft("");
          } catch (err) {
            resource.setError(
              err instanceof Error
                ? err.message
                : t("Không gửi được tin nhắn."),
            );
          } finally {
            setBusy(false);
          }
        }}
      >
        <input
          aria-label={t("Tin nhắn")}
          value={draft}
          maxLength={2000}
          onChange={(e) => setDraft(e.target.value)}
          placeholder={t("Nhắn tin…")}
        />
        <button
          className={`chat-send-btn ${draft.trim() ? "is-ready" : ""}`}
          aria-label={t("Gửi tin nhắn")}
          disabled={busy || !draft.trim()}
        >
          <Icon name="send" size={17} />
        </button>
      </form>
      {shareUrl && (
        <ShareSheet
          open={sharing}
          onClose={() => setSharing(false)}
          url={shareUrl}
          title={t("Mời bạn vào nhóm")}
          description={room.name}
        />
      )}
    </section>
  );
}
