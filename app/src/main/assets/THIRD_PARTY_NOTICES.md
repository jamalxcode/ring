# Ring open-source notices and corresponding source

Ring 2.4.2 is released under the GNU General Public License, version 3. See
[LICENSE](LICENSE). Third-party components retain their own copyrights and
license terms. Ring is not affiliated with YouTube, Google, or the upstream
media-tool projects. Import only audio you own or that is in the public domain,
where downloading is permitted.

## Ring source and build instructions

The source code, Gradle build scripts, tests and automated APK build procedure
are available from the Ring repository at the exact release tag:
https://github.com/jamalxcode/ring/tree/v2.4.2-test

The release includes a source archive of this tree. Build instructions are in
README.md and the Gradle and GitHub Actions configuration in this repository.

## Embedded media engine

Ring uses the unmodified upstream Maven Central artifacts
`io.github.junkfood02.youtubedl-android:library:0.18.1` (including the corresponding
`common` module). Ring 2.4.2 replaces the old bundled yt-dlp resource with the
upstream checksum-pinned zipapp and does not include the separate FFmpeg artifact. The published wrapper is GPL-3.0; its source, license,
embedded runtime files, and build configuration are available at the upstream
release commit:

- https://github.com/yausername/youtubedl-android/tree/d725d5c9a18c3a99a13ee0308bf78275dc310760
- Source archive: https://github.com/yausername/youtubedl-android/archive/d725d5c9a18c3a99a13ee0308bf78275dc310760.tar.gz
- Python build procedure: https://github.com/yausername/youtubedl-android/blob/d725d5c9a18c3a99a13ee0308bf78275dc310760/BUILD_PYTHON.md

Upstream binary-update commits and underlying source releases:

| Component | Source and license information |
| --- | --- |
| yt-dlp 2026.12.12 | https://github.com/yt-dlp/yt-dlp/tree/2026.12.12 (Unlicense; see source for bundled components), upstream binary https://github.com/yt-dlp/yt-dlp/releases/tag/2026.12.12. SHA-256: `64dc23fcd1838b1c085d20b4e60c63add7d8847f93348f58f28dc91ddf9a07cf`. |
| CPython 3.12.11 | https://www.python.org/downloads/release/python-31211/ and https://github.com/python/cpython/tree/v3.12.11 (PSF license and accompanying notices). Wrapper update: https://github.com/yausername/youtubedl-android/commit/ed17169174832cbdd3839f7f5d5b35c9cc72e85f |
| QuickJS | https://bellard.org/quickjs/ (MIT). Wrapper integration: https://github.com/yausername/youtubedl-android/commit/4e2bb8b4dbe15d13f57cf37c72e155b9f359d3fb |
| Termux build recipes and native dependencies | https://github.com/termux/termux-packages (individual package build scripts, patches, upstream source URLs and licenses). Reference Python recipe: https://github.com/termux/termux-packages/tree/4661b33dee05d9abb63b659656cce831eceb4557/packages/python. The precise Termux build revision is not stated in the wrapper's build documentation. |

Other Java/Kotlin runtime libraries are resolved from the declared Gradle
configuration. The release includes the resolved runtime dependency inventory;
see each dependency's Maven artifact and retained license/notice files.
Kotlin (https://github.com/JetBrains/kotlin), AndroidX
(https://github.com/androidx/androidx), Jackson
(https://github.com/FasterXML), Apache Commons IO and Commons Compress
(https://commons.apache.org/) are primarily Apache-2.0 licensed; refer to
individual component notices for additional terms.

Ring's release build pins and verifies the upstream yt-dlp zipapp; the app replaces a stale cached copy from the APK but does not auto-update the runtime from the internet.
The upstream build instructions and source links identify the original source
and dependencies; an independent byte-for-byte reproduction of the prebuilt
native runtime has not been performed. If source or build information is
missing, please open an issue at https://github.com/jamalxcode/ring/issues.

## Optional Ring 2.4.3 NewPipe evaluation build only

The separately identified evaluation build includes NewPipeExtractor v0.27.2
(GPL-3.0-or-later), and Android core library NIO desugaring 2.1.5.
The library is used only for offline recognition of the canonical selected link.
The existing permitted-source audio importer is unchanged.

- Extractor corresponding source: https://github.com/TeamNewPipe/NewPipeExtractor/tree/v0.27.2
- Extractor source archive: https://github.com/TeamNewPipe/NewPipeExtractor/archive/refs/tags/v0.27.2.tar.gz
- Desugared libraries source: https://github.com/google/desugar_jdk_libs
- Dependency source and license references: upstream build and resolved runtime dependency inventory included with the evaluation release.
- Evaluation app source tree: https://github.com/jamalxcode/ring/tree/v2.4.3-newpipe-evaluation

Evaluation build uses pinned upstream artifacts and the source archive contains
the build flags and release workflow. The stable 2.4.2 APK does not contain NewPipe.
