# Side Scroller Sprint for Android

The original jump-over-the-blocks game (the December 3, 2025 version of `index.html`, commit
`ff2eabc`) as a native Kotlin app. It is not a web page in a wrapper: the physics, drawing, sound
and leaderboard are all native code. Works on Android 8.0 and newer.

It is played with the phone upright. An upright screen shows less of the track ahead than the web
game did, so the top speed is lower there: you always get at least 0.72 seconds to see something
coming, the same as on the web.

## The show

There are two buttons. JUMP: a tap is a hop, holding on is a full jump. SLIDE: a tap is a short
slide, holding on stays low, and in mid air it dives to the ground.

The game has six acts. Each has its own scenery, song and things to dodge, and starts at a certain
score:

| Act | From | New |
| --- | --- | --- |
| I: The Midway | 0 | Boxes to hop over, clowns that need a full jump, and from 10 points on blades to slide under |
| II: Hall of Mirrors | 25 | Two boxes at once |
| III: Ghost Train | 50 | Boxes with a clown that pops up late |
| IV: The Strongman | 75 | Nothing but his weights, which roll in fast. 10 tickets for getting past him |
| V: Under the Big Top | 90 | Acrobats to run under, burning rings to jump through |
| VI: The Ringmaster | 125 | Everything, closer and closer together, until you crash |

Getting past something is a point, and a very close call is one more. Golden tickets buy costumes.

## Where things are

| File | What it does |
| --- | --- |
| `GameEngine.kt` | The rules: gravity, jumping, sliding, obstacles, tickets, crashes, score. |
| `Act.kt` | The acts: when they start and what is in them. |
| `Look.kt` | How each act looks, and the costumes with their prices. |
| `GameView.kt` | Draws everything and runs the game once per screen refresh. |
| `Scenery.kt` | Loads the art of an act and adds the glow. |
| `Music.kt` | Plays the soundtrack: one song per screen and per act. |
| `MainActivity.kt` | Menu, costumes, pause, countdown, crash and how-to-play screens. |
| `ShareCard.kt` | The picture that the SHARE button sends. |
| `Leaderboard.kt`, `Account.kt` | Global top 5, and the anonymous ID that owns a stage name on it. |
| `Unsent.kt` | Keeps scores made without internet until they can be sent. |

They are in `app/src/main/java/com/beardedgoat/sidescrollersprint/`. To change the difficulty,
edit the numbers at the bottom of `GameEngine.kt` and those in `Act.kt`.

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

## The leaderboard

It is a Firebase database. `firebase/database.rules.json` has its safety rules: anyone may read the
scores, but a name belongs to the first phone that saves a score under it, and nobody can lower or
delete scores or save impossible ones. A name has only capitals, digits and a few signs, so that
nobody can pass for another player with letters that look the same; the app takes the accents off and
leaves out the rest. The game's list is called `carnival`. The list `scores` holds those of the older
web games, which counted differently; they are kept, but nobody can change them. To put the rules to
work, in the
[Firebase console](https://console.firebase.google.com):

1. **Authentication**: press **Get started**, then turn on **Anonymous** under **Sign-in method**. Players never see a sign-in screen.
2. **Realtime Database > Rules**: paste the file's contents and press **Publish**.

Do it in that order, and repeat the second step whenever the file changes. Apps older than 3.0.1
still show the old list and can no longer save to it.

To test the rules after a change, on a practice copy of Firebase (needs Node and Java):

    cd firebase
    npx firebase-tools@14 emulators:exec --project demo-goat --only auth,database "node test-rules.js"

The score itself still comes from the phone, so the rules can't tell a cheater's 200 from a real one.

## The music

The songs are private and this project is public, so they aren't here and Git ignores their folder.
The app works without them, just without music. That includes the APK that GitHub builds.

To build the app with music, put MP3s in `app/src/main/assets/music/`. The start of each file name
says where the song plays:

- `menu-….mp3`: the menu, over and over.
- `act1-….mp3` to `act6-….mp3`: that act. With several for one act, each run plays a different one.
  An act without a song lets the one before carry on.
- `crash-….mp3`: the crash screen, once.
- `record-….mp3`: the crash screen after a new high score, once.
- `pause-….mp3`: the pause screen. The run's song waits and then carries on.
- `about-….mp3`: How to Play.

One song can have two places: `act6_record-….mp3` plays in the last act and after a high score.

Songs that repeat need one more step, or there is a tiny hiccup at every repeat. Cut the song so
that its end leads into its start, then run this (it needs `ffmpeg`):

    python3 tools/make-loop.py my-loop.wav app/src/main/assets/music/act1-my-song.mp3

## The art

`art/carnival.js` draws every picture: the goat and its costumes, the obstacles, and the sky and the
fairground of every act.
To change how something looks, edit that file, run it, and save the pictures as `.webp` in
`app/src/main/res/drawable-nodpi/`. The older neon pictures, made with Google Flow, are in
`art/flow/` at the top of the project.

## Credits

Rye font by Sorkin Type: SIL Open Font License, see `licenses/Rye-OFL.txt`.
