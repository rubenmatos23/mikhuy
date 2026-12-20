import java.util.Properties
import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
    alias(libs.plugins.androidApplication)
    alias(libs.plugins.composeCompiler)
}

kotlin {
    compilerOptions {
        jvmTarget = JvmTarget.JVM_11
    }
}
dependencies {
    implementation(project(":shared"))

    implementation(libs.androidx.activity.compose)

    implementation(libs.compose.uiToolingPreview)
    debugImplementation(libs.compose.uiTooling)
}

/** Developer settings from local.properties (not committed); see docs/architecture.md, section 1.6. */
val localProperties = Properties().apply {
    rootProject.file("local.properties").takeIf { it.isFile }?.reader()?.use { load(it) }
}
fun localProperty(name: String, default: String): String = localProperties.getProperty(name) ?: default

/** Backend used by debug builds unless local.properties sets mikhuy.apiBaseUrl. */
val stagingApiBaseUrl = "https://mikhuy-staging.onrender.com/api/v1/"

/**
 * Signing key for builds sent to testers. keystore.properties (not committed) is written by
 * .github/workflows/deployment.yml from GitHub secrets. Without it, builds use the usual local
 * debug key, so local development is unchanged.
 */
val keystoreProperties: Properties? = rootProject.file("keystore.properties").takeIf { it.isFile }?.let { file ->
    Properties().apply { file.reader().use { load(it) } }
}

android {
    namespace = "com.crazyapps.mikhuy"
    compileSdk = libs.versions.android.compileSdk.get().toInt()

    defaultConfig {
        applicationId = "com.crazyapps.mikhuy"
        minSdk = libs.versions.android.minSdk.get().toInt()
        targetSdk = libs.versions.android.targetSdk.get().toInt()
        // Set by the Firebase deployment (-Pmikhuy.versionCode / -Pmikhuy.versionName).
        versionCode = (findProperty("mikhuy.versionCode") as String?)?.toInt() ?: 1
        versionName = findProperty("mikhuy.versionName") as String? ?: "1.0"

        // "local" (bundled sample JSON) or "remote" (mikhuy.apiBaseUrl). Unset: remote when an
        // API token is configured (debug) or players can sign in (base URL and Google client ID),
        // otherwise local (DataMode.resolve).
        buildConfigField("String", "DATA_MODE", "\"${localProperty("mikhuy.dataMode", "")}\"")
        buildConfigField("String", "API_BASE_URL", "\"${localProperty("mikhuy.apiBaseUrl", "")}\"")
        buildConfigField("String", "API_TOKEN", "\"\"")
        // Public, not a secret: gradle.properties, or local.properties to try another one.
        val googleWebClientId = localProperty("mikhuy.googleWebClientId", findProperty("mikhuy.googleWebClientId") as String? ?: "")
        buildConfigField("String", "GOOGLE_WEB_CLIENT_ID", "\"${googleWebClientId.trim()}\"")
    }
    packaging {
        resources {
            excludes += "/META-INF/{AL2.0,LGPL2.1}"
        }
    }
    signingConfigs {
        if (keystoreProperties != null) {
            create("upload") {
                storeFile = rootProject.file(keystoreProperties.getProperty("storeFile"))
                storePassword = keystoreProperties.getProperty("storePassword")
                keyAlias = keystoreProperties.getProperty("keyAlias")
                keyPassword = keystoreProperties.getProperty("keyPassword")
            }
        }
    }
    buildTypes {
        // One stable key for every tester build, debug or release, so new builds install over old ones.
        val upload = signingConfigs.findByName("upload")
        debug {
            if (upload != null) signingConfig = upload
            buildConfigField("String", "API_BASE_URL", "\"${localProperty("mikhuy.apiBaseUrl", stagingApiBaseUrl)}\"")
            // Debug only, never committed: local.properties mikhuy.apiToken (seed_demo prints one).
            buildConfigField("String", "API_TOKEN", "\"${localProperty("mikhuy.apiToken", "").trim()}\"")
        }
        release {
            if (upload != null) signingConfig = upload
            isMinifyEnabled = false
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_11
        targetCompatibility = JavaVersion.VERSION_11
    }
    buildFeatures {
        compose = true
        buildConfig = true
    }
}