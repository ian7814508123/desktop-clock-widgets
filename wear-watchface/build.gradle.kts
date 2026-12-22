plugins {
    alias(libs.plugins.android.application)
}

android {
    namespace = "com.ian.deskclockwidgets.watchface"
    compileSdk {
        version = release(37)
    }

    defaultConfig {
        applicationId = "com.ian.deskclockwidgets.watchface"
        minSdk = 33
        targetSdk = 34
        versionCode = providers.environmentVariable("APP_VERSION_CODE").orNull?.toIntOrNull() ?: 1
        versionName = providers.environmentVariable("APP_VERSION_NAME").orNull?.takeIf { it.isNotBlank() } ?: "1.0.0"
    }

    flavorDimensions += "wff"
    productFlavors {
        create("wff1") {
            dimension = "wff"
            minSdk = 33
            targetSdk = 34
            manifestPlaceholders["wffVersion"] = "1"
        }
        create("wff4") {
            dimension = "wff"
            minSdk = 36
            targetSdk = 36
            manifestPlaceholders["wffVersion"] = "4"
        }
    }

    signingConfigs {
        create("release") {
            val keystoreFile = file("../release.jks").takeIf { it.exists() }
                ?: file("../app/release.jks")
            if (keystoreFile.exists()) {
                storeFile = keystoreFile
                storePassword = providers.environmentVariable("KEYSTORE_PASSWORD").orNull
                keyAlias = providers.environmentVariable("KEY_ALIAS").orNull
                keyPassword = providers.environmentVariable("KEY_PASSWORD").orNull
            }
        }
    }

    buildTypes {
        release {
            // Watch Face Format (WFF) APK 必須為純資源包（hasCode=false），不可啟用 R8 程式碼壓縮
            isMinifyEnabled = false
            isShrinkResources = false
            val keystoreFile = file("../release.jks").takeIf { it.exists() }
                ?: file("../app/release.jks")
            if (keystoreFile.exists()) {
                signingConfig = signingConfigs.getByName("release")
            }
        }
    }
}

// WFF 錶面為純宣告式資源包（hasCode=false），僅於編譯／執行期 classpath 排除 AGP 9 內建自動引入的 kotlin-stdlib
// 以避免產生無用 classes.dex，避免誤刪 lintClassPath 導致 lintVitalAnalyzeRelease 崩潰
configurations.configureEach {
    if (name.endsWith("RuntimeClasspath") || name.endsWith("CompileClasspath")) {
        exclude(group = "org.jetbrains.kotlin")
    }
}
