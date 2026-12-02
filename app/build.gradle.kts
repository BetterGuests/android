import java.util.Properties

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
}

val localProperties = Properties().apply {
    val file = rootProject.file("local.properties")
    if (file.exists()) file.inputStream().use(::load)
}

fun clerkKey(name: String, requiredPrefix: String): String {
    val key = providers.gradleProperty(name).orNull ?: localProperties.getProperty(name).orEmpty()
    if (key.isNotEmpty() && !key.startsWith(requiredPrefix)) {
        throw GradleException("$name must start with $requiredPrefix")
    }
    return key
}

android {
    namespace = "com.betterguests.app"
    compileSdk = 37

    defaultConfig {
        applicationId = "com.betterguests.app"
        minSdk = 26
        targetSdk = 36
        versionCode = 1
        versionName = "0.1.0"
        val apiBaseUrl = providers.gradleProperty("bgApiBaseUrl").getOrElse("https://api.better-guests.com")
        buildConfigField("String", "API_BASE_URL", "\"$apiBaseUrl\"")
        val webBaseUrl = providers.gradleProperty("bgWebBaseUrl").getOrElse("https://better-guests.com")
        buildConfigField("String", "WEB_BASE_URL", "\"$webBaseUrl\"")
    }

    buildTypes {
        debug {
            val localApi = providers.gradleProperty("bgApiBaseUrl").orNull ?: localProperties.getProperty("bgApiBaseUrl").orEmpty()
            buildConfigField("String", "API_BASE_URL", "\"$localApi\"")
            localProperties.getProperty("bgWebBaseUrl")?.let { buildConfigField("String", "WEB_BASE_URL", "\"$it\"") }
            buildConfigField("String", "CLERK_PUBLISHABLE_KEY", "\"${clerkKey("bgClerkTestKey", "pk_test_")}\"")
        }
        release {
            isMinifyEnabled = false
            buildConfigField("String", "CLERK_PUBLISHABLE_KEY", "\"${clerkKey("bgClerkLiveKey", "pk_live_")}\"")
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
    implementation(project(":betterguests-ui"))
    implementation(project(":coetmap"))
    implementation(libs.androidx.compose.foundation)
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.activity.compose)
    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.compose.ui)
    implementation(libs.androidx.compose.ui.tooling.preview)
    implementation(libs.androidx.compose.material3)
    implementation(libs.androidx.navigation.compose)
    implementation(libs.androidx.lifecycle.viewmodel.compose)
    implementation(libs.coil.compose)
    implementation(libs.coil.network)
    implementation(libs.clerk.api)
    implementation(libs.haze)
    implementation(libs.haze.glass)
    debugImplementation(libs.androidx.compose.ui.tooling)
    testImplementation(libs.junit)
    testImplementation(libs.org.json)
}
