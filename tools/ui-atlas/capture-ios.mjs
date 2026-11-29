#!/usr/bin/env node
/**
 * Captures iOS Simulator screenshots across installed iOS runtimes (e.g. iOS 18, iOS 26, iOS 27)
 * in Light & Dark modes (Vietnamese by default) by running `ScreenAtlasUITests`.
 */
import { execFileSync, spawnSync } from "node:child_process";
import fs from "node:fs";
import path from "node:path";
import { fileURLToPath } from "node:url";

const __dirname = path.dirname(fileURLToPath(import.meta.url));
const ROOT = path.resolve(__dirname, "../..");
const IOS_DIR = path.join(ROOT, "apps/ios");
const OUTPUT_DIR = path.join(__dirname, "output");
const DERIVED_DATA = path.join(OUTPUT_DIR, ".derived-data-ios");

const PREFERRED_DEVICES = [
  "iPhone 17",
  "iPhone 17 Pro",
  "iPhone 16 Pro",
  "iPhone 16",
  "iPhone 15 Pro",
  "iPhone 15",
  "iPhone 18 Pro",
  "iPhone Air",
  "iPhone Duo",
];

function run(cmd, args, opts = {}) {
  return execFileSync(cmd, args, {
    encoding: "utf8",
    stdio: ["ignore", "pipe", "pipe"],
    ...opts,
  });
}

export function discoverIosRuntimes() {
  const raw = run("xcrun", ["simctl", "list", "runtimes", "-j"]);
  const { runtimes = [] } = JSON.parse(raw);
  const available = runtimes.filter(
    (r) => r.platform === "iOS" && r.isAvailable,
  );

  // Pick newest minor version per iOS major version (18, 26, 27, ...)
  const byMajor = new Map();
  for (const rt of available) {
    const major = Number(String(rt.version).split(".")[0]);
    if (!Number.isFinite(major)) continue;
    const prev = byMajor.get(major);
    if (!prev || String(rt.version).localeCompare(String(prev.version), undefined, { numeric: true }) > 0) {
      byMajor.set(major, rt);
    }
  }
  return [...byMajor.entries()]
    .sort((a, b) => a[0] - b[0])
    .map(([major, rt]) => ({
      targetId: `ios-${major}`,
      major,
      version: rt.version,
      build: rt.buildversion,
      identifier: rt.identifier,
      name: rt.name,
      supportedDeviceTypes: rt.supportedDeviceTypes ?? [],
    }));
}

function ensureSimulatorDevice(runtime) {
  const devicesJson = JSON.parse(run("xcrun", ["simctl", "list", "devices", "-j"]));
  const existing = (devicesJson.devices?.[runtime.identifier] ?? []).filter(
    (d) => d.isAvailable !== false,
  );

  const supported = runtime.supportedDeviceTypes;
  const preferredType =
    PREFERRED_DEVICES.map((name) =>
      supported.find((dt) => dt.name === name),
    ).find(Boolean) || supported[0];

  const desiredName = `Voi Atlas ${preferredType?.name ?? "iPhone"} (iOS ${runtime.version})`;
  const foundAtlas = existing.find((d) => d.name === desiredName);
  if (foundAtlas) {
    return {
      udid: foundAtlas.udid,
      name: foundAtlas.name,
      deviceModel: preferredType?.name ?? foundAtlas.name,
    };
  }

  // Reuse an existing matching preferred device if we cannot create or already have a clean match
  if (preferredType) {
    const existingMatching = existing.find(
      (d) => d.deviceTypeIdentifier === preferredType.identifier,
    );
    if (existingMatching) {
      return {
        udid: existingMatching.udid,
        name: existingMatching.name,
        deviceModel: preferredType.name,
      };
    }
    const udid = run("xcrun", [
      "simctl",
      "create",
      desiredName,
      preferredType.identifier,
      runtime.identifier,
    ]).trim();
    return {
      udid,
      name: desiredName,
      deviceModel: preferredType.name,
    };
  }

  if (existing[0]) {
    return {
      udid: existing[0].udid,
      name: existing[0].name,
      deviceModel: existing[0].name,
    };
  }
  throw new Error(`No supported simulator device found for ${runtime.name}`);
}

