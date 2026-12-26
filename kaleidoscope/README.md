# Kaleidoscope

A toy for Android. Snowflakes, stained glass, flowers or your own photos float around in a liquid, seen
through impossible mirrors.

- **Turn, tilt or shake** the phone to move the pieces and what the mirrors look at.
- **Blow** on the microphone to send them flying.
- **Play music** near it, and the pieces, trails and colors follow the beat.
- **Tap** for other mirrors, **drag** to stir. The buttons change the pieces, pick photos, turn the
  microphone off, or let the app change scenes by itself.

Sound is analyzed as it comes in and never stored. The app has no internet permission.

## Build

This is a Gradle build of its own, separate from the website in the parent directory. It needs JDK 17 or later
and the Android SDK.

    ./gradlew :androidApp:installRelease
    ./gradlew :shared:testAndroidHostTest

Release builds are signed with the debug key that is checked in, so that builds from different machines install
over each other. Use a private key before publishing the app anywhere.

## Code

`shared` is Kotlin Multiplatform, and everything in it is in `commonMain`: the movement of the pieces (`Chamber`),
the sound analysis (`AudioAnalyzer`), the shaders and the renderer. The renderer draws through `Gpu`, a small
interface that maps directly to OpenGL ES 3 and WebGL 2. `androidApp` has the implementation for OpenGL ES, the
sensors and the controls in Compose.

To add mirrors, add an entry to `Mirrors` and a function to `fold()` in `Shaders`. To add a set of pieces, add
an entry to `Theme`.

Things to tune on a real phone: `BLOW_RMS` in `Audio.kt` is how loud blowing has to be, and `SINK_SPEED` and
`GUST_SPEED` in `Chamber.kt` are how fast the pieces move.
