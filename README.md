# Ring 2.4.2

**[Download Ring 2.4.2 APK for Android (ARM64)](https://github.com/jamalxcode/ring/releases/download/v2.4.2-test/Ring-2.4.2-test.apk)**

[Universal APK](https://github.com/jamalxcode/ring/releases/download/v2.4.2-test/Ring-2.4.2-universal-test.apk) · [Release page](https://github.com/jamalxcode/ring/releases/tag/v2.4.2-test) · [SHA-256 checksum](https://github.com/jamalxcode/ring/releases/download/v2.4.2-test/Ring-2.4.2-test.apk.sha256) · [Source archive](https://github.com/jamalxcode/ring/releases/download/v2.4.2-test/Ring-2.4.2-source.tar.gz)


**[Download Ring 2.4.3 NewPipe Evaluation APK (ARM64)](https://github.com/jamalxcode/ring/releases/download/v2.4.3-newpipe-evaluation/Ring-2.4.3-newpipe-evaluation.apk)**

[Evaluation universal APK](https://github.com/jamalxcode/ring/releases/download/v2.4.3-newpipe-evaluation/Ring-2.4.3-universal-newpipe-evaluation.apk) · [Evaluation release and checksums](https://github.com/jamalxcode/ring/releases/tag/v2.4.3-newpipe-evaluation) · [Evaluation report](https://github.com/jamalxcode/ring/blob/newpipe-evaluation/NEWPIPE_EVALUATION.md)

The separately installed **Ring Evaluation** app adds a local NewPipe link-recognition check during the existing confirmation. It does not use NewPipe for audio downloads or bypass access restrictions. The original Ring app and its saved editing session can remain installed. This test build passed Android 10 and 15 instrumentation, including the existing local audio and ringtone tests and the NewPipe recognition check. Android sound defaults are device-wide, even though the test app's sessions, preferences and saved files are separate.
Use the first link for most modern Android phones, including recent Samsung devices. Use the universal APK if your phone needs another supported architecture. Tap the link on your phone, open the APK, and follow Android’s installation prompts. No login or ZIP extraction is required. This is a debug-signed test build. If Android rejects an upgrade because its signing key differs, save important editing work before uninstalling the old test build; its private session may be lost. Live YouTube website behavior and permitted-source imports have not yet been verified end to end on a physical phone. The release passed compilation, lint, unit tests and Android 10/15 instrumentation, including the actual embedded-engine import of locally generated AAC audio, stale-engine replacement, ringtone installation and UX checks. Both published APK links were verified. See the [test report](TEST_REPORT.md).

A native Android ringtone maker. Choose a song or video, pick a favourite part,
and set it as a phone ringtone, notification or alarm. Ring converts audio on
the device, without a Ring account, Ring advertising or a conversion service. The embedded
YouTube website may display its own content and consent prompts.

## Project documentation

| Document | What it covers |
| --- | --- |
| [GOALS.md](GOALS.md) | Product vision, priorities, five UX specifications and remaining milestones |
| [DESIGN.md](DESIGN.md) | Screen flows, architecture, media processing, permissions and release design |
| [CONVERSATION.md](CONVERSATION.md) | Project-only conversation and chronological decision log |
| [UX_ACCEPTANCE.md](UX_ACCEPTANCE.md) | Screen-by-screen UX acceptance, test coverage and open deviations |
| [TEST_REPORT.md](TEST_REPORT.md) | Release verification, regression checks and known limitations |

**Project goal:** Make the common ringtone task as quick, simple and recoverable as possible,
without a Ring account, API key or conversion server, while honoring Android permissions
and permitted-source restrictions.

## Usability update

Ring now uses native search suggestions and duration selection, a focused Home,
system-respecting haptics, optional button sounds, brief dismissible first-run and
update notes, local rotating tips, shaped loading placeholders and background
completion alerts. See the [screen-by-screen UX acceptance review](UX_ACCEPTANCE.md).
The 2.4.1 polish makes Back predictable: close the link form, return to the previous task, or decide whether to wait, cancel or let supported work continue in the background.

## Make a ringtone
1. On Home, search YouTube, choose a file from your phone or cloud storage, or paste a permitted link. Matching recent searches appear as a native suggestion dropdown when you type. Open **More → Search history** for all 20 or to clear the list. **More → My Ringtones** and **More → Settings & help** are accessible without crowding the import choices. You can also use the keyboard search key. Search opens the official mobile YouTube site in Ring; tap a permitted video and confirm, or use **More** for the browser fallback. If Ring cannot open the results, retry or choose a saved file. Explicit searches connect to YouTube; history is local and no API key is needed.
2. Ring opens the editor with the previous editing copy preserved until a new import succeeds. A cold launch starts on Home with **Continue last clip**. Choose **Calls**, **Notifications** or **Alarms** using the **Use as** selector in the editor. Tap **Clip length** to select a suitable preset or custom length. Ringtone and alarm presets are 15, 30 and 60 seconds; notification presets are 1, 3, 5 and 10 seconds. Only duration choices that fit the file are shown, or use the whole short clip. The editor retains your manually chosen clip length when changing category.
3. Drag the highlighted range on the waveform or choose a clip length. Open **More options** to listen to the original, use **Start ringtone here**, choose suggested parts or adjust the selection precisely. Long files may show a sampled overview rather than a fabricated waveform.
4. Preview and tap the clearly labeled **Set ringtone**, **Set notification** or **Set alarm** button. During supported imports Ring reports measured copy/download progress, then explains format checking, processing and saving. Unknown-duration steps show an activity bar rather than a misleading percentage. A failed import offers retry and a saved-file alternative. User-initiated imports and saves can keep working when you switch apps. If Android notifications are allowed, Ring posts a silent completion alert when finished in the background. The optional **Notify me when ready** action appears during longer work if permission is needed. Press Back during processing to choose whether to wait, cancel or let a supported task continue in the background.
5. The first time, Ring explains Android's one-time system-setting permission. Grant it and return; Ring completes the original action automatically, or leaves the previous sound unchanged if denied.
6. The success screen lets you test, undo, edit this clip again, make another ringtone or open your library. Test playback is limited to ten seconds, uses the selected audio category and does not change phone volume.

## More options
The simple editor is the default. **More options** opens original playback, suggested clips and precise trimming (start/length sliders, one-second adjustments, waveform zoom, and audio track selection for multi-track media). **Audio effects** and **Name & file options** are separate collapsible sections. Volume balancing and gentle fades start enabled and can be turned off. Preview and installation use the same effects. Suggestions use measured energy and silence avoidance, not song recognition or an online AI.

**My Ringtones** lists Ring-created sounds still available to the app. Preview or use a saved sound again, or open its **More** menu to rename the library label or delete an individual sound. Renaming leaves the Android file and existing assignments unchanged. Ring protects defaults and undo sounds; a sound assigned manually to a contact, app or alarm may still be in use. Find **Review saved sounds** under **Settings & help → More help**: review each sound and confirm deletion individually. No background cleanup deletes saved ringtones.

**Settings & help** includes optional button sounds (off by default), background completion alerts, Android sound settings, restoring previous defaults and a **More help** menu for privacy and the quick-start guide. Haptic feedback follows Android preferences. Explicit Preview and Test sound playback remain audible when requested. No manual configuration is required to preview or prepare a sound. Ring follows Android language, including English and Arabic resources, and supports large text and right-to-left layout. Button rows adapt to available space; the editor uses a native sound type selector and wide landscape or foldable screens use a two-column editor with the waveform and sound type presented side by side. The waveform includes accessible range actions and keyboard adjustments.

### Links and content
Ring accepts a shared or pasted single-video YouTube link for original audio
you own or public-domain audio, when YouTube permits downloading it. Confirm
the permitted download. Ring 2.4.2 uses the embedded
youtubedl-android wrapper and a checksum-pinned yt-dlp zipapp to select a
compatible direct audio-only format. Android decodes and prepares the ringtone
locally, without FFmpeg. If a provider denies access or no compatible direct
audio-only file is offered, Ring explains the problem and offers a saved-file alternative.
No service account, key, paid API or conversion server is needed. Playlists,
live streams, private or restricted media are not supported. Ring does not
ask for credentials or attempt to bypass content restrictions.
If that import is unavailable or you cannot confirm permission, use the saved
original file. For your own uploads, [official YouTube export instructions](https://support.google.com/youtube/answer/56100?co=GENIE.Platform%3DAndroid)
explain how to save a video before importing it. Direct HTTPS URLs must be
original media you own or public-domain content. Redirects, encrypted streams
and arbitrary webpages are not supported.

## Requirements and limits
- Android 10 (API 29) or later; target Android 15 (API 35).
- Android-supported local media codecs, including MP3, AAC/M4A, MP4 and WAV.
- Media up to 250 MiB and audio tracks up to 8 hours; clips up to 60 seconds.
- PCM output: 16-bit WAV, mono/stereo, normal sample rate or compact up to
  24 kHz. Up to eight input channels are folded into stereo.
- Short files up to three minutes are analysed in chunks. Longer tracks use
  up to six 30-second samples. Analysis runs in the background, can fail on
  unsupported media, and is not required for trimming or conversion.
- Preview uses media volume/audio focus. Test playback uses the selected
  system audio category but does not simulate an actual incoming call.
- Android default changes do not override existing custom per-contact,
  per-channel, per-alarm or manufacturer-specific dual-SIM settings.
- Operations have cooperative cancellation, a three-minute deadline and
  connect/read timeouts. Final system updates use a recovery journal and an
  atomic cancellation boundary.
- Imports and saves use a user-started, bounded foreground service while switching apps. Closing Ring completely, force-stopping it or losing the process does not resume incomplete work. Notification access is optional and is never needed for the core editor.

## Build and test

In GitHub, open **Actions > Build Android APK**. Download and unzip
the **Ring-debug-apk** artifact after the build job succeeds.
The separate emulator test job exercises Android's decoder, audio analysis,
session storage, default ringtone assignment, deduplication, library operations,
undo and the guided Android UI. Regression tests also exercise synthetic
file-picker imports, malformed WAVs, all three system sound categories, URL
navigation rules, returning from search without downloading external media,
and recovery of invalid local editing sessions. The UX release gate also requires introductory note dismissal, native search and duration controls, background notifications and search loading/error recovery. The **Verify Ring on Android 10** workflow runs the same suite on the minimum supported Android version. These tests do not replace live
YouTube website and physical-device testing.

Locally use JDK 17, Android SDK 35/build tools 35.0.0, and Gradle 8.10.2:

```sh
bash tests/test.sh
gradle :app:assembleDebug :app:assembleDebugAndroidTest :app:lintDebug
```

Debug APK: `app/build/outputs/apk/debug/app-debug.apk`. The universal build
includes four native architectures. For a smaller build for a modern ARM64
Android phone, add `-PringAbi=arm64-v8a` to the Gradle command.
Debug runner keys are ephemeral; Android may require uninstalling an older
debug build before installing a newer one. This can remove the app's private
editing session; installed public sounds may remain.

## Consistent signed releases

For seamless install-in-place upgrades use the same private signing key and
the **Build signed release APK** manual workflow. Never publish or commit a
keystore or share passwords in a public issue or commit. Keep a protected
offline backup of the key; losing it prevents compatible future releases.
Create a key with Android Studio's signed APK wizard or the JDK keytool, and
add these **repository Actions secrets** through GitHub Settings >
Secrets and variables > Actions:

- `RING_KEYSTORE_BASE64`: base64-encoded keystore bytes
- `RING_KEYSTORE_PASSWORD`: keystore password
- `RING_KEY_ALIAS`: signing alias
- `RING_KEY_PASSWORD`: signing key password

Set the repository Actions variable `RING_CERT_SHA256` to the signing certificate fingerprint (from a previously signed APK). Ring’s automatic release workflow requires all four owner signing secrets and this fingerprint together; incomplete configurations fail closed. When none are configured, it publishes labeled debug test APKs only. This is a one-time maintainer setup; app users never enter keys or configure signing. Do not put the keystore or passwords in source control.
Run the workflow on a reviewed main branch. Leave **publish** off for a
private signed test artifact, or enable it to publish the versioned signed
APK to GitHub Releases after signature verification. Users can then download
the APK directly from Releases. Keep the same signing key for each upgrade.
A first release signed with your own key cannot replace an earlier
debug-signed APK in place. No key is included.

Locally, provide the password/alias environment variables plus
`RING_KEYSTORE_PATH` pointing to your private keystore, then run
`gradle :app:assembleRelease`.

## Privacy and implementation
- Native Java/Android APIs plus the pinned youtubedl-android wrapper 0.18.1
  and yt-dlp 2026.12.12. The build verifies the zipapp
  SHA-256, and upgrades replace an outdated private cached engine automatically.
  Upstream YouTube changes may require a future Ring update.
- Internet is used for explicit YouTube searches and user-confirmed authorized
  link imports. No conversion service or Ring server. The website or media
  provider receives the usual network request; local suggestions and search
  history do not require a separate online service. Ring excludes private
  editing files, preferences and browser state from Android cloud backup
  and app-data device transfers.
- Android's document picker grants access to chosen files only.
- Private imported media persists solely to recover the last editing session.
  Discard the editing copy in More options → Name & file options without deleting its original.
- Waveform, suggestions and audio effects run locally; previews and temporary
  analysis files are cleaned.
- System tones are saved to MediaStore in their respective public sound folders.
- Shared preferences store editing state, generated-tone references, library
  labels and previous default URI/recovery journal.
- No broad storage, media or contacts permissions. Android default sound
  changes require Modify system settings; preview and editing do not.
- Notification permission is optional on Android 13 and later. Ring uses a foreground data-sync service only for explicit imports/saves, with generic task details and no media titles in notifications. Tips, onboarding and UI preferences stay local.

## Verification and release checklist
- Standalone tests: WAV structure, 100,000 randomized clip boundaries,
  compact resampling/downmix across 56 format combinations, cancellation,
  permission-return decisions, waveform measurement, suggestions, fade and
  volume adjustments.
- Android instrumentation: raw WAV trim, compressed AAC fixture, actual
  waveform measurement, new effect settings recovery, default ringtone
  assignment, duplicate reuse, library rename/reuse/delete, protected sounds,
  undo and guided home/editor/success/library screens.
- Manual testing still required on Samsung Fold/One UI and other phones:
  cover/inner screens, large text, TalkBack, Arabic, dual SIM, permission
  denial and later grant, multiple tracks, cloud content providers,
  interruption and process death, direct authorized URLs, all sound
  categories, hardware volume/DND, custom settings, and signed upgrades.

## Changes in 2.4.2
- Repaired the importer reported to fail after video selection: pin the embedded engine and replace stale cached copies on upgrade.
- Removed the separate FFmpeg conversion and its 4 KiB-aligned legacy libraries; use Android's native decoder to prepare PCM WAV from supported direct audio-only files.
- Clearer recovery for engine startup, network failures, access denial, missing formats and storage issues. No new setup.
- Both Android 10 and 15 run the actual bundled engine against synthetic local AAC, verify byte-exact import and convert to WAV; APK verification checks the pinned engine digest and every 64-bit ELF load segment, including nested native archives.

## Changes in 2.4.1
Polished Back and return navigation, including a confirmation before interrupting an active task. Added an in-app background notification regression test and update-note dismissal check.

## Changes in 2.4.0
System-respecting sensory feedback, optional button sounds, local rotating tips and dismissible notes, native selection controls and autocomplete, secondary-action menus, skeleton loading and background notifications.

## Changes in 2.3.1
Polished narrow and landscape layouts: compact waveform, duration controls, sound destination alongside the waveform on wide displays, clear button spacing, and removal of retired resource/localization warnings.

## Changes in 2.3.0
Responsive Home with fixed primary choices, separate search history, cold-launch resume option, type-specific clip presets, visible sound destination, collapsible editing groups, progress and retry controls, individual sound review, improved successful-installation actions and signing-aware release validation.

## Changes in 2.1.0
Adds the embedded on-device permitted YouTube import workflow, one-video URL
validation, cancellation and size limits. Uses the existing editor and sound
installation flow. APK compilation, unit tests, lint, and the Android emulator checks passed.
Live permitted-source imports still require physical-device testing.

## Changes in 2.0.1
New blue music-to-Android launcher icon, including adaptive and density-specific assets.
App functionality is unchanged.

## Changes in 2.0.0
Implements the guided home/editor/success/library experience, on-device measured
waveforms and suggestions, original-audio playback, draggable trimming, automatic
volume balancing, optional fades, manual gain, sound category choices, test
playback, undo, reusable library, clearer errors, accessibility improvements,
English and Arabic translations, and an opt-in verified signing/release workflow.

## Earlier versions
1.2.0 introduced guided editing, duration presets and automatic permission return.
1.1.0 introduced session persistence, journaled tone installation, duplicate reuse,
cancellation, compact output and the Android build/integration test workflow.

## License and source

Ring is licensed under the [GNU GPL v3](LICENSE). See [third-party notices and source links](THIRD_PARTY_NOTICES.md) for the embedded media engine and its components.
