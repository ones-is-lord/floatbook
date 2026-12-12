plugins {
    id("com.android.application")
}

val releaseKeystoreFile = providers.environmentVariable("FLOATBOOK_KEYSTORE_FILE").orNull
val releaseKeystorePassword = providers.environmentVariable("FLOATBOOK_KEYSTORE_PASSWORD").orNull
val releaseKeyPassword = providers.environmentVariable("FLOATBOOK_KEY_PASSWORD").orNull
val releaseSigningConfigured = listOf(
    releaseKeystoreFile,
    releaseKeystorePassword,
    releaseKeyPassword
).all { !it.isNullOrBlank() }

android {
    namespace = "com.buddyapps.floatbook"
    compileSdk = 36
    buildToolsVersion = "36.0.0"

    defaultConfig {
        applicationId = "com.buddyapps.floatbook"
        minSdk = 26
        targetSdk = 36
        versionCode = 9
        versionName = "1.3.0"
    }

    buildFeatures {
        aidl = false
        buildConfig = true
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    signingConfigs {
        if (releaseSigningConfigured) {
            create("release") {
                storeFile = file(requireNotNull(releaseKeystoreFile))
                storePassword = requireNotNull(releaseKeystorePassword)
                keyAlias = "floatbook"
                keyPassword = requireNotNull(releaseKeyPassword)
            }
        }
    }

    buildTypes {
        getByName("release") {
            isMinifyEnabled = false
            if (releaseSigningConfigured) {
                signingConfig = signingConfigs.getByName("release")
            }
        }
    }
}

dependencies {
    implementation("dev.rikka.shizuku:api:13.1.5")
    implementation("dev.rikka.shizuku:provider:13.1.5")
}
