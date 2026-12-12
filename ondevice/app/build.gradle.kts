import java.security.MessageDigest
import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
}

val verifyAnalysisModels by tasks.registering {
    val assets = layout.projectDirectory.dir("src/main/assets")
    val checksum = rootProject.layout.projectDirectory.file("pose_landmarker_full.sha256")
    doLast {
        val pose = assets.file("pose.task").asFile
        val prepare = "저장소 최상위에서 python3 prepare.py (Windows는 py -3.13 prepare.py)를 실행하세요."
        if (!pose.isFile) {
            throw GradleException("온디바이스 분석 모델 pose.task가 없습니다. $prepare")
        }
        val hash = MessageDigest.getInstance("SHA-256").digest(pose.readBytes())
            .joinToString("") { "%02x".format(it) }
        if (hash != checksum.asFile.readText().trim()) {
            throw GradleException("pose.task 검증에 실패했습니다. 기존 파일을 다른 곳에 옮긴 뒤 $prepare")
        }
        for (name in listOf("stride.onnx", "stride.json")) {
            val file = assets.file(name).asFile
            if (!file.isFile || file.length() == 0L) {
                throw GradleException("필수 분석 파일이 없거나 비어 있습니다 ($name). 저장소에서 ondevice/app/src/main/assets/$name 파일을 복원하세요.")
            }
        }
    }
}

tasks.named("preBuild") { dependsOn(verifyAnalysisModels) }

android {
    ndkVersion = "29.0.14206865"
    externalNativeBuild { ndkBuild { path = file("src/main/jni/Android.mk") } }
    androidResources { noCompress += listOf("task","onnx") }
    namespace = "app.runscope.mobile"
    compileSdk = 36

    defaultConfig {
        applicationId = "app.runscope.mobile.ondevice"
        ndk { abiFilters += listOf("arm64-v8a", "x86_64") }
        minSdk = 26
        targetSdk = 36
        versionCode = 21
        versionName = "0.12.0"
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
    implementation("com.google.mediapipe:tasks-vision:0.10.32")
    implementation("com.microsoft.onnxruntime:onnxruntime-android:1.22.0")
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
