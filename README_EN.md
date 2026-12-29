<div align="center">

<img src="icon.png" width="128" alt="TgWsProxy application icon">

# TgWsProxy Android

A local Telegram proxy for Android. Supports MTProto Proxy and SOCKS5.

[![Release](https://img.shields.io/github/v/release/Regstar2/tg-ws-proxy-android?style=for-the-badge)](https://github.com/Regstar2/tg-ws-proxy-android/releases/latest)
[![CI](https://img.shields.io/github/actions/workflow/status/Regstar2/tg-ws-proxy-android/trusted-ci.yml?branch=main&style=for-the-badge&label=CI)](https://github.com/Regstar2/tg-ws-proxy-android/actions/workflows/trusted-ci.yml)
[![Platform](https://img.shields.io/badge/Android-8.0%2B-3DDC84?style=for-the-badge&logo=android&logoColor=white)](#requirements)
[![License](https://img.shields.io/github/license/Regstar2/tg-ws-proxy-android?style=for-the-badge&label=license)](LICENSE)

[Русский](README.md) · **English**

[🌐 Project website](https://regstar2.github.io/projects/tg-ws-proxy-android/) · [Русская версия](https://regstar2.github.io/projects/tg-ws-proxy-android/ru/)

[Quick start](#quick-start) ·
[Documentation](#documentation) ·
[Releases](https://github.com/Regstar2/tg-ws-proxy-android/releases) ·
[Feedback](https://github.com/Regstar2/tg-ws-proxy-android/issues)

</div>

---

## About

Telegram connects to TgWsProxy on the same phone. The default setup uses MTProto Proxy on `127.0.0.1:1443` and the Cloudflare Proxy route. SOCKS5 and AmneziaWG/WARP are also available.

TgWsProxy does not create a system VPN or automatically route traffic from other apps.

## Project status

**[v1.11.12](https://github.com/Regstar2/tg-ws-proxy-android/releases/tag/v1.11.12) is out**. [Release notes](docs/releases/v1.11.12_EN.md) · [Latest release](https://github.com/Regstar2/tg-ws-proxy-android/releases/latest).
**Source version:** 1.11.12 (`versionCode 68`). [Version notes](docs/releases/v1.11.12_EN.md).

This version adds a custom outbound SOCKS5 route with optional credentials, [two 1×1 widget modes](docs/testing/telegram-home-widget.md), and an [Android Quick Settings tile](docs/testing/quick-settings-tile.md) that reflects the local proxy state.

**Android application ID:** `io.github.regstar2.tgwsproxy`. The app installs alongside the original `com.amurcanov.tgwsproxy` package; settings and data are not migrated automatically. Both local proxies cannot listen on the same port simultaneously.

| Area | Status |
|---|---|
| MTProto Proxy over `cf_proxy_ws` | Primary use case; manually verified on mobile data and Wi-Fi |
| `awg_warp` | Userspace AWG/WARP without `VpnService`; automatic provisioning, profile management, and MTProto-aware validation are implemented |
| SOCKS5 / WebSocket frontend | Implemented as a compatibility mode |
| `direct_ws` and `tcp_fallback` | Implemented; availability depends on the network |
| Cloudflare Worker | Optional Telegram route; Consumer WARP provisioning uses a separately managed bootstrap Worker pool |
| Worker Pool | Implemented but still slower than direct connectivity and not recommended as the primary route |
| Feedback | Dedicated screen; GitHub Issue Forms without an embedded PAT |
| Updates | GitHub Releases check, optional startup prompt, verified APK download and Android installer handoff. The main path was tested on Xiaomi; extended #139 acceptance remains open |

> **Telegram Worker (v1.11.2):** choose between HTTPS Chunk Relay (existing default) and Flowseal Legacy WebSocket (`/apiws`) per Worker. Legacy WebSocket is **experimental**: some networks restrict long-lived Cloudflare WebSocket connections, so Telegram may not connect and messages or media may fail to load. A successful WebSocket upgrade does not verify MTProto on Android. Existing Worker configurations stay on Chunk Relay unless explicitly changed. See [Cloudflare Worker setup](docs/cloudflare-worker.md).

## Features

- local MTProto Proxy with `t.me/proxy` and `tg://proxy` link generation;
- a local SOCKS5 frontend on the same configurable port and a separate outbound SOCKS5 route;
- `cf_proxy_ws`, `direct_ws`, `cf_worker_ws`, `awg_warp`, and `tcp_fallback` routes;
- in-app WARP/AWG profile management: automatic Consumer WARP provisioning, `.conf` import, name/config editing, selection, validation, and deletion;
- separate custom/built-in bootstrap Workers for Consumer WARP profile creation; they are not added to the Telegram `cf_worker_ws` Worker Pool and the built-in pool can be fully disabled;
- userspace AmneziaWG/WARP routing without root, Android `VpnService`, or a system TUN interface;
- separate route policies for Wi-Fi, mobile data, and unknown networks;
- Fake TLS secrets in `dd<secret>` and `ee<secret><domain_hex>` formats;
- optional probe passthrough to a configured masking domain;
- foreground service, status notification, local listener watchdog, and optional proxy autostart after Android boot;
- route diagnostics, runtime status, report export, and configurable logging;
- dedicated Feedback and Updates screens;
- English and Russian UI.

## Screenshots

TgWsProxy on Android 16, shown in Russian and in dark mode. The proxy was stopped and no checks were run. Click a screenshot to open it at full size.

<p align="center">
  <a href="docs/assets/screenshots/regstar/regstar-home.png"><img src="docs/assets/screenshots/regstar/regstar-home.png" width="210" alt="Home screen with proxy status and bottom actions"></a>
  <a href="docs/assets/screenshots/regstar/regstar-app-settings.png"><img src="docs/assets/screenshots/regstar/regstar-app-settings.png" width="210" alt="App settings with Appearance expanded"></a>
  <a href="docs/assets/screenshots/regstar/regstar-cloudflare.png"><img src="docs/assets/screenshots/regstar/regstar-cloudflare.png" width="210" alt="Cloudflare overview: CF domains, Worker and WARP"></a>
  <br>
  <a href="docs/assets/screenshots/regstar/regstar-warp.png"><img src="docs/assets/screenshots/regstar/regstar-warp.png" width="210" alt="Empty WARP profile list with import and create actions"></a>
  <a href="docs/assets/screenshots/regstar/regstar-diagnostics.png"><img src="docs/assets/screenshots/regstar/regstar-diagnostics.png" width="210" alt="Route diagnostics with individual checks and a fixed bottom action"></a>
  <a href="docs/assets/screenshots/regstar/regstar-logs.png"><img src="docs/assets/screenshots/regstar/regstar-logs.png" width="210" alt="Diagnostics and logging settings without log records"></a>
</p>

<details>
<summary>More screenshots: settings, connection, and Worker</summary>

<p align="center">
  <a href="docs/assets/screenshots/regstar/regstar-settings.png"><img src="docs/assets/screenshots/regstar/regstar-settings.png" width="210" alt="Settings overview and sections"></a>
  <a href="docs/assets/screenshots/regstar/regstar-connection.png"><img src="docs/assets/screenshots/regstar/regstar-connection.png" width="210" alt="Proxy type, local address, and port"></a>
  <a href="docs/assets/screenshots/regstar/regstar-worker.png"><img src="docs/assets/screenshots/regstar/regstar-worker.png" width="210" alt="Worker settings without a configured domain"></a>
</p>

</details>

The buttons to start the proxy and apply its settings in Telegram are at the bottom of Home. Open diagnostics from **Settings → Diagnostics and logs → Open diagnostics screen**. CF domains, Worker settings, and WARP profiles are in **Cloudflare**.

[Screenshot index and navigation paths](docs/assets/screenshots/README.md#экраны--screens).

## Quick start

1. Download the APK for your device from [GitHub Releases](https://github.com/Regstar2/tg-ws-proxy-android/releases/latest). If you are not sure which architecture to choose, use **Universal**.
2. Open TgWsProxy.
3. Keep **MTProto Proxy** as the frontend and port `1443` unless another local service already uses it.
4. Tap **Start proxy**.
5. Tap **Apply in Telegram** and confirm the configuration in Telegram.

When Telegram cannot connect, open the built-in diagnostics and test the selected route separately.

## Requirements

### For use

- Android 8.0 or newer (`minSdk 26`);
- an APK matching your device ABI: `armeabi-v7a`, `arm64-v8a`, `x86`, `x86_64`, or Universal;
- Telegram installed;
- a network where at least one allowed route is available.

### For building

**Windows:** PowerShell, JDK 17, Android SDK/NDK, Go, Python 3, and the repository Gradle Wrapper.

**Android/Termux:** an ARM64 device, JDK 17, Go 1.25.0+, Python 3 + Pillow, Android SDK Platform 35 with ARM64/Bionic build-tools, and an NDK containing linux-aarch64 host tools. See the Termux build guide in docs/development/android-abis.md.

Desktop Linux and macOS builds are not claimed; Termux has a separate ARM64 build path.

## Installation

Check [GitHub Releases](https://github.com/Regstar2/tg-ws-proxy-android/releases) for an APK of the required version. Install a locally built debug APK through ADB:

```powershell
adb install -r app\build\outputs\apk\debug\app-universal-debug.apk
```

Android may require uninstalling the existing application when switching between debug and release signatures. Note that uninstalling may remove local application settings.

## In-app updates

Checking for a newer release is asynchronous and does not block the local proxy. When a compatible version exists, TgWsProxy may offer an optional startup prompt. **Later** postpones the prompt by 24 hours. Reminders can be disabled or re-enabled through **Settings → Updates**, which also provides manual refresh, release information and a GitHub release link.

Tapping **Download and install** in the startup prompt downloads the official APK matching `Build.SUPPORTED_ABIS` (compatible ABI-specific APK first, then Universal) without navigating to the Updates screen. Before installation, TgWsProxy verifies SHA-256, the APK signing certificate, package identity and an increased `versionCode`. If install-from-this-source permission is already granted, the **Android system installer** opens directly after verification and requires the user's confirmation. Otherwise the app opens Updates, then the Android **Install unknown apps** permission page scoped to TgWsProxy. Granting access continues with the **same verified APK**, without downloading again.

A progress/cancel notification is shown when notifications are permitted. Installation does not launch an activity while the app is in the background: return to TgWsProxy to continue. If Android kills the app process, an interrupted download does not automatically resume. On error, the [official release page](https://github.com/Regstar2/tg-ws-proxy-android/releases) remains available; unverified APKs are never installed. Installing an update may interrupt running proxy connections and is never silent.

In-place updates require a matching `applicationId` and compatible signing identity. Legacy `com.amurcanov.tgwsproxy` installations are separate packages; their settings are not migrated automatically. See the [acceptance checklist and limitations](docs/testing/issue-139-in-app-update-acceptance.md).

## Usage

### MTProto Proxy

1. Select the **MTProto Proxy** frontend.
2. Check the local address and port.
3. Configure a masking domain when needed.
4. Start the service and apply the configuration in Telegram.

Without a masking domain, the link uses a `dd<32 hex chars>` secret. With a configured domain, it uses `ee<secret><domain_hex>`.

To copy the configuration for another Telegram client on the **same device**, tap the copy icon next to the proxy address on the home screen. In MTProto mode, it copies an `https://t.me/proxy` link with the current host, port and secret, including the Fake TLS domain when configured. This is the same link produced by **Settings → Connection → Copy link**. Open it in a client that supports proxy links; choose your client in the **Apply in …** button. To start from the home screen, add a [widget for that client](docs/testing/telegram-home-widget.md).

**Do not publish the copied MTProto link:** it contains the proxy secret. The local address `127.0.0.1` is accessible only from the device running TgWsProxy.

### WARP / AmneziaWG

Under **Settings → Route editor → WARP / AmneziaWG**, you can create a Consumer WARP profile automatically or import an existing `.conf`. Automatically created profiles pass structural validation, bounded autotuning, and full-duplex network validation before they are persisted. At most one profile is selected at a time.

The `awg_warp` route is used only for connections that Telegram sends to the local proxy frontend. It does not create a system VPN or intercept traffic from other applications.

### SOCKS5 compatibility mode

In SOCKS5 mode, the home-screen copy icon produces a link such as `https://t.me/socks?server=127.0.0.1&port=1443`, using the current application port. If the Telegram client does not handle this link, configure the connection manually:

```text
Host: 127.0.0.1
Port: 1443
Username: empty
Password: empty
```

When the port is changed in the application, use the same value in Telegram. The SOCKS5 link does not contain an MTProto secret.

## Operating modes

### Local frontends

| Frontend | Purpose | Limitation |
|---|---|---|
| MTProto Proxy | Primary mode applied through an MTProto proxy link | Uses the application's local port only |
| SOCKS5 / WebSocket | Compatibility with Telegram's SOCKS5 configuration | Copyable link, or manual host and port entry when the client does not support links |

### Routes

| Route kind | Purpose | Limitation |
|---|---|---|
| `cf_proxy_ws` | WebSocket through Cloudflare Proxy domains: `kws{dc}.<domain>/apiws` | Availability depends on external domains and the network |
| `direct_ws` | Direct WebSocket to `kws{dc}.web.telegram.org` | May be blocked or unstable on some networks |
| `cf_worker_ws` | Traffic through a Cloudflare Worker | Requires separate Worker configuration |
| `awg_warp` | Telegram TCP through a userspace AmneziaWG/WARP tunnel | Requires a selected valid WARP/AWG profile; provisioning depends on the external Consumer WARP API |
| `tcp_fallback` | Direct TCP to a Telegram data-center IP on port `443` | This is not a WebSocket route |

WebSocket is a transport. The interface and diagnostics identify the actual path with a separate `route kind`.

## Configuration

Defaults for **new or reset profiles** starting with `1.11.7` (previously saved user policies are not replaced):

| Setting | Value |
|---|---|
| Local address | `127.0.0.1` |
| Local port | `1443` |
| Frontend | MTProto Proxy |
| Mobile data | `cf_proxy_ws` only, without fallback |
| Wi-Fi | `cf_proxy_ws` only, no fallback |
| Unknown network | `cf_proxy_ws` only, without fallback |
| Runtime log collection | disabled |
| Persistent file logs | disabled |

`awg_warp` is not added to the default route policy automatically; the user explicitly configures and selects a WARP/AWG profile.

Migration retains saved Wi-Fi/mobile route permissions and, when possible, the previously preferred route. The ordered list persists both visible positions and the enabled chain. A previous no-fallback policy must not gain additional enabled routes. Save important settings before changing the configuration.

> [!WARNING]
> Enable masking-domain passthrough only for a trusted domain. The application will create real outbound connections to the configured host.

## Architecture

```text
Telegram
   │
   ▼
local MTProto Proxy or SOCKS5 frontend
   │
   ▼
Android ProxyService (foreground service)
   │
   ▼
Go runtime: libtgwsproxy.so
   │
   ├── cf_proxy_ws
   ├── direct_ws
   ├── cf_worker_ws
   ├── awg_warp
   └── tcp_fallback
```

The Android layer uses Kotlin and Jetpack Compose. The native runtime is located in `native/tgwsproxy/`, is built as `libtgwsproxy.so`, and connects to the Android application through a JNA/CGO bridge. `awg_warp` uses a userspace netstack plus `amneziawg-go`; no system TUN/VPN is created.

Detailed design: [docs/architecture/architecture.md](docs/architecture/architecture.md).

## Security

Native TLS now validates the upstream CA chain and hostname (PR #167). In v1.11.10, CF Proxy defaults to WS/80 **without TLS encryption or server authentication** when no preference is saved. Turn off “CF Proxy without TLS” to use verified WSS/443. Explicitly saved choices are preserved. Android CA acceptance remains pending (#158).

- MTProto secrets, query parameters, and sensitive addresses are masked in the interface, diagnostic reports, and logs where the implementation supports it.
- The WARP/AWG private key is generated/stored locally in app-private storage and is not sent to the Consumer WARP API; only the public key and required registration metadata are sent externally.
- Cloudflare Worker URLs, proxy secrets, keystores, and signing variables must not be published in issues, logs, or commits.
- Release signing uses local environment variables; the keystore is excluded from Git.
- Feedback does not automatically attach runtime logs, proxy credentials, Telegram data, IP addresses, or secrets.
- In-app updates download only official release APKs compatible with the device ABI and verify SHA-256, APK signer, package identity and version code before invoking Android's installer. The main upgrade to `1.11.7 (63)` was confirmed on Xiaomi; remaining cases and constraints are recorded in the [#139 acceptance checklist](docs/testing/issue-139-in-app-update-acceptance.md).
- A masking domain changes the Fake TLS handshake shape but does not turn the application into a VPN.

Review every diagnostic report manually before publishing it.

## Privacy

TgWsProxy processes connections that Telegram sends to the local proxy frontend. The application does not create a system VPN tunnel or intercept traffic from other applications.

Depending on the route policy, traffic goes directly to Telegram, through Cloudflare Proxy, a Cloudflare Worker, the selected userspace AWG/WARP profile, or a configured SOCKS5 proxy. Runtime collection and persistent file logging are disabled by default and must be enabled manually for diagnostics.

## Troubleshooting

Built-in diagnostics show:

- configured, selected, and actually active routes;
- DNS, TCP, TLS, HTTP, and WebSocket probe results;
- Cloudflare Proxy and Worker state;
- WARP/AWG profile state, handshake, and support-safe tunnel/application counters;
- Fake TLS statistics;
- recent errors and fallback reasons;
- an exportable diagnostic report.

The runtime uses the `TgWsProxy` logcat tag. Diagnostic probes should not change the active route policy.

## Routes (available since v1.11.7)

### Custom SOCKS5 proxies

Under **Settings → Route editor → Custom proxy**, add one or more SOCKS5 proxies (name, IP address or hostname, port). Turn on **Use a username and password** if your provider requires credentials. **Show in Routes** exposes an individual route; hiding it retains the configuration and previous position but excludes it from routing. Under **Settings → Routes**, enable the desired routes and set the order for Wi-Fi or mobile data. For example: custom SOCKS5 → Cloudflare Proxy. A failed SOCKS5 CONNECT can advance only to the next enabled route; a strict single-route policy has no hidden fallback. Each SOCKS5 endpoint is attempted separately, not chained. The custom route transports Telegram TCP through that SOCKS5 proxy; the existing WebSocket routes retain their own connection paths. An authenticated endpoint never retries without authentication. SOCKS5 sends these credentials unencrypted; use a trusted connection.

Under **Settings → Routes**, Wi-Fi and mobile data have independent policies. The five built-in routes and visible custom SOCKS5 proxies appear in **one reorderable list**, including disabled routes. Enabling or disabling a route does not move its row. Arrows and drag gestures reorder both active and inactive entries; enabled routes are attempted **in visible top-to-bottom order** by the MTProto frontend. With one enabled route, there is no implicit fallback.

Policy changes save immediately and apply to new MTProto sessions without intentionally interrupting existing ones. New or reset profiles enable Cloudflare Proxy only; AWG/WARP and Worker require their respective configurations.

The status and notification report the **last confirmed outbound MTProto backend**, not merely the highest-priority requested route. For example, successful TCP → AWG fallback is shown as AWG. Traffic speed is calculated from live relayed byte counters. The notification's **Last outbound connection setup** value measures connection establishment time, **not network ping/RTT**. Periodic speeds are sampled and notification publications are throttled.

The screenshots show the interface layout, not a connectivity test. Device/release-APK acceptance is still required: [Issue #135 acceptance](docs/testing/issue-135-rebuild-acceptance.md).

## Build

Current toolchain:

| Component | Version or value |
|---|---|
| Android Gradle Plugin | `8.2.2` |
| Gradle Wrapper | `8.2.1` |
| Kotlin | `1.9.22` |
| compileSdk / targetSdk | `35` / `35` |
| minSdk | `26` |
| ABI | `armeabi-v7a`, `arm64-v8a`, `x86`, `x86_64`; Universal |

Build a debug APK:

```powershell
.\gradlew.bat assembleDebug
```

Gradle builds both native ABIs and generates icons through `preBuild`. Outputs include `app-armeabi-v7a-debug.apk`, `app-arm64-v8a-debug.apk` and Universal:

```text
app\build\outputs\apk\debug\app-universal-debug.apk
```

Build directly on Android/Termux (ARM64):

    bash scripts/build-termux.sh

The script builds ARMv7, ARM64 and Universal Debug APKs, audits their ELF payloads, and copies the APKs plus SHA-256 sidecars to artifacts/termux/. It does not use the release keystore and does not change the Windows workflow.

Build and copy the APK to the local `artifacts/` directory:

```powershell
.\scripts\build-apk.ps1 -Configuration Debug
```

For in-place device testing over an official installation, use the **original release certificate** in the local gitignored release-signing.env:

```powershell
.\scripts\build-signed-worker-smoke.ps1 -Install
```

This is a release-signed **Debug** build, not a public Release APK. Never uninstall to bypass a signature mismatch.

Build the final signed release only when the local keystore is configured:

```powershell
.\scripts\release.ps1 -Version v1.11.12
```

The script verifies that the tag matches `versionName`, verifies the APK signature, and produces five APKs (ARMv7, ARM64, x86, x86_64, and Universal) with separate SHA-256 files in `dist/`. All variants retain the same `versionCode`.

See [ABI build and safe testing instructions](docs/development/android-abis.md) and [Issue #162 results](docs/testing/issue-162-armv7-results.md).

Build the Go runtime separately:

```powershell
.\scripts\build-native-android.ps1
```

## Testing

Single project CI entry point:

```powershell
.\scripts\ci.ps1
```

It covers Go module verification, native Go tests, Android unit tests, debug APK assembly, and packaged-resource auditing. The release-candidate source also runs the final release audit from CI.

Before publishing v1.11.10, verify signed APKs for all three variants, Android TLS CA roots and real WSS/Worker transport, in-place update from v1.11.9, notification reconnect and Telegram media. WS/80 is enabled by default for unset preferences and is plaintext and unauthenticated. [GO/NO-GO](docs/releases/RELEASE_CHECKLIST.md).

Current checklist: [docs/testing/README.md](docs/testing/README.md).

## Documentation

| Task | Document |
|---|---|
| Architecture and data flow | [docs/architecture/architecture.md](docs/architecture/architecture.md) |
| Cloudflare Proxy domain pool | [docs/architecture/CF_DOMAIN_POOL.md](docs/architecture/CF_DOMAIN_POOL.md) |
| Cloudflare Worker setup | [docs/cloudflare-worker.md](docs/cloudflare-worker.md) |
| Repository structure | [docs/development/repository-structure.md](docs/development/repository-structure.md) |
| Manual testing | [docs/testing/README.md](docs/testing/README.md) |
| Release preparation | [docs/releases/release.md](docs/releases/release.md) |
| `1.11.10` candidate notes | [docs/releases/v1.11.10_EN.md](docs/releases/v1.11.10_EN.md) · [Russian](docs/releases/v1.11.10.md) |
| `1.10.13` final audit | [docs/releases/v1.10.13-final-audit.md](docs/releases/v1.10.13-final-audit.md) |
| Change history | [CHANGELOG.md](CHANGELOG.md) |

## Contributing

TgWsProxy Android welcomes contributions from developers and users. You can help by suggesting a feature, reporting a bug, improving the code, testing the app, or improving the documentation.

Share suggestions and feedback in [Issues](https://github.com/Regstar2/tg-ws-proxy-android/issues) and submit changes through [Pull Requests](https://github.com/Regstar2/tg-ws-proxy-android/pulls). Please discuss larger changes first.

You’re welcome to use AI tools when contributing.

Thank you to everyone who helps improve TgWsProxy Android!

## Credits

- [Flowseal/tg-ws-proxy](https://github.com/Flowseal/tg-ws-proxy) — upstream runtime and the main WebSocket routing concept;
- [amurcanov/tg-ws-proxy-android](https://github.com/amurcanov/tg-ws-proxy-android) — the Android wrapper this branch started from;
- [Regstar2/tg-ws-proxy-android](https://github.com/Regstar2/tg-ws-proxy-android) — the current Android implementation and ongoing development.

AI tools were used for selected parts of the code, tests, and documentation. The resulting changes are checked by tests and the release audit; manual device acceptance remains a required final step.

## Home screen widgets

Open **Settings → App → Widgets**. **Start / stop only** controls the proxy without opening Telegram. **Start and apply / stop** starts the proxy and opens your chosen client; tapping it again stops the proxy. You can pin multiple widgets for the same client and give each its own label. [Widget guide](docs/testing/telegram-home-widget.md).

## Android Quick Settings

Open the Android Quick Settings panel, tap **Edit**, and add **TgWsProxy**. The app does not change pinned tiles. After verifying the new tile, you can remove **TgWsProxy (legacy tile)** in the same editor. Tapping the tile starts or stops the local proxy service; it does not configure Telegram or provide a system-wide VPN.

As of **v1.11.5**, every tile start rebuilds the runtime from **current saved settings and the active network**. Changing Wi-Fi ↔ mobile data or the route no longer requires another in-app start when the new settings are valid. Initial setup still requires one successful in-app proxy start; invalid current settings are rejected without falling back to an old runtime. The tile shows “Connecting” during preparation and only becomes ACTIVE once the frontend is truly RUNNING. You can request a stop while it is reconnecting; extra taps do not duplicate an accepted command. Tile layout and update timing depend on Android/OEM SystemUI.

## Limitations

- tile appearance depends on Android System UI; the tile does not indicate whether Telegram is connected;
- the application is a Telegram proxy, not a system-wide VPN;
- route availability depends on the network and external infrastructure;
- Consumer WARP provisioning depends on an external API; a fresh install may require the Worker bootstrap when direct registration is unavailable;
- `awg_warp` compatibility depends on the Android device, network, and WARP availability; the current release candidate requires a device smoke test before the stable tag;
- Worker Pool remains slower than direct connectivity and is not intended for the primary use case;
- port `1443` must be changed when another local service already uses it;
- the native build script targets Windows; Linux and macOS support is not confirmed;
- masking-domain passthrough creates connections to the configured domain;
- an APK is not guaranteed to be available for every version in GitHub Releases.

## License

The project is distributed under the [GNU General Public License v3.0](LICENSE).
