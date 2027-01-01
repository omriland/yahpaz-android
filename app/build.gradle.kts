import java.util.Properties

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.android)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.kotlin.serialization)
}

val keyPropertiesFile = rootProject.file("key.properties")
val keyProperties = Properties()
if (keyPropertiesFile.exists()) {
    keyPropertiesFile.inputStream().use { keyProperties.load(it) }
}

val localProperties = Properties()
val localPropertiesFile = rootProject.file("local.properties")
if (localPropertiesFile.exists()) {
    localPropertiesFile.inputStream().use { localProperties.load(it) }
}
val mapsApiKey = localProperties.getProperty("MAPS_API_KEY").orEmpty()
// Crash reports go out from a release only, and only with a project token.
val postHogToken = localProperties.getProperty("POSTHOG_PROJECT_TOKEN").orEmpty()
// A debug build can be pointed at a private test server. Without these it uses the real one, as a release always does.
val testServerUrl = localProperties.getProperty("TEST_SERVER_URL").orEmpty()
val testServerKey = localProperties.getProperty("TEST_SERVER_KEY").orEmpty()
// A debug build sends its crashes nowhere, unless this names a receiver on this computer.
val testCrashReceiver = localProperties.getProperty("TEST_CRASH_RECEIVER").orEmpty()
val postHogHost = localProperties.getProperty("POSTHOG_HOST").orEmpty().ifBlank { "https://us.i.posthog.com" }

android {
    namespace = "com.yahpz.responder"
    compileSdk = 36

    defaultConfig {
        applicationId = "com.yahpz.responder"
        minSdk = 26
        targetSdk = 36
        versionCode = 90
        versionName = "0.4.2-beta1"
        manifestPlaceholders["MAPS_API_KEY"] = mapsApiKey
        buildConfigField("String", "POSTHOG_PROJECT_TOKEN", "\"\"")
        buildConfigField("String", "POSTHOG_HOST", "\"$postHogHost\"")
        buildConfigField("String", "TEST_SERVER_URL", "\"\"")
        buildConfigField("String", "TEST_SERVER_KEY", "\"\"")
        buildConfigField("String", "MAPS_API_KEY", "\"${mapsApiKey.replace("\"", "\\\"")}\"")
    }

    androidResources {
        localeFilters += "he"
    }

    signingConfigs {
        if (keyPropertiesFile.exists()) {
            create("release") {
                keyAlias = keyProperties.getProperty("keyAlias")
                keyPassword = keyProperties.getProperty("keyPassword")
                storeFile = rootProject.file(keyProperties.getProperty("storeFile"))
                storePassword = keyProperties.getProperty("storePassword")
            }
        }
    }

    buildTypes {
        // Installs beside the released app, so a build can be tried without removing it.
        debug {
            applicationIdSuffix = ".trial"
            versionNameSuffix = "-trial"
            buildConfigField("String", "TEST_SERVER_URL", "\"$testServerUrl\"")
            buildConfigField("String", "TEST_SERVER_KEY", "\"$testServerKey\"")
            if (testCrashReceiver.isNotEmpty()) {
                buildConfigField("String", "POSTHOG_PROJECT_TOKEN", "\"phc_test\"")
                buildConfigField("String", "POSTHOG_HOST", "\"$testCrashReceiver\"")
            }
        }
        release {
            isMinifyEnabled = false
            buildConfigField("String", "POSTHOG_PROJECT_TOKEN", "\"$postHogToken\"")
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro",
            )
            if (keyPropertiesFile.exists()) {
                signingConfig = signingConfigs.getByName("release")
            }
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_21
        targetCompatibility = JavaVersion.VERSION_21
    }

    kotlinOptions {
        jvmTarget = "21"
        // The bottom sheets the whole app is built on are still marked experimental.
        freeCompilerArgs += "-opt-in=androidx.compose.material3.ExperimentalMaterial3Api"
    }

    buildFeatures {
        compose = true
        buildConfig = true
    }

    packaging {
        resources {
            excludes += "/META-INF/{AL2.0,LGPL2.1}"
        }
    }

    testOptions {
        // Screenshot tests render real fonts and resources under Robolectric.
        unitTests.isIncludeAndroidResources = true
    }
}

dependencies {
    implementation(project(":domain"))
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.lifecycle.viewmodel.compose)
    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.compose.ui)
    implementation(libs.androidx.compose.ui.tooling.preview)
    implementation(libs.androidx.compose.material3)
    implementation(libs.androidx.compose.material.icons)
    debugImplementation(libs.androidx.compose.ui.tooling)
    implementation(libs.kotlinx.coroutines.android)
    implementation(libs.kotlinx.coroutines.play.services)
    implementation(libs.kotlinx.serialization.json)
    implementation(platform(libs.supabase.bom))
    implementation(libs.supabase.auth)
    implementation(libs.supabase.postgrest)
    implementation(libs.supabase.functions)
    implementation(libs.supabase.storage)
    implementation(libs.ktor.client.okhttp)
    implementation(libs.coil.compose)
    implementation(libs.posthog.android)
    implementation(libs.androidx.work.runtime)
    implementation(libs.androidx.camera.core)
    implementation(libs.androidx.camera.camera2)
    implementation(libs.androidx.camera.lifecycle)
    implementation(libs.androidx.camera.view)
    implementation(libs.mlkit.text.recognition)
    implementation(libs.play.app.update.ktx)
    implementation(libs.maps.compose)
    implementation(libs.play.services.maps)
    implementation(libs.android.maps.utils)
    implementation(libs.places)

    testImplementation(libs.junit)
    testImplementation(libs.robolectric)
    testImplementation(libs.ktor.client.mock)
    testImplementation(libs.androidx.work.testing)
    testImplementation(libs.roborazzi)
    testImplementation(libs.roborazzi.compose)
    testImplementation(platform(libs.androidx.compose.bom))
    testImplementation(libs.androidx.compose.ui.test.junit4)
    // Registers the empty ComponentActivity the compose test rule launches (debug builds only).
    debugImplementation(libs.androidx.compose.ui.test.manifest)
}

tasks.matching { it.name == "processApplicationManifestReleaseForBundle" }.configureEach {
    doLast {
        val manifestDir = layout.buildDirectory.dir("intermediates/bundle_manifest/release/processApplicationManifestReleaseForBundle").get().asFile
        val manifestFile = File(manifestDir, "AndroidManifest.xml")
        if (manifestFile.exists()) {
            val original = manifestFile.readText()
            val stripped = original.replace(
                Regex("""<uses-permission\s+android:name="android\.permission\.REQUEST_INSTALL_PACKAGES"\s*/>\s*"""),
                ""
            )
            manifestFile.writeText(stripped)
        }
    }
}
