# Android native client aligned with iOS

## Status

Verified

## Intent

Give Android players and hosts a full-parity native Voi experience (`apps/android`, Kotlin + Jetpack Compose) using the existing `/v1` Fastify API, accounts, bilingual VI/EN copy, and Voi's native semantic design system.

## In Scope

### Backend & Shared Extensions
- Add `GOOGLE_ANDROID_CLIENT_ID` to `apps/api` Google ID-token audience verification.
- Add `ANDROID` to `PushPlatform` in Prisma (`schema.prisma` + additive SQL migration) and `@voi/shared` (`PushPlatformSchema`, `RegisterPushDeviceSchema`).
- Implement `FcmPushSender` (FCM HTTP v1 via `google-auth-library`) and platform-aware `MultiPlatformPushSender` in `apps/api`, preserving `MockPushSender`, APNs compatibility, and graceful skipping when only one push provider is configured.
- Include `sessionId` in delivered `PushPayload`.

### Android Native Client (`apps/android`)
- **Design System & Preferences:** Exact light/dark semantic palette (`#F2F2F7`/`#000000`, `#FFFFFF`/`#1C1C1E`, `#007AFF`/`#0A84FF`, `#FF9500`/`#FF9F0A`, `#FF3B30`/`#FF453A`), spacing, radii, 3-tier deterministic FNV-1a court covers (`court_cover_1..4`), live **English / Tiếng Việt** switcher, and **System / Light / Dark** appearance switcher.
- **Auth, Onboarding & Deep Links:** 3-slide onboarding, Google Sign-In (Credential Manager) + debug/test Dev Login, Keystore-encrypted token storage with single-flight 401 refresh across REST & uploads, `voi://create`, `voi://join/session/{token}`, `voi://join/group/{token}`, and `voi://invites/{token}` deep links (including logged-out invite preview).
- **4-Tab Navigation + Badge Polling:** Sessions, Messages (unread chat badge), Alerts (unread alert badge), Profile, polling `GET /v1/me/badges` every 30s.
- **Unified Sessions Feed & Community Discovery:** Merged native sessions + public community listings sorted by Date/Price/Spots, filter sheet (Upcoming/Past, Available only, Saved only, Area, 9-level Skill multi-select, Venue multi-select, Search, Sort), filter summary chips, pagination, pull-to-refresh, community detail view with hidden `lastVerifiedAt`, stale warning, Zalo/Phone/Facebook contact CTAs + view/contact analytics, and report sheet.
- **Session Lifecycle:** Create / Edit / Duplicate (+7d) / 4-week Repeat, canonical venue search & picker, multi-skill picker, up to 6 photo uploads (`POST /v1/uploads`), fixed price vs split cost, RSVP & automatic waitlist, host payment toggle, interactive Lineup Board, host check-in toggle, match score entry, check-in-gated player reviews, calendar intent export, and verified-pin Nearby Map.
- **Groups, Invites, Chat & Social:** Group list & creation (auto-creating default group when empty), group/session invite QR + copy + native share sheet, invite token lookup & acceptance, unified session/group realtime chat (REST history + WebSocket live frames + report/block safety controls), People (Hosts/Players directory, profiles, follow toggle, reviews, report/block), Alerts inbox (read/mark-all-read/deep-open), Profile (avatar upload, display name, default skill, Manage Events), Settings (synced notification preferences, appearance, language, blocked users, sign out, delete account), and bilingual Privacy Policy / Terms of Use.
- **Push Registration:** Firebase Messaging readiness hook + device token registration (`POST /v1/devices` with `platform: "ANDROID"`) and sign-out unregistration (`POST /v1/devices/unregister`).

## Out of Scope

- In-app payment processing / VietQR bank settlement (cost tracking remains manual host confirmation).
- Inventing or geocoding unverified venue coordinates.
- Google Play Store signing keys / Firebase `google-services.json` secrets committed into git.

## Verification

- `pnpm verify` (shared + API build, typecheck, unit & integration tests including Android Google audience, `ANDROID` device registration, and multi-platform FCM delivery routing).
- `./gradlew testDebugUnitTest` (unit tests for FNV-1a court cover hashing, skill normalization/formatting, VND currency formatting, phone/URL validation, deep link parsing, API/DTO serialization, and 401 token refresh).
- `./gradlew assembleDebug` + install & end-to-end verification on `Voi_Pixel_8_API_35` Android Emulator (ARM64) connected to local Voi API (`http://10.0.2.2:43187/v1`) covering onboarding, auth, unified feed, community listings, create/edit/RSVP/lineup/check-in/results, chat, alerts, people, profile, settings, VI/EN, and light/dark themes.
