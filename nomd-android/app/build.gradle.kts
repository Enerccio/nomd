// The Android app: the session and drafts (plain Kotlin, tested on the JVM), the Compose screens for phones and tablets, and what is
// Android's: the Keystore, the camera, Health Connect.
plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.kotlin.serialization)
}

val nomdVersionName = (findProperty("nomd.versionName") as String?) ?: "0.1.0"

// the APKs are nomd-<version>-debug.apk and nomd-<version>-release.apk, not app-debug.apk
base {
    archivesName = "nomd-$nomdVersionName"
}

android {
    namespace = "io.github.enerccio.nomd.app"
    // Compose is compiled against API 37 (its AARs ask for it); the app targets 36
    compileSdk = 37

    defaultConfig {
        applicationId = "io.github.enerccio.nomd"
        minSdk = 30
        targetSdk = 36
        versionCode = (findProperty("nomd.versionCode") as String?)?.toInt() ?: 1
        versionName = nomdVersionName
    }

    androidResources {
        // the languages of the texts, for the system's per-app language setting
        generateLocaleConfig = true
    }

    buildTypes {
        release {
            isMinifyEnabled = false
            // signed only when the signing properties are given (nomd.signing.*): never from the POM or Git
            val store = findProperty("nomd.signing.storeFile") as String?
            if (store != null) {
                signingConfig = signingConfigs.create("release") {
                    storeFile = file(store)
                    storePassword = findProperty("nomd.signing.storePassword") as String?
                    keyAlias = findProperty("nomd.signing.keyAlias") as String?
                    keyPassword = findProperty("nomd.signing.keyPassword") as String?
                }
            }
        }
    }

    buildFeatures {
        compose = true
        buildConfig = true
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    testOptions {
        unitTests.isReturnDefaultValues = true
    }

    packaging {
        resources.excludes += setOf("META-INF/*.kotlin_module", "META-INF/versions/9/previous-compilation-data.bin")
    }
}

kotlin {
    jvmToolchain(21)
}

dependencies {
    implementation(project(":client"))
    implementation(libs.coroutines.android)
    implementation(libs.serialization.json)
    implementation(platform(libs.compose.bom))
    implementation(libs.compose.ui)
    implementation(libs.compose.material3)
    implementation(libs.compose.icons)
    implementation(libs.activity.compose)
    implementation(libs.lifecycle.runtime)
    implementation(libs.lifecycle.process)
    implementation(libs.zxing)
    implementation(libs.camera.camera2)
    implementation(libs.camera.lifecycle)
    implementation(libs.camera.view)
    implementation(libs.exifinterface)
    implementation(libs.health.connect)
    debugImplementation(libs.compose.tooling)

    testImplementation(kotlin("test"))
    testImplementation(libs.junit)
    testImplementation(libs.coroutines.test)
}
