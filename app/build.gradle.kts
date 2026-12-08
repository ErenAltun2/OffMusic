plugins {
    alias(libs.plugins.android.application)
}

android {
    namespace = "com.erenaltun.offmusic"
    compileSdk {
        version = release(37)
    }

    defaultConfig {
        applicationId = "com.erenaltun.offmusic"
        minSdk = 26
        targetSdk = 37
        versionCode = 1
        versionName = "1.0"

        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }

    buildTypes {
        release {
            optimization {
                enable = true
                packageScope = setOf("androidx.**", "kotlin.**", "kotlinx.**")
            }
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_11
        targetCompatibility = JavaVersion.VERSION_11
    }
}

dependencies {
    implementation(libs.activity.ktx)
    implementation(libs.appcompat)
    implementation(libs.constraintlayout)
    implementation(libs.material)
    testImplementation(libs.junit)
    androidTestImplementation(libs.espresso.core)
    androidTestImplementation(libs.ext.junit)

    // YouTube arama ve ses bağlantısı bulma
    implementation("com.github.TeamNewPipe:NewPipeExtractor:v0.26.5")
    // İnternet istekleri
    implementation("com.squareup.okhttp3:okhttp:4.12.0")
    // Listeler
    implementation("androidx.recyclerview:recyclerview:1.4.0")
    // Müzik çalar (arka planda çalma, bildirim, kilit ekranı kontrolleri)
    implementation("androidx.media3:media3-exoplayer:1.10.1")
    implementation("androidx.media3:media3-session:1.10.1")
    implementation("com.google.guava:guava:33.4.8-android")
}
