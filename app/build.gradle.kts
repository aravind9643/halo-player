plugins {
    id("io.aravind9643.android-app") version "1.1.0"
}

coreApp {
    fileName = "VX-Player" // VX-Player-<version>-<abi>.apk, which the updater looks for
    keyAlias = "halo" // the alias every release so far was signed with
}

android {
    namespace = "io.aravind9643.vxplayer"

    defaultConfig {
        applicationId = "io.aravind9643.vxplayer"
        versionCode = 1
        versionName = "1.0.0"

        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }

    buildTypes {
        release {
            isCrunchPngs = false
        }
        debug {
            versionNameSuffix = "-debug"
        }
    }

    testOptions {
        unitTests.all { it.maxParallelForks = 2 }
    }

    dependenciesInfo {
        includeInApk = false
        includeInBundle = true
    }
}

dependencies {
    implementation(core.core.ui)
    implementation(core.core.update)
    implementation(core.core.format)
    implementation(core.core.lock)
    // FragmentActivity, which the lock's system prompt needs as its host
    implementation(core.androidx.biometric)

    implementation(platform(core.compose.bom))
    implementation(core.androidx.activity.compose)
    implementation(core.compose.material.icons.core)
    implementation(core.compose.material.icons.extended)
    implementation(core.compose.material3)
    implementation(core.compose.ui)
    implementation(core.compose.ui.graphics)
    implementation(core.compose.ui.tooling.preview)
    implementation(core.androidx.core.ktx)
    implementation(core.androidx.lifecycle.runtime.compose)
    implementation(core.androidx.lifecycle.runtime.ktx)
    implementation(core.androidx.lifecycle.viewmodel.compose)
    implementation(core.androidx.profileinstaller)
    implementation(core.kotlinx.coroutines.android)
    implementation(core.kotlinx.coroutines.core)

    // AndroidX Media3
    implementation(core.media3.exoplayer)
    implementation(core.media3.exoplayer.hls)
    implementation(core.media3.exoplayer.dash)
    implementation(core.media3.ui)
    implementation(core.media3.common)
    implementation(core.media3.session)
    // NextLib with every FFmpeg decoder, built from codecs/ by .github/workflows/codecs.yml
    implementation(files("libs/nextlib-halo.aar"))

    // Home network: Windows shares, FTP and the folder lists of WebDAV
    implementation(libs.jcifs.ng)
    implementation(libs.commons.net)
    implementation(core.okhttp)

    testImplementation(core.junit)
    testImplementation(core.kotlinx.coroutines.test)
    testImplementation(core.androidx.test.core)
    testImplementation(core.androidx.test.junit)
    testImplementation(core.robolectric)
    testImplementation(platform(core.compose.bom))
    testImplementation(core.compose.ui.test.junit4)

    debugImplementation(core.compose.ui.tooling)
    debugImplementation(core.compose.ui.test.manifest)
}
