plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}

// Version and release signing: root build.gradle.kts.

val generateWebLocales by tasks.registering(Exec::class) {
    inputs.dir(rootProject.file("web-ui/locales"))
    inputs.file(rootProject.file("tools/build-web-locales.cjs"))
    outputs.files(rootProject.file("web-ui/locales.js"), file("src/main/res/xml/locales_config.xml"))
    commandLine("node", rootProject.file("tools/build-web-locales.cjs"))
}
tasks.named("preBuild") { dependsOn(generateWebLocales) }

android {
    namespace = "app.iptvplayer"
    compileSdk = 35

    defaultConfig {
        applicationId = "io.github.divarion_d.fervotv"
        minSdk = 21
        targetSdk = 35
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
        buildConfigField("boolean", "ENABLE_AUTOMATIC_UPDATE_CHECK", "true")
    }

    buildTypes {
        create("uiTest") {
            initWith(getByName("debug"))
            applicationIdSuffix = ".uitest"
            matchingFallbacks += listOf("debug")
            manifestPlaceholders["appLabel"] = "Fervo TV UI test"
            buildConfigField("boolean", "ENABLE_AUTOMATIC_UPDATE_CHECK", "false")
        }
    }
    testBuildType = "uiTest"

    sourceSets {
        getByName("main").assets.srcDir(rootProject.file("web-ui"))
        getByName("testDebug").java.srcDir("src/sharedUiTest/java")
        getByName("androidTest").java.srcDir("src/sharedUiTest/java")
    }

    androidResources {
        ignoreAssetsPattern = "!.svn:!.git:!.ds_store:!*.scc:.*:CVS:thumbs.db:picasa.ini:*~:tests"
    }

    buildFeatures {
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


    implementation("androidx.activity:activity-ktx:1.9.3")
    implementation("androidx.lifecycle:lifecycle-runtime-ktx:2.8.7")
    implementation("androidx.webkit:webkit:1.10.0") // Origin- and main-frame-scoped transport on API21–22.

    testImplementation("junit:junit:4.13.2") // NoUiTextInCodeTest
    add("testDebugImplementation", "org.robolectric:robolectric:4.14.1")
    add("testDebugImplementation", "androidx.room:room-runtime:2.6.1")

    androidTestImplementation("junit:junit:4.13.2")
    androidTestImplementation("androidx.room:room-runtime:2.6.1")
    androidTestImplementation("androidx.test.ext:junit:1.1.5")
    androidTestImplementation("androidx.test:runner:1.5.0")
    androidTestImplementation("androidx.test:core:1.5.0")
}
