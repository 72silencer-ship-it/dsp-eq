# 15-Band DSP Equalizer

This Android app plays an audio file selected by the user and applies a custom
15-band peaking-filter equalizer during playback. Decoding is delegated to the
device's Android media codecs.

This is app-local processing. Stock Android does not allow a regular third-party
app to insert custom DSP into every other app's system audio.

Push the project to GitHub and run the `Build Android APK` workflow. The workflow
runs the unit tests, assembles a debug APK, and uploads an artifact named
`dsp-eq-15band-universal-apk`. The downloaded artifact contains
`dsp-eq-15band-universal.apk`.

The workflow installs Gradle directly, so a Gradle wrapper binary is not
required in the repository.
