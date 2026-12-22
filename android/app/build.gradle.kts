import java.io.File
import java.util.Properties

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.plugin.compose")
}

val versionProps = Properties().apply {
    val file = rootProject.file("version.properties")
    if (file.isFile) {
        file.inputStream().use { load(it) }
    }
}
val appVersionName = versionProps.getProperty("VERSION_NAME")?.trim().orEmpty().ifBlank { "1.0.0" }
val appVersionCode = versionProps.getProperty("VERSION_CODE")?.trim()?.toIntOrNull() ?: 100

val signingProps = Properties().apply {
    val file = rootProject.file("signing/signing.properties")
    if (file.isFile) {
        file.inputStream().use { load(it) }
    }
}
val releaseStorePath = System.getenv("GRADEBOOK_PERSONAL_KEYSTORE_PATH")?.trim().orEmpty()
    .ifBlank { signingProps.getProperty("storeFile")?.trim().orEmpty() }
val releaseStoreFile = releaseStorePath.takeIf { it.isNotBlank() }?.let { path ->
    val raw = File(path)
    if (raw.isAbsolute) raw else rootProject.file(path)
}
val releaseStorePassword = System.getenv("GRADEBOOK_PERSONAL_KEYSTORE_PASSWORD")?.trim().orEmpty()
    .ifBlank { signingProps.getProperty("storePassword")?.trim().orEmpty() }
val releaseKeyAlias = System.getenv("GRADEBOOK_PERSONAL_KEY_ALIAS")?.trim().orEmpty()
    .ifBlank { signingProps.getProperty("keyAlias")?.trim().orEmpty() }
val releaseKeyPassword = System.getenv("GRADEBOOK_PERSONAL_KEY_PASSWORD")?.trim().orEmpty()
    .ifBlank { signingProps.getProperty("keyPassword")?.trim().orEmpty() }
val hasReleaseSigning = releaseStoreFile != null
    && releaseStoreFile.isFile
    && releaseStorePassword.isNotBlank()
    && releaseKeyAlias.isNotBlank()
    && releaseKeyPassword.isNotBlank()

android {
    namespace = "cn.gradebook.personal"
    compileSdk = 36

    defaultConfig {
        applicationId = "cn.gradebook.personal"
        minSdk = 26
        targetSdk = 36
        versionCode = appVersionCode
        versionName = appVersionName
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
        val githubRepoProp = (project.findProperty("gradebook.githubRepo") as String?)?.trim().orEmpty()
            .ifBlank { "pengyuyan29/gradebook-personal" }
        buildConfigField("String", "GITHUB_REPO", "\"$githubRepoProp\"")
    }

    signingConfigs {
        if (hasReleaseSigning) {
            create("release") {
                storeFile = releaseStoreFile
                storePassword = releaseStorePassword
                keyAlias = releaseKeyAlias
                keyPassword = releaseKeyPassword
                enableV1Signing = true
                enableV2Signing = true
                enableV3Signing = true
            }
        }
    }

    buildFeatures { compose = true; buildConfig = true }
    compileOptions { sourceCompatibility = JavaVersion.VERSION_17; targetCompatibility = JavaVersion.VERSION_17 }

    buildTypes {
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
            if (hasReleaseSigning) {
                signingConfig = signingConfigs.getByName("release")
            }
        }
        debug {
            // 若本机已配置固定签名，调试构建默认也沿用一致签名（除非显式 -Pgradebook.useDefaultDebugKey=true）
            val useDefaultDebug = (project.findProperty("gradebook.useDefaultDebugKey") as String?)?.toBoolean() == true
            if (hasReleaseSigning && !useDefaultDebug) {
                signingConfig = signingConfigs.getByName("release")
            }
        }
    }

    testOptions { unitTests.isReturnDefaultValues = true }
}

gradle.taskGraph.whenReady {
    val wantsRelease = allTasks.any {
        it.name.contains("Release", ignoreCase = true) &&
            (it.name.startsWith("assemble") || it.name.startsWith("bundle") || it.name.startsWith("package"))
    }
    if (wantsRelease && !hasReleaseSigning) {
        throw GradleException(
            "拒绝打包未签名的正式版 APK：未找到固定签名密钥库。\n" +
                "请在 android/signing/signing.properties 配置正式密钥库，或通过环境变量 " +
                "GRADEBOOK_PERSONAL_KEYSTORE_PATH / GRADEBOOK_PERSONAL_KEYSTORE_PASSWORD / " +
                "GRADEBOOK_PERSONAL_KEY_ALIAS / GRADEBOOK_PERSONAL_KEY_PASSWORD 注入。"
        )
    }
}

dependencies {
    val composeBom = platform("androidx.compose:compose-bom:2024.12.01")
    implementation(composeBom)
    androidTestImplementation(composeBom)
    implementation("androidx.activity:activity-compose:1.10.1")
    implementation("androidx.lifecycle:lifecycle-runtime-compose:2.8.7")
    implementation("androidx.lifecycle:lifecycle-viewmodel-compose:2.8.7")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.material:material-icons-extended")
    implementation("androidx.compose.animation:animation")
    implementation("androidx.compose.ui:ui-tooling-preview")
    implementation("com.squareup.okhttp3:okhttp:4.12.0")
    debugImplementation("androidx.compose.ui:ui-tooling")
    debugImplementation("androidx.compose.ui:ui-test-manifest")
    testImplementation("junit:junit:4.13.2")
    testImplementation("org.json:json:20240303")
    testImplementation("com.squareup.okhttp3:mockwebserver:4.12.0")
    androidTestImplementation("androidx.test.ext:junit-ktx:1.2.1")
    androidTestImplementation("androidx.test:runner:1.6.2")
    androidTestImplementation("androidx.compose.ui:ui-test-junit4")
}
