# PixelFirm

**PixelFirm is a firmware and update tracker for Google Pixel phones, in the spirit of CheckFirm.** It watches every channel Google ships Pixel software on, and tells you when something new appears. It can also ask Google's own OTA server what it would send your phone right now.

<p>
  <img src="docs/screenshots/1_overview.png" width="200" alt="Overview">
  <img src="docs/screenshots/2_overview_dark.png" width="200" alt="Overview, dark">
  <img src="docs/screenshots/3_builds.png" width="200" alt="Builds">
  <img src="docs/screenshots/4_probe.png" width="200" alt="Probe">
</p>

## What it checks

| Channel | Source | What you get |
|---|---|---|
| **Live OTA server** | Google's device check-in service | What Google would offer a given build fingerprint right now, including staged rollouts and Beta or Canary OTAs before they're listed |
| **Stable OTA** | [Full OTA images](https://developers.google.com/android/ota) | Every monthly build, with SHA-256 checksums |
| **Carrier & regional** | Same page | Verizon, Japanese carrier, EMEA and other variant builds |
| **Factory images** | [Factory images](https://developers.google.com/android/images) | Flashable images, with links to Android Flash Tool |
| **Android Beta** | [developer.android.com](https://developer.android.com/about/versions) | Platform and QPR beta OTAs (beta factory images are optional) |
| **Security** | [Pixel Update Bulletins](https://source.android.com/docs/security/bulletin/pixel) | The latest patch level, how many months behind you are, and how many CVEs it fixes |
| **Google System** | [Release notes](https://support.google.com/product-documentation/answer/14343500) | Play services, Play Store, WebView and Play system update, compared with what's installed |

## Features

- A dashboard for your own phone: build, security and vendor patch levels, bootloader, baseband, active slot, Play system update version, and which channel you're on (Stable, Beta or Canary)
- A watchlist that can hold any Pixel, plus extra fingerprints to probe
- Background checks every 1–24 hours, with an optional Wi-Fi-only setting. You're notified only about builds that are actually new
- Downloads go to `Downloads/PixelFirm` and are **automatically verified against Google's SHA-256** when they finish. OTA changelogs and sideload instructions are included too
- A **Quick Settings tile** ("Check firmware") that runs a check from anywhere and reports the result as a notification
- **Search** across every build: by build ID, month, carrier or Android version
- **Share a Markdown report** of your device and every channel, ready to paste into a GitHub issue, Reddit or Discord
- **App update alerts**: PixelFirm checks this repository's Releases for new versions of itself
- All sources are checked in parallel, and there's a themed icon for Android 13+
- A Material 3 Expressive interface in Jetpack Compose, with dynamic color and dark mode

## Install

Download the latest APK from [Releases](../../releases) and install it. You'll need to allow installs from unknown sources. Requires Android 8.0 or later.

## Build

Requirements: JDK 17 or later, and the Android SDK with platform 36.

```sh
echo "sdk.dir=/path/to/android-sdk" > local.properties
./gradlew assembleRelease          # app/build/outputs/apk/release/app-release.apk
./gradlew testDebugUnitTest        # engine tests + renders every screen to docs/screenshots
```

Release builds are signed with the debug key unless you provide your own key:

```sh
export PIXELFIRM_KEYSTORE=/path/to/release.keystore
export PIXELFIRM_STORE_PASSWORD=...
export PIXELFIRM_KEY_ALIAS=...      # default: pixelfirm
```

Every push to `main` builds an APK in GitHub Actions. Pushing a tag like `v1.0.0` publishes a GitHub Release with the APK attached. To sign CI builds with your own key, add the repository secrets `KEYSTORE_BASE64` (`base64 -w0 release.keystore`) and `KEYSTORE_PASSWORD`.

## How it works

```
app/src/main/java/com/pixelfirm/
├── core/             Plain-Java engine, no Android dependencies
│   ├── ImagesPageParser   Full OTA and factory image pages
│   ├── BetaCrawler        Beta OTA pages on developer.android.com
│   ├── CheckinProber      Protobuf check-in request to android.googleapis.com
│   ├── Bulletins          Pixel and Android security bulletins
│   └── SystemNotes        Google System release notes
├── Engine / Store    Comparison, new-build detection, settings
├── CheckJob          Periodic background check (JobScheduler)
└── ui/               Jetpack Compose screens
```

The check-in probe sends the minimal request Android's update client uses. It contains your build fingerprint and **randomly generated** device identifiers. Your real IMEI, serial number or account are never sent. It only works for official `google/…:user/release-keys` fingerprints.

## Disclaimer

PixelFirm is an independent project. It is not affiliated with, endorsed by, or sponsored by Google. It only reads publicly available pages and the public check-in endpoint, and it never modifies your device. Flashing firmware is at your own risk.

## License

[Apache License 2.0](LICENSE) © 2026 TechGuru4Lyfe
