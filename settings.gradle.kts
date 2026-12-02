pluginManagement {
    repositories {
        google()
        mavenCentral()
        gradlePluginPortal()
    }
}

dependencyResolutionManagement {
    repositoriesMode.set(RepositoriesMode.PREFER_SETTINGS)
    repositories {
        // The Identixia Face SDK. mavenLocal first so a locally published build can be
        // tried before it is tagged; remove it once you are consuming released versions.
        mavenLocal()
        maven {
            name = "IdentixiaPackages"
            url = uri(
                providers.gradleProperty("identixia.packages.url")
                    .getOrElse("https://maven.pkg.github.com/identixia-IDV/facesdk-android")
            )
            credentials {
                // Each developer puts their own read:packages token in
                // ~/.gradle/gradle.properties. GitHub Packages requires one even for
                // public packages, so this is not optional.
                username = providers.gradleProperty("gpr.user").orNull
                password = providers.gradleProperty("gpr.key").orNull
            }
        }
        google()
        mavenCentral()
    }
}

rootProject.name = "face-recognition-liveness-sdk-android"

include(":app")
