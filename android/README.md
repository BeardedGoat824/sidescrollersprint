# Side Scroller Sprint for Android

The original jump-over-the-blocks game (the December 3, 2025 version of `index.html`, commit
`ff2eabc`) as a native Kotlin app. It is not a web page in a wrapper: the physics, drawing, sound
and leaderboard are all native code. Works on Android 8.0 and newer.

## Where things are

| File | What it does |
| --- | --- |
| `GameEngine.kt` | The rules: gravity, jumping, blocks, crashes, score. Same numbers as the web game. |
| `GameView.kt` | Draws everything and runs the game once per screen refresh. |
| `Leaderboard.kt` | Global top 5, in the same Firebase database the web game used. |
| `MainActivity.kt` | Menu, pause, crash and about screens. |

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

## Credits

Orbitron font: SIL Open Font License, see `licenses/Orbitron-OFL.txt`.
