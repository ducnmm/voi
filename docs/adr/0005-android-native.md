# ADR 0005: Native Android Client

## Status

Accepted.

Extends [ADR 0001: Start iOS First](0001-ios-first.md) by adding a first-class native Android client alongside `apps/ios` and `apps/web`.

## Context

Badminton groups in Vietnam are mixed-device: roughly half of players use Android phones alongside iOS hosts and teammates. Voi's Fastify `/v1` API, shared domain rules (`packages/shared`), and visual design tokens are already platform-agnostic and live in production.

While `apps/web` provides browser access, a dedicated native Android app delivers smooth scrolling, offline-safe secure token storage, native share/calendar/map intents, deep links (`voi://` and App Links), and real push notifications via Firebase Cloud Messaging (FCM) without waiting on Apple Developer APNs provisioning.

## Decision

Build a full-parity native Android client in `apps/android` using:

- **Language & UI:** Kotlin + Jetpack Compose + Material 3 styled with Voi's native semantic design tokens (light/dark parity with `apps/ios` and `apps/web`).
- **Networking & Realtime:** OkHttp + Kotlinx Serialization against `/v1` REST endpoints, OkHttp `Authenticator` for single-flight 401 token refresh (including multipart uploads), and OkHttp WebSocket for live session/group chat.
- **Auth & Security:** Google Sign-In via Android Credential Manager (with `GOOGLE_ANDROID_CLIENT_ID` and `GOOGLE_WEB_CLIENT_ID` accepted by `POST /v1/auth/google`), debug-only dev login (`POST /v1/auth/dev`), and Android Keystore–backed encrypted token persistence.
- **Push Delivery:** Extend `PushPlatform` with `ANDROID` and implement an FCM HTTP v1 sender in `apps/api` alongside APNs.
- **Maps without paid keys:** OpenStreetMap rendering (osmdroid) for verified venue pins and native Google Maps intents for directions/search, enforcing Voi's strict `locationVerified` rule.

## Consequences

- Android players get a full-featured native app matching all iOS screens and workflows.
- `apps/api` supports multi-platform push delivery (APNs + FCM) and Android Google OAuth audiences while staying backward-compatible with existing iOS and Web clients.
- Feature changes spanning client UI now synchronize across `apps/ios`, `apps/web`, and `apps/android`.
