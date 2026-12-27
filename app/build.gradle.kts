plugins {
    id("com.android.application") version "8.7.3"
    id("org.jetbrains.kotlin.android") version "2.0.21"
}

android {
    namespace = "io.github.l3utterfishlab.gesturezap"
    compileSdk = 35

    defaultConfig {
        applicationId = "io.github.l3utterfishlab.gesturezap"
        minSdk = 23
        targetSdk = 35
        versionCode = 19
        versionName = "1.2.2"
    }

    // Lists the translations in the system's language settings for each app (Android 13).
    androidResources {
        generateLocaleConfig = true
    }

    buildTypes {
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"))
            // Test signature. Published APKs are signed again with the definitive key: see FIRMA.md.
            signingConfig = signingConfigs.getByName("debug")
        }
    }

    flavorDimensions += "version"
    productFlavors {
        create("publica") { dimension = "version" }
        // Private builds live in src/personal, which is not in the repository.
        if (file("src/personal").exists()) {
            create("personal") {
                dimension = "version"
                applicationIdSuffix = ".personal"
            }
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions {
        jvmTarget = "17"
    }
}

dependencies {
    testImplementation("junit:junit:4.13.2")
}
