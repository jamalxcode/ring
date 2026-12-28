# Ring open-source notices and corresponding source

Ring 2.2.1 is released under the GNU General Public License, version 3. See
[LICENSE](LICENSE). Third-party components retain their own copyrights and
license terms. Ring is not affiliated with YouTube, Google, or the upstream
media-tool projects. Import only audio you own or that is in the public domain,
where downloading is permitted.

## Ring source and build instructions

The source code, Gradle build scripts, tests and automated APK build procedure
are available from the Ring repository at the exact release tag:
https://github.com/jamalxcode/ring/tree/v2.2.1-test

The release includes a source archive of this tree. Build instructions are in
README.md and the Gradle and GitHub Actions configuration in this repository.

## Embedded media engine

Ring uses the unmodified upstream Maven Central artifacts
`io.github.junkfood02.youtubedl-android:library:0.18.1` and
`io.github.junkfood02.youtubedl-android:ffmpeg:0.18.1` (including the corresponding
`common` module). The published wrapper is GPL-3.0; its source, license,
embedded runtime files, and build configuration are available at the upstream
release commit:

- https://github.com/yausername/youtubedl-android/tree/d725d5c9a18c3a99a13ee0308bf78275dc310760
- Source archive: https://github.com/yausername/youtubedl-android/archive/d725d5c9a18c3a99a13ee0308bf78275dc310760.tar.gz
- FFmpeg build procedure: https://github.com/yausername/youtubedl-android/blob/d725d5c9a18c3a99a13ee0308bf78275dc310760/BUILD_FFMPEG.md
- Python build procedure: https://github.com/yausername/youtubedl-android/blob/d725d5c9a18c3a99a13ee0308bf78275dc310760/BUILD_PYTHON.md

Upstream binary-update commits and underlying source releases:

| Component | Source and license information |
| --- | --- |
| yt-dlp 2025.11.12 | https://github.com/yt-dlp/yt-dlp/tree/2025.11.12 (Unlicense; see source for bundled components). Wrapper binary update: https://github.com/yausername/youtubedl-android/commit/0611bd9bdb55093ebbeeedc03bc7325e3fb1f94f |
| FFmpeg 7.1.1 | https://ffmpeg.org/releases/ffmpeg-7.1.1.tar.xz and https://ffmpeg.org/legal.html (LGPL/GPL depending on configuration; see upstream license notices). Wrapper binary update: https://github.com/yausername/youtubedl-android/commit/f2280ae7d8bc8d59590c8727a89f047983867c10 |
| CPython 3.12.11 | https://www.python.org/downloads/release/python-31211/ and https://github.com/python/cpython/tree/v3.12.11 (PSF license and accompanying notices). Wrapper update: https://github.com/yausername/youtubedl-android/commit/ed17169174832cbdd3839f7f5d5b35c9cc72e85f |
| QuickJS | https://bellard.org/quickjs/ (MIT). Wrapper integration: https://github.com/yausername/youtubedl-android/commit/4e2bb8b4dbe15d13f57cf37c72e155b9f359d3fb |
| Termux build recipes and native dependencies | https://github.com/termux/termux-packages (individual package build scripts, patches, upstream source URLs and licenses). Reference FFmpeg recipe from the period: https://github.com/termux/termux-packages/tree/de5f604e60ba4a9d0d989c8d56e0c307fe6e3a0c/packages/ffmpeg; reference Python recipe: https://github.com/termux/termux-packages/tree/4661b33dee05d9abb63b659656cce831eceb4557/packages/python. The precise Termux build revision is not stated in the wrapper's build documentation. |

Other Java/Kotlin runtime libraries are resolved from the declared Gradle
configuration. The release includes the resolved runtime dependency inventory;
see each dependency's Maven artifact and retained license/notice files.
Kotlin (https://github.com/JetBrains/kotlin), AndroidX
(https://github.com/androidx/androidx), Jackson
(https://github.com/FasterXML), Apache Commons IO and Commons Compress
(https://commons.apache.org/) are primarily Apache-2.0 licensed; refer to
individual component notices for additional terms.

Ring's release build does not alter or auto-update the upstream media runtime.
The upstream build instructions and source links identify the original source
and dependencies; an independent byte-for-byte reproduction of the prebuilt
native runtime has not been performed. If source or build information is
missing, please open an issue at https://github.com/jamalxcode/ring/issues.
