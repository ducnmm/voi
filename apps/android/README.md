# Voi Android Client

Native Android client for Voi built with **Kotlin**, **Jetpack Compose**, and **Material 3** aligned 1:1 with `apps/ios` and `apps/web`.

## Requirements

- JDK 17 (`JAVA_HOME` pointing to OpenJDK 17)
- Android SDK 35 (`platforms;android-35`, `build-tools;35.0.0`, `platform-tools`)
- Local `apps/android/local.properties` containing `sdk.dir=/path/to/Android/sdk`

## Build & Test

```sh
cd apps/android
./gradlew testDebugUnitTest      # JUnit domain, deep-link, DTO & 401 refresh tests
./gradlew assembleDebug          # Debug APK (API defaults to http://10.0.2.2:43187/v1)
./gradlew connectedDebugAndroidTest  # Compose UI tests on emulator/device
```

To point a debug build at production or a LAN server:

```sh
./gradlew assembleDebug -PvoiApiBaseUrl=https://api-voi.up.railway.app/v1
```

## Running on the Mac Emulator

1. Start local Postgres/Redis + API from the repo root:
   ```sh
   docker compose up -d postgres redis
   pnpm db:deploy
   pnpm db:seed
   node tools/ui-atlas/seed-community.mjs
   pnpm dev
   ```
2. Launch the emulator and install the debug APK:
   ```sh
   bash apps/android/scripts/run-emulator.sh
   ```

## Push Notifications (FCM) & Google Sign-In

- **Google Sign-In:** Uses Android Credential Manager against `GOOGLE_WEB_CLIENT_ID` (and backend accepts `GOOGLE_ANDROID_CLIENT_ID` + `GOOGLE_WEB_CLIENT_ID` on `POST /v1/auth/google`). Debug builds also enable quick dev login via `POST /v1/auth/dev`.
- **FCM Push:** Register a Firebase Android app (`com.voi.app`), place `google-services.json` in `apps/android/app/` (gitignored), and configure `FCM_PROJECT_ID`, `FCM_CLIENT_EMAIL`, and `FCM_PRIVATE_KEY` on `apps/api`.
- **Deep Links:** Supports `voi://create`, `voi://join/session/{token}`, `voi://join/group/{token}`, `voi://invites/{token}`, and HTTPS links to `web-production-6ad62.up.railway.app`.
