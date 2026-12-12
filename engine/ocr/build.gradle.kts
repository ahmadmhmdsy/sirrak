plugins {
    alias(libs.plugins.android.library)
    alias(libs.plugins.kotlin.android)
}

android {
    namespace = "app.sirrak.engine.ocr"
    compileSdk = 36
    ndkVersion = "27.2.12479018"

    defaultConfig {
        minSdk = 28
        externalNativeBuild {
            cmake {
                cppFlags += listOf("-std=c++17")
            }
        }
    }

    // The app ships x86_64 (emulator) and arm64-v8a (phone) only; the ONNX bridge follows the app's
    // ABI set so no unused native library is built. Debug stays x86_64-only for the fast emulator
    // loop, the same split engine/llamacpp uses.
    buildTypes {
        debug {
            ndk {
                abiFilters.clear()
                abiFilters.add("x86_64")
            }
        }
        release {
            ndk {
                abiFilters.clear()
                abiFilters.addAll(listOf("x86_64", "arm64-v8a"))
            }
        }
    }

    externalNativeBuild {
        cmake {
            path = file("src/main/cpp/CMakeLists.txt")
            version = "3.22.1"
        }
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
        // adapter and TessBaseAPI need Android, and the device test in :app covers those. The ONNX
        // bridge is JNI, so it is exercised by the app's device test, never by a JVM test.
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
    // The Nano vocabulary ships as JSON (vocab.json) so a retrained package needs no code change;
    // only the Json reader is used, so the engine does not need the serialization compiler plugin.
    implementation(libs.kotlinx.serialization.json)
    testImplementation(libs.junit)
}
