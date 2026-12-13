plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
}

// Version and release signing: root build.gradle.kts.
val webUiOverride = providers.gradleProperty("fervoWebUi").orNull?.toBooleanStrict()

android {
    namespace = "app.iptvplayer"
    compileSdk = 35

    defaultConfig {
        applicationId = "io.github.divarion_d.fervotv"
        minSdk = 21
        targetSdk = 35
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
        buildConfigField("boolean", "ENABLE_AUTOMATIC_UPDATE_CHECK", "true")
        buildConfigField("boolean", "ENABLE_WEB_UI", (webUiOverride ?: false).toString())
    }

    buildTypes {
        getByName("debug") {
            buildConfigField("boolean", "ENABLE_WEB_UI", (webUiOverride ?: true).toString())
        }
        create("uiTest") {
            initWith(getByName("debug"))
            applicationIdSuffix = ".uitest"
            matchingFallbacks += listOf("debug")
            manifestPlaceholders["appLabel"] = "Fervo TV UI test"
            buildConfigField("boolean", "ENABLE_AUTOMATIC_UPDATE_CHECK", "false")
            buildConfigField("boolean", "ENABLE_WEB_UI", "false")
        }
    }
    testBuildType = "uiTest"

    sourceSets {
        if (webUiOverride != false) getByName("debug").assets.srcDir(rootProject.file("web-ui"))
        if (webUiOverride == true) getByName("release").assets.srcDir(rootProject.file("web-ui"))
        getByName("testDebug").java.srcDir("src/sharedUiTest/java")
        getByName("androidTest").java.srcDir("src/sharedUiTest/java")
    }

    buildFeatures {
        compose = true
        buildConfig = true
    }
    testOptions.unitTests.isIncludeAndroidResources = true
    testOptions.unitTests.all {
        it.maxHeapSize = "512m"
        it.maxParallelForks = 1
    }
    // UI-022: the language is switched inside the app, so every translation must be in the APK, not in Play splits.
    bundle { language { enableSplit = false } }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions { jvmTarget = "17" }
}

dependencies {
    implementation(project(":core"))
    implementation(files(rootProject.file("third_party/media3-ffmpeg/media3-decoder-ffmpeg-1.5.1.aar")))

    implementation(platform("androidx.compose:compose-bom:2024.12.01"))
    implementation("androidx.compose.material3:material3")
    implementation("androidx.activity:activity-compose:1.9.3")
    implementation("androidx.lifecycle:lifecycle-runtime-compose:2.8.7")
    implementation("io.coil-kt:coil-compose:2.7.0") // channel logos: memory + disk cache
    implementation("androidx.paging:paging-compose:3.3.5") // channel grid straight from the database

    testImplementation("junit:junit:4.13.2") // NoUiTextInCodeTest
    add("testDebugImplementation", "org.robolectric:robolectric:4.14.1")
    add("testDebugImplementation", "androidx.room:room-runtime:2.6.1")
    add("testDebugImplementation", "androidx.compose.ui:ui-test-junit4")
    debugImplementation("androidx.compose.ui:ui-test-manifest")
    add("uiTestImplementation", "androidx.compose.ui:ui-test-manifest")

    androidTestImplementation("junit:junit:4.13.2")
    androidTestImplementation(platform("androidx.compose:compose-bom:2024.12.01"))
    androidTestImplementation("androidx.compose.ui:ui-test-junit4")
    androidTestImplementation("androidx.room:room-runtime:2.6.1")
    androidTestImplementation("androidx.test.ext:junit:1.1.5")
    androidTestImplementation("androidx.test:runner:1.5.0")
}
