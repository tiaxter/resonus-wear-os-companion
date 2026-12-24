# Resonus Wear

Wear OS companion for [Resonus](https://github.com/juananzzz/resonus), in the style of the "Resonus for Wear OS" design system.

**Status:** skeleton (0.1.0). Two modes, picked with the switch at the top of the library: **Orologio** (standalone), where the watch plays from the server on its own (Navidrome, OpenSubsonic, Ampache or Jellyfin), and **Telefono** (remote control), where it controls Resonus on the phone.

Pick who plays: the phone, with the watch as its remote control, or the watch on its own.

<p align="center">
  <img src="docs/screenshots/source.png" width="180" alt="The top of Home: the switch between Phone and Watch, and what the phone is playing">
  <img src="docs/screenshots/phone-player.png" width="180" alt="The player in Phone mode">
  <img src="docs/screenshots/phone-queue.png" width="180" alt="The queue playing on the phone">
</p>

**On the phone:** see and control what is playing there, and jump to any song of its current queue.

<p align="center">
  <img src="docs/screenshots/home.png" width="180" alt="Home: recently played">
  <img src="docs/screenshots/artists.png" width="180" alt="All the artists">
  <img src="docs/screenshots/albums.png" width="180" alt="All the albums">
  <img src="docs/screenshots/search.png" width="180" alt="Search results: artists and songs">
</p>
<p align="center">
  <img src="docs/screenshots/album.png" width="180" alt="An album: play, shuffle and its songs">
  <img src="docs/screenshots/player.png" width="180" alt="The player in Watch mode, over the blurred cover">
  <img src="docs/screenshots/menu.png" width="180" alt="The player's menu: shuffle on, repeat off">
</p>

**In both modes:** the whole library, search, and the player with its menu.

## What it already does

- Receives the **theme** (accent, including the Material You one; round/pointier corners; text size) and the **server** (URL, user, token+salt; not the password, except for profiles that require it; for Jellyfin, the phone's session token) from the phone. Nothing to type on your wrist.
- Home: what is playing, search (voice or keyboard), the library, and albums listened to recently, most played, newly added and random.
- Library: playlists, favourite songs, artists and all the albums, with the crown to scroll. Albums, playlists and favourites play in order or shuffled.
- Player: blurred cover art, progress ring around the edge, previous/play/next, favourite. Long press on play = stop and clear (as in Resonus). The crown turns the volume, a swipe down shows the cover alone (tap = play/pause, double tap = next, swipe up = back) and a swipe up goes to Home.
- "Altro" in the player: queue, shuffle, repeat, sleep timer, a mix of similar songs, and the song's album and artist.
- All of it works on the phone too, as a remote control. Resonus has to be open there, background included. In this mode the lists and the covers come through the phone, so the watch needs no way of its own to the server; with the phone offline they are its downloads.
- Playback with Media3 in a `MediaSessionService`: system controls, 128 kbps streaming, and no speaker on Wear (it asks for Bluetooth headphones).
- Several addresses for one server (home, outside): with automatic switching on in Resonus, the watch finds by itself the one that answers, whenever the network changes or a request fails.

Without Wi-Fi, Wear OS sends the watch's traffic through the paired phone by itself, so "Orologio" needs nothing special there.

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
