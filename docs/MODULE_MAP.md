# MODULE_MAP — быстрый вход в код enoTone

Короткий указатель для новых агентов. Он не заменяет [ARCHITECTURE](ARCHITECTURE.md), [CURRENT_DECISIONS](CURRENT_DECISIONS.md), ADR и задачу в GitHub Issue. Начинать с соответствующей строки, а не со всего репозитория.

| Область задачи | Минимальные точки входа | Контракты и тесты |
|---|---|---|
| Приложение и навигация | `:app/AppContainer.kt`, `AppShell.kt`, `AppNavigator.kt`, `MainActivity.kt` | ADR-0077, ADR-0086; NAV/REST |
| Медиатека и страницы | `:app/LibraryViewModel.kt`, `LibraryScreenContent.kt`, `AlbumDetailHeader.kt`; `:data` | NAV, LIB, ART; не выполнять полный импорт ради UI |
| Теги, импорт, фоновая индексация | `:data/LibraryRepository.kt`, `LibrarySnapshotPlanner.kt`, `ManagedTagIndexSession.kt`; `:app/IndexingRunner.kt` | ADR-0066; IDX; без Wi-Fi only |
| Постоянные обложки | `:app/ArtworkPreviewRepository.kt`, `ArtworkPreparationRunner.kt`, `TrackArtworkThumbnail.kt`; `:app/AlbumArtworkCatalog.kt` | ADR-0067, ADR-0082; ART; мастер ≤1200 px, filesDir |
| Обложки исполнителей | `:app/ArtistArtworkRepository.kt`, `ArtistPortrait.kt`; `:core/ArtistCoverListingParser.kt`; `:data/ArtistCoverRegistry.kt`, `ArtistCoverNames.kt` | ADR-0107; подпапка `ArtistCover`, мастер ≤512 px, `filesDir/enotone-artist-artwork-v2` |
| Воспроизведение/MediaSession | `:playback/PreviewAudioPlayback.kt`, `EnoTonePlaybackService.kt`, `PlaybackContinuationPolicy.kt`; `:app/PlayerViewModel.kt` | PLAY/REST |
| Редактирование и восстановление очереди | `:playback/QueueEditPlanner.kt`, `QueueStateFileStore.kt`, `PersistedQueueState.kt`; `:app/TrackActionsHost.kt`, `PlaybackConnection.kt` | ADR-0075, ADR-0089; QED/REST |
| Временный аудиокэш | `:playback/TransientMediaCache.kt`, `TransientCachePolicy.kt`, `WebDavMedia3DataSource.kt` | Отличать от постоянного кэша обложек |
| Room и плейлисты | `:core/EnoToneDatabase.kt` и `:data/PlaylistRepository.kt` | ADR-0085, миграции без потерь, UI ещё отдельно |
| Сеть и WebDAV | `:core/NetworkMonitor.kt`, `FlatLibraryWebDavClient.kt`, `SourceEndpoint`; `:data/WebDavRangeReader.kt`, `:playback/WebDavMedia3DataSource.kt` | ADR-0102, ADR-0106; HTTPS; настраиваемый endpoint; монитор системной доступности не проверяет WebDAV |
| Android v2 | `:core` (тема и компоненты), `:app` (экраны) | ADR-0084, ADR-0090; design/README.md, design/docs/DECISIONS_ANDROID_V2_UI.md, design/tools/sync_android.py |
| Настройки/секреты | `:app/SettingsScreen.kt`, `AccountSettingsViewModel.kt`, `LocalCredentialVault.kt`, `AndroidAccountSignOutPort.kt` | ADR-0080/0081; секреты не логировать, Keystore последним |
| CI/тесты/выпуск | `.github/workflows/ci.yml`, `tools/`, `docs/TESTING.md`, `src/test` | Exact HEAD, GMS gate, синхронизация дизайна |

**Маршрут:** Issue → AGENTS.md → этот указатель → только связанные ADR и сценарии → классы/тесты → Draft PR. При обнаружении зависимости разрешено изучить дополнительные файлы, чтобы избежать регрессии.
