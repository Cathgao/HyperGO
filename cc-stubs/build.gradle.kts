// Only the outlines of a few classes of HyperOS's control centre, to compile the classes in `ccbridge` that extend them.
// Nothing of this gets into the app: at run time the classes of the plugin are there.
plugins {
    id("com.android.library")
}

android {
    namespace = "com.eggfine.hypergo.ccstubs"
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
}
