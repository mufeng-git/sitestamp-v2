plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.android)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.ksp)
}

android {
    namespace = "com.cscec.sitestamp"
    compileSdk = 35

    defaultConfig {
        applicationId = "com.cscec.sitestamp.v2"
        minSdk = 26
        targetSdk = 35
        versionCode = 2
        versionName = "2.0.0"
    }

    signingConfigs {
        create("release") {
            // 签名固定：默认复用本机 debug keystore（与已安装的调试包同签名，可直接覆盖安装）；
            // CI 通过环境变量注入解码后的 keystore 路径与口令。
            val ksPath = System.getenv("SITESTAMP_KEYSTORE_PATH")
                ?: (project.findProperty("SITESTAMP_KEYSTORE_PATH") as String?)
                ?: File(System.getProperty("user.home"), ".android/debug.keystore").absolutePath
            storeFile = file(ksPath)
            storePassword = System.getenv("SITESTAMP_KEYSTORE_PASSWORD")
                ?: (project.findProperty("SITESTAMP_KEYSTORE_PASSWORD") as String?)
                ?: "android"
            keyAlias = System.getenv("SITESTAMP_KEY_ALIAS")
                ?: (project.findProperty("SITESTAMP_KEY_ALIAS") as String?)
                ?: "androiddebugkey"
            keyPassword = System.getenv("SITESTAMP_KEY_PASSWORD")
                ?: (project.findProperty("SITESTAMP_KEY_PASSWORD") as String?)
                ?: "android"
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = false
            signingConfig = signingConfigs.getByName("release")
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
    testOptions {
        unitTests {
            isIncludeAndroidResources = true
            isReturnDefaultValues = true
        }
    }
}

ksp {
    arg("room.schemaLocation", "$projectDir/schemas")
}

dependencies {
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.lifecycle.runtime.ktx)
    implementation(libs.androidx.lifecycle.viewmodel.compose)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.activity.compose)

    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.compose.ui)
    implementation(libs.androidx.compose.ui.graphics)
    implementation(libs.androidx.compose.material3)
    implementation(libs.androidx.compose.material.icons.extended)
    implementation(libs.androidx.navigation.compose)

    implementation(libs.androidx.camera.core)
    implementation(libs.androidx.camera.camera2)
    implementation(libs.androidx.camera.lifecycle)
    implementation(libs.androidx.camera.view)

    implementation(libs.androidx.room.runtime)
    implementation(libs.androidx.room.ktx)
    ksp(libs.androidx.room.compiler)

    implementation(libs.androidx.datastore.preferences)
    implementation(libs.androidx.exifinterface)
    implementation(libs.coil.compose)
    implementation(libs.kotlinx.coroutines.android)

    testImplementation(libs.junit)
    testImplementation(libs.robolectric)
    testImplementation(libs.androidx.test.core)
    testImplementation(libs.kotlinx.coroutines.test)
}
