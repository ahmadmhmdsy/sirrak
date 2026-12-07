plugins {
    alias(libs.plugins.android.library)
    alias(libs.plugins.kotlin.android)
}

android {
    namespace = "app.sirrak.core.tools"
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
}

dependencies {
    // The tool platform is plain Kotlin: no Android types, so the registry, allowlist, executor and
    // the three deterministic tools are JVM unit-testable (docs/04 AGT-2, docs/59 §8.4).
    testImplementation(libs.junit)
}
