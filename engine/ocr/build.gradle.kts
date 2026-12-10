plugins {
    alias(libs.plugins.android.library)
    alias(libs.plugins.kotlin.android)
}

android {
    namespace = "app.sirrak.engine.ocr"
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
        // The illumination-flattening maths is plain Kotlin over an IntArray; only the thin Bitmap
        // adapter and TessBaseAPI need Android, and the device test in :app covers those.
        unitTests.isReturnDefaultValues = true
    }
}

dependencies {
    implementation(project(":core:lab"))
    // 2.2.0 Lab Step Zero: the pinned Tesseract4Android 4.9.0 release AAR (Apache-2.0; Tesseract
    // 5.5.1 + Leptonica 1.85.0), resolved from the local flatDir in settings.gradle.kts exactly
    // like the sherpa-onnx AAR, so the build needs no network. The engine decision is docs/70.
    implementation(mapOf("name" to "tesseract4android-4.9.0", "ext" to "aar"))
    implementation(libs.kotlinx.coroutines.android)
    testImplementation(libs.junit)
}
