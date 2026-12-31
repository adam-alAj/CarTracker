plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}

android {
    namespace = "com.cartracker"
    compileSdk = 35

    defaultConfig {
        applicationId = "com.cartracker"
        minSdk = 29
        targetSdk = 35
        versionCode = 1
        versionName = "1.0"
        // Both values are public by design. Per-device secrets are entered on the phone.
        buildConfigField("String", "SUPABASE_URL", "\"https://bqfajpftoltnlmnswyqd.supabase.co\"")
        buildConfigField("String", "SUPABASE_KEY", "\"sb_publishable_h8wBkM92aRg9HW94_Kco2g_yPziKY0a\"")
    }
    buildFeatures { buildConfig = true }
    buildTypes {
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"))
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions { jvmTarget = "17" }
}

dependencies {
    testImplementation("junit:junit:4.13.2")
}
