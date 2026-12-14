import java.util.Properties

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.plugin.compose")
    id("com.google.devtools.ksp")
    id("androidx.room")
}

// 릴리스 서명은 로컬 keystore.properties(저장소에 포함하지 않음)로 설정한다 (Play App Signing 전제).
// keystore.properties가 없으면 release 서명이 비활성화된다(로컬 빌드용).
val keystoreProperties = Properties()
val keystorePropertiesFile = rootProject.file("keystore.properties")
if (keystorePropertiesFile.exists()) {
    keystorePropertiesFile.inputStream().use(keystoreProperties::load)
}
fun signingProp(key: String): String? =
    keystoreProperties.getProperty(key)?.takeIf { it.isNotBlank() }

val hasReleaseSigning = signingProp("storeFile") != null

// versionCode를 커밋 개수 기반으로 자동 증가(+100 오프셋).
// 주의: rebase 등으로 히스토리를 줄이면 값이 낮아진다(Play는 단조 증가만 허용).
fun gitCommitCount(): Int {
    val count = runCatching {
        ProcessBuilder("git", "rev-list", "--count", "HEAD")
            .directory(rootDir)
            .start()
            .inputStream.bufferedReader().readText().trim().toInt()
    }.getOrNull()
    return checkNotNull(count) { "git rev-list --count 실패 — git 저장소 루트에서 빌드해야 versionCode를 만들 수 있음" }
}

android {
    namespace = "dev.wonjin.filmroll"
    compileSdk = 37

    defaultConfig {
        applicationId = "dev.wonjin.filmroll"
        minSdk = 26
        targetSdk = 37
        versionCode = gitCommitCount() + 100
        versionName = "0.1.1"
        vectorDrawables {
            useSupportLibrary = true
        }
    }

    signingConfigs {
        if (hasReleaseSigning) {
            create("release") {
                storeFile = rootProject.file(signingProp("storeFile")!!)
                storePassword = signingProp("storePassword")
                keyAlias = signingProp("keyAlias")
                keyPassword = signingProp("keyPassword")
            }
        }
    }

    buildFeatures {
        buildConfig = true
        compose = true
    }

    buildTypes {
        release {
            isMinifyEnabled = true
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
            if (hasReleaseSigning) {
                signingConfig = signingConfigs.getByName("release")
            }
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    kotlin {
        compilerOptions {
            jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_17)
        }
    }

    packaging {
        resources {
            excludes += setOf(
                "META-INF/DEPENDENCIES",
                "META-INF/LICENSE",
                "META-INF/LICENSE.md",
                "META-INF/NOTICE"
            )
        }
    }
}

room {
    schemaDirectory("$projectDir/schemas")
}

dependencies {
    val composeBom = platform("androidx.compose:compose-bom:2025.05.00")
    implementation(composeBom)

    implementation("androidx.core:core-ktx:1.13.1")
    implementation("androidx.activity:activity-compose:1.9.0")
    implementation("androidx.lifecycle:lifecycle-runtime-ktx:2.10.0")
    implementation("androidx.lifecycle:lifecycle-viewmodel-compose:2.10.0")
    implementation("androidx.lifecycle:lifecycle-runtime-compose:2.10.0")

    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.ui:ui-tooling-preview")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.material:material-icons-extended")

    // Navigation
    implementation("androidx.navigation:navigation-compose:2.10.0")

    // CameraX — 뷰파인더 실시간 미리보기 + 사진 촬영
    val camerax = "1.4.2"
    implementation("androidx.camera:camera-core:$camerax")
    implementation("androidx.camera:camera-camera2:$camerax")
    implementation("androidx.camera:camera-lifecycle:$camerax")
    implementation("androidx.camera:camera-view:$camerax")

    // Room — 필름롤/사진 메타데이터
    implementation("androidx.room:room-runtime:2.8.4")
    implementation("androidx.room:room-ktx:2.8.4")
    ksp("androidx.room:room-compiler:2.8.4")

    // DataStore — Pro 구매 상태 등 로컬 설정
    implementation("androidx.datastore:datastore-preferences:1.2.1")

    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.8.1")

    // 결제 / 광고
    implementation("com.android.billingclient:billing-ktx:8.3.0")
    implementation("com.google.android.gms:play-services-ads:25.4.0")
    implementation("com.google.android.play:review-ktx:2.0.2")

    // EXIF 방향 읽기 (촬영 사진 회전 보정)
    implementation("androidx.exifinterface:exifinterface:1.3.7")

    testImplementation("junit:junit:4.13.2")
    testImplementation("org.jetbrains.kotlinx:kotlinx-coroutines-test:1.8.1")
    debugImplementation("androidx.compose.ui:ui-tooling")
}