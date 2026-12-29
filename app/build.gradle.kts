import java.util.Properties

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.compose.compiler)
}

android {
    namespace = "org.mikud.app"
    compileSdk = 36
    defaultConfig {
        applicationId = "org.mikud.app"
        minSdk = 24
        targetSdk = 34
        versionCode = 3
        versionName = "1.1.0"

        ndk {
            // Support both 64-bit (arm64-v8a) and 32-bit (armeabi-v7a) devices.
            abiFilters.addAll(setOf("arm64-v8a", "armeabi-v7a"))
        }

        // Default Factory Reset Protection account id(s), comma-separated Google
        // numeric account ids. Injected from local.properties (NOT committed); the
        // repo keeps it empty. Empty => no default FRP account, app falls back to
        // standard Android FRP.
        run {
            val props = Properties()
            val f = project.rootProject.file("local.properties")
            if (f.exists()) f.inputStream().use { props.load(it) }
            val frpId = props.getProperty("FRP_DEFAULT_ACCOUNT_ID", "")
            buildConfigField("String", "FRP_DEFAULT_ACCOUNT_ID", "\"$frpId\"")

            // Ed25519 public key (base64 of 32 raw bytes) for the signed emergency
            // Device-Owner release (SOS). The matching PRIVATE key lives only in the
            // support offline signer tool, NEVER in this repo or the APK.
            val defaultSosPubKey = "sW3zSj6z5J+Zjj45rlWiX0uA5MRfSwrkd67t/Dcok20="
            val sosPubKey = props.getProperty("SOS_RELEASE_PUBKEY", defaultSosPubKey).ifBlank { defaultSosPubKey }
            buildConfigField("String", "SOS_RELEASE_PUBKEY", "\"$sosPubKey\"")

            // Official GitHub "owner/repo" slug for in-app updates and optional daily release
            // notifications (daily background checks stay OFF by default in GitHubReleaseChecker).
            // Setting MIKUD_UPDATE_REPO= empty in local.properties disables it for air-gapped forks.
            val updateRepo = props.getProperty("MIKUD_UPDATE_REPO", "Locksuite/Mikud")
            buildConfigField("String", "MIKUD_UPDATE_REPO", "\"$updateRepo\"")
        }
    }

    signingConfigs {
        // The release signing config is created ONLY when a keystore is configured in
        // local.properties and the file exists. That lets a fresh clone run assembleDebug and
        // ./gradlew test with no keystore at all (debug falls back to the default debug keystore).
        val releaseProps = Properties()
        val localPropertiesFile = project.rootProject.file("local.properties")
        if (localPropertiesFile.exists()) {
            localPropertiesFile.inputStream().use { releaseProps.load(it) }
        }
        val releaseStorePath = releaseProps.getProperty("RELEASE_STORE_FILE")
        if (releaseStorePath != null && file(releaseStorePath).exists()) {
            create("release") {
                keyAlias = releaseProps.getProperty("RELEASE_KEY_ALIAS")
                keyPassword = releaseProps.getProperty("RELEASE_KEY_PASSWORD")
                storeFile = file(releaseStorePath)
                storePassword = releaseProps.getProperty("RELEASE_STORE_PASSWORD")
            }
        }
    }

    buildTypes {
        val releaseSigning = signingConfigs.findByName("release")
        release {
            // R8 shrinking & obfuscation enabled; keep rules live in proguard-rules.pro.
            isMinifyEnabled = true
            isShrinkResources = true
            signingConfig = releaseSigning
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
        }
        debug {
            if (releaseSigning != null) signingConfig = releaseSigning
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    buildFeatures {
        compose = true
        aidl = false
        buildConfig = true
        shaders = false
    }

    packaging {
        resources {
            excludes += "/META-INF/{AL2.0,LGPL2.1}"
        }
    }

    lint {
        checkReleaseBuilds = true
        abortOnError = false
    }
}

kotlin {
    jvmToolchain(17)
}

dependencies {
    val composeBom = platform(libs.androidx.compose.bom)
    implementation(composeBom)
    androidTestImplementation(composeBom)

    // Core Android dependencies
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.lifecycle.runtime.ktx)
    implementation(libs.androidx.activity.compose)

    // Arch Components
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.lifecycle.viewmodel.compose)

    // Compose
    implementation(libs.androidx.compose.ui)
    implementation(libs.androidx.compose.ui.tooling.preview)
    implementation(libs.androidx.compose.material3)
    implementation(libs.androidx.compose.material.icons.core)
    implementation("androidx.compose.material:material-icons-extended")
    // Tooling
    debugImplementation(libs.androidx.compose.ui.tooling)
    // Instrumented tests
    androidTestImplementation(libs.androidx.compose.ui.test.junit4)
    debugImplementation(libs.androidx.compose.ui.test.manifest)

    // Local tests: JUnit, coroutines
    testImplementation(libs.junit)
    testImplementation(libs.kotlinx.coroutines.test)

    // Instrumented tests
    androidTestImplementation(libs.androidx.test.core)
    androidTestImplementation(libs.androidx.test.ext.junit)
    androidTestImplementation(libs.androidx.test.runner)
    androidTestImplementation(libs.androidx.test.espresso.core)

    // Security (EncryptedSharedPreferences)
    implementation(libs.androidx.security.crypto)

    // WorkManager (Watchdog and optional update/blocklist refresh jobs)
    implementation(libs.androidx.work.runtime.ktx)

    // Built-in QR scanner & confined WebView for Google account verification challenges.
    // CameraX provides camera preview/frame analysis; ZXing decodes QR codes completely offline.
    implementation(libs.androidx.camera.camera2)
    implementation(libs.androidx.camera.lifecycle)
    implementation(libs.androidx.camera.view)
    implementation(libs.zxing.core)
    implementation(libs.androidx.webkit)

    // Wireless ADB TLS 1.3 + SPAKE2 pairing & Ed25519 SOS verification.
    implementation(libs.bouncycastle.bcprov)
    implementation(libs.bouncycastle.bcpkix)
    implementation(libs.bouncycastle.bctls)
}
