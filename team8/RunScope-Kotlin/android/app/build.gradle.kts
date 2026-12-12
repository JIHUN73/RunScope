import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
}

val teamHome = System.getenv("LOCALAPPDATA")?.let { "$it/RunScopeTeam" }
    ?: (System.getProperty("user.home") + "/Library/Application Support/RunScopeTeam")
val pairing = file(System.getenv("RUNSCOPE_PAIR_CERT") ?: "$teamHome/pair/server.crt")
val wifiAssets = tasks.register<Copy>("prepareWifiAssets") {
    from(pairing) { rename { "pc.crt" } }
    into(layout.buildDirectory.dir("generated/wifiAssets"))
}
tasks.named("preBuild") {
    dependsOn(wifiAssets)
    doFirst { check(pairing.isFile) { "Run wifi.py --prepare on the server PC first." } }
}

android {
    sourceSets["main"].assets.srcDir(layout.buildDirectory.dir("generated/wifiAssets"))
    namespace = "app.runscope.mobile"
    compileSdk = 36

    defaultConfig {
        applicationId = "app.runscope.mobile.team"
        minSdk = 26
        targetSdk = 36
        versionCode = 10
        versionName = "0.5.1"
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    buildFeatures { compose = true }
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
