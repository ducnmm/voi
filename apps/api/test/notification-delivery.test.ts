import { describe, expect, it, vi } from "vitest";
import {
  backoffMs,
  buildPayload,
  preferenceAllows
} from "../src/services/notification-delivery.js";
import { FcmPushSender } from "../src/services/push/fcm.js";
import {
  MockPushSender,
  MultiPlatformPushSender
} from "../src/services/push/sender.js";

describe("backoffMs", () => {
  it("grows exponentially and caps at one hour", () => {
    expect(backoffMs(1)).toBe(60_000);
    expect(backoffMs(2)).toBe(120_000);
    expect(backoffMs(3)).toBe(240_000);
    expect(backoffMs(20)).toBe(60 * 60_000);
  });
});

describe("preferenceAllows", () => {
  const pref = (over: Record<string, boolean>) =>
    ({
      remindersEnabled: true,
      statusChangesEnabled: true,
      waitlistEnabled: true,
      ...over
    }) as any;

  it("defaults to allow when there is no preference row", () => {
    expect(preferenceAllows("SESSION_REMINDER", null)).toBe(true);
  });

  it("maps each type to its preference flag", () => {
    expect(preferenceAllows("SESSION_REMINDER", pref({ remindersEnabled: false }))).toBe(false);
    expect(preferenceAllows("WAITLIST_PROMOTION", pref({ waitlistEnabled: false }))).toBe(false);
    expect(preferenceAllows("SESSION_CANCELLED", pref({ statusChangesEnabled: false }))).toBe(false);
    expect(preferenceAllows("SESSION_CHANGED", pref({ statusChangesEnabled: false }))).toBe(false);
    expect(preferenceAllows("SESSION_REMINDER", pref({}))).toBe(true);
  });
});

describe("buildPayload", () => {
  it("builds a per-type title/body using the session name", () => {
    expect(buildPayload("SESSION_REMINDER", { title: "Friday" }).body).toContain("Friday");
    expect(buildPayload("SESSION_CANCELLED", { title: "Friday" }).title).toBe("Session cancelled");
    expect(buildPayload("WAITLIST_PROMOTION", null).body).toContain("your session");
    expect(buildPayload("SESSION_REMINDER", { title: "Friday" }, "sess_123").sessionId).toBe(
      "sess_123"
    );
  });
});

describe("FcmPushSender and MultiPlatformPushSender", () => {
  it("sends FCM HTTP v1 payload and disables unregistered tokens", async () => {
    const invalidTokens: string[] = [];
    const fetchMock = vi
      .fn<typeof fetch>()
      .mockResolvedValueOnce(new Response(JSON.stringify({ name: "projects/voi/messages/1" }), { status: 200 }))
      .mockResolvedValueOnce(new Response(JSON.stringify({ error: { status: "NOT_FOUND", message: "UNREGISTERED" } }), { status: 404 }));

    const sender = new FcmPushSender({
      config: { projectId: "voi-prod", clientEmail: "sa@voi.iam", privateKey: "key" },
      fetchImpl: fetchMock,
      getAccessToken: async () => "oauth-token",
      onInvalidToken: (token) => {
        invalidTokens.push(token);
      },
    });

    await sender.send(["fcm-valid-1", "fcm-stale-2"], {
      title: "You're in!",
      body: "A spot opened up in Friday",
      sessionId: "sess_1",
    });

    expect(fetchMock).toHaveBeenCalledTimes(2);
    const [url, init] = fetchMock.mock.calls[0]!;
    expect(url).toBe("https://fcm.googleapis.com/v1/projects/voi-prod/messages:send");
    const parsed = JSON.parse(String(init?.body));
    expect(parsed.message.token).toBe("fcm-valid-1");
    expect(parsed.message.data.sessionId).toBe("sess_1");
    expect(invalidTokens).toEqual(["fcm-stale-2"]);
  });

  it("routes targets by platform and skips unconfigured platforms", async () => {
    const androidSender = new MockPushSender();
    const router = new MultiPlatformPushSender({ ANDROID: androidSender });

    await router.sendTargets(
      [
        { platform: "IOS", deviceToken: "ios-token-1234567890" },
        { platform: "ANDROID", deviceToken: "fcm-token-1234567890" },
      ],
      { title: "Session reminder", body: "Friday is coming up", sessionId: "s1" },
    );

    expect(androidSender.sent).toHaveLength(1);
    expect(androidSender.sent[0]?.tokens).toEqual(["fcm-token-1234567890"]);
  });
});
