# KNOWN ISSUES — current defects and limitations

> **Translated from:** `docs/KNOWN_ISSUES.md` at `main` `9286c575`, 2026-12-11. Russian is canonical: if they disagree, Russian wins.

**Snapshot:** 2026-12-11 · version `0.6.2` · `main` `9286c575`. Acceptance is by automated checks ([ADR-0104](https://github.com/metravolokos/enoTone-android/blob/main/docs/DECISIONS/ADR-0104-auto-acceptance.md)). A defect found on a device becomes a separate Issue labelled `bug`.

Only defects confirmed on the current code belong here. Findings that need an owner decision or a new ADR are tracked in Issues, not in this list.

## Playback

| Problem | Consequence | Plan |
|---|---|---|
| The first queue after a service start may play without the transient cache: it is prepared in the background and picked up for the next queue (ADR-0094) | The first track after a service restart is fetched over the network; prefetch of the next track starts from the second queue | Revisit if it becomes noticeable: warm the cache on app start rather than in `playQueue` |
| File size and ETag are captured when the queue is created; response `416` is not handled | A file changed on the server will not play until the queue is recreated | Requires an ADR on the network layer |
| Tracks from the first import have no `firstSeenEpochMs`; "Recently added" ordering falls back to the server file date (`Last-Modified`, owner decision 2026-11-28) | Rows appear in the sections by file date even on the first import. If mail.ru does not return `getlastmodified` in PROPFIND (unverified in `CLOUD_MAILRU_WEBDAV.md`), dates stay `null` and the sections stay empty until new dated files arrive. The Room schema and the `firstSeenEpochMs` value were not changed | Separate Issue only if the server is confirmed to omit the date: then decide on retro-filling `firstSeenEpochMs` (ADR) |
| Switching Wi-Fi ↔ LTE during a track produces an error; a network signal exists (ADR-0102) but the player does not use it | Manual retry after switching networks | Separate task |
| The transient audio cache is wiped on service start; there is no pinning of current/next, only a 512 MiB LRU | Repeated traffic after a restart | Later, needs an ADR |
| `EnoTonePlaybackService` is `exported="false"` and there is no `MediaLibraryService` | External `MediaController` / Android Auto may fail to connect (unverified) | Later |
| Bluetooth MediaSession does not implement `onPlaybackResumption` after process death | A headset cannot auto-resume without opening the app | Separate PR |
| Catalog loading (`ensureCatalog`) has no retry of its own: a `repository.load()` failure publishes `NO_TRACKS_IN_ROOM`, and the next load is opportunistic only (re-verifying the same account, a track change or opening Now Playing through `loadArtwork`, account change, a new library revision, service reconnect). There is no timer, budget or backoff for catalog loading; the queue-restore budget does not cover it (owner decision on #254, Q4) | If the load fails at startup and the user performs none of those actions, the player catalog stays empty: the queue is not restored and the album and artwork are not shown | Separate Issue; this row is removed once `ensureCatalog` gets its own bounded retry (budget + backoff) proven by a behavioural reload test |

## Data and privacy

| Problem | Consequence | Plan |
|---|---|---|
| Library import does not check `AccountSession.blocks()`: the `LibrarySnapshotStore.save()` transaction can commit after `deleteAccountData` and after the Keystore is cleared | The cleanup proof becomes false; the next launch falls into fail-closed. Data is **not** lost — the guard fails in the safe direction | Low priority: the window is narrow (tap Refresh and Sign out in a row), and fail-closed already prevents loss. Fix by checking `blocks()` in `LibraryIndexingGateway.update()` |
| When artwork masters are deleted, an unreadable `ref-*.txt` in either store makes the reference set incomplete and cleanup **skips reclaiming every orphaned master** | The opposite of what it sounds like: no other account's artwork is lost (that is the protection), but orphaned masters stay on disk with no diagnostics entry. Reading refs from `cacheDir` too widened the blast radius: one corrupt cache file now blocks reclamation of the permanent store | Separate Issue; distinguish "unreadable legacy ref" (keep the master, reclaim the rest) from "unreadable permanent ref" ([AccountArtworkFileCleanup.kt:64-80](app/src/main/java/app/enotone/android/AccountArtworkFileCleanup.kt#L64-L80)) |
| The artist-portrait registry `enotone-artist-artwork-v2` is global, not per account ([ADR-0107](https://github.com/metravolokos/enoTone-android/blob/main/docs/DECISIONS/ADR-0107-artist-covers-folder.md)) | Signing out of any account deletes portraits for all; with the owner's single current account there is no practical impact | Account key in the registry — together with source merging (phase D, [ADR-0106](https://github.com/metravolokos/enoTone-android/blob/main/docs/DECISIONS/ADR-0106-source-endpoint-model.md)) |

## Data and network

| Problem | Consequence | Plan |
|---|---|---|
| Track ID is `SHA-256(source + encodedPath)` without encoding canonicalisation; a rename becomes a new track | Renaming does not carry a playlist entry over to the new ID | Limitation of ADR-0085 |
| FTS4 abandoned (#143, ADR-0091): the index is removed, Room v7, search runs over precomputed keys | No separate measurement of search latency ≤20 ms | Per [ADR-0104](https://github.com/metravolokos/enoTone-android/blob/main/docs/DECISIONS/ADR-0104-auto-acceptance.md) acceptance does not require a measurement; a complaint becomes a separate Issue |
| Three HTTP stacks (Ktor CIO, `HttpURLConnection`, `HttpsURLConnection`) with no shared backoff with jitter | Duplicated logic; system proxy/VPN behaviour for Ktor CIO is unverified | Requires an ADR on a unified HTTP stack |
| Tags are read for MP3/FLAC only; ID3v2.3 tag-level unsync is deliberately rejected; MPEG-2/2.5 and hybrid unsync lack fixtures (#182) | Other formats and rare ID3 cases are only partially supported | Separate decision and tests ([#182](https://github.com/metravolokos/enoTone-android/issues/182)) |
| "Re-index the whole library" does not re-read the `ArtistCover` folder; manual artwork-storage cleanup also removes the portrait registry ([ADR-0107](https://github.com/metravolokos/enoTone-android/blob/main/docs/DECISIONS/ADR-0107-artist-covers-folder.md)) | Portraits return only after the next "Import / update library" (the registry is refreshed by a normal import, not by re-index) | Deliberate boundaries of ADR-0107; a re-index hook or registry preservation on cleanup is only by owner decision |

## Architecture and quality

| Problem | Plan |
|---|---|
| `artworkJob` can be cancelled by a repeated `refreshArtwork()` while `selecting` holds `LOADING`; a transition to `PLAYING` without a `trackId` change does not restart artwork loading | Measurement and a test before fixing |
| Installing the APK outside an app store triggers a generic "threat detected" warning from the installer on some vendor ROMs (first seen on `0.6.0-preview.429`). This is a general warning for apps outside the store; permissions and libraries have been checked, there are no third-party SDKs | Tap "Install"; the only way to remove the warning is publishing to AppGallery / F-Droid — see OPEN_QUESTIONS |
| Compose BOM `2026.11.01` (Compose 1.13) requires compileSdk `37.1`; waiting for publication and an owner decision | Stay on the published stable BOM `2026.09.00`; do not change compileSdk without an owner decision |
| The older `tools/test_*_contract.py` checked source text instead of behaviour | **Removed** 2026-11-28 together with Roborazzi; behaviour is covered by JUnit/Robolectric/Compose UI. Do not add new text contracts |
| 378 pre-existing detekt findings in the baseline (detekt is informational; new code must not add findings) | Must decrease ([ADR-0076](https://github.com/metravolokos/enoTone-android/blob/main/docs/DECISIONS/ADR-0076-quality-tooling.md)) |
| There is no separate confirmation that KSP 2.3.15 and Room 2.8.5 officially support Gradle 9.9.1 + AGP 9.5.1 | Empirically the Android M0 CI is green; this is not a vendor guarantee ([ADR-0100](https://github.com/metravolokos/enoTone-android/blob/main/docs/DECISIONS/ADR-0100-gradle9-agp9-compilesdk37.md)) |
| Kotlin 2.5.0 enabled the unused return value checker by default (`check` mode) and added the `Cannot access class … when a default value … is in use` check. On the existing code this produced **9 new warnings, 7 of them in production sources**: `Unused return value` — `ArtworkPreviewRepository.kt:401`, `BackgroundWorkLauncher.kt:30` and `:41`, `PlaybackConnection.kt:283`, `:303`, `:363`, plus 2 in tests (`SignOutClearsTransientCacheTest.kt:65`, `VaultCredentialsProviderReauthenticationTest.kt:174`); `Cannot access class 'io.ktor.client.HttpClient'` — `LibraryIndexingGateway.kt:28`. No code changed, the build is green, `allWarningsAsErrors` is not enabled | Warnings, not failures. Separate Issue: `runCatching` at `PlaybackConnection.kt:283`/`:303` swallows an `unbindService` failure and then still sets `bound = false`, so the state diverges from the real binding — handle together with `LibraryIndexingGateway.kt:28`. The row is removed once the warnings are fixed; suppressing them via `returnValueCheckerMode = Disabled` is not acceptable — it hides the defect instead of removing it |
| detekt 1.23.8 does not officially support Gradle 9 and AGP 9; detekt 2.x exists only as alphas | Migration to 2.x only by a separate owner decision once a stable release exists |
| R8 in AGP 9 prunes resources more aggressively: `isShrinkResources = true` removed 156 resources, including notification layouts from `androidx.core` and Media3 | Both indexing services use the platform `Notification.Builder`; `EnoTonePlaybackService` extends `MediaSessionService` and keeps the standard Media3 provider. Verify against the release build artefacts in CI (`resources.txt`, `mapping.txt`), not on a device ([ADR-0100](https://github.com/metravolokos/enoTone-android/blob/main/docs/DECISIONS/ADR-0100-gradle9-agp9-compilesdk37.md)) |
| No release workflow triggered by a tag | PR #198 (R-A1) added a minified APK build but not signing or tag publishing |
| Applying the backoff in `bindNow` (`delay(connectBackoffMs(connectAttempts))`, `connectAttempts += 1`) is untested: `PlaybackConnectBackoffTest` covers only the step table | Removing both lines restores a fixed 3 s interval and no test fails. A behavioural test would need virtual time through `StandardTestDispatcher` and a `bindService` count on the second and third attempt | Separate Issue; the row is removed once a test "the interval grows after N timeouts" exists and is proven by reverting those lines |
| The album-refresh test in `LibraryViewModelTest` injects the process-wide `LibraryDataRevision.value` and never calls `onCleared()`, so the collector of the global `StateFlow` outlives the test | Any `bump()` in the same JVM adds a read and breaks the assertion — a potential flaky test with no explanation. Practical risk is low: `viewModelScope` uses the already-reset `Dispatchers.Main` | Separate Issue; remove together with injecting a private revision flow into that test |
| No `LICENSE` file (owner decision) | M6-0/8 |

## Requires an owner decision

| Problem | What to decide |
|---|---|
| Legacy sign-out journal with `pending=true`, empty vault and non-empty Room without a manifest | Fail-closed per [ADR-0103](https://github.com/metravolokos/enoTone-android/blob/main/docs/DECISIONS/ADR-0103-legacy-signout-recovery.md): such a leftover is not recovered automatically. Either build a manual completion screen (option 2 in the ADR) or accept it as is |
| Ten scenarios without automated coverage | Either add tests or explicitly accept the gap — see `docs/archive/SCENARIOS.md` (Russian) |
| Sorting, playlists, offline cache, global search, diagnostics export | See [#266](https://github.com/metravolokos/enoTone-android/issues/266) |

## Not implemented from the original spec (scope, not defects)

Diagnostic report export and a ring log buffer; `ACTION_VIEW`/`SEND`; local files as a source (SAF, phase C); AI settings and interfaces; playlist UI; landscape and tablets (orientation is locked to portrait).

Queue deletion and reordering (Q2, #193) were cancelled by the owner; returning to them requires the owner's initiative and a design. Tag editing with cloud write-back (TAG-EDIT, #200) was **cancelled by the owner on 2026-11-21** — not deferred: the feature is too complex for a simple player. Tag reading, indexing and tag-based grouping remain in place.

## Limitations accepted by the owner

Flat `/AllMusic` without recursion; no Wi-Fi-only mode; artwork is permanent storage without automatic eviction. D3.4 / R-3 and R-5 were replaced by the D3.5 decision (#168, ADR-0095): predictive back-plate and shared-artwork flight are no longer required. These are not defects.

## See also

- [QUEUE](../archive/QUEUE.md) — when these will be addressed
- Russian canonical: [`docs/KNOWN_ISSUES.md`](../KNOWN_ISSUES.md)
