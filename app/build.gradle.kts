import java.util.Properties

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.kotlin.serialization)
}
apply(from = rootProject.file("signing.gradle.kts"))
val signingProps = extra["myozaSigning"] as Properties
val secrets = extra["myozaSecrets"] as Properties
val myozaHome = extra["myozaHome"] as File
// Cloud accounts (Firebase Auth + Firestore). The real project's values live in ~/.myoza/firebase.properties
// (projectId, apiKey, appId). Without it: debug builds talk to the local Firebase emulator (demo project);
// release builds run in local-account mode (everything works on the device, nothing is synced).
val firebaseProps = Properties().apply { File(myozaHome, "firebase.properties").takeIf { it.exists() }?.inputStream()?.use { load(it) } }
fun fb(key: String) = firebaseProps.getProperty(key, "")

android {
    namespace = "app.myoza.phone"
    compileSdk { version = release(37) { minorApiLevel = 2 } }
    defaultConfig {
        applicationId = "app.myoza"
        minSdk = 30
        targetSdk = 37
        versionCode = 8
        versionName = "0.5.0"
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
        buildConfigField("String", "DEV_OPENAI_KEY", "\"\"")
        buildConfigField("String", "FIREBASE_PROJECT_ID", "\"${fb("projectId")}\"")
        buildConfigField("String", "FIREBASE_API_KEY", "\"${fb("apiKey")}\"")
        buildConfigField("String", "FIREBASE_APP_ID", "\"${fb("appId")}\"")
        buildConfigField("String", "FIREBASE_EMULATOR_HOST", "\"\"")
        // Google sign-in: the OAuth web client id of the Firebase project (blank = button hidden).
        buildConfigField("String", "GOOGLE_WEB_CLIENT_ID", "\"${fb("googleWebClientId")}\"")
    }
    // ML Kit pose detection ships ~20 MB of native code per CPU: build one APK per ABI
    // (arm64-v8a for phones, x86_64 for the emulator) instead of one fat APK.
    splits {
        abi {
            isEnable = true
            reset()
            include("arm64-v8a", "x86_64")
            isUniversalApk = false
        }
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
        debug {
            // Developer-only key for emulator testing; never present in release builds.
            buildConfigField("String", "DEV_OPENAI_KEY", "\"${secrets.getProperty("OPENAI_API_KEY", "")}\"")
            // No real project configured, or `-PfirebaseEmulator` given: use the Firebase Local Emulator Suite
            // (10.0.2.2 = host PC from the emulator), so automated tests never create accounts in production.
            if (fb("projectId").isBlank() || project.hasProperty("firebaseEmulator")) {
                buildConfigField("String", "FIREBASE_PROJECT_ID", "\"demo-myoza\"")
                buildConfigField("String", "FIREBASE_API_KEY", "\"demo-api-key\"")
                buildConfigField("String", "FIREBASE_APP_ID", "\"1:000000000000:android:0000000000000000\"")
                buildConfigField("String", "FIREBASE_EMULATOR_HOST", "\"${fb("emulatorHost").ifBlank { "10.0.2.2" }}\"")
            }
        }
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
    // Personal configuration lives outside the repository (~/.myoza/personal-assets) and is only
    // bundled into builds made on the owner's machine. Public builds simply omit it.
    val personalAssets = File(myozaHome, "personal-assets")
    if (personalAssets.exists()) sourceSets["main"].assets.srcDir(personalAssets)
    // Licensed RepDB catalogue + illustrations, generated outside the repo by scripts/import_repdb.py (never committed:
    // the licence forbids redistributing the dataset). Builds without it fall back to the curated exercises.
    File(myozaHome, "generated/repdb-assets").takeIf { it.exists() }?.let { sourceSets["main"].assets.srcDir(it) }
    // Generic food database (USDA FoodData Central + UK CoFID) built by scripts/build_foods.py.
    File(myozaHome, "generated/food-assets").takeIf { it.exists() }?.let { sourceSets["main"].assets.srcDir(it) }
    packaging { resources.excludes += setOf("/META-INF/{AL2.0,LGPL2.1}", "META-INF/LICENSE*", "META-INF/NOTICE*") }
}

dependencies {
    implementation(project(":core:domain"))
    implementation(project(":core:data"))
    implementation(project(":core:sync"))
    implementation(project(":core:designsystem"))
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.core.splashscreen)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.lifecycle.viewmodel.compose)
    implementation(libs.androidx.lifecycle.service)
    implementation(libs.androidx.navigation.compose)
    implementation(platform(libs.compose.bom))
    implementation(libs.compose.material3)
    implementation(libs.compose.material.icons)
    implementation(libs.compose.ui.tooling.preview)
    debugImplementation(libs.compose.ui.tooling)
    implementation(libs.okhttp)
    implementation(libs.work.runtime)
    implementation(libs.health.connect)
    implementation(libs.kotlinx.coroutines.play)
    implementation(platform(libs.firebase.bom))
    implementation(libs.firebase.auth)
    implementation(libs.androidx.credentials)
    implementation(libs.androidx.credentials.play)
    implementation(libs.googleid)
    implementation(libs.firebase.firestore)
    implementation(libs.mlkit.pose)
    implementation(libs.mlkit.subject.segmentation)
    implementation(libs.code.scanner)
    implementation(libs.mlkit.text)
    testImplementation(libs.junit)
    testImplementation(libs.truth)
    testImplementation(libs.okhttp.mockwebserver)
    testImplementation(libs.kotlinx.coroutines.test)
    androidTestImplementation(platform(libs.compose.bom))
    androidTestImplementation(libs.compose.ui.test.junit4)
    androidTestImplementation(libs.androidx.test.ext)
    androidTestImplementation(libs.androidx.test.runner)
    debugImplementation(libs.compose.ui.test.manifest)
}
