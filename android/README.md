# Side Scroller Sprint for Android

The original jump-over-the-blocks game (the December 3, 2025 version of `index.html`, commit
`ff2eabc`) as a native Kotlin app. It is not a web page in a wrapper: the physics, drawing, sound
and leaderboard are all native code. Works on Android 8.0 and newer.

It is played with the phone upright. An upright screen shows less of the track ahead than the web
game did, so the top speed is lower there: you always get at least 0.72 seconds to see a block
coming, the same as on the web.

## Where things are

| File | What it does |
| --- | --- |
| `GameEngine.kt` | The rules: gravity, jumping, blocks, crashes, score. Same numbers as the web game, apart from the top speed. |
| `GameView.kt` | Draws everything and runs the game once per screen refresh. |
| `Scenery.kt` | Loads the art and adds the glow around the goat and the boxes. |
| `Leaderboard.kt` | Global top 5, in the same Firebase database the web game used. |
| `Music.kt` | Plays the soundtrack: one song per screen, and a different one each run. |
| `MainActivity.kt` | Menu, pause, countdown, crash and how-to-play screens. |

They are in `app/src/main/java/com/beardedgoat/sidescrollersprint/`. To change the difficulty,
edit the numbers at the bottom of `GameEngine.kt`.

## Building

Open this folder in Android Studio, or run:

    ./gradlew testDebugUnitTest assembleRelease

The APK ends up in `app/build/outputs/apk/release/`. GitHub also builds one for every change: open
the **Actions** tab, pick the latest **Build Android APK** run, and download it from the bottom.

## Signing

Android only installs an update if it is signed with the same key as the installed app. Put your
`sidescrollersprint-release.jks` and `keystore.properties` in this folder before building. Git
ignores both; never commit them. Without them the build uses a throwaway key.

To have GitHub sign its builds too, add two repository secrets (Settings > Secrets and variables >
Actions):

- `SIGNING_KEY_BASE64`: the output of `base64 -w0 sidescrollersprint-release.jks`
- `SIGNING_KEY_PASSWORD`: the `storePassword` from `keystore.properties`

For every update you hand out, raise `versionCode` in `app/build.gradle.kts`.

## The music

The songs are private and this project is public, so they aren't here and Git ignores their folder.
The app works without them, just without music. That includes the APK that GitHub builds.

To build the app with music, put MP3s in `app/src/main/assets/music/`. The start of each file name
says where the song plays:

- `menu-….mp3`: the menu, over and over.
- `run-….mp3`: the runs, a different one each time. Add as many as you like.
- `crash-….mp3`: the crash screen, once.
- `record-….mp3`: the crash screen after a new high score, once.
- `pause-….mp3`: the pause screen. The run's song waits and then carries on.
- `about-….mp3`: How to Play.

Songs that repeat need one more step, or there is a tiny hiccup at every repeat. Cut the song so
that its end leads into its start, then run this (it needs `ffmpeg`):

    python3 tools/make-loop.py my-loop.wav app/src/main/assets/music/run-my-song.mp3

## The art

`art/carnival.js` draws every picture: the goat, the clowns, the moon, the fairground and the sign.
To change how something looks, edit that file, run it, and save the pictures as `.webp` in
`app/src/main/res/drawable-nodpi/`. The older neon pictures, made with Google Flow, are in
`art/flow/` at the top of the project.

## Credits

Rye font by Sorkin Type: SIL Open Font License, see `licenses/Rye-OFL.txt`.
