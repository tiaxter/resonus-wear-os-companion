# Maestro flows

They drive the `e2e` build ("Resonus E2E", `com.juananzzz.resonus.e2e`), which carries a made-up music server (`app/src/e2e`). It installs beside the real app and leaves its login alone. No phone, account or network needed.

## Running them

1. Have a watch or a round Wear OS emulator on `adb`, unlocked, with the screen kept on (`adb shell svc power stayon true`).
2. Install [Maestro](https://docs.maestro.dev/getting-started/installing-maestro) (it needs Java 17 or later). On its first run it puts two small helper apps of its own on the watch.
3. Then:

```
gradle :app:assembleE2e
adb install -r app/build/outputs/apk/e2e/app-e2e.apk
maestro test .maestro
```

One flow: `maestro test .maestro/flows/player.yaml`. With more than one device: `maestro --device <serial> test .maestro`.

To clean up: `adb uninstall com.juananzzz.resonus.e2e`.

## What there is

| Flow | Covers |
| --- | --- |
| `setup` | No server yet: the watch says to open the phone |
| `home` | The shelves, "Mostra tutti", opening an album, going back |
| `library` | Playlists, favourites, artists, albums |
| `song-lists` | Playing from a chosen song, or shuffled |
| `player` | Next, previous, swipe up to Home, long press to stop |
| `cover` | The cover alone: swipe down, double tap, swipe up |
| `favourites` | The heart, and the list it fills |
| `menu-modes` | "Altro": shuffle, repeat, sleep timer |
| `menu-links` | "Altro": to the album, to the artist |
| `queue` | Jumping in the queue, starting a radio |
| `search` | Opening the system's input and leaving it |
| `phone-source` | "Telefono" with no phone answering, remembered after a restart |
| `empty-server`, `server-errors` | What the screens say with nothing, or nothing good, from the server |
| `play-pause` | Play and pause. Only with Bluetooth headphones connected, as the app does not play from the watch's speaker: left out of the full run, start it by name |

Not covered: search results (the input is the system's and differs from watch to watch), the crown, the sync with the phone, and controlling a phone that answers.

## Writing more

- Start from `subflows/open.yaml` (Home) or `subflows/play-aurora.yaml` (the player). The library to expect is in `FakeSubsonic.kt`.
- `launchApp` takes a `scenario` argument: `full`, `empty`, `denied` or `down`. Without it the app has no server.
- Text is matched whole and without regard to case: "Album" does not match "Nessun album".
- Bring a row to the middle with `centerElement: true` before tapping it: at the edge of a round screen it is small, or cut.
