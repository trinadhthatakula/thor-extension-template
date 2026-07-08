import org.jetbrains.kotlin.gradle.dsl.JvmTarget
import java.io.FileInputStream
import java.util.Properties

plugins {
    alias(libs.plugins.android.application)
    // Compiles the Compose config Activity this extension ships (SampleConfigActivity).
    alias(libs.plugins.kotlin.compose)
}

kotlin {
    compilerOptions {
        jvmTarget.set(JvmTarget.JVM_21)
    }
}

// Optional: a dedicated signing key, loaded from a local (gitignored) keystore.properties for local
// release builds, or EXT_* environment variables in CI. Never commit keys. Without either, the
// release build is left UNSIGNED (it still assembles) — supply your key to produce an installable
// APK. Release builds of Thor require every extension to be signed with the SAME certificate as Thor.
val keystorePropertiesFile: File = rootProject.file("keystore.properties")
val keystoreProperties = Properties()
if (keystorePropertiesFile.exists()) {
    keystoreProperties.load(FileInputStream(keystorePropertiesFile))
}
// Whether any signing material is available. When false, the release build is left UNSIGNED (no
// signingConfig assigned) so `assembleRelease` still succeeds and exercises the full R8/minify path.
val hasReleaseSigning = keystorePropertiesFile.exists() || System.getenv("EXT_KEY_ALIAS") != null

android {
    namespace = "com.valhalla.thor.ext.sample"
    compileSdk = libs.versions.compileSdk.get().toInt()

    defaultConfig {
        applicationId = "com.valhalla.thor.ext.sample"
        minSdk = libs.versions.minSdk.get().toInt()
        targetSdk = libs.versions.targetSdk.get().toInt()
        versionCode = 1
        versionName = "1.0.0"
    }

    signingConfigs {
        create("release") {
            if (keystorePropertiesFile.exists()) {
                keyAlias = keystoreProperties["keyAlias"] as String
                keyPassword = keystoreProperties["keyPassword"] as String
                storeFile = file(keystoreProperties["storeFile"] as String)
                storePassword = keystoreProperties["storePassword"] as String
            } else if (System.getenv("EXT_KEY_ALIAS") != null) {
                // CI/CD build: EXT_KEYSTORE_BASE64 is decoded to EXT_KEYSTORE_FILE_PATH.
                keyAlias = System.getenv("EXT_KEY_ALIAS")
                keyPassword = System.getenv("EXT_KEY_PASSWORD")
                storePassword = System.getenv("EXT_KEYSTORE_PASSWORD")
                storeFile = file(System.getenv("EXT_KEYSTORE_FILE_PATH") ?: "thor-extensions-release.jks")
            } else {
                logger.warn("⚠️ keystore.properties not found and EXT_* env vars not set. Release build will not be signed.")
            }
        }
    }

    buildTypes {
        release {
            // Minification is safe: the config UI runs in the extension's OWN process/Activity, so no
            // @Composable lambda or kotlin-stdlib type crosses into Thor. R8 only minifies this
            // self-contained app. The name-referenced entry points (Thor metadata class, config
            // Activity + provider) are kept in proguard-rules.pro. Full-mode is disabled in
            // gradle.properties (it corrupts Compose default args — see the note there).
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
            // Sign only when a key is available; otherwise leave the release APK unsigned (still
            // assembles) so this template builds out-of-the-box without a keystore.
            signingConfig = if (hasReleaseSigning) signingConfigs.getByName("release") else null
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_21
        targetCompatibility = JavaVersion.VERSION_21
    }
    buildFeatures {
        compose = true
        buildConfig = true
    }
}

dependencies {
    implementation(libs.androidx.core.ktx)

    // Compose + Asgard are BUNDLED. The config UI (SampleConfigActivity) renders in THIS app's OWN
    // process — Thor launches it by Intent (ThorExtensionContract.ACTION_CONFIGURE) — so it needs its
    // own full Compose/Asgard at runtime. Nothing @Composable crosses into Thor, which makes the
    // extension self-contained and immune to Thor's R8.
    implementation(libs.androidx.activity.compose)
    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.ui)
    implementation(libs.androidx.ui.graphics)
    implementation(libs.androidx.ui.tooling.preview)
    implementation(libs.androidx.material3)
    implementation(libs.androidx.lifecycle.runtime.ktx)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.asgard)

    // Thor extension contract. compileOnly: only the extension classes loaded INTO Thor's process
    // (SampleAutomationExtension / SampleDebloatExtension) reference it, and parent-first classloading
    // resolves it to Thor's copy — so it must NOT be bundled into the extension APK. (The inlined
    // ThorExtensionContract.EXTRA_* constants the Activity reads carry no runtime dependency.)
    compileOnly(libs.thor.extension.api)
}
