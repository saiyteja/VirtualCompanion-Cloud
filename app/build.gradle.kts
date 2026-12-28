plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
}

android {
    namespace = "com.example.virtualcompanion"
    compileSdk {
        version = release(37)
    }

    defaultConfig {
        applicationId = "com.example.virtualcompanion"
        minSdk = 26
        targetSdk = 37
        versionCode = 1
        versionName = "1.0"

        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }

    buildTypes {
        release {
            optimization {
                enable = true
                packageScope = setOf("androidx.**", "kotlin.**", "kotlinx.**")
            }
        }
        // Isolated test of the new M5 character. Installs next to the normal app (own application id).
        // app/src/m5test only replaces the character file inside this build; debug and release still use v12.
        create("m5test") {
            initWith(getByName("debug"))
            applicationIdSuffix = ".m5test"
            versionNameSuffix = "-m5test"
            matchingFallbacks += "debug"
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_11
        targetCompatibility = JavaVersion.VERSION_11
    }
    buildFeatures {
        compose = true
    }
}

androidComponents {
    // The old v6 and v9 previews are not used by the app; leave them out of the test APK only.
    onVariants(selector().withBuildType("m5test")) { variant ->
        variant.androidResources.ignoreAssetsPatterns.addAll(
            "orange-creature-mobile-preview-v6.glb",
            "orange-creature-mobile-preview-v9.glb"
        )
    }
}

dependencies {
    // Google Filament 3D Rendering
    implementation("com.google.android.filament:filament-android:1.56.0")
    implementation("com.google.android.filament:gltfio-android:1.56.0")
    implementation("com.google.android.filament:filament-utils-android:1.56.0")
    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.compose.material3)
    implementation(libs.androidx.compose.ui)
    implementation(libs.androidx.compose.ui.graphics)
    implementation(libs.androidx.compose.ui.tooling.preview)
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.lifecycle.runtime.ktx)
    testImplementation(libs.junit)
    androidTestImplementation(platform(libs.androidx.compose.bom))
    androidTestImplementation(libs.androidx.compose.ui.test.junit4)
    androidTestImplementation(libs.androidx.espresso.core)
    androidTestImplementation(libs.androidx.junit)
    debugImplementation(libs.androidx.compose.ui.test.manifest)
    debugImplementation(libs.androidx.compose.ui.tooling)
}