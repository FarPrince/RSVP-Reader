plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
    id("com.google.devtools.ksp")
}

android {
    namespace = "io.github.farprince.rsvpreader"
    compileSdk = 36

    defaultConfig {
        applicationId = "io.github.farprince.rsvpreader"
        minSdk = 26
        targetSdk = 36
        versionCode = 15
        versionName = "0.1.11"
    }

    buildFeatures {
        compose = true
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_21
        targetCompatibility = JavaVersion.VERSION_21
    }

    kotlinOptions {
        jvmTarget = "21"
    }

    // Committed debug keystore (Android's standard "android"/"androiddebugkey"
    // credentials, not a secret) so every machine signs debug APKs with the same
    // key -- otherwise a rebuilt box's fresh ~/.android/debug.keystore makes the
    // next release's APK refuse to install over the previous one. This is the
    // key v0.1.8 shipped with (SHA-256 D9:60:2B:91...).
    signingConfigs {
        getByName("debug") {
            storeFile = file("debug.keystore")
            storePassword = "android"
            keyAlias = "androiddebugkey"
            keyPassword = "android"
        }
    }

    buildTypes {
        debug {
            signingConfig = signingConfigs.getByName("debug")
        }
        release {
            isMinifyEnabled = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
        }
    }

    packaging {
        resources.excludes += "/META-INF/{AL2.0,LGPL2.1}"
    }
}

dependencies {
    // Pure-Kotlin RSVP engine, chunking/timing/settings/extraction logic (unit tested standalone).
    implementation("io.github.farprince.rsvpreader:engine")

    implementation("androidx.core:core-ktx:1.15.0")
    implementation("androidx.core:core-splashscreen:1.0.1")
    implementation("androidx.activity:activity-compose:1.13.0")
    implementation("androidx.lifecycle:lifecycle-runtime-ktx:2.10.0")
    implementation("androidx.lifecycle:lifecycle-runtime-compose:2.10.0")
    implementation("androidx.lifecycle:lifecycle-viewmodel-compose:2.10.0")
    // NavHost's predictive-back gesture support (a live, gesture-progress-driven pop
    // transition via compose-animation's SeekableTransitionState) has shipped since
    // 2.8.0 -- MainActivity's popEnterTransition/popExitTransition below already drive
    // it. 2.10+ additionally splits out predictivePopEnterTransition/
    // predictivePopExitTransition so the gesture can use a different transition from a
    // button-triggered back, but that line forces lifecycle 2.11.0, which needs
    // compileSdk 37 / AGP 9.1+ -- too big a toolchain jump for this pass. Staying on
    // 2.9.x keeps the gesture support while sharing one set of pop transitions.
    implementation("androidx.navigation:navigation-compose:2.9.8")

    // Pinned below the newest BOM (2026.09.00) because androidx.compose.ui/foundation
    // 1.12.0+ also require compileSdk 37 / AGP 9.1+; 2026.06.01 is the newest release
    // that still compiles against this project's compileSdk 36 / AGP 8.11.2.
    val composeBom = platform("androidx.compose:compose-bom:2026.06.01")
    implementation(composeBom)
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.ui:ui-graphics")
    implementation("androidx.compose.ui:ui-tooling-preview")
    implementation("androidx.compose.material:material-icons-extended")
    debugImplementation("androidx.compose.ui:ui-tooling")

    // Material 3 Expressive's theme entry points (MaterialExpressiveTheme, the public
    // MotionScheme type) are still `internal` in this stable 1.4.0 release -- confirmed
    // by reading the material3 1.4.0 sources, not just going by the version number.
    // The 1.5.0-alpha line that de-internalizes them also jumps its own compose-ui/
    // foundation dependency to a compileSdk-37-only version, so it's out of reach
    // without the same AGP 9 jump navigation-compose 2.10 would need above. Instead,
    // ui/theme/Motion.kt hand-mirrors the same spring constants material3 ships
    // internally (androidx.compose.material3.tokens.ExpressiveMotionTokens) for this
    // app's own custom animations -- genuinely the Expressive motion spec, just applied
    // by hand instead of through a theme-wide MotionScheme.
    implementation("androidx.compose.material3:material3:1.4.0")

    implementation("androidx.datastore:datastore-preferences:1.1.1")

    implementation("androidx.room:room-runtime:2.8.4")
    implementation("androidx.room:room-ktx:2.8.4")
    ksp("androidx.room:room-compiler:2.8.4")

    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.11.0")

    testImplementation("junit:junit:4.13.2")
    androidTestImplementation(composeBom)
}
