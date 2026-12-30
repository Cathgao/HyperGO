plugins {
    // The version is the one of the app, whose plugin brings this one along.
    id("com.android.library")
    alias(libs.plugins.kotlin.compose)
}

android {
    namespace = "com.eggfine.flymeui"
    compileSdk {
        version = release(37) {
            minorApiLevel = 2
        }
    }

    defaultConfig {
        minSdk = 35
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    buildFeatures {
        compose = true
    }
}

dependencies {
    testImplementation(libs.junit)

    api(platform(libs.androidx.compose.bom))
    api(libs.androidx.compose.ui)
    api(libs.androidx.compose.foundation)
    implementation(libs.androidx.compose.material3)
    implementation(libs.androidx.core.ktx)

    // Compose alone would bring older ones along. This way the module is built and tested against the same as the app.
    constraints {
        implementation(libs.androidx.lifecycle.runtime.compose)
        implementation(libs.androidx.activity.compose)
        implementation(libs.androidx.navigationevent)
    }
}
