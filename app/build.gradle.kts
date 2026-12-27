plugins {
    id("com.android.application") version "8.11.2"
    id("org.jetbrains.kotlin.android") version "2.0.21"
}

android {
    namespace = "io.github.l3utterfishlab.gesturezap"
    compileSdk = 36

    defaultConfig {
        applicationId = "io.github.l3utterfishlab.gesturezap"
        minSdk = 23
        targetSdk = 36
        versionCode = 20
        versionName = "1.2.3"
        buildConfigField("boolean", "DIAGNOSTIC", "true")
    }

    // Lists the translations in the system's language settings for each app (Android 13).
    androidResources {
        generateLocaleConfig = true
    }

    buildFeatures {
        buildConfig = true
    }

    // Set by the "Google Play" workflow. Without them, releases carry the test signature.
    val keyFile = System.getenv("GESTUREZAP_KEY_FILE")
    val keyPassword = System.getenv("GESTUREZAP_KEY_PASSWORD")
    if (keyFile != null) {
        signingConfigs.create("definitive") {
            storeFile = file(keyFile)
            storeType = "PKCS12"
            storePassword = keyPassword
            keyAlias = "gesturezap"
            this.keyPassword = keyPassword
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"))
            // Test signature. Published APKs are signed again with the definitive key: see FIRMA.md.
            signingConfig = signingConfigs.getByName(if (keyFile != null) "definitive" else "debug")
        }
    }

    flavorDimensions += "version"
    productFlavors {
        create("publica") { dimension = "version" }
        // Google Play: no coffee cup (Play does not allow links to other payment methods) and no diagnostic.
        create("play") {
            dimension = "version"
            buildConfigField("boolean", "DIAGNOSTIC", "false")
        }
        // Private builds live in src/personal, which is not in the repository.
        if (file("src/personal").exists()) {
            create("personal") {
                dimension = "version"
                applicationIdSuffix = ".personal"
            }
        }
    }

    // The dialogs in src/publica are the same in both versions; src/cafe is only for GitHub and Zapstore.
    sourceSets {
        getByName("publica") {
            java.srcDir("src/cafe/java")
            res.srcDir("src/cafe/res")
        }
        getByName("play") {
            java.srcDir("src/publica/java")
            res.srcDir("src/publica/res")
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
