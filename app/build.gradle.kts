import java.util.Properties

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.android)
    alias(libs.plugins.kotlin.compose)
}

val keystoreProperties = Properties()
val keystorePropertiesFile = rootProject.file("keystore.properties")
if (keystorePropertiesFile.exists()) {
    keystorePropertiesFile.inputStream().use { keystoreProperties.load(it) }
}

android {
    namespace = "com.identixia.facesdk"
    compileSdk = 34

    defaultConfig {
        // The bundled evaluation license is issued for this application id. Keep it while you
        // evaluate; request a key for your own id before you ship.
        applicationId = "com.identixia.facefullsdk"
        minSdk = 24
        targetSdk = 34
        versionCode = 1
        versionName = "1.0.0"

        ndk {
            abiFilters += listOf("arm64-v8a", "armeabi-v7a")
        }
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }

    signingConfigs {
        create("release") {
            if (keystorePropertiesFile.exists()) {
                storeFile = rootProject.file(keystoreProperties.getProperty("storeFile"))
                storePassword = keystoreProperties.getProperty("storePassword")
                keyAlias = keystoreProperties.getProperty("keyAlias")
                keyPassword = keystoreProperties.getProperty("keyPassword")
            }
        }
    }

    buildTypes {
        debug {
            isMinifyEnabled = false
        }
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro",
            )
            if (keystorePropertiesFile.exists()) {
                signingConfig = signingConfigs.getByName("release")
            }
        }
    }

    packaging {
        jniLibs {
            // Uncompressed + AGP 8.5.1+ → 16 KB zip alignment for Android 15 page-size devices.
            // keepDebugSymbols stops the stripper from breaking the engine's dlopen chain.
            useLegacyPackaging = false
            keepDebugSymbols += listOf(
                "**/libFaceRecognitionSDK.so",
                "**/libIxFaceCore.so",
                "**/libFaceDetect.so",
                "**/libFaceEngineTFLitC.so",
                "**/libIdentixiaSecure.so",
            )
        }
        resources {
            excludes += "/META-INF/{AL2.0,LGPL2.1}"
        }
    }

    buildFeatures {
        compose = true
        buildConfig = true
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    kotlinOptions {
        jvmTarget = "17"
    }
}

dependencies {
    // The Identixia Face SDK. The BOM fixes one tested set of module versions, so the
    // modules can never be mixed across releases — which matters because a template
    // written by one engine build is not necessarily readable by another.
    implementation(platform(libs.identixia.facesdk.bom))
    implementation(libs.identixia.facesdk.ui)
    implementation(libs.identixia.facesdk.camera)
    implementation(libs.identixia.facesdk.engine)

    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.exifinterface)
    implementation(libs.androidx.lifecycle.runtime.ktx)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.lifecycle.viewmodel.compose)
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.navigation.compose)
    implementation(libs.androidx.datastore.preferences)
    implementation(libs.kotlinx.coroutines.android)

    // facesdk-ui exports Compose UI and Material 3. The icon set and the animation
    // helpers are its own implementation detail, so a screen in this app that draws an
    // icon declares them here rather than leaning on the library's classpath.
    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.compose.ui.tooling.preview)
    implementation(libs.androidx.compose.material.icons.extended)
    implementation(libs.androidx.compose.animation)

    implementation(libs.coil.compose)

    debugImplementation(libs.androidx.compose.ui.tooling)

    testImplementation(libs.junit)
    androidTestImplementation(libs.androidx.junit)
}
