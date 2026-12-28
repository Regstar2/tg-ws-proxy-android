# Changelog

All notable user-facing changes are listed here. Detailed notes for older releases: [docs/releases/](docs/releases/).

## 1.11.12 (unreleased)

[Что нового](docs/releases/v1.11.12.md) · [What's new](docs/releases/v1.11.12_EN.md)

- Виджеты 1×1 переключают локальный прокси или запускают и открывают выбранный клиент. Режим, клиент и подпись сохраняются отдельно для каждого виджета.
- Свои SOCKS5-серверы можно расположить в разном порядке для Wi-Fi и мобильной сети. Доступна авторизация по логину и паролю.
- Плитка в шторке отражает состояние локального сервиса. Добавление и удаление доступны в редакторе Android; ранее закреплённые плитки не удаляются.

## 1.11.11 ([GitHub Release](https://github.com/Regstar2/tg-ws-proxy-android/releases/tag/v1.11.11))

[Заметки RU](docs/releases/v1.11.11.md) · [English notes](docs/releases/v1.11.11_EN.md)

### Изменения

- Обновлены интерфейс и иконка Android. Статус подключения виден на главном экране, а основные кнопки закреплены снизу. Настройки, маршруты, WARP, диагностика и журнал переразложены. [Галерея](docs/assets/screenshots/README.md)
- Android может восстановить ранее запущенный прокси после системного завершения процесса. При смене сети сервис обновляет конфигурацию. После явной остановки прокси не должен запускаться сам.
- При погашенном экране и простое приложение реже собирает метрики. Блокировка бодрствования нужна только на время запуска. Снижение разряда и работа Telegram после длительного простоя пока не подтверждены.
- Исправлены быстрый перезапуск SOCKS5, ожидание соединения после закрытия локального клиента MTProto и лишние фоновые попытки Worker. Обновлятор сохраняет предыдущий проверенный APK при сбое новой загрузки.
- Добавлены сборки x86 и x86_64, исправлена упаковка нативных библиотек для страниц 16 КиБ, расширена проверка настроек AmneziaWG 3.1. Приёмка на реальных устройствах с Android 17 ещё нужна.

### Changes

- Redesigned the Android interface and launcher icon. Connection status is visible on Home and the main buttons stay at the bottom. Settings, routes, WARP, diagnostics and logs have been reorganized. [Gallery](docs/assets/screenshots/README.md)
- Android can restore a previously running proxy after the system ends its process. The service refreshes its configuration when the network changes. An explicit stop should leave the proxy stopped.
- The app polls metrics less often when the screen is off and the proxy is idle. The wake lock is limited to startup. Battery drain and Telegram after a long idle period have not been verified.
- Fixed rapid SOCKS5 restart, pending connections after a local MTProto client closes, and unnecessary Worker pool retries. The updater keeps a previously verified APK when a new download fails.
- Added x86 and x86_64 builds, fixed native library packaging for 16 KiB pages, and extended AmneziaWG 3.1 configuration validation. Physical Android 17 acceptance is still pending.

## 1.11.10 — подготовка релиза

- Исправлено переподключение MTProto из уведомления: существующий TCP listener освобождается перед повторным запуском (PR #165). Подтверждено владельцем на Android; автоматического SystemUI-теста нет.
- Главная кнопка копирует Telegram-ссылку с актуальными MTProto secret/Fake TLS или SOCKS5 параметрами, как в настройках (PR #166). CI и Android clipboard smoke подтверждены владельцем.
- Native WSS/HTTPS/uTLS подключение проверяет сертификат и hostname, ошибка верификации не ведёт к ослабленному TLS fallback (PR #167, первая часть #158). Реальные Android CA и все transport-пути ещё требуют итогового smoke.
- В 1.11.10 CF Proxy без TLS (WS/80) включён по умолчанию при отсутствии сохранённого выбора (PR #169). Явно выбранный WSS/443 не перезаписывается; отключение переключателя включает TLS/443. WS/80 не шифрует внешний участок и не проверяет сервер. На Xiaomi отдельной ветки: Wi-Fi 12/12, mobile 7/12; пять мобильных timeout.
- Подготовлены ARMv7, ARM64 и Universal APK, ABI-aware updater и выпуск трёх подписанных APK с тремя SHA-256 (PR #170, #162). Native/JNA работал на Xiaomi; ARM translation на x86-эмуляторах завершалась сбоями.
- Version metadata 1.11.10 / 66 и документация подготовлены, но финальная подписанная сборка и exact-tag CI не проверены.

## 1.11.9

- Для Cloudflare Proxy разделены TLS SNI и HTTP WebSocket Host: TLS использует базовый домен, а Host сохраняет `kwsN.<domain>` для выбора DC и путь `/apiws`. Изменение применяется к MTProto, SOCKS5 и встроенной диагностике; Direct WS и Cloudflare Worker не затронуты (#156, PR #157). Работоспособность подтверждена владельцем на Android в одной тестовой среде; совместимость со всеми операторами не заявляется.

## 1.11.8 — 2026-11-12
- При попытке запуска на занятом локальном порту приложение показывает короткое сообщение о занятом порту и совет изменить настройки; для SOCKS5 добавлена проверка доступности порта до вызова native runtime (#148).
- Плитка Quick Settings использует согласованное состояние локального frontend для цвета и действий: при расхождении `isRunning` и `serviceStatus` она временно недоступна и не посылает ошибочный STOP; при запуске/остановке учитываются переходные состояния и задержанные события (#146). Проверка SystemUI Xiaomi/Android 14 остаётся частью приёмки.
- Кнопка «Скачать и установить» в стартовом popup теперь запускает проверяемую загрузку без перехода на экран «Обновления». При наличии разрешения системный установщик открывается напрямую; при отсутствии разрешения или ошибке используется экран обновлений. Добавлены уведомление о загрузке/готовности, отмена через уведомление и безопасное продолжение при возвращении из фонового режима (#139).
- При первом обновлении TgWsProxy самостоятельно открывает системную настройку разрешения установки из этого источника после подтверждения установки APK. После выдачи разрешения продолжается установка уже проверенного файла; отказ не вызывает циклического открытия настроек (#139).
- Исправлены повторные проверки GitHub Releases при открытии экрана обновлений и каждом перезапуске приложения: результат стартовой проверки сохраняется на 6 часов, ошибка связи — с повтором не чаще раза в 5 минут. Ручная проверка всегда выполняет новый запрос (#139).
- Подписанная debug-сборка `1.11.7-debug` больше не предлагает установленный релиз `v1.11.7` с тем же номером версии; новое предложение появляется только при наличии более новой версии. Для стартового popup добавлен отдельный UI-тест (#139).
- В экран «Обновления» добавлен компактный интерфейс v6: закреплённая нижняя кнопка, раскрываемое «Что нового», ссылка на официальный релиз и переключатель напоминаний. При запуске приложение может предложить новую версию; «Позже» откладывает предложение на 24 часа, уведомления можно отключить (#139).
- Добавлена потоковая загрузка официального ARM64 APK в приватный кэш, проверка SHA-256 и сертификата подписи, packageName, versionCode и совместимости Android. Установка передаётся системному Android Package Installer после согласия пользователя. Устройство Xiaomi проверено владельцем в рамках подготовки релиза; подробные логи отдельных сценариев не предоставлены.

## 1.11.7
- В «Настройки → Маршруты» введён единый переставляемый список всех пяти маршрутов. Включённые пути используются в заданном пользователем порядке; отключённые можно перемещать, не включая их. Wi-Fi и мобильная сеть настраиваются независимо; изменения применяются к новым MTProto-сессиям без кнопки «Применить» (#135, PR #137).
- Для новых и сброшенных профилей включён только Cloudflare Proxy. Существующие настройки маршрутов мигрируют в упорядоченную модель без намеренного расширения запрета fallback; единственный включённый путь остаётся строгим, без скрытого TCP/Direct (#135).
- Фактически использованный MTProto-маршрут не заменяется запрошенным: после TCP → AWG показывается подтверждённый AWG, а ошибки чужих рукопожатий и завершение старых соединений не сбрасывают последнее успешное значение. Обновление маршрута в уведомлении не ждёт обычного интервала обновления скорости (#135).
- В уведомлении MTProto добавлены счётчики скорости реальной двусторонней передачи, исправлена перестановка загрузки и отдачи. Вместо неподтверждённого ping указано время установления последнего исходящего соединения (это не RTT); скорость остаётся интервальной оценкой (#135).
- Известная нерешённая проблема: на одном устройстве зафиксированы массовые отклонения локальных Fake TLS рукопожатий; причина исследуется отдельно (#138).


## 1.11.6
- Исправлена обработка полного исчерпания пула доменов Cloudflare Proxy: при отсутствии доступных доменов повторное подключение завершается контролируемым отказом без лишних TLS-соединений. Сохраняются независимые cooldown для DC и заданная политика резервных маршрутов (#125, PR #129).
- Незавершённые DNS/TCP/TLS/WebSocket-подключения Cloudflare Proxy отменяются при остановке прокси или смене маршрута. Результаты старых попыток не смешиваются с диагностикой нового поколения маршрута (#126, PR #130).
- Изменён Android `applicationId` на `io.github.regstar2.tgwsproxy`, чтобы приложение устанавливалось отдельно от исходного `com.amurcanov.tgwsproxy`. Это новая установка, а не обновление поверх прежней версии: настройки, Worker и AWG/WARP-профили автоматически не переносятся. Название приложения `TgWsProxy` не изменено (PR #131).

## 1.11.5 - 2026-10-29
- Fixed Quick Settings tile refusing to start an already configured proxy after switching Wi-Fi/mobile data or changing the route: each tile start now rebuilds the runtime from current saved settings and the active network rather than reusing stale runtime tokens or signatures (#122, PR #123).
- Retained the initial requirement for one successful in-app start, validated the new runtime and frontend, and rejected missing or invalid configuration without falling back to an obsolete snapshot.
- Made Quick Settings more responsive: configuration preparation is performed off the SystemUI-facing main thread, the tile shows a transitional status immediately, and ACTIVE is reserved for the actual RUNNING frontend.
- Added privacy-safe tile start/foreground notification timing markers and expanded regression tests for network switching, routes, MTProto/SOCKS5 validation, and rapid taps.

## 1.11.4 - 2026-10-25
- Fixed Android Quick Settings long-press routing toward MainActivity and return to its main screen, without toggling the proxy; physical Xiaomi/HyperOS long-press behavior still needs device verification (#114, PR #116).
- Reduced redundant foreground notification updates: unchanged presentations are suppressed, periodic changes are throttled, and a stable timestamp is retained per foreground session. Xiaomi/Android 14 notification ordering with competing VPN speed notifications was verified (#115, PR #117).
- Fixed onboarding opt-out: "Don't show again" persists after Skip, Done, Back and outside dismissal. Users may reopen the guide via Help, and the existing preference is preserved (#118, PR #119).

## 1.11.3 - 2026-10-22
- Added an Android Quick Settings tile for starting and stopping the existing local TgWsProxy service without opening the main app (Android 8.0+), with a simplified monochrome icon and RU/EN status messages.
- The tile reflects actual service state and never reports ACTIVE before the proxy frontend reaches RUNNING. Rapid duplicate taps and background foreground-service launch failures are handled without spawning duplicate proxy runtimes.
- A previously successful runtime can be reused after an upgrade when the network profile, effective route policy and frontend remain valid. Missing, outdated or changed configurations stay inactive and provide a diagnostic explanation instead of silently opening the app.
- Hardened SOCKS5 frontend success reporting and added Quick Settings unit/native regression coverage and on-device diagnostic guidance.
- The tile does not change Telegram proxy settings or create a VPN. Flowseal Legacy WebSocket remains experimental; Android/HyperOS appearance and restrictions depend on the device.


## 1.11.2 - 2026-10-16
- Restored **experimental compatibility with original Flowseal Legacy WebSocket** Workers (`/apiws`) alongside the existing HTTPS Chunk Relay route. Transport is selected explicitly for single Workers and individual Worker Pool entries; previously configured Workers keep Chunk Relay by default.
- Redesigned Settings → Cloudflare → Worker Pool around a unified Worker list, transport labels, runtime/selection status, diagnostics, import, selection strategies and collapsible advanced DC/media controls.
- Fixed overlapping labels and long domains on larger display font sizes; compacted edit dialogs and improved Russian translations.
- Fixed the selection-strategy UI so changes appear immediately without reopening Worker Pool.
- Fixed false-positive Telegram Worker diagnostics: legacy WebSocket HTTP `101` no longer counts as Chunk Relay availability. Protocol-aware compatibility checks do not claim to verify bidirectional MTProto.
- **Known limitation:** Flowseal Legacy WebSocket remains unstable on networks that restrict persistent Cloudflare WebSocket connections. Telegram may fail to connect and messages/media may not load. HTTP 101 is not proof of working MTProto. Chunk Relay still depends on DO quotas and is slower than direct transport; the Worker route is not the recommended default.

## 1.11.1 - 2026-10-07
- Added an opt-in **Autostart on boot** setting that restores the existing `ProxyService` from the last saved configuration after Android finishes booting.
- Added a non-exported `BOOT_COMPLETED` receiver using the existing foreground-service notification path; the app UI is not opened automatically.
- Boot autostart validates saved frontend state, skips invalid SOCKS5 configuration, avoids duplicate runtime startup, and records privacy-safe `BOOT_*` diagnostics.
- Added unit coverage for autostart persistence, boot-start decisions, saved proxy startup configuration, and repeated boot delivery.
- Verified reboot autostart on a physical Xiaomi/HyperOS device. HyperOS requires the user to grant the app its separate background/autostart permission.

## 1.11.0 - 2026-09-19
- Promoted the userspace `awg_warp` backend to the stable channel. Telegram traffic can use AmneziaWG/WARP inside the app without Android `VpnService`, root, or a system TUN interface.
- Added in-app Consumer WARP profile creation, multi-profile storage, explicit profile selection, manual `.conf` import, profile details, deletion, and safe private-key handling.
- Automatic provisioning creates a new local WireGuard keypair and an independent Consumer WARP registration for every generated profile.
- WARP/AWG provisioning now tries an already validated saved AWG/WARP profile first (selected profile before other working profiles), then direct `api.cloudflareclient.com`, then enabled custom provisioning Workers, and finally the optional built-in provisioning Worker pool.
- Added three project-provided built-in provisioning Workers for cold-start profile generation. They are isolated from the Telegram `cf_worker_ws` Worker Pool and are never used for Telegram proxy traffic.
- Added settings to disable the built-in provisioning Worker pool and to add, validate, enable/disable, check, and delete custom HTTPS provisioning Workers.
- Provisioning Worker compatibility is verified through `service=warp-bootstrap` / `revision=warp-bootstrap-v1`; redirects, URL credentials, query strings, and arbitrary endpoint paths are rejected.
- Automatic profile validation now requires a real Telegram MTProto `req_pq_multi` → `resPQ` round-trip in addition to tunnel checks, preventing generic-WARP false positives with zero Telegram downstream.
- Bounded AWG autotuning still requires two successful full-duplex confirmations (`2/2`) before an automatically generated profile is saved.
- Saved WARP/AWG profiles can now be renamed and their `.conf` parameters edited. A changed profile returns to `Not checked` until it is validated again.
- Automatically generated profiles use numbered names such as `WARP 1`, `WARP 2`, and so on.
- The native existing-AWG bootstrap is restricted to the fixed Cloudflare Consumer API registration/activation operations and does not expose a general direct-socket or arbitrary proxy fallback.

## 1.11.0-beta.1 - 2026-09-17
- Added the `awg_warp` MTProto backend using an app-local userspace AmneziaWG/WARP stack; it does not use Android `VpnService`, root, or a system TUN interface.
- Added Settings → Cloudflare → WARP / AmneziaWG profile management with automatic Consumer WARP creation, manual `.conf` import, explicit selection, profile details, validation, and deletion.
- Consumer WARP keypairs are generated locally; private keys remain in app-private storage and are not sent to the registration service or written to support logs.
- Automatic provisioning validates the generated config, probes real bidirectional application traffic through the AWG tunnel, and saves a profile only after a candidate succeeds twice (`2/2`).
- Added bounded AWG transport autotuning across endpoint and `Jc`/`Jmin`/`Jmax`/`I1` variants instead of assuming one fixed obfuscation preset.
- Added a restricted Cloudflare Worker bootstrap path for Consumer WARP registration when direct Android TLS access to `api.cloudflareclient.com` fails; arbitrary upstream forwarding is not exposed.
- Registration rate limiting no longer triggers rapid repeated POST attempts; provisioning can reuse an already saved automatic Consumer WARP registration seed for autotuning when fresh registration is temporarily unavailable.
- Real-device acceptance on Android 14 verified automatic registration, autotune `2/2`, `actual_backend=awg_warp`, `fallback_used=false`, bidirectional MTProto traffic, and media traffic.
- Known limitation: Consumer WARP registration depends on an external, stability-sensitive API. A fresh install may require the Worker bootstrap when direct registration is unavailable; using an existing AWG/WARP tunnel for a new independent registration is tracked separately in #86.

## 1.10.14 - 2026-09-14
- MTProto Worker traffic now uses a fresh-HTTPS chunk relay instead of one long-lived `workers.dev` WebSocket while preserving the Telegram TCP session inside Cloudflare Durable Objects.
- Verified upload profile: 12 KiB chunks, sliding window 3, ordered sequence acknowledgements, bounded retries, primary/global request limits and HOL hedging for the oldest unacknowledged upload.
- Worker revision `chunk-relay-mtproto-v10` uses shared `relay-hub-v1`: multiple independent MTProto sessions share one Durable Object instance without sharing Telegram sockets, seq/ACK state, downstream queues or lifecycle state.
- `ROUND_ROBIN` assigns a stable primary Worker per opaque MTProto session id; chunks from one session stay on the same Worker while separate sessions distribute across the enabled pool.
- Durable Objects quota exhaustion is mapped to recoverable HTTP 503 responses with reset metadata; native per-domain circuit breakers skip exhausted Workers until reset and prevent reconnect storms.
- Relay failures are status-aware: terminal session loss reconnects cleanly, transient failures remain bounded-retryable and non-success HTTP responses cannot win hedge races just because the local transport call returned no error.
- Orphaned relay sessions are reaped using client activity rather than Telegram payload activity, with a 60 s timeout plus 5 s scheduling grace so healthy idle sessions remain connected while polling.
- Downstream polling adapts from 6 s to 12 s and 20 s during idle periods, then immediately returns to 6 s when payload arrives.
- Downstream TCP reads are coalesced for up to 8 ms into real responses up to 12 KiB, materially reducing request pressure and improving media throughput compared with forwarding ~4 KiB reads individually.
- A stalled HTTP 200 downstream body is bounded by a separate 2500 ms read deadline; the same ACK is retried over the fresh-request path instead of waiting for the full long-poll deadline.
- The HTTP/1.1 downstream keep-alive experiment was rejected after Android device regression and is not part of the release.
- Worker preconnect remains disabled for the MTProto Worker route, and an explicit Worker-only policy does not silently add direct/TCP fallback routes.
- PR CI includes Go race tests, Cloudflare Worker tests, Android unit tests, debug APK assembly and release-readiness checks.
- Known limitation: Worker transport remains slower than direct connectivity and still depends on Cloudflare Durable Objects quotas; it is not promoted to the default route.
