import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
}

val usb = providers.gradleProperty("runscopeUsb").orNull == "true"

android {
    if (usb) {
        listOf("debug", "release").forEach { variant ->
            sourceSets.getByName(variant).manifest.srcFile("src/usb/AndroidManifest.xml")
            sourceSets.getByName(variant).res.srcDir("src/usb/res")
        }
    }
    namespace = "app.runscope.mobile"
    compileSdk = 35

    defaultConfig {
        applicationId = if (usb) "app.runscope.mobile.usb" else "app.runscope.mobile"
        buildConfigField("boolean", "USB_ANALYSIS", usb.toString())
        minSdk = 26
        targetSdk = 35
        versionCode = 22
        versionName = "0.13.0"
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    buildFeatures {
        compose = true
        buildConfig = true
    }
}

kotlin {
    compilerOptions { jvmTarget.set(JvmTarget.JVM_17) }
}

dependencies {
    androidTestImplementation("androidx.test:runner:1.6.2")
    androidTestImplementation("androidx.test.ext:junit:1.2.1")
    testImplementation("junit:junit:4.13.2")
    testImplementation("org.json:json:20240303")
    implementation(platform("androidx.compose:compose-bom:2025.05.01"))
    implementation("androidx.activity:activity-compose:1.10.1")
    implementation("androidx.lifecycle:lifecycle-viewmodel-ktx:2.8.7")
    implementation("androidx.lifecycle:lifecycle-runtime-compose:2.8.7")
    implementation("androidx.compose.foundation:foundation")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.navigation:navigation-compose:2.8.9")
}
