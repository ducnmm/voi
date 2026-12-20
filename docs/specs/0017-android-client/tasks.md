# Spec 0017 Tasks — Android Native Client

Status: Verified — full-parity Android client built, unit-tested, and verified end-to-end on Pixel 8 API 35 ARM64 Emulator against the local API.

## 1. Environment, ADR & Spec
- [x] Install JDK 17, Android SDK 35, Build-Tools 35, Platform-Tools, Emulator, and create `Voi_Pixel_8_API_35` ARM64 AVD.
- [x] Write `docs/adr/0005-android-native.md` and `docs/specs/0017-android-client/{spec.md,tasks.md}`.

## 2. Backend & Shared Android Extensions
- [x] Add optional `GOOGLE_ANDROID_CLIENT_ID` and `FCM_*` env vars to `apps/api/src/config/env.ts` and `.env.example`.
- [x] Include `GOOGLE_ANDROID_CLIENT_ID` in `verifyGoogleIdToken` audiences and add test coverage.
- [x] Add `ANDROID` to Prisma `enum PushPlatform` (+ migration) and `PushPlatformSchema` in `packages/shared`.
- [x] Implement `FcmPushSender` (HTTP v1 via `google-auth-library`) and `MultiPlatformPushSender` with graceful unconfigured-platform skipping and `sessionId` payload support.
- [x] Add API unit + integration tests for Android device registration and multi-platform push routing; run `pnpm verify` (221/221 API tests + shared + web green).

## 3. Android Project Scaffold & Design System
- [x] Initialize Gradle Kotlin DSL project in `apps/android` (`com.voi.app`, `minSdk 26`, `targetSdk 35`, `compileSdk 35`, Jetpack Compose + Material 3, Gradle 8.11.1 wrapper).
- [x] Bundle app icon and `court_cover_1..4.jpg` drawables; implement `VoiTheme`, semantic light/dark colors, typography, spacing, radii, and reusable UI primitives (`VoiCard`, `CapsuleLabel`, `AvatarView`, `AvatarStack`, `StatusPill`, `SessionCoverImage`, ZXing `QrCodeCard`, OSM `VerifiedVenueMap`).
- [x] Implement bilingual VI/EN string catalog + runtime language & theme switchers persisted in DataStore.

## 4. Networking, Auth & Data Layer
- [x] Implement Kotlinx Serialization DTOs mirroring all `/v1` REST, Community Listings v3, and WebSocket contracts.
- [x] Implement `VoiApiClient` with single-flight 401 token refresh (REST + multipart uploads) + Keystore-encrypted `EncryptedTokenStore`.
- [x] Implement Google Credential Manager sign-in + debug Dev Login + deep link parser (`voi://` & `https://`).
- [x] Implement `VoiChatSocket` (OkHttp WebSocket + REST send + dedupe + 4001 refresh/reconnect + 4003 stop) and `AppViewModel` (preferences, 30s badge polling, blocked/reported filters, push device token registration hook).

## 5. Full Screen Parity
- [x] Onboarding (3 slides) & Login (Google, debug dev login, guest community browse, legal sheets).
- [x] 4-Tab shell (Sessions, Messages, Alerts, Profile) with badge polling and deep link sheets (`InviteLookupSheet`, `CreateSessionScreen`).
- [x] Unified Sessions Feed (`HomeScreen`), `SessionFilterSheet`, `FilterSummaryBar`, `NativeSessionCard`, `CommunityListingCard`.
- [x] `CommunityDetailScreen` (hidden `lastVerifiedAt`, stale banner, verified map pin, Zalo/Phone/Facebook CTAs + analytics, `CommunityReportSheet`).
- [x] `MapBrowseScreen` (verified native + community pins on OSM map).
- [x] `CreateSessionScreen` (Create / Edit / Duplicate +7d / Repeat 4 weeks, venue search & branch picker, multi-skill picker, photo uploads up to 6, opt-in cost tracking fixed vs split).
- [x] `SessionDetailScreen` (gallery, summary, map/directions, RSVP/waitlist, opt-in cost split & host payments, lineup preview, host check-in, match results, check-in-gated reviews, waitlist, calendar export, QR share, host actions).
- [x] `LineupBoardScreen`, `AddScoreDialog`, `WriteReviewDialog`, `InviteShareSheet`, `InviteLookupSheet`.
- [x] `MessagesScreen` & `ChatScreen` (session + group chat, group creation, group invite share, report/block moderation).
- [x] `NotificationsScreen` (alerts list, mark read / mark all read, invite sheet shortcut, open session).
- [x] `PeopleScreen` (Hosts / Players switcher) & `PersonDetailScreen` (stats, follow, reviews, report/block).
- [x] `ProfileScreen` (avatar upload, manage events, edit display name/skill) & `ManageEventsScreen`.
- [x] `SettingsScreen` (synced notification prefs, appearance, language, blocked users, sign out, delete account), `BlockedUsersScreen`, `LegalDocumentScreen` (bilingual Privacy & Terms).

## 6. Verification, CI & Repo Hygiene
- [x] Write JUnit unit tests covering domain logic (FNV-1a covers, skill range formatting, VND formatting, phone/URL guards, deep links, JSON DTOs, 401 token refresh) and live Compose E2E test.
- [x] Boot `Voi_Pixel_8_API_35` emulator, start local Postgres + Voi API, pass `testDebugUnitTest` & `connectedDebugAndroidTest`, and visually inspect live screenshots.
- [x] Fix iOS CI type-check timeout in `apps/ios/Voi/Screens/ChatView.swift`.
- [x] Add Android CI job to `.github/workflows/ci.yml` and update root `README.md` + `apps/android/README.md`.

## Follow-ups (external credentials)
- [ ] Add Firebase `google-services.json` (gitignored) + set `FCM_PROJECT_ID` / `FCM_CLIENT_EMAIL` / `FCM_PRIVATE_KEY` in Railway when enabling live FCM push in production.
- [ ] Register Android package `com.voi.app` + release SHA-1 in Google Cloud Console and configure `GOOGLE_ANDROID_CLIENT_ID` in Railway if minting Android-audience tokens.
