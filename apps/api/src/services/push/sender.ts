import type { PushPlatform } from "@prisma/client";
import { env } from "../../config/env.js";
import { prisma } from "../../db/prisma.js";
import { FcmPushSender } from "./fcm.js";

export interface PushPayload {
  title: string;
  body: string;
  sessionId?: string | null;
}

export interface PushTarget {
  platform: PushPlatform;
  deviceToken: string;
}

export interface PushSender {
  send(deviceTokens: string[], payload: PushPayload): Promise<void>;
  sendTargets?(targets: PushTarget[], payload: PushPayload): Promise<void>;
}

/** Test/dev sender that records what it would have pushed. */
export class MockPushSender implements PushSender {
  public readonly sent: Array<{ tokens: string[]; payload: PushPayload }> = [];
  private failuresLeft = 0;

  failNext(times: number): void {
    this.failuresLeft = times;
  }

  async send(deviceTokens: string[], payload: PushPayload): Promise<void> {
    if (this.failuresLeft > 0) {
      this.failuresLeft -= 1;
      throw new Error("mock push failure");
    }
    this.sent.push({ tokens: deviceTokens, payload });
  }
}

/** Placeholder until a real APNs key (.p8) is provided; see Spec 0013. */
export class UnconfiguredApnsSender implements PushSender {
  async send(): Promise<void> {
    throw new Error("APNs is not configured (missing .p8 key)");
  }
}

/**
 * Routes each device token to its platform sender (APNs for IOS, FCM for ANDROID).
 * Unconfigured platforms are skipped gracefully when at least one sibling platform
 * is configured, so Android FCM notifications work before APNs is provisioned.
 */
export class MultiPlatformPushSender implements PushSender {
  constructor(
    private readonly senders: Partial<Record<PushPlatform, PushSender>>,
  ) {}

  async send(deviceTokens: string[], payload: PushPayload): Promise<void> {
    const fallback = this.senders.IOS ?? this.senders.ANDROID;
    if (!fallback) {
      throw new Error("No push sender configured");
    }
    await fallback.send(deviceTokens, payload);
  }

  async sendTargets(targets: PushTarget[], payload: PushPayload): Promise<void> {
    const grouped: Record<PushPlatform, string[]> = { IOS: [], ANDROID: [] };
    for (const target of targets) {
      grouped[target.platform]?.push(target.deviceToken);
    }

    const activeDeliveries: Promise<void>[] = [];
    for (const platform of ["IOS", "ANDROID"] as const) {
      const tokens = grouped[platform];
      const sender = this.senders[platform];
      if (tokens.length > 0 && sender) {
        activeDeliveries.push(sender.send(tokens, payload));
      }
    }

    await Promise.all(activeDeliveries);
  }
}

export function isApnsConfigured(): boolean {
  return Boolean(env.APNS_KEY_ID && env.APNS_TEAM_ID && env.APNS_KEY_PATH);
}

export function isFcmConfigured(): boolean {
  return Boolean(
    env.FCM_PROJECT_ID?.trim() &&
      env.FCM_CLIENT_EMAIL?.trim() &&
      env.FCM_PRIVATE_KEY?.trim(),
  );
}

export function isPushConfigured(): boolean {
  return isApnsConfigured() || isFcmConfigured();
}

export function createDefaultPushSender(): PushSender {
  const senders: Partial<Record<PushPlatform, PushSender>> = {};
  if (isApnsConfigured()) {
    senders.IOS = new UnconfiguredApnsSender();
  }
  if (isFcmConfigured()) {
    senders.ANDROID = new FcmPushSender({
      config: {
        projectId: env.FCM_PROJECT_ID as string,
        clientEmail: env.FCM_CLIENT_EMAIL as string,
        privateKey: env.FCM_PRIVATE_KEY as string,
      },
      onInvalidToken: async (deviceToken) => {
        await prisma.pushDevice.updateMany({
          where: { deviceToken },
          data: { disabledAt: new Date() },
        });
      },
    });
  }
  return new MultiPlatformPushSender(senders);
}
