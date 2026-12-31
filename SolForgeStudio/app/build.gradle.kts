plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.android)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.google.services)
}

android {
    namespace = "com.solforge.studio"
    compileSdk = 35

    defaultConfig {
        applicationId = "com.solforge.studio"
        minSdk = 26
        targetSdk = 35
        versionCode = 1
        versionName = "2.0.0"

        buildConfigField("String", "SOLFORGE_API_BASE_URL", "\"https://ais-dev-ge4j5sdirmict2mam457m5-836441997526.us-east1.run.app\"")
        buildConfigField("String", "FIRESTORE_DATABASE_ID", "\"ai-studio-remixremixremixs-66a7af4c-9340-4d92-8f66-8c47bb92d8b0\"")
        buildConfigField("String", "GOOGLE_WEB_CLIENT_ID", "\"103358194435-q13tp2fm5ejmqhkbfnpobi1t7qkjm3k9.apps.googleusercontent.com\"")
    }

    buildTypes {
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    kotlinOptions {
        jvmTarget = "17"
    }

    buildFeatures {
        compose = true
        buildConfig = true
    }

    packaging {
        resources {
            pickFirsts += setOf(
                "META-INF/FastDoubleParser-*",
                "META-INF/io.netty.versions.properties"
            )
            excludes += setOf(
                "/META-INF/{AL2.0,LGPL2.1}",
                "META-INF/DISCLAIMER",
                "META-INF/DEPENDENCIES",
                "META-INF/INDEX.LIST",
                "META-INF/LICENSE*",
                "META-INF/NOTICE*"
            )
        }
    }
}

dependencies {
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.fragment.ktx)
    implementation(libs.androidx.lifecycle.runtime.ktx)
    implementation(libs.androidx.lifecycle.viewmodel.compose)
    implementation(libs.androidx.activity.compose)
    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.compose.ui)
    implementation(libs.androidx.compose.ui.graphics)
    implementation(libs.androidx.compose.ui.tooling.preview)
    implementation(libs.androidx.compose.material3)
    implementation(libs.androidx.compose.material.icons)
    implementation(libs.androidx.security.crypto)
    implementation(libs.androidx.biometric)
    implementation(libs.androidx.webkit)
    implementation(libs.androidx.credentials)
    implementation(libs.androidx.credentials.play.services)
    implementation(libs.google.identity.googleid)
    implementation(platform(libs.firebase.bom))
    implementation(libs.firebase.auth.ktx)
    implementation(libs.firebase.firestore.ktx)
    implementation(libs.kotlinx.coroutines.android)
    implementation(libs.kotlinx.coroutines.play.services)
    implementation(libs.okhttp)
    implementation(libs.web3j.core)
    implementation(libs.zxing.core)
}
