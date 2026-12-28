# Ring: design and architecture

**Design baseline:** 2.4.2 · 28 December 2026  
See [project goals](GOALS.md), [UX acceptance](UX_ACCEPTANCE.md) and
[testing results](TEST_REPORT.md) for intent, verification and open gaps.

## 1. Experience

**Choose audio → choose a clip → preview → set the sound.**

Ring uses a native dark interface with a restrained purple accent, readable labels,
native dialogs and a musical-note-to-phone launcher icon (the third concept selected
by the project owner). The app should make the primary task obvious before exposing
precision controls or maintenance features. Tips, onboarding notes and update notes
are helpful, dismissible and never required to finish a task.

### Main surfaces

| Screen | User's purpose | Main action and behavior |
| --- | --- | --- |
| Home | Start a new sound or recover previous work | Search YouTube, choose a file, paste a link, continue the last clip when available; More contains library, recent-search history and settings. |
| Search | Find permitted media without manually sharing between apps | Official mobile website in Ring, native query suggestions and search result selection. Loading placeholder, status, timeout/retry and browser fallback. |
| Link form | Review a pasted/shared permitted source | Continue or close; confirm permission, validate the source, then import. No background import solely from receiving an intent. |
| Editor | Select the best segment | Native sound-type and duration controls, measured waveform, Preview and Set; advanced precision controls under More options. |
| More options | Adjust without crowding the default editor | Original playback, suggested measured segments, precise start/duration, zoom, effects, names and file options as appropriate. |
| Permission handoff | Allow Android to set the chosen system sound | Explain the necessary permission and return to the pending action. Do not treat refusal as success. |
| Success | Confirm the committed change | Test the sound, make another, edit again, undo or visit the library. |
| Library | Manage sounds created by Ring | Preview, use again, or open More to rename/delete. Protect current and undo sounds and require individual confirmation. |
| Settings | Adjust preferences only when desired | Button sounds, optional completion alerts, Android sound settings, restore previous sound and More help. |
| Active work / background | Keep the user informed without trapping them | Actual processing stage/progress, cancel, optional alert; Back offers keep waiting or continue supported work in the background. |

Native Back, familiar selection controls and the Android document picker preserve
platform expectations. The embedded website and Android permission screens remain
externally controlled. Layouts adapt to available space; compact displays may require
scrolling to reach secondary options. Wide landscape displays place the waveform and
sound selection side by side. The waveform has conventional accessible alternatives.

### UX acceptance

The five sensory-feedback, freshness, predictable-pattern, waiting and minimal-choice
specifications live in [GOALS.md](GOALS.md). The implementation review for every screen,
recorded test results and deviations live in [UX_ACCEPTANCE.md](UX_ACCEPTANCE.md).

## 2. Architecture

Native Java Android app (Java 17, min SDK 29, target SDK 35, compile SDK 35).
It uses Android's native file picker, media APIs, MediaStore, system sound settings,
local preferences and a WebView for explicit official-site searches. The pinned
youtubedl-android 0.18.1 wrapper and checksum-pinned yt-dlp 2026.12.12
are used in 2.4.2 to select permitted direct audio-only files;
Android decodes those and makes the final installed 16-bit PCM WAV.
This removes the separate FFmpeg conversion and its native dependencies. No Ring conversion backend or API key
is required. The dependency is not silently self-updated at runtime.

```mermaid
flowchart TD
    A["Home / incoming share"] --> B["Local file picker"]
    A --> C["Official site search / permitted link"]
    B --> D["Validate and stage input locally"]
    C --> E["Confirm permitted source"]
    E --> D
    D --> F["Inspect and analyse audio"]
    F --> G["Edit range and choose sound type"]
    G --> H["Preview"]
    H --> G
    G --> I["Convert selected range and apply effects"]
    I --> J["Android permission if needed"]
    J --> K["Save using MediaStore and assign default"]
    K --> L["Success / test / undo / library"]
    K --> M["Optional background completion alert"]
    D -.-> N["Actionable failure / retry / cancel"]
    I -.-> N
    J -.-> N
```

The permission and conversion ordering can vary by entry path; the product invariant
is that no default sound is committed before the required permission is granted.

### Source organization

The application classes are under
[`app/src/main/java/`](app/src/main/java/).