function prepareSimulator(udid, theme) {
  try {
    run("xcrun", ["simctl", "boot", udid]);
  } catch {
    // Already booted
  }
  run("xcrun", ["simctl", "bootstatus", udid, "-b"]);
  try {
    run("xcrun", [
      "simctl",
      "ui",
      udid,
      "appearance",
      theme === "dark" ? "dark" : "light",
    ]);
  } catch {
    // Non-fatal on older runtimes
  }
  try {
    run("xcrun", [
      "simctl",
      "status_bar",
      udid,
      "override",
      "--time",
      "9:41",
      "--dataNetwork",
      "wifi",
      "--wifiMode",
      "active",
      "--wifiBars",
      "3",
      "--cellularMode",
      "active",
      "--cellularBars",
      "4",
      "--batteryState",
      "charged",
      "--batteryLevel",
      "100",
    ]);
  } catch {
    // Non-fatal
  }
  try {
    run("defaults", [
      "write",
      "com.apple.iphonesimulator",
      "ConnectHardwareKeyboard",
      "-bool",
      "false",
    ]);
  } catch {
    // Non-fatal
  }
}

function generateAndBuild() {
  console.log("==> Generating Xcode project (xcodegen)...");
  run("xcodegen", ["generate"], { cwd: IOS_DIR, stdio: "inherit" });

  console.log("==> Building Voi + VoiUITests for iOS Simulator (once)...");
  fs.mkdirSync(DERIVED_DATA, { recursive: true });
  const res = spawnSync(
    "xcodebuild",
    [
      "build-for-testing",
      "-project",
      path.join(IOS_DIR, "Voi.xcodeproj"),
      "-scheme",
      "Voi",
      "-destination",
      "generic/platform=iOS Simulator",
      "-derivedDataPath",
      DERIVED_DATA,
      "CODE_SIGNING_ALLOWED=NO",
      "CODE_SIGNING_REQUIRED=NO",
      "CODE_SIGN_IDENTITY=-",
    ],
    { cwd: ROOT, stdio: ["ignore", "pipe", "pipe"], encoding: "utf8" },
  );
  if (res.status !== 0) {
    console.error(res.stdout?.slice(-4000));
    console.error(res.stderr?.slice(-4000));
    throw new Error(`xcodebuild build-for-testing failed with code ${res.status}`);
  }
  console.log("    Build succeeded.");
}

