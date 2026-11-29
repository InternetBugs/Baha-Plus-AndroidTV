plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}

val compileWebViewAdapters by tasks.registering(Exec::class) {
    val destination = layout.buildDirectory.dir("generated/webviewAssets")
    workingDir(rootProject.projectDir)
    commandLine("node", rootProject.file("tools/build-webview-adapters.cjs"), destination.get().asFile)
    inputs.dir("src/main/js/adapters")
    inputs.dir("src/main/js/compat")
    inputs.files(rootProject.files("tools/build-webview-adapters.cjs", "package.json", "package-lock.json"))
    outputs.dir(destination)
}
tasks.named("preBuild") {
    dependsOn(compileWebViewAdapters)
}

android {
    namespace = "app.bahaplus.tv"
    compileSdk = 36
    buildFeatures { buildConfig = true }
    sourceSets.getByName("main").assets.srcDir(compileWebViewAdapters)
    defaultConfig {
        applicationId = "app.bahaplus.tv"
        minSdk = 24
        targetSdk = 36
        versionCode = providers.gradleProperty("releaseVersionCode").orElse("9").get().toInt().also {
            require(it in 1..2100000000) { "releaseVersionCode must be between 1 and 2100000000" }
        }
        versionName = providers.gradleProperty("releaseVersionName").orElse("0.5.0").get()
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }
    buildTypes {
        create("nativeApi") {
            initWith(getByName("debug"))
            applicationIdSuffix = ".nativeapi"
            versionNameSuffix = "-native-api"
            matchingFallbacks += "debug"
        }
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    testOptions {
        unitTests.isReturnDefaultValues = true
        unitTests.isIncludeAndroidResources = true
    }
}

kotlin {
    compilerOptions {
        jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_17)
    }
}

dependencies {
    implementation("androidx.core:core:1.13.0")
    implementation("androidx.recyclerview:recyclerview:1.4.0")
    implementation("androidx.webkit:webkit:1.14.0")
    implementation("androidx.media3:media3-exoplayer:1.11.1")
    implementation("androidx.media3:media3-exoplayer-hls:1.11.1")
    implementation("androidx.media3:media3-ui:1.11.1")
    implementation("com.google.zxing:core:3.5.4")
    testImplementation("junit:junit:4.13.2")
    testImplementation("org.json:json:20250517")
    testImplementation("org.robolectric:robolectric:4.16.1")
}
