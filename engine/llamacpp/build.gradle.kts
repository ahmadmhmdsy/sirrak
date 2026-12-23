plugins {
    alias(libs.plugins.android.library)
    alias(libs.plugins.kotlin.android)
}

// 2.9 step 15 (docs/90 §10): -PsirrakNativeEngine=false builds this module's Kotlin surface without
// the native CMake payload (no NDK, no libsirrak_llm.so) for UI-only debug APKs. Release tasks are
// refused: the switch is never a release artifact. Default builds are unchanged (native included).
val nativeEngine = (project.findProperty("sirrakNativeEngine") as? String)?.toBoolean() ?: true
if (!nativeEngine) {
    val requested = gradle.startParameter.taskNames
    val refused = requested.filter { raw ->
        val task = raw.substringAfterLast(':')
        task.contains("Release") ||
            task.equals("assemble", ignoreCase = true) ||
            task.equals("bundle", ignoreCase = true) ||
            task.equals("build", ignoreCase = true) ||
            task.equals("install", ignoreCase = true) ||
            task.equals("publish", ignoreCase = true)
    }
    if (refused.isNotEmpty()) {
        error(
            "sirrakNativeEngine=false leaves the native llama.cpp engine out of the build; release tasks are refused (" +
                refused.joinToString(", ") +
                "). Use it only for a debug build such as :app:assembleLibreDebug, or drop -PsirrakNativeEngine=false."
        )
    }
}

android {
    namespace = "app.sirrak.engine.llamacpp"
    compileSdk = 36
    if (nativeEngine) {
        ndkVersion = "27.2.12479018"
    }

    defaultConfig {
        minSdk = 28
        if (nativeEngine) {
            externalNativeBuild {
                cmake {
                    cppFlags += listOf("-std=c++17")
                }
            }
        }
    }

    // Debug builds target the emulator only; release builds compile both the emulator ABI and the
    // phone ABI so a real device install is already validated before phone day.
    // G11: a physical-phone smoke needs the arm64 engine in a debug APK. Keeping it behind an
    // explicit property leaves CI and the emulator loop on the fast x86_64-only build while making
    // the phone build reproducible: -PsirrakArm64Debug=true
    val arm64Debug = (project.findProperty("sirrakArm64Debug") as? String)?.toBoolean() == true
    buildTypes {
        debug {
            ndk {
                abiFilters.clear()
                abiFilters.add("x86_64")
                if (arm64Debug) abiFilters.add("arm64-v8a")
            }
        }
        release {
            ndk { abiFilters.clear(); abiFilters.addAll(listOf("x86_64", "arm64-v8a")) }
        }
    }

    if (nativeEngine) {
        externalNativeBuild {
            cmake {
                path = file("src/main/cpp/CMakeLists.txt")
                version = "3.22.1"
            }
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    kotlinOptions {
        jvmTarget = "17"
    }

    // Load/hold and generation-failure paths log through android.util.Log; the unit-test JVM has no
    // Android framework, so let the stubs return defaults the way :engine:whisper and :core:models do.
    testOptions {
        unitTests.isReturnDefaultValues = true
    }
}

dependencies {
    implementation(project(":core:runtime"))
    implementation(libs.kotlinx.coroutines.android)
    // hourglass-char (arabic-char-chat-28m): guard rules/meta ship as JSON strings inside the GGUF.
    implementation(libs.kotlinx.serialization.json)
    testImplementation(libs.junit)
}
