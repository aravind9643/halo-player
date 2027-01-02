pluginManagement {
    repositories {
        google()
        mavenCentral()
        gradlePluginPortal()
        maven("https://jitpack.io")
    }
    resolutionStrategy {
        eachPlugin {
            // JitPack has no plugin markers, so the plugin id is pointed at its artifact here.
            if (requested.id.id == "io.aravind9643.android-app") {
                useModule("com.github.aravind9643.android-core:gradle-plugin:${requested.version}")
            }
        }
    }
}

plugins {
    id("org.gradle.toolchains.foojay-resolver-convention") version "1.0.0"
}

dependencyResolutionManagement {
    repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS)
    repositories {
        google()
        mavenCentral()
        maven("https://jitpack.io")
    }
    versionCatalogs {
        // Everything the app family shares. gradle/libs.versions.toml only adds what this app alone needs.
        create("core") { from("com.github.aravind9643.android-core:catalog:1.1.0") }
    }
}

rootProject.name = "VXPlayer"
include(":app")
