plugins {
    alias(libs.plugins.android.library)
    alias(libs.plugins.kotlin.android)
    alias(libs.plugins.kotlin.serialization)
}

android {
    namespace = "app.sirrak.core.lab"
    compileSdk = 36

    defaultConfig {
        minSdk = 28
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    kotlinOptions {
        jvmTarget = "17"
    }

    testOptions {
        // The Lab task registry and the extracted-text cleanup are plain Kotlin: no Android types,
        // so the unit tests run on the JVM without Robolectric.
        unitTests.isReturnDefaultValues = true
    }
}

dependencies {
    // The optional OCR Nano package is downloaded through the same pure-JVM transport, network policy
    // and storage probe the model downloader uses, so the installer is unit-tested without Android.
    implementation(project(":core:models"))
    // The Lab draft record is a serialized file (tolerant codec in :core:lab) and a StateFlow on the
    // run seam; both are plain Kotlin so the unit tests stay on the JVM.
    implementation(libs.kotlinx.serialization.json)
    implementation(libs.kotlinx.coroutines.android)
    testImplementation(libs.junit)
}