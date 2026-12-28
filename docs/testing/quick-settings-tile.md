# Android Quick Settings tile smoke test — issue #109

## Environment

Use an Android 8+ arm64-v8a device or emulator with the debug APK. Record Android version, OEM skin, network type, and APK commit. CI JVM tests do not validate SystemUI integration.

## Acceptance steps

1. Install APK, edit Quick Settings, manually add TgWsProxy. Verify readable localized label and monochrome icon.
2. Clear app data, then tap the tile. Expected: no Activity opens, no proxy starts and the tile stays inactive with a setup label. Configure the app manually for first use.
3. Configure MTProto or SOCKS5 in MainActivity and start once. Wait for a confirmed `RUNNING` status. Close Activity. Tap tile to stop; verify tile inactive and foreground notification removed.
4. Tap again to start. The tile should promptly display a transitioning subtitle while the current configuration is rebuilt off the main thread; it must remain INACTIVE until the frontend actually reaches RUNNING. Verify no Activity opens and a single ProxyService foreground notification appears.
5. Start/stop via MainActivity and foreground notification. Reopen Quick Settings and verify the same state.
6. Rapidly tap the tile; repeat while frontend is starting and reconnecting. Verify a single native runtime, no duplicate notifications, no stale active state.
7. After one successful app start, stop and tap the tile with unchanged settings. Then stop, switch Wi-Fi/mobile or change route policy, and tap the tile **without starting from the app again**. Expected: a new runtime is built from persisted settings and the current network; the old runtime is never reused. If the new policy is usable, the tile starts. Repeat with a changed Worker endpoint or AWG/WARP profile: the new values must be used and any invalid configuration must be rejected rather than silently falling back.
8. Test no network, frontend port conflict, and OS foreground-service denial (if reproducible). Tile must never show active for a failed start. Reopen app to inspect error.
9. Kill the app process (avoid force-stop for service tests), reopen the shade, reboot with autostart enabled and disabled, then compare tile against the real service and notification.
10. Repeat on Android 8, 13 and 14+ where available; test MIUI/HyperOS separately. Record unsupported or untested variants rather than claiming compatibility.

An invalid or missing configuration never opens MainActivity implicitly. The user can open the app separately to reconfigure.

## Upgrading the tile on Xiaomi

The new tile is **TgWsProxy**. An existing pinned **TgWsProxy (legacy tile)** is not moved, removed or reset by the app. Add the new one through Settings → App → Quick Settings tile → Add on Android 13 or later, or through Android's tile editor. The app section begins with just **Add** and **Remove**. On Android 8–12, Add shows the editor step; on Android 13 or later, it requests the system confirmation. Declining must leave the panel unchanged. Remove only shows the editor step and must not remove or disable a component. If both tiles are pinned, distinguish them by their labels, not their identical icons. Keep the legacy tile until the new one has been verified; removing it afterwards is optional and manual.

For upgrade acceptance, start with the legacy tile already pinned and the proxy configured, update in place with matching package and signer, verify the existing pin and settings, then add the new component. In the logs compare `component=ProxyQuickSettingsTileV2Service` with `component=ProxyQuickSettingsTileService`: the legacy component's missing Tile must not suppress the new component's updates. Verify the new tile visually after starting from both the app and the shade, reopening the shade, and stopping. A log submission alone is not evidence that Xiaomi painted the tile.

## Xiaomi callback and external-state regression

The tile uses Android's [active listening mode](https://developer.android.com/develop/ui/views/quicksettings-tiles#select-a-listening-mode). The app requests a SystemUI update when the live service state changes, even with the shade closed, and reads live state whenever SystemUI starts listening. A bounded retry covers an unavailable Tile object without changing the proxy. The tile is highlighted only when the runtime reports RUNNING and the service confirms it is running, including the brief interval before an in-progress stop has actually completed. A real tap can still start or stop in a stable state when SystemUI provides no `Tile` object; a known stale color or an in-progress command cannot invert the action. The service rebuilds the network/route configuration after accepting the tile request; losing the visible tile or reopening the shade does not cancel or duplicate that request. A request that Android has not delivered within ten seconds becomes retryable; if it is eventually delivered, it does not change the proxy. This deadline does not apply once the service accepts the request.

1. With a configured test installation, start and stop by tapping its tile. Repeat with the app activity hidden. Confirm the notification and actual local listener, not only color.
2. Start and stop from MainActivity (or the launcher widget). Open the shade anew each time, and repeat with the shade visible using an independent control. Expect tile ACTIVE only while the service is RUNNING, then INACTIVE after STOP.
3. Double-tap during a deliberately slow start and close/reopen the shade before completion. Verify a single `TILE_START_REQUESTED`, no automatic STOP, and no ACTIVE tile before native readiness. Repeat for stop.
4. Trigger an in-use port or invalid settings. The tile must not become ACTIVE. Fix the setting and verify a single new tap can retry. Keep network credentials and runtime snapshots out of diagnostic logs.

## Diagnosing an inactive tile

After pressing the tile, a short message explains whether initial setup is required, current settings are invalid, or starting failed. A successful in-app start is required **only for initial setup**, including compatible upgrade installations. Later tile starts always rebuild from persisted preferences and the current network; v1/v2 signatures are not used to reject valid changes. On a supported device, capture only the safe tile log tag:

```powershell
adb logcat -c
# Tap the TgWsProxy Quick Settings tile, then run:
adb logcat -d -v threadtime -s ProxyQuickSettingsTile:V ProxyTileStartPolicy:V ProxyTileTiming:V '*:S'
```

`TILE_START_REJECTED reason=SETUP_REQUIRED`: no previously successful app start, or the new runtime could not be built safely from current settings.
`FRONTEND_INVALID`: the current MTProto/frontend configuration is not valid.
`VALIDATION_FAILED`: storage or fresh config construction threw an exception. `TILE_VALIDATION_FAILED` includes **exception class only**.
Changed network, route policy, Worker endpoints or AWG profiles do **not** cause signature-based rejection. A valid updated configuration must be started; invalid/missing settings must never fall back to `last_runtime_ips`.
The tile should show a transitioning subtitle promptly on tap, without claiming an ACTIVE state until the service reports RUNNING. `TILE_START_PREPARED elapsed_ms=...` reports time spent preparing the fresh config on the proxy service command thread. `FG_NOTIFICATION_SUBMITTED` on the safe `ProxyTileTiming` tag means Android accepted `startForeground()`, **not** that SystemUI has displayed the notification yet.

`TILE_START_REQUESTED` and `TILE_STOP_REQUESTED` indicate dispatch to the existing `ProxyService`, not successful completion. Confirm the foreground notification and real tile state. `TILE_COMMAND_REJECTED` indicates an Android service start failure.
`TILE_LISTENING_REQUEST` records a request for SystemUI to bind the tile. `TILE_BIND` records whether Android supplied a tile object during binding. `TILE_PUBLISH_ATTEMPT` gives the Android state requested (2 = active, 1 = inactive, 0 = unavailable). `TILE_PUBLISH_NO_TILE` means SystemUI did not provide an object. `TILE_PUBLISH_SUBMITTED` means the app called the framework's update method; it does not prove that the OEM shade showed the highlight. Confirm the tile visually in the shade.

No proxy tokens, network profile identifiers, secrets, IPs, Worker URLs or hostnames are logged by the tile.

## Build and JVM tests

```powershell
.\gradlew.bat :app:testDebugUnitTest :app:assembleDebug
```

The native preBuild task runs on the repository's supported Windows toolchain. Do not merge on an unknown/failed CI or device acceptance gate.

## v1.11.5 / Issue #122 regression acceptance

Keep the original #121 report intact. Confirm Android 16 (ideally Realme GT Neo 6) **on a build with the same signing certificate as the installed 1.11.4 APK**, so the upgrade preserves data. Do not uninstall the app or clear data for the upgrade test. If signing certificates differ, stop: a fresh debug install is not equivalent to the upgrade scenario.

Record only model, Android API, network type (Wi-Fi/mobile/unknown), frontend (MTProto/SOCKS5), enabled route **kind**, whether this is an upgrade/fresh install, and the observed outcome. Do not record network IDs, server addresses, secrets, fingerprints, profiles or raw runtime settings.

1. Confirm version 1.11.4 (60), if available: proxy successfully starts from the app, then stops; observe whether short tile tap is rejected and capture the safe tile tags. This step is `NOT_RUN` if the old signed APK is unavailable.
2. Install the candidate **over 1.11.4 with app data preserved**. Start via MainActivity, wait for actual `RUNNING`, then stop. Close only the Activity. With the network and settings unchanged, short-tap tile. Expect `TILE_START_REQUESTED`, one foreground notification, actual `RUNNING`, and ACTIVE tile. Tap again and expect STOPPED, notification gone and INACTIVE tile. Repeat after recreating the app process (without Android force-stop).
3. Repeat on SOCKS5 if configured, and if possible on a second Android version/device. For fresh install, do not trust default MTProto before a successful in-app start.
4. Freshness: after a successful start and stop, switch network Wi-Fi↔mobile or edit the route policy, Worker endpoint/selection or AWG profile. Do **not** start from the app again; tap the tile. Expect `TILE_START_REQUESTED` and an actual RUNNING service when the modified settings are usable. Verify the new network and route are selected via the application's diagnostics (do not export sensitive tokens). MTProto valid port/secret changes must likewise use the new values. A stale runtime must never be reused.
5. Negative cases: before first successful setup, or with invalid current port, empty runtime/DC settings, invalid MTProto secret or inaccessible AWG profile, tap the tile. Expect a safe `SETUP_REQUIRED`, `FRONTEND_INVALID` or runtime error and no successful start with the older snapshot.
6. Tap rapidly and during STARTING/RECONNECTING, and trigger an intentional frontend error where safe. Expect a single native runtime, no duplicate service notification, and never ACTIVE while the runtime is not RUNNING.
7. Test foreground notification controls and MTProto start directly from the app for regressions. Long press is issue #114, not a completion criterion for #122.

The available JVM tests do **not** prove Android 16 SystemUI integration. Leave #122 open until device acceptance is confirmed. Safe collection tags: `ProxyQuickSettingsTile` and `ProxyTileStartPolicy`; review and redact exported artifacts before external sharing.

## v1.11.8 / Issue #146 — visual state and tap consistency

This regression requires **Xiaomi / Android 14 (MIUI or HyperOS)** device acceptance. JVM checks cover the state/command decision, not the state actually painted by SystemUI. Record device model, Android build, APK commit, and whether Wi-Fi or mobile data was used. Do not attach private proxy settings or raw network diagnostics.

The tile now derives its color and tap command from the same `serviceStatus + isRunning` snapshot. `RUNNING + true` is ACTIVE and can dispatch STOP. `STOPPED + false` and `ERROR + false` are INACTIVE and can try START. Starting or an unexplained status/running mismatch is UNAVAILABLE and cannot dispatch either command. A pending stop keeps the tile ACTIVE while the service still reports RUNNING, but cannot dispatch a second command. Build 76 treats the known RECONNECTING lifecycle state separately (see below). An Android tile state that does not match the latest snapshot is refreshed instead of executing a stale tap. Before dispatching an asynchronously prepared START, the tile checks the current runtime snapshot again.

1. Start a valid MTProto frontend in MainActivity. Confirm RUNNING and local listener; open the Quick Settings shade. Expect an active tile. Close and reopen the shade; expect the same state.
2. Tap the active tile once. Confirm `TILE_STOP_REQUESTED`, frontend STOPPED, notification removed, and tile INACTIVE. Reopen the shade; the tile must not remain blue.
3. Tap the inactive tile once with the valid saved config. Confirm `TILE_START_REQUESTED`, exactly one foreground runtime, and ACTIVE only after RUNNING. Reopen the shade and verify.
4. Repeat start and stop through MainActivity and the foreground notification (when available). Check the shade after each transition and after recreating MainActivity. The visual state and tap direction must agree with the actual frontend.
5. During STARTING or delayed updates, tap repeatedly and switch the shade open/closed. No contradictory STOP, duplicate native runtime, or prematurely ACTIVE tile is acceptable. A temporarily unavailable tile is expected. For RECONNECTING on build 76, see the cancellation test below.
6. Switch Wi-Fi/mobile, recover from background, and recreate the app process without force-stop. Repeat. If possible, test a failed start and verify `ERROR + false` remains non-active and can be retried safely.
7. Capture the redacted tile-only log and note each observed tile color, click result, `serviceStatus`, and `isRunning`. The log records `TILE_PUBLISH_ATTEMPT`, `TILE_PUBLISH_SUBMITTED`, `TILE_TAP`, `TILE_CLICK_IGNORED`, and requested START/STOP. Requests are not proof that the native frontend reached RUNNING/STOPPED.

```powershell
adb logcat -c
# Perform the shade/tap scenarios on the device.
adb logcat -d -v threadtime -s ProxyQuickSettingsTile:V ProxyTileStartPolicy:V ProxyTileTiming:V '*:S'
```

**Acceptance record:** mark Xiaomi/Android 14 device smoke PASS/FAIL/NOT_RUN, note actual SystemUI behavior, and compare it against service runtime state. Keep the PR unmerged while this required device gate is NOT_RUN.

## Build 76 — cancelling a reconnect and preserving confirmed state

1. Verify the QS tile belongs to the package under test, especially if release and preview are installed side by side. Do not remove the other copy or its data.
2. While the service is genuinely reconnecting, the tile must not be colored active. Its subtitle describes the reconnect; **one tap requests STOP**, even during the interval when the old listener is already stopped. A queued STOP is not proof of completion; allow the native operation to return, verify actual STOPPED and removal of the persistent notification. In-flight start/stop taps must not enqueue duplicates.
3. Without cancelling, promptly completing a reconnect must switch back to ACTIVE only after the frontend is confirmed RUNNING. Metrics sampled before the command must not restore a stale RECONNECTING state or revert STOPPED/ERROR. A stale cancellation tap must not start a stopped service.
4. Distinguish the foreground notification's text from the QS tile. In build 75 the Russian labels for reconnect were “Переподключение…” (notification) and “Переключение…” (QS transition). An existing foreground service or bound tile alone does not establish that the TCP listener is ready or that a tap took effect.