export async function captureIos({
  apiBase = "http://127.0.0.1:43187/v1",
  themes = ["light", "dark"],
  language = "vi",
  onlyMajors = null,
  skipBuild = false,
} = {}) {
  const allRuntimes = discoverIosRuntimes();
  const runtimes = onlyMajors?.length
    ? allRuntimes.filter((r) => onlyMajors.includes(r.major))
    : allRuntimes;

  const summary = {
    discoveredRuntimes: allRuntimes.map((r) => ({
      targetId: r.targetId,
      major: r.major,
      version: r.version,
      build: r.build,
    })),
    capturedTargets: {},
  };

  if (!runtimes.length) {
    console.log("No matching iOS simulator runtimes installed.");
    return summary;
  }

  if (!skipBuild) {
    generateAndBuild();
  }

  for (const runtime of runtimes) {
    const device = ensureSimulatorDevice(runtime);
    console.log(
      `\n==> Capturing ${runtime.targetId} (${runtime.name} · ${device.deviceModel} · ${device.udid})`,
    );

    const capturedByTheme = {};
    for (const theme of themes) {
      const outDir = path.join(OUTPUT_DIR, "screenshots", runtime.targetId, theme);
      const stageDir = path.join("/tmp/voi-atlas-stage", runtime.targetId, theme);
      fs.mkdirSync(outDir, { recursive: true });
      fs.rmSync(stageDir, { recursive: true, force: true });
      fs.mkdirSync(stageDir, { recursive: true });

      prepareSimulator(device.udid, theme);
      console.log(`  -> Running ScreenAtlasUITests [${runtime.targetId} / ${theme} / ${language}]...`);

      const env = {
        ...process.env,
        TEST_RUNNER_VOI_ATLAS_OUT_DIR: stageDir,
        TEST_RUNNER_VOI_API_BASE_URL: apiBase,
        TEST_RUNNER_VOI_UI_TEST_LANGUAGE: language,
        TEST_RUNNER_VOI_UI_TEST_THEME: theme,
      };

      const res = spawnSync(
        "xcodebuild",
        [
          "test-without-building",
          "-project",
          path.join(IOS_DIR, "Voi.xcodeproj"),
          "-scheme",
          "Voi",
          "-destination",
          `platform=iOS Simulator,id=${device.udid}`,
          "-derivedDataPath",
          DERIVED_DATA,
          "-parallel-testing-enabled",
          "NO",
          "-only-testing:VoiUITests/ScreenAtlasUITests/testCaptureAllScreens",
          "CODE_SIGNING_ALLOWED=NO",
          "CODE_SIGNING_REQUIRED=NO",
          "CODE_SIGN_IDENTITY=-",
        ],
        { cwd: ROOT, env, stdio: ["ignore", "pipe", "pipe"], encoding: "utf8" },
      );

      // Copy staged PNGs from /tmp (avoids macOS TCC blocking Simulator writes into ~/Documents)
      if (fs.existsSync(stageDir)) {
        for (const f of fs.readdirSync(stageDir)) {
          if (f.endsWith(".png")) {
            fs.copyFileSync(path.join(stageDir, f), path.join(outDir, f));
          }
        }
      }

      const files = fs
        .readdirSync(outDir)
        .filter((f) => f.endsWith(".png"))
        .map((f) => f.replace(/\.png$/, ""))
        .sort();

      if (res.status !== 0 && files.length === 0) {
        const logFile = path.join(OUTPUT_DIR, `ios-${runtime.targetId}-${theme}.log`);
        fs.writeFileSync(logFile, `${res.stdout ?? ""}\n---STDERR---\n${res.stderr ?? ""}`);
        console.error(`    ! Failed with no screenshots. Log: ${logFile}`);
      } else {
        console.log(`    ✓ Captured ${files.length} screens in ${outDir}`);
      }
      capturedByTheme[theme] = files;
    }

    // Shutdown simulator to keep RAM tidy between versions
    try {
      run("xcrun", ["simctl", "shutdown", device.udid]);
    } catch {
      // ignore
    }

    summary.capturedTargets[runtime.targetId] = {
      version: runtime.version,
      build: runtime.build,
      deviceModel: device.deviceModel,
      udid: device.udid,
      themes: capturedByTheme,
    };
  }

  return summary;
}

// Allow direct CLI invocation
if (process.argv[1] === fileURLToPath(import.meta.url)) {
  const args = process.argv.slice(2);
  const majorsArg = args.find((a) => a.startsWith("--majors="));
  const themesArg = args.find((a) => a.startsWith("--themes="));
  const onlyMajors = majorsArg
    ? majorsArg.slice("--majors=".length).split(",").map(Number).filter(Boolean)
    : null;
  const themes = themesArg
    ? themesArg.slice("--themes=".length).split(",").filter(Boolean)
    : ["light", "dark"];

  captureIos({ onlyMajors, themes })
    .then((summary) => {
      console.log(JSON.stringify(summary, null, 2));
    })
    .catch((err) => {
      console.error(err);
      process.exit(1);
    });
}
