# TESTING — как проверяется enoTone

> Как проверяется enoTone: автоматические проверки и правила проверки на устройстве. Действующие решения — [CURRENT_DECISIONS](CURRENT_DECISIONS.md). Исторические журналы — в [docs/archive/](archive/).

## 1. Автоматические проверки (CI, `.github/workflows/ci.yml`)

Тулчейн: **Gradle 9.9.1** (дистрибутив и SHA-256 проверяются в CI и в `distributionSha256Sum`), **AGP 9.5.1** со встроенным Kotlin 2.4.21 (плагин `org.jetbrains.kotlin.android` не применяется), **compileSdk 37** (`platforms;android-37.0`, `build-tools;36.0.0`). `targetSdk 36` и `minSdk 26` не менялись. KSP 2.3.13, Room 2.8.5, detekt 1.23.8.

Обязательный прогон PR (блокирующий):

| Шаг | Что проверяет |
|---|---|
| `python3 -m unittest discover -s tools -p 'test_*.py'` | mock WebDAV и проверки tooling |
| `python3 design/tools/sync_android.py --check` | побайтное соответствие дизайн-ресурсов `design/` |
| Gradle Wrapper validation | `gradle-wrapper.jar` не подменён |
| `gradle :app:assembleDebug testDebugUnitTest` | сборка debug-варианта и все JVM/JUnit-тесты во всех модулях |
| `gradle lintDebug` | грубые ошибки Android (блокирующий) |
| `:app:compileStablePreviewKotlin` | компиляция варианта Stable Preview без секретов |
| Room schema | экспортированные схемы **v1–v7** (`core/schemas/`) сверяются с закоммиченными JSON; в v7 нет FTS4, модель каталога/плейлистов сохранена |
| `tools/check_no_gms.py` | дерево зависимостей и байты APK не содержат `com.google.android.gms`, `com.google.firebase`, `com.google.android.play` |

Информационный (неблокирующий, `continue-on-error: true`): только `gradle detekt` (отчёты — артефакт `detekt-reports`). Новый код всё равно не должен добавлять замечаний detekt ([ADR-0076](DECISIONS/ADR-0076-quality-tooling.md)).

Только на `main` / ручной запуск (`workflow_dispatch`): `gradle :app:assembleRelease` с проверкой R8 (задача `:app:minifyReleaseWithR8` выполнена, отчёты `mapping.txt`/`seeds.txt`/`usage.txt`/`configuration.txt` на месте, нет `Missing class`, нет `-dontshrink`/`-dontoptimize`, есть `-allowaccessmodification`; сжатие ресурсов — по задаче `:app:convertShrunkResourcesToBinaryRelease`). Артефакт `enotone-release-unsigned-apk` **не подписан**. Stable Preview (только `main`) подписывается постоянным ключом и выгружает `mapping.txt` артефактом `enotone-stable-preview-mapping` на 90 дней для retrace.

Локально (нужны JDK 17+ и Android SDK **37** — `platforms;android-37.0`, `build-tools;36.0.0` — в `ANDROID_HOME`; Gradle скачивает wrapper):

```bash
python3 -m unittest discover -s tools -p 'test_*.py' -v
python3 design/tools/sync_android.py --check
./gradlew :app:assembleDebug testDebugUnitTest
```

На Windows wrapper вызывается как `gradlew.bat`, а интерпретатор Python — как `python`. Во время работы достаточно прогнать затронутый модуль: `./gradlew :core:testDebugUnitTest`, `:data:testDebugUnitTest`, `:playback:testDebugUnitTest` или `:app:testDebugUnitTest`.

### Окончания строк (`.gitattributes`)

Каноническое содержимое в Git — LF, рабочая копия на любой ОС — тоже LF;
исключения: `*.bat`/`*.cmd`/`*.ps1` — CRLF, бинарные форматы — `binary`.
Без этого `core.autocrlf=true` (значение по умолчанию в Git for Windows)
выгружает файлы с CRLF, и побайтная сверка `sync_android.py --check`
(ADR-0090) падает на неизменённых ресурсах. Команда пересоздания рабочей копии
(только при чистом `git status`):

```bash
git rm -r --cached -q . && git reset --hard HEAD
```

