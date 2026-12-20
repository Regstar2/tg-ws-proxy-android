<!-- versionName 1.11.11; versionCode 67 -->

# TgWsProxy Android v1.11.11

## Что нового

**Интерфейс и документация**

- Обновлены иконка, главный экран, навигация, настройки, подсказки, первый запуск и сведения о приложении. Статус соединения не сдвигает нижние кнопки «Включить» и «Применить в Telegram». В уведомлениях прокси и загрузки обновлений используется новый белый знак.
- Переработаны экраны маршрутов, Cloudflare, Worker, WARP, диагностики и журнала. В настройках приложения выделены разделы «Внешний вид», «Уведомления» и «Автозапуск». Профиль WARP можно выбрать вручную; если выбор не сохранён, используется первый сохранённый профиль.
- Обновлены русский и английский README. В галерею добавлены 11 снимков нового интерфейса.

**Фоновая работа и смена сети**

- Если Android перезапускает ранее работавший сервис, он восстанавливает прокси с настройками текущей сети. При подтверждённой смене сети сервис обновляет конфигурацию и сбрасывает зависшие тайм-ауты Direct TCP. Явная остановка не приводит к автоматическому перезапуску.
- В настройках на Xiaomi появился переход к системному разрешению фонового автозапуска. Блокировка бодрствования прокси ограничена запуском, а при простое с погашенным экраном метрики опрашиваются реже.

**Соединения и профили**

- SOCKS5 дожидается полной остановки перед повторным запуском. MTProto отменяет незавершённое подключение при сбросе локального соединения.
- Сокращено ожидание новой попытки после временного исчерпания пула Cloudflare Proxy. Фоновое пополнение пула Worker соблюдает паузы для недоступных узлов и не принимает опоздавшие соединения после закрытия пула.
- Обновлено развёртывание Cloudflare Chunk Relay: для панели Cloudflare подготовлен отдельный модуль, а диагностика сообщает, если к Worker не привязан обязательный Durable Object.
- Добавлено предварительное сопоставление одного адреса с DC5; загрузка медиа через него не подтверждена. Расширена проверка настроек профилей AmneziaWG 3.1.

**Обновления, сборки и отладка**

- Перед загрузкой обновления приложение проверяет, доступен ли кэш для записи и хватает ли места. При отмене или сбое временный файл удаляется, а предыдущий проверенный APK сохраняется.
- Добавлены варианты APK для x86 и x86_64. Обновлятор выбирает APK под архитектуру устройства и при необходимости использует универсальный вариант. Исправлено выравнивание нативных библиотек в APK для страниц памяти 16 КиБ.
- Добавлена сборка отладочных APK для ARMv7 и ARM64 в Termux.
- Отладочный APK устанавливается отдельно от релизного. В нём по умолчанию сохраняется журнал с трассировками исключений; в релизной сборке запись в файл по-прежнему включается вручную.

### Что ещё нужно проверить

- Запуск подписанного APK на физическом устройстве с Android 17.
- Отправку и получение сообщений, а также загрузку медиа в Telegram через WSS с проверкой сертификата.
- Восстановление соединения после длительного простоя с выключенным экраном.

## What's new

**Interface and documentation**

- Redesigned the launcher icon, Home, navigation, settings, tips, onboarding, and About. Connection status no longer moves the Start and Apply in Telegram buttons at the bottom of Home. Proxy and update download notifications use the new white icon.
- Reworked routes, Cloudflare, Worker, WARP, diagnostics, and logs. App settings now have Appearance, Notifications, and Autostart sections. You can select a WARP profile, and the app uses the first saved profile when no selection has been saved.
- Updated the Russian and English READMEs with 11 screenshots of the new interface.

**Background operation and network changes**

- If Android restarts a previously running service, it restores the proxy with the current network configuration. A confirmed network change refreshes the configuration and clears stuck Direct TCP timeouts. An explicit stop does not trigger an automatic restart.
- Xiaomi settings now link to the system's background autostart permission. The proxy wake lock is limited to startup, and metrics are polled less often when idle with the screen off.

**Connections and profiles**

- SOCKS5 waits for the previous instance to finish before starting again. MTProto cancels a pending connection when the local connection is reset.
- The next attempt waits less time after temporary Cloudflare Proxy pool exhaustion. Worker pool refills respect paused entries and reject connections that finish after the pool is closed.
- Cloudflare Chunk Relay deployment now has a dedicated Dashboard module. Diagnostics report when a required Durable Object binding is missing.
- Added a preliminary mapping for one DC5 address; media loading through that address has not been verified. Expanded validation of AmneziaWG 3.1 profiles.

**Updates, builds, and debugging**

- Before downloading an update, the app checks that the cache is writable and has enough space. On cancellation or failure, it removes the temporary download and keeps any previously verified APK.
- Added x86 and x86_64 APK variants. The updater selects the APK for the device architecture and uses Universal when needed. Fixed native library alignment in the APK for 16 KiB memory pages.
- Added support for building ARMv7 and ARM64 debug APKs in Termux.
- Debug APKs install alongside the release app. Debug builds save logs with exception stack traces by default; file logging stays opt-in in release builds.

### Still to test

- Starting the signed APK on a physical Android 17 device.
- Sending and receiving messages and loading media in Telegram over WSS with certificate verification.
- Connection recovery after a long idle period with the screen off.
