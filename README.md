<div align="center">
<img alt="Identixia" src="https://raw.githubusercontent.com/identixia-IDV/identixia-assets/main/brand/logo.png" width="320"/>
<a href="https://identixia.com"><img src="https://img.shields.io/badge/Website-2456EE?style=for-the-badge&logo=googlechrome&logoColor=white" alt="Website" /></a>
<a href="https://docs.identixia.com"><img src="https://img.shields.io/badge/Docs-2456EE?style=for-the-badge&logo=gitbook&logoColor=white" alt="Docs" /></a>
<a href="https://huggingface.co/Identixia"><img src="https://img.shields.io/badge/HuggingFace-FFD21E?style=for-the-badge&logo=huggingface&logoColor=black" alt="Hugging Face" /></a>
<a href="https://playground.identixia.com/"><img src="https://img.shields.io/badge/Playground-2456EE?style=for-the-badge&logo=cloudplayground&logoColor=white" alt="Playground" /></a>
</div>
<div align="center">

# <img src="https://cdn.simpleicons.org/android/3DDC84" width="32" height="32" alt="" /> Face Recognition and Liveness Detection SDK for Android — Sample App | Identixia

</div>
A **Jetpack Compose** sample app for the **Identixia Face SDK for Android**. It enrols faces, searches them one-to-many, scores passive liveness, reads face attributes, and exercises every remaining entry point the SDK exposes — tracker, frame operations, IP camera and the licensing calls.
Everything runs **on the device**. Face images, templates and scores never leave the phone.
<p>
<img src="https://img.shields.io/badge/On--device-2456EE?style=flat-square" alt="On-device" />
<img src="https://img.shields.io/badge/Jetpack%20Compose-2456EE?style=flat-square" alt="Jetpack Compose" />
<img src="https://img.shields.io/badge/Material%203-2456EE?style=flat-square" alt="Material 3" />
<img src="https://img.shields.io/badge/1%3AN%20identification-2456EE?style=flat-square" alt="1:N identification" />
<img src="https://img.shields.io/badge/Passive%20liveness-2456EE?style=flat-square" alt="Passive liveness" />
<img src="https://img.shields.io/badge/Active%20liveness-2456EE?style=flat-square" alt="Active liveness" />
<img src="https://img.shields.io/badge/KYC%20ready-5A6573?style=flat-square" alt="KYC ready" />
</p>
> For integration guides and the full API reference, see the [Face SDK documentation for Android](https://docs.identixia.com/face-sdk/android). This page covers the sample.
---

## What the app does

| Screen | What it exercises |
| --- | --- |
| **Overview** | Engine state, license capabilities, current thresholds, gallery size |
| **Enrol** | Auto-capture coach → `detect` → liveness gate → `extractTemplate` → duplicate check → save |
| **People** | The on-device gallery: list or card view, search, edit, delete, and each person's saved enrolment report |
| **Import** | Bulk enrolment from selected photos or a folder, with a per-photo result and call report |
| **Identify** | 1:N search, live from the camera or from a photo, with ranked candidates and auto-identify |
| **All candidates** | The whole ranking, with the gap to the next candidate on every row |
| **Passive liveness** | `checkLiveness` with image quality on a still |
| **Active liveness** | `ActiveLivenessSession` — shuffled prompts, reaction times, and the passive gate running underneath |
| **Detect and attributes** | Every `DetectConfig` flag: pose, age, gender, expression, quality, landmarks |
| **Compare two faces** | 1:1 verification — an ID photo against a selfie |
| **Tracker** | Stable ids across frames, naming, lock / unlock / purge, `templateFor`, `match`, `save` / `load` |
| **Frame operations** | `fromBitmap` / `fromJpeg` / `fromPng` / `fromFile`, then `rotate90`, `mirror`, `crop`, `toJpeg` |
| **IP camera** | `openIpCamera` against an MJPEG stream, `grab`, detect |
| **License and engine** | Engine state, licence capabilities, thread count and the last SDK error. Read-only |

Every action ends in a **call report**: which SDK entry points ran, in order, what each returned and how long each took. That is the part worth copying — it is how you tell a slow pipeline from a slow device.
---

## Run it

**You need:** Android Studio, **JDK 17**, and a physical **arm64** phone. The engine is native code; an emulator will not do.

```bash
git clone <this repository>
cd face-recognition-liveness-sdk-android
```

Open the folder in Android Studio and run the `app` configuration, or from a terminal:

```bash
./gradlew :app:installDebug
```

The sample ships with an evaluation license bound to the application id `com.identixia.facefullsdk`. Keep that id while you evaluate and the app activates itself on first launch.

### Using your own application id

A license is tied to one Android application id. To ship your own app:

1. Change `applicationId` in [`app/build.gradle.kts`](app/build.gradle.kts).
2. Run the app and open **Settings → License and engine**.
3. Ask Identixia for a key cut against that application id.
4. Set it in `DemoLicense.KEY`, which the app passes to `FaceSdkConfig` at start-up.
---

## How it is put together

The SDK does the heavy lifting. What is left in this app is the part a customer would
actually write themselves:

```text
app/src/main/java/com/identixia/facesdk/
├── data/
│   ├── FaceStore       enrol / identify / analyse / compare / liveness over the SDK,
│   │                   plus this app's own SQLite persistence
│   ├── GalleryDb       the SQLite store for records and templates
│   ├── LabProbes       the two lab screens: the Frame API, and an IP camera
│   ├── ImageUtils      decode, EXIF, scale, crop
│   └── AppSettings     DataStore, and the policies it turns into
└── ui/                 Compose screens, navigation
```

**`FaceStore` is the file to read.** It is the whole integration: how to build a `FaceImage`
once and run several calls on it, how to keep an in-memory `FaceGallery` in step with your own
database, and where a policy gets applied.

### The SDK persists nothing

`FaceGallery` is an in-memory index. This app fills it from SQLite at start-up and keeps it in
step on every enrol and delete. That split is deliberate: where biometric templates live, how
long they are kept and who can delete them are decisions for whoever operates a deployment,
and a library that quietly created a database of people would be taking them.
A stored template the current model cannot read is skipped rather than coerced — see
`FaceStore.incompatibleRecords`. Treating unknown bytes as a template of the current model
produces similarity scores that mean nothing.

### The engine is one shared resource

The native engine is a single instance, and the SDK serialises every call on one thread. You
do not synchronise anything. For a custom camera analyser there is a non-suspending form:

```kotlin
val faces = FaceDetector.detectBlocking(frame.image, DetectOptions.BOXES_ONLY)
```

### Where the SDK comes from

This app consumes the published Identixia artifacts, exactly as your own app would:

```kotlin
implementation(platform("com.identixia:facesdk-bom:1.3.0"))
implementation("com.identixia:facesdk-ui")
implementation("com.identixia:facesdk-camera")
implementation("com.identixia:facesdk-engine")
```

They resolve from GitHub Packages, which needs a token even for public packages. Put one with
`read:packages` in your **user-level** Gradle properties, never in this repository:

```properties
gpr.user=<your github username>
gpr.key=<a token with read:packages>
```

`mavenLocal()` is listed first in `settings.gradle.kts`, so a locally built SDK wins while you
are working on one. Remove it once you are consuming released versions only.

## Thresholds

The SDK's published operating points, which the app uses as its defaults:

| Constant | Value | Meaning |
| --- | --- | --- |
| `MATCH_THRESHOLD` | `0.80` | Lowest similarity that counts as the same person |
| `LIVENESS_THRESHOLD` | `0.50` | Lowest liveness score that counts as a live face |
| `TEMPLATE_SIZE` | `1040` | Bytes per face template |

Both are adjustable in **Settings**, which shows how far you have moved from the default — the number Identixia's accuracy figures are quoted at.
Passive liveness returns a score and image quality from one Luxand `"Liveness"` attribute pass.
---

## What is stored, and where

| Data | Location |
| --- | --- |
| Face templates | SQLite, app-private storage |
| Enrolment images | JPEG, app-private storage |
| Settings | DataStore, app-private storage |
| Cloud backup | Disabled for this app's data |

**People → delete everyone** removes every template and image. The app requests `CAMERA`, and `INTERNET` only for the IP-camera screen; the system photo picker needs no storage permission.
---

## Build

```bash
./gradlew :app:assembleDebug      # debug APK
./gradlew :app:assembleRelease    # minified release APK
```

To build against a local SDK instead of the published one:

```bash
cd ../../SDKs/Face-LX-Android-SDK && python scripts/prepare.py aar
cd ../../publishers/facesdk-android-publisher && ./gradlew stageArtifacts publishToMavenLocal
cd ../../New_APPs/face-recognition-liveness-sdk-android && ./gradlew :app:assembleDebug
```

For a signed release, put a `keystore.properties` at the repository root:

```properties
storeFile=release.jks
storePassword=…
keyAlias=…
keyPassword=…
```

The SDK's natives must stay unstripped (`keepDebugSymbols` in `app/build.gradle.kts`). Keep
`useLegacyPackaging = false` with AGP 8.5.1+ so the APK/AAB is 16 KB zip-aligned for Android 15.
---

## Licence

The sample code is yours to use as a starting point. The Identixia Face SDK is licensed separately — contact [Identixia](https://identixia.com) for a key for your application id.
