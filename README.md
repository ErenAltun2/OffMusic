<p align="center">
  <img src="docs/banner.png" alt="OffMusic: search, preview and download music, then listen offline" width="100%" />
</p>

<p align="center">
  <img src="https://img.shields.io/badge/Android-8.0%2B-3DDC84?logo=android&logoColor=white" alt="Android 8.0+" />
  <img src="https://img.shields.io/badge/Java-11-ED8B00?logo=openjdk&logoColor=white" alt="Java 11" />
  <img src="https://img.shields.io/badge/Media3-ExoPlayer-E5484D" alt="Media3 ExoPlayer" />
  <img src="https://img.shields.io/badge/License-GPL--3.0-blue" alt="GPL-3.0 License" />
</p>

# OffMusic

**An offline-first Android music player that can search YouTube, preview songs, and download them to your phone, all without a server.**

> 🇹🇷 Türkçe özet [aşağıda](#-türkçe-özet).

OffMusic is a personal project built with **Java** and **Android Views**. Everything runs on the phone: searching, extracting audio, downloading, and playing. There is no backend and no account. The songs you download are saved to your phone's `Music/OffMusic` folder, so they also show up next to the music you already had.

<p align="center">
  <img src="docs/screenshots/search.png" width="250" alt="Search and download" />
  &nbsp;
  <img src="docs/screenshots/library.png" width="250" alt="Library with most played songs" />
  &nbsp;
  <img src="docs/screenshots/playlist.png" width="250" alt="Playlist" />
</p>
<p align="center"><sub>Search &amp; download · Library with most played · Playlists</sub></p>

---

## ✨ Features

**Search & download**
- 🔎 Search YouTube directly from the app, with **endless scrolling** for more results
- ▶️ **Preview** a song by streaming it before you decide to download
- ⬇️ Download the audio (M4A preferred, best available quality) with a live progress indicator
- 🖼️ The video thumbnail is saved as the song's **cover art**

**Library**
- 📚 Automatically finds **all music already on the phone**, not only songs downloaded with OffMusic
- 📊 **Most played:** a strip at the top shows your 20 most-played songs. A song counts only after 30 seconds of listening, so skipped songs don't count
- 🔍 Filter the library by title or artist
- 🗑️ Delete songs from the phone, with Android's system confirmation

**Playlists**
- 📝 Create playlists (e.g. *Gym*, *Study*) and add songs from the library
- 🔀 Play a playlist in order or shuffled
- Deleting a song removes it from every playlist automatically

**Player**
- 🎧 **Background playback** that keeps playing with the screen off
- 🔔 Media notification and lock-screen controls with cover art
- ⏩ Full-screen player with a **seek bar**, shuffle and repeat (off / all / one)
- 🎚️ Pauses automatically when headphones are unplugged or a call comes in
- 🌙 Light and dark theme

---

## 🛠️ Tech Stack

| Area | Technology |
|---|---|
| Language | Java 11 |
| UI | Android Views, Material Components 3, RecyclerView, Fragments |
| Playback | AndroidX **Media3** (ExoPlayer + MediaSessionService) |
| YouTube | **NewPipeExtractor** (search and audio stream extraction, on-device) |
| Networking | OkHttp (ranged/chunked downloads) |
| Storage | **MediaStore** for audio files, **SQLite** for playlists |
| Min / Target SDK | 26 (Android 8.0) / 37 |

---

## 🧭 How It Works

```mermaid
flowchart LR
    UI["Search / Library / Playlists<br/>(Fragments)"] -->|query| YT["YoutubeRepository<br/>NewPipeExtractor"]
    YT -->|audio stream URL| DL["Chunked download<br/>OkHttp"]
    DL -->|"Music/OffMusic/*.m4a"| MS[("MediaStore")]
    MS --> LIB["MusicRepository"]
    LIB --> UI
    UI -->|play / preview| MC["MediaController"]
    MC <--> SVC["PlaybackService<br/>ExoPlayer + MediaSession"]
    UI -->|playlists| DB[("SQLite<br/>PlaylistDb")]
```

1. **Search:** `NewPipeExtractor` queries YouTube from the phone. Results are filtered so only videos remain (no channels, playlists or live streams), and more pages load as you scroll.
2. **Preview:** The best audio stream URL is resolved and streamed directly by ExoPlayer. Nothing is saved.
3. **Download:** The audio is fetched in **2 MB ranged chunks** for reliable speed, then written through `MediaStore` (Android 10+) into `Music/OffMusic`. The thumbnail is saved as the cover.
4. **Library:** `MediaStore` is queried for every audio file marked as music, so old and new songs appear together.
5. **Playback:** UI screens talk to a `MediaSessionService` through a `MediaController`. That is what makes background playback, the notification and lock-screen controls work.

### Playlist database

```sql
CREATE TABLE playlists (
    id   INTEGER PRIMARY KEY AUTOINCREMENT,
    name TEXT NOT NULL UNIQUE
);

CREATE TABLE playlist_songs (
    playlist_id INTEGER NOT NULL,
    audio_id    INTEGER NOT NULL,   -- MediaStore id of the song
    added_at    INTEGER NOT NULL,
    PRIMARY KEY (playlist_id, audio_id),
    FOREIGN KEY (playlist_id) REFERENCES playlists(id) ON DELETE CASCADE
);

CREATE TABLE play_history (
    audio_id    INTEGER PRIMARY KEY,  -- MediaStore id of the song
    play_count  INTEGER NOT NULL DEFAULT 0,
    last_played INTEGER NOT NULL
);
```

Playlists only store **references** to songs, not copies, so the same song can be in many playlists without using extra space.

---

## 📁 Project Structure

```
app/src/main/java/com/erenaltun/offmusic/
├── MainActivity.java         # Tabs, mini player, permissions, delete flow
├── NowPlayingActivity.java   # Full-screen player (seek bar, shuffle, repeat)
├── PlaybackService.java      # Background playback (Media3 MediaSessionService)
├── PlayerConnection.java     # Connects a screen to the playback service
│
├── SearchFragment.java       # YouTube search, preview, download, endless scroll
├── LibraryFragment.java      # All songs on the phone
├── PlaylistsFragment.java    # Playlists and their songs
│
├── YoutubeRepository.java    # Search sessions, stream extraction, downloads
├── MusicRepository.java      # Reads songs from MediaStore
├── PlaylistDb.java           # SQLite: playlists and play counts
├── CoverStore.java           # Saved cover images
├── ImageLoader.java          # Async image loading with an in-memory cache
├── OkHttpDownloader.java     # HTTP bridge required by NewPipeExtractor
│
├── SongAdapter.java / SearchAdapter.java / PlaylistAdapter.java / TopSongAdapter.java
├── PlaylistDialogs.java      # "Add to playlist" and "New playlist" dialogs
└── Song.java, Playlist.java, Format.java, AppExecutors.java
```

---

## 🚀 Getting Started

### Install the APK
1. Download `OffMusic.apk` from the **Releases** page of this repository.
2. Open it on your phone and allow installing from this source.
3. If Google Play Protect shows *"Unrecognized app"*, choose **Install anyway**.
4. Grant the **music** and **notification** permissions on first launch.

Requires **Android 8.0 or newer**.

### Build from source
```bash
git clone <this-repository-url>
```
1. Open the project in **Android Studio**.
2. Let Gradle sync.
3. Run on a device, or use **Build → Generate App Bundles or APKs → Generate APKs**.

> ℹ️ Use the **debug** build. The release build has code shrinking enabled, which needs extra keep rules for NewPipeExtractor before it will work.

---

## 🔐 Permissions

| Permission | Why |
|---|---|
| `INTERNET` | Searching, previewing and downloading |
| `READ_MEDIA_AUDIO` / `READ_EXTERNAL_STORAGE` | Showing the music already on the phone |
| `FOREGROUND_SERVICE_MEDIA_PLAYBACK` | Playing music in the background |
| `POST_NOTIFICATIONS` | Player controls in the notification |

---

## 🗺️ Roadmap

- [ ] "Songs only" search filter (YouTube Music results)
- [ ] Sleep timer
- [ ] Editable play queue
- [ ] Resume the last queue after restarting the app
- [ ] Custom app icon
- [ ] Release build with proper shrinking rules

---

## ⚠️ Disclaimer

This is a **personal, educational project**. It is not affiliated with or endorsed by YouTube or Google. Downloading content may violate YouTube's Terms of Service and copyright law in your country. Only download content you have the right to download, and use the app at your own responsibility.

## 📄 License

This project uses [NewPipeExtractor](https://github.com/TeamNewPipe/NewPipeExtractor), which is licensed under **GPL-3.0**, so OffMusic is released under the **GNU General Public License v3.0** as well. See [LICENSE](LICENSE).

---

## 🇹🇷 Türkçe Özet

**OffMusic**, Java ile yazılmış bir Android müzik uygulaması. Sunucu gerektirmeden telefonun içinden:

- YouTube'da şarkı arar, sonuçlar aşağı kaydırdıkça devam eder
- Şarkıyı **indirmeden önce dinletir** (önizleme)
- Beğendiğin şarkıyı kapak resmiyle birlikte telefonun **Müzik/OffMusic** klasörüne indirir
- Telefondaki **bütün şarkıları** kütüphanede gösterir, istediğini telefondan siler
- **En çok dinlediğin** 20 şarkıyı kütüphanenin üstünde gösterir
- **Çalma listeleri** oluşturur (ör. *Gym*), sırayla ya da karışık çalar
- Ekran kapalıyken çalmaya devam eder, bildirimde ve kilit ekranında kontrol gösterir
- İleri-geri sarma, karışık çalma ve tekrar (kapalı / liste / tek şarkı) özellikleri var

Kişisel ve eğitim amaçlı bir projedir.

---

<p align="center">Made with ☕ and 🎧 by <b>Eren Altun</b></p>
