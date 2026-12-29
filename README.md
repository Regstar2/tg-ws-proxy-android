<div align="center">

<img src="icon.png" width="128" alt="Иконка приложения TgWsProxy">

# TgWsProxy Android

Локальный прокси для Telegram на Android. Поддерживает MTProto Proxy и SOCKS5.

[![Release](https://img.shields.io/github/v/release/Regstar2/tg-ws-proxy-android?style=for-the-badge)](https://github.com/Regstar2/tg-ws-proxy-android/releases/latest)
[![CI](https://img.shields.io/github/actions/workflow/status/Regstar2/tg-ws-proxy-android/trusted-ci.yml?branch=main&style=for-the-badge&label=CI)](https://github.com/Regstar2/tg-ws-proxy-android/actions/workflows/trusted-ci.yml)
[![Platform](https://img.shields.io/badge/Android-8.0%2B-3DDC84?style=for-the-badge&logo=android&logoColor=white)](#требования)
[![License](https://img.shields.io/github/license/Regstar2/tg-ws-proxy-android?style=for-the-badge&label=license)](LICENSE)

**Русский** · [English](README_EN.md)

[🌐 Страница проекта](https://regstar2.github.io/projects/tg-ws-proxy-android/ru/) · [English website](https://regstar2.github.io/projects/tg-ws-proxy-android/)

[Быстрый старт](#быстрый-старт) ·
[Документация](#документация) ·
[Релизы](https://github.com/Regstar2/tg-ws-proxy-android/releases) ·
[Обратная связь](https://github.com/Regstar2/tg-ws-proxy-android/issues)

</div>

---

## О проекте

Telegram подключается к TgWsProxy на том же телефоне. По умолчанию используется MTProto Proxy на `127.0.0.1:1443` и маршрут Cloudflare Proxy. SOCKS5 и AmneziaWG/WARP доступны как дополнительные варианты.

TgWsProxy не создаёт системный VPN и не перенаправляет трафик других приложений автоматически.

## Статус проекта

**Опубликован релиз [v1.11.12](https://github.com/Regstar2/tg-ws-proxy-android/releases/tag/v1.11.12)**. [Заметки к версии](docs/releases/v1.11.12.md) · [Последний релиз](https://github.com/Regstar2/tg-ws-proxy-android/releases/latest).
**Версия исходников:** 1.11.12 (`versionCode 68`). [Заметки к версии](docs/releases/v1.11.12.md).

В этой версии: свой исходящий SOCKS5 с необязательным логином и паролем, [два режима виджетов 1×1](docs/testing/telegram-home-widget.md) и [плитка Android](docs/testing/quick-settings-tile.md), которая показывает состояние локального прокси.

**Android application ID:** `io.github.regstar2.tgwsproxy`. Сборка устанавливается отдельно от приложения с `com.amurcanov.tgwsproxy`; настройки и данные не переносятся автоматически. Одновременно запускать оба локальных прокси на одном порту нельзя.

| Область | Статус |
|---|---|
| MTProto Proxy через `cf_proxy_ws` | Основной сценарий; вручную проверен на мобильной сети и Wi-Fi |
| `awg_warp` | Userspace AWG/WARP без `VpnService`; automatic provisioning, profile management и MTProto-aware validation реализованы |
| SOCKS5 / WebSocket frontend | Реализован как режим совместимости |
| `direct_ws` и `tcp_fallback` | Реализованы; доступность зависит от сети |
| Cloudflare Worker | Реализован как необязательный Telegram-маршрут; Consumer WARP provisioning использует отдельный управляемый bootstrap Worker pool |
| Worker Pool | Работает, но остаётся медленнее прямого соединения и не рекомендуется как основной маршрут |
| Обратная связь | Отдельный экран; GitHub Issue Forms без встроенного PAT |
| Обновления | Проверка GitHub Releases, предложение обновления при запуске, проверяемая загрузка APK и передача установки Android. Основной сценарий проверен на Xiaomi; расширенная приёмка #139 продолжается |

**Telegram Worker (v1.11.2):** доступны два явно выбираемых транспорта — HTTPS Chunk Relay (по умолчанию) и Flowseal Legacy WebSocket (`/apiws`). Legacy WebSocket — **экспериментальный режим**: некоторые провайдеры ограничивают долгоживущие WebSocket-соединения к Cloudflare, поэтому Telegram может не подключаться, а сообщения и медиа — не загружаться. Успешный WebSocket handshake не подтверждает работу MTProto на Android. Текущие пользовательские настройки продолжают использовать Chunk Relay, пока тип не выбран вручную. Инструкция: [Cloudflare Worker](docs/cloudflare-worker.md).

## Возможности

- локальный MTProto Proxy с генерацией ссылок `t.me/proxy` и `tg://proxy`;
- совместимый локальный SOCKS5 на том же настраиваемом порту и отдельный исходящий SOCKS5-маршрут;
- маршруты `cf_proxy_ws`, `direct_ws`, `cf_worker_ws`, `awg_warp` и `tcp_fallback`;
- встроенное управление WARP/AWG-профилями: automatic Consumer WARP provisioning, импорт `.conf`, редактирование имени и параметров, выбор, проверка и удаление;
- отдельные custom/built-in bootstrap Worker для создания Consumer WARP-профилей; они не добавляются в Telegram `cf_worker_ws` Worker Pool и встроенный pool можно полностью отключить;
- userspace AmneziaWG/WARP route без root, Android `VpnService` и system TUN;
- отдельные политики маршрутов для Wi-Fi, мобильной и неизвестной сети;
- Fake TLS secrets формата `dd<secret>` и `ee<secret><domain_hex>`;
- необязательный passthrough probe-соединений на указанный masking domain;
- foreground service, уведомление о состоянии, watchdog локального listener и опциональный автозапуск прокси после загрузки Android;
- диагностика маршрутов, runtime status, экспорт отчёта и настраиваемое логирование;
- отдельные экраны обратной связи и проверки обновлений;
- русский и английский интерфейс.

## Скриншоты

TgWsProxy на Android 16 в тёмной теме. Прокси остановлен, проверки не запускались. Нажмите на снимок, чтобы открыть его в полном размере.

<p align="center">
  <a href="docs/assets/screenshots/regstar/regstar-home.png"><img src="docs/assets/screenshots/regstar/regstar-home.png" width="210" alt="Главный экран со статусом и нижней панелью действий"></a>
  <a href="docs/assets/screenshots/regstar/regstar-app-settings.png"><img src="docs/assets/screenshots/regstar/regstar-app-settings.png" width="210" alt="Раздел «Приложение» с раскрытыми настройками внешнего вида"></a>
  <a href="docs/assets/screenshots/regstar/regstar-cloudflare.png"><img src="docs/assets/screenshots/regstar/regstar-cloudflare.png" width="210" alt="Обзор Cloudflare: домены CF, Worker и WARP"></a>
  <br>
  <a href="docs/assets/screenshots/regstar/regstar-warp.png"><img src="docs/assets/screenshots/regstar/regstar-warp.png" width="210" alt="Пустой список профилей WARP с кнопками импорта и создания"></a>
  <a href="docs/assets/screenshots/regstar/regstar-diagnostics.png"><img src="docs/assets/screenshots/regstar/regstar-diagnostics.png" width="210" alt="Диагностика маршрутов с отдельными проверками и нижней кнопкой"></a>
  <a href="docs/assets/screenshots/regstar/regstar-logs.png"><img src="docs/assets/screenshots/regstar/regstar-logs.png" width="210" alt="Настройки диагностики и журнала без содержимого логов"></a>
</p>

<details>
<summary>Ещё скриншоты: настройки, подключение и Worker</summary>

<p align="center">
  <a href="docs/assets/screenshots/regstar/regstar-settings.png"><img src="docs/assets/screenshots/regstar/regstar-settings.png" width="210" alt="Основные разделы настроек"></a>
  <a href="docs/assets/screenshots/regstar/regstar-connection.png"><img src="docs/assets/screenshots/regstar/regstar-connection.png" width="210" alt="Тип прокси, локальный адрес и порт"></a>
  <a href="docs/assets/screenshots/regstar/regstar-worker.png"><img src="docs/assets/screenshots/regstar/regstar-worker.png" width="210" alt="Настройки Worker без заданного домена"></a>
</p>

</details>

Кнопки запуска и применения настроек в Telegram находятся внизу главного экрана. Диагностика открывается через **Настройки → Диагностика и логи → Открыть экран диагностики**. Домены CF, Worker и профили WARP находятся в разделе **Cloudflare**.

[Все экраны и пути к ним](docs/assets/screenshots/README.md#экраны--screens).

## Быстрый старт

1. Скачайте APK для своего устройства из [GitHub Releases](https://github.com/Regstar2/tg-ws-proxy-android/releases/latest). Если не знаете архитектуру, выберите **Universal**.
2. Откройте TgWsProxy.
3. Оставьте frontend **MTProto Proxy** и порт `1443`, если он не занят другим локальным сервисом.
4. Нажмите **Включить прокси**.
5. Нажмите **Применить в Telegram** и подтвердите конфигурацию в Telegram.

Если Telegram не подключается, откройте встроенную диагностику и отдельно проверьте выбранный маршрут.

## Требования

### Для использования

- Android 8.0 или новее (`minSdk 26`);
- APK под ABI устройства: `armeabi-v7a`, `arm64-v8a`, `x86`, `x86_64` или Universal;
- установленный Telegram;
- сеть, в которой доступен хотя бы один разрешённый маршрут.

### Для сборки

**Windows:** PowerShell, JDK 17, Android SDK/NDK, Go, Python 3 и Gradle Wrapper из репозитория.

**Android/Termux:** ARM64-устройство, JDK 17, Go 1.25.0+, Python 3 + Pillow, Android SDK Platform 35 с ARM64/Bionic build-tools и NDK с host tools linux-aarch64. См. сборку в Termux в docs/development/android-abis.md.

Сборка на настольных Linux и macOS не заявлена; Termux поддерживается отдельным ARM64-путём.

## Установка

Проверьте [GitHub Releases](https://github.com/Regstar2/tg-ws-proxy-android/releases) на наличие APK нужной версии. Локально собранный debug APK устанавливается через ADB:

```powershell
adb install -r app\build\outputs\apk\debug\app-universal-debug.apk
```

При переходе между debug- и release-подписями Android может потребовать удалить ранее установленное приложение. Перед удалением приложения учитывайте, что его локальные настройки могут быть потеряны.

## Обновление приложения

Проверка новых версий выполняется асинхронно и не останавливает локальный прокси. Когда доступна совместимая версия, TgWsProxy может показать необязательное предложение при запуске. **«Позже»** откладывает напоминание на 24 часа; напоминания можно отключить и снова включить через **Настройки → Обновления**. Там же доступны ручная проверка, сведения о релизе и ссылка на GitHub.

Кнопка **«Скачать и установить»** в стартовом предложении скачивает официальный APK для ABI из `Build.SUPPORTED_ABIS` (сначала подходящий отдельный APK, затем Universal) без перехода на экран «Обновления». Приложение проверяет контрольную сумму SHA-256, APK-подпись, идентификатор пакета и повышение `versionCode`. При уже выданном разрешении после проверки сразу открывается **системный установщик Android**, в котором пользователь отдельно подтверждает установку. Без разрешения приложение открывает экран обновлений, а затем системную настройку **«Установка неизвестных приложений»** для TgWsProxy. После выдачи разрешения используется тот же проверенный APK — повторная загрузка не требуется.

Во время загрузки может отображаться уведомление с прогрессом и отменой (если уведомления разрешены). При сворачивании установка не запускается поверх других приложений: нужно вернуться в TgWsProxy. Если Android завершит процесс, незавершённая загрузка не восстанавливается автоматически. При ошибке проверки или установки доступен переход к [официальному релизу](https://github.com/Regstar2/tg-ws-proxy-android/releases). Непроверенные APK не устанавливаются. Обновление может прервать активные прокси-соединения; это не бесшумная установка.

Обновление поверх уже установленного приложения возможно только с тем же `applicationId` и совместимой подписью. Старая сборка с `com.amurcanov.tgwsproxy` — другой пакет, автоматический перенос её настроек не предусмотрен. Подробная [приёмка и известные ограничения](docs/testing/issue-139-in-app-update-acceptance.md).

## Использование

### MTProto Proxy

1. Выберите frontend **MTProto Proxy**.
2. Проверьте локальный адрес и порт.
3. При необходимости укажите masking domain.
4. Запустите сервис и примените конфигурацию в Telegram.

Без masking domain ссылка использует secret вида `dd<32 hex chars>`. При указанном домене используется формат `ee<secret><domain_hex>`.

Чтобы скопировать настройки для другого Telegram-клиента на **том же устройстве**, нажмите значок копирования рядом с адресом прокси на главном экране. В режиме MTProto копируется ссылка `https://t.me/proxy` с текущими адресом, портом и секретом, включая Fake TLS-домен при его наличии. Результат совпадает с кнопкой **Настройки → Подключение → Скопировать ссылку**. Используйте ссылку в клиенте, который поддерживает её открытие; в кнопке **Применить в …** выберите клиент. Если нужен запуск с рабочего стола, добавьте [виджет для этого клиента](docs/testing/telegram-home-widget.md).

**Не публикуйте скопированную MTProto-ссылку:** она содержит секрет подключения. Локальный адрес `127.0.0.1` доступен только с устройства, на котором запущен TgWsProxy.

### WARP / AmneziaWG

В **Настройки → Редактор маршрутов → WARP / AmneziaWG** можно создать Consumer WARP-профиль автоматически или импортировать существующий `.conf`. Автоматический профиль проходит structural validation, bounded autotune и full-duplex network validation до сохранения. Одновременно выбран максимум один профиль.

Маршрут `awg_warp` используется только для соединений, которые Telegram направляет в локальный proxy frontend; он не создаёт системный VPN и не перехватывает остальной трафик устройства.

### SOCKS5-режим совместимости

В режиме SOCKS5 значок копирования на главном экране создаёт ссылку `https://t.me/socks?server=127.0.0.1&port=1443` (с текущим портом приложения). Если Telegram-клиент не открывает такие ссылки, настройте соединение вручную:

```text
Host: 127.0.0.1
Port: 1443
Username: пусто
Password: пусто
```

Если порт изменён в приложении, укажите то же значение в Telegram. Ссылка SOCKS5 не содержит MTProto-секрет.

## Режимы работы

### Локальные frontend-ы

| Frontend | Назначение | Ограничение |
|---|---|---|
| MTProto Proxy | Основной режим с применением через MTProto proxy link | Использует только локальный порт приложения |
| SOCKS5 / WebSocket | Совместимость с SOCKS5-конфигурацией Telegram | Ссылка для копирования или ручной ввод, если клиент не поддерживает ссылки |

### Маршруты

| Route kind | Назначение | Ограничение |
|---|---|---|
| `cf_proxy_ws` | WebSocket через Cloudflare Proxy domains: `kws{dc}.<domain>/apiws` | Доступность зависит от внешних доменов и сети |
| `direct_ws` | Прямой WebSocket к `kws{dc}.web.telegram.org` | Может блокироваться или работать нестабильно |
| `cf_worker_ws` | Передача через Cloudflare Worker | Требует отдельной настройки Worker |
| `awg_warp` | Telegram TCP через userspace AmneziaWG/WARP tunnel | Требует выбранный валидный WARP/AWG-профиль; provisioning зависит от внешнего Consumer WARP API |
| `tcp_fallback` | Прямой TCP к IP датацентра Telegram на порту `443` | Не является WebSocket-маршрутом |

WebSocket — транспорт. Фактический путь в интерфейсе и диагностике обозначается отдельным `route kind`.

## Конфигурация

Значения по умолчанию **нового или сброшенного профиля** начиная с `1.11.7` (уже сохранённые пользовательские политики не заменяются):

| Параметр | Значение |
|---|---|
| Локальный адрес | `127.0.0.1` |
| Локальный порт | `1443` |
| Frontend | MTProto Proxy |
| Мобильная сеть | только `cf_proxy_ws`, без fallback |
| Wi-Fi | только `cf_proxy_ws`, без fallback |
| Неизвестная сеть | только `cf_proxy_ws`, без fallback |
| Runtime-сбор логов | выключен |
| Persistent file logs | Release и signed Worker smoke: выключены; обычная Debug-сборка: включены (DEBUG) |

`awg_warp` не включается в default route policy автоматически; пользователь явно настраивает и выбирает WARP/AWG-профиль.

Миграция сохраняет существующую разрешённую политику Wi-Fi/мобильной сети и по возможности предпочтительный маршрут. Новый список хранит визуальный порядок и отдельный список включённых путей. Если в старой политике fallback был запрещён, миграция не должна включить запасные пути. Перед изменением настроек сохраните нужные параметры.

> [!WARNING]
> Включайте masking-domain passthrough только для доверенного домена. Приложение будет устанавливать реальные исходящие соединения с указанным хостом.

## Архитектура

```text
Telegram
   │
   ▼
локальный MTProto Proxy или SOCKS5 frontend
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

Android-часть написана на Kotlin и Jetpack Compose. Нативный runtime расположен в `native/tgwsproxy/`, собирается как `libtgwsproxy.so` и подключается к Android-приложению через JNA/CGO bridge. `awg_warp` использует userspace netstack + `amneziawg-go`; системный TUN/VPN не создаётся.

Подробное описание: [docs/architecture/architecture.md](docs/architecture/architecture.md).

## Безопасность

Native TLS теперь проверяет CA chain и hostname upstream (PR #167). В 1.11.10 при отсутствии сохранённого выбора CF Proxy использует WS/80 **без TLS и аутентификации сервера**. Для защищённого WSS/443 выключите «CF Proxy без TLS». Явно сохранённый выбор пользователя сохраняется. Проверка Android CA на финальном APK ещё требуется (#158).

- MTProto secret, query-параметры и чувствительные адреса маскируются в интерфейсе, диагностических отчётах и логах там, где это предусмотрено реализацией.
- WARP/AWG private key генерируется/хранится локально в app-private storage и не отправляется Consumer WARP API; наружу передаётся только public key и необходимые registration metadata.
- URL Cloudflare Worker, proxy secrets, keystore и переменные подписи нельзя публиковать в issue, логах или коммитах.
- Release signing использует локальные переменные окружения; keystore исключён из Git.
- Feedback не прикладывает runtime-логи, proxy credentials, Telegram data, IP-адреса или секреты автоматически.
- Обновление из приложения загружает официальный APK, совместимый с ABI устройства, проверяет SHA-256, сертификат подписи, пакет и код версии до запуска системного установщика. Основной путь обновления до `1.11.7 (63)` подтверждён на Xiaomi; оставшиеся сценарии и ограничения перечислены в [чек-листе #139](docs/testing/issue-139-in-app-update-acceptance.md).
- Masking domain меняет форму Fake TLS handshake, но не превращает приложение в VPN.

Перед публикацией диагностического отчёта проверьте его вручную.

## Приватность

TgWsProxy обрабатывает соединения, которые Telegram направляет в локальный proxy frontend. Приложение не создаёт системный VPN-туннель и не перехватывает трафик остальных приложений.

В зависимости от политики трафик идёт напрямую к Telegram, через Cloudflare Proxy, Cloudflare Worker, выбранный userspace AWG/WARP-профиль или настроенный SOCKS5-прокси. Runtime-сбор и постоянное сохранение логов выключены по умолчанию и включаются вручную для диагностики.

## Диагностика

Встроенная диагностика показывает:

- настроенный, выбранный и фактически активный маршрут;
- результаты DNS, TCP, TLS, HTTP и WebSocket probe-шагов;
- состояние Cloudflare Proxy и Worker;
- состояние WARP/AWG-профиля, handshake и support-safe tunnel/application counters;
- статистику Fake TLS;
- последние ошибки и причины fallback;
- экспортируемый диагностический отчёт.

Runtime использует тег `TgWsProxy` в logcat. Диагностические проверки не должны менять активную политику маршрутов.

## Маршруты (реализованы начиная с v1.11.7)

### Свой SOCKS5-прокси

В **Настройки → Редактор маршрутов → Свой прокси** добавьте один или несколько SOCKS5-прокси (имя, IP-адрес или хост, порт). Если провайдер выдал логин и пароль, включите «Использовать логин и пароль». Переключатель «Показывать в маршрутах» добавляет или скрывает отдельный пункт списка; отключение отображения сохраняет его настройки и прежнюю позицию, но исключает маршрут из текущей цепочки. В **Настройки → Маршруты** включите нужные пункты в профиле Wi-Fi или мобильной сети и установите порядок попыток. Например: свой SOCKS5 → Cloudflare Proxy. Неудачный SOCKS5 CONNECT переходит только к следующему разрешённому пути; при единственном выбранном маршруте скрытого fallback нет. Каждый SOCKS5 используется отдельно, не как цепочка прокси. Этот маршрут передаёт Telegram TCP через указанный SOCKS5; существующие WebSocket-маршруты используют свои прежние подключения. С указанными учётными данными приложение не переходит на подключение без авторизации. SOCKS5 передаёт их без шифрования, поэтому используйте доверенное соединение.

В **Настройки → Маршруты** есть два независимых профиля: Wi-Fi и мобильная сеть. Пять встроенных путей и отображаемые свои SOCKS5-прокси находятся **в одном списке**, включая отключённые. Положение строки сохраняется при включении/выключении, а её приоритет меняется стрелками или перетаскиванием. В MTProto включённые маршруты используются **строго сверху вниз**, пропуская выключенные; при единственном включённом fallback отсутствует.

Новая политика сохраняется сразу и применяется к новым MTProto-соединениям без перезапуска локального прокси. Текущие сессии не разрываются специально ради перестановки. Для новых и сброшенных профилей включён только Cloudflare Proxy; доступность AWG/WARP и Worker зависит от их отдельной настройки.

Экран статуса показывает **последний подтверждённый исходящий MTProto-маршрут**, а не просто первый маршрут в списке. Например, после недоступного TCP и успешного AWG отображается AWG. В уведомлении скорость считается по фактически переданным через MTProto байтам, а «Установка последнего исходящего соединения» показывает **время подключения**, не сетевой ping/RTT. Метрики скорости усредняются, уведомление не обновляется на каждый пакет.

Скриншоты показывают расположение элементов интерфейса, а не работу маршрутов. Проверка release APK и поведения уведомления на устройстве остаётся обязательной: [приёмка #135](docs/testing/issue-135-rebuild-acceptance.md).

## Сборка

Текущий стек:

| Компонент | Версия или значение |
|---|---|
| Android Gradle Plugin | `8.2.2` |
| Gradle Wrapper | `8.2.1` |
| Kotlin | `1.9.22` |
| compileSdk / targetSdk | `35` / `35` |
| minSdk | `26` |
| ABI | `armeabi-v7a`, `arm64-v8a`, `x86`, `x86_64`; Universal |

Сборка debug APK:

```powershell
.\gradlew.bat assembleDebug
```

Gradle вызывает native build обеих ABI и генерацию иконок через `preBuild`. Создаются `app-armeabi-v7a-debug.apk`, `app-arm64-v8a-debug.apk` и Universal:

```text
app\build\outputs\apk\debug\app-universal-debug.apk
```

Сборка непосредственно на Android/Termux (ARM64):

    bash scripts/build-termux.sh

Скрипт собирает ARMv7, ARM64 и Universal Debug APK, проверяет ELF и сохраняет APK с SHA-256 в artifacts/termux/. Он не использует релизный keystore и не меняет Windows-сборку.

Сборка с копированием APK в локальный каталог `artifacts/`:

```powershell
.\scripts\build-apk.ps1 -Configuration Debug
```

Для установки тестовой сборки поверх официальной используйте **исходный релизный сертификат** в локальном release-signing.env:

```powershell
.\scripts\build-signed-worker-smoke.ps1 -Install
```

Это подписанный релизным ключом **Debug** APK, а не публичный Release APK. При ошибке подписи не удаляйте приложение ради обхода проверки.

Финальная signed release-сборка выполняется только при локально настроенном keystore:

```powershell
.\scripts\release.ps1 -Version v1.11.12
```

Скрипт проверяет соответствие тега `versionName`, подпись APK и формирует пять APK (ARMv7, ARM64, x86, x86_64 и Universal) с отдельными SHA-256 в `dist/`. Все варианты сохраняют один `versionCode`.

Подробные [инструкции по ABI и безопасным тестам](docs/development/android-abis.md), [результаты #162](docs/testing/issue-162-armv7-results.md).

Отдельная сборка Go runtime:

```powershell
.\scripts\build-native-android.ps1
```

## Тестирование

Единая проектная проверка:

```powershell
.\scripts\ci.ps1
```

Она включает Go module verification, native Go tests, Android unit tests, debug APK build и packaged-resource audit. Финальный release audit дополнительно запускается из CI для release-candidate source.

Перед публикацией v1.11.10 необходимы проверка всех трёх подписанных APK, системных Android CA и реального WSS/Worker, обновления поверх v1.11.9, переподключения из уведомления и передачи Telegram-медиа. WS/80 включён по умолчанию при отсутствии сохранённого значения и работает без TLS и аутентификации сервера. [GO/NO-GO](docs/releases/RELEASE_CHECKLIST.md).

Актуальный чек-лист: [docs/testing/README.md](docs/testing/README.md).

## Документация

| Задача | Документ |
|---|---|
| Архитектура и поток данных | [docs/architecture/architecture.md](docs/architecture/architecture.md) |
| Пул Cloudflare Proxy domains | [docs/architecture/CF_DOMAIN_POOL.md](docs/architecture/CF_DOMAIN_POOL.md) |
| Настройка Cloudflare Worker | [docs/cloudflare-worker.md](docs/cloudflare-worker.md) |
| Структура репозитория | [docs/development/repository-structure.md](docs/development/repository-structure.md) |
| Ручное тестирование | [docs/testing/README.md](docs/testing/README.md) |
| Подготовка релиза | [docs/releases/release.md](docs/releases/release.md) |
| Заметки кандидата `1.11.10` | [docs/releases/v1.11.10.md](docs/releases/v1.11.10.md) · [English](docs/releases/v1.11.10_EN.md) |
| Финальный аудит `1.10.13` | [docs/releases/v1.10.13-final-audit.md](docs/releases/v1.10.13-final-audit.md) |
| История изменений | [CHANGELOG.md](CHANGELOG.md) |

## Участие в разработке

TgWsProxy Android открыт для участия разработчиков и пользователей. Помочь проекту можно по-разному: предложить новую функцию, сообщить об ошибке, доработать код, протестировать приложение или улучшить документацию.

Предложения и замечания приветствуются в [Issues](https://github.com/Regstar2/tg-ws-proxy-android/issues), изменения — через [Pull Requests](https://github.com/Regstar2/tg-ws-proxy-android/pulls). Крупные изменения желательно обсудить заранее.

Использование ИИ-инструментов при разработке допускается.

Спасибо всем, кто помогает развивать проект!

## Происхождение и благодарности

- [Flowseal/tg-ws-proxy](https://github.com/Flowseal/tg-ws-proxy) — upstream runtime и основная идея WebSocket-маршрутизации;
- [amurcanov/tg-ws-proxy-android](https://github.com/amurcanov/tg-ws-proxy-android) — Android-обёртка, от которой началась эта ветка;
- [Regstar2/tg-ws-proxy-android](https://github.com/Regstar2/tg-ws-proxy-android) — текущая Android-реализация и дальнейшая разработка.

При разработке отдельных участков кода, тестов и документации использовались AI-инструменты. Итоговые изменения проверяются тестами и release-аудитом; ручная device acceptance остаётся обязательным финальным шагом.

## Виджеты

Откройте **Настройки → Приложение → Виджеты**. Режим **Только включить / выключить** управляет прокси, не открывая Telegram. Режим **Включить и применить / выключить** запускает прокси и открывает выбранный клиент; повторное нажатие останавливает прокси. Можно закрепить несколько виджетов для одного клиента и задать каждому свою подпись. [Инструкция](docs/testing/telegram-home-widget.md).

## Быстрые настройки Android

Разверните шторку Android, нажмите **Изменить** и добавьте **TgWsProxy**. Приложение не меняет закреплённые плитки. После проверки новой можно убрать **TgWsProxy (старая плитка)** там же. Плитка переключает только локальный сервис прокси, а не настройки Telegram или системный VPN.

Начиная с **v1.11.5** плитка при каждом запуске собирает конфигурацию из **актуальных сохранённых настроек и текущей сети**. Смена Wi-Fi ↔ мобильной сети или действующего маршрута больше не требует повторного запуска из приложения, если новые параметры корректны. Для первой настройки по-прежнему нужен один успешный запуск прокси в приложении; при невалидных настройках плитка безопасно откажет в запуске, не используя старый runtime. Во время подготовки отображается «Подключение», а активной плитка становится только после фактического запуска frontend. При переподключении можно запросить остановку; повторные нажатия не дублируют уже принятую команду. Внешний вид и скорость обновления шторки зависят от Android/MIUI/HyperOS.

## Ограничения

- работу плитки определяет оболочка Android; она не показывает подключение самого Telegram;
- приложение является прокси для Telegram, а не системным VPN;
- доступность маршрутов зависит от сети и внешней инфраструктуры;
- Consumer WARP provisioning зависит от внешнего API; fresh install может потребовать отдельный bootstrap Worker, если direct registration недоступна. При включённом встроенном bootstrap registration-запрос может пройти через инфраструктуру проекта; эту политику можно отключить в настройках;
- совместимость `awg_warp` зависит от Android-устройства, сети и доступности WARP; перед stable-тегом требуется device smoke текущего release candidate;
- Worker Pool остаётся медленнее прямого соединения и не предназначен для основного сценария;
- порт `1443` нужно изменить, если его уже использует другой локальный сервис;
- native build script ориентирован на Windows; поддержка Linux и macOS не подтверждена;
- masking-domain passthrough создаёт соединения с указанным доменом;
- наличие APK для каждой версии в GitHub Releases не гарантируется.

## Лицензия

Проект распространяется по лицензии [GNU General Public License v3.0](LICENSE).
