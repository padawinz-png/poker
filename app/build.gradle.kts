plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.plugin.compose")
}

// The release workflow passes its run number, so every published build is newer than the last.
val buildNumber = providers.environmentVariable("VERSION_CODE").orNull?.toInt() ?: 1
val commit = providers.environmentVariable("GITHUB_SHA").orNull?.take(7) ?: "local"

android {
    namespace = "app.pokertrainer"
    compileSdk {
        version = release(37) { minorApiLevel = 1 }
    }

    defaultConfig {
        applicationId = "app.pokertrainer"
        minSdk = 26
        targetSdk = 36
        versionCode = buildNumber
        versionName = "0.1.$buildNumber"
        buildConfigField("String", "COMMIT", "\"$commit\"")
        buildConfigField("String", "REPO", "\"padawinz-png/poker\"")
    }

    // Android only installs an update signed with the same key as the installed app, so every
    // build uses this one. It is public and only good for test builds: see README.md.
    signingConfigs {
        create("testing") {
            storeFile = file("signing/testing.keystore")
            storePassword = "android"
            keyAlias = "testing"
            keyPassword = "android"
        }
    }

    buildTypes {
        debug { signingConfig = signingConfigs["testing"] }
        release {
            signingConfig = signingConfigs["testing"]
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"))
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

    testOptions.unitTests.isIncludeAndroidResources = true
}

dependencies {
    val composeBom = platform("androidx.compose:compose-bom:2026.12.00")
    implementation(composeBom)
    implementation("androidx.compose.material3:material3")
    implementation("androidx.activity:activity-compose:1.13.1")
    implementation("androidx.core:core-ktx:1.20.0")

    testImplementation(composeBom)
    testImplementation("junit:junit:4.13.2")
    testImplementation("org.robolectric:robolectric:4.18.1")
    testImplementation("androidx.compose.ui:ui-test-junit4")
    debugImplementation(composeBom)
    debugImplementation("androidx.compose.ui:ui-test-manifest")
}
