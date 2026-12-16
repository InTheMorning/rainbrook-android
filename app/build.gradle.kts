plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.androidx.baselineprofile)
}

// scripts/build-musicindex-ffi.sh writes this folder (musicindex ADR 0117 R-CORE-2 item 3). Git ignores it.
val ffi: Directory = rootProject.layout.projectDirectory.dir("vendor/musicindex-ffi")

val robolectricSdk = configurations.create("robolectricSdk")
val copyRobolectricSdk = tasks.register<Copy>("copyRobolectricSdk") {
    from(robolectricSdk)
    into(layout.buildDirectory.dir("robolectric"))
}

val releaseDependencyReport = layout.buildDirectory.file("reports/release-dependencies.txt")
val writeReleaseDependencies = tasks.register("writeReleaseDependencies") {
    val reportFile = releaseDependencyReport
    val components = configurations.getByName("releaseRuntimeClasspath").incoming.artifacts.resolvedArtifacts.map { artifacts ->
        artifacts.map { it.id.componentIdentifier.displayName }.distinct().sorted().joinToString("\n")
    }
    inputs.property("components", components)
    outputs.file(releaseDependencyReport)
    doLast {
        val report = reportFile.get().asFile
        report.parentFile.mkdirs()
        report.writeText(components.get())
    }
}

