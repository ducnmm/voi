import { JWT } from "google-auth-library";
import type { PushPayload, PushSender } from "./sender.js";

const FCM_SCOPE = "https://www.googleapis.com/auth/firebase.messaging";

export interface FcmConfig {
  projectId: string;
  clientEmail: string;
  privateKey: string;
}

export interface FcmSenderDeps {
  config: FcmConfig;
  fetchImpl?: typeof fetch;
  getAccessToken?: () => Promise<string>;
  onInvalidToken?: (token: string) => Promise<void> | void;
}

function normalizePrivateKey(raw: string): string {
  return raw.replace(/\\n/g, "\n");
}

function isUnregisteredFcmError(status: number, bodyText: string): boolean {
  if (status === 404) {
    return true;
  }
  return (
    bodyText.includes("UNREGISTERED") ||
    bodyText.includes("INVALID_ARGUMENT") && bodyText.includes("registration token")
  );
}

/**
 * Firebase Cloud Messaging HTTP v1 push sender using service-account OAuth2 JWT.
 */
export class FcmPushSender implements PushSender {
  private readonly projectId: string;
  private readonly fetchImpl: typeof fetch;
  private readonly getAccessToken: () => Promise<string>;
  private readonly onInvalidToken?: (token: string) => Promise<void> | void;

  constructor(deps: FcmSenderDeps) {
    this.projectId = deps.config.projectId;
    this.fetchImpl = deps.fetchImpl ?? fetch;
    this.onInvalidToken = deps.onInvalidToken;
    if (deps.getAccessToken) {
      this.getAccessToken = deps.getAccessToken;
    } else {
      const jwt = new JWT({
        email: deps.config.clientEmail,
        key: normalizePrivateKey(deps.config.privateKey),
        scopes: [FCM_SCOPE],
      });
      this.getAccessToken = async () => {
        const res = await jwt.getAccessToken();
        if (!res.token) {
          throw new Error("Failed to mint FCM OAuth access token");
        }
        return res.token;
      };
    }
  }

  async send(deviceTokens: string[], payload: PushPayload): Promise<void> {
    if (deviceTokens.length === 0) {
      return;
    }
    const accessToken = await this.getAccessToken();
    const endpoint = `https://fcm.googleapis.com/v1/projects/${encodeURIComponent(this.projectId)}/messages:send`;

    const errors: Error[] = [];
    for (const token of deviceTokens) {
      const data: Record<string, string> = {};
      if (payload.sessionId) {
        data.sessionId = payload.sessionId;
      }
      const response = await this.fetchImpl(endpoint, {
        method: "POST",
        headers: {
          authorization: `Bearer ${accessToken}`,
          "content-type": "application/json",
        },
        body: JSON.stringify({
          message: {
            token,
            notification: {
              title: payload.title,
              body: payload.body,
            },
            data,
            android: {
              priority: "HIGH",
              notification: {
                channel_id: "voi_alerts",
              },
            },
          },
        }),
      });

      if (!response.ok) {
        const text = await response.text().catch(() => "");
        if (isUnregisteredFcmError(response.status, text)) {
          await this.onInvalidToken?.(token);
          continue;
        }
        errors.push(new Error(`FCM HTTP ${response.status}`));
      }
    }

    if (errors.length > 0) {
      throw errors[0];
    }
  }
}
