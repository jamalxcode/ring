# Ring 2.2.2 test report

Review date: 28 December 2026  
Tested source: [4be9267](https://github.com/jamalxcode/ring/commit/4be9267aa96b164225ce36c38de51dd695856789)

## Regressions fixed

- Search WebView timeout, retry, renderer termination and stale navigation callbacks; HTTPS YouTube/consent host allowlist, Safe Browsing, denied permissions and no native JavaScript bridge.
- Local search history Unicode normalization, maximum query length, clear history and access to all 20 recent searches.
- Search/file-picker result coordination, restoration of link confirmation after activity recreation, and guarded queueing of direct-link and permitted YouTube confirmations.
- Shared link punctuation, oversized link rejection and single-video validation.
- Recovery from invalid saved editing sessions, validation of private session paths and removal of abandoned import directories.
- Unsupported media track filtering, canonical WAV-header validation, maximum ringtone duration and sound-category validation.
- More conservative MediaStore cleanup, cancelled waveform gesture recovery and removal of three per-frame waveform rectangle allocations.
- Explicit cloud-backup and device-transfer exclusions for app-private content; themed icon layer, correct English and Arabic plurals and resource cleanup.

## Verification

| Check | Result |
| --- | --- |
| Pure Java suite | Passed: WAV/PCM, 100,000 clip boundaries, 56 PCM combinations, cancellation, 21 permission decisions, effects, waveform, link handling, search history and navigation |
| Android build and lint | Passed, zero lint errors and 3 warnings |
| Android 10 / API 29 emulator | [Passed](https://github.com/jamalxcode/ring/actions/runs/52210907352) |
| Android 15 / API 35 release emulator | [Passed](https://github.com/jamalxcode/ring/actions/runs/52210907341) |
| ARM64 and universal APKs | Signature and version verified by the publication workflow |

The Android tests use synthetic nonmusical WAV and AAC media. They initialize the pinned import engine without contacting an external media source, simulate a video-link result and dismiss its authorization confirmation, exercise a real local document-picker result, verify corrupted-session recovery, and set, reuse, restore and delete ringtone, notification and alarm sounds on isolated emulators. They also check app-backup flags, extraction-rule resources, plural resources, the adaptive launcher icon and ephemeral import-cache cleanup.

An initial 2.2.1 release run failed to observe an authorization dialog through the emulator accessibility window; independent Android 10 and 15 runs passed. The test was revised to inspect the actual dialog window, and the 2.2.1 retest passed. The same test is retained in 2.2.2.

## Remaining non-blocking lint warnings

1. The application-wide Android 13 back-navigation opt-out is intentionally ignored by older Android versions; both supported test platforms passed.
2. The official YouTube mobile search page requires JavaScript. The WebView is restricted to HTTPS allowed top-level hosts, has no native JS bridge and disables file/content access and mixed content. This warning is retained rather than suppressed.
3. Legacy density-specific launcher bitmaps are retained alongside the adaptive icon. The selected full-color artwork is preserved and the adaptive resource loaded on both tested platforms.

## Limitations

The actual live YouTube website, permitted end-to-end remote audio downloads, device-to-device migration and manufacturer-specific ringtone behavior still require physical-device testing. The APKs are debug-signed test builds; upgrading an existing differently signed test installation can require uninstalling it first. No protected external music was fetched for testing.
