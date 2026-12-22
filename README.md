# Resonus Wear

Companion Wear OS per [Resonus](https://github.com/juananzzz/resonus), nello stile del design system "Resonus for Wear OS".

**Stato:** scheletro (0.1.0). Funziona in modalità **autonoma**: l'orologio riproduce dal server Navidrome/Subsonic da solo. La modalità **telecomando** (controllare il telefono) è il prossimo passo: il selettore è già al suo posto, attenuato.

## Cosa fa già

- Riceve dal telefono **tema** (accento, anche quello Material You; angoli round/pointier; dimensione del testo) e **server** (URL, utente, token+salt: la password no, salvo i profili che la richiedono). Niente da digitare sul polso.
- Libreria: album più recenti → album → brani, con la corona per scorrere.
- Player: copertina sfocata, anello di avanzamento sul bordo, precedente/play/successivo. Long press su play = ferma e svuota (come Resonus).
- Riproduzione con Media3 in un `MediaSessionService`: controlli di sistema, stream a 128 kbps, e su Wear niente altoparlante (chiede le cuffie Bluetooth).

## Come si sincronizza

```
Resonus (telefono)                         Resonus Wear (orologio)
src/lib/wearSync.ts  ── subscribe ──►  modules/wear-sync (Expo)
                                        │ DataClient.putDataItem
                                        ▼
                         /resonus/theme   /resonus/server   (Wearable Data Layer)
                                        │
                     PhoneSyncService.onDataChanged  +  PhoneSync.pull() all'avvio
                                        ▼
                         SettingsStore (StateFlow) → ResonusWearTheme / SubsonicClient
```

Sono DataItem, non messaggi: il sistema li conserva e li consegna quando l'orologio si ricollega. Il contratto (path e chiavi) è in `sync/SyncProtocol.kt` qui e in `WearSyncModule.kt` sul telefono.

## Il vincolo importante: stessa firma

Il Data Layer collega solo le due metà della **stessa app**: stesso `applicationId` (`com.juananzzz.resonus`, già impostato) e **stessa chiave di firma**. Quindi:

1. Applica `resonus-wear-sync.patch` a un tuo fork di Resonus (`git am resonus-wear-sync.patch`) e compilalo tu.
2. Firma telefono e orologio con la stessa chiave. In debug non basta compilarli sulla stessa macchina: Resonus usa il `debug.keystore` del template Expo (`android/app/debug.keystore`), l'orologio quello di Android Studio (`~/.android/debug.keystore`). Per l'orologio passa la chiave con `RESONUS_KEYSTORE`, `RESONUS_KEYSTORE_PASSWORD`, `RESONUS_KEY_ALIAS`, `RESONUS_KEY_PASSWORD`.
3. L'APK di Resonus scaricato da GitHub è firmato dall'autore: con quello la sincronizzazione non si vede. In alternativa si può proporre la patch all'autore, così firmerebbe lui entrambe le app.

Senza il telefono l'app funziona lo stesso, ma resta sulla schermata "Apri Resonus sul telefono" finché non riceve un server.

## Compilare

- **Android Studio** (consigliato): apri la cartella. Se manca il Gradle wrapper, `gradle wrapper --gradle-version 8.14.3` una volta.
- **GitHub Actions**: `.github/workflows/build.yml` produce l'APK di debug a ogni push. È firmato con una chiave casuale del runner, quindi va bene per provare la UI, non la sincronizzazione.
  Per avere anche un APK di release firmato con la tua chiave, aggiungi questi secret al repository (Settings → Secrets and variables → Actions): `ANDROID_KEYSTORE_BASE64` (il keystore in base64: `base64 -w0 mio.keystore`), `ANDROID_KEYSTORE_PASSWORD`, `ANDROID_KEY_ALIAS`, `ANDROID_KEY_PASSWORD`. Sono gli stessi nomi usati dal workflow "Test APK" di Resonus: con gli stessi valori nel tuo fork, telefono e orologio escono firmati con la stessa chiave.
- Installazione sull'orologio: debug wireless (`adb connect <ip>:<porta>`, poi `adb install`).

Versioni: AGP 8.13, Kotlin 2.2.20, Wear Compose Material3 1.5.0, Media3 1.8.0, play-services-wearable 19.0.0, minSdk 30.

## Struttura

```
app/src/main/java/com/juananzzz/resonus/wear/
  ResonusWearApp.kt        Application: SettingsStore + pull iniziale
  MainActivity.kt
  sync/                    SyncProtocol, PhoneSync(+Service), SettingsStore, modelli
  theme/                   Tokens (dal design system), Theme, icone Phosphor
  data/Subsonic.kt         getAlbumList2, getAlbum, stream, getCoverArt
  playback/                PlaybackService (Media3), PlayerConnection (MediaController)
  ui/                      Navigation, Screens, Components
```

## Prossimi passi

1. **Telecomando del telefono**: `MessageClient` per i comandi (play, skip, preferito) e un DataItem `/resonus/now` per lo stato. Lato telefono servono nel modulo `wear-sync` un listener e un ponte verso il player di Resonus. `PlayerConnection` è già l'interfaccia da affiancare.
2. Preferiti (cuore) e volume nella riga secondaria del player.
3. Download per l'ascolto offline.
4. Tile e complicazione con l'icona monocromatica.
5. Più URL del server: cambio automatico tra LAN e Tailscale, come fa Resonus.
6. Stringhe in `strings.xml` e traduzioni (ora sono in italiano nel codice).

Icone: Phosphor (MIT), stesso sottoinsieme di Resonus. Licenza del progetto: GPL-3.0, come Resonus.
