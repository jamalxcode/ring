# NewPipeExtractor: Ring compatibility experiment

The owner requested evaluation of NewPipeExtractor as an alternative to the
current embedded media engine. This branch is an isolated developer experiment,
not a replacement release or a method to obtain media after provider refusal.

## Candidate

- NewPipeExtractor v0.27.2, GPL-3.0-or-later:
  https://github.com/TeamNewPipe/NewPipeExtractor/tree/v0.27.2
- Native Java/Kotlin library rather than a separate Python runtime.
- The upstream published Maven package includes Kotlin 2.5.0 and Java-based
  dependencies. The existing Ring AGP version is 8.8.2. Compatibility must
  be measured rather than assumed.
- Upstream requires core-library NIO desugaring below API 33. The experiment
  pins the same desugar_jdk_libs_nio 2.1.5 version used by upstream's app.
- The evaluation build uses the library for local link recognition only. No stream
  acquisition is wired to it. The existing engine stays intact.

## Reproducible test

The workflow on this branch builds the current Ring APK and an opt-in APK
containing the candidate, measures the APK delta, verifies the original native
payload, runs lint, and exercises local URL/ID parsing on API 29 and 35.
The emulator's Wi-Fi/mobile data are disabled and the test rejects network
usage on its thread. No external media or provider access is tested.
The test does not implement stream resolution, access bypass or downloading.

Only the opt-in evaluation build adds the library. No API key, account, 
server, or additional app is configured. A successful result proves build
and offline runtime compatibility only; it cannot establish that YouTube
offers an authorized downloadable audio file for a particular video.

## Recorded results (28 December 2026)

[Compatibility workflow](https://github.com/jamalxcode/ring/actions/runs/52229067407)

| Check | Result |
| --- | --- |
| Baseline and candidate builds (API 29/35 matrix) | Passed |
| Android lint, existing Java tests and native package verification | Passed |
| API 29 offline link parsing and class loading | Passed (job 161512448424) |
| API 35 offline link parsing and class loading | Passed (job 161512448057) |
| Candidate size | Workflow measured and logged baseline and evaluation APK byte counts; exact log values could not be retrieved after completion because log transport failed. |
| Actual authorized online media import | Not tested; no provider/media download requests were made by the probe. |
| Production deployment | None. Existing Ring 2.4.2 release remains unchanged. |

Conclusion: the pinned candidate builds with Ring's current toolchain and
passes the isolated offline compatibility tests on Android 10 and 15.
This does not establish availability or permission to import any selected
YouTube video. Further production work would require a permitted source and
a separate verified integration, not a fallback after an access denial.


## Installable 2.4.3 evaluation build (published)

The owner requested a test APK. The publishing workflow created a separate
application ID and launcher label ("Ring Evaluation"); it can coexist with
Ring 2.4.2. Files and private preferences are separate. Setting a ringtone still
changes the device-wide default after the normal Android permission prompt.

On the existing permitted-source confirmation screen the evaluation build reports
whether NewPipe recognizes the canonical link locally. This is not live media
resolution or a new download engine. No additional user choices are introduced.
If a provider refuses the current permitted-source importer, the build does not
retry with a different extractor. The stable download remains unchanged. The separate evaluation artifacts passed the release gates.

The publishing workflow tests the existing ringtone editor, synthetic audio import,
UX and local NewPipe check on Android 10 and 15, then validates both evaluation
APK architectures and signatures.

### Published evaluation APKs (28 December 2026)

- [ARM64 evaluation APK (30,286,546 bytes)](https://github.com/jamalxcode/ring/releases/download/v2.4.3-newpipe-evaluation/Ring-2.4.3-newpipe-evaluation.apk)
- [Universal evaluation APK (72,067,412 bytes)](https://github.com/jamalxcode/ring/releases/download/v2.4.3-newpipe-evaluation/Ring-2.4.3-universal-newpipe-evaluation.apk)
- [Release, source, checksums and dependency inventory](https://github.com/jamalxcode/ring/releases/tag/v2.4.3-newpipe-evaluation)
- [Release validation workflow](https://github.com/jamalxcode/ring/actions/runs/52230760349)

Both Android 10 and 15 jobs passed the full release gate: `NEWPIPE_OFFLINE_PROBE=PASS`,
`IMPORT_ENGINE=PASS`, `RING_TESTS=PASS` and `UX_SPECS=PASS`. Both APKs passed
signature and package checks, and were retrieved from their public links and
verified against their published SHA-256 checksums. The ARM64 evaluation APK is
approximately 4.4 MB larger than the regular 2.4.2 ARM64 APK. The package audit
verified all 484 ARM64 and 972 universal 64-bit ELF load segments have at least
16 KiB alignment. No legacy FFmpeg binary is included. The published app remains
an evaluation build and not a new production audio-download engine.
