# Ring 2.2.2

**[Download Ring 2.2.2 APK for Android (ARM64)](https://github.com/jamalxcode/ring/releases/download/v2.2.2-test/Ring-2.2.2-test.apk)**

[Universal APK](https://github.com/jamalxcode/ring/releases/download/v2.2.2-test/Ring-2.2.2-universal-test.apk) · [Release page](https://github.com/jamalxcode/ring/releases/tag/v2.2.2-test) · [SHA-256 checksum](https://github.com/jamalxcode/ring/releases/download/v2.2.2-test/Ring-2.2.2-test.apk.sha256) · [Source archive](https://github.com/jamalxcode/ring/releases/download/v2.2.2-test/Ring-2.2.2-source.tar.gz)

Use the first link for most modern Android phones, including recent Samsung devices. Use the universal APK if your phone needs another supported architecture. Tap the link on your phone, open the APK, and follow Android’s installation prompts. No login or ZIP extraction is required. This is a debug-signed test build. If an older version cannot be upgraded because its signing key differs, uninstall that older test build first (its private editing session may be lost). Live YouTube website behavior and permitted-source imports have not yet been verified end to end on a physical phone. The release passed compilation, lint, unit tests, and Android 10 and Android 15 emulator instrumentation. See the [test report](TEST_REPORT.md).

A native Android ringtone maker. Choose a song or video, pick a favourite part,
and set it as a phone ringtone, notification or alarm. Ring converts audio on
the device, without a Ring account, Ring advertising or a conversion service. The embedded
YouTube website may display its own content and consent prompts.

## Make a ringtone
1. Type a song or artist in Ring and tap **Search YouTube** (or the keyboard
   search key). Recently used queries appear below the search field; matching
   suggestions appear as you type. Use **Show all recent searches** to see
   more than four results. A stalled or failed website offers **Retry search**.
   Tap a result in the official YouTube mobile
   site within Ring, or **Use this video** if its video page opens.
   Ring presents the permitted-import confirmation automatically. If YouTube
   cannot load in the app, use **Browser** or paste a link. You can also choose
   a saved file.
   Search history is stored locally, limited to 20 searches, and can be
   cleared in one tap. Suggestions use this history rather than a remote
   autocomplete service. Explicit searches are sent directly to YouTube;
   its mobile site may use cookies. No search API key is required.
2. Ring opens the editor automatically. The first 30 seconds (or the entire
   shorter file) are ready to use. As background analysis completes, Ring can
   suggest up to three measured non-silent sections and automatically select
   the strongest suggestion if you have not started editing.
3. Drag the highlighted range on the waveform, listen to the original and
   tap **Start ringtone here**, select a duration, or choose a suggested clip.
   Longer files show a sampled overview rather than a fabricated waveform.
4. Choose **Calls**, **Notifications** or **Alarms**. Phone calls are the default
   for new files. Preview and tap the matching **Set** button.
5. The first time, Ring shows Android's system-setting permission instructions.
   Grant the permission and return; Ring completes the original action
   automatically, or leaves the previous sound unchanged if denied.
6. The success screen lets you test the installed audio, undo the change, or
   return Home. Test playback is limited to ten seconds, uses the selected
   audio category, and does not change the phone volume.

## More options
The simple editor is the default. **More options** contains precise start and
length sliders, one-second adjustments, waveform zoom, audio-track selection
for multi-track files, optional naming, automatic volume balancing, gentle
fades, manual volume adjustment and a smaller compatible WAV option.
Volume balancing and short fades start enabled and can be turned off.
Processing uses the same effects for preview and installation. Suggestions use
measured energy and silence avoidance, not song recognition or an online AI.

**My Ringtones** lists Ring-created sounds still available to the app. Preview,
reuse for calls/notifications/alarms, rename the library label, or delete an
individual sound. To avoid breaking references, renaming leaves the Android
file and its existing assignments unchanged. Ring protects active system
defaults and saved undo sounds from deletion; a sound assigned manually to
a contact, app or alarm may still be in use, so deletion requires confirmation.
**Settings & help** includes privacy, sound settings, restoring previous
defaults and optional cleanup. No manual configuration is required to preview
or prepare a sound.

Ring follows the Android language, including English and Arabic resources and
right-to-left layout. Native controls use scalable text and accessible labels.
The custom waveform includes accessible range actions and keyboard adjustments;
the precise sliders provide another way to edit without gestures.

### Links and content
Ring accepts a shared or pasted single-video YouTube link for original audio
you own or public-domain audio, when YouTube permits downloading it. Confirm
the permitted download and Ring uses the embedded youtubedl-android engine and
FFmpeg to prepare an MP3 on the device, then opens the usual ringtone editor.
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

## Build and test

In GitHub, open **Actions > Build Android APK**. Download and unzip
the **Ring-debug-apk** artifact after the build job succeeds.
The separate emulator test job exercises Android's decoder, audio analysis,
session storage, default ringtone assignment, deduplication, library operations,
undo and the guided Android UI. Regression tests also exercise synthetic
file-picker imports, malformed WAVs, all three system sound categories, URL
navigation rules, returning from search without downloading external media,
and recovery of invalid local editing sessions. The **Verify Ring on Android 10** workflow runs the same suite on the minimum supported Android version. These tests do not replace live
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

Optionally set the repository Actions variable `RING_CERT_SHA256` to the
signing certificate fingerprint (from a previously signed APK). The workflow
then verifies that future builds use the expected signing key.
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
- Native Java/Android APIs plus pinned youtubedl-android and FFmpeg 0.18.1
  for explicitly confirmed permitted YouTube imports. The dependency is a
  prerelease, and upstream YouTube changes may require a future Ring update.
- Internet is used for explicit YouTube searches and user-confirmed authorized
  link imports. No conversion service or Ring server. The website or media
  provider receives the usual network request; local suggestions and search
  history do not require a separate online service. Ring excludes private
  editing files, preferences and browser state from Android cloud backup
  and app-data device transfers.
- Android's document picker grants access to chosen files only.
- Private imported media persists solely to recover the last editing session.
  Discard the editing copy in More options without deleting its original.
- Waveform, suggestions and audio effects run locally; previews and temporary
  analysis files are cleaned.
- System tones are saved to MediaStore in their respective public sound folders.
- Shared preferences store editing state, generated-tone references, library
  labels and previous default URI/recovery journal.
- No broad storage, media or contacts permissions. Android default sound
  changes require Modify system settings; preview and editing do not.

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

Ring 2.1.0 is licensed under the [GNU GPL v3](LICENSE). See [third-party notices and source links](THIRD_PARTY_NOTICES.md) for the embedded media engine and its components.
