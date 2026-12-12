# Arcanía

**English** · [Español](README.es.md)

**Open source** music player for Android that connects to your [Navidrome](https://www.navidrome.org/) server
(or any Subsonic / OpenSubsonic compatible server). It also plays podcasts, internet radio and audio from
YouTube, and includes a party music quiz built on your own library.

## Screenshots

<p align="center">
  <img src="docs/screenshots/home.jpg" alt="Home" width="250">
  <img src="docs/screenshots/podcasts.jpg" alt="Podcasts" width="250">
  <img src="docs/screenshots/quiz-snippet.jpg" alt="Music quiz: snippet round" width="250">
</p>
<p align="center">
  <img src="docs/screenshots/player-landscape.jpg" alt="Full player in landscape" width="760">
</p>
<p align="center">
  <img src="docs/screenshots/quiz-timeline.jpg" alt="Music quiz: timeline round" width="760">
</p>

## Features

### Home and library

- **Home**: track mix, album mix, favourites mix, mix by decade (decade picker) and by genre; recently added
  albums and songs, recently played, random artists, most played and "rediscover".
- **Library**: albums (sorting and infinite scroll), artists (list or grid), all songs, favourites and genres,
  with a fast scroller with an index bubble and pull-down-to-search on each tab.
- **Library filter**: choose one or several Navidrome libraries (music folders) and everything is filtered.
- **Playlists** imported from the server into the local database; create playlists and add songs. When adding,
  it warns about duplicates (add anyway or only the new ones); with 6 or more playlists the picker shows a search
  box and the 3 most recently modified.
- **Search** for artists, albums and songs, local, instant and accent-insensitive ("cancion" finds "Canción").
- **Multi-select**: long-press a song in any list to select several and play them next, add them to the queue or
  to a playlist, download them or include/exclude them from mixes.
- Favourites (star) on songs and albums, scrobbling to the server.

### Sync, offline and downloads

- **Local database (Room) synced with the server**: at login, every 6 h and on demand. It is incremental: it only
  downloads the whole library if Navidrome has scanned since last time (or once a week); otherwise it only updates
  favourites and plays. All browsing and searching is served from the local database.
- **Offline mode** (manual, or automatic with no network): only shows and plays what is downloaded. Favourites and
  plays made offline are sent to the server when the network comes back.
- **Downloads** of songs, albums and playlists (WorkManager, they survive closing the app). Playlists marked as
  *Available offline* download new songs by themselves on every sync.
- **Server down**: if Navidrome does not answer (or a song does not load within the configured time, 30 s by
  default) a banner with a retry button appears; playback pauses and resumes by itself when the server is back.

### Player

- **Background playback** with Media3 (notification, lock screen, headphones/Bluetooth, audio focus), with the
  option to **start playing when Bluetooth headphones or a speaker connect**.
- Play/pause, next, previous, **shuffle** and **repeat** (all / one).
- **Real shuffle**: reorders the queue (current song first) and turning it off restores the previous order,
  including manual changes.
- **Full player**: swipe the artwork to change song; title, artist and album (with year) are tappable links; if
  there are several artists (OpenSubsonic `artists`) you pick one in a sheet. Mini player with marquee titles.
- **Queue**: see what is coming, drag to reorder, swipe right = *play next*, swipe left = remove, skip, clear.
- **Instant mix** (song menu, multi-select and the ✦ button in the player): builds a queue of similar songs by
  artist, style, year (±3) and the server's similar songs, combinable in Settings.
- **Keep the music going**: when the queue ends it adds similar songs (Last.fm via Navidrome + artist, genre and
  decade), marked with ∞ in the queue. Songs can be **excluded from mixes**.
- **Hold Play for 1.5 s** on albums, artists and playlists to add everything to the queue.
- **Playback speed** 0.5×–2.5×, remembered between sessions.
- **Sleep timer** with presets or custom minutes; it only counts down while playing and fades out at the end. It can
  start by itself when a podcast plays at night and close the app when it ends.
- **Configurable cache** (256 MB–4 GB) and **prefetch** of the next N songs; configurable artwork disk cache
  (64–512 MB).

### Lyrics

- **Synced lyrics** (OpenSubsonic `getLyricsBySongId`) with auto-scroll and tap-to-seek; fallback to plain lyrics
  (`getLyrics`) / LRC. The screen stays on while the lyrics are shown.

### Podcasts

- Independent of the server: subscriptions and episodes are stored on the device.
- Tabs: overview, new, subscriptions, in progress and downloads.
- **Online search** in the podcast directory (iTunes Search API), popular podcasts, or add a feed by its RSS address.
- Mark as played / unplayed, played threshold, show notes, listening progress resumed where you left off.
- Background refresh at a configurable interval, **automatic download** of new episodes, Wi-Fi only downloads and
  deletion of played episodes.

### Internet radio

- Navidrome's stations and your own (Library → Radio). Shows the song playing (ICY metadata), supports direct
  streams, .pls/.m3u playlists and HLS. Admins create, edit and delete stations on the server (queued if there is
  no network); other users save them on the device.

### YouTube

- Search YouTube and play **only the audio**, even without your server (NewPipeExtractor).

### Music quiz

A team game with songs from your library, launched from the controller button on Home. It takes the whole screen.

- **Game modes**: **turns** (each song goes to one team, with rebound and optional steals), **all at once**
  (whoever calls it first) or **buzzers** (one on-screen button per team; a team that misses is out for that song).
  Up to 4 teams with name, emoji and colour; **landscape** mode for a phone lying on the table between the teams.
- **Round types**:
  - **Snippet**: a few seconds of the song (intro, middle, ending or anywhere); the sooner you name it, the more points.
    Seconds of music and answer time per difficulty (easy, normal, hard, expert) can be adjusted.
  - **Slow motion**: the song starts very slow and speeds up; optional *tape* effect (the pitch drops too).
  - **Year**: four options, the decade as a hint ("198X") or no help, with a keypad; points by closeness.
  - **Lyrics**: verses with the title's words covered; each extra verse costs points.
  - **Timeline**: each team builds its own timeline by placing songs in time, with listening and answer timers,
    a bonus for naming the song and steals.
  - **Cover**: an album cover in big blocks that gets sharper bit by bit.
- **Answers** out loud (a judge awards the points), **typed** (tolerant of typos, accents and extras such as
  "Remastered") or **by voice** (offline recogniser when the language is available).
- **Presets** (Quick, Classic, Timeline, Expert) and **saved round templates**; the last setup is remembered.
- **Song filters**: libraries, decades, genres, favourites only, MusicBrainz-tagged only, known songs first.
- Confetti, podium, score pops and haptic feedback.

### Customisation and security

- Themes: dark/light/system, accent from the artwork, Material You, predefined palettes or custom colour, and pure
  black (OLED).
- **Language**: Spanish, English or the system's.
- **Landscape and wide screens**: left navigation rail and split layouts.
- **Encrypted credentials** with an AES-256 key from the Android Keystore; the password is never stored.

## Requirements

- Android 8.0 (API 26) or later (`minSdk 26`, `targetSdk`/`compileSdk 37`).
- A Navidrome or Subsonic/OpenSubsonic server for the music library (podcasts, YouTube and local radio
  stations work without one).
- To build: JDK 17+ and Android SDK 37.

## Building

```bash
./gradlew :app:assembleDebug
```

If `JAVA_HOME` is not set, use the JBR bundled with Android Studio:

```bash
JAVA_HOME=/path/to/android-studio/jbr ./gradlew :app:assembleDebug
```

The debug build installs as `org.arcania.debug`, alongside the release build. Unit tests:

```bash
JAVA_HOME=/path/to/android-studio/jbr ./gradlew :app:testDebugUnitTest
```

## Project structure

```
app/src/main/java/org/arcania/
├── ArcaniaApp.kt     Application and dependency container
├── data/             Repositories, sync, downloads, settings, network/server monitors
│   ├── api/          Subsonic / OpenSubsonic client and models
│   ├── db/           Room database, entities, migrations and DAOs
│   ├── podcast/      Directory, RSS feed parser, repository and background work
│   └── youtube/      YouTube search and audio streams
├── playback/         Media3 PlaybackService, player connection, shuffle, radio, sleep timer
├── game/             Music quiz: setup, engine, scoring, answer matching, voice, effects
└── ui/               Compose screens: home, library, detail, player, podcast, search,
                      settings, login, components and theme
```

## Tech stack

Kotlin · Jetpack Compose (Material 3) · Media3 ExoPlayer + MediaSessionService (HLS, OkHttp data source) ·
OkHttp · kotlinx.serialization · Coroutines · Coil 3 · Room (KSP) · WorkManager · DataStore · Navigation Compose ·
Palette · NewPipeExtractor · Reorderable. The UI is 100 % Compose.

## License

GPL-3.0 — see [LICENSE](LICENSE).
