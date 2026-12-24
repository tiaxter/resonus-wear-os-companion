# Maestro flows

They drive the `e2e` build ("Resonus E2E", `com.juananzzz.resonus.e2e`), which carries a made-up music server (`app/src/e2e`). It installs beside the real app and leaves its login alone. No phone, account or network needed.

## Running them

1. Have a watch or a round Wear OS emulator on `adb`, unlocked.
2. Install [Maestro](https://docs.maestro.dev/getting-started/installing-maestro) (it needs Java 17 or later). On its first run it puts two small helper apps of its own on the watch.
3. Then:

```
gradle :app:assembleE2e
adb install -r app/build/outputs/apk/e2e/app-e2e.apk
.maestro/run.sh
```

`run.sh` keeps the watch's screen on while the flows run, on the charger or off it, and puts its settings back at the end, also after a failure or Ctrl-C. If the watch drops off `adb` before that, it prints the command to do it by hand.

One flow: `.maestro/run.sh .maestro/flows/player.yaml`. It finds the watch by itself, also with a phone connected; with two watches, `.maestro/run.sh -s <serial>`.

To clean up: `adb uninstall com.juananzzz.resonus.e2e`.

## The README's screenshots

`.maestro/run.sh .maestro/screenshots.yaml` takes the ones in `docs/screenshots`, in English and with the made-up library, and leaves them in the folder it is run from. They come out square: the ones in the README are cut to the round screen, with the corners transparent. `screenshots-phone.yaml` takes the remote control, with a made-up phone (`FakePhone.kt`). They are not tests, so the full run leaves them out. With Bluetooth headphones connected the player shows a song playing.

`search.png` is taken by hand, as the input is the system's and differs from watch to watch: in the app that `screenshots.yaml` leaves open in English, search for "co", bring "Nina Costa" to the middle, then `adb exec-out screencap -p > search.png`.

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
- `launchApp` takes a `scenario` argument: `full`, `empty`, `denied` or `down`. Without it the app has no server. With a `phone` argument (`playing`), a made-up phone answers in "Telefono"; `FakePhone.kt` says what it can do. `language` (`en`) changes the language, which is Italian without it.
- Texts are the Italian ones (`values-it/strings.xml`): the `e2e` build is in Italian, whatever the watch is set to.
- Text is matched whole and without regard to case: "Album" does not match "Nessun album".
- Bring a row to the middle with `centerElement: true` before tapping it: at the edge of a round screen it is small, or cut.
- Give every `scrollUntilVisible` a `timeout: 60000`: on a real watch one swipe can hang for longer than the 20 seconds Maestro allows.
- A tap can take Maestro 3 to 13 seconds on a watch, and with headphones the song goes on meanwhile.
