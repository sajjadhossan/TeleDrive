import java.util.Properties

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
}

// Telegram API credentials are never committed: they come from local.properties
// (git-ignored) or environment variables (GitHub Actions secrets).
val localProperties = Properties().apply {
    val file = rootProject.file("local.properties")
    if (file.exists()) file.inputStream().use { load(it) }
}

fun tdConfig(name: String, fallback: String = ""): String =
    System.getenv(name) ?: localProperties.getProperty(name) ?: fallback

android {
    namespace = "com.teledrive.app"
    compileSdk = 37

    defaultConfig {
        applicationId = "com.teledrive.app"
        minSdk = 24
        targetSdk = 37
        versionCode = 187
        versionName = "12.55.12"
        buildConfigField("int", "TELEGRAM_API_ID", tdConfig("TD_TELEGRAM_API_ID", "0"))
        buildConfigField("String", "TELEGRAM_API_HASH", "\"${tdConfig("TD_TELEGRAM_API_HASH")}\"")
        ndk {
            abiFilters.clear()
            abiFilters += listOf("arm64-v8a")
        }
    }

    packaging {
        jniLibs {
            excludes += listOf("lib/x86/**", "lib/x86_64/**", "lib/armeabi-v7a/**")
        }
    }

    signingConfigs {
        val releaseStorePath = System.getenv("TD_RELEASE_STORE_FILE")
        if (!releaseStorePath.isNullOrBlank()) {
            create("release") {
                storeFile = file(releaseStorePath)
                storePassword = System.getenv("TD_RELEASE_STORE_PASSWORD")
                keyAlias = System.getenv("TD_RELEASE_KEY_ALIAS") ?: "teledrive"
                keyPassword = System.getenv("TD_RELEASE_KEY_PASSWORD") ?: storePassword
            }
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
            // Production key when TD_RELEASE_STORE_FILE is set; debug key otherwise
            signingConfig = if (!System.getenv("TD_RELEASE_STORE_FILE").isNullOrBlank()) {
                signingConfigs.getByName("release")
            } else {
                signingConfigs.getByName("debug")
            }
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    buildFeatures {
        compose = true
        buildConfig = true
    }
}

dependencies {
    implementation(fileTree(mapOf("dir" to "libs", "include" to listOf("*.jar"))))
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.lifecycle.runtime.ktx)
    implementation(libs.androidx.activity.compose)
    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.compose.ui)
    implementation(libs.androidx.compose.ui.graphics)
    implementation(libs.androidx.compose.ui.tooling.preview)
    implementation(libs.androidx.compose.material3)
    implementation("androidx.compose.animation:animation")
    implementation(libs.haze)
    implementation(libs.haze.materials)
    implementation(libs.lottie.compose)
    implementation(libs.compose.shimmer)
    implementation(libs.coil.compose)
    implementation("io.coil-kt:coil-gif:2.7.0")
    implementation("io.coil-kt:coil-svg:2.7.0")
    implementation("io.coil-kt:coil-video:2.7.0")
    implementation("androidx.media3:media3-exoplayer:1.5.1")
    implementation("androidx.media3:media3-ui:1.5.1")
    implementation("androidx.media3:media3-common:1.5.1")
    implementation("com.google.android.gms:play-services-mlkit-document-scanner:16.0.0-beta1")
    implementation("com.google.android.gms:play-services-mlkit-text-recognition:19.0.1")
    implementation("org.opencv:opencv:4.10.0")
    implementation(libs.androidx.core.splashscreen)
    implementation(libs.androidx.compose.material.icons.extended)
    debugImplementation(libs.androidx.compose.ui.tooling)
}
