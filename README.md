# Ring 1.2.0

A native Android ringtone maker. Import a media file, trim and
preview its audio, and set it as the phone's default ringtone, notification or alarm.

## Use Ring
1. Choose or share a local audio/video file. **Import from a link** is optional.
2. Ring opens the editor only after audio is ready. Set the start and length,
   or use a 15-, 30- or 60-second preset when the source is long enough.
3. Preview the clip and select phone ringtone, notification or alarm.
4. Tap the matching **Set** button at the bottom. Ring explains Android's
   first-time **Modify system settings** permission and automatically finishes
   the originally requested action when you return after granting it.
   If denied, nothing changes and preview remains available.
5. The previous default can be restored in one tap when available.
6. **More options & help** includes the optional name, compact WAV, sound
   settings, and explanations. Clear the editing session or remove unused
   Ring tones only after reviewing the in-app confirmation.

Ring stores one editable source file privately between sessions; app recreation
normally resumes the last selection. Long imports/conversions can be canceled.
A three-minute overall deadline and read/connect timeouts are applied, with
best-effort cancellation of blocked provider calls. The final system setting
write is an atomic cancellation boundary; it completes once begun. A persisted
recovery journal records the previous sound before the change.

### Links and content
Ring accepts a shared or pasted YouTube link and shows the official export
instructions for your own uploads. Save your own uploaded video to the device
using YouTube or YouTube Studio, then import the file. [Official instructions](https://support.google.com/youtube/answer/56100?co=GENIE.Platform%3DAndroid).
Ring does not rip music from YouTube streams or bypass content protections.
Direct HTTPS URLs must be original media you own or public-domain content.
Redirects, encrypted streams and arbitrary webpages are not supported.

## Requirements and limits
- Android 10 (API 29) or later; target Android 15 (API 35).
- Android-supported local media codecs; MP3, AAC/M4A, MP4, WAV and other
  platform-supported formats. Encrypted media is rejected.
- Media up to 250 MiB and audio tracks up to 8 hours. Trim up to 60 seconds.
- PCM output: 16-bit WAV, mono/stereo, normal source sample rate or compact
  up to 24 kHz. Up to eight input channels are folded into stereo, using a
  conservative channel-independent mix (not a cinema-grade channel matrix).
- A preview uses media volume/audio focus; actual calls use system ringtone volume.
- Android default ringtone, notification and alarm changes do not override all
  existing custom per-contact, per-channel, per-alarm or manufacturer-specific
  dual-SIM settings. Use Android sound settings for those.

## Build and test

In GitHub, open **Actions > Build Android APK**. Download and unzip
the **Ring-debug-apk** artifact after the build job succeeds.
The separate emulator test job exercises Android's decoder, session storage,
default ringtone, deduplication and restore on an isolated virtual device.
It does not replace testing Samsung or other manufacturers' actual hardware.

Locally use JDK 17, Android SDK 35/build tools 35.0.0, and Gradle 8.10.2:

```sh
bash tests/test.sh
gradle :app:assembleDebug :app:assembleDebugAndroidTest :app:lintDebug
```

Debug APK: `app/build/outputs/apk/debug/app-debug.apk`.
Debug runner keys are ephemeral; Android may require uninstalling an older
debug build before installing a newer one. This can remove the app's private
editing session; installed public sounds may remain.

## Consistent signed releases

For stable install-in-place upgrades, use your own private signing key and
the **Build signed release APK** manual workflow. Never publish or commit a
keystore or share its passwords in a public issue or commit. Keep a protected
offline backup of the key; losing it prevents compatible future releases.
Create a key with Android Studio's signed APK wizard or the JDK keytool, and
add the following **repository Actions secrets** through GitHub Settings >
Secrets and variables > Actions:

- `RING_KEYSTORE_BASE64`: base64-encoded keystore bytes
- `RING_KEYSTORE_PASSWORD`: keystore password
- `RING_KEY_ALIAS`: signing alias
- `RING_KEY_PASSWORD`: signing key password

Run the manual workflow on a reviewed main branch. It builds and verifies the
signed APK without putting secrets in the repository or artifact. Locally,
provide those non-base64 password/alias environment variables plus
`RING_KEYSTORE_PATH` pointing to your private keystore, then run
`gradle :app:assembleRelease`.
Use the same key for each upgrade. A first release signed with your own key
cannot replace an earlier debug-signed APK in place. No key is included.

## Privacy and implementation
- Native Java/Android APIs, no third-party runtime libraries.
- No account, advertisements, analytics, backend or external conversion.
- Internet permission only for a user-confirmed direct HTTPS media file.
- Android's document picker grants access to chosen files only.
- Private imported media persists solely to recover the editing session;
  clear it in the app. Preview and abandoned temporary files are cleaned.
- System tones are saved to MediaStore in their respective public sound folders.
- Shared preferences store editing state, generated-tone references and
  previous default URI/recovery journal. Ring does not request broad media,
  storage or contacts permissions.
- System default updates require Modify system settings. Preview does not.

## Verification and release checklist
- Standalone tests: WAV structure, 100,000 randomized clip boundaries,
  compact resampling/downmix across 56 format combinations, job cancellation, and
  permission-return decision tests.
- Android instrumentation: raw WAV trimming, AAC fixture encoding/decoding,
  saved-session recovery/clear, default ringtone assignment, duplicate reuse,
  undo, cleanup, activity launch.
- Manual testing still required: actual Samsung Fold/One UI, dual SIM, permission
  denial and later grant, multiple tracks, cloud content providers,
  interruption and process death, direct authorized URLs, all sound categories,
  contact-specific/custom settings, and signed upgrades.

## Changes in 1.2.0
Guided import, a clip editor that appears only when needed, duration presets,
always-accessible preview and set buttons, optional settings with inline help,
and automatic completion of the requested action after Android permission.
The selected sound category and compact setting are remembered. No account
or manual setup is required to preview or prepare a clip.

## Changes in 1.1.0
Addresses the 25-item review with improved lifecycle, codec support, clipping
validation, cancellable operations, private session persistence, journaled tone
installation, deduplication, audio focus, async preview, compact output,
current CI actions, Android integration testing and owner-controlled signing.
Physical hardware coverage and the private signing key remain owner-controlled.
