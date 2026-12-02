import java.util.Properties

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.kotlin.serialization)
}
apply(from = rootProject.file("signing.gradle.kts"))
val signingProps = extra["myozaSigning"] as Properties
val myozaHome = extra["myozaHome"] as File

android {
    namespace = "app.myoza.wear"
    compileSdk { version = release(37) { minorApiLevel = 2 } }
    defaultConfig {
        // Must match the phone app's applicationId for the Wearable Data Layer.
        applicationId = "app.myoza"
        minSdk = 33
        targetSdk = 37
        versionCode = 8
        versionName = "0.5.0"
    }
    signingConfigs {
        create("release") {
            val store = signingProps.getProperty("storeFile")
            if (store != null) {
                storeFile = File(myozaHome, store)
                storePassword = signingProps.getProperty("storePassword")
                keyAlias = signingProps.getProperty("keyAlias")
                keyPassword = signingProps.getProperty("keyPassword")
            }
        }
    }
    buildTypes {
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
            if (signingProps.getProperty("storeFile") != null) signingConfig = signingConfigs.getByName("release")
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
    androidResources { generateLocaleConfig = true }
    // Licensed exercise catalogue (no images) generated outside the repo by scripts/import_repdb.py.
    File(myozaHome, "generated/repdb-wear").takeIf { it.exists() }?.let { sourceSets["main"].assets.srcDir(it) }
    packaging { resources.excludes += setOf("/META-INF/{AL2.0,LGPL2.1}", "META-INF/LICENSE*", "META-INF/NOTICE*") }
}

dependencies {
    implementation(project(":core:domain"))
    implementation(project(":core:sync"))
    implementation(project(":core:data"))
    implementation(project(":core:designsystem"))
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.lifecycle.viewmodel.compose)
    implementation(libs.androidx.lifecycle.service)
    implementation(platform(libs.compose.bom))
    implementation(libs.wear.compose.material3)
    implementation(libs.wear.compose.foundation)
    implementation(libs.wear.compose.navigation)
    implementation(libs.compose.material.icons)
    implementation(libs.wear.tiles)
    implementation(libs.wear.protolayout)
    implementation(libs.wear.protolayout.material3)
    implementation(libs.wear.protolayout.expression)
    implementation(libs.wear.complications)
    implementation(libs.wear.ongoing)
    implementation(libs.health.services)
    implementation(libs.datastore.preferences)
    implementation(libs.kotlinx.coroutines.play)
    implementation("com.google.guava:guava:33.5.0-android")
    implementation("androidx.concurrent:concurrent-futures-ktx:1.3.0")
    implementation("androidx.fragment:fragment-ktx:1.9.1")
    testImplementation(libs.junit)
    testImplementation(libs.truth)
}
