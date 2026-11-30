import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.plugin.compose")
    id("org.jetbrains.kotlin.plugin.serialization")
}

android {
    namespace = "ninja.tyna.mp3rgain"
    compileSdk {
        version = release(37) {
            minorApiLevel = 1
        }
    }
    buildToolsVersion = "37.0.0"

    defaultConfig {
        applicationId = "ninja.tyna.mp3rgain"
        minSdk = 30
        targetSdk = 36
        versionCode = 31703
        versionName = "3.17.2"

        // Target both ARM64 and x86-64 Googlebooks / Android desktop devices.
        ndk {
            abiFilters += listOf("arm64-v8a", "x86_64")
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = true
            isShrinkResources = true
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

    buildFeatures {
        compose = true
        aidl = false
        buildConfig = false
        shaders = false
    }

    testOptions {
        unitTests {
            isReturnDefaultValues = true
            isIncludeAndroidResources = true
            all {
                if (System.getProperty("robolectric.dependency.repo.url") == null) {
                    it.systemProperty(
                        "robolectric.dependency.repo.url",
                        "https://maven-central.storage-download.googleapis.com/maven2"
                    )
                }
            }
        }
    }

    sourceSets {
        getByName("debug") {
            jniLibs.directories.add("build/rustJniLibs/debug")
        }
        getByName("release") {
            jniLibs.directories.add("build/rustJniLibs/release")
        }
    }

    packaging {
        jniLibs {
            // Keep .so files uncompressed and 16 KB page-aligned in the APK
            // as required on Android 15+ / Googlebook OS.
            useLegacyPackaging = false
        }
        resources {
            excludes += "/META-INF/{AL2.0,LGPL2.1,DEPENDENCIES,INDEX.LIST,LICENSE*,NOTICE*}"
        }
    }
}

kotlin {
    compilerOptions {
        jvmTarget.set(JvmTarget.JVM_17)
    }
}

dependencies {
    val composeBom = platform("androidx.compose:compose-bom:2026.11.01")
    implementation(composeBom)

    implementation("androidx.core:core-ktx:1.18.0")
    implementation("androidx.annotation:annotation:1.9.1")
    implementation("androidx.collection:collection-ktx:1.5.0")
    implementation("androidx.activity:activity-compose:1.13.0")
    implementation("androidx.lifecycle:lifecycle-runtime-ktx:2.11.1")
    implementation("androidx.lifecycle:lifecycle-runtime-compose:2.11.1")
    implementation("androidx.lifecycle:lifecycle-viewmodel-compose:2.11.1")
    implementation("androidx.lifecycle:lifecycle-viewmodel-navigation3:2.11.1")

    // Jetpack Compose UI (1.13.0) + Material 3 Expressive (1.5.0)
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.ui:ui-tooling-preview")
    implementation("androidx.compose.foundation:foundation")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.material3:material3-adaptive-navigation-suite")
    implementation("androidx.compose.material:material-icons-extended:1.7.8")
    debugImplementation("androidx.compose.ui:ui-tooling")
    debugImplementation("androidx.compose.ui:ui-test-manifest")

    // Material 3 Adaptive + Navigation 3 + NavigationEvent (Predictive Back)
    implementation("androidx.compose.material3.adaptive:adaptive:1.3.0")
    implementation("androidx.compose.material3.adaptive:adaptive-layout:1.3.0")
    implementation("androidx.compose.material3.adaptive:adaptive-navigation:1.3.0")
    implementation("androidx.compose.material3.adaptive:adaptive-navigation3:1.3.0")
    implementation("androidx.navigation3:navigation3-runtime:1.2.2")
    implementation("androidx.navigation3:navigation3-ui:1.2.2")
    implementation("androidx.navigationevent:navigationevent-compose:1.2.0")

    // Serialization + Coroutines + Media3 ExoPlayer for lossless audio preview
    implementation("org.jetbrains.kotlinx:kotlinx-serialization-json:1.8.1")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.10.2")
    implementation("androidx.media3:media3-exoplayer:1.11.1")

    // Unit & Headless Robolectric + Compose UI Tests (Tier 1 Certification Gate)
    testImplementation(composeBom)
    testImplementation("junit:junit:4.13.2")
    testImplementation("org.jetbrains.kotlinx:kotlinx-coroutines-test:1.10.2")
    testImplementation("org.robolectric:robolectric:4.16")
    testImplementation("androidx.test:core-ktx:1.7.0")
    testImplementation("androidx.test.ext:junit:1.3.0")
    testImplementation("androidx.compose.ui:ui-test-junit4")
}

// Automatically compile libmp3rgui_android.so for arm64-v8a and x86_64 unless
// skipped via -PskipRustBuild (e.g. when CI or preview renderer skips JNI).
val skipRustBuild = project.hasProperty("skipRustBuild")
val rustAbiProp = (project.findProperty("rustAbi") as String?) ?: "all"
val debugRustJniDir = layout.buildDirectory.dir("rustJniLibs/debug")
val releaseRustJniDir = layout.buildDirectory.dir("rustJniLibs/release")

val buildRustDebug = tasks.register<Exec>("buildRustDebug") {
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

val buildRustRelease = tasks.register<Exec>("buildRustRelease") {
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
