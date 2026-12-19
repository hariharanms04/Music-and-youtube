# FlowMusic

An independent, Spotify-style Android music player powered by Flow's YouTube Music InnerTube catalog, Media3/ExoPlayer background playback, synced lyrics, and local audio library.

## Features
- **Spotify-Style Navigation**: Bottom tabs for **Home**, **Search**, and **Your Library**, paired with a swipeable persistent **Mini Player** and full-screen **Now Playing** sheet.
- **YouTube Music Streaming**: Browse Home feeds, Quick Picks, Speed Dial, Top Charts, Moods & Genres, New Releases, Artist discographies, and Albums/Playlists via InnerTube (`io.github.aedev.flowmusic.innertube`).
- **Stream Resolution & Cipher Handling**: Multi-client InnerTube audio resolver (`VISIONOS`, `ANDROID_VR`, `TV_TIZEN`, `WEB_REMIX`, `MOBILE`) with QuackJS signature/`n`-parameter deobfuscation and `SimpleCache` stream caching.
- **Media3 Background Service**: `FlowMusicService` (`MediaLibraryService`) with lock-screen & notification media controls, loudness normalization (`LoudnessEnhancer`), endless radio auto-queue, playback speed, and sleep timer.
- **Synced Lyrics**: Concurrent lookup across LRCLIB, YouTube Music timed lyrics, SimpMusic, and local `.lrc` sidecar files, with tap-to-seek and sync offset adjustment.
- **Local Audio & Offline Downloads**: `MediaStore` local audio scanner (`MP3`, `FLAC`, `M4A`, etc.) and offline track downloading stored in Room (`FlowMusicDatabase`).
- **Dynamic Material 3 Expressive Theme**: Album-art palette extraction (`Palette` + CIELAB tone normalization) for the Now Playing screen, plus 6 app themes (Spotify Charcoal, Flow Dark, AMOLED Black, Emerald Night, Ocean Deep, Light).

## Build & Run
1. Open `D:\Flow\FlowMusic` in **Android Studio** (or set `ANDROID_HOME` and JDK 17+ in your environment).
2. Sync Gradle and run the `app` configuration (`./gradlew assembleDebug`).
