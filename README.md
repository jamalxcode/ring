# Ring

A small Android ringtone maker by Sala Company. Import a media file, trim the
audio, listen to your selection and use it as the phone's default ringtone,
notification or alarm sound.

## How to use

1. Open Ring, choose an audio/video file from your device, or share one to Ring.
2. Choose a start point and a clip length (up to 60 seconds).
3. Preview the clip and optionally change its name.
4. Select ringtone, notification or alarm, then tap **Set selected sound**.
5. Android will ask for **Modify system settings** permission the first time.
   Allow it, return to Ring and tap the button again.
6. Use **Restore previous sound** to undo the last Ring change for each sound category.

### Links

Share a YouTube link to Ring from the YouTube app, or paste it into the link field.
Ring guides you to the official export instructions for videos you uploaded.
Save your own video to your device through YouTube or YouTube Studio, then import
the saved file. [YouTube's official Android instructions](https://support.google.com/youtube/answer/56100?co=GENIE.Platform%3DAndroid).

You may also enter a direct HTTPS media-file URL that hosts your own original or
public-domain content and explicitly confirm import. Redirects, YouTube stream URLs,
webpages and encrypted media are not supported. Ring does not download or rip music
from arbitrary YouTube videos, bypass content protections or use downloader services.

## Requirements

- Android 10 (API 29) or later; targeted at Android 15 (API 35).
- Android-supported audio/video codecs. MP3, AAC/M4A, MP4 and other compatible
  formats can be imported; PCM WAV input must be 16-bit, mono or stereo.
- Files up to 250 MiB and 8 hours. Up to 60 seconds per exported clip.
- Output: standard 16-bit PCM WAV (mono/stereo, source sample rate).

## Build the APK

In GitHub, open the **Actions** tab and select **Build Android APK**. After a successful
build, download the **Ring-debug-apk** artifact, unzip it and copy the APK to Android.
Enable installation from the trusted app you use for that APK. The debug APK is for
testing, not a production-signed Play Store release. Android may require uninstalling
an earlier debug build if it was signed with a different ephemeral debug key.

Locally, install JDK 17, Android SDK platform 35/build tools 35.0.0 and Gradle 8.10.2;
open the project in Android Studio, or use:

```sh
bash tests/test.sh
gradle :app:assembleDebug :app:lintDebug
```

The APK is generated in `app/build/outputs/apk/debug/app-debug.apk`.

## Privacy and implementation

- Native Java and Android APIs, no third-party runtime libraries.
- No account, analytics, ads, conversion backend, or external audio processing.
- The Internet permission is used only for a user-confirmed direct HTTPS media link.
- The Android document picker grants access only to selected local media. Imported media
  and preview clips are copied to app cache for processing; cache is not durable storage.
- Exported tones are stored through MediaStore in the appropriate system sound folder.
- The system-settings permission is optional for preview and necessary for setting a default.
- The app saves only the last previous sound URI for each category in preferences.
- Source and temporary preview files are removed when replaced or on normal activity exit.
  Android can clear leftover cache after an interrupted process.
- No broad storage or contact permissions.

## Verification

`tests/test.sh` runs local Java checks on PCM WAV headers, sample alignment, and clip math.
GitHub Actions runs the same checks, compiles the APK and runs Android lint.
On a real device verify MP3, M4A, MP4, 16-bit WAV, very short and long clips, sound
permission denial/grant, preview, restore, browser link export help and shared file
imports. Codec support and default-sound behavior vary by phone manufacturer; device
testing is required before a production release.

## Version

1.0.0, initial implementation. No commercial release signing or contact-specific
ringtone support yet.
