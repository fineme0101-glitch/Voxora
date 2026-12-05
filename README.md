# Voxora Studio — Android starter (V1)

This is a starter native Android project for the Voxora Studio recording prototype.

## Current V1 scope
- Select an instrumental using Android's document picker.
- Record microphone input to a separate raw vocal track.
- Play the instrumental while microphone capture runs.
- Stop recording when the user presses Stop or the instrumental finishes.
- Save a WAV copy of the raw vocal in the app's private external files directory.
- Preview the raw vocal.

## Important limitations
This is a **first prototype**, not the finished studio app.

- Playback/record start is not sample-accurate synchronized. Proper low-latency synchronization should be implemented in a later Oboe/AAudio native engine phase.
- No EQ, reverb, compression, pitch correction, AI processing, mixing, camera recording or MP4 export is implemented yet.
- The recording is mono 44.1 kHz PCM WAV.
- Recordings are stored under the app-specific `Android/data/.../files/Recordings` directory and are removed if the app is uninstalled.
- Test on a real Android phone with headphones. Do not use this prototype for final music production.

## Build with GitHub Actions
1. Create a new GitHub repository named `voxora-studio`.
2. Upload the contents of this folder to the repository root.
3. Ensure the default branch is `main`.
4. Open **Actions** and run **Build Voxora Studio APK**, or push a commit to `main`.
5. Download the `voxora-studio-debug-apk` artifact from the completed workflow run.

## Build configuration
- Android Gradle Plugin: 8.13.2
- Gradle: 8.13
- Kotlin Android plugin: 2.2.21
- Compile SDK: 36
- Target SDK: 35
- Minimum SDK: 26
- JDK: 17

The workflow builds a debug APK only. A signed release APK/AAB requires a keystore and GitHub Actions secrets, which should be configured separately after the prototype works.

## Package
`com.voxora.studio`
