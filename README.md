# Zemon

Native Android app that runs **Aniyomi extensions** the same way Aniyomi does.

- Extension API and network layer: verbatim from Aniyomi (okhttp 5.4, Injekt `com.github.mihonapp:injekt`, Kotlin 2.4, extension lib 14/16/17).
- Loader: `app.zemon.ext.ExtensionLoader` (ported from `AnimeExtensionLoader`, `ChildFirstPathClassLoader`).
- Installer: `app.zemon.ext.ExtensionInstaller` (PackageInstaller session, same as `PackageInstallerInstallerAnime`).
- Repo: `index.min.json` format, APK at `<base>/apk/<apk>`.
- Playback: `app.zemon.player.EpisodeLoader` (port of Aniyomi's hoster/video resolution) + Media3.

Build: `./gradlew assembleRelease` (APK in `app/build/outputs/apk/release/`, arm64 only).

Licensed under Apache-2.0 (see LICENSE, NOTICE).
