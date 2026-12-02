# Place `facefullsdk.aar` here

The Identixia Face SDK for Android ships as a single AAR, `facefullsdk.aar`
(~80 MB). It is not committed to this repository.

Drop it in this folder and the app builds:

```text
libs/facefullsdk.aar
```

The build also accepts the AAR from elsewhere, in this order:

1. `./gradlew :app:assembleDebug -PidentixiaFaceAar=/path/to/facefullsdk.aar`
2. the `IDENTIXIA_FACE_AAR` environment variable
3. `libs/facefullsdk.aar` (this folder)
4. `dist/facefullsdk.aar` of a `Face-LX-Android-SDK` checkout beside this repository

The AAR contains the engine classes and the `arm64-v8a` and `armeabi-v7a`
natives. Contact [Identixia](https://identixia.com) for a copy and for a license
key issued to your Android application id.