android {
    // ADR 0002 R-FDROID-2: omit the dependency metadata block.
    dependenciesInfo {
        includeInApk = false
        includeInBundle = false
    }

    namespace = "org.rainbrook.rainbrook"
    // ADR 0001 R-ANDROID-4.
    buildToolsVersion = "37.0.0"
    // The NDK strips the native libraries of the APK (ADR 0001 R-ANDROID-4).
    ndkVersion = "30.0.16248370"
    compileSdk {
        version = release(37) { minorApiLevel = 2 }
    }

    defaultConfig {
        // ADR 0001 R-ANDROID-3.
        applicationId = "org.musicindex.rainbrook"
        minSdk = 26
        targetSdk = 37
        versionCode = 1
        versionName = "0.1.0"

        // ADR 0001 R-ANDROID-5. The JNA library has more ABIs, and this filter removes them from the APK.
        ndk {
            abiFilters += setOf("arm64-v8a", "x86_64")
        }
    }

    sourceSets {
        getByName("main") {
            kotlin.directories.add(ffi.dir("kotlin").asFile.path)
            jniLibs.directories.add(ffi.dir("jniLibs").asFile.path)
        }
    }

    testOptions {
        unitTests.isIncludeAndroidResources = true
        unitTests.all {
            it.dependsOn(copyRobolectricSdk, writeReleaseDependencies)
            it.systemProperty("rainbrook.releaseDependencies", releaseDependencyReport.get().asFile.path)
            it.inputs.file(releaseDependencyReport).withPathSensitivity(PathSensitivity.NONE)
            it.systemProperty("robolectric.offline", "true")
            it.systemProperty("robolectric.dependency.dir", layout.buildDirectory.dir("robolectric").get().asFile.path)
            // JNA loads the host library. JDK 24 and later warn about native access without this option.
            it.jvmArgs("--enable-native-access=ALL-UNNAMED")
            // The JVM tests load the host library of the binding and read the case file of the same revision.
            it.systemProperty("jna.library.path", ffi.dir("host").asFile.path)
            it.systemProperty("musicindex.iphonePlaylists", ffi.file("cases/iphone-playlists-current.json").asFile.path)
            it.inputs.file(ffi.file("cases/iphone-playlists-current.json")).withPathSensitivity(PathSensitivity.NONE)
            it.systemProperty("musicindex.iphonePrivateLibrary", ffi.file("cases/iphone-library-private.json").asFile.path)
            it.inputs.file(ffi.file("cases/iphone-library-private.json")).withPathSensitivity(PathSensitivity.NONE)
            it.systemProperty("musicindex.iphoneQueue", ffi.file("cases/iphone-queue.json").asFile.path)
            it.inputs.file(ffi.file("cases/iphone-queue.json")).withPathSensitivity(PathSensitivity.NONE)
            it.systemProperty("musicindex.amounts", ffi.file("cases/amounts.json").asFile.path)
            it.systemProperty("musicindex.feedPageCases", ffi.file("cases/feed-page-cases.json").asFile.path)
            it.inputs.file(ffi.file("cases/feed-page-cases.json")).withPathSensitivity(PathSensitivity.NONE)
            it.systemProperty("musicindex.hlsCases", ffi.file("cases/hls-cases.json").asFile.path)
            it.systemProperty("musicindex.searchCases", ffi.file("cases/search-list-cases.json").asFile.path)
            it.inputs.file(ffi.file("cases/search-list-cases.json")).withPathSensitivity(PathSensitivity.NONE)
            it.systemProperty("musicindex.letterRailCases", ffi.file("cases/letter-rail-cases.json").asFile.path)
            it.inputs.file(ffi.file("cases/letter-rail-cases.json")).withPathSensitivity(PathSensitivity.NONE)
            it.systemProperty("musicindex.artistBrowseCases", ffi.file("cases/artist-browse-cases.json").asFile.path)
            it.inputs.file(ffi.file("cases/artist-browse-cases.json")).withPathSensitivity(PathSensitivity.NONE)
            it.systemProperty("musicindex.recentTracksCases", ffi.file("cases/recent-tracks-cases.json").asFile.path)
            it.inputs.file(ffi.file("cases/recent-tracks-cases.json")).withPathSensitivity(PathSensitivity.NONE)
            it.systemProperty("musicindex.recentFeedsCases", ffi.file("cases/recent-feeds-cases.json").asFile.path)
            it.inputs.file(ffi.file("cases/recent-feeds-cases.json")).withPathSensitivity(PathSensitivity.NONE)
            it.systemProperty("musicindex.artistNamesCases", ffi.file("cases/artist-names-cases.json").asFile.path)
            it.inputs.file(ffi.file("cases/artist-names-cases.json")).withPathSensitivity(PathSensitivity.NONE)
            it.systemProperty("musicindex.nodeOptionsCases", ffi.file("cases/node-options-cases.json").asFile.path)
            it.inputs.file(ffi.file("cases/node-options-cases.json")).withPathSensitivity(PathSensitivity.NONE)
            it.systemProperty("musicindex.pillCases", ffi.file("cases/pill-cases.json").asFile.path)
            it.inputs.file(ffi.file("cases/pill-cases.json")).withPathSensitivity(PathSensitivity.NONE)
            it.systemProperty("musicindex.libraryCases", ffi.file("cases/library-cases.json").asFile.path)
            it.inputs.file(ffi.file("cases/library-cases.json")).withPathSensitivity(PathSensitivity.NONE)
            it.systemProperty("musicindex.libraryListCases", ffi.file("cases/library-list-cases.json").asFile.path)
            it.inputs.file(ffi.file("cases/library-list-cases.json")).withPathSensitivity(PathSensitivity.NONE)
            it.systemProperty("musicindex.libraryPublicCases", ffi.file("cases/library-public-cases.json").asFile.path)
            it.inputs.file(ffi.file("cases/library-public-cases.json")).withPathSensitivity(PathSensitivity.NONE)
            it.systemProperty("musicindex.libraryReadAddCases", ffi.file("cases/library-read-add-cases.json").asFile.path)
            it.inputs.file(ffi.file("cases/library-read-add-cases.json")).withPathSensitivity(PathSensitivity.NONE)
            it.systemProperty("musicindex.libraryTrackCases", ffi.file("cases/library-track-cases.json").asFile.path)
            it.inputs.file(ffi.file("cases/library-track-cases.json")).withPathSensitivity(PathSensitivity.NONE)
            it.systemProperty("musicindex.iphoneLibrary", ffi.file("cases/iphone-library-current.json").asFile.path)
            it.inputs.file(ffi.file("cases/iphone-library-current.json")).withPathSensitivity(PathSensitivity.NONE)
            listOf("settings", "limit", "override", "song-record", "live-value").forEach { subject ->
                it.systemProperty("musicindex.${subject}Cases", ffi.file("cases/$subject-cases.json").asFile.path)
                it.inputs.file(ffi.file("cases/$subject-cases.json")).withPathSensitivity(PathSensitivity.NONE)
            }
            it.systemProperty("musicindex.nwcCases", ffi.file("cases/nwc-cases.json").asFile.path)
            // Gradle runs the tests again when the case file or the library changes.
            it.inputs.file(ffi.file("cases/amounts.json")).withPathSensitivity(PathSensitivity.NONE)
            it.inputs.file(ffi.file("cases/hls-cases.json")).withPathSensitivity(PathSensitivity.NONE)
            it.inputs.file(ffi.file("cases/nwc-cases.json")).withPathSensitivity(PathSensitivity.NONE)
            it.inputs.dir(ffi.dir("host")).withPathSensitivity(PathSensitivity.RELATIVE)
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    buildFeatures {
        compose = true
    }

    lint {
        abortOnError = true
        warningsAsErrors = true
        checkDependencies = true
        // The gate runs offline after the first build. These checks need the network and say nothing about the code.
        disable += setOf("GradleDependency", "NewerVersionAvailable", "AndroidGradlePluginVersion")
    }
}

// Release assembly uses stored profiles. Profile generation requires an explicit device task.
baselineProfile {
    automaticGenerationDuringBuild = false
}

dependencies {
    baselineProfile(project(":baselineprofile"))
    implementation(libs.androidx.profileinstaller)
    implementation(libs.camera.core)
    implementation(libs.camera.camera2)
    implementation(libs.camera.lifecycle)
    implementation(libs.camera.view)
    implementation(libs.zxing.core)
    implementation(libs.androidx.work)
    implementation(libs.coil.compose)
    implementation(libs.coil.network.okhttp)
    testImplementation(libs.robolectric)
    add(robolectricSdk.name, libs.robolectric.sdk)
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.activity.compose)
    implementation(platform(libs.compose.bom))
    implementation(libs.compose.ui)
    implementation(libs.compose.material3)
    implementation(libs.compose.material3.navigation.suite)
    implementation(libs.navigation3.runtime)
    implementation(libs.navigation3.ui)
    implementation(libs.lifecycle.process)
    implementation(libs.lifecycle.viewmodel.compose)
    implementation(libs.compose.ui.tooling.preview)
    debugImplementation(libs.compose.ui.tooling)
    implementation(libs.media3.exoplayer)
    implementation(libs.media3.session)
    implementation(libs.media3.exoplayer.hls)
    // The UniFFI Kotlin code calls the library through JNA. The AAR has the JNA library for Android.
    implementation(libs.jna) { artifact { type = "aar" } }

    testImplementation(libs.jna)
    testImplementation(libs.org.json)

    testImplementation(libs.junit)
    testImplementation(libs.kotlinx.coroutines.test)
}
