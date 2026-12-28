# Ring: project goals

**Product:** Ring, an Android ringtone maker  
**Current verified release:** [2.4.2 test](https://github.com/jamalxcode/ring/releases/tag/v2.4.2-test)  
**Last reviewed:** 28 December 2026

## Vision

Make it easy for anyone to turn audio they are allowed to use into an Android
ringtone without having to understand file formats, conversion software, API
keys, hosting, or Android settings. The app should guide the user through
the necessary permissions, preserve their work, and make the common task
faster than manually moving a link between several apps.

## Product priorities

| Priority | Goal | Acceptance |
| --- | --- | --- |
| 1 | Fast, friendly source selection | Search the official mobile YouTube site in Ring for permitted media, select a saved file, or paste/share a permitted link. Keep import choices easy to find. |
| 2 | Accurate on-device conversion | Import supported formats, inspect the audio, select a segment, preview the conversion, and save a format Android can use. |
| 3 | One guided sound-setting flow | Set the default call ringtone, notification sound or alarm sound. Explain Android system-setting permission only when required. Provide success, undo and test actions. |
| 4 | No special setup for the user | No Ring account, API key, external conversion server, paid conversion dependency or manual audio-engine configuration. Optional alerts and sound preferences remain optional. |
| 5 | Keep work safe and recoverable | Preserve the previous editing session until a new import succeeds; do not silently delete saved ringtones. Provide cancellation and actionable errors. |
| 6 | Accessible, predictable interfaces | Native Android selection controls, consistent navigation, system-respecting feedback, visible progress, and responsive layouts for narrow, wide and landscape displays. |
| 7 | Reliable distribution | Keep the current verified direct APK at the top of the README; package, test, sign and verify releases before promotion. Maintain an easy upgrade path with a persistent owner-controlled signing key when configured. |
| 8 | Continuous visible improvement | Aim for a useful release at least monthly; rotate local tips, show brief dismissible release notes, and review usability requirements before every release. |

## Five UX specifications

These requirements were requested by the project owner. They are the basis of the
[screen-by-screen acceptance review](UX_ACCEPTANCE.md). Targets apply to Ring-owned
interfaces, with platform or external website behavior identified separately.

### SPEC-1: Sensory feedback

1. Every primary action should produce visual, haptic or sound feedback within 100 ms.
2. Feedback intensity should reflect the importance of the action: light for ordinary
   interactions and stronger after confirmed changes.
3. Users can mute button sounds; haptics respect Android's system settings.

### SPEC-2: Freshness

1. Aim to ship a visible improvement at least once per month.
2. Show a short, dismissible note after an update, without blocking the user.
3. Rotate appropriate dynamic content such as tips, without introducing unnecessary
   tracking or a content server.

### SPEC-3: Predictable patterns

1. Follow Android's standard navigation, gestures and controls rather than inventing
   new meanings for familiar gestures.
2. Keep labels, icons and action placement consistent where applicable.
3. Explain any new interaction in the interface and provide a conventional alternative,
   including precise controls for waveform editing.

### SPEC-4: Occupied waiting

1. Show loading feedback for waits longer than 300 ms; after two seconds, show
   actual progress or a meaningful processing step.
2. Use content-shaped placeholders when content is being loaded, rather than a blank
   screen or an uninformative spinner. Show actual progress for copying and conversion.
3. Allow supported long-running tasks to continue during ordinary app switching and
   send an optional completion notification.

### SPEC-5: Minimal choices

1. Prioritize one primary action and aim for no more than five visible main choices.
2. Place rarely used features behind More or Settings; the 10% usage threshold is a
   design target, not a measured statistic because Ring does not collect usage analytics.
3. Use smart defaults so the first task requires no setup.
4. Give new users a short, dismissible four-step guide.

## Content and privacy boundaries

- Ring supports local, user-provided media and original or public-domain online audio
  when downloading is permitted by the provider. It does not attempt to bypass access
  restrictions, encryption or private-content controls.
- Processing, search history, tips, preferences and stored editing sessions are local.
  Explicit online searches and permitted imports contact their media provider.
- No Ring account, conversion server, in-app advertising service or broad media access
  permission. The external website may display its own content and consent prompts.
- Do not require users to change settings unrelated to their requested task; explain
  system permissions at the point of need.

## Completion, current status and next milestones

A verified **test release** is not proof of every device or content-provider behavior.
Version 2.4.2 passed Java tests, Android lint and the Android 10/15 instrumentation,
embedded-import and UX acceptance gates. Both direct APKs were published and
verified. The specific physical-phone import failure remains to be reproduced
with a permitted source; the known old-engine and native-alignment defects were fixed. See [TEST_REPORT.md](TEST_REPORT.md).

| Next milestone | Success criterion |
| --- | --- |
| Physical phone acceptance | Check Samsung cover/inner displays, TalkBack, enlarged text, real physical feedback latency, manufacturer background behavior, and actual sound changes. |
| Permitted online import | Verify an explicitly authorized original/public-domain download end to end on a real device, with no protected media used for testing. |
| Stable upgrades | Configure and privately protect the persistent owner signing key and certificate fingerprint, then test compatible installation over a previously signed APK. |
| Ongoing maintenance | Log UX deviations, review dependency changes, ship useful work following QA, and avoid untested releases solely to meet a date. |

These are open goals rather than claims of completion. Background processing is
bounded and does not resume incomplete work after a force-stop or process death.

## NewPipe evaluation milestone

The separate 2.4.3 evaluation prerelease verifies dependency compatibility,
local link handling and coexistence with the current app. Integration of a
new production online importer remains an open milestone requiring an actual
authorized downloadable source and end-to-end testing. The original verified
2.4.2 download remains available. No new account, conversion server or developer
configuration is required on the user's phone.
