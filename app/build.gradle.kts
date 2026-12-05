import java.util.Properties

plugins {
    // AGP 9 compiles Kotlin itself (built-in Kotlin); only the Compose plugin is added.
    id("com.android.application")
    id("org.jetbrains.kotlin.plugin.compose")
}

// Firebase + Functions settings are read from local.properties (or the environment) so the
// repository never carries project-specific values. Empty values put the app in demo mode.
val localProps = rootProject.file("local.properties")
    .takeIf { it.exists() }
    ?.let { f -> Properties().apply { f.inputStream().use(::load) } }

fun prop(key: String, default: String): String =
    System.getenv(key)?.takeIf { it.isNotBlank() }
        ?: localProps?.getProperty(key)?.takeIf { it.isNotBlank() }
        ?: default

fun field(key: String, default: String = "") = "\"${prop(key, default)}\""

android {
    namespace = "com.capricorn.chat"
    compileSdk = 37
    compileSdkMinor = 2

    defaultConfig {
        applicationId = "com.capricorn.chat"
        minSdk = 24
        targetSdk = 36
        versionCode = 1
        versionName = "1.0.0"

        buildConfigField("String", "FB_API_KEY", field("CAPRICORN_FB_API_KEY"))
        buildConfigField("String", "FB_APP_ID", field("CAPRICORN_FB_APP_ID"))
        buildConfigField("String", "FB_PROJECT_ID", field("CAPRICORN_FB_PROJECT_ID"))
        buildConfigField("String", "FB_SENDER_ID", field("CAPRICORN_FB_SENDER_ID"))
        buildConfigField("String", "FB_STORAGE_BUCKET", field("CAPRICORN_FB_STORAGE_BUCKET"))
        buildConfigField("String", "FUNCTIONS_REGION", field("CAPRICORN_FUNCTIONS_REGION", "us-central1"))
    }

    // A real release keystore can be supplied through local.properties. Until one is, the release
    // build is signed with the local debug key so the APK still installs.
    val keystorePath = prop("CAPRICORN_KEYSTORE_PATH", "")
    if (keystorePath.isNotBlank()) {
        signingConfigs {
            create("release") {
                storeFile = file(keystorePath)
                storePassword = prop("CAPRICORN_KEYSTORE_PASSWORD", "")
                keyAlias = prop("CAPRICORN_KEY_ALIAS", "")
                keyPassword = prop("CAPRICORN_KEY_PASSWORD", "")
            }
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = false
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
            signingConfig = if (keystorePath.isNotBlank()) {
                signingConfigs.getByName("release")
            } else {
                signingConfigs.getByName("debug")
            }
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

    packaging {
        resources.excludes += setOf("/META-INF/{AL2.0,LGPL2.1}")
    }

    lint {
        abortOnError = false
    }
}

kotlin {
    compilerOptions {
        jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_21)
        optIn.addAll(
            "androidx.compose.material3.ExperimentalMaterial3Api",
            "androidx.compose.foundation.layout.ExperimentalLayoutApi",
            "androidx.compose.foundation.ExperimentalFoundationApi",
            "kotlinx.coroutines.ExperimentalCoroutinesApi",
        )
    }
}

dependencies {
    implementation(platform("androidx.compose:compose-bom:2026.12.00"))
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.ui:ui-graphics")
    implementation("androidx.compose.ui:ui-tooling-preview")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.material:material-icons-core")
    debugImplementation("androidx.compose.ui:ui-tooling")

    implementation("androidx.activity:activity-compose:1.13.0")
    implementation("androidx.core:core-ktx:1.19.1")
    implementation("androidx.lifecycle:lifecycle-runtime-compose:2.11.0")
    implementation("androidx.lifecycle:lifecycle-viewmodel-compose:2.11.0")

    implementation(platform("com.google.firebase:firebase-bom:35.2.0"))
    implementation("com.google.firebase:firebase-auth")
    implementation("com.google.firebase:firebase-firestore")

    implementation("com.squareup.okhttp3:okhttp:5.5.0")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.10.2")

    testImplementation("junit:junit:4.13.2")
}