| Responsibility | Main classes |
| --- | --- |
| Screen orchestration, state and navigation | `MainActivity`, `YouTubeSearchActivity` |
| Validation, source links and import | `LinkText`, `YouTubeLink`, `SearchNavigation`, `MediaImport`, `YouTubeImport` |
| Search history | `SearchHistory` |
| Audio inspection, selection and analysis | `AudioEngine`, `AudioAnalysis`, `ClipMath`, `ClipPresets`, `ClipSuggestions`, `PcmProcessor` |
| Effects and WAV writing | `WavEffects`, `WavWriter` |
| Waveform and visual loading | `WaveformView`, `SkeletonView` |
| Sensory feedback | `UxFeedback` |
| Session persistence, saved sounds and permissions | `SessionStore`, `ToneStore`, `PermissionFlow` |
| Bounded task control and notifications | `JobControl`, `TaskService` |

### Data and limits

- Media up to 250 MiB; audio tracks up to eight hours; installed clips up to 60 seconds.
- Short tracks are analysed in chunks; long tracks use bounded samples. The waveform
  never invents measurements for unseen data. Failed analysis does not prevent trimming.
- Android-supported local media formats, including WAV, MP3, AAC/M4A and MP4, are
  decoded through native APIs; PCM mono/stereo WAV is the final sound format.
- Private imported media persists to restore the last editing session. A new copy
  replaces the previous session only after a successful import. Saved public sounds
  are stored using MediaStore and separate from the editing copy.
- Job deadlines, cooperative cancellation and a recovery journal protect the final
  sound-setting transaction. Never silently delete a public saved sound.
- Explicit imports/saves can continue with a bounded data-sync foreground service
  while switching apps. Optional Android notifications provide completion alerts.
  Force-stop, task removal or process death do not silently restart unfinished work.

### Permission and privacy model

Android's document picker supplies selected-file access without broad storage or
media permissions. Modify system settings is needed for default sound assignment,
not for editing or preview. Notification access is optional on supported Android
versions. Internet use is limited to explicit site search and confirmed permitted
imports. Android's system volume remains authoritative. Local preferences include
search history, editing state, sound metadata and UX settings; private data is
excluded from Android backup and data transfer. The app does not require credentials
from the user or a conversion service.

## 3. Release and maintenance design

- Use GitHub Actions to compile, run unit tests, lint, and run emulator
  instrumentation on Android 10 and Android 15. Require both `RING_TESTS=PASS`
  and `UX_SPECS=PASS` before packaging.
- Build ARM64 and universal APKs, confirm the version/architecture and certificate,
  generate checksums, and archive source. Publish only validated packages.
- Verify direct APK downloads return successful HTTP responses with APK content type
  before changing the top README link.
- Owner-controlled signing enables compatible in-place upgrades when the private
  key and fingerprint are configured. Until then, release explicitly labeled
  test-signed packages; notify users of the possible upgrade/signature mismatch.
- Keep a monthly visible-polish review. The reminder workflow checks the release
  cadence and opens a review issue when overdue; no untested automatic release.
- Record new failures and scope exceptions in [UX_ACCEPTANCE.md](UX_ACCEPTANCE.md)
  and actual evidence in [TEST_REPORT.md](TEST_REPORT.md).

## 4. Current limitations

2.4.2 has emulator and package verification, not comprehensive physical-device
validation. Actual physical feedback latency, permitted remote downloads, Samsung
background behavior, large-text/TalkBack hardware checks and stable signed upgrades
remain open. Neither a successful emulator synthetic media test nor an official
website search success proves actual online media availability.

The app respects Android's default sound capabilities; contact-specific, per-app,
alarm-specific and manufacturer-specific dual-SIM choices may take precedence.
The system or media provider may restrict actions. The app offers recovery and
local-file alternatives rather than bypassing those restrictions.

### Import recovery (2.4.2)

The embedded importer is verified at build time and stale cached copies are
replaced atomically. No runtime engine download. Denied access, unavailable
formats, storage and network failures have separate recovery messages; the saved
file alternative and previous editing session remain available. No provider
restrictions are bypassed.

## 2.4.3 NewPipe evaluation (separate prerelease)

The optional evaluation app includes NewPipeExtractor v0.27.2 and desugared NIO
compatibility support. Its app ID, launcher label, private data and published
sound folder are separate so the 2.4.2 app can remain installed. The existing
import permission confirmation displays the result of local NewPipe recognition
of the canonical video URL, never an additional network stream acquisition.
The current allowed-source importer remains unchanged; no fallback is triggered
after access denial. Android's device-wide ringtone, notification and alarm
defaults still require the normal explicit user action and permission.
See the [evaluation report](https://github.com/jamalxcode/ring/blob/newpipe-evaluation/NEWPIPE_EVALUATION.md).
