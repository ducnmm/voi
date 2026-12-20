import type { FastifyInstance } from "fastify";
import { runDeliveryTick } from "../services/notification-delivery.js";
import {
  createDefaultPushSender,
  isPushConfigured,
  type PushSender
} from "../services/push/sender.js";

const TICK_MS = 30_000;

/**
 * Starts the background delivery loop. Stays idle until APNs or FCM is
 * configured, so the dev server does not churn notifications into DLQ.
 */
export function startNotificationWorker(
  app: FastifyInstance,
  sender?: PushSender
): NodeJS.Timeout | null {
  if (!isPushConfigured()) {
    app.log.info("Push not configured (no APNs/FCM credentials); notification worker idle");
    return null;
  }

  const activeSender = sender ?? createDefaultPushSender();
  const timer = setInterval(() => {
    void runDeliveryTick({ now: new Date(), sender: activeSender }).catch((error) => {
      app.log.error({ error }, "notification delivery tick failed");
    });
  }, TICK_MS);
  timer.unref();
  return timer;
}
