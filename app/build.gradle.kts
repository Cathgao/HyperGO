import java.util.Properties

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
}

val keystorePropsFile = rootProject.file("keystore/keystore.properties")
val keystoreProps = Properties().apply {
    if (keystorePropsFile.isFile) {
        keystorePropsFile.inputStream().use { load(it) }
    }
}
val releaseStoreFile = keystoreProps.getProperty("storeFile")
    ?.takeIf { it.isNotBlank() }
    ?.let { rootProject.file(it) }
val hasReleaseKeystore = keystorePropsFile.isFile && releaseStoreFile?.isFile == true

android {
    namespace = "com.eggfine.hypergo"
    ndkVersion = "28.2.13676358"
    compileSdk {
        version = release(37) {
            minorApiLevel = 2
        }
    }

    defaultConfig {
        applicationId = "com.eggfine.hypergo"
        minSdk = 35
        targetSdk = 37
        // Release workflow derives the tag from versionName: "Canary 1.0.0" -> v1.0.0-canary.
        // Bump versionCode by 1 for every release, and add the version to VersionHistory.
        versionCode = 16
        versionName = "Canary 1.6.4"

        ndk {
            abiFilters += listOf("arm64-v8a")
        }

        externalNativeBuild {
            cmake {
                arguments += listOf("-DANDROID_STL=c++_static")
            }
        }
    }

    externalNativeBuild {
        cmake {
            path = file("src/main/cpp/CMakeLists.txt")
            version = "3.22.1"
        }
    }

    signingConfigs {
        if (hasReleaseKeystore) {
            create("release") {
                storeFile = releaseStoreFile
                storePassword = keystoreProps.getProperty("storePassword")
                keyAlias = keystoreProps.getProperty("keyAlias")
                keyPassword = keystoreProps.getProperty("keyPassword")
                enableV1Signing = true
                enableV2Signing = true
                enableV3Signing = true
            }
        }
    }

    buildTypes {
        release {
            if (hasReleaseKeystore) {
                signingConfig = signingConfigs.getByName("release")
            }
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
        }
        debug {
            isMinifyEnabled = false
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    buildFeatures {
        compose = true
        buildConfig = true
    }

    androidResources {
        // Without this, languages that only the libraries are translated into would hide a
        // translated language further down the user's list.
        localeFilters += listOf("en", "zh-rCN", "b+zh+Hant", "zh-rTW", "zh-rHK", "ja", "ko", "de", "fr", "ar")
    }

    // Settings that hold JSON are stored in tests as well, where Android itself is only a stub.
    testOptions.unitTests.isReturnDefaultValues = true
    // Some tests read the sources and texts themselves. Without this, a change of a translation alone would not run them again.
    testOptions.unitTests.all { it.inputs.dir("src/main").withPropertyName("sources").withPathSensitivity(PathSensitivity.RELATIVE) }
    testOptions.unitTests.all { it.inputs.dir(rootDir.resolve(".github/ISSUE_TEMPLATE")).withPropertyName("forms").withPathSensitivity(PathSensitivity.RELATIVE) }

    packaging {
        jniLibs {
            useLegacyPackaging = false
        }
        resources {
            merges += "META-INF/xposed/*"
            excludes += "/META-INF/{AL2.0,LGPL2.1}"
        }
    }
}

/**
 * Android never falls back from Traditional to Simplified Chinese, so without a copy those users
 * would get English. To be replaced by a real `values-b+zh+Hant` translation.
 */
abstract class CopySimplifiedChineseTask : DefaultTask() {
    @get:InputDirectory
    @get:PathSensitive(PathSensitivity.RELATIVE)
    abstract val simplifiedValues: DirectoryProperty

    @get:OutputDirectory
    abstract val outputDirectory: DirectoryProperty

    @TaskAction
    fun copy() {
        val target = outputDirectory.get().asFile.resolve("values-b+zh+Hant")
        target.deleteRecursively()
        simplifiedValues.get().asFile.copyRecursively(target)
    }
}

androidComponents {
    onVariants { variant ->
        val copyTask = tasks.register<CopySimplifiedChineseTask>(
            "copy${variant.name.replaceFirstChar { it.uppercase() }}SimplifiedChineseForTraditional"
        ) {
            simplifiedValues.set(layout.projectDirectory.dir("src/main/res/values-zh-rCN"))
        }
        variant.sources.res?.addGeneratedSourceDirectory(copyTask, CopySimplifiedChineseTask::outputDirectory)
    }
    onVariants(selector().withBuildType("release")) { variant ->
        if (hasReleaseKeystore) {
            variant.signingConfig.enableV1Signing.set(true)
            variant.signingConfig.enableV2Signing.set(true)
            variant.signingConfig.enableV3Signing.set(true)
        }
    }
}

dependencies {
    testImplementation(libs.junit)
    // Android has its own; in tests it is only a stub. Not part of the app.
    testImplementation(libs.json)
    testImplementation(libs.libxposed.api)

    // Modern LSPosed API 102: api MUST be compileOnly; service is implementation for App <-> Framework IPC
    compileOnly(libs.libxposed.api)
    // Outlines of HyperOS's control centre for the classes in ccbridge
    compileOnly(project(":cc-stubs"))
    implementation(libs.libxposed.service)

    // DexKit for obfuscation-resilient bytecode resolution (paired with cross-process disk cache)
    implementation(libs.dexkit)

    // AndroidX & Jetpack Compose
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.lifecycle.runtime.ktx)
    implementation(libs.androidx.lifecycle.runtime.compose)

    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.compose.ui)
    implementation(libs.androidx.compose.ui.graphics)
    implementation(libs.androidx.compose.material3)
    implementation(libs.androidx.compose.material.icons.extended)

    // The components of the Flyme pages, built from the flymex submodule
    implementation(libs.flymex)

    // Miuix (HyperOS-style Compose UI)
    implementation(libs.miuix.ui)
    implementation(libs.miuix.preference)
    implementation(libs.miuix.blur)
    implementation(libs.miuix.glass)
    implementation(libs.miuix.icons.symbol)

    // QR codes in shared pictures
    implementation(libs.zxing.core)
}
