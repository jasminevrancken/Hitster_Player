# Hitster Deluxe Player Edition

An Android companion app for the **Hitster** music card game (edition *Battle of the Generations*).
Scan a Hitster card and the song plays in **Spotify**, **Deezer** or **TIDAL**, while a full-screen cover hides the
title so nobody can peek. On top of the original game it adds three new game modes, plus printable
sheets to play them with.

> This is a personal fan project. It is not affiliated with, endorsed by or connected to Jumbo or the
> official Hitster game. You need your own copy of the Hitster cards and your own Spotify, Deezer or TIDAL account.

## Game modes

| | Game | What it is |
|---|---|---|
| 💿 | **Original** | Scan a card, listen, and place it in your timeline by release year. |
| 🪩 | **Bingo** | Spin the disco ball for a challenge (song, year, artist, decade or era), then scan a card. |
| 🧳 | **Bingo on the Go** | Bingo without cards: the app picks a random song. |
| 🧵 | **Common Thread** | Five songs share one hidden theme. Guess it early for more points (10 / 5 / 3 / 2 / 1). |

Every game has an optional countdown timer (default 1 minute). When time is up, the phone buzzes and the
music stops. Tap the cover at any time to stop the music and return to the app.

## Installation

### 1. Install the app
1. Download `HitsterPlayer.apk` from the [Releases](../../releases) page on your Android phone
   (Android 8.0 or newer).
2. Open the file. If Android asks, allow your browser or file manager to **install unknown apps**.
3. Tap **Install**.

### 2. First start
1. Open **Hitster Player**.
2. Tap the message on the home screen to allow the **cover screen**, and switch on
   **Display over other apps** for Hitster Player. This is needed only once.
3. Allow the camera when you first scan a card, and notifications if asked (used to keep the cover running).

### 3. Choose your music service
1. Tap the **gear** (top right on the home screen).
2. Pick **Spotify**, **Deezer** or **TIDAL**.
3. Make sure that app is installed on the phone and that you are logged in. A Premium account works best:
   free accounts may play ads or shuffle instead of playing the exact song.

### 4. Print the sheets (optional)
The `print/` folder has ready-to-print PDFs. Print at **Actual size (100%)**, cut along the dashed lines
and laminate them, so you can use whiteboard markers again and again.

| File | What | Per A4 |
|---|---|---|
| `HitsterRules_4perA4.pdf` | Rules for every game | 4 |
| `HitsterBingo_6perA4.pdf` / `_4perA4.pdf` | 24 different bingo sheets | 6 or 4 |
| `CommonThread_6perA4.pdf` / `_4perA4.pdf` | Score sheets for 10 themes | 6 or 4 |

`make_bingo.py` and `make_commonthread.py` rebuild the sheets (Python with `reportlab`; run them from the
`print/` folder).

## Repository layout

```
app/        Android app (Java, Gradle)
database/   Card database and the script that builds it
print/      Printable rules, bingo sheets and score sheets, plus the scripts that make them
```

## Build the app yourself

You need JDK 17 or newer and the Android SDK (platform 36).

1. Create `app/local.properties` with the line `sdk.dir=/path/to/android-sdk`.
2. In the `app/` folder run:
   ```
   ./gradlew assembleRelease
   ```
3. The APK is in `app/app/build/outputs/apk/release/app-release.apk`.

Without a key the release APK is unsigned. To sign it, create your own keystore and add
`app/keystore.properties` (this file and the keystore are ignored by git, so they never end up on GitHub):

```
storeFile=keystore/my.keystore
storePassword=...
keyAlias=...
keyPassword=...
```

A new version only installs over an old one when both are signed with the **same key**, so keep it safe.

## Card database

`database/hitster_aaaa0063.json` (and `.csv`) maps every QR code of the edition to its song: artist, title,
release year, and Spotify, Deezer and TIDAL links. It is built by `database/build_hitster_db.py`:

- the card list comes from the public Hitster game data,
- songs are matched on Deezer, and release years are checked against the earliest release
  (Spotify, Deezer and MusicBrainz),
- `overrides.json` holds hand corrections: `"00123"` = Deezer track id, `"t00123"` = TIDAL id,
  `"y00123"` = release year.

TIDAL links need your own TIDAL developer keys, set as environment variables `TIDAL_CLIENT_ID` and
`TIDAL_CLIENT_SECRET` before running the script. Never commit these keys.
`lookup_cache.json` keeps earlier lookups (including the TIDAL ids), so
running the script again without TIDAL keys keeps the existing TIDAL links. 414 of the 420 songs are on TIDAL
(Belgian catalogue); in Common Thread and Bingo on the Go, the app only picks songs your music service has.

`database/hitster_flmp0001.json` holds one extra bonus card (*I Like The Way This Is Going* by Eels), used as
the example card on the rules sheet. You can scan it in Original and Bingo, it can come up in Bingo on the
Go, and it is never used for Common Thread themes.

After changing the database, copy the JSON to `app/app/src/main/assets/` and rebuild the app.

## Fonts

The app and sheets use Inter, Space Grotesk and Tilt Neon, all under the SIL Open Font License
(license texts next to the fonts in `app/app/src/main/assets/fonts/`).

## Credits

This project is my idea, but it is not my own work. I came up with the concept, the game modes and the
rules, and tested and shaped everything along the way. The implementation was done by **Claude**,
Anthropic's AI assistant: the Android app, the card database and its script, and the printable rules,
bingo and score sheets were all written by Claude, based on my ideas and feedback.
