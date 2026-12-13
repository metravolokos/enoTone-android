# CHANGELOG

## UNBIND-BOUND — `bound` в `PlaybackConnection` больше не врёт при неудачном `unbindService` (2026-12-13)

Три сайта `runCatching { context.unbindService(connection) }` + безусловный `bound = false` (`reattach`, `rebind`, `disconnect`) глотали исключение и затем лгали: система могла ещё держать регистрацию, следующий `bindService` падал, а `connect()` возвращался рано по живому тикеру — UI оставался отключённым (#258 наоборот). Сведены в `dropBinding()`: он возвращает, реально ли отвязка удалась; при неудаче `bound` остаётся true, `ticker` всё равно снимается, `service` и snapshot чистятся всегда. `connect()` больше не пропускает `bindNow()` по флагу, который мог соврать. Поведенческий тест `PlaybackUnbindBoundTest` (Robolectric, `RecordingContext` с бросающим `unbindService`): после неудачного unbind `disconnect()` чистит snapshot, а следующий `connect()` снова вызывает `bindService`; `reattachForced()` после неудачного unbind перевязывает. Быстрый цикл зелёный (`:app:assembleDebug testDebugUnitTest` — BUILD SUCCESSFUL; `sync_android.py --check` — 62 файла). Снимает 3 из 7 боевых Kotlin 2.5.0 предупреждений (`PlaybackConnection.kt:283/303/363`); остальные 4 — не про bound, отдельная Issue.

## DOCS-SYNC — STATUS и KNOWN_ISSUES приведены к перечню долгов (2026-12-13)

Сверка трёх документов с классификацией долгов (54 пункта): в `docs/STATUS.md` добавлен раздел «Открытые работы» (незакрытые P3: #299 требует ADR, #296 ждёт замер FPS, #266 отложен владельцем; статус Dependabot #278–#281/#277 остаётся в пункте DEPS-01) и строка об отложенном владельцем Paging (ADR-0087, возврат — отдельное ADR при росте медиатеки) — в английском зеркале `docs/en/STATUS.md` раздел «Open work» уже был, в русском каноническом отсутствовал. В `docs/KNOWN_ISSUES.md` строке 27 (очистка обложек: нечитаемый `ref-*.txt` пропускает удаление всех мастеров-сирот) добавлен класс R из классификации (fail-closed; merge/CI не блокирует — единственный открытый дефект класса R). Дубликатов не выявлено: 11 подтверждённых дефектов, отложенные решения (LICENSE M6-0/8, единый HTTP-стек, фазы C/D, Wi-Fi-only), 378 замечаний detekt в baseline и 9 предупреждений Kotlin 2.5.0 (7 в боевых исходниках, включая `runCatching`-глушение `unbindService` в `PlaybackConnection.kt:283/303`) уже отражены в `KNOWN_ISSUES.md:20/27-28/34-37/47/49/52-56`, статусы #266/#296/#299 — в разделе «Решения по вопросам #273, #274 и #266» ниже. Код не изменён, срез `9286c575` не сдвинут (состояние долгов проверено на нём).

## AGENTS-PROCESS — процесс агентской разработки передан оркестратору

Из `AGENTS.md` удалён раздел 6: §6.1 (распределение ролей Explorer/Designer/Fixer), §6.2 (обязательное ревью Oracle до коммита) и §6.3 (соразмерность процесса). Эти предписания принадлежали стороннему оркестратору и дублировали работу ведущего агента сессии: §6.2 требовал независимого ревью перед каждым коммитом, из-за чего проверка выполнялась дважды, а §6.1 фиксировал роли, которых в проекте больше нет. Раздел заменён одной строкой: процесс ведёт оркестратор. Единственный пункт §6.2, не дублировавшийся в других разделах, — сквозная целостность (новый параметр доводится от источника до всех потребителей, а не до первого места, где понадобился) — сохранён одной строкой в §3. §1–§5 в остальном не изменены и обязательны для любого исполнителя — структура модулей, жёсткие ограничения, цикл проверки, документация и сборка. Кода и поведения приложения задача не касается.

## DOCS-SNAPSHOT — оперативные срезы подняты до `main` `9286c575`

Шапки `STATUS`, `KNOWN_ISSUES`, `ROADMAP`, `ARCHITECTURE`, `CURRENT_DECISIONS`, индекса ADR, `archive/QUEUE`, `WEBDAV_SOURCES_RESEARCH` и четырёх зеркал `docs/en` (`STATUS`, `KNOWN_ISSUES`, `QUEUE`, `ARCHITECTURE` — у остальных документов зеркал нет) получили срез `2026-12-11` / `9286c575` вместо `2026-12-01` / `2cd05a93` — прошлый срез отстал на три слияния (#332, #334, #335). В `STATUS.md` исправлено ложное утверждение: открыты Dependabot `#278–#281`, а `#277` закрыт переходом на Kotlin 2.5.0 / KSP 2.3.15. В `tools/update_doc_snapshots.py` запись ведётся с `newline="\n"`: прежний `write_text()` на Windows превращал весь файл в CRLF, что расходилось с `* text=auto eol=lf` из `.gitattributes`. Изменений кода и поведения нет.

## KOTLIN-250 — Kotlin 2.5.0 и KSP 2.3.15 вместе с пином компилятора (закрывает Dependabot #333)

Kotlin 2.4.21 → **2.5.0**, KSP 2.3.13 → **2.3.15** одной поставкой: версия KSP привязана к Kotlin, и `.github/dependabot.yml:14-17` уже объявляет их общей группой. В `.github/workflows/ci.yml` добавлен обязательный SHA-256 пин `kotlin-compiler-embeddable` 2.5.0 (`16f38927…5b81`, ADR-0098) — без него PR #333 падал на шаге проверки компилятора; документация о текущем тулчейне приведена в соответствие, поведение приложения не менялось.

## DOCS-SYNC — оперативные срезы и зеркала `docs/en` приведены к `main` `2cd05a93`

`tools/update_doc_snapshots.py` поднял срезы `STATUS`, `ROADMAP`, `KNOWN_ISSUES`, `ARCHITECTURE` и индекса ADR до `2cd05a93` (2026-12-01); вручную обновлены `CURRENT_DECISIONS` (у него другой формат строки, скрипт её не видит), `QUEUE` (3 открытые задачи, #311 и #317 закрыты), `WEBDAV_SOURCES_RESEARCH`, `DESIGN_PLAN` и корневой `README`. В `docs/en` синхронизированы `STATUS`, `KNOWN_ISSUES`, `QUEUE` и `ARCHITECTURE`; заодно исправлены устаревшие «272 строки» на 285 в `en/STATUS` и `en/README`. `en/TESTING` и `en/MODULE_MAP` остались на `bfd1452b`: их русские источники не менялись с прошлого docs-sync (#323). Изменений кода нет.

## LIB-VM-SINGLE — один активный `LibraryViewModel` на текущую папку (Issue #317)

`rememberLibraryViewModel` больше не оставляет прежний экземпляр в Activity `ViewModelStore` при смене папки: ViewModel'и медиатеки живут в одном Activity-scoped `LibraryViewModelHost`, который при смене ключа (email/password/endpoint) очищает свой store — старый экземпляр получает `onCleared()`, его `viewModelScope` отменяется, и он перестаёт читать Room на каждой ревизии. Ключ `libraryViewModelKey`, поведение того же аккаунта и переживание смены конфигурации не изменились. Покрыто Robolectric/Compose lifecycle-тестом `LibraryViewModelHostTest`: смена ключа освобождает прежний экземпляр, посторонняя рекомпозиция его переиспользует. Issue [#317](https://github.com/metravolokos/enoTone-android/issues/317).

## DETEKT-APP — 13 находок detekt в :app (Issue #328)

Убраны пред-существующие находки detekt в `:app` (baseline не входил), делавшие `:app:detekt` красным на `main`; поведение не менялось. `AccountSettingsViewModel` — сложное условие `onProviderChanged` вынесено в `allowsSourceEdit()`, два подряд `try/catch` входа объединены в `persistAcceptedLogin(...)` с прежним порядком «сервис → хранилище» и теми же кодами ошибок. `ArtistArtworkRepository` — `TooManyFunctions` и 7× `ReturnCount` подавлены точечно с обоснованием, magic numbers вынесены в `WEBP_QUALITY`/`HEX_RADIX`/`LOCK_SHARD_HEX_CHARS`. Тест `AccountSettingsViewModelTest` разделён на два файла с общим `FakeAccountSettingsGateway` (LargeClass); все 33 проверки сохранены. Issue [#328](https://github.com/metravolokos/enoTone-android/issues/328).

## DETEKT-CORE-SOURCES — 31 находка detekt в :core (Issue #326)

Убраны пред-существующие находки detekt в `:core`, не входившие в baseline и делавшие `:core:detekt` красным на `main`. Четыре файла, поведение не менялось:
- `CloudProvider` — `normalizedOrNull`/`accountKeySourceOrNull` переведены с ранних `return` на `when`/одно условие (ReturnCount).
- `FlatLibraryWebDavClient` — код 404 вынесен в константу `HTTP_NOT_FOUND` (MagicNumber).
- `WebDavImageDownloader` — `download`/`exchange` разложены на `knownOversize`/`openConnection`/`exchangeCatching`/`hasIdentityEncoding`/`bodyOutcome`; чтение тела вынесено в top-level `readBoundedBody`/`copyBounded` (LongMethod, CyclomaticComplexMethod, NestedBlockDepth, ReturnCount, LoopWithTooManyJumpStatements); тайм-ауты, размер буфера, границы ETag и control-символов вынесены в константы (MagicNumber, LongParameterList через удалённый неиспользуемый `maxBytes`); поправлено форматирование (SpacingAroundKeyword, SpacingBetweenDeclarationsWithComments).
- `ArtistCoverListingParser` — решение по каждому `<d:response>` вынесено в `CoverEntryClassifier` (`EntryDecision`), `endElement`/`consume` разложены на короткие методы (CyclomaticComplexMethod, NestedBlockDepth, ComplexCondition, LongMethod); порты 443/80, control-граница и `{".", ".."}` — константы (MagicNumber); поправлено форматирование.
Тесты `:core` (66) и `:data` зелёные; `ArtistCoverListingParserTest`, `CloudProviderTest`, `FlatLibraryWebDavClientTest` без изменений. Добавлен постоянный тест `WebDavImageDownloaderTest` (8 кейсов на MockWebServer: `Absent`/`TooLarge`/`Failed`/`Downloaded`, префлайт по размеру, `If-Match` только для strong ETag) — ранее у класса не было ни одного теста. Оставшийся долг detekt в `:app` (13 находок) — отдельная Issue. Issue [#326](https://github.com/metravolokos/enoTone-android/issues/326).

## DETEKT-ARTCOVER — 11 находок detekt в :data (Issue #325)

Убраны пред-существующие находки detekt, пришедшие с PR #321 (ADR-0107): `:data:detekt` был красным на `main` (baseline их не содержал). `ArtistCoverNames.normalize/variants` — снижено число `return` (ReturnCount), маски и сдвиги нибблов вынесены в константы (MagicNumber); `ArtistCoverRegistry` — разбор строки реестра вынесен в отдельный top-level `ArtistCoverRegistryCodec` (снял `CyclomaticComplexMethod` у `read` и `LoopWithTooManyJumpStatements`), сравнение версий `sameVersion` разложено на короткие предикаты (`ReturnCount`, `CyclomaticComplexMethod`). Поведение не изменялось: `ArtistCoverRegistryTest` и `ArtistCoverNamesTest` прошли без правок. Оставшийся долг detekt в `:core` (31 находка, файлы PR #320/#321) — отдельная Issue. Issue [#325](https://github.com/metravolokos/enoTone-android/issues/325).

## D4c-fix-followup — строгий разбор `Last-Modified` (Issue #311)

`OfflineTrackCatalog.parseHttpDate` разбирал HTTP-дату `Last-Modified` через `DateTimeFormatter.RFC_1123_DATE_TIME` со стандартным `ResolverStyle.SMART`, из-за чего невозможная календарная дата (`Mon, 31 Nov 2026 08:00:00 GMT`) молча нормализовалась в выдуманную (`2026-11-30`) вместо `null`. Теперь форматтер применяется со `ResolverStyle.STRICT`, поэтому невозможная дата даёт `DateTimeParseException` → `null`; корректные даты и пустые/битые значения не меняются. Добавлен поведенческий кейс в `OfflineTrackCatalogTest` (`31 Nov` → `sourceModifiedEpochMs == null`), красный на прежнем коде. Схема Room, правило `firstSeenEpochMs` и сортировки не затронуты. Issue [#311](https://github.com/metravolokos/enoTone-android/issues/311).

## Логотипы облачных провайдеров в карточке «Облако» (2026-11-29)

В правом верхнем углу карточки «Облако» вместо названия сервиса показывается логотип выбранного провайдера (Mail.ru Cloud / Яндекс.Диск); доступное имя — название сервиса. Логотипы предоставлены владельцем (SVG), мастера и векторные drawable — в `design/assets/providers/`: прозрачный фон, цвет — `accentText`, у тарелки три оттенка (25/55/100 %), у облака внутренняя заливка `surface2` (чуть светлее/темнее фона). Перенос в приложение — только `design/tools/sync_android.py`.

## DOCS-SYNC — документация приведена к `main` `bfd1452b` (2026-11-30)

Оперативные срезы (STATUS, ROADMAP, CURRENT_DECISIONS, DECISIONS/README, ARCHITECTURE, KNOWN_ISSUES, WEBDAV_SOURCES_RESEARCH, QUEUE, README, PLAYBACK_QUEUE и английский набор `docs/en/`) приведены к текущему `main` `bfd1452b`, версия `0.6.2`. Отмечены слитые #316 (SOURCES-A1), #318 (схлопывание 11 модулей в 4), #320 (SOURCES-B Яндекс.Диск), #321 (ARTCOVER, ADR-0107) и #322 (логотипы провайдеров); закрыт #313; добавлены открытые #311 и #317 (новых открытых задач — 5). В индекс ADR добавлена строка 0107 (падавший `tools/check_adr_index.py` снова зелёный). Удалены устаревшие разделы про незалитые Draft PR D6 (все слиты), поправлены битые относительные ссылки QUEUE после переноса в `docs/archive/` и раздел «не переведено» в `docs/en/README.md`. Отдельно исправлен дрейф `docs/en/WORKFLOW.md`: §7–§8 описывали старый набор обязательных документов на PR (STATUS/SCENARIOS/REQUIREMENTS/ADR-индекс) вопреки `AGENTS.md` §4 («только CHANGELOG и KNOWN_ISSUES») — приведены к действующему процессу, шапка помечена как сводка, а не дословный перевод; устаревшее «136 сценариев» в `docs/en/TESTING.md` убрано. Код не изменён.

## ARTCOVER — обложки исполнителей из папки ArtistCover (ADR-0107, 2026-11-29)

Реализовано: портреты исполнителей для иконок в списках и шапки страницы берутся из единственной служебной подпапки корня медиатеки `ArtistCover` — плоские `<Имя исполнителя>.jpg/.jpeg/.png`, фактический формат определяется декодером по байтам («PNG, переименованный в .jpg», принимается). Один дополнительный PROPFIND `Depth: 1` при обновлении, файловый инкрементальный реестр без Room, мастер WebP ≤512 px в постоянном `filesDir/enotone-artist-artwork-v2` без LRU, режимы ON_DEMAND/AUTO_AFTER_IMPORT как у альбомных обложек, SignOut и ручная очистка учитывают новый каталог. Плейсхолдер — прежний `EnoLetterAvatar`, подмены обложкой альбома нет. Поведенческие тесты `:core`/`:data`/`:app` зелёные; ревью Oracle — APPROVED. Приёмка — по [ADR-0104](docs/DECISIONS/ADR-0104-auto-acceptance.md): merge при зелёном exact-HEAD CI.

## SOURCES-B — Яндекс.Диск как второй облачный источник (ADR-0106, 2026-11-28)

На первом входе появился выбор сервиса «Облако Mail.ru» / «Яндекс.Диск»; папка обязательна для всех сервисов и больше не подставляется. Яндекс использует `webdav.yandex.ru`, логин без обязательного `@` и пароль приложения; сохранённый origin восстанавливается при повторном входе, выбранный сервис виден в карточке «Облако». Capability-probe [tools/probe_webdav.py](tools/probe_webdav.py) на `webdav.yandex.ru` — PASS: точные `206`/`Content-Range`, strong ETag, `If-Range`, стабильный листинг. Логотипы провайдеров ждут ассетов `design/` (`design-needed`).

## Правила оркестрации агентов и обязательное ревью Oracle в `AGENTS.md` (2026-11-28)

В `AGENTS.md` добавлен раздел 6: закреплено распределение задач между Explorer (read-only поиск и чтение), Designer (UI/Compose/темы) и Fixer (точечная реализация по плану), а также обязательное ревью Oracle (`git diff main`) перед коммитом и PR с проверкой сквозной целостности, жёстких ограничений и целостности тестов. Коммит и PR допустимы только после вердикта `APPROVED`.

## SOURCES-A1 — настраиваемая папка Cloud.Mail.ru и вынос endpoint (Issue #313, PR #316, 2026-11-28)

**Было:** корень медиатеки жёстко `/AllMusic` на `webdav.cloud.mail.ru`; хост и путь зашиты сторожевыми проверками минимум в семи местах.

**Стало:** тип `SourceEndpoint` (`:core:model`) описывает источник; пользователь задаёт папку в «Настройках» и на экране первого запуска; менять можно только до входа, смена источника — через «Выйти» → повторный вход. Вход хранится в envelope **v2** (v1 читается как Mail.ru `/AllMusic` без миграции данных). Диагностика строит probe из источника, пользовательский путь не попадает в метку. Идентичность трека не меняется (`sourceKey = sha256(email)`); endpoint-aware ID отложен. Новые поведенческие тесты `SourceEndpointTest`, `ConfigurableSourceListingTest`, `ConfigurablePlaybackTargetTest`; detekt без роста baseline. Issue [#313](https://github.com/metravolokos/enoTone-android/issues/313), [PR #316](https://github.com/metravolokos/enoTone-android/pull/316).

## Источники музыки: принят ADR-0106 и исследование (2026-11-28)

Исследованы возможности расширения источников музыки: настраиваемая папка Cloud.Mail.ru, Yandex.Disk, локальные файлы. Добавлены [WEBDAV_SOURCES_RESEARCH](docs/WEBDAV_SOURCES_RESEARCH.md) (инвентаризация хардкода host/path, карта идентичности и персистентности, матрица WebDAV-провайдеров, протокол capability-probe, нужные терпимости, фазовый план) и [ADR-0106](docs/DECISIONS/ADR-0106-source-endpoint-model.md) (endpoint-модель + типы источников, Вариант 1). Решение владельца 2026-11-28: фазово, начиная с A1 (настраиваемая папка Mail.ru + вынос endpoint); идентичность в A1 не меняется, endpoint-aware library ID отложен. Первый срез — Issue #313. Обновлены индекс ADR, CURRENT_DECISIONS и строка R-6.1b. Код не изменён.

## BUG-cache-test-flake: детерминированный тест очистки аудиокэша при выходе (#314)

Флейк `SignOutClearsTransientCacheTest` в CI имел не тайминговую, а **методическую** причину. Тест вызывал `service.stopPlayback()`, который каталог кэша **не удаляет**: удаление живёт в `stopPlaybackAndEraseData()` и перенесено туда в #288 (FAIL-CLOSED-SIGNOUT), где `TransientMediaCache.deleteDirectory` из `stopPlayback()` был убран. Поэтому тест проходил лишь случайно — через побочный `temporaryCache?.close()`, зависящий от асинхронного `prepareTransientCache()`, — а на нагруженном раннере падал по фиксированному дедлайну 5 с. Исправление: тест вызывает настоящий путь выхода `stopPlaybackAndEraseData()` и ждёт его `CompletableFuture` детерминированно (без `Thread.sleep`), а фоновое создание кэша нейтрализуется штатным швом `setTransientCacheOverrideForTests` (в продакшене `null`). Мёртвый `TransientMediaCache.deleteDirectory` (вызовов не осталось после #288) удалён. Поведение очистки при выходе (ADR-0080) не менялось; продакшн-код затронут только удалением неиспользуемого метода. Локально: 5/5 прогонов целевого теста, полный `:app:testDebugUnitTest` + `lintDebug` + `detekt` зелёные; `python -m unittest discover -s tools` — 76/76.

## SIMPLIFY — 4 модуля, удаление Roborazzi и упрощение CI (2026-11-28)

`:core:*` (`model`/`database`/`network`/`ui`), `:data:*` и все `:feature:*` схлопнуты в `:app`, `:core`, `:data`, `:playback` (11 → 4 модуля) без переименования Kotlin-пакетов; схемы Room переехали в `core/schemas/`. Roborazzi и все скриншот-тесты, 16 строковых контрактов `tools/test_*_contract.py` и хрупкие motion/layout-тесты удалены; Espresso добавлен явной тест-зависимостью. CI упрощён: release/R8 — только на `main`/dispatch, `detekt` неблокирующий, `lintDebug` блокирующий.

## Q3 — очередь до 10 000 и Shuffle с выбранной/текущей песней первой (Issue #302, PR #303, 2026-11-28)

**Было:** ADR-0099 ограничивал активную очередь 100 песнями. Медиатека 3590 треков обрезалась, Shuffle выбирал случайную сотню, а при включении Shuffle текущая песня могла оказаться в середине playback-order.

**Стало:** ADR-0105 возвращает предел 10 000 и сохраняет checkpoint v1. Длинный контекст не режется до 100; Play-all и Shuffle используют весь текущий список/поиск, альбом или исполнителя. `QueueShuffleOrder` строит полную перестановку Fisher–Yates и ставит выбранный трек первым при создании Shuffle-очереди, а текущий — первым при включении Shuffle на экране воспроизведения. Выключение Shuffle возвращает исходный физический порядок. Валидная v1 очередь 3647 восстанавливается целиком; сохранённый `shuffledIndices` авторитетен. Next/Previous, QueueSheet и Play-after-error во время staged наполнения следуют логическому playback-order, включая MediaSession API и repeat-all для одного трека. Target-aware staging загружает bounded chunk целиком из after-tail или physical history без ожидания полной очереди; `StagedPlaylistPlan` временно ведёт sparse timeline и вставляет оставшиеся gap перед ручной правкой (contiguous 10 000 — две операции `addMediaSources`, локальный замер 332 мс вместо 2465 мс). Финальная позиция после native Next сохраняется даже при `onDestroy` во время pending layout.

Issue #300 закрыта как заменённая. Q2 (#193) — удаление/перестановка и скользящая очередь — по-прежнему отменена. Класс риска R: [PR #303](https://github.com/metravolokos/enoTone-android/pull/303) слит squash-коммитом `1e6d1706`; exact-HEAD [CI #46087137999](https://github.com/metravolokos/enoTone-android/actions/runs/46087137999) — success, два независимых ревью — MERGE_PROPOSED.

## D4c-fix — недавние при первом импорте и заголовок экранов «Все» (решение владельца 2026-11-28)

По решению владельца 2026-11-28 исправлены два дефекта D4c. **Первый импорт:** секции «Недавно добавленные» были пусты, потому что `LibrarySnapshotPlanner` осознанно оставляет `firstSeenEpochMs = null` для всей медиатеки первого импорта (ADR-0085), а `RecentlyAddedPlanner` такие строки отбрасывал. Теперь порядок «недавних» берётся как `firstSeenEpochMs ?: sourceModifiedEpochMs`, где `sourceModifiedEpochMs` — уже сохранённая дата файла с сервера (`Last-Modified`), разобранная в `OfflineTrackCatalog` (RFC 1123; пустая/неразобранная дата → `null`). Схема Room и правило `firstSeenEpochMs` не изменены, БД не перезаписывается; строки без обеих дат по-прежнему исключаются. **Экран «Все»:** заголовок Unbounded 30 sp с `maxLines = 1` обрезался в «Недавно добавле…»; заменён одним словом «Добавленные» (`home_recently_added_title`), вид и количество несёт уже существующая строка счётчика ниже («50 альбомов» / «9 песен»). Подтверждено на устройстве (Huawei, Stable Preview #1264) до правки — обрезка на обоих экранах. Новые поведенческие JUnit (`RecentlyAddedPlannerTest`, `OfflineTrackCatalogTest`), обновлены `LocalizedUiResourcesTest` и четыре Roborazzi PNG экранов «Все» в обеих темах; локально зелёные `:app:assembleDebug testDebugUnitTest lintDebug detekt` и Roborazzi verify.

## BUG-SEEK: синхронизация итогов приёмки (#304)

`STATUS` и `SCENARIOS` приведены к состоянию после merge: [PR #305](https://github.com/metravolokos/enoTone-android/pull/305), squash-коммит `2cba4ee5604d0f9ced58265271eaf367c13de341`, post-merge [CI 46080925501](https://github.com/metravolokos/enoTone-android/actions/runs/46080925501) — success. PLAY-04, REST-03 и REST-06 получили ссылки на PR и прогон в «Последнем результате».

## BUG-SEEK: линейка перемотки не теряет известную длительность (#304)

**Было:** `Slider` блокировался, когда Media3 временно возвращал `TIME_UNSET` для текущего progressive source. Отображаемая длительность имела fallback только для восстановленного трека, а `canSeekCurrent()` и `seekToFraction()` использовали сырое `player.duration`; checkpoint мог записать `0`. Запуск новой песни пересоздавал источник и потому выглядел как лечение.

**Стало:** `PlaybackDurationMemory` запоминает последнюю положительную длительность только для того же `mediaId`, обновляется непосредственно на событиях Media3 и используется единообразно для UI, seek-проверки, цели перемотки и checkpoint. Новый queue, restore и Stop явно очищают или заполняют это состояние; seek по-прежнему требует `COMMAND_SEEK_IN_CURRENT_MEDIA_ITEM`.

**Тесты:** `PlaybackDurationMemoryTest` (5), `PlaybackSeekPolicyTest.seekRequiresBothMedia3CommandAndEffectiveDuration`, `QueueDurationServiceTest.knownDurationSurvivesRealMedia3ReprepareAndCheckpoint`, `QueueDurationServiceTest.restoredDurationStaysScopedToItsTrackWhileMedia3DurationIsUnset`, `NowPlayingUiTest.sliderFollowsSeekAvailabilityAndNeverSeeksWhileDisabled`. Issue [#304](https://github.com/metravolokos/enoTone-android/issues/304), [PR #305](https://github.com/metravolokos/enoTone-android/pull/305).

## Решения по вопросам #273, #274 и #266 (2026-11-27)

**#273 — foreground-служба на паузе держит соединение: норма.** Наблюдение диагностики (`isForeground=true`, `am stopservice` отклоняется, MediaSession жива) — штатное поведение `MediaSessionService`. Ограничивать время жизни FGS не будем: это противоречит цели «музыка в фоне», а Android 15+ ограничивает такие службы сам. Следствие уточнено по частям: молчаливый `bindService` **достижим без `force-stop`** (ограничение запуска FGS или падение службы при инициализации — см. `PlaybackConnection.kt:298-301`), поэтому тесты #258 и его backoff защищают реальный путь и удалять их нельзя; недостижима только половина `onServiceDisconnected`/`onBindingDied`. Обе задачи слиты (#297, `ee13a15c`). Записано в `CURRENT_DECISIONS`, Issue закрыт.

**#274 — внешний `OPEN_NOW_PLAYING` получил `singleTop`.** `onNewIntent` extra уже обрабатывал, но в манифесте не было `launchMode`, поэтому `am start` создавал второй экземпляр Activity, extra потреблялся новым `onCreate`, и видимый экран не менялся. Добавлен `launchMode="singleTop"`; тест `MainActivityIntentTest.activityDeclaresSingleTopSoExternalRequestsReachOnNewIntent` падает без него (`expected:<1> but was:<0>`). Уведомление и пользовательский путь не меняются.

**#266 разобран.** Взяты два пункта, остальные отложены:

| Пункт | Решение | Куда |
|---|---|---|
| П-3 — сортировка и фильтры | взят, требует ADR (порог AUDIT_PROTOCOL §4) | [#299](https://github.com/metravolokos/enoTone-android/issues/299) |
| П-10 — объяснение лимита 100 | взят, но не стартовым сообщением: его владелец удалил в #208 | [#300](https://github.com/metravolokos/enoTone-android/issues/300) |
| П-4 (плейлисты), П-5 (офлайн), П-7 (глобальный поиск), П-9 (экспорт диагностики) | отложены | остаются в #266 |

Отложенное не отменено: каждый пункт по-прежнему требует ADR или дизайна, поэтому возврат — новым решением владельца.

## Инвалидация обложки больше не отменяется legacy-кэшем (#292)

**Было:** `invalidate()` удалял только постоянную ссылку `filesDir/enotone-artwork-v2/ref-<hash>.txt`. Legacy-кэш `cacheDir/enotone-artwork-v2` хранит собственную `ref-<hash>.txt`, а `migrateLegacy()` вызывается на каждом чтении и загрузке. Если файл на сервере заменён при совпавших ETag и размере, следующий запрос находил legacy-ссылку, декодировал старый мастер и вызывал `storeMaster` — пользователь видел **старую** обложку без сетевого запроса. Инвалидация отменялась миграцией.

**Стало:** `invalidate()` удаляет legacy-ссылку, а если удалить её не удалось — ставит tombstone `forget-<hash>.txt`. `migrateLegacy()` не воскрешает ключ с tombstone, `storeMaster()` снимает tombstone только после успешной записи свежей ссылки, поэтому инвалидация живёт до первого успешного обновления и переживает перезапуск процесса.

**Пункт 3 Issue — account-scoped cleanup.** `AccountArtworkFileCleanup` принимает legacy-каталог: `survivingReferences()` теперь смотрит ссылки **обоих** хранилищ, поэтому мастер, на который ссылается только legacy, не удаляется как сирота. Удаление ссылок аккаунта чистит и legacy-ссылку, и tombstone по текущим ключам аккаунта; ошибка удаления маркера больше не игнорируется, потому что переживший маркер заблокировал бы обложку этого аккаунта навсегда после повторного входа.

**Tombstone только как запасной путь.** Маркер пишется, лишь когда legacy-ссылку не удалось удалить; при успешном удалении маркер не создаётся, поэтому здоровый кэш не накапливает `forget-*.txt` в постоянном хранилище. `storeMaster()` снимает маркер только после успешной записи ссылки — иначе состояние «мастер есть, ссылки нет, маркера нет» снова открыло бы миграции дорогу к устаревшей копии.

**Тесты:** `ArtworkInvalidateLegacyTest` (3) на реальном `ArtworkPreviewRepository` под Robolectric с `@GraphicsMode(NATIVE)`, потому что без него `BitmapFactory` не декодирует WebP и миграция не исполняется. Тесты вызывают настоящий `migrateLegacy`: с маркером восстановления нет, без маркера — есть (это доказывает, что дело именно в гейте, а не в сломанной миграции). Третий проверяет, что удаляемая legacy-ссылка не оставляет маркер. `AccountArtworkFileCleanupTest` дополнен двумя случаями. Удаление гейта роняет тест.

[PR #298](https://github.com/metravolokos/enoTone-android/pull/298), Issue [#292](https://github.com/metravolokos/enoTone-android/issues/292).

## Восстановление плеера без тупика, один reload, честные документы (#258)

**Было (п.1):** после таймаута `bind` соединение уже переподключалось (это исправлено раньше, аудит устарел), но оставался тупик: `retryCurrent()` при `service == null` возвращал `false`, а `PlaybackErrorSheet` закрывается только по `true` — кнопка «Повторить» не делала ничего. Кроме того, повторный `bind` шёл с фиксированным интервалом 3 с без ограничения.

**Стало (п.1):** при отсутствии службы «Повторить» вызывает `bindService` заново и возвращает фактический результат: лист закрывается только когда подключение действительно запрошено. Возврат `true` без действия был бы хуже исходного тупика — он маскировал бы отказ. Повторный `bind` идёт с backoff (0/1/4/10/30 с, дальше шаг повторяется), счётчик сбрасывается при успешном подключении и в `disconnect()`.

**Было (п.2):** `onConfirmAlbumRefresh` вызывал `reload()` и сразу `LibraryDataRevision.bump()`. Ревизия доходит до собственного коллектора вьюмодели, поэтому одно обновление альбома давало два чтения каталога.

**Стало (п.2):** остался только `bump()` — он нужен и плееру. Одно обновление альбома читает каталог один раз.

**Было (п.4):** `REQUIREMENTS.md` утверждал «detekt пока не блокирует», `ROADMAP.md` — «уже блокирует». Факт: `ignoreFailures = false`, шаг CI «detekt + ktlint rules (blocking, with baseline)».

**Стало (п.4):** `R-9.1` в `REQUIREMENTS.md` и `AGENTS.md` §6 приведены к факту: detekt блокирует CI с базовой линией, которая может только сокращаться. `PLAY-11` в `SCENARIOS` дополнен новой семантикой «Повторить» и именем нового теста.

**Пункт 3 вынесен в [#296](https://github.com/metravolokos/enoTone-android/issues/296):** жадное построение планов артистов требует замера FPS, а приёмка по ADR-0104 — только автоматическими проверками. Оптимизировать до замера значило бы чинить по догадке.

**Тесты:** `PlaybackRetryReconnectsTest` (2) на реальном `AndroidPlaybackConnection` под Robolectric — считает вызовы `bindService` и падает на прежнем поведении (`expected:<2> but was:<1>`, `expected:<false> but was:<true>`); `PlaybackConnectBackoffTest` (3) на шагах backoff; `an album refresh reloads the catalog once` в `LibraryViewModelTest`, падающий при возврате двойного вызова (`expected:<2> but was:<3>`). [PR #297](https://github.com/metravolokos/enoTone-android/pull/297), Issue [#258](https://github.com/metravolokos/enoTone-android/issues/258).

## Первый запуск больше не врёт «Всё готово», медиатека видит файлы без тегов (#257)

**Было (H-2):** `IndexingRunner` считал ошибкой только `AUTH_REJECTED`, `RETRY_BACKOFF` и `NO_PROGRESS`, а всё остальное — включая `SESSION_BATCH_LIMIT` и `SESSION_TIME_BUDGET` — превращал в `COMPLETE`. Первый запуск по `indexingComplete` показывал `DONE`, не проверяя `remaining > 0`. При 80 пачках или четырёхчасовом лимите пользователь видел «Всё готово» над непрочитанной библиотекой.

**Стало (H-2):** лимиты сессии переводятся в `PAUSED` — это состояние первый запуск уже умеет возобновлять с чекпоинта (`canAutomaticallyRetryFirstRunImport` возвращает `true` для `PAUSED`). Ошибки остаются `ERROR`, исчерпанная библиотека — `COMPLETE`. Эффект автозапуска сбрасывает одноразовый флаг `started`, когда прогон приостановлен лимитом, и возобновляет его; защита от цикла — возобновление только если `attempted` вырос. Дополнительно `DONE` теперь требует `pendingTagCount == 0`: терминальное состояние с необработанными строками возвращает на экран индексации.

**Было (M-4):** `LibraryRefreshPolicy.indexingChanged` учитывал только `savedWithTags`, игнорируя `completedWithoutTags`. Терминальный `COMPLETE` публикуется с `terminating = true`, поэтому `active` остаётся истинным и переход «активно → завершено» не обнаруживался до `onDestroy`.

**Стало (M-4):** учитываются оба вида успешной обработки; ревизия публикуется на самом переходе `RUNNING → терминальное`, не дожидаясь уничтожения службы.

**Тесты:** 33 в четырёх классах. Лимит пачек и лимит времени дают `PAUSED`, `AUTH_REJECTED` — `ERROR`, исчерпанная библиотека — `COMPLETE`, неизвестный код и `NETWORK_POLICY` — `PAUSED`; пауза пользователя сохраняет код `PAUSED` и не возобновляется; терминальный снимок с `terminating = true` обновляет ревизию; 500 треков без тегов считаются шагом; терминальное состояние с непрочитанными строками не показывает `DONE`. На коде `main` `4418fe94` падают семь новых тестов (проверено откатом), три — регрессионные стражи. [PR #295](https://github.com/metravolokos/enoTone-android/pull/295), Issue [#257](https://github.com/metravolokos/enoTone-android/issues/257).

## Гонка отмены prefetch: загрузка больше не стартует после отмены (#255)

**Было:** `TransientMediaCache.prefetchNext` проверял билеты, затем создавал writer, публиковал его в `activeNextWriter` и только потом вызывал `cache()`. `cancelNext()` увеличивает `nextGeneration` и отменяет `activeNextWriter` — но отмена, пришедшая между проверкой и публикацией, заставала поле пустым: отменять было нечего, и загрузка стартовала после смены трека или Stop. `stopCurrent()` вызывает `cancelNext()`, поэтому Stop попадал в то же окно.

**Стало:** после публикации writer билеты проверяются повторно через `TransientCachePolicy.ticketStillValid`, и при расхождении writer отменяется **до** `cache()`. Условие вынесено в чистую функцию политики, поэтому проверяется без Android-зависимостей; `prefetchCurrent` не менялся — там writer публикуется до `enqueue` и отмена его всегда видит.

**Тесты:** `TransientCachePrefetchCancelRaceTest` — 5 случаев на предикате; `PrefetchCancelDuringWindowTest` — интеграционный тест на настоящем `TransientMediaCache` под Robolectric, который открывает окно детерминированно через фабрику upstream и проверяет, что при отмене внутри окна поток не открывается вовсе. Мутация (удаление проверки `nextGeneration`) роняет два случая предиката; удаление повторной проверки в `prefetchNext` роняет интеграционный тест с `expected:<0> but was:<2>`.

**Тонкость, стоившая двух попыток:** проверку в интеграционном тесте нужно делать **до** `close()`. `close()` вызывает `stopCurrent()` → `cancelNext()`, который отменяет writer и маскирует отсутствие повторной проверки — первая редакция теста проходила и без исправления.

**Про отброшенный подход:** сначала был написан потоковый тест-харнесс с латчами, повторяющий логику копией. Он отброшен: копия не связана с продакшн-кодом, поэтому оставалась зелёной и при удалённом исправлении — то есть давала ложную уверенность. [PR #294](https://github.com/metravolokos/enoTone-android/pull/294), Issue [#255](https://github.com/metravolokos/enoTone-android/issues/255).

## Очередь и KNOWN_ISSUES приведены в соответствие с GitHub (#292)

Уборка после слияния #254: `docs/QUEUE.md` числил закрытыми-наоборот — четыре задачи волны 2 (#263, #264, #265) и класс R #256 значились открытыми, хотя их PR (#283, #284, #285/#287, #288/#289) уже в `main`. Срез обновлён на `main` `4befe126`, волна 2 помечена закрытой (открытым остаётся только вопрос #266), в волне 3 записан закрытый #254 и добавлен новый #292.

Строка `docs/KNOWN_ISSUES.md` про legacy-копию обложки ссылалась на закрытый #256, который этот случай не покрывал. Дефект проверен на текущем коде: `invalidate()` удаляет только постоянную ссылку (`ArtworkPreviewRepository.kt:363`), а `migrateLegacy()` (`:563-574`) восстанавливает legacy-копию при следующем запросе. Заведён [#292](https://github.com/metravolokos/enoTone-android/issues/292), обе языковые ссылки перенаправлены на него.

Английский комплект синхронизирован: `docs/en/QUEUE.md` и `docs/en/KNOWN_ISSUES.md`.

## Бюджет восстановления очереди: рабочий лимит и честный тест (#254)

**Было:** `PlayerViewModel.maybeRestore()` обнулял `restoreAttempts = 0` перед каждой попыткой, поэтому `MAX_RESTORE_ATTEMPTS` не ограничивал ничего. Тест `restoreStopsRetryingAfterBudgetSoPersistentFailureDoesNotSpin` эмитил 10 одинаковых `PlaybackSnapshot(connected = true)`; `MutableStateFlow` схлопывает равные значения, коллектор не срабатывал ни разу — повтора не было вообще, а утверждение `reads <= 4` проходило при полностью сломанном бюджете.

**Стало:** единственный владелец повторов `restoreJob` с тремя раундами и backoff 1 с / 4 с. Исходы классифицированы: терминальные удерживают заявку, транзиентные расходуют раунд; исчерпание публикует `RESTORE_BUDGET_EXHAUSTED` (новое значение `QueueRestoreCode`). Бюджет перевзводится при переподключении службы и при новой ревизии медиатеки; событие, пришедшее во время раунда, запоминается и переигрывается после его завершения, а не теряется. Задание отменяется на всех путях выхода и при смене аккаунта, каталог разрешается в момент выстрела.

**Тесты:** 18 в `PlayerViewModelTest` (было 11). Точное равенство числа чтений вместо диапазона, различные снимки вместо равных. Пять тестов падают на нефиксированном коде; перевзвод доказан отключением одной строки (`expected:<2> but was:<1>` и `expected:<6> but was:<3>`).

**Правка существующих проверок (AGENTS.md §4):** `restoreStopsRetryingAfterBudgetSoPersistentFailureDoesNotSpin` эмитил равные снимки и не исполнял ни одного повтора; `failedRestoreIsRetriedInsteadOfBlockedUntilProcessDeath` переведён с ручной эмиссии на виртуальное время. Поведение под тестами не ослаблено — бюджет стал строже. [PR #291](https://github.com/metravolokos/enoTone-android/pull/291), Issue [#254](https://github.com/metravolokos/enoTone-android/issues/254).

## Выход из аккаунта: fail-closed порядок очистки (#256)

Класс риска R. Внешний аудит нашёл, что выход не гарантировал удаление аудиоданных до очистки Keystore.

**Было:** `stopPlayback()` только ставил очистку в IO-очередь службы, подавлял все ошибки (`catch (_: Exception) { }`) и не закрывал `SimpleCache`. `AccountSignOut` сразу шёл к `markCleanupComplete()` и `deleteCredentials()` — Keystore очищался, пока фрагменты предыдущего аккаунта могли лежать на диске. Шаг PLAYBACK не мог провалиться в принципе, поэтому контракт «ошибка этапа прерывает выход и сохраняет секрет для повтора» был неисполним.

**Стало:** `stopPlaybackAndEraseData()` возвращает `CompletableFuture`, который завершается только после фактического удаления. Порт ждёт его на IO-потоке с таймаутом 30 с, не блокируя main. Ошибка удаления доходит до `AccountSignOutFailure(Step.PLAYBACK)` — vault сохраняется. `SimpleCache` освобождается перед удалением, индекс Media3 (`databases/exoplayer_internal.db`) удаляется через `SimpleCache.delete()`, а не только каталог. `QueueStateFileStore.clear()` проверяет `exists() && !delete()` вместо игнорирования результата.

## Тупик при нечитаемом vault после доказанной очистки (#256)

Второе ревью класса R нашло: если очистка завершилась и маркер `cleanup_confirmed=true` записан, но Keystore-ключ стал нечитаемым (смена PIN, восстановление из backup), `restore()` бросал исключение. Управление уходило в `catch`, гейт `pending && saved == null` не срабатывал, восстановление не вызывалось.

Пользователь видел «Вход сохранён; повторите выход» — ложь: входа нет, кнопки «Выйти» на экране нет, поля ввода выключены. Единственным выходом было «Очистить данные» в настройках Android — вариант, отвергнутый ADR-0103.

Исправлено: в `catch` добавлена попытка `recoverPendingSignOut()` при `pending`. Метод сам проверяет маркер и без доказательства возвращает `false`, сохраняя прежнее fail-closed поведение.


## Два комплекта документации: русский и английский (#277)

Задача владельца: обеспечить наличие двух комплектов документации.

**Проверено сначала:** перевод интерфейса уже существовал — `values/` (272 строки) и `values-en/` (272 строки), 14 plurals в каждом, полное совпадение ключей, кириллицы в английском нет, захардкоженных строк в коде нет. Задача 5 закрыта проверкой, работа не потребовалась.

**Создан `docs/en/`** — английский комплект из 8 документов:

| Документ | Строк |
|---|---|
| README (индекс комплекта) | 30 |
| ARCHITECTURE | 62 |
| MODULE_MAP | 34 |
| TESTING | 75 |
| WORKFLOW | 54 |
| QUEUE | 62 |
| STATUS | 27 |
| KNOWN_ISSUES | 49 |

**Принцип:** русский комплект канонический. В шапке каждого английского файла указана ревизия, с которой сделан перевод. При расхождении верен русский.

**Что не переведено осознанно:** ADR (104 файла — исторические, не редактируются), `SCENARIOS` и `REQUIREMENTS` (внутренний учёт с ссылками на доказательства), `DEVLOG`, `archive/`, протоколы ревью, исходные ТЗ владельца. Причины записаны в `docs/en/README.md`.

Проверено: все внутренние ссылки в `docs/en/` работают, кириллицы нет.

## Исправлена регрессия #270: сообщение о недоступном переходе не показывалось (#271)

Найдено диагностикой на устройстве (сборка #1206).

**Что было сломано.** В #270 Toast заменён параметром-колбэком `onDestinationUnavailable`, но продакшн-хост `AppNowPlaying` в `SettingsScreen.kt` колбэк не передавал — действовало значение по умолчанию `{}`. Toast убран, замены нет: при недоступном переходе пользователь не видел **ничего**. R8 вырезал строку `player_destination_unavailable` из APK как неиспользуемую.

**Почему тесты не поймали.** `NowPlayingActionNavigationUiTest` передавал колбэк руками в harness, то есть проверял контракт, которого в проде не было. Зелёный тест не доказывал пользовательское поведение.

**Исправлено двумя мерами:**
1. `SettingsScreen` передаёт колбэк: сообщение уходит в общий `queueSnackbar` над доком. Строка разрешается в композиции, а не внутри корутины через `LocalContext` — требование lint о configuration-aware чтении ресурсов.
2. **У параметра убрано значение по умолчанию.** Теперь компилятор требует колбэк от каждого вызова: забыть его, как в #270, больше нельзя. Это сильнее теста, потому что регрессия становится ошибкой сборки.

## Мини-плеер, мёртвые нажатия и Snackbar вместо Toast (#262)

**И-1: слой буфера в мини-плеере.** Компонент `EnoMiniPlayer` умел рисовать слой буфера (`buffered: Float?`), но вызов его не передавал — прогресс был «плоским». Теперь `EnoToneMiniPlayer` передаёт `bufferedPositionMs` из снимка. Закрывает принятое решение «тонкий прогресс со слоем буфера».

**И-3: выключенные кнопки объясняют причину.** «Играть»/«Перемешать» до привязки службы были выключены молча. Добавлена строка «Подключаюсь к плееру — кнопки станут доступны через секунду» под рядом кнопок.

**И-7: Toast заменён общим Snackbar.** «Альбом или исполнитель недоступен» показывалось через `android.widget.Toast`, перекрывавший док и выбивавшийся из визуального языка D5-C. Теперь сообщение идёт в общий `queueSnackbar` над доком. Тест обновлён: `ShadowToast` заменён на проверку узла Snackbar; harness пробрасывает callback, строка разрешается через `stringResource` (configuration-aware, требование lint).

## Подсказка про пароль приложения и рабочее «Ввести заново» (#261)

**П-1: самая частая точка провала первого запуска.** Экран говорил только «Подключите Облако Mail.ru», а поле подписано «Пароль для внешнего приложения». Новый пользователь вводил обычный пароль Mail.ru, получал отказ и кнопку «Ввести заново» — без объяснения, что нужен другой пароль. Под полем добавлена подсказка: нужен пароль для внешнего приложения, создаётся в настройках Cloud.Mail.ru.

**И-6: кнопка «Ввести заново» была декоративной.** Обработчик `FirstRunError.LOGIN_CREDENTIALS` был пустым (`Unit`) — пароль оставался в поле, и повторное нажатие «Подключить» отправляло то же отклонённое значение. Добавлен `clearPasswordForRetry()`: очищает пароль и снимает ошибку, почта сохраняется. Во время активного входа и при незавершённом выходе секрет не трогается.

Тесты: очистка пароля сохраняет почту и снимает ошибку; при активном входе пароль не меняется.

## Тап по песне снова запускает воспроизведение (#260)

Регрессия: после первого выхода и повторного входа тап по строке песни **ничего не делал** — песня играла только после постановки в очередь. Владелец воспроизвёл на устройстве.

Два независимых слоя:

1. **Тап и очередь шли разными путями.** `LibraryScreenContent` требовал `state.playbackConnected` и при `false` молча игнорировал нажатие; `editQueue` такой проверки не делал. Поэтому очередь поднимала службу, после чего тап начинал работать.
2. **Потерянная привязка не восстанавливалась.** `PlayerViewModel.connect()` вызывается однократно в `init`, а служба после выхода продолжает жить. `onServiceDisconnected` обнулял `service`, но `bound` оставался `true`, повторного `bind` не было — `connected` оставался `false` навсегда. `onBindingDied` не обрабатывался вовсе.

Исправлено: `reattach()` после `onServiceDisconnected`, `rebind()` после `onBindingDied`, таймаут подключения тоже переподключается. Тап без соединения больше не молчит: показывается «Подключаюсь к плееру…» и запрашивается переподключение — в медиатеке и на экране артиста. Во время выхода из аккаунта сообщение подавляется.

Тесты: тап без соединения даёт отклик; отклик подавляется при `SIGNING_OUT`.

## Внешний аудит зафиксирован, работа разложена на задачи (2026-11-22)

Проведён внешний аудит Kimi k3.1 pro на коммите `2ae9db92` (read-only, без сборки и тестов). Отчёт с доказательствами и планом — [docs/archive/AUDIT_EXTERNAL_2026-11-22.md](docs/archive/AUDIT_EXTERNAL_2026-11-22.md).

**Три дефекта высокой серьёзности:**

1. **Выход не гарантирует удаление аудиоданных до очистки Keystore.** `stopPlayback()` только ставит очистку в IO-очередь, подавляет ошибки и не закрывает открытый `SimpleCache`; `AccountSignOut` идёт дальше к удалению Keystore. Нарушен fail-closed порядок ADR-0080. Дополнительно: при отсутствующем binder аудиокэш не чистится вовсе, `QueueStateFileStore.clear()` игнорирует результат каждого `delete()`.
2. **Первый запуск показывает «Всё готово» при непрочитанной библиотеке.** `IndexingRunner` считает ошибкой только три кода, а `SESSION_BATCH_LIMIT` и `SESSION_TIME_BUDGET` превращает в `COMPLETE`.
3. **Scoped sign-out оставляет legacy-обложки.** `removeAccount()` чистит только постоянное хранилище; `cacheDir/enotone-artwork-v2` остаётся и восстанавливается после повторного входа через `migrateLegacy()`.

**Дефект в собственной работе.** Бюджет попыток восстановления очереди из PR #253 не работает: `restoreAttempts` обнуляется перед каждой попыткой. Тест давал ложный PASS, потому что эмитил равные снимки, а `StateFlow` отбрасывает равенство — повторной попытки не было вовсе. Это брак проектирования и тестирования, а не пропущенная находка.

Разбор причин: исполнитель шёл по `KNOWN_ISSUES`, а не по коду; проверял точки, а не пути исполнения; тестировал свою реализацию, а не требование.

**Заведены задачи:** [#254](https://github.com/metravolokos/enoTone-android/issues/254) (A: бюджет восстановления), [#255](https://github.com/metravolokos/enoTone-android/issues/255) (B: гонка prefetch), [#256](https://github.com/metravolokos/enoTone-android/issues/256) (C: fail-closed выход и legacy-обложки, класс R), [#257](https://github.com/metravolokos/enoTone-android/issues/257) (D: преждевременное DONE и ревизия медиатеки), [#258](https://github.com/metravolokos/enoTone-android/issues/258) (E: улучшения).

`KNOWN_ISSUES` дополнен 10 записями. Удалена устаревшая метка `state:device-test`, отменённая ADR-0104.

## Исправлены три дефекта качества (2026-11-22)

**Аудиокэш не удалялся при выходе (приватность).** Выход вызывает `stopPlayback()`, но не `stopService`, поэтому служба остаётся живой и `onDestroy` → `TransientMediaCache.close()` не срабатывает. Скачанные фрагменты аккаунта оставались в `cacheDir/enotone-m5-temporary-audio` после «Выйти», что расходится с ADR-0080 (данные аккаунта удаляются до Keystore). Добавлен `TransientMediaCache.deleteDirectory(context)`, Stop вызывает его на той же IO-полосе, что и очистку чекпоинта. Покрыто `SignOutClearsTransientCacheTest`.

**`bindService` без таймаута (молчаливое зависание).** `bindService` мог вернуть `true`, но `onServiceConnected` не приходил (ограничение FGS, падение службы) — состояние оставалось прежним навсегда, тикер крутился каждые 500 мс, пользователь не получал ни ошибки, ни объяснения. Добавлен `connectTimeout` на 3 с: если служба не подключилась, публикуется `ERROR`.

**`restoredAccount` не сбрасывался при неудаче (блокировка восстановления).** Флаг ставился до попытки и снимался только при смене аккаунта, поэтому один транзиентный сбой чтения блокировал восстановление очереди до перезапуска процесса. Теперь при неудаче флаг освобождается, но с бюджетом `MAX_RESTORE_ATTEMPTS = 3`: `maybeRestore` вызывается на каждом обновлении состояния, и без бюджета постоянный сбой превратился бы в бесконечные чтения. Покрыто `failedRestoreIsRetriedInsteadOfBlockedUntilProcessDeath` и `restoreStopsRetryingAfterBudgetSoPersistentFailureDoesNotSpin`.

`KNOWN_ISSUES`: три записи убраны как исправленные. Проверки: сборка, 380 тестов, lint, detekt — зелёные; baseline 429 → 429.

## Уборка репозитория — 191 ветка удалена с архивными тегами (2026-11-22)

Remote-веток было 191 помимо `main`. Проведена ревизия каждой (`tools/branch_report.py`, статус из GitHub API, потому что проект мержит через squash и история веток в `main` не появляется):

| Категория | Кол-во | Основание |
|---|---|---|
| PR слит | 180 | содержимое в `main` |
| Проверено вручную | 7 | сравнение blob и ancestry |
| Отклонённые исследования | 4 | PR #47, #51, #115, #140 закрыты без слияния |

Перед удалением создан тег `archive/<имя-ветки>` на tip каждой ветки (191 тег, запушены). Восстановление: `git checkout -b <имя> archive/<имя>`. Удалены все 191 remote-ветки и 14 локальных; осталась только `main`.

Отдельно разобрана `feature/m1-tag-audit-refresh-sync-20261110` (PR #47): при исследовании Huawei #211 обнаружено 3589/3590 файлов с ALBUM, и один файл без альбома потребовал локальной диагностики. PR закрыт как дубль #48; в `main` не попала только live-проба `probeAlbum` (проверка одного файла без записи в Room). Возврат — только по решению владельца с ADR, потому что это новый сетевой путь.

[WORKFLOW](docs/WORKFLOW.md) §6: правило «ветки не удалять» заменено порядком «слияние → тег `archive/` → удаление»; ветка без слитого PR удаляется только после ревью и записи в этот журнал.

Инструменты: `tools/branch_report.py` (классификация), `tools/archive_branches.py` (теги), `tools/delete_branches.py` (удаление с проверкой тега).

## ADR-0104 — приёмка по автоматическим проверкам (решение владельца 2026-11-21)

Модель приёмки изменена: сценарий считается принятым, когда PR слит в `main`, CI на точном HEAD зелёный (сборка, JUnit, lint, Room schema, GMS scan, detekt, Roborazzi) и независимое ревью пройдено. Отдельная стадия «проверено на телефоне» исключена.

Причины: владелец проверяет устройство периодически, а не после каждого merge; статусы расходились с фактами (пять записей содержали «Draft #N» для PR, слитых неделю назад, восемь — «ожидает CI» после зелёного CI); найдено лишнее звено между merge и приёмкой.

Изменено: `AGENTS.md` §3/§4, `docs/WORKFLOW.md` §1/§2/§3/§6, `docs/TESTING.md` (раздел 2 переписан), `docs/SCENARIOS.md` (легенда и 107 записей), `docs/AUDIT_PROTOCOL.md` §2.12, `docs/REVIEW_REPORT_TEMPLATE.md`, шаблоны PR и Issue. Метка `state:device-test` удалена из процесса.

`SCENARIOS.md` приведён к новой шкале: 98 сценариев — «принято по автоматическим проверкам», 9 — «нет автотеста». Единственное значение приёмки описано в легенде.

Проверка на устройстве остаётся инструментом диагностики: при подключённом ADB исполнитель ставит подписанную Stable Preview поверх предыдущей и снимает logcat/скриншоты для разбора конкретного дефекта. Найденный глюк заводится отдельной Issue с меткой `bug`.

Huawei KLE-LX9 (Android 12), установлена `0.6.2-preview.1161` (2026-11-20).

## TAG-EDIT отменён (#200, решение владельца 2026-11-21)

Владелец отменил редактирование тегов с записью в облако: функционал признан избыточно сложным для плеера и выпадающим из концепции простого плеера. Запись требует скачивания файла целиком (частичная запись в WebDAV нестандартна), временного файла с `MOVE` по `If-Match`, библиотеки записи тегов с риском для единственной копии музыки и нового экрана редактора (`design-needed`).

Отменены все три плановых шага: правки только в приложении, запись в облако для MP3, поддержка FLAC/M4A. Чтение тегов, инкрементальная индексация, группировка по тегам, приоритет `ALBUMARTIST`, GENRE и длительность не затрагиваются; WebDAV остаётся только на чтение (PROPFIND и GET, без PUT/MOVE/DELETE).

Issue #200 закрыта как `not planned`. Документы приведены в соответствие: `ROADMAP`, `STATUS`, `OPEN_QUESTIONS`, `KNOWN_ISSUES`. Возврат — только по инициативе владельца, с отдельной Issue, новым ADR (путь записи затрагивает данные владельца, класс R) и дизайном экрана.

## Bug-signout-legacy #240 — восстановление legacy-журнала выхода (ADR-0103, 2026-11-21)

Issue #240: журнал выхода, созданный до PR #239, содержит только флаг `sign_out_pending` без свидетельств `cleanup_confirmed` и `source_key`. Если такой журнал остался после удаления входа, приложение оставалось заблокированным: ни APP, ни обычный LOGIN, повтор «Выйти» невозможен без сохранённого входа.

Принято решение [ADR-0103](docs/DECISIONS/ADR-0103-legacy-signout-recovery.md) — позиционное доказательство вместо отсутствующего cleanup proof. `AccountSignOut` удаляет вход последним шагом перед снятием флага, поэтому отсутствие записи входа доказывает, что Room, обложки и checkpoints очищены. Восстановление повторно очищает остаток входа (`LocalCredentialVault.clear`), удаляет служебные manifest-файлы `enotone-signout-<hash>.keys` (только хеши, без персональных данных) и снимает флаг. Room, обложки, настройки и очереди не затрагиваются, переиндексация не запускается.

Сочетание «в Room есть треки, а manifest отсутствует» несовместимо с завершённой очисткой и остаётся fail-closed до решения владельца. Повреждённый vault по-прежнему не трактуется как пустой. Инвариант порядка проверен на истории: `CREDENTIALS` последний во всех 73 first-parent-коммитах от `ae0a6bab` до HEAD, `manifest.ensure` предшествует `deleteAccountData` во всех 82 коммитах.

Покрытие: `LegacySignOutRecoveryTest` (8 тестов на таблицу решений), обновлены `SCENARIOS` OUT-04, `REQUIREMENTS` O-09, `KNOWN_ISSUES`. Сборка, 369 JUnit-тестов, lint и detekt локально зелёные; detekt baseline 429 → 429. Huawei не выполнялся.

## BUG-signout-retry #237 — повторное ревью замечаний A-20261121-01/02 (PR #239, 2026-11-21)

Sign-out journal теперь сохраняет неперсональный `sourceKey` вместе с `pending`; старый proof сбрасывается, а очистка начинается только после успешного durable `commit`. При подтверждённом восстановлении сначала очищается vault, затем manifest только сохранённого аккаунта, и лишь затем marker. Ошибка записи journal запрещает destructive cleanup; ошибка удаления manifest сохраняет marker/proof для безопасного повтора. Повреждённый vault при pending-выходе не трактуется как пустой. В LOGIN при `signOutFailed` отключены email/password и «Подключить», сообщение ошибки выхода не скрывается; backend остаётся fail-closed без proof. Добавлены тесты окон обрыва, отказа записи, ошибки удаления manifest с retry, изоляции аккаунтов, свежего manifest при следующем выходе и обычного входа. Legacy-состояние без proof вынесено в [Issue #240](https://github.com/metravolokos/enoTone-android/issues/240), без реализации обхода в этом PR. Huawei PASS не заявляется; merge не выполнялся.

## D6-FR #224 — поток первого запуска (Issue #224, PR #236, 2026-11-20)

В `feature/d6-fr-first-run` добавлены экраны первого входа, индексации и результата, приоритетный планировщик [ADR-0101](docs/DECISIONS/ADR-0101-first-run-flow-error-sheet.md), no-backup флаг, миграция старых установок и повторный вход после отказа WebDAV без удаления локальной медиатеки. Импорт использует существующее инкрементальное обновление. Вынесенный отдельно экран «Задремал» — D6-FR2 ([PR #238](https://github.com/metravolokos/enoTone-android/pull/238)); остальные шаги D6 (D6-0/E/A/B/F) — отдельными PR #230–#235.

## D6-FR2 #229 — экран «Задремал» (PR #238, 2026-11-21)

Индексация первого запуска без подтверждённого интернета показывает «Задремал» (`SLEEPING_BOOKS`) с прежним счётчиком и кнопкой «Повторить сейчас»; при возврате сети экран сразу меняется на «Читаю…». Автоповтор по сигналу `NetworkMonitor` выполняется только после сетевой остановки и продолжает с checkpoint без нового листинга; ошибки входа и файлов, пауза и «Стоп» пользователя не повторяются (решения владельца 2026-11-21). Счётчик «N из M» считается от общего числа песен и не сбрасывается между сессиями. Повторный вход не сбрасывает завершённый первый запуск, почта при нём фиксирована — смена аккаунта только через «Выйти». «Повторить сейчас» не прерывает собственное ожидание сессии индексации (решение владельца 2026-11-20). Два ревью класса R. Huawei PASS не заявлен.

## D6 — уточнения решений владельца (Draft PR, 2026-11-19)

В ADR-0101 и журнал дизайна внесены решения: «Облако не отвечает» в резерве, карточка «Библиотека» в «Настройках», экран «О приложении» не создаётся; утверждены тексты листа ошибки (ADR-0101). Код не менялся.

## D6-F #228 — лист ошибки и повтор текущего трека (PR #233, 2026-11-20)

По решению владельца 2026-11-20 добавлена команда `retryCurrent()` через `PreviewAudioPlayback` → `EnoTonePlaybackService` → `PlaybackConnection` → `PlayerViewModel`. При ошибке она повторяет тот же item с прежней позиции; без ошибки ничего не делает. Play после ошибки сохраняет переход к следующему по ADR-0093, а MediaSession-контракт не меняется. Корневой overlay показывает `EnoErrorSheet` один раз на вход в ERROR; тексты совпадают с Issue #228, кнопка «Повторить» вызывает отдельную команду, числовой код остаётся только в «Диагностике». Удалён только пункт о объяснении и Retry из KNOWN_ISSUES; проблема смены Wi-Fi↔LTE оставлена. Добавлены поведенческие тесты и Roborazzi-снимки листа поверх «Сейчас играет» в обеих темах. Класс риска R; exact-HEAD CI и два независимых ревью отслеживаются в PR #233; аппаратная проверка ожидает.

## D6-A — пустые состояния медиатеки (Issue #225, Draft PR #235, 2026-11-20)

Поиск без совпадений на вкладках медиатеки показывает `EnoStateView` с `THINKING`, точными строками артборда и без кнопки; поле поиска, нижняя панель и мини-плеер остаются. После завершённой индексации пустая медиатека показывает `BOOKS` и действие «Проверить подключение», которое открывает «Настройки»; мини-плеер на этой вкладке скрыт. `EnoStateView` и экран «Домой» не менялись. Compose-проверки покрывают состояния, действие, сохранение Home-поведения и мини-плеера. Четыре Roborazzi-снимка получены в CI для Graphite/Porcelain. Эти состояния не показывают `ModalBottomSheet`.

## D6-B — шапка настроек и карточка «Библиотека» (Issue #226, Draft PR #234, 2026-11-20)

В «Настройках» показаны ресурс `enotone_wordmark`, версия и `BanditIllustration(ARMCHAIR)`. «Страницы» и управление режимом/кэшем обложек вынесены в отдельную карточку «Библиотека»; экран «О приложении» не добавлен. Действующие composable-контролы аккаунта, медиатеки, оформления и диагностики сохранены. Добавлены четыре Roborazzi-снимка: шапка и карточка «Библиотека» в Graphite и Porcelain. Сценарии D6-B-01/02 и exact-HEAD CI отслеживаются в [Draft PR #234](https://github.com/metravolokos/enoTone-android/pull/234); аппаратная проверка не заявляется.

## D6-E — системный сигнал сети (Issue #227, PR #232 слит в main `a66b7a0`, 2026-11-19)

Добавлен process-scope `NetworkMonitor` на `registerDefaultNetworkCallback`: интернет доступен, если у сети по умолчанию есть `INTERNET` и `VALIDATED`. Монитор подключён к `AppContainer`; тесты используют внедряемый fake и Robolectric для смены default network и закрытия callback. ADR-0102 отделяет системный сигнал интернета от ответа WebDAV. В `KNOWN_ISSUES` уточнено, что смена Wi-Fi/LTE во время трека остаётся дефектом: плеер пока не использует сигнал; устранение — D6-F (#228) или отдельная задача. Общий backoff и прокси/VPN для Ktor остаются отдельными ограничениями.

## ADR-0101 — поток первого запуска и лист ошибки, D6 (PR #222, 2026-11-19)

Принят ADR-0101: флаг `firstRunCompleted` с планировщиком фаз для экранов «Вход» → «Читаю…» → «Всё готово» (только первый запуск), лист `EnoErrorSheet` для ошибок входа, индексации и плеера. В журнал дизайна внесены решения владельца 2026-11-19; строка D6 в DESIGN_PLAN уточнена. Код не менялся.

## D6-0 — общие состояния и лист ошибки (Issue #223, 2026-11-19)

В `:core:ui` добавлены `EnoStateView` и `EnoErrorSheet`, галерея образцов, проверки TalkBack/крупного текста/закрытия листа и 14 Roborazzi-сценариев в двух темах. Экраны приложения и ресурсы дизайна не менялись. Локально прошли `:core:ui:testDebugUnitTest`, `:core:ui:lintDebug` и `detekt`. 14 PNG-эталонов перезаписаны на CI `workflow_dispatch`, визуально проверены и добавлены в [PR #230](https://github.com/metravolokos/enoTone-android/pull/230); актуальный exact-HEAD CI отслеживается в PR.

## TAG-AA2 — выбор заполненного ALBUMARTIST в FLAC (Issue #219, 2026-11-19)

В FLAC Vorbis Comment заполненный канонический `ALBUMARTIST` имеет приоритет независимо от позиции и регистра ключа. Если каноническое значение отсутствует или состоит из пробелов, выбирается первый заполненный псевдоним `ALBUM ARTIST` или `ALBUM_ARTIST`. Если все варианты пустые, поле остаётся `null`. В `FastAudioTagReaderTest` добавлены проверки на синтетических FLAC-байтах.

## R-A2 — правила R8 и стек-трейсы (Issue #218, Draft PR, 2026-11-19)

Аудит подтвердил, что переименование R8 полей enum не меняет строки, из которых `Enum.name()` формирует сохранённое состояние; отдельные enum keep-правила не нужны. Для Retrace сохраняются `SourceFile` и номера строк. После слияния CI на `main` будет публиковать mapping Stable Preview на 90 дней. Для этой ветки требуется полный Android M0 CI на exact HEAD; Huawei PASS не заявляется.

## DEPS-01 — последний шаг: Compose BOM 2026.09.00 (Issue #203, Draft PR, 2026-11-19)

Compose BOM обновлён `2026.06.00` → `2026.09.00`. По [официальной карте BOM](https://developer.android.com/develop/ui/compose/bom/bom-mapping) Foundation и UI изменились `1.11.3` → `1.12.1`, Material3 остался `1.4.0`. Compose 1.12 использует уже принятые Gradle 9.9.1, AGP 9.5.1 и compileSdk 37; остальные версии тулчейна и библиотек не менялись.

Исправлено N-1 в [ADR-0100](docs/DECISIONS/ADR-0100-gradle9-agp9-compilesdk37.md). Устаревшие API заменять не потребовалось: компиляция и lint не потребовали изменений вызовов. В отдельном коммите перезаписаны 62 Roborazzi PNG: декодированные пиксели всех файлов идентичны; изменилось только хранение полностью непрозрачных изображений (RGBA → RGB), поэтому отступы, тени, шрифт, рипл и цвета не изменились. Полный Android M0 CI, включая Roborazzi verify и minified release, запускается на exact HEAD draft PR. Huawei PASS не заявляется.

## DEPS-01 — шаг 2 из 3 (бывший шаг 3): Gradle 9 / AGP 9 / compileSdk 37 (Issue #203, Draft PR, 2026-11-19)

Тулчейн сборки переведён на стабильные версии: Gradle 8.13 → **9.9.1** (в `gradle-wrapper.properties` добавлена проверка `distributionSha256Sum`, wrapper пересобран штатной задачей `gradle wrapper`), AGP 8.13.2 → **9.5.1**, `compileSdk` 36 → **37** во всех 11 модулях. `targetSdk` 36 и `minSdk` 26 не менялись, applicationId, подпись, `signingConfigs`, GMS-гейт, сетевая политика, функциональный код, ресурсы и схема Room не затронуты.

AGP 9 поставляет Kotlin сам, поэтому плагин `org.jetbrains.kotlin.android` удалён из корневого build-файла, из всех модулей и из `gradle/libs.versions.toml`; `org.jetbrains.kotlin.plugin.compose` остаётся. Блоки `compilerOptions { jvmTarget }` уже были на современном DSL, других изменений DSL AGP 9 не потребовал. Дополнительно закрыт N-1 из ревью #214: в каталог добавлен алиас `okhttp-jvm`, строковые литералы в `:core:network` и `:data:library` заменены на `libs.okhttp.jvm`. Один тест `:core:ui` переведён с `WindowCompat` на платформенный `window.insetsController` — модуль не зависит от AndroidX Core, и на compileSdk 37 старое обращение не компилировалось.

CI переведён на дистрибутив Gradle 9.9.1 с той же SHA-256 и на `'platforms;android-37.0' 'build-tools;36.0.0'`. Дерево зависимостей `releaseRuntimeClasspath` до и после совпадает строка в строку, поэтому изменение артефакта вызвано только новым R8: release APK 4 937 461 → **4 776 635** байт (−160 826, −3,26 %). Причины: R8 больше не удерживает ресурсы по совпадению имени со строковой константой (716 → 560 ресурсов, `resources.arsc` −157 592), понимает метаданные Kotlin 2.4 (`classes.dex` −200 920, классов 6 239 → 6 013), AGP 9 не упаковывает `kotlin-tooling-metadata.json`; профили baseline выросли на 5 100 байт. Удалённые ресурсы не используются: `getIdentifier` — 0 вхождений, продакшен-код строит уведомления платформенным `Notification.Builder`, а media3-провайдер уведомлений удалён R8 в обеих сборках.

Решение и проверки — [ADR-0100](docs/DECISIONS/ADR-0100-gradle9-agp9-compilesdk37.md). Локально на итоговом дереве пройдены `assembleDebug`, `testDebugUnitTest`, `lintDebug`, `detekt` (baseline 429 → 429), `:app:compileStablePreviewKotlin`, Roborazzi verify, проверки ADR-индекса, дизайн-ресурсов и detekt-baseline; Room-схема `1.json` не изменилась. Полный Android M0 CI запускается на exact HEAD Draft PR; установка поверх предыдущей версии и Huawei в этой задаче не заявляются.

## DEPS-01 — шаг 1 из 3: тестовые библиотеки (Issue #203, Draft PR #214, 2026-11-19)

Roborazzi обновлён с 1.76.0 до 1.79.0; MockWebServer — с 4.12.0 до 5.5.1. MockWebServer остаётся только `testImplementation` в `core/network` и `data/library`; библиотека OkHttp не добавлена в приложение. Чтобы остаться на compileSdk 36, транзитивный Android-вариант OkHttp исключён, а для JVM unit-тестов явно выбран `okhttp-jvm:5.5.1` (Android-вариант требует API 37). Для MockWebServer 5 обновлены шесть тестовых файлов: импорты на `mockwebserver3`, ответы на `MockResponse.Builder`, чтение URL/заголовков/тела из новых свойств `RecordedRequest` и закрытие сервера через `close()`. Коды, заголовки, тела и assertions сохранены.

Шаги 2 и 3 не включены; Issue #203 остаётся `state:in-progress`. Полный Android M0 CI, включая Roborazzi verify, запускается на exact HEAD Draft PR.

## TEST-01 — детерминированная проверка пары очередь+позиция при `onDestroy` (Issue #213, Draft PR #215, 2026-11-18)

`QueueLayoutPendingDestroyTest` больше не ждёт «успокоения» файлов через `Thread.sleep` и `lastModified`. Ожидание по метке времени ненадёжно в принципе: гранулярность метки на части ФС секундная, а пара layout+position лежит в двух файлах, поэтому чтение между двумя записями отдавало несогласованную пару и `readWithStatus()` возвращал `state == null` — отсюда нестабильность.

Тест теперь ждёт терминации исполнителя записи сервиса: `onDestroy` вызывает `io.shutdown()`, а после `destroyed = true` новых задач не появляется, поэтому завершение `io` и есть детерминированный момент «все записи закончены». Для этого в `EnoTonePlaybackService` добавлен минимальный шов `awaitQueueWritesFinished(timeoutMs)`, который только ждёт (`io.awaitTermination`) и требует `check(destroyed)`: сам он исполнитель не останавливает и запись очереди выключить не может. Логика записи, её порядок, `layoutWritePending`, формат файлов очереди и предел 100 не менялись; main-поток не блокируется, метод вызывает только тест. Шов помечен `@VisibleForTesting`, но **публичный**, а не `internal`: тест лежит в `:app`, а `internal` из `:playback` в другой модуль не виден. Поэтому PR классифицирован как **R**.

Проверки не ослаблены: тест по-прежнему требует, чтобы пара читалась (`state != null`) и чтобы ревизия не откатилась на прежнюю. Устойчивость подтверждена прогоном 200 раз в одной JVM (200/200 без падений) после правки шва; временный повторный прогон в ветку не включён.

В `LibraryViewModelTest` восстановлена поведенческая проверка, потерянная при удалении Q1-NOTICE в #208/#210: пустая очередь, `onAppendToQueue` из 101 песни → `APPLIED` без `playNext`, очередь ровно `rows.take(100)`. Huawei в этой задаче не требуется; полный Android M0 CI exact HEAD отслеживается в Draft PR.

## TAG-AA — приоритет канонического ALBUMARTIST в FLAC (Issue #209, Draft PR #211, 2026-11-18)

В `FastAudioTagReader` канонический `ALBUMARTIST` без учёта регистра выбирается независимо от позиции в Vorbis Comment. Псевдонимы `ALBUM ARTIST` и `ALBUM_ARTIST` используются только при отсутствии канонического поля; для остальных тегов сохраняется правило первого значения. MP3/ID3 (`TPE2`), Room, группировка и автоматическая переиндексация не менялись.

Добавлены JUnit-проверки на синтетических FLAC-байтах с выдуманными значениями: alias перед каноническим, канонический перед alias с ключами `albumartist`/`AlbumArtist`, и fallback на единственный alias. Первый порядок воспроизводит RED до исправления и проходит после него; проверка дублирующего `ARTIST` подтверждает прежний выбор первого значения.

Для уже прочитанных файлов изменение действует после повторного чтения тегов (изменение файла или «Переиндексировать всё…»).

Полный Android M0 CI exact HEAD отслеживается в Draft PR #211. Huawei PASS не заявляется.

## Q1-NOTICE — убрать сообщение при запуске из длинного списка (Issue #208, PR #210 слит 2026-11-18)

Удалены `QueueStartNotice`, поле `notice` у сообщения очереди, две ветки Snackbar и строки RU/EN. Запуск из контекста длиннее 100 песен по-прежнему создаёт очередь из 100 по прежним правилам, без сообщения о сокращении. Обратная связь ручного добавления, заполненной очереди и ошибок сохранена.

В `LibraryViewModelTest` удалены проверки notice и добавлена проверка запуска из контекста больше 100 песен: очередь содержит 100, сообщение не отправляется. Тесты лимита 100 и QED-вытеснения не менялись.

Обновлены ADR-0099, O-23, R-6.6c, QUE-05 и PLAY-10. PR #210 слит в main `4697e5d`; Issue #208 ждёт device-test. Huawei PASS в этой задаче не заявляется.

## D4c — «Недавно добавленные» (Issue #201, Draft PR #205, 2026-11-18)

На «Домой» добавлены 10 альбомов и 5 песен, выбранных по `firstSeenEpochMs` из
текущего локального снимка; дата альбома — самая новая дата его песен. Пустые
секции и «Неизвестный альбом» скрываются. «Все» открывает отдельную сетку до 50
альбомов или список до 100 песен; нажатия используют очередь соответствующего
списка. Новый маршрут совместим с прежним форматом сохранённого стека. Room,
сортировки вкладок и сетевое получение списка не менялись.

Добавлены `RecentlyAddedPlannerTest`, `RecentlyAddedUiTest`, тесты маршрута и
`RecentlyAddedScreenshotTest` для двух тем. Восемь Roborazzi эталонов записаны
в CI и включены в PR; exact-HEAD CI и Roborazzi verify отслеживаются в PR #205.
Huawei-проверки HOME-REC-01…05 не заявлены как пройденные. Дизайн использует
утверждённый `09_home` и существующие элементы.


## #179 — D5: альфа статичной точки LOADING (PR #204 слит; Issue #179 ждёт device-test)

При масштабе системной анимации 0 точка LOADING остаётся статичной с alpha 0,6; при масштабе 1 пульсирует, READY остаётся непрозрачной. `NowPlayingUiTest` покрывает оба режима. В PR #204 обновлены ровно два Roborazzi-эталона точки; другие пиксели и PNG не менялись.

PR #204 слит в `main` 2026-11-18 (`d2ca15d`). CI #1065 прошёл на exact HEAD `e59123be052dd9c4aad02a2f07df0233f911d48e`. Issue #179 остаётся открытой с меткой `state:device-test`; Huawei PLAY-10 не проверен.

## F-04 — мягкий отказ при обрезанном маршруте WebDAV (PR #206 слит, Issue #202 закрыта)

Media3 мог создать период по старому timeline после удаления маршрута из активной очереди. В #206 `retainPeriod` перестал бросать исключение и учитывать отсутствующий маршрут; обёртка учитывает конкретные периоды, а `RouteLifetimeMediaSource` использует штатный `WrappingMediaSource`. Предел 100, вытеснение, сохранение очереди и UI не менялись.

`WebDavMedia3DataSourceFactoryTest.truncatedRoutePeriodIsIgnoredWithoutChangingOtherReferences` падал до исправления с `IllegalStateException` в `createPeriod` и проходит после него. CI #1043 прошёл на exact HEAD `17170365cd3ef43f7e7ab728475855603a9b9f47`; PR #206 слит в `main` 2026-11-18.

## DOC-02 — актуализация оперативной документации (PR #207, Issue #190, 2026-11-18)

- Срез и статусы синхронизированы с `main` `d2ca15d`; отражены слияния #187/#189/#194/#196/#198/#199/#206/#204, закрытие #202 и ожидание device-test по Issue #179.
- Записаны решения по #188, очереди Q1/Q2, TAG-EDIT и DEPS-01; добавлены открытые вопросы #200/#201 и правила WORKFLOW для общих журналов.
- Только Markdown; Huawei не требуется, дизайн не менялся.

## R-A1 — релизная сборка в CI (PR #198 слит, Issue #197 закрыта)

`isMinifyEnabled = true` стоит в `debug`, `release` и `stablePreview` (последний наследует `release` через `initWith`, то есть канал приёмки тоже минифицируется), поэтому R8 и до R-A1 запускался: для `debug` — задачей `:app:minifyDebugWithR8` внутри `assembleDebug`, для `stablePreview` — при каждом пуше в `main`. Новым стал не сам факт работы R8, а **блокирующая проверка варианта `release`** с `isShrinkResources = true` на каждом PR, отчёты R8 и ворота по `Missing class`. Теперь job `android` выполняет шаг `Release build (minified, unsigned)`: он падает, если APK отсутствует, если задача `:app:minifyReleaseWithR8` не выполнялась, если нет отчётов R8 (`mapping.txt`, `seeds.txt`, `usage.txt`, `configuration.txt`) или если в логе встречается `Missing class`. Артефакт `enotone-release-unsigned-apk` публикуется с явной пометкой «не подписан и не является дистрибутивом»; выгрузка отчётов описана ниже; установка и запуск на устройстве — предмет R-A3.

Проверено локально на ветке от `2a425b28`: `BUILD SUCCESSFUL` за 2 м 32 с, `app-release-unsigned.apk` — **4 915 809 байт**, все четыре отчёта R8 на месте, `Missing class` отсутствует. Повторный прогон в режиме `UP-TO-DATE` подтверждает, что проверка `Task :app:minifyReleaseWithR8` в логе не ложноположительная: с `--console=plain` Gradle печатает строку для каждой задачи графа, включая пропущенные (`UP-TO-DATE`, `FROM-CACHE`, `SKIPPED`, `NO-SOURCE`), поэтому grep совпадает и с такой строкой. CI на ветке — success. В CI APK весит **4 915 813 байт**: собирается merge-коммит PR, а `META-INF/version-control-info.textproto` вшивает ревизию; состав APK тот же (278 записей), разбор — в [RELEASE](docs/RELEASE.md).

Артефакт `enotone-release-unsigned-apk` выгружается и у **падающей** сборки (`if: ${{ !cancelled() }}`, `if-no-files-found: warn`), потому что диагностика R8 нужнее всего именно там. При `Missing class` AGP роняет `:app:minifyReleaseWithR8` **до** записи `mapping.txt`, поэтому в артефакт добавлен `missing_rules.txt` — единственный пригодный источник для keep-правил R-A2; `mapping.txt`, `seeds.txt`, `usage.txt` и `configuration.txt` сохранены на случай других отказов. `warn` вместо `error` — при падении на этапе компиляции этих файлов нет законно, и повторное падение шага замаскировало бы настоящую причину в логе.

**Доводка (PR #212, ветка `fix/r-a1-release-artifacts`).** Первая версия этой правки содержала неверное утверждение: будто при `UP-TO-DATE` задачи в логе нет и grep упал бы ложно. Оно откатано — с `--console=plain` Gradle печатает строку для каждой задачи графа, включая пропущенные, поэтому ворота от повторности не зависят; исходные формулировки PR #198 восстановлены в `ci.yml`, `CHANGELOG.md`, `docs/RELEASE.md` и `docs/TESTING.md`. Набор артефактов расширен до шести путей: `seeds.txt`, `usage.txt`, `configuration.txt` и `missing_rules.txt` (в текстах `seeds.txt` заявлялся и раньше, но в `path:` его не было). Проверено прогоном 44391598996 на базе `4697e5d4`: job `android` — success за 11 м 13 с, в артефакте пять файлов (APK 4 937 465 байт, 278 записей, и четыре отчёта R8), `missing_rules.txt` отсутствует законно — `Missing class` в сборке нет.

Сжатие проверяется по содержимому, а не по названию задачи. Сжатие кода: в `configuration.txt` нет `-dontshrink`/`-dontoptimize` и есть `-allowaccessmodification` (иначе выключена оптимизация). Сжатие ресурсов надёжного следа в файлах не оставляет — `configuration.txt` и `resources.txt` побайтово совпадают при `isShrinkResources = true` и `false`, — поэтому ворота смотрят на задачу `:app:convertShrunkResourcesToBinaryRelease` в логе сборки; при выключенном флаге её нет, APK вырастает с 4 915 809 до 5 256 574 байт, и шаг падает. Негативный тест ворот выполнен на логе сборки с выключенным флагом.

Keep-правила R8 сознательно не трогались (R-A2), предупреждения `kotlin metadata` при Kotlin 2.4.21 / Gradle 8.13 отделены от `Missing class`.

## F-03 — резервное зеркало компилятора в CI (PR #196 слит, Issue #195 закрыта)

Шаг CI предзагружал `kotlin-compiler-embeddable:2.3.10`, тогда как проект собирается Kotlin 2.4.21, поэтому зеркало `ENOTONE_CI_COMPILER_MIRROR` никогда не могло быть использовано и не подстраховывало сборку при сбое Maven Central. Версия теперь читается из `gradle/libs.versions.toml`, SHA-256 берётся из таблицы пинов (для 2.4.21 — `ef19419c…f1d02`), а неизвестная версия роняет шаг с `::error::` до сетевых запросов вместо молчаливой подмены артефакта — на этом и держится инвариант, отдельный тест на текст `ci.yml` не нужен (AGENTS.md §4). Решение и отклонённые варианты — [ADR-0098](docs/DECISIONS/ADR-0098-ci-compiler-mirror-version-from-catalog.md).

## F-01 — тесты миграций Room на Windows (PR #194 слит, Issue #191 закрыта)

`EnoToneMigrationTest` падал на Windows всеми 7 тестами на первом же `helper.createDatabase(...)`: `androidx.sqlite` 2.6.2 (`SupportSQLiteDriver.open`) сверяет имя базы и запрошенный файл через `substringAfterLast('/')`, а `room-testing` передаёт абсолютный путь с разделителем `\`, поэтому обе ветки проверки ложны. На Linux путь содержит `/` и хвост совпадает — отсюда зелёный CI при красном локальном прогоне. Тестовая фабрика `PathAwareSQLiteOpenHelperFactory` сообщает драйверу ровно тот же `absolutePath`, а открытие делегирует настоящему `FrameworkSQLiteOpenHelper`; миграции, схемы и утверждения тестов не изменены. Решение и отклонённые варианты — [ADR-0097](docs/DECISIONS/ADR-0097-migration-test-helper-windows.md). Результат: `EnoToneMigrationTest` 7/7, `:core:database` 14 тестов без падений, detekt 429 → 429.

## #192 — очередь максимум 100 песен и экран очереди (Q1; PR #199 слит, 2026-11-18)

Счётчик `N / M` открывает лист с полным playback-order, переходом к выбранной песне
и выделением текущей строки `surface2`; заголовок листа показывает `N из M`.
Отложенная цель staged-перехода отменяется ручными Next/Previous/seek и обычной
сменой трека (Media3 transition reason ≠ `SEEK`). Активная очередь ограничена 100: обычный длинный контекст берёт выбранную
песню и следующих до 99, Play-all — первые 100, Shuffle выбирает 100 случайных из
всего контекста. В полной очереди для вставки удаляется старая история до текущей.
Сохранённый v1 checkpoint до 10 000 не отвергается: восстановление сокращает его к
текущей песне и до 99 следующим, пересобирает shuffle и сразу перезаписывает файл в
прежнем формате. Структура `StagedPlaylistPlan` оставлена без упрощений.

Добавлены тесты обычного и shuffle-восстановления файла из 3 647 песен, окна у начала,
середины и конца, редактора на пределе, выборки для длинного списка и шести Roborazzi
снимков (middle_long: 100 песен, текущая 50). Локальные playback/app unit-тесты и
Roborazzi verify прошли. Полный Android CI [#1033](https://github.com/metravolokos/enoTone-android/actions/runs/44203151181)
прошёл на кодовом HEAD `046cf92fe3b9c56d1dfeb4b71a4328d912849cac`; итоговый PR #199
слит 2026-11-18 (`6091ce3`). Issue #192 закрыта владельцем после общего принятия сборки
1038 — это не поимённый Huawei PASS. По решению владельца 10:30 второго повторного ревью
не было; первое повторное ревью Claude принято.

## #188 — переход восстановленного плеера (PR #189 слит, 2026-11-17)

Добавлена «Диагностика → Медиатека»: только числа групп дублей/затронутых альбомов
и числа строк/ID последнего открытого альбома, без HTTP и изменения данных.
Исправляется подтверждённый отказ перехода из плеера поверх Home: деталь сохраняет
исходную вкладку, запрос ждёт каталог, плеер закрывается после принятого перехода;
при отказе остаётся открыт с коротким сообщением. Владелец проверил облачную папку
`/AllMusic` и подтвердил, что повторные файлы есть в источнике; A не требует объединения
или автоочистки со стороны приложения. PR #189 слит 2026-11-17 (`1349657`), владелец
закрыл #188 23:04 после общего принятия сборки 1019; поимённый Huawei PASS не выводится.
Наблюдение о prefetch осталось вне изменений playback/cache.

## DOC-01 — актуализация оперативной документации (PR #187, 2026-11-17)

Срез синхронизирован с `main` `61ced66b`: Room v7 без FTS4, актуальные модули/ADR, D3.5 и D5. PR #183 (D5-C) слит в `main`; сохранены его тесты и изменения документов (включая восемь Roborazzi PNG и проверку Snackbar). Владелец 2026-11-17 общим сообщением подтвердил ранее принятые PR, ожидавшие Huawei, **без списка сценариев и замеров**; индивидуальные PASS в `docs/SCENARIOS.md` не менялись. Новые элементы после #183 проверяются отдельно. Код, ресурсы и тесты этим PR не затронуты.

## D5-C — PR #183 слит в main (Issue #177, 2026-11-17, squash `61ced66`)

- N-1: восемь PNG восстановлены из журнала ручного CI #1000 на `fe514cb86791b241372709c801d5bbf9e82d7057`, SHA-256 проверены. Просмотрены обе темы: размеры 28/321/64/84/28 dp и розовая пауза соответствуют заданию. Выявлены отличия вертикального расположения и заход фона shuffle в область скругления 56 dp; перечислены в PR, геометрия не менялась.
- После записи #1000 выявил восемь замечаний detekt: вынесены Snackbar и повторяемые проверки/фикстура в функции, названа константа ограничения обложки, исправлены импорты и перенос строки. Проверки тестов и baseline не ослаблены.

- Артист окрашен акцентом, под ним добавлена строка «Альбом · год», «⋮» открывает общий лист действий; кнопки управления круговые и выверены по размерам/глифам артборда. В «Фарфоре» пауза/играть — розовая `accentFill` с тёмным `onAccent`. Заголовка внутри экрана нет, как и на артборде; `now_playing_title` задаёт `paneTitle` для TalkBack. Решение владельца оставить `N / M` записано в `design/docs/DECISIONS_ANDROID_V2_UI.md`.
- R-1 проверяется `NowPlayingActionNavigationUiTest`: красный прогон до исправления — CI #987; тест навигации и Back прошёл на точном HEAD в Build/JUnit/Lint шаге CI #998. R-2: после красного #993 оставлен один корневой SnackbarHost над плеером; фикстура очереди теперь содержит подготовленный `QueueTrack`. В #998 прошли поведенческие R-1/R-2 и тест N-4 на нижние/боковые отступы Snackbar.
- N-3: `LibraryViewModel` остаётся созданным и в настройках, чтобы исходный маршрут медиатеки не исчезал при переходе/выходе плеера. R-3/R-5: размеры глифов, поля, обложка и кнопки рассчитаны по артборду; R-4: для «Фарфора» пауза/играть использует `accentFill`/`onAccent`.
- CI #1001 (попытка 2) на `09c0d98b7bb3eb084fd601444383f8d521fb261d` зелёный: Build/JUnit/Lint, Roborazzi verify, detekt/ktlint, baseline, ADR, Room, GMS и APK прошли. Первая попытка упала на существующем QueueLayoutPendingDestroyTest; повтор на том же SHA прошёл. Локально detekt во всех модулях и `git diff --check` прошли. Huawei PASS не заявлен.
- В PR #183 приложена таблица замеров артборда для обеих тем и перечислено отличие синтетического fixture: вместо демонстрационной картинки используется иконка-заглушка обложки, текст и счётчик идут из тестовых данных. Других найденных расхождений вне списка исправлений нет.

## D5/D3.5 — PR #176 слит (2026-11-16), хвосты ревью

После commit Back плеера больше не запускает cancel-settle: прогресс и сохранённое
preview-смещение сбрасываются по завершению exit шторки. Добавлен Compose UI тест
повторного открытия по реальным пикселям; RED до исправления — `pull_request` CI #918.
LOADING-точка проверяется по кадрам при обычном и нулевом масштабе анимации;
восстановлена проверка подписи seek, удалены два устаревших PNG, добавлен комментарий
к компенсации бегунка. Робоэталоны не перезаписывались; Huawei NAV-15…17 и PLAY-10
ожидают владельца.

## F-02 — каноническое LF и `.gitattributes` (2026-11-17)

Локальный аудит ([AUDIT_2026-11-17](docs/audit/AUDIT_2026-11-17_local-state.md),
находка F-02) показал: на Windows `design/tools/sync_android.py --check` падал
на 32 неизменённых дизайн-ресурсах. Причина — `core.autocrlf=true` при
отсутствии `.gitattributes`: файлы выгружались в рабочую копию с CRLF, а
проверка ADR-0090 сравнивает байты и SHA-256 манифеста.

Добавлен [`.gitattributes`](.gitattributes): каноническое содержимое в Git и
рабочая копия — LF, `*.bat`/`*.cmd`/`*.ps1` — CRLF, бинарные форматы — макрос
`binary`. Побайтная сверка дизайн-ресурсов **не ослаблена**: устранена причина
расхождения, а не симптом; `sync_android.py` не менялся.

Индекс изменился только для `gradlew.bat` (хранился с CRLF); остальные 827
файлов уже были с LF, история не перезаписана. Открытые на момент работы ветка
R-A7 и PR #180 не затрагивались; PR #180 влит в `main` отдельно (`797b68b0`).
Проверено локально: `sync_android.py --check` → «совпадают 59 файлов»,
Python-тесты `tools/` — 78 OK, `gradlew.bat --version` → Gradle 8.13 на JVM 17.

## D3.5 — PR #169 слит 2026-11-16; доработка по ревью

Решение Issue #168: детали, вкладки, Настройки, Диагностика используют **один**
fade-through (выход 90 мс, вход 160 мс с задержкой 90 мс, масштаб 0,96→1),
без бокового смещения и просвечивания другой страницы. Теперь существует
единственная `appPageTransition`, `AppMotionRoute` различает только
`STAY/CHANGE`. При неизменном маршруте анимация не запускается.

Мини-плеер и нижняя панель **постоянно смонтированы и неподвижны**
под «Сейчас играет», без AnimatedVisibility/fade и второй копии.
Полный плеер — одна вертикальная шторка без перелёта обложки; сохранён
локальный drag, predictive Back PLAYER без двойного смещения после commit
и с возвратом при cancel. Удалены predictive-слой страниц, прогресс
уходящих маршрутов, таймеры сброса страниц и внешнюю передачу прогресса свайпа.
Приоритет PLAYER→OVERLAY→DETAIL→SEARCH→TAB→EXIT, Album Artist,
TalkBack и системный reduced motion остаются.

**RED до исправлений:** тестовый коммит `974a74b` и автоматический
`pull_request` CI #892 (192 теста, два ожидаемых поведенческих падения,
не компиляция/тайм-аут). Новые проверки: `AppMotionTest` JVM,
`AppMotionFrameUiTest` на настоящих контейнерах с цветными фикстурами
и Bitmap View по кадрам, `AppDockOpaqueUiTest`,
`AppPlayerSheetBackUiTest` и `AppNowPlayingGestureUiTest`.
Roborazzi-эталоны не перезаписывались, D5-B (#167) не переносился.
CI #915 прошёл на кодовом HEAD `b6f3679`; PR #169 слит в `main` (`9a0a4b5`),
ревью завершено. Аппаратная оценка плавности Huawei ожидает владельца.



## D5 — follow-up по дорожке (Issue #173, PR #174 слит 2026-11-16)

По скриншотам владельца бегунок смещён вниз на 2 dp, координаты буферного слоя рассчитаны на всю ширину дорожки. Записаны эталоны частичного, полного, LOADING- и READY-буфера в Graphite и Porcelain; отдельные снимки подтверждают заполнение дорожки до правого края. Huawei PLAY-10 принимает владелец; PASS не заявляется.

## D5 B — PR #167 (слит 2026-11-16)

Экран «Сейчас играет»: буферный диапазон и состояние следующего трека, accessibility RU/EN и reduced motion; JVM/Compose-проверки и шесть Roborazzi-снимков. Эталоны записаны вручную в #877 и подтверждены Roborazzi CI #884 на исходном HEAD. PR слит в `main` коммитом `6a627c3`; Huawei PLAY-10 принимает владелец, PASS не заявляется.

## D3.4 — PR #155 (2026-11-15)

После независимого ревью исправлены маршрут группы «Авторы альбомов» и Back к списку, безопасный снимок для Home/overlay, доступность настроек под полным плеером и быстрые последовательные predictive Back без потери прогресса уходящей страницы. Регрессии проверяются новыми JVM и Compose UI тестами; аппаратные NAV-15…17 остаются за владельцем.

Анимации Android v2 по `design/docs/MOTION_ANDROID_V2.md`: fade through вкладок, сдвиг страниц и Настроек, predictive back Android 14+, `SharedTransitionLayout` с перелётом обложки мини-/полного плеера, движение нижней панели и жест закрытия за пальцем (25% высоты или высокая скорость). Поведение покрывается `AppMotionTest`, `AppBackControllerTest`, `AppMotionRootUiTest` и `AppLibraryRouteTransitionUiTest`; централизован Back, маршрутные снимки изолированы, скрыта семантика медиатеки под плеером; системное отключение анимаций оставлено Compose. Макеты, ресурсы и действия песни не меняются. Аппаратные NAV-15…17 проверяет владелец; без Huawei PASS.

## D4b — Draft PR #149 (2026-11-15)

Новые строки «Артисты» и «Авторы альбомов» с аватарами и подсчётами на готовом индексе; первая группа сборников определяется только по явной метке Album Artist (VA/Various Artists/«Разные исполнители»/«Сборник»). Экран альбома: 240 dp обложка, Onest 600/23, данные год/жанр/песни и длительность только из всех известных тегов, m:ss у треков. Поведенческие JUnit добавлены. Существующая строковая проверка размера обложки обновлена с 232 на утверждённые 240 dp: это не ослабление проверки, а изменение макета D4b. Шесть эталонов Roborazzi в обеих темах записаны из синтетических снимков CI, устранены замечания detekt и конфликт с main, исправлены подписи авторов и строки альбома; по замечанию ревью #149 исключены ложные сборники из одноимённых сольных релизов, добавлен Onest SemiBold для строк артистов/авторов; итоговый CI точного HEAD, ревью Claude и Huawei ещё ожидают. «Недавно добавленные» — D4c, не входит в #147.

## M6-0/8b — действия очереди (2026-11-15)

«Играть следующей» / «В конец очереди» в листах песни, альбома и исполнителя; Snackbar RU/EN, индекс групп и планы исполнителей вне UI, поиск сохраняется при возврате из детали, отдельный результат FAILED. Huawei QED-01…06 ожидает.

## D4a — Draft PR #133 (2026-11-14, не слит)

Лист действий песни по `03_song_actions` (⋮ и долгое нажатие, TalkBack, тактильный отклик), переходы к альбому и исполнителю через общий стек вкладки. Экран исполнителя по `08_artist`: буквенный аватар 132 dp, подпись, лента альбомов с годами, все песни в порядке альбомов/дисков и сворачиваемая полоска. Чистые планировщики с JUnit; `AppNavigator` — ограниченный стек, сохранение и чтение старого формата. `LibraryViewModel.onOpenRequest` удалён как неиспользуемый, его тест заменён тестом действующего выбора вкладок. Без очереди M6-0/8, Room и новых зависимостей. **CI, Roborazzi и Huawei на текущем HEAD ждут проверки.** Ревью Claude и слияние — только по команде владельца.


> Версии — по [ADR-0078](docs/DECISIONS/ADR-0078-versioning.md): новое пишется в `Unreleased`; при приёмке на Huawei секция получает номер принятой сборки.

## Unreleased

- R-A7: корректное чтение тегов и явные ошибки парсера (PR #180 слит). Русские теги в CP1251 больше не превращаются в «кракозябры», в том числе когда рядом стоят типографские кавычки, тире, украинские буквы и латинские слова; латиница с диакритикой при этом не перечитывается как CP1251. ID3v2.4 с tag-level unsync читается полностью: кадры обходятся по сохранённым размерам, де-усинхронизируется только тело кадра, поэтому второй и последующие кадры не теряются. FLAC после ID3-преамбулы (тег впереди файла) находится по размеру ID3-блока, а не по первому вхождению `fLaC`. Для CBR MP3 без Xing/Info длительность выводится только при подтверждении несколькими последовательными кадрами с одинаковым битрейтом; VBR без Xing/Info честно показывает «неизвестно» вместо выдуманного числа. Вместо «тихого» пустого результата отказ разметки теперь даёт постоянную ошибку `FAILED_LAYOUT`, а неподдерживаемое расширение остаётся завершённой проверкой без тегов. Решение владельца по R-2 (вариант 1) — ADR-0029. На устройстве не проверено.

- GOV-REVIEW #156 (инструмент): `review_helper.py check` теперь распознаёт краткую повторную проверку (два SHA, изменение кода/триггеры, таблица статусов, итог), сохраняет полноценную проверку новых замечаний и вердиктов; «замечаний нет» учитывается только в разделе замечаний. Добавлены 22 Python unittest, без изменений Android и без Huawei.

- D5 / Issue #158, часть A (PR #161 слит): в `PlaybackSnapshot` добавлены позиция буфера и состояние следующего трека. Чистая JVM-политика учитывает фактический следующий индекс Media3, repeat-one, завершённость текущего кэша и очереди; FAILED остаётся LOADING-стилем, SKIPPED/IDLE — NONE. Буфер использует существующий цикл опроса; проверка видимости «Сейчас играет» уточнена в части B. Политика кэша и очередь не менялись. Сценарий — PLAY-10 (PLAY-09 занят #160).
- D5 / Issue #158, часть B (PR #167 слит 2026-11-16): слой буфера, точка следующего трека, доступность RU/EN и reduced motion; sampling ограничен видимым/возобновлённым экраном; добавлены JVM/Compose проверки и шесть сценариев Roborazzi. Эталоны записаны вручную и CI #884 зелёный; Huawei PLAY-10 проверяет владелец.
- Воспроизведение (Issue #159, ADR-0094): старт перестал зависеть от временного кэша.
  `TransientMediaCache` в конструкторе удалял каталог до 512 МиБ и открывал `SimpleCache`
  с SQLite — на главном потоке, из `playQueue`/`restoreQueue`: фриз и риск ANR при холодном
  старте. Теперь кэш готовится в фоне при `onCreate` службы, а сбой кэша больше не лишает
  музыки: `createTransientCacheSafely` возвращает код причины (`TransientCacheFailure`), и очередь
  играет через сеть. Код причины сохраняется в `PreviewAudioPlayback` и пока не выводится в
  «Диагностику» — это отдельная задача.
  Закрытие службы: флаг `destroyed` и `submitIo` с перехватом `RejectedExecutionException` —
  устранён краш отложенной записи позиции после `io.shutdown()`. При незавершённой
  записи структуры отдельная запись позиции не ставится: она уже входит в пару
  layout+position, а лишняя запись прежней ревизии ломала пару и стирала только что
  включённую очередь. Режим кэша фиксируется один раз при сборке очереди
  (`CacheModeDecision`): очередь без кэша не включает предзагрузку, даже если кэш
  появится позже. Новый сценарий `PLAY-09`, тесты `TransientCacheFactoryTest`,
  `CacheModeDecisionTest`, `CacheModeServiceTest`, на Huawei не проверено.

- BUG-action-sheet-insets (#152): лист действий на Huawei открывался в отдельном окне Material3 — статусные значки исчезали, снизу появлялась полоса неверного цвета. Для диалога настроены edge-to-edge, цвета и контраст системных панелей по теме; контент отступает от панели жестов, фон листа тянется до нижнего края, затемнение 40 %. Выбор действия анимированно закрывает лист; штатные свайп и Back сохранены. `EnoActionSheetWindowTest` (обе темы, закрытие, свайп, Back, двойной тап). Повторные нажатия во время анимации закрытия не дублируют действия очереди (ревью #154). Huawei ACT-04 ещё не проверено.
- Воспроизведение (Issue #148, ADR-0093): после ошибки нажатие Play переходит к следующему треку вместо
  тупика. `onPlayerError` оставлял плеер в `STATE_IDLE` с сохранённым `playerError`, а `play()` только
  выставляет `playWhenReady` — музыка не возвращалась до повторного выбора трека. `MediaSession` получал
  сырой `ExoPlayer`, поэтому Play в уведомлении, на гарнитуре и в Bluetooth шёл мимо `resume()`;
  теперь сессии передаётся `ErrorRecoveringPlayer` (`ForwardingPlayer`, перехватывает только `play()`).
  Поведение по решению владельца: следующий трек; при `repeat-one` и на последнем треке — текущий
  с начала. Политика `PlaybackErrorRecoveryPolicy` проверена 6 JUnit-тестами. Новый сценарий `PLAY-08`,
  на Huawei не проверено.

- **BUG поиска — полный отказ от FTS4 (ADR-0091, #143, 2026-11-15):** после диагностики Huawei 677 (SQLite 3.32.2, 3647 песен, индекс 0; «маль» 19 совпадений за 110–130 мс в памяти) по решению владельца удалены FTS4 entity/DAO/index, обновления при импорте/индексации, `SearchProbe` и кнопка диагностики. Нормализованные ключи песен и групп создаются при загрузке, слова запроса нормализуются один раз, поиск остаётся подстрочным по всем пяти тегам, русская сортировка и ё/е сохранены. Room v7 с ручной миграцией 6→7 без удаления медиатеки, плейлистов или очереди; тесты миграции 6→7 и цепочки 1→7. `LibrarySearchTrace` оставлен для Huawei-замера `ms≤20`; CI точного HEAD и Huawei ещё ожидают.

- ADR-0090: шаг CI «Design resources match design/» (`design/tools/sync_android.py --check`) — ресурсы `ic_eno_*`, `bandit_*`, палитра, wordmark и launcher только из `design/`; шаблон issue «Нужен элемент дизайна» и метка `design-needed`, раздел «Дизайн» в шаблоне PR. Значки `ic_eno_play_next` / `ic_eno_queue_add` (временные из #134) заменены собранными `build_ui_icons.py` по формам с холста; UI Icons v1 — 24 значка.
- Дизайн в репозитории приложения: содержимое `enotone-design` (`a2afd4c`) перенесено в `design/` без истории Git — генераторы, эталонные PNG, исходники холста Android v2 (`design/canvas/`), журнал решений `design/docs/DECISIONS_ANDROID_V2_UI.md` и спецификация буферизации (раньше — документы проекта claude.ai). `tools/convert_bandit.py` → `design/tools/`; новый `design/tools/sync_android.py` переносит ресурсы в `:core:ui`/`:app` и пишет манифест `design/android-resources.sha256`. Правило `design-needed` в AGENTS. В ресурсах изменились только шапки-комментарии (путь генератора). Проверка в CI, ADR и значки `play_next`/`queue_add` из генератора — следующим PR.
- Инфраструктура (#144, ADR-0092): атомарная замена файлов состояния — `File.renameTo` отказывает
  при существующей цели на Windows, поэтому второе сохранение чекпоинта очереди, манифеста выхода
  и обложки не выполнялось; замена вынесена в `AtomicFileReplace` (`Files.move` с `REPLACE_EXISTING`,
  откат без `ATOMIC_MOVE` на ФС без атомарного переименования), `ArtworkPreviewRepository.atomicWrite`
  возвращает фактический результат вместо молчаливого отказа. Три теста, падавших на Windows
  (`QueueStateFileStoreTest` ×2, `QueueEditServiceTest`), проходят. Room, поведение плеера, дизайн
  и сетевой слой не менялись.
- CI (#144): шаг «Verify Room v1 schema matches committed JSON» проверял схемы v1–v4 и v6, пропуская
  5.json — v5 добавлена с проверкой `durationMs`/`firstSeenEpochMs` и таблиц `playlists`/`playlist_items`.
- Документы (#144): STATUS, ROADMAP, ARCHITECTURE, KNOWN_ISSUES, REQUIREMENTS и CURRENT_DECISIONS
  сверены с `main` `2761ae9` — D4a #133, M6-0/8a #134 и фикс повтора #132 числились как Draft.

- **Срочное исправление поиска по песням (Huawei, 2026-11-14, сборка 675):** запрос MATCH FTS4 на устройстве не завершался и держал базу — поиск показывал старый список, а следующее чтение медиатеки зависало («Читаем локальную медиатеку»). Песни ищутся в памяти, как альбомы и исполнители (`OfflineTrackCatalog.search`); FTS убран с пути интерфейса до разбора, индекс по-прежнему ведётся. «Проверить поиск» больше не выполняет MATCH — только план запроса (EXPLAIN QUERY PLAN), версию SQLite и поиск в памяти.
- Диагностика поиска по песням (BUG track search, 2026-11-14): в «Настройки → Диагностика» — обезличенный след последнего поиска (длина запроса, ответ FTS, показано/всего, применён ли ответ, время, класс ошибки) и кнопка «Проверить поиск» (версия SQLite, строки индекса, сравнение FTS с JOIN, FTS без JOIN и поиска в памяти на коротких пробах). Поведение поиска не меняется; исправление — после замера на Huawei.
- M6-0/8a (ADR-0089, Draft): чистый планировщик «Играть следующей» / «В конец очереди» с переносом дубликатов и стабильным shuffle; изменение Media3 без `setMediaSources`, обновление маршрутов WebDAV, предзагрузки и двухфайловой ревизии очереди; `LibraryViewModel` отдаёт события для Snackbar. JVM/Robolectric; UI и Huawei — после D4a в 8b. Служебные значки playlist_play/playlist_add; предложено добавить их в `enotone-design/tools/build_ui_icons.py`. CI ожидает.

- M6-0/7 (#128, ADR-0087): локальный FTS4-поиск префиксов и нескольких слов, нормализация ё/е (й сохраняется), сортировка ru Collator и игнорирование The у артистов, debounce 150 мс; Room v6 без потери данных. Paging только измерен, решение владельца ожидается; CI #602 зелёный до синхронизации с D3.3; Huawei и итоговый CI ожидают.
- Bugfix #132 (PLAY-02/PLAY-07): в режиме повтора одного трека при неожиданном `Media3 STATE_ENDED` заново запускается тот же item без изменения индекса очереди; для остальных режимов сохранён переход Next. Регрессия подтверждена падающим тестом на исходном коде в CI #604; добавлены JVM-тесты фейкового Media3-плеера, передачи repeat/shuffle в `SharedPlayerUiState` и Robolectric-тест реальных нажатий. Huawei ожидает проверки; дизайн, Room и формат очереди не менялись.
- D3.3 (ADR-0088, решение владельца после проверки D3.2): переключатель «Прозрачные панели» оставлен и теперь управляет и верхними панелями — закреплённым заголовком вкладок и полоской прокрутки альбома. Выключен — заголовок при прокрутке сплошной с линией снизу, включён — 84 % с размытием. Подпись настройки обновлена.
- D3.2 (ADR-0088, решения владельца по сборке D3.1): на вкладках «Песни», «Альбомы», «Артисты», «Авторы» заголовок (название, поиск, счётчик, на «Песнях» — кнопки) закреплён, список идёт под ним — с размытием и линией при прокрутке; полоска варианта B осталась только у альбома. Поиск: «Найдено N песен / альбомов / артистов / авторов», «Ничего не нашлось» (вместо «Найдено групп»). Новая настройка «Оформление → Прозрачные панели» (по умолчанию выкл.): мини-плеер и нижняя панель на 72 % с размытием 24 dp; отдельный файл настроек, `UiAppearance` не тронут. «Сейчас играет»: ручки нет — закрытие только свайпом вниз; обводка обложки (белая/чёрная 35 %) и крупная тень `Modifier.enoShadow`. Палитра v1.5 и служебные значки — копии `enotone-design` `a2afd4c`. Roborazzi: новые `albums_scrolled_*`, `translucent_dock_*`, `settings_appearance_*`, обновлены «Песни» и «Сейчас играет».
- D3.1: доработка каркаса по макетам Android v2 (ревью сборки 578) — «Играть» (было «Воспроизвести») и «Перемешать» одного вида везде и только на «Песнях» и альбоме; крупный заголовок со значком поиска и счётчиком «3 590 песен / N альбомов / N артистов / N авторов»; поле поиска раскрывается по значку, поиск есть и в полоске прокрутки; полоска — одна строка с круглыми Ø 40; «Артисты», «Авторы альбомов»; «Сейчас играет»: значки перемешивания/повтора без розовой заливки, тонкая линейка; «Домой»: значок «ползунки», Бандит выглядывает из карточки; «⋮» в строках без подложки, статичная «волна» разной высоты. Служебные значки поиска, «ползунков» и «закрыть» — из утверждённых макетов. Снимки экранов `:app` (Roborazzi) для сверки с макетами. Удалены 4 неиспользуемых значка ADR-0073.
- D3 (#126, ADR-0086), Huawei PASS `0.6.2-preview.578`: каркас навигации Android v2 — плавающая нижняя панель «Домой · Песни · Альбомы · Артисты · Авторы», закреплённый мини-плеер v2 (две кнопки, прогресс), «Сейчас играет» сворачивается свайпом вниз и ручкой «Свернуть», «Домой» C2 (вход в «Настройки», «Перемешать всё · N песен» с Бандитом), прокрутка вариант B: заголовок, поиск и кнопки едут со списком, полоска с размытием (Haze 1.7.2) и «Играть»/«Перемешать». Навигация — `AppNavigator` вместо флагов. Удалены `CompactLibraryNavigation`, старый мини-плеер, 3 значка ADR-0073. Huawei — ожидает.
- Закрытие D2: ревью «что удалить» — удалены 10 неиспользуемых значков ADR-0073 (`ic_action_close/expand/pages/search`, `ic_music_add/cast/filter/lyrics/queue/star`); STATUS, DESIGN_PLAN, ROADMAP.
- D2b (#123): stateless-компоненты Android v2 в `:core:ui` (EnoIcons/Icon, Бандит 12 поз, wordmark drawable, пилюли, круглая кнопка, волна проигрывания, строка трека, плитка альбома, детерминированный аватар); Preview обеих тем и Roborazzi-галереи с синтетическими названиями, unit-тест аватара. В экраны не встраиваются до D3–D6. Окантовка обложки поверх картинки; одна галерея-превью вместо восьми.
- D2a (#122, ADR-0084): новый `:core:ui` и 39 перенесённых без изменения данных ресурсов D1; палитра v1.4 из `enotone-design` `907a01c`; общая Material 3 тема «Графит»/«Фарфор», Unbounded/Onest variable, радиусы, тени; Roborazzi с двумя темами. Старый строковой тест Graphite заменён на поведенческий тест `UiAppearance`; layout и user data не менялись. Huawei PASS `0.6.2-preview.566` (DES-01).

- Разработка версии 0.6.2.
- M6-0/6 (Draft `feature/m6-0-6-room-v5`, ADR-0085): Room v5 добавляет версионную длительность и таблицы модели плейлистов; `:data:playlist` реализует FAVORITES без UI. Длительность читается только из уже загруженных FLAC/MP3 заголовков или записывается при воспроизведении; старые треки не дочитываются автоматически. Выход атомарно удаляет плейлисты и элементы аккаунта. Тесты миграции, DAO, парсера и очистки; Huawei-приёмка ожидает владельца.
- Качество (по ревью «что удалить»): detekt **блокирующий** с базовой линией в каждом модуле (429 записей) и CI-проверкой «не растёт»; CI проверяет покрытие индекса ADR. Удалены Gson (очередь — встроенный `org.json`, старые файлы читаются), `ManagedIndexMode`, 15 неиспользуемых строк. Формат зашифрованного входа вынесен в `CredentialEnvelope` с тестами ACC-06. Решения владельца: O-18 (индексация после остановки — только по кнопке), LIB-04 (повторного импорта нет).
- Процесс: `AUDIT_PROTOCOL` (режимы ревью/аудита, формат замечаний, пороги сложности, механизм сокращения, текст для ChatGPT), каталог `SCENARIOS` (~50 сценариев с ID и последними результатами, события жизненного цикла, погрешность позиции), журнал `REDUCTION_REVIEWS` — первое ревью «что удалить». TESTING и ROADMAP сокращены, история — в `docs/archive/`. M6-0/5 закрыт: smoke `0.6.2-preview.522` PASS; открыт D2. Статусы ADR 0044–0049 и 0083 исправлены; R-9.4 (защита `main`) выполнено.
- M6-0/5b (Draft PR): ADR-0083, поэтапное выделение моделей в `:core:model` и независимых классов в `:feature:library/player/settings`, полные реализации Now Playing и Home, а также UI видимости страниц перенесены через прежние ресурсные фасады `:app`, удаление пяти невостребованных пустых модулей; `:data:playlist` резервирован для M6-0/6. Остальные ресурсозависимые экраны и ViewModel по-прежнему в `:app` до решения R-контракта на D2–D6. Kotlin-алгоритмы, Room v4, ресурсы Android v2 и подпись Stable Preview не менялись. CI/ревью ожидаются.
- M6-0/5a (PR #118, слит, `main` `2c3468c`, CI #508): Robolectric/Compose UI/Room миграции и DAO, маршруты настроек/плеера, флаг выхода и интент уведомления. После ревью удалены 6 доказанно заменённых Python contract-файлов, 18 policy/частичных оставлены с пофайловым обоснованием; добавлены реальные SharedPreferences и RU/EN Resources тесты. Room v4, дизайн и сеть без изменений. CI #504 до доработки зелёный; повторный CI нового HEAD — ожидается.
- O-17: владелец подтвердил PASS на `0.6.2-preview.493` (2026-11-13): уведомление открывает «Сейчас играет», в том числе после смахивания; «Назад» и продолжение музыки работают.
- Нажатие на уведомление воспроизведения открывает приложение на «Сейчас играет» (`setSessionActivity`; дефект Huawei 2026-11-13). Смахивание из недавних во время воспроизведения музыку не останавливает — решение владельца 2026-11-13 (O-17).
- M6-0/4c (#114) на Huawei `0.6.2-preview.487`: обновление с новыми файлами PASS; пауза/остановка/выключенный экран — только JUnit до большого импорта. ROADMAP актуализирован (4b-2, 4c, аудит).
- M6-0/4c (#114): службы индексации тегов и подготовки обложек разделены на Android lifecycle, RAM-состояния и тестируемые runner-ы с портами. Удалены неиспользуемые методы слоя данных, сводка пилота и BOUNDED; Room v4, непрерывная индексация, контрольные точки, `NO_ART`, сетевые лимиты, уведомления и дизайн сохранены. Добавлены JUnit с фейками и адаптированы существующие Python-проверки. Exact-HEAD CI и Huawei — ожидаются.
- Зависимости: Kotlin 2.3.10 → 2.4.21, kotlinx-coroutines 1.10.2 → 1.11.0, KSP 2.3.10 → 2.3.13, Gson 2.13.2 → 2.15.0 (вместо Dependabot #95 и #90).
- Внешний аудит 2026-11-13 закрыт: #109–#111 подтверждены на Huawei `0.6.2-preview.475` (владелец, «Всё ок»); защита ветки `main` включена (PR + CI `android`).
- Обложки (внешний аудит п. 5, ADR-0082): после импорта сбрасываются ссылки на обложки только у файлов новой версии (включая изменение лишь mtime), ключи ADR-0067 и сохранённый кэш не меняются; RAM-кэш альбома учитывает набор источников. JUnit планировщика.
- Воспроизведение (внешний аудит п. 4, 6, 7): позиция сохраняется сразу после перемотки, в том числе на паузе и из уведомления/гарнитуры (`onPositionDiscontinuity`); исполнитель и альбом из Room попадают в `MediaMetadata` очереди (мини-плеер, «Сейчас играет», уведомление); чекпоинт очереди хранит предыдущую структуру на диске — гибель процесса между записью структуры и позиции восстанавливает прежнюю очередь целиком. JUnit, включая имитацию гибели процесса.
- Актуальность медиатеки и навигация (внешний аудит п. 2, 3): общая ревизия `LibraryDataRevision` растёт после импорта списка, завершения индексации (и каждые 500 прочитанных треков), подготовки обложек и обновления тегов альбома; открытая медиатека и каталог плеера перечитываются без пересоздания экрана. Переход с «Домой» — пронумерованное событие существующей ViewModel (возврат из «Сейчас играет» выбор не сбрасывает), скрытие страниц применяется к открытой медиатеке. JUnit. Аккаунт (#108) подтверждён на Huawei `0.6.2-preview.464`.
- Аккаунт (внешний аудит 2026-11-13, п. 1 и 8): рабочий вход для настроек, медиатеки и плеера — только подтверждённый (восстановленный из Keystore или успешно проверенный), поля формы до проверки никуда не передаются и не редактируются после входа. Незавершённый выход блокирует импорт, индексацию, обложки, медиатеку и восстановление очереди до успешного повтора «Выйти», в том числе после перезапуска (флаг без личных данных). JUnit. Документы: R-7.3 (`onTimeout` обработан), число замечаний detekt; мини-плеер вне «Настроек» подтверждён на Huawei `0.6.2-preview.462`.
- Мини-плеер убран из «Настроек» и «Диагностики» (O-10 уточнено владельцем 2026-11-13: только экраны музыки). Чистка «Настроек» #106 подтверждена на Huawei `0.6.2-preview.460` (п. 1–6).
- Чистка «Настроек» (#106, ADR-0081, O-16): удалены устаревшие инструменты M0–M3 (пилоты, чтение одного файла, путь к тестовому файлу, Depth infinity, подсчёт файлов, офлайн-проверки, ограниченная сессия, поиск и точечная переиндексация в аудите, переключатель A/B кэша) и ~60 строк ресурсов. Основной экран сгруппирован карточками Graphite: Облако → Медиатека → Страницы → Оформление → Обложки; после паузы/сбоя — понятный текст и «Продолжить»/«Повторить», сетевые ошибки без HTTP-кода. Подэкран «Диагностика»: проверка соединения, коды обновления медиатеки, воспроизведение и очередь, «Треки без тегов» (только просмотр). JUnit обновлены (продолжение, ошибка без кода, санитизация, аудит). Ресурсы дизайна v2 не тронуты.
- M6-0/4b-2 (#104): оставшиеся операции настроек перенесены в LibraryIndexingViewModel, ArtworkSettingsViewModel, DiagnosticsViewModel и gateway через AppContainer; BackgroundWorkLauncher изолирует службы и RAM-handoff. SettingsScreen разделён на небольшие разделы без изменения разметки, Preview, удалён openLibraryDatabase. Kotlin-тесты действий, подтверждения/отмены, повторных нажатий, автообложек/очистки и санитизации небезопасного фейкового ответа; удалены 5 строковых тестов UI, оставшиеся проверки безопасности перенесены на порт. Дизайн, версия, Room, playback и CI сохранены; Huawei smoke ещё не проведён, DESIGN_PLAN не открывает D2.
- Документация после 4b-1: ADR-0080 «Действует», ADR-0043 «Заменено» в индексе; CURRENT_DECISIONS, AGENTS, README, KNOWN_ISSUES без упоминаний «до слияния 4b»; закрытые дефекты #92 убраны из KNOWN_ISSUES, TESTING п. 10–11 обновлены.

## 0.6.1 — 2026-11-12

Принята владельцем на Huawei: `0.6.1-preview.446` (`main` `afa624d`), git-метка `v0.6.1`; проверка Б-1 полностью.

- M6-0/4b-1 (PR #100, 2026-11-12): `AccountSettingsViewModel` + 4 `@Preview`, проверка WebDAV с автоматическим сохранением входа в AES-GCM Keystore, подтверждаемый многоэтапный `AccountSignOut` с удалением записей текущего `sourceKey`, очереди и обложек без затрагивания общих WebP. DAO без изменения схемы Room v4, фейковые JUnit и файловый тест сохранения общих мастеров, `MainActivity` 20 строк; ADR-0080 вместо добровольного ADR-0043. Исправлено замечание ревью: необязательная привязка MediaSession при выходе, общий `AccountSession`/StateFlow очищает медиатеку и плеер без перезапуска; JVM-тесты поведения. Остаток технического экрана выделен в 4b-2, Huawei Б-1/Б-2 не проверены, точный HEAD CI ожидает.
- Документация: STATUS/ROADMAP/REQUIREMENTS сверены после приёмки 0.6.0 (релиз `v0.6.0` с APK), R-9.2 — частично.

## 0.6.0 — 2026-11-12

Принята владельцем на Huawei: `0.6.0-preview.429` (`main` `f6a1359`), git-метка `v0.6.0`. Включает всё ниже.

### нумерация версий (2026-11-12)

- `versionName` = `0.6.0`; Stable Preview — `0.6.0-preview.<номер CI>`. Версия показывается первой строкой в Настройках. ADR-0078, процедура — RELEASE.md.
- После слияния #98 (D1): статусы ADR-0079, ROADMAP, REQUIREMENTS (O-08, O-14; нумерация версий — O-15), STATUS. Дизайн привязан к этапам: M6-0/5 открывает D2, M6-0/6–7 нужны для D4, M6-0/4b–4c — для D6; правило в AGENTS.md; строка в KNOWN_ISSUES о неиспользуемых ресурсах.

### M6-0/R (D1): ресурсы дизайна Android v2 (2026-11-12)

- Иконка приложения v2.0 (adaptive: Бандит на «Графите» + legacy PNG), `android:icon`/`android:roundIcon` в манифесте — единственное видимое изменение.
- Неиспользуемые пока ресурсы для шагов D2–D6: 19 значков `ic_eno_*` (UI Icons v1), `enotone_wordmark` с цветами темы, 12 поз Бандита (`drawable-nodpi/bandit_*.webp`, `tools/convert_bandit.py`), палитра `eno_*`, шрифты Onest/Unbounded (OFL); `tools:keep`. Источник — `enotone-design` `ea2931c`.
- `docs/DESIGN_PLAN.md` — порядок переноса дизайна; [ADR-0079](docs/DECISIONS/ADR-0079-design-resources-v2.md); AGENTS, ROADMAP, CURRENT_DECISIONS, REQUIREMENTS (O-08, O-14), TESTING (п. 13), THIRD_PARTY_LICENSES.

### исправления по Huawei 2026-11-12

- Восстановленный трек до первого Play показывал шкалу на нуле и «--:--»: длительность теперь сохраняется в файле позиции (необязательное поле `durationMs`, старые файлы читаются) и показывается до подготовки плеера.
- Возврат из «Сейчас играет» сбрасывал список медиатеки в начало (регрессия #92): состояния прокрутки сохраняются через `SaveableStateHolder` / `rememberSaveable`.
- Регулятор громкости удалён полностью — код, строки, иконки (решение владельца, REQUIREMENTS O-12); строковые проверки переведены на запрет.

### матрица требований (#93, 2026-11-12)

- `docs/REQUIREMENTS.md`: все требования ТЗ и решения владельца O-01…O-11 со статусом и доказательством; правило в AGENTS.md — каждый PR обновляет затронутые строки. После слияния #92 строки O-10, R-3.9, R-4.3, R-6.6d обновлены.

### M6-0/4a: слой представления медиатеки (#92, слит 2026-11-12)

- Общий Activity-scoped `PlayerViewModel` восстанавливает очередь при запуске на любом экране и ведёт мини-плеер на Home / Library / Settings; строка диагностики checkpoint; JVM-тесты атомарной пары и отката. Проверка на Huawei открыта.

- [ADR-0077](docs/DECISIONS/ADR-0077-presentation-layer.md): `EnoToneApplication`, ручной `AppContainer` с общей Room v4, `LibraryRepository` с IO, `PlaybackConnection` со снимками Media3 и `LibraryViewModel` + одним `StateFlow`.
- `OfflineLibraryScreen.kt` сокращён до 118 строк; неизменённая Graphite Material 3-разметка находится в `LibraryScreenContent.kt`. Добавлены четыре фиктивных @Preview, JVM-тесты состояний/поиска/очереди/восстановления и чистого преобразования каталога.
- Убраны завязанные на старый Kotlin-файл Python-проверки строк; оставлен временный защитный контракт без `stopPlayback` и секретов в `Intent` на новом владельце кода. Mock WebDAV не менялся. Подробное сопоставление — описание PR #92.
- Room-схема, WebDAV-клиенты, `:playback`, внешний вид и правила получения обложек не изменены. CI exact HEAD и Huawei smoke должны быть подтверждены отдельно; никаких PASS заранее.

### M6-0/8: инструменты качества (2026-11-12)

- Gradle Wrapper 8.13 (`./gradlew`) с проверкой SHA-256 дистрибутива; проверка `gradle-wrapper.jar` в CI.
- detekt 1.23.8 + правила ktlint (detekt-formatting) для всех модулей, **только отчёт** (артефакт `detekt-reports`); 546 замечаний — к разбору в M6-0/4–5. ADR-0076.
- CI: JUnit и Android Lint во **всех** модулях (раньше lint только `:app`).
- Dependabot: Gradle еженедельно (группы Kotlin+KSP, Media3, Room), GitHub Actions ежемесячно.

### M6-0/3: сохранение очереди (2026-11-12)

- [ADR-0075](docs/DECISIONS/ADR-0075-queue-persistence.md): два атомарных JSON v1 в noBackupFilesDir с общей ревизией (большая очередь/перестановка пишется только при изменении очереди или shuffle, маленькая позиция/repeat — периодически), Gson через version catalog, восстановление seed из Room с порционным заполнением без сетевого prepare до Play, числовая диагностика restoreSeedMs; поведенческие JUnit-тесты рассинхронизации и очереди 3590. Слито как #82 (squash `130f2f7`); проверка на Huawei — по TESTING.

### M6-0/2: общая база данных и удержание Wi-Fi (2026-11-11)

- `EnoToneDatabase.getInstance()` — один экземпляр Room на процесс вместо создания и закрытия новой базы в 20 местах UI и сервисов; файл базы и схема v4 не изменены, данные на устройстве сохраняются.
- ExoPlayer: `setWakeMode(C.WAKE_MODE_NETWORK)` и разрешение `WAKE_LOCK` — Media3 удерживает Wi-Fi только во время воспроизведения/буферизации.
- Контрактный тест имени файла базы перенаправлен на `EnoToneDatabase.kt`.

### M6-0/1: порядок в документации (2026-11-11)

- Начат этап M6-0 — устранение технического долга по итогам аудита ([ADR-0074](docs/DECISIONS/ADR-0074-m6-0-tech-debt-plan.md)); визуальное направление заморожено на ADR-0073.
- `docs/STATUS.md`, `docs/KNOWN_ISSUES.md`, `docs/TESTING.md` переписаны как описание **текущего** состояния; прежние журналы (включая Huawei #301 «Работает» и все числовые отчёты) перенесены без изменений в `docs/archive/`, туда же — `REVISION_2026-11-10.md` и `UI_REVIEW_2026-11-10.md`.
- Добавлен индекс ADR с фактическими статусами (`docs/DECISIONS/README.md`).
- `AGENTS.md` исправлен: текущий UI — ADR-0073 (ранее ошибочно ADR-0069), добавлены правила ведения документации и запрет новых строковых contract-тестов.
- `ARCHITECTURE.md`: раздел о фактическом состоянии модулей; `ROADMAP.md`, `CURRENT_DECISIONS.md`, `README.md` — этап M6-0, устаревшие UI-разделы сведены к истории.
- Код приложения не менялся.

### Graphite Material3 (2026-11-11, PR #78)

- Убраны цветные пользовательские акценты, настройка акцента и цветные фоны обложек в UI; System/Dark/Light остаются.
- Нативная `NavigationBar`, поднятый `Surface` мини-плеера, действующие разделы без Radio/Search-фикций.
- Now Playing с графитовым тональным переходом, нативными Material 3 `Slider`, `FilledIconButton`, реальными Media3 и STREAM_MUSIC, без Lossless/Lyrics/Cast/Favorites/Queue заглушек.
- Альбомный экран нейтрален, сохранены Play/Shuffle и меню переиндексации. Room v4, WebDAV и постоянный master artwork 1200px без изменений.
- Исторические визуальные ADR-0068–0072 заменены ADR-0073; Huawei-приёмка после подписанной APK.

### screenshot-parity Huawei / ADR-0072 (2026-11-11)

- Apple Music Android reference: toolbar + постоянный поиск, однострочные Play/Shuffle, альбомная страница с цветным фоном и белой play-капсулой, 3 радиальных слоя Now Playing и тонкая полоса перемотки, отдельные более округлые мини/таб капсулы.
- Отключённые заглушки: избранное, добавление, фильтр, lyrics/cast; системная громкость, Media3 и локальный поиск работают.
- Нет изменений Room v4, WebDAV и 1200px постоянных обложек; аппаратное визуальное сравнение обязательно.


### новая визуальная реконструкция Apple Music / ADR-0071 (2026-11-11)

- Нейтральные цвета с подъемом #1C1C1E / #F2F2F7, красный по умолчанию #FA586A / #FA233B, прежняя настройка одного акцента и системной/темной/светлой темы.
- Типографика, подписи табов, отдельный mini-player над навигацией, свайп вверх, большие заголовки, сетка двух альбомов, списки артистов и песен, реальные Play/Shuffle.
- Now Playing с тремя радиальными цветными пятнами в обеих темах, белым контентом, 334dp верхним пределом обложки, тенью/PAUSED 0.84, seek, transport, системной громкостью.
- Без дополнительной сети/Room и фиктивных lyrics/AirPlay; см. ограничения и ручную приёмку в ADR-0071.

### Huawei fixes after Stable Preview #314 (2026-11-11)

- [ADR-0070](docs/DECISIONS/ADR-0070-vivid-artwork-system-bars.md): более насыщенные цвета обложки на трехступенчатом Now Playing градиенте, отсутствие видимых динамических «Пауза»/«Буферизация» и сдвига транспорта, тень с радиальной глубиной.
- Прозрачные status/navigation bars и безопасная edge-to-edge компоновка; фон плеера под системными полосами.
- Без новых WebDAV-запросов, без изменений Room/Media3/постоянных обложек. Новую Huawei-проверку фиксировать отдельно.

### нейтральное оформление Android (2026-11-11)

- [ADR-0069](docs/DECISIONS/ADR-0069-neutral-floating-artwork-ui.md): настраиваемые тёмный/светлый режимы, один сохраняемый цветной акцент и нейтральные серые поверхности.
- Навигация с мини-плеером поверх списков единым закруглённым островом и тенью, без мини-прогресса; Now Playing — локальные цвета обложки, градиент по режиму, тень и анимация PAUSED.
- Без изменений Room v4, WebDAV/Media3 и 1200px постоянных обложек; **ещё не подтверждено на Huawei**.


## 2026-11-11 — принято на Huawei: Stable Preview #301, постоянные обложки и M1

- **PR #71** (merge `a5c8962`, exact-HEAD CI #300: 19/19; подписанная Stable Preview [#301](https://github.com/metravolokos/enoTone-android/actions/runs/42971807110): 23/23). Владелец установил APK и сообщил **«Работает»** — базовая функциональная приёмка, **не** замена отдельным offline/фоновым/perf тестам.
- Вместо исторического дискового кэша **1320 px / 64 МиБ / `cacheDir`** принят **постоянный мастер WebP до 1200 px** в `filesDir/enotone-artwork-v2`, без автоматического дискового LRU. Контентная дедупликация по SHA-256, локальные экранные размеры, ленивая миграция прежнего временного кэша.
- Общая выбранная обложка реального альбома для сетки, деталей, строк треков, мини-плеера и Now Playing. «Неизвестный альбом» не объединяет разные песни одним изображением. В Настройках — **ON_DEMAND** (по умолчанию) и **AUTO_AFTER_IMPORT** (опционально), фоновые прогресс/Pause/Stop, занимаемое место и ручная очистка. Source/album refs инвалидируются при явном обновлении даже при том же ETag.
- **Плейлисты:** принята будущая схема «обложка плейлиста ссылается на сохранённый мастер альбома», **без готового UI и назначения обложки**.
- **PR #70** (merge `ae7e275`, CI #294: 19/19; аппаратная базовая проверка Preview #295) завершает M1: единый инкрементальный импорт/обновление с жанром, дополнительная проверка size/mtime при равном ETag, редкая подтверждаемая полная переиндексация и подготовка scoped reindex альбома/ARTIST/ALBUM ARTIST без контекстных меню.
- Разделено текущее принятое состояние и старые Draft: [CURRENT_DECISIONS](docs/CURRENT_DECISIONS.md) / [ADR-0066](docs/DECISIONS/ADR-0066-indexing-finalization.md) / [ADR-0067](docs/DECISIONS/ADR-0067-permanent-album-artwork.md). Старые записи журнала ниже сохранены по дате.


### M1
- PR #7 merged после зелёного CI #31: системный MediaMetadataRetriever и нормализация тегов (NFC, fallback title).
- WebDAV Range источник и MediaDataSource: только HTTP 206 и Content-Range, 64 КиБ RAM-блок, 8 МиБ/128 запросов для **одного** файла.
- Добавлена ручная кнопка диагностического чтения тегов одного файла без отображения личного содержимого и без записи в Room; тесты MockWebServer, ADR-0018.
- Требуется зелёный CI и проверка на Huawei. Массовое чтение 3590 треков не начато.

## Подтверждённые этапы
- M0 WebDAV 207/206 на Huawei; M1 3590 файлов без пропусков, локальная Room показывает 3590 без обращения к облаку.

- Исправлена несовместимость debug APK при установке на Huawei: для тестов добавлен отдельный `app.enotone.android.preview`, который сохраняет прежнюю установку и Room. Артефакт переименован в `enotone-preview-debug-apk`, CI проверяет package ID и сертификат. Для будущих обновлений нужен постоянный signing key (ADR-0019).

- После ошибки тегов на Huawei Preview #36 добавлены фиксированные обезличенные коды проблем Range (HTTP/status/Content-Range/ETag/лимиты/сеть) и отдельный первый GET перед MediaMetadataRetriever. Сохраняются прежние лимиты, число тестируемых файлов — 1.

- Huawei Preview #38: `RANGE/BAD_CONTENT_RANGE/HTTP 206/1 GET/0 байт`. Добавлена классификация отличий Content-Range и безопасные числовые границы ожидания/ответа, без сырого заголовка и личных данных (ADR-0021). Транспорт и лимиты не ослаблены, ждём CI.

- Huawei Preview #40: `BAD_CONTENT_RANGE/FORMAT`. Исправлен собственный WebDAV parser: теперь поддерживается предусмотренный RFC 9110 `Content-Range bytes start-end/*`, при обязательных точных границах и байтовой длине; тесты отказов для неверных границ. Это ещё не подтверждённое поведение сервера (ADR-0022).

- Huawei Preview #42: `BAD_CONTENT_RANGE/FORMAT_EQUALS_SEPARATOR`. Реализована узкая совместимость с нестандартным `Content-Range: bytes=start-end/total` Cloud.Mail.ru. Начало/конец/размер тела/ETag/лимиты продолжают проверяться; тесты двух блоков и недопустимых ответов (ADR-0023). Требуется CI и проверка одного файла.

- Huawei Preview #45: **первый успешный реальный разбор тегов** одного файла — title/artist/album доступны, 50 Range-запросов, 3 276 800 байт.
- Добавлен ограниченный ручной слой LibraryTagStore для атомарного сохранения тегов одного файла в Room v1 по совпадению версии, без изменения схемы и без массовой загрузки (ADR-0024). CI и проверка на Huawei ещё не проведены.

- Huawei Preview #47: фактическая запись тегов в Room=1; title=1, artist=0, album=0; 39 GET и 2 490 368 байт (2,375 МиБ).
- Добавлена офлайн-кнопка агрегированных счётчиков сохранённых тегов из Room для проверки после перезапуска (ADR-0025). Текст/пути/ETag не выводятся, нет сети и изменений схемы. Ещё требуется CI и Huawei приёмка.

- Huawei Preview #49: без WebDAV получены 3590 сохранённых файлов и 1 набор тегов (title/artist/album/albumArtist присутствуют). Полный перезапуск отдельно не подтверждён.
- Draft perf M1: 4-блочный LRU RAM на 256 КиБ вместо одного 64-КиБ блока, числовые счётчики возвратов/вытеснений, тесты отсутствия повторных GET. Лимиты и безопасность HTTP без изменений (ADR-0026).

- Начат эксперимент fast metadata MP3/FLAC (ADR-0027): читать ID3v2.3/v2.4/ID3v1 и Vorbis Comments напрямую через текущий безопасный WebDAV Range, пропускать крупные обложки без скачивания. Опциональная однофайловая диагностическая кнопка, тесты synthetic MP3/FLAC и 2-GET MockWebServer. Полная индексация 3590 файлов не включена.

- Huawei Preview #54: FLAC Vorbis title/artist/album, **1 GET/65536 байт**, Room saved=1. MP3 ID3v2.4 ранее 3 GET/196608 байт/Room saved=1.
- Draft M1: ручной ограниченный индексатор до 10/20 треков, общий бюджет GET/байт/времени, сохраняемые пофайловые статусы Room v2 с AutoMigration v1→v2 и безопасным пропуском неизменённых файлов. Полный каталог не сканируется, нужна CI/приёмка (ADR-0028).

### M1 pilot fault reporting (Draft PR #20)
- Раздельная офлайн-статистика успешных, временных ошибок, постоянных ошибок и ещё не проверенных файлов без нового WebDAV-запроса.
- Показывается только безопасный этап/код последнего сбоя и HTTP статус; значения исключений/путей/тегов не отображаются.
- Временные сбои можно повторить следующей ручной попыткой; постоянные пропускаются до изменения версии файла. Добавлены синтетические JVM тесты, лимиты пилота без изменений.

### M2 local tracks (Draft)
- Первый read-only экран «Треки»: список из Room без WebDAV, поиск по названию, исполнителю, альбому.
- Файлы без тегов показываются по имени файла; загружаются только существующие локальные метаданные, без фоновой индексации.
- JVM тестирование построения и поиска по 3590 синтетическим трекам; ADR-0030 и инструкция проверки.

### M3 one-track playback (Draft)
- По нажатию на трек в офлайн-медиатеке пробный Media3 ExoPlayer GET выбранного файла из Cloud.Mail.ru WebDAV; пароль только RAM и заголовок, редиректы запрещены; после блокировки GMS gate у OkHttp заменено на собственный HttpURLConnection Media3 DataSource со строгой проверкой HTTP 206 / Content-Range.
- Кнопки пауза/продолжить/стоп, безопасные коды ошибок, автоматическая пауза при сворачивании. Foreground-only без очереди и кэша.
- Новый тест валидатора WebDAV URL и ADR-0031; реальная совместимость на Huawei пока не подтверждена.

### M3 background MediaSession (Draft)
- Плеер вынесен из Compose-экрана в `MediaSessionService` с типом foreground mediaPlayback и стандартным медиауведомлением Android.
- Приватный локальный Binder передаёт секреты только в RAM; экран при закрытии отключается от службы, не останавливая воспроизведение.
- Добавлен contract-test AndroidManifest + жизненного цикла для безопасности; фон и медиа-кнопки на Huawei пока не проверены.

### M4-A local context queue (Draft)
- Следующий и предыдущий трек по текущему списку/поиску из Room, счётчик позиции, автоматический переход после завершения.
- Не более 10000 локальных записей, все данные очереди и credentials только в RAM MediaSessionService, без дополнительных PROPFIND и без массового скачивания.
- Синтетические JVM-тесты границ и 3590 треков, расширен contract-test службы; ADR-0033.

### M4-B native Media3 skip (Draft)
- Очередь поиска/списка передаётся ExoPlayer как настоящий плейлист. Next/previous/автопереход обеспечиваются стандартными Player-командами MediaSession и Android, а не вторым вручную изменяемым индексом.
- Для каждого трека новый безопасный источник выбирает его собственные размер и ETag, с прежним HTTPS-only/206/no-redirect и GMS-free gate.
- Синтетический тест маршрутизации 3590 элементов, тест контракта MediaSession и ADR-0034.

### M4-C repeat/shuffle (Draft)
- Режим повтора (выкл. → текущий трек → очередь) и включаемый случайный порядок через native Media3 Player.
- Состояние кнопок синхронизируется через Media3 listener и восстанавливается при возврате к экрану; лишние GET, новый кэш и миграции Room не добавлены.
- JVM-тесты повтора, contract-test и ADR-0035; Huawei ещё не проверен.

### M5-A transient current cache (Draft)
- Media3 SimpleCache/CacheWriter в app-private cacheDir: полная загрузка текущего файла отдельно от play/pause, read-only cache при воспроизведении, LRU 512 МиБ.
- Один файл до 256 МиБ при резерве 128 МиБ; ETag-versioned opaque cache keys, локальный прогресс в KiB, очистка на закрытии службы/новом запуске.
- Stream fallback при проблемах кэша; предзагрузка следующего и бесшовный switch уже открытого соединения — не здесь.
- JVM тесты границ/ключей, Python service contract, ADR-0036. Реальное поведение на Huawei ещё не проверено.

- M5-A startup performance fix (Draft): фоновой полнофайловый CacheWriter больше не запускается до первого Media3 READY; отложен на 900 мс и отменяется при BUFFERING/смене трека. Пауза не блокирует фоновой download. Регрессия Huawei #96 ~6 с подключения + 1 с буферизации, новая версия требует проверки на устройстве.

- M5-A A/B startup diagnostic: после неудачной попытки ускорить Preview #102 добавлены контроль cache-off по умолчанию (без SimpleCache), эксперимент cache-on и пять числовых длительностей до первого звука. Перенесено повторное чтение Room/валидация 3590 путей с каждого нажатия на открытие медиатеки. Пока не испытано на Huawei.

- M5-A startup investigation (#111, Huawei): на 3590 записях ~3,3 с синхронного Media3 setup и лишь ~0,44–0,59 с до READY; cache-off и cache-on почти одинаковы. Эксперимент: стартовать Media3 с выбранного ±2, после READY добавлять все остальные треки порциями по 32 без изменения итоговой последовательности. Добавлены цифровые фазы синхронного setup и прогресс постановки очереди, синтетические JVM тесты на 3590 элементов. До CI/Huawei — Draft.

### M5-B single next preload (Draft)
- После 100% текущего файла один serial Media3 CacheWriter скачивает следующий MediaItem согласно native Media3 order (shuffle/repeat, staged timeline); Pause не отменяет загрузку.
- Статусы current/next независимы, Stop и выбор другого трека отменяют оба worker, лимиты диска и строгий WebDAV GMS-free источник сохранены.
- JVM выбор следующего по Media3 ID (3590 синтетических записей), security contract, ADR-0037. До CI/Huawei — Draft.

### M6-A handoff and clean UI with default Material colors (Draft)
- Private anonymous measurement of track changes (button/auto/MediaSession), with numeric time-to-READY and time-to-isPlaying plus pre-cached-next boolean; no identifiers, telemetry or logs.
- Folded Room/Media3 debug traces behind optional diagnostics; default cache-on; added two current/next progress bars.
- After Huawei Preview #129 passed functional smoke, owner rejected carrying the old project's palette into Android: restored unmodified standard MaterialTheme colors; custom palette is deferred pending explicit Android design approval.
- Kotlin tracker tests, private service/static contract, default-theme contract, ADR-0038. Huawei #129 functions confirmed; exact-HEAD CI after palette revert pending.

### docs: сверка оригинального ТЗ и актуальной дорожной карты (2026-11-09)
- Обновлён ROADMAP по подтверждённым Huawei/CI этапам M0–M6-A, явно отделены принятые срезы от неполных требований M1/M2/M3/M4/M5 и будущих M7–M9.
- Исправлены устаревшие вопросы об ожидании приёмки M0, зафиксировано ожидание аппаратной проверки seek в отдельном Draft PR #30 (CI #138 зелёный). Никаких изменений runtime, APK или сохранённой Room.

### M6-B current-track seek (Draft)
- Доступный Material3 Slider для перемотки внутри текущего Media3 трека, позиция и длительность с обновлением раз в 500 мс.
- Сервис принимает только ограниченную цель seek при известной длительности и доступной Media3 seek command; единственный seek отправляется после отпускания ползунка. Existing GMS-free HTTPS Range + temporary cache и быстрый staged-плейлист не изменены.
- Pure Kotlin policy/JVM tests, Python security/UI contract, ADR-0039; Huawei smoke pending. Остаются стандартные цвета Material Design, прежние палитры не импортируются.

- fix(m6-b): после отрицательного Huawei Preview #138 кнопки Next/Previous возобновляют Media3 воспроизведение, даже если предыдущий был на Pause/ENDED; при неожиданном ENDED добавлено одно отложенное guarded auto-next без нарушения явного Pause, аудиофокуса или Repeat One. Новые unit/static контракты. Проверка на Huawei после нового CI **ожидается**.

- fix(m6-b): исправлена ложная надпись «Пауза» при Media3 BUFFERING/ENDED: now UI status derived from player.playbackState/playerError. Сохраняется стандартная палитра Material Design и безличная диагностика.

- fix(m6-b): Media3 DataSource разрешает точный EOF (`position == remoteSize`), без HTTP-запроса, и возвращает `RESULT_END_OF_INPUT` при чтении; запрос за пределами источника выдаёт стандартную ошибку IO 2008. Сохранены строгие WebDAV Range/ETag проверки. Добавлены `PlaybackReadWindowTest` и whitelist-only диагностические этапы HTTP/Range/read без приватных сообщений. Ошибка 2000 Huawei #147 требует повторной проверки — не считать исправленной до аппаратного smoke (ADR-0040).

## M6-B — принята на Huawei (2026-11-09)
- Перемотка и воспроизведение на границах треков подтверждены в Preview #157; работают обычные/shuffle автопереходы, Next после Pause, ручной Next в shuffle и repeat-one.
- CI #157 зелёный на точном HEAD `7c058e5e257982a38d021aff76e639f927f7f2d6`, PR #30 объединён (`6d14ee81d3da50c611f854ddaf140930dfb745d3`). Не заявлены неподтверждённые zero-GET, gapless или окончательная первопричина прежнего IO 2000.

### opt-in stable Preview update channel (Draft)
- Separate same-package `app.enotone.android.preview` signed build for in-place upgrades preserving Room; only main branch with explicit secret-backed PKCS12, fingerprint pin and opt-in flag. Default isolated per-run debug APK unchanged; playback/Room/network code unchanged. First stable installation starts with a new private Room; previous `.preview.rN` data cannot be transferred. CI and Huawei update test required.

## Hardware verification — stable Preview #167 (2026-11-09)
- Owner installed first signed stable Preview from successful CI #167; Huawei startup and preservation of imported `/AllMusic` Room list after app restart confirmed. **No update-in-place acceptance yet.** Historical 30 tags from isolated preview packages not assumed present. Documentation-only follow-up triggers a subsequent main-signed build for overwrite test; runtime and Room schema unchanged.

## Huawei acceptance — stable Preview update #169 (2026-11-09)
- Signed #169 installed over #167 without uninstalling; existing Room music list remained accessible and playback works after re-entering password. Persistent update channel accepted on Huawei. Encrypted credential saving is a separate opt-in Draft change.

### M0-K optional credential vault (Draft)
- AES-256-GCM key generated in AndroidKeyStore; only encrypted email/password stored in non-backed-up private SharedPreferences after explicit button press, with restore on next activity launch and explicit erase. Failure falls back to manual sign-in; Room, GMS-free WebDAV and Media3 unchanged.

## Huawei smoke — opt-in secure sign-in #172 (2026-11-09)
- Owner confirmed that saving and restoring sign-in works on signed Stable Preview #172, and the existing local library and playback remain accessible. **Credential deletion smoke remains open**; full feature acceptance is pending this separate check. No additional code changes.

## Accepted on Huawei — M0-K secure credentials (2026-11-09)
- Owner confirmed both opt-in saved-login restore and explicit removal after restart in Stable Preview #172, with Room music list preserved and no new import. Safe sign-in lifecycle accepted; no runtime changes in this docs PR.

## Huawei acceptance — M2-A and first stable 10-file tag pilot (2026-11-09)
- On-device #177: user confirmed both group tabs populated after bounded 10/10 MP3/FLAC scans (12 HTTP GET, 786432 bytes, zero errors); tracks play/skip in grouped context. Full library indexing not performed.

### M1 bounded manual resume (Draft)
- New explicit Resume button for up to 100 next unprocessed candidates, still using existing per-run ceilings of 60 GET, 4 MiB, ~180 seconds, and unchanged per-file Room checkpoint. No background scan or bulk import, and existing 10/20 pilot behavior unchanged. Huawei smoke pending.

## Huawei M1 bounded resume #179 and M2 Album Artist precedence (2026-11-09)
- Owner reported 52/52 saved tags, 60 GET / 3932160 bytes, zero errors, stop NETWORK_BUDGET; 62/3590 indexed total. Existing checkpoints continue to survive upgrades; multi-run stop/resume acceptance pending.
- Correct artist navigation to prioritize Album Artist over per-track Artist; retain both independent fields, accept common FLAC Vorbis Album Artist tag aliases. Existing Room schema and WebDAV/Media3 unchanged; on-device grouping smoke still pending.

### M1 managed indexing (Issue #40, Draft 2026-11-09)
- Foreground-only opt-in managed tag indexing over four capped existing pilot passes, up to 240 GET / 16 MiB per session (each <=60 GET / 4 MiB), Wi‑Fi by default, explicit cellular consent, pause/resume/stop, onStop cancellation and Room checkpoint reuse. No change to playback/Room schema/Keystore/parser; Huawei acceptance pending.
- Huawei accepted #181 Album Artist navigation and #179 bounded 52/52 tag indexing (62 total); no automatic 3590-file scan.

## Draft — M1 Background indexing (2026-11-09, ADR-0047)
- Индексация по нажатию теперь запускается отдельной службой `dataSync` и продолжается при закрытом экране, если ОС не остановила службу. Постоянное уведомление с действиями Пауза/Стоп.
- Снят Wi-Fi-only фильтр и удалён чекбокс разрешения мобильной сети. Любой доступный тип сети; сетевые ошибки не обходят бюджет.
- Конкретные лимиты 60 GET/4 МиБ на порцию и 240 GET/16 МиБ на сессию, SQL checkpoint по каждому файлу, отсутствие повторного PROPFIND, приоритет Album Artist и безопасное хранение credentials **без изменений**.
- Статус Draft: не объявлять аппаратную проверку Huawei завершённой до exact-HEAD CI и Stable Preview.


## Draft — M1 Parallel metadata reads & bounded retries (ADR-0048, 2026-11-09)
- 4 параллельных MP3/FLAC файла в управляемой фоновой индексации, до 1 последовательного HTTP Range внутри каждого файла; общий атомарный budget ≤60 GET/4 МиБ за порцию.
- При единичном RETRY_NETWORK/RETRY_HTTP — до 2 повторов с паузой, не останавливать всю сессию; при каскадных сбоях/429 и 401/403 — защищённая остановка.
- Отображать безопасную классификацию последней временной ошибки; сохранять Room checkpoint, существующий Album Artist, GMS-free и отсутствие Wi-Fi-ограничений.
- Не изменять исторические пилоты 10/20/100. До Huawei и зелёного CI Draft не считается принятым.


## Draft — M1 serial Room collector for parallel readers (2026-11-09)
- После Huawei #202 INDEX_BATCH/STATE: чтение MP3/FLAC остаётся четырёхпоточным, но Room CAS, счётчики и публикация прогресса теперь сериализованы отдельным consumer через Channel(4). Убран полный запрос списка ожидающих файлов после каждого ответа, сохранён запрос сверки в конце порции.
- Внутренние исключения получают фиксированный безопасный этап (DB_SELECT / DB_WRITE / PROGRESS / DB_FINAL / POLICY) без PII. Нет изменений Room schema, packageId/подписи, логики воспроизведения, Wi-Fi policy и глобального лимита GET/байт.
- До точного зелёного CI и аппаратного теста — Draft; причина предыдущего STATE не установлена абсолютно.


## Draft — M1 Continuous background indexing (2026-11-09, ADR-0049)
- Вслед за успешным Huawei #205 (207/207 файлов, 240 GET, 0 ошибок, 3274 осталось) добавлена отдельная явная кнопка «Индексировать все оставшиеся MP3/FLAC».
- Повторные ограниченные порции до 80 × (60 GET/4 МиБ), не более 4800 GET/320 МиБ, 4 часа wall-clock; сохранение Room после каждого файла, один последовательный collector при 4 параллельных сетевых запросах.
- Безопасный backoff 30/60 сек при каскадной временной ошибке; остановка после третьей волны, при отказе авторизации, времени, квоте или решении пользователя. Без новой Room schema, PROPFIND, смены идентификатора приложения, Wi-Fi gate или GMS.
- Пока Draft до exact-HEAD CI и аппаратного теста продолжения после четвёртой порции.


## Draft — M1 metadata audit, reindex & incremental catalogue refresh (2026-11-10)
- После успешного Huawei #211: очередь 0, 3590/3590 сохранённых тегов, один альбом NULL и 143 Album Artist NULL. Остальные форматы отложены по решению владельца (реальные MP3/FLAC).
- Добавлены локальный просмотр и поиск записей с пустыми album/Album Artist, выбор файла и постановка его в очередь повторной индексации; передача имён файлов/метаданных на сервер и в GitHub исключена.
- Повторное чтение всех MP3/FLAC возможно после отдельного подтверждения. `RETRY_REFRESH` не удаляет старые теги, а сетевые/неподдерживаемые ошибки при повторе оставляют последнюю успешно сохранённую метаинформацию.
- Операция обновления одноуровневой медиатеки теперь явно названа «Обновить каталог /AllMusic»: один Depth:1 PROPFIND, неизменённые файлы сохраняют идентичность/теги, новые/изменённые индексируются существующей фоновой службой. Не меняем Room schema, GMS, Wi-Fi, 4 воркера, Media3, сертификат или packageId.
- Draft до exact-HEAD CI и теста на устройстве.

## Draft — M2 separate Artists / Album Artists + Unknown Album (2026-11-10)
- Split performer views: Artists uses only ARTIST, Album Artists uses only ALBUM ARTIST. Existing album identity retains Album Artist preference, with ARTIST fallback when missing.
- Added localizable virtual Unknown Album for scanned tracks whose ALBUM is absent, with a stable key distinct from an embedded album literally named Unknown Album. Unscanned tracks remain under Tracks.
- Four page IDs and a safe visibility policy prepare future Settings hide/show without changing Room schema, WebDAV background indexer, Media3, signed package identity or standard Material colors. New UI settings toggles deferred.

## Draft — M2 library page visibility settings (2026-11-10)
- Добавлено диалоговое окно настроек видимости четырёх страниц медиатеки; переключатели независимы, выбранные значения сохраняются локально после перезапуска.
- Последнюю видимую страницу нельзя скрыть; если текущая скрыта, навигация переключается на доступную без остановки музыки. Идентификаторы страниц стабильны и не зависят от локализации.
- Используется стандартный Material 3; Room, 3590 тегов, WebDAV, GMS, Media3, авторизация и подпись не меняются. Доступно для CI и Huawei smoke после слияния.

## Draft — M2 music-first UI cleanup (2026-11-10)
- Library opens automatically after restoring an explicitly saved login, instead of starting on an oversized diagnostic page. First-time entry retains both fields throughout typing; save/forget remain opt-in.
- Compact Home: playback/library shortcut, optional connection and technical tests, catalogue refresh, managed indexing with collapsed details. Network tests and Room probes are still available on demand.
- Library: smaller header, scrollable track/album list remains the central element, compact mini player below it. Full transport, seek and extra options moved into a scrollable dialog; telemetry only inside Diagnostics toggle. Standard Material colors, stable package ID and signing retained; no migration, reindex or Media3 changes.
