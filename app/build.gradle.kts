import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
    alias(libs.plugins.android.application)
    // Required to compile the @Composable ConfigurationScreen this extension provides.
    alias(libs.plugins.kotlin.compose)
}

kotlin {
    compilerOptions {
        jvmTarget.set(JvmTarget.JVM_21)
    }
}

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

    buildTypes {
        release {
            isMinifyEnabled = false
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_21
        targetCompatibility = JavaVersion.VERSION_21
    }
    buildFeatures {
        compose = true
    }
}

dependencies {
    implementation(libs.androidx.core.ktx)

    // ── Everything below is provided by the Thor host at RUNTIME, so it is `compileOnly`. ──
    // The recommended extension model provides a @Composable ConfigurationScreen that Thor renders
    // inside ITS OWN process (it loads your class via a PathClassLoader parented to Thor's
    // classloader) and ITS OWN MaterialTheme. So the contract, the Asgard component library, and
    // Compose itself all resolve from Thor at runtime. Depend on them only to compile — do NOT
    // bundle them: duplicate classes would be dead weight (shadowed by the host) and bundling the
    // contract specifically would break the cross-classloader `instanceof` check Thor relies on.
    compileOnly(libs.thor.extension.api)
    compileOnly(libs.asgard)
    compileOnly(platform(libs.androidx.compose.bom))
    compileOnly(libs.androidx.ui)
    compileOnly(libs.androidx.material3)
}
