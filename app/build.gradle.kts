import java.util.Properties

plugins {
    alias(libs.plugins.android.application)
}

// Release signing comes from keystore.properties (git-ignored). Without it, release builds are unsigned.
val keystoreProps = Properties().apply {
    val f = rootProject.file("keystore.properties")
    if (f.exists()) f.inputStream().use { load(it) }
}

android {
    namespace = "com.github.yohannestz.geoforge"
    compileSdk = 35

    defaultConfig {
        applicationId = "com.github.yohannestz.geoforge"
        minSdk = 26
        targetSdk = 35
        // -PversionCode / -PversionName / -PupdateFeed are only for testing the update flow against a local feed.
        versionCode = (project.findProperty("versionCode") as String?)?.toInt() ?: 8
        versionName = (project.findProperty("versionName") as String?) ?: "2.4.1"
        val updateFeed = (project.findProperty("updateFeed") as String?)
            ?: "https://api.github.com/repos/YohannesTz/GeoForge/releases/latest"
        buildConfigField("String", "UPDATE_FEED", "\"$updateFeed\"")
        manifestPlaceholders["cleartext"] = updateFeed.startsWith("http://").toString()
        (project.findProperty("appIdSuffix") as String?)?.let { applicationIdSuffix = it }
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }

    signingConfigs {
        if (keystoreProps.getProperty("storeFile") != null) {
            create("release") {
                storeFile = file(keystoreProps.getProperty("storeFile"))
                storePassword = keystoreProps.getProperty("storePassword")
                keyAlias = keystoreProps.getProperty("keyAlias")
                keyPassword = keystoreProps.getProperty("keyPassword")
            }
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
            signingConfig = signingConfigs.findByName("release")
            // Phones only: keeps the MapLibre native libraries out of the APK for other ABIs.
            ndk { abiFilters += listOf("arm64-v8a", "armeabi-v7a") }
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    buildFeatures {
        buildConfig = true
    }
    packaging {
        resources { excludes += "/META-INF/{AL2.0,LGPL2.1}" }
    }
}

dependencies {
    implementation(libs.androidx.core)
    implementation(libs.play.services.location)
    implementation(libs.okhttp)
    implementation(libs.maplibre.android)

    testImplementation(libs.junit)
    testImplementation(libs.json)
}
