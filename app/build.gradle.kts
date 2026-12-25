plugins {
    id("com.android.application")
}

android {
    namespace = "com.example.rainradar"
    compileSdk = 34

    defaultConfig {
        applicationId = "com.example.rainradar"
        minSdk = 26
        targetSdk = 34
        versionCode = 1
        versionName = "1.0"
    }

    buildTypes {
        release {
            isMinifyEnabled = false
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
}

kotlin {
    compilerOptions {
        jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_17)
    }
}

dependencies {
    implementation("androidx.core:core-ktx:1.12.0")
    implementation("androidx.appcompat:appcompat:1.6.1")
    implementation("com.google.android.material:material:1.11.0")
    implementation("androidx.constraintlayout:constraintlayout:2.1.4")
    implementation("org.osmdroid:osmdroid-android:6.1.18")

    // Location wird für GPS benötigt
    implementation("com.google.android.gms:play-services-location:21.1.0")

    // Google Maps Implementation
    implementation("com.google.android.gms:play-services-maps:18.2.0")

    // WorkManager für periodische Hintergrund-Abfragen
    implementation("androidx.work:work-runtime-ktx:2.9.0")

    // Test-Bibliotheken
    testImplementation("junit:junit:4.13.2")
    androidTestImplementation("androidx.test.ext:junit:1.1.5")
    androidTestImplementation("androidx.test.espresso:espresso-core:3.5.1")
}