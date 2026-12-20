# Подготовка и публикация релиза TgWsProxy Android

Текущая цель — [v1.11.11](v1.11.11.md). Опубликован [v1.11.10](https://github.com/Regstar2/tg-ws-proxy-android/releases/tag/v1.11.10). В исходниках кандидата выставлены versionName 1.11.11 и versionCode 67. Версия в исходниках и заметках не означает, что APK подписан, проверен или опубликован.

## До публикации

1. Установить согласованные метаданные в Gradle, README, CHANGELOG и `docs/releases/RELEASE_NOTES_v<version>.md`. В тексте релиза должны быть строки `versionName` и `versionCode` со значениями из сборки.
2. Запустить обязательные проверки финального коммита и [пройти приёмку на устройствах](RELEASE_CHECKLIST.md).
3. Проверить APK с действующим ключом приложения: совместимость обновления, SHA-256, ABI, ELF, ZIP-выравнивание на 16 КиБ и сертификаты. Скрипт проверяет пять вариантов: ARMv7, ARM64, x86, x86_64 и Universal.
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
