import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
}

android {
    namespace = "com.cw.remote.download.app"
    compileSdk = 37
    compileSdkMinor = 1

    defaultConfig {
        applicationId = "com.cw.remote.download.app"
        minSdk = 26
        targetSdk = 33
        versionCode = 2
        versionName = "1.1"

        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
        vectorDrawables {
            useSupportLibrary = true
        }
    }

    signingConfigs {
        create("release") {
            keyAlias = "key0"
            keyPassword = "2005120210"
            storeFile = file("../KeyStore.jks")
            storePassword = "2005120210"
        }
        getByName("debug") {
            keyAlias = "key0"
            keyPassword = "2005120210"
            storeFile = file("../KeyStore.jks")
            storePassword = "2005120210"
        }
    }

    buildTypes {
        debug {
            buildConfigField(type = "String", name = "BASE_URL", value = "\"https://19891030.xyz\"")
            buildConfigField(type = "String", name = "VERSION_JSON_PATH", value = "\"app1_version.json\"")
            signingConfig = signingConfigs.getByName("debug")
        }
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
            buildConfigField(type = "String", name = "BASE_URL", value = "\"https://19891030.xyz\"")
            buildConfigField(type = "String", name = "VERSION_JSON_PATH", value = "\"app1_version.json\"")
            signingConfig = signingConfigs.getByName("release")
        }
    }

    androidComponents.onVariants {
        it.outputs
            // default type don't have outputFileName field
            .all { output ->
                val dateFormat = SimpleDateFormat("yyyy-MM-dd_HHmmss", Locale.getDefault())
                val formattedDate = dateFormat.format(Date())
                val fileName = "RemoteDownload_vn${defaultConfig.versionName}_vc${defaultConfig.versionCode}_${formattedDate}_${it.buildType.toString()}.apk"
                output.outputFileName = fileName
                false
            }
    }

    packaging {
        resources {
            excludes += "/META-INF/{AL2.0,LGPL2.1}"
            excludes += "/META-INF/INDEX.LIST"
            excludes += "/META-INF/io.netty.versions.properties"
            excludes += "/META-INF/license/**"
            excludes += "/META-INF/native-image/**"
        }
    }
    buildFeatures {
        compose = true
        buildConfig = true
    }
}

kotlin {
    jvmToolchain(17)
}

dependencies {
    implementation(project(":updateLibrary"))
    implementation(project(":uiLibrary"))
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.core.splashscreen)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.lifecycle.viewmodel.ktx)
    implementation(libs.longan)
    implementation(libs.zxing.core)
    implementation(libs.ktor.server.core)
    implementation(libs.ktor.server.cio)
    implementation(libs.coil.compose)
    implementation(libs.coil.video)
    implementation(libs.androidx.media3.exoplayer)
    implementation(libs.androidx.media3.ui)

    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.compose.ui)
    implementation(libs.androidx.compose.ui.graphics)
    implementation(libs.androidx.compose.material3)
}
