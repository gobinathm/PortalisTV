import java.util.Properties

plugins {
    alias(libs.plugins.portalis.android.application)
    alias(libs.plugins.portalis.android.compose)
    alias(libs.plugins.portalis.hilt)
    alias(libs.plugins.kotlin.serialization)
}

// Release builds are signed with the builder's own key, created by scripts/create-signing-key.sh.
val keystoreProperties = rootProject.file("keystore.properties").takeIf { it.exists() }?.let { file ->
    Properties().apply { file.inputStream().use(::load) }
}

// Channel logos made on this computer by tools/logo-pack (git-ignored, never committed). They go into
// the app when the folder exists; build with -Pportalis.logos=false to leave them out.
val logoPack = rootProject.file("local-logos").takeIf {
    it.isDirectory && providers.gradleProperty("portalis.logos").orNull != "false"
}

android {
    namespace = "io.github.gobinathm.portalistv"

    defaultConfig {
        applicationId = "io.github.gobinathm.portalistv"
        versionCode = 100
        versionName = "1.0.0"
    }

    // TVs are ARM; libVLC also ships x86 libraries that would only bloat the universal APK.
    packaging {
        jniLibs.excludes += setOf("lib/x86/**", "lib/x86_64/**")
    }

    // One APK per CPU architecture: libVLC's native code is ~40 MB per architecture, and a TV needs
    // only one. installDebug/installRelease pick the right APK; the universal one is for manual installs.
    splits {
        abi {
            isEnable = true
            reset()
            include("arm64-v8a", "armeabi-v7a")
            isUniversalApk = true
        }
    }

    signingConfigs {
        if (keystoreProperties != null) {
            create("release") {
                storeFile = rootProject.file(keystoreProperties.getProperty("storeFile"))
                storePassword = keystoreProperties.getProperty("storePassword")
                keyAlias = keystoreProperties.getProperty("keyAlias")
                keyPassword = keystoreProperties.getProperty("keyPassword")
            }
        }
    }

    buildTypes {
        debug {
            applicationIdSuffix = ".debug"
        }
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
            signingConfig = signingConfigs.findByName("release")
        }
        // Release code, debug signature, and a hook in src/benchmark that creates a test profile.
        // Only for :benchmark; never distributed.
        create("benchmark") {
            initWith(getByName("release"))
            applicationIdSuffix = ".benchmark"
            signingConfig = signingConfigs.getByName("debug")
            proguardFiles("benchmark-rules.pro")
            matchingFallbacks += "release"
        }
    }

    sourceSets {
        // Benchmark builds behave like release builds, e.g. they never record portal traffic.
        getByName("benchmark").kotlin.directories += "src/release/kotlin"
        logoPack?.let { getByName("main").assets.directories += it.path }
    }

    buildFeatures {
        buildConfig = true
    }

    lint {
        // Android TV devices are ARM; ChromeOS is not a target.
        disable += "ChromeOsAbiSupport"
    }
}

dependencies {
    implementation(projects.core.common)
    implementation(projects.core.designsystem)
    implementation(projects.core.security)
    implementation(projects.core.data)
    implementation(projects.core.datastore)
    implementation(projects.feature.home)
    implementation(projects.feature.live)
    implementation(projects.feature.vod)
    implementation(projects.feature.profiles)
    implementation(projects.feature.player)
    implementation(projects.feature.settings)
    implementation(projects.player.vlc)

    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.navigation.compose)
    implementation(libs.kotlinx.serialization.json)
    // Lets the benchmarks (and later, Baseline Profiles) compile the app ahead of time.
    implementation(libs.androidx.profileinstaller)
}
