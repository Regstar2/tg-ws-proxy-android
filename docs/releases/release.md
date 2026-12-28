# Подготовка и публикация релиза TgWsProxy Android

Следующий выпуск: [v1.11.12](v1.11.12.md); последний опубликованный: [v1.11.11](https://github.com/Regstar2/tg-ws-proxy-android/releases/tag/v1.11.11). Для релизного пакета в исходниках заданы 1.11.12 и versionCode 68. До тега сверьте подписанные артефакты по [чек-листу](RELEASE_CHECKLIST.md).

## До публикации

1. Установить согласованные метаданные в Gradle, README, CHANGELOG и `docs/releases/RELEASE_NOTES_v<version>.md`. В тексте релиза должны быть строки `versionName` и `versionCode` со значениями из сборки.
2. Запустить обязательные проверки финального коммита и [пройти приёмку на устройствах](RELEASE_CHECKLIST.md).
3. На доверенном Windows выполнить локальную сборку с действующим ключом: `.\scripts\release.ps1 -Version v1.11.12`. Эта команда не публикует релиз. Сверить сертификат с опубликованным APK, проверить обновление, SHA-256, ABI, ELF и ZIP-выравнивание на 16 КиБ. Скрипт проверяет пять вариантов: ARMv7, ARM64, x86, x86_64 и Universal.
4. Переходить к тегу только после отдельного решения о выпуске. Не переносить уже опубликованные теги на другой коммит.

## Проверка метаданных

Команды только сверяют файлы и версию; они не собирают APK и не публикуют релиз. Значения берутся из текущих исходников.

```powershell
$gradle = Get-Content app/build.gradle.kts -Raw
$versionName = [regex]::Match($gradle, 'releaseVersionName\s*=\s*"([^"]+)"').Groups[1].Value
$versionCode = [int][regex]::Match($gradle, 'releaseVersionCode\s*=\s*(\d+)').Groups[1].Value
.\scripts\audit-release.ps1 -ExpectedVersion $versionName -ExpectedVersionCode $versionCode
.\scripts\release.ps1 -Version "v$versionName" -PreflightOnly
```

## После решения о выпуске

Workflow `.github/workflows/release.yml` сначала проверяет точный тег на GitHub-hosted Windows, затем подписывает сборки на доверенном Windows runner. Описание берётся из файла заметок, соответствующего тегу. Ожидается десять файлов: пять Release APK и пять SHA-256. После публикации проверить скачанные файлы и их подписи, затем обновить индекс релизов. Не объявлять новый релиз опубликованным по результатам одного Debug CI.
