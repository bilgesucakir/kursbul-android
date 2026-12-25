import org.jetbrains.kotlin.gradle.dsl.JvmTarget
import java.util.Properties

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
}

// local.properties is git-ignored. `kursbul.apiBaseUrl` overrides the debug API address (e.g. for `adb reverse`).
val localProperties = Properties().apply {
    val file = rootProject.file("local.properties")
    if (file.exists()) file.inputStream().use { load(it) }
}
val debugApiBaseUrl: String = localProperties.getProperty("kursbul.apiBaseUrl")?.trim().takeUnless { it.isNullOrEmpty() }
    ?: "http://10.0.2.2:8080"

// The WEB OAuth client id (public, not a secret): Credential Manager asks Google for an ID token whose audience is this client,
// which the API already accepts. Override with -Pkursbul.googleWebClientId=... or in local.properties.
val googleWebClientId: String = localProperties.getProperty("kursbul.googleWebClientId")?.trim().takeUnless { it.isNullOrEmpty() }
    ?: providers.gradleProperty("kursbul.googleWebClientId").orNull?.trim().takeUnless { it.isNullOrEmpty() }
    ?: "271046757052-nr7og6k7a2e39b8q3o0tkcb4qaeb0ehe.apps.googleusercontent.com"

// Firebase (push, API doc 35): the values of app/google-services.json become the string resources Firebase reads at start,
// the same ones the google-services plugin would write. The file is git-ignored; without it (CI, a fresh clone) the build still
// works and the app simply registers no phone for push.
data class FirebaseValues(val appId: String, val senderId: String, val apiKey: String, val projectId: String)
val firebaseValues: FirebaseValues? = rootProject.file("app/google-services.json").takeIf { it.exists() }?.let { f ->
    @Suppress("UNCHECKED_CAST")
    val json = groovy.json.JsonSlurper().parse(f) as Map<String, Any?>
    val project = json["project_info"] as Map<String, Any?>
    val clients = json["client"] as List<Map<String, Any?>>
    val client = clients.first { c ->
        val info = (c["client_info"] as Map<String, Any?>)["android_client_info"] as Map<String, Any?>
        info["package_name"] == "com.kursbul.app"
    }
    FirebaseValues(
        appId = (client["client_info"] as Map<String, Any?>)["mobilesdk_app_id"] as String,
        senderId = project["project_number"] as String,
        apiKey = ((client["api_key"] as List<Map<String, Any?>>).first())["current_key"] as String,
        projectId = project["project_id"] as String,
    )
}

android {
    namespace = "com.kursbul.app"
    // Android 17 (API 37.2, "minor" SDK release): the installed platform folder is android-37.2.
    compileSdk {
        version = release(37) {
            minorApiLevel = 2
        }
    }

    defaultConfig {
        applicationId = "com.kursbul.app"
        minSdk = 26
        targetSdk = 37
        versionCode = 1
        versionName = "0.1.0"
        buildConfigField("String", "GOOGLE_WEB_CLIENT_ID", "\"$googleWebClientId\"")
        buildConfigField("boolean", "PUSH_CONFIGURED", (firebaseValues != null).toString())
        firebaseValues?.let {
            resValue("string", "google_app_id", it.appId)
            resValue("string", "gcm_defaultSenderId", it.senderId)
            resValue("string", "google_api_key", it.apiKey)
            resValue("string", "project_id", it.projectId)
        }
    }

    buildTypes {
        debug {
            buildConfigField("String", "API_BASE_URL", "\"$debugApiBaseUrl\"")
        }
        release {
            buildConfigField("String", "API_BASE_URL", "\"https://api.kursbul.app\"")
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
        }
    }

    buildFeatures {
        compose = true
        buildConfig = true
        resValues = true
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_21
        targetCompatibility = JavaVersion.VERSION_21
    }

    testOptions {
        unitTests.isReturnDefaultValues = true
    }

    // The app picks its own language (Görünüm) at run time, so every language stays in the one APK / bundle split.
    bundle {
        language {
            enableSplit = false
        }
    }

    lint {
        warningsAsErrors = true
        abortOnError = true
        checkDependencies = true
    }
}

kotlin {
    compilerOptions {
        jvmTarget.set(JvmTarget.JVM_21)
        allWarningsAsErrors.set(true)
    }
}

dependencies {
    implementation(project(":core"))

    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.compose.ui)
    implementation(libs.androidx.compose.material3)
    implementation(libs.androidx.compose.ui.tooling.preview)
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.lifecycle.viewmodel.compose)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.navigation.compose)
    implementation(libs.androidx.datastore.preferences)
    implementation(libs.firebase.messaging)
    implementation(libs.android.billing)
    implementation(libs.androidx.credentials)
    implementation(libs.androidx.credentials.play.services.auth)
    implementation(libs.google.googleid)
    implementation(libs.coil.compose)
    implementation(libs.coil.network.okhttp)
    implementation(libs.maplibre.android)

    debugImplementation(libs.androidx.compose.ui.tooling)
    debugImplementation(libs.androidx.compose.ui.test.manifest)

    testImplementation(libs.junit)
    testImplementation(libs.kotlinx.coroutines.test)
}
