# STATUS — current state

> **Translated from:** `docs/STATUS.md` at `main` `9286c575`, 2026-12-11. Russian is canonical.
> **Order of work: [QUEUE](QUEUE.md)** — it takes precedence over any list elsewhere.

A short snapshot, not a journal and not a task queue. History — [CHANGELOG](https://github.com/metravolokos/enoTone-android/blob/main/CHANGELOG.md); task status — GitHub Issues per [WORKFLOW](WORKFLOW.md); known limitations — [KNOWN_ISSUES](KNOWN_ISSUES.md); decisions — `docs/CURRENT_DECISIONS.md` (Russian).

**Snapshot:** 2026-12-11 · `main` `9286c575` · version `0.6.2`.

## Implemented in `main`

- **Library.** WebDAV to Cloud.Mail.ru and Yandex.Disk with a configurable source folder (endpoint model, [ADR-0106](https://github.com/metravolokos/enoTone-android/blob/main/docs/DECISIONS/ADR-0106-source-endpoint-model.md), PRs #316/#320), Room v7, incremental background indexing of MP3/FLAC tags, permanent WebP artwork masters up to 1200 px, and artist portraits from the `ArtistCover` subfolder ([ADR-0107](https://github.com/metravolokos/enoTone-android/blob/main/docs/DECISIONS/ADR-0107-artist-covers-folder.md), PR #321).
- **Playback and queue.** Media3 / MediaSessionService, queue and position restore across process death, shuffle/repeat, queue editing and playback-order view. Q3 restores the active queue limit to 10 000, includes the whole current context in Shuffle and puts the selected/current track first ([ADR-0105](https://github.com/metravolokos/enoTone-android/blob/main/docs/DECISIONS/ADR-0105-queue-10000-anchored-shuffle.md), PR #303).
- **Interface.** Android v2 design, navigation shell with floating bottom bar and mini-player, Graphite and Porcelain themes, single fade-through page transition and a vertical sheet for the full player. **Fully translated into Russian and English** — 285 strings, 14 plurals, full parity between `values/` and `values-en/`.
- **Sign-in.** Credentials permanently stored in Android Keystore (AES-GCM). Sign-out deletes account data before the Keystore is cleared ([ADR-0080](https://github.com/metravolokos/enoTone-android/blob/main/docs/DECISIONS/ADR-0080-permanent-login-sign-out.md)).
- **Quality.** CI runs build, JUnit across all modules, lint, detekt, Room schema check, GMS scan, ADR index check, design-resource sync, and a minified release APK build. The project is **4 Gradle modules** (`:app`, `:core`, `:data`, `:playback`) after the 2026-11-28 simplification (PR #318); Roborazzi and string-contract tests were removed. Toolchain: Gradle 9.9.1, AGP 9.5.1, compileSdk 37, targetSdk 36, minSdk 26 ([ADR-0100](https://github.com/metravolokos/enoTone-android/blob/main/docs/DECISIONS/ADR-0100-gradle9-agp9-compilesdk37.md)).

## Acceptance

**By automated checks only** ([ADR-0104](https://github.com/metravolokos/enoTone-android/blob/main/docs/DECISIONS/ADR-0104-auto-acceptance.md)). A scenario is accepted when the PR is merged, CI on the exact merged HEAD is green, and independent review has passed. There is no "verified on device" status.

Device checks remain a diagnostic tool: with a phone attached over ADB an agent can reproduce a defect, capture logcat and screenshots. A defect found that way becomes a separate Issue labelled `bug`.

## Recent work

The project went through a full review pass on 2026-11-22 — see [DEVLOG](../archive/DEVLOG.md) (Russian) for the reasoning:

- code and product audits by an external model produced 11 issues, grouped into three waves in [QUEUE](QUEUE.md);
- 191 stale branches archived as tags and deleted from the remote;
- four outdated documentation files rewritten;
- three defects fixed from the code audit;
- four product defects fixed, including a regression found only by on-device diagnostics.

## Open work

See [QUEUE](QUEUE.md) — 3 open issues: one needs an ADR (#299), one a measurement (#296), one an owner decision (#266).

## See also

- [KNOWN_ISSUES](KNOWN_ISSUES.md) — what does not work or is deliberately limited
- [ARCHITECTURE](ARCHITECTURE.md) — how the app is built
- Russian canonical: [`docs/STATUS.md`](../STATUS.md)
