plugins {
    alias(libs.plugins.android.library)
    alias(libs.plugins.kotlin.android)
    alias(libs.plugins.kotlin.compose)
}

android {
    namespace = "app.sirrak.feature.lab"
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

    buildFeatures {
        compose = true
    }

    testOptions {
        // The OCR runner is a plain state machine over the :core:lab seam; the fake service answers on
        // the JVM, so the screen's states are tested without a device.
        unitTests.isReturnDefaultValues = true
    }
}

dependencies {
    implementation(project(":core:runtime"))
    implementation(project(":core:design"))
    // The Lab task registry and the OCR seam. The concrete engine (:engine:ocr) is bound by :app, so
    // this feature module names no Tesseract type (docs/69 §10.2).
    implementation(project(":core:lab"))

    implementation(libs.androidx.core.ktx)
    // The pickers (gallery GetContent, camera TakePicture) are activity-result contracts.
    implementation(libs.androidx.activity.compose)
    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.compose.ui)
    implementation(libs.androidx.compose.foundation)
    implementation(libs.androidx.compose.material3)
    implementation(libs.androidx.compose.material.icons.extended)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.kotlinx.coroutines.android)

    testImplementation(libs.junit)
}
