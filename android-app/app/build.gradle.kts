import java.util.Base64

plugins {
    id("com.android.application")
}

fun readShowerSecrets(): Pair<String, String> {
    // 云编译（GitHub Actions）经环境变量注入密钥；本地仍走反编译文件回退，行为不变。
    val envSecret = System.getenv("SHOWER_API_SECRET")
    val envLoc = System.getenv("SHOWER_LOCATION_SECRET")
    if (!envSecret.isNullOrBlank() && !envLoc.isNullOrBlank()) {
        return Pair(envSecret, envLoc)
    }
    val interceptorFile = rootProject.file("../local-artifacts/decompiled/clean-src/com/qiekj/user/http/interceptor/HeadInterceptor.java")
    if (!interceptorFile.exists()) {
        throw GradleException("缺少签名密钥来源文件: ${interceptorFile.absolutePath}")
    }
    val src = interceptorFile.readText(Charsets.UTF_8)
    val loc = Regex("LOCATION_SECRET\\s*=\\s*\"([^\"]+)\"").find(src)?.groupValues?.get(1)
        ?: throw GradleException("未能解析 LOCATION_SECRET")
    val b64 = Regex("Base64\\.decode\\(\"([^\"]+)\",\\s*0\\)").find(src)?.groupValues?.get(1)
        ?: throw GradleException("未能解析 Base64 密钥常量")
    val secret = String(Base64.getDecoder().decode(b64), Charsets.UTF_8)
    return Pair(secret, loc)
}

val secrets = readShowerSecrets()

android {
    namespace = "com.lite.shower"
    compileSdk = 37

    defaultConfig {
        applicationId = "com.lite.shower"
        minSdk = 26
        targetSdk = 35
        versionCode = 6
        versionName = "0.1.6"

        buildConfigField("String", "API_SECRET", "\"${secrets.first}\"")
        buildConfigField("String", "LOCATION_SECRET", "\"${secrets.second}\"")
    }

    buildFeatures {
        buildConfig = true
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
}

dependencies {
    implementation("com.squareup.okhttp3:okhttp:4.12.0")
    implementation("androidx.core:core-ktx:1.15.0")
    implementation("androidx.appcompat:appcompat:1.7.0")
    implementation("com.google.android.material:material:1.12.0")
    implementation("androidx.activity:activity:1.9.3")
    implementation("androidx.lifecycle:lifecycle-runtime-ktx:2.8.7")

    implementation("androidx.camera:camera-core:1.4.1")
    implementation("androidx.camera:camera-camera2:1.4.1")
    implementation("androidx.camera:camera-lifecycle:1.4.1")
    implementation("androidx.camera:camera-view:1.4.1")
    implementation("com.google.mlkit:barcode-scanning:17.3.0")

    implementation("androidx.webkit:webkit:1.12.1")
    testImplementation("junit:junit:4.13.2")
    testImplementation("org.jetbrains.kotlinx:kotlinx-coroutines-test:1.7.3")
    // T7 P2：JVM 单测需要真实 org.json（Android mockable jar 的 org.json 会抛 "not mocked"）；
    // 仅 test 作用域，不进 APK；com.vaadin.external.google:android-json 的 JSONObject 键序为 HashMap，
    // 与真机 Android org.json（LinkedHashMap 插入序）不同，仅用于单测，键序断言不得依赖它。
    testImplementation("com.vaadin.external.google:android-json:0.0.20131108.vaadin1")
}
