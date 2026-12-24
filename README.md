# Resonus Wear

The Wear OS companion for [Resonus](https://github.com/juananzzz/resonus): your own music server on your wrist, played by the watch itself or by your phone.

<p align="center">
  <img src="docs/screenshots/source.png" width="200" alt="Home: the switch between Phone and Watch, and what is playing">
  <img src="docs/screenshots/player.png" width="200" alt="The player, over the blurred cover">
  <img src="docs/screenshots/albums.png" width="200" alt="All the albums">
</p>

It works with Navidrome, OpenSubsonic, Ampache and Jellyfin. It is an early version (0.1.0), and for now you have to build it yourself, together with Resonus: see [what you need](#what-you-need).

## Features

### Two ways to listen

<p align="center">
  <img src="docs/screenshots/source.png" width="180" alt="The switch between Phone and Watch, at the top of Home">
</p>

The switch at the top of Home chooses who plays:

- **Watch**: it streams from the server on its own, to Bluetooth headphones. Without Wi-Fi, Wear OS goes through the paired phone by itself.
- **Phone**: the watch is a remote control for Resonus on the phone.

### Control the phone

<p align="center">
  <img src="docs/screenshots/phone-player.png" width="180" alt="The player, with what the phone is playing">
  <img src="docs/screenshots/phone-queue.png" width="180" alt="The phone's current queue">
</p>

- See what the phone is playing, pause it, change song and turn its volume.
- Open the phone's current queue and jump to any song in it.
- Browse the library and start an album, a playlist or a song on the phone.
- Lists and covers come through the phone, so the watch needs no connection of its own to the server. With the phone offline, they are its downloads.

Resonus has to be open on the phone, in the background too.

### Your whole library

<p align="center">
  <img src="docs/screenshots/home.png" width="180" alt="Home: the albums played recently">
  <img src="docs/screenshots/artists.png" width="180" alt="All the artists">
  <img src="docs/screenshots/albums.png" width="180" alt="All the albums">
  <img src="docs/screenshots/album.png" width="180" alt="An album: play, shuffle and its songs">
</p>

- Home has the albums played recently, most played, just added and picked at random.
- The library has playlists, favorites, all the artists and all the albums.
- Albums, playlists and favorites play in order, shuffled, or from the song you tap.

### Search

<p align="center">
  <img src="docs/screenshots/search.png" width="180" alt="Search results: artists and songs">
</p>

- Find artists, albums and songs, by voice or with the watch's keyboard.

### A player made for the wrist

<p align="center">
  <img src="docs/screenshots/player.png" width="180" alt="The player, over the blurred cover">
  <img src="docs/screenshots/menu.png" width="180" alt="The player's menu: shuffle on, repeat off">
</p>

| Do this | To |
| --- | --- |
| Turn the crown | Change the volume |
| Swipe down | See the cover alone: tap to play or pause, double tap for the next song, swipe up to go back |
| Swipe up | Go to Home |
| Hold play | Stop and clear the queue |

- The ring around the edge is the song's progress, and the heart adds it to your favorites.
- The "More" menu has the queue, shuffle, repeat, a sleep timer, a radio of similar songs, and the song's album and artist.
- The system's own media controls work too.

### Nothing to set up on the watch

- The server and the login come from Resonus on the phone.
- So do the accent color, the shape of the corners, the text size and the language, among the 15 that Resonus has.
- If your server has an address for home and one for outside, and automatic switching is on in Resonus, the watch finds the one that answers.

<sub>The screenshots are from a real watch. The artists, albums and covers in them are made up.</sub>

## What you need

- A watch with Wear OS 3 or later (Android 11), and Bluetooth headphones to listen from the watch.
- Resonus on the phone, built with the patch in this repository and signed with the same key as the watch app. The one downloaded from GitHub cannot talk to the watch: [here is why](#the-important-constraint-same-signature).

Then [build the watch app and install it](#building).

# For developers

## Playback and login

- Playback is Media3 in a `MediaSessionService`, streaming at 128 kbps. It never uses the watch's speaker: it asks for Bluetooth headphones.
- From the phone come the server's URL, the user and token+salt. The password comes only for the profiles that require it; for Jellyfin, it is the phone's session token.

## Plain http

Android blocks `http://` unless the app allows it, and it can only be allowed for hosts known when building, or for all. The watch app allows it for all and then refuses it, in `data/ServerAddress.kt`, for anything but the addresses of the user's own server. With such an address, the login and the music travel unencrypted, as they do in Resonus: fine at home, better `https://` or a VPN from outside.

## How it syncs

```
Resonus (phone)                            Resonus Wear (watch)
src/lib/wearSync.ts  ── subscribe ──►  modules/wear-sync (Expo)
                                        │ DataClient.putDataItem
                                        ▼
                         /resonus/theme   /resonus/server   (Wearable Data Layer)
                                        │
                     PhoneSyncService.onDataChanged  +  PhoneSync.pull() at startup
                                        ▼
                         SettingsStore (StateFlow) → ResonusWearTheme / MusicServer
```

Theme and server are DataItems, not messages: the system keeps them and delivers them when the watch reconnects. The contract (paths and keys) is in `sync/SyncProtocol.kt` here and in `WearSyncModule.kt` on the phone.

The theme brings the language too: the one Resonus is in on the phone, or the watch's own until a phone says.

Remote control uses messages, both JSON: the watch sends `/resonus/command` (`PhoneCommand`) and the phone answers with `/resonus/now` (`PhoneNow`), only while the watch app is on screen. The cover of what is playing comes as a picture, on `/resonus/cover`. To browse, the watch's `ask` command carries a Subsonic endpoint and its parameters, and `/resonus/answer` brings back what the server would have said (`PhoneLibrary` here, `src/lib/wearLibrary.ts` on the phone). On the phone, `src/lib/wearRemote.ts` carries the commands out.

## The important constraint: same signature

The Data Layer only connects the two halves of the **same app**: same `applicationId` (`com.juananzzz.resonus`, already set) and **same signing key**. So:

1. Apply `resonus-wear-sync.patch` to your own fork of Resonus (`git am resonus-wear-sync.patch`) and build it yourself.
2. Sign the phone and watch apps with the same key. For debug builds, building both on the same machine is not enough: Resonus uses the Expo template's `debug.keystore` (`android/app/debug.keystore`), the watch app uses Android Studio's (`~/.android/debug.keystore`). For the watch app, pass the key with `RESONUS_KEYSTORE`, `RESONUS_KEYSTORE_PASSWORD`, `RESONUS_KEY_ALIAS`, `RESONUS_KEY_PASSWORD`.
3. The Resonus APK downloaded from GitHub is signed by its author: syncing does not work with that one. Alternatively, you can propose the patch to the author, who would then sign both apps.

The app still works without the phone, but it stays on the "Open Resonus on your phone" screen until it receives a server.

## Building

- **Android Studio** (recommended): open the folder. If the Gradle wrapper is missing, run `gradle wrapper --gradle-version 8.14.3` once.
- **GitHub Actions**: `.github/workflows/build.yml` produces the debug APK on every push. It is signed with a random key from the runner, so it is fine for trying out the UI, but not for syncing.
  To also get a release APK signed with your key, add these secrets to the repository (Settings → Secrets and variables → Actions): `ANDROID_KEYSTORE_BASE64` (the keystore in base64: `base64 -w0 my.keystore`), `ANDROID_KEYSTORE_PASSWORD`, `ANDROID_KEY_ALIAS`, `ANDROID_KEY_PASSWORD`. These are the same names used by Resonus' "Test APK" workflow: with the same values in your fork, the phone and watch apps come out signed with the same key.
- Installing on the watch: wireless debugging (`adb connect <ip>:<port>`, then `adb install`).

Versions: AGP 8.13, Kotlin 2.2.20, Wear Compose Material3 1.5.0, Media3 1.8.0, play-services-wearable 19.0.0, minSdk 30.

## Testing

[Maestro](https://maestro.dev) flows are in `.maestro`, with how to run them in its [README](.maestro/README.md). They use the `e2e` build type: the same app, with its own id and a made-up music server inside (`app/src/e2e`), so they need no phone, no login and no network.

## Structure

```
app/src/main/java/com/juananzzz/resonus/wear/
  ResonusWearApp.kt        Application: SettingsStore + initial pull
  MainActivity.kt
  sync/                    SyncProtocol, PhoneSync(+Service), SettingsStore, models
  theme/                   Tokens (from the design system), Theme, Phosphor icons
  data/MusicServer.kt      what the app asks of a server: lists, search, favourites, stream, covers
  data/Subsonic.kt         … of Navidrome, OpenSubsonic and Ampache
  data/Jellyfin.kt         … of Jellyfin
  data/ServerAddress.kt    which of the server's addresses to use; keeps http to them
  playback/                PlaybackSource: PlayerConnection (Media3, PlaybackService) or PhonePlayer; SleepTimer
  ui/                      Navigation, LibraryScreens, PlayerScreens, Screens (shared), Components
```

## Translating

The texts are in `app/src/main/res/values/strings.xml`, in English, with one folder beside it for each language Resonus has: `values-it`, `values-de` and so on. `values-pt` answers for every Portuguese. A text missing from a language shows in English.

- Where the phone app has the same words (`src/i18n/locales` there), use them: people see both.
- Keep them short. A row is about 20 letters wide on a watch, and the "Phone" / "Watch" switch half of that.
- Leave `%1$d` where the number goes, and write apostrophes as `\'`.
- `quantity` is the language's own plural forms: few, many and other in Russian, only other in Chinese.

For a new language, add its folder here and the language on the phone.

## Next steps

1. Starting Resonus on the phone from the watch when it is closed.
2. Downloads for offline listening.
3. Tile and complication with the monochrome icon.

Icons: Phosphor (MIT), same subset as Resonus. Project license: GPL-3.0, like Resonus.
