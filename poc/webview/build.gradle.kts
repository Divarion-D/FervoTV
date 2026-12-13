plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}
android {
    namespace = "app.iptvplayer.pilot"
    compileSdk = 35
    defaultConfig {
        applicationId = "io.github.divarion_d.fervotv.uipilot"
        minSdk = 23
        targetSdk = 35
    }
    compileOptions { sourceCompatibility = JavaVersion.VERSION_17; targetCompatibility = JavaVersion.VERSION_17 }
    kotlinOptions { jvmTarget = "17" }
}
dependencies {
    implementation(project(":core"))
    implementation("androidx.room:room-runtime:2.6.1")
    implementation(files(rootProject.file("third_party/media3-ffmpeg/media3-decoder-ffmpeg-1.5.1.aar")))
}
