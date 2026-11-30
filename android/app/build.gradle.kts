import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}

android {
    namespace = "ninja.tyna.mp3rgain"
    compileSdk = 36
    buildToolsVersion = "36.0.0"

    defaultConfig {
        applicationId = "ninja.tyna.mp3rgain"
        minSdk = 30
        targetSdk = 36
        versionCode = 31702
        versionName = "3.17.2"

        // Target both ARM64 and x86-64 Googlebooks / Android desktop devices.
        ndk {
            abiFilters += listOf("arm64-v8a", "x86_64")
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = false
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
            // Fall back to debug signing when no release keystore is configured
            // so `assembleRelease` produces an installable APK out of the box.
            signingConfig = signingConfigs.getByName("debug")
        }
        debug {
            isMinifyEnabled = false
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    sourceSets {
        getByName("debug") {
            jniLibs.srcDir(layout.buildDirectory.dir("rustJniLibs/debug"))
        }
        getByName("release") {
            jniLibs.srcDir(layout.buildDirectory.dir("rustJniLibs/release"))
        }
    }

    packaging {
        jniLibs {
            // Keep .so files uncompressed and 16 KB page-aligned in the APK
            // as required on Android 15+ / Googlebook OS.
            useLegacyPackaging = false
        }
    }
}

kotlin {
    compilerOptions {
        jvmTarget.set(JvmTarget.JVM_17)
    }
}

dependencies {
    implementation("androidx.core:core-ktx:1.16.0")
    implementation("androidx.activity:activity-ktx:1.10.1")
    implementation("androidx.appcompat:appcompat:1.7.0")
}

// Automatically compile libmp3rgui_android.so for arm64-v8a and x86_64 unless
// skipped via -PskipRustBuild (e.g. when CI pre-built the .so files).
val skipRustBuild = project.hasProperty("skipRustBuild")
val rustAbiProp = (project.findProperty("rustAbi") as String?) ?: "all"
val debugRustJniDir = layout.buildDirectory.dir("rustJniLibs/debug")
val releaseRustJniDir = layout.buildDirectory.dir("rustJniLibs/release")

val buildRustDebug by tasks.registering(Exec::class) {
    onlyIf { !skipRustBuild }
    workingDir = rootProject.projectDir
    commandLine(
        "bash",
        "build-rust.sh",
        "--debug",
        "--abi",
        rustAbiProp,
        "--out-dir",
        debugRustJniDir.get().asFile.absolutePath
    )
}

val buildRustRelease by tasks.registering(Exec::class) {
    onlyIf { !skipRustBuild }
    mustRunAfter(buildRustDebug)
    workingDir = rootProject.projectDir
    commandLine(
        "bash",
        "build-rust.sh",
        "--release",
        "--abi",
        rustAbiProp,
        "--out-dir",
        releaseRustJniDir.get().asFile.absolutePath
    )
}

tasks.configureEach {
    if (name == "mergeDebugJniLibFolders") {
        dependsOn(buildRustDebug)
    } else if (name == "mergeReleaseJniLibFolders") {
        dependsOn(buildRustRelease)
    }
}
