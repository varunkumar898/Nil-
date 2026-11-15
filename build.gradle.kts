// Top‑level build script for the TV Browser project
plugins {
    // The Android application plugin is applied in the app module
    // Use the version catalog for dependency versions
    id("com.android.application") version "8.5.0" apply false
    id("org.jetbrains.kotlin.android") version "2.0.0" apply false
    id("com.google.dagger.hilt.android") version "2.51" apply false
}

// Version catalog – centralises library versions
dependencyResolutionManagement {
    versionCatalogs {
        create("libs") {
            version("compose", "2024.09.00")
            version("composeMaterial3", "2024.09.00")
            version("hilt", "2.51")
            version("coroutines", "1.8.0")
            version("room", "2.6.1")
            version("okhttp", "4.12.0")
            version("androidxCore", "1.13.1")
            version("androidxLifecycle", "2.8.2")
            version("androidxActivity", "1.9.0")
            version("androidxNavigation", "2.8.0")
        }
    }
}

// Enable the Gradle build cache for faster iteration
buildCache {
    local {
        directory = layout.projectDirectory.dir(".gradle/build-cache")
        removeUnusedEntriesAfterDays = 30
    }
}
