import java.util.Properties

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
}

android {
    namespace = "com.hydrabon.murekkep"
    compileSdk = 36

    defaultConfig {
        applicationId = "com.hydrabon.murekkep"
        minSdk = 30
        targetSdk = 36
        versionCode = 12
        versionName = "2.2.3"
    }

    // Uygulama içi güncelleme: anahtar ve sunucu adresi imza/guncelleme.properties'ten (repoda yok, gizli).
    // Dosya yoksa ya da anahtar boşsa özellik uygulamada tamamen gizlenir; derleme yine olur.
    val guncelleme = Properties().apply {
        file("../imza/guncelleme.properties").takeIf { it.isFile }?.reader(Charsets.UTF_8)?.use { load(it) }
    }
    fun bcDizgi(s: String) = "\"" + s.replace("\\", "\\\\").replace("\"", "\\\"") + "\""
    defaultConfig {
        buildConfigField("String", "GUNCELLEME_ANAHTAR", bcDizgi(guncelleme.getProperty("anahtar", "").trim()))
        buildConfigField("String", "GUNCELLEME_TABAN", bcDizgi(guncelleme.getProperty("taban", "").trim().trimEnd('/')))
    }

    // imza/murekkep.jks repoda yok (gizli). Yoksa debug imzasıyla derlenir; başkası kendi imzasını koyabilir.
    val imza = file("../imza/murekkep.jks")
    signingConfigs {
        if (imza.exists()) create("kendi") {
            storeFile = imza
            // Parolalar imza/guncelleme.properties dosyasından okunur (repoda yok).
            storePassword = guncelleme.getProperty("imzaParola", "")
            keyAlias = guncelleme.getProperty("imzaAlias", "murekkep")
            keyPassword = guncelleme.getProperty("imzaParola", "")
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"))
            signingConfig = signingConfigs.findByName("kendi") ?: signingConfigs.getByName("debug")
            // tablet arm64: sürüm APK'sı yalnız arm64 taşır (x86_64 el yazısı/ink kütüphaneleri ~10 MB'tı)
            ndk { abiFilters += "arm64-v8a" }
        }
        debug {
            signingConfigs.findByName("kendi")?.let { signingConfig = it }
            // x86_64 yalnız PC'deki emülatörde denemek için (debug)
            ndk { abiFilters += listOf("arm64-v8a", "x86_64") }
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    buildFeatures { compose = true; buildConfig = true }
    testOptions { unitTests.isReturnDefaultValues = true }
}

kotlin { jvmToolchain(17) }

dependencies {
    val ink = "1.0.0"
    implementation("androidx.ink:ink-nativeloader:$ink")
    implementation("androidx.ink:ink-authoring:$ink")
    implementation("androidx.ink:ink-brush:$ink")
    implementation("androidx.ink:ink-geometry:$ink")
    implementation("androidx.ink:ink-rendering:$ink")
    implementation("androidx.ink:ink-strokes:$ink")
    implementation("androidx.ink:ink-storage:$ink")

    implementation(platform("androidx.compose:compose-bom:2025.12.01"))
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.foundation:foundation")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.material:material-icons-extended")
    implementation("androidx.activity:activity-compose:1.12.4")
    implementation("androidx.core:core-ktx:1.17.0")
    implementation("androidx.lifecycle:lifecycle-runtime-ktx:2.9.4")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.10.2")
    // Temizleyici: haftalık/günlük arka plan taraması (yalnız sayar, bildirim atar)
    implementation("androidx.work:work-runtime-ktx:2.10.1")

    // El yazısını cihazda tanır (ücretsiz); dil modeli ilk kullanımda bir kez iner.
    implementation("com.google.mlkit:digital-ink-recognition:19.0.0")

    // Ses ve video oynatıcı (açık kaynak, Apache 2.0)
    implementation("androidx.media3:media3-exoplayer:1.5.1")
    implementation("androidx.media3:media3-ui:1.5.1")

    // yalnız birim testleri (APK'ya girmez)
    testImplementation("junit:junit:4.13.2")
}
