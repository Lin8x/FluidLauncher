plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.plugin.compose")
}

// Builds for app stores that deliver updates themselves (-Pstore=true) have no updater and can't install packages.
val store = project.findProperty("store") == "true"
val appVersion = rootProject.file("VERSION").readText().trim()

android {
    namespace = "io.github.lin8x.fluidlauncher"
    compileSdk {
        version = release(37) { minorApiLevel = 2 }
    }

    defaultConfig {
        applicationId = "io.github.lin8x.fluidlauncher"
        // Android 10: the home role, gesture insets and framework biometrics.
        minSdk = 29
        targetSdk = 36
        // The version lives in VERSION (scripts/version.sh). 1.2.3 -> 10203.
        val (maj, min, pat) = appVersion.substringBefore("-").split(".").map { it.toInt() }
        versionCode = maj * 10_000 + min * 100 + pat
        versionName = appVersion
        // The official signing certificate (docs/android-signing-certificate.sha256), checked before an update installs.
        val cert = rootProject.file("docs/android-signing-certificate.sha256")
        val official = if (cert.exists()) cert.readText().uppercase().filter { it in "0123456789ABCDEF" } else ""
        buildConfigField("String", "OFFICIAL_CERT_SHA256", "\"$official\"")
        buildConfigField("boolean", "STORE", store.toString())
        buildConfigField("String", "REPO", "\"Lin8x/FluidLauncher\"")
        // What the app shows once after an update: docs/release-notes/X.Y.Z.md, written by hand.
        val news = rootProject.file("docs/release-notes/$appVersion.md").takeIf { it.exists() }?.readText().orEmpty()
        buildConfigField("String", "NEWS", "\"" + news.replace("\\", "\\\\").replace("\"", "\\\"").replace("\r", "").replace("\n", "\\n") + "\"")
        // English only for now; translations are one JSON file per language (docs/translating.md).
        androidResources { localeFilters += listOf("en") }
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }

    // Release builds are signed with the official keystore when ANDROID_KEYSTORE_PATH is set
    // (CI and scripts/build.sh --official); otherwise with the debug key, so they still install.
    signingConfigs {
        val ks = System.getenv("ANDROID_KEYSTORE_PATH")
        if (ks != null && file(ks).exists()) {
            val pw = System.getenv("ANDROID_KEYSTORE_PASSWORD")
                ?: System.getenv("ANDROID_KEYSTORE_PASSWORD_FILE")?.let { file(it).readText().trim() }
            create("release") {
                storeFile = file(ks)
                storePassword = pw
                keyAlias = System.getenv("ANDROID_KEY_ALIAS") ?: "fluidlauncher"
                keyPassword = pw
                storeType = "PKCS12"
                enableV1Signing = false
                enableV2Signing = true
                enableV3Signing = true
            }
        }
    }
    buildTypes {
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
            signingConfig = signingConfigs.findByName("release") ?: signingConfigs.getByName("debug")
        }
    }
    // The encrypted dependency list is of no use here, and some stores reject it.
    dependenciesInfo {
        includeInApk = false
        includeInBundle = false
    }
    packaging {
        resources { excludes += listOf("META-INF/*.version", "META-INF/LICENSE*", "META-INF/NOTICE*", "kotlin/**", "DebugProbesKt.bin") }
    }
    if (store) sourceSets.getByName("release").manifest.srcFile("src/store/AndroidManifest.xml")
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    buildFeatures {
        compose = true
        buildConfig = true
    }
    testOptions {
        unitTests.isReturnDefaultValues = true
    }
    lint {
        abortOnError = true
        checkReleaseBuilds = false
        disable += listOf("MissingTranslation", "GradleDependency", "NewerVersionAvailable", "AndroidGradlePluginVersion", "OldTargetApi",
            // Matters of taste: short helper names, and Kotlin wrappers around one-line calls.
            "UseKtx", "ModifierParameter")
    }
}

kotlin {
    jvmToolchain(17)
}

dependencies {
    implementation("androidx.activity:activity-compose:1.13.0")
    implementation(platform("androidx.compose:compose-bom:2026.12.00"))
    implementation("androidx.compose.foundation:foundation")
    implementation("androidx.compose.ui:ui")
    implementation("androidx.profileinstaller:profileinstaller:1.4.1")
    testImplementation("junit:junit:4.13.2")
    testImplementation("org.json:json:20260814")
    androidTestImplementation("androidx.test.ext:junit:1.3.0")
    androidTestImplementation("androidx.test:runner:1.7.0")
}
