plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
}

// Each commit on main is a new version: versionCode is the number of commits, so every build
// installs as an update over the previous one, and Ottostore can tell which release is newer.
val commitCount: Int = runCatching {
    providers.exec { commandLine("git", "rev-list", "--count", "HEAD") }
        .standardOutput.asText.get().trim().toInt()
}.getOrDefault(1)

android {
    namespace = "app.shiori"
    compileSdk = 35

    defaultConfig {
        applicationId = "app.shiori"
        minSdk = 26
        targetSdk = 35
        versionCode = commitCount
        versionName = "0.3.$commitCount"
    }

    signingConfigs {
        // A fixed key for test builds, so a new build installs over the old one
        // without uninstalling. It is not a secret and must not be used for a store release.
        create("shared") {
            storeFile = file("shiori-debug.jks")
            storePassword = "shioridebug"
            keyAlias = "shiori"
            keyPassword = "shioridebug"
        }
    }

    buildTypes {
        // The PDF engine (pdfium) ships native code for each kind of processor. Phones are ARM;
        // x86_64 is only for the emulator on a PC, so the phone build leaves it out unless
        // asked with -PwithEmulator.
        debug {
            signingConfig = signingConfigs.getByName("shared")
            ndk { abiFilters += listOf("arm64-v8a", "armeabi-v7a", "x86_64") }
        }
        release {
            ndk {
                abiFilters += listOf("arm64-v8a", "armeabi-v7a")
                if (project.hasProperty("withEmulator")) abiFilters += "x86_64"
            }
            isMinifyEnabled = true
            isShrinkResources = true
            signingConfig = signingConfigs.getByName("shared")
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions {
        jvmTarget = "17"
    }
    buildFeatures {
        compose = true
        buildConfig = true
    }
}

dependencies {
    val composeBom = platform("androidx.compose:compose-bom:2024.12.01")
    implementation(composeBom)
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.foundation:foundation")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.activity:activity-compose:1.9.3")
    implementation("androidx.core:core-ktx:1.15.0")
    implementation("androidx.lifecycle:lifecycle-runtime-compose:2.8.7")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.9.0")
    implementation("org.nanohttpd:nanohttpd:2.3.1")
    // PDF pages with their text, so a reader can select and highlight words.
    // 1.0.32 is the newest release built with Kotlin 2.0, like this app.
    implementation("io.legere:pdfiumandroid:1.0.32")
    // Reads the XHTML chapters inside EPUB books.
    implementation("org.jsoup:jsoup:1.18.3")
    debugImplementation("androidx.compose.ui:ui-tooling")
}