Mock-сервер: `python3 tools/mock_webdav.py` (только HTTP на loopback, только для тестов); синтетические WAV с кириллическими NFC/NFD-именами — `python3 tools/generate_fixtures.py <каталог>`.

## 2. JVM/JUnit и Robolectric (без эмулятора)

- Robolectric 4.17 (SDK 35). Экспортированные схемы Room v1–v7 читаются из `core/schemas` как debug assets.
- `EnoToneMigrationTest` проверяет миграции до **Room v7** (после удаления FTS4). На Windows локальный прогон проходит после тест-локального обхода дефекта `androidx.sqlite` ([ADR-0097](DECISIONS/ADR-0097-migration-test-helper-windows.md)): фабрика `PathAwareSQLiteOpenHelperFactory` сообщает драйверу тот же абсолютный путь. Локальный прогон не подтверждает поведение миграции на устройстве.
- `RemoteTrackDaoTest`: изоляция аккаунтов, CAS тегов, fast-scan, очередь выборочной/полной переиндексации без потери тегов, аудит с лимитом 30, удаление по sourceKey.
- `PlaylistRepositoryTest`: конкурирующий get-or-create «Избранного», отсутствие дублей, порядок и `present`, FK-каскады и изоляция очистки аккаунта.
- HTTP-тесты (`core`, `data`) используют MockWebServer 5.5.1 (`com.squareup.okhttp3:mockwebserver3`) только через `testImplementation`; явно выбран JVM-вариант `okhttp-jvm:5.5.1` (N-1 из ревью #214).
- Очередь/воспроизведение: `QueueShuffle*`, `PlaybackDuration*`, `QueueEdit*`, `ErrorRecoveringPlayerTest`, `PlaybackSeekPolicyTest`, `QueueDurationServiceTest`, `PlaybackQueue*`, `PersistedQueueState*` покрывают очередь до 10 000, якорный Shuffle, сохранение длительности и повторный коннект ([ADR-0105](DECISIONS/ADR-0105-queue-10000-anchored-shuffle.md)).
- Безопасность/аккаунт: `CredentialEnvelopeTest` (формат AES-GCM вместо Keystore — повреждение, усечение, чужой ключ и версия отвергаются), `SignOutMarkerTest`, `MainActivityIntentTest`, `AccountSettingsViewModelTest` с фейковым gateway. Реальный Android Keystore не эмулируется.
- Парсеры тегов MP3/FLAC: синтетические фикстуры в `data/src/test/resources/tags/` без сети.

## 3. Compose UI и проверка на устройстве

Compose UI-тесты (`NowPlayingUiTest`, `SettingsActionsUiTest`, `HomeNavigationUiTest`, `LibraryVisibilityUiTest`, `MainActivitySettingsUiTest`, `QueueSheetUiTest` и др.) проверяют доступность элементов и действия через фейковые зависимости, без WebDAV и реальной переиндексации. Визуальные Roborazzi-эталоны удалены (2026-11-28): визуальное сравнение с макетами `design/assets/ui-screens/android-v2/` проводится глазами при работе над макетом, но не является стадией приёмки.

**Приёмка выполняется автоматическими проверками** ([ADR-0104](DECISIONS/ADR-0104-auto-acceptance.md)). Сценарий считается принятым, когда PR слит в `main`, CI на точном HEAD зелёный (сборка, JUnit, Room schema, GMS scan, синхронизация дизайна) и независимое ревью пройдено. Отдельной стадии «проверено на телефоне» нет.

**Проверка на устройстве остаётся инструментом диагностики.** Когда телефон подключён по ADB, исполнитель может поставить подписанную Stable Preview и разобрать конкретный дефект:

- устанавливать **подписанную** `app.enotone.android.preview` поверх предыдущей, не удалять приложение и данные; `.preview.rN` для этого не используется;
- **не** запускать полную переиндексацию и реальный выход ради проверки — только по отдельному решению владельца;
- снимать `logcat` и скриншоты для разбора; в Git и Issue — только обезличенные числа и коды ошибок, без имён файлов, путей, ETag и учётных данных.

**Как сообщать о найденном дефекте.** Владелец сообщает о глюке — заводится Issue с меткой `bug`. Исправление идёт общим порядком: ветка, тесты, CI точного HEAD, ревью, merge.
