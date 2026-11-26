import java.time.Duration
import java.util.Properties

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.plugin.compose")
    id("org.jetbrains.kotlin.plugin.serialization")
}

val liveTestProps = Properties().apply {
    val f = rootProject.file("local-test.properties")
    if (f.exists()) f.inputStream().use { load(it) }
}

fun liveTestValue(key: String, envKey: String): String {
    return System.getenv(envKey) ?: liveTestProps.getProperty(key) ?: ""
}

val clickVigiaKeystorePath = System.getenv("CLICK_VIGIA_KEYSTORE_PATH")
val clickVigiaStorePassword = System.getenv("CLICK_VIGIA_STORE_PASSWORD")
val clickVigiaKeyAlias = System.getenv("CLICK_VIGIA_KEY_ALIAS")
val clickVigiaKeyPassword = System.getenv("CLICK_VIGIA_KEY_PASSWORD")

val hasClickVigiaReleaseSigning = listOf(
    clickVigiaKeystorePath,
    clickVigiaStorePassword,
    clickVigiaKeyAlias,
    clickVigiaKeyPassword,
).all { !it.isNullOrBlank() }

android {
    namespace = "com.voidnullvalue.icseelocal"
    compileSdk = 36
    buildToolsVersion = "36.0.0"

    defaultConfig {
        applicationId = "com.clicktvdigital.vigia"
        minSdk = 26
        targetSdk = 36
        versionCode = 48
        versionName = "1.1.16-es.1"

        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"

        // Live-hardware test parameters. These are OPT-IN and never committed:
        // see local-test.properties.example / TESTING.md. Falls back to empty
        // strings so ordinary unit tests never touch real hardware.
        buildConfigField("String", "ICSEE_TEST_HOST", "\"${liveTestValue("ICSEE_TEST_HOST", "ICSEE_TEST_HOST")}\"")
        buildConfigField("String", "ICSEE_TEST_PORT", "\"${liveTestValue("ICSEE_TEST_PORT", "ICSEE_TEST_PORT")}\"")
        buildConfigField("String", "ICSEE_TEST_USERNAME", "\"${liveTestValue("ICSEE_TEST_USERNAME", "ICSEE_TEST_USERNAME")}\"")
        buildConfigField("String", "ICSEE_TEST_PASSWORD", "\"${liveTestValue("ICSEE_TEST_PASSWORD", "ICSEE_TEST_PASSWORD")}\"")
    }

    buildFeatures {
        compose = true
        buildConfig = true
    }

    // Cuatro perfiles de APK. Todos comparten applicationId y firma: se instalan
    // como actualización unos de otros (adb install -r) y conservan los datos.
    // Solo cambian la ABI nativa incluida y los ajustes por defecto de la interfaz.
    flavorDimensions += "perfil"
    productFlavors {
        create("tvFhd") {
            dimension = "perfil"
            ndk { abiFilters += "armeabi-v7a" }
            buildConfigField("String", "CLICK_PROFILE", "\"tv-fhd\"")
            buildConfigField("boolean", "PROFILE_TV", "true")
            buildConfigField("boolean", "PROFILE_LITE", "false")
        }
        create("tvboxHd") {
            dimension = "perfil"
            ndk { abiFilters += "armeabi-v7a" }
            buildConfigField("String", "CLICK_PROFILE", "\"tvbox-hd\"")
            buildConfigField("boolean", "PROFILE_TV", "true")
            buildConfigField("boolean", "PROFILE_LITE", "true")
        }
        create("phoneArm64") {
            dimension = "perfil"
            isDefault = true
            ndk { abiFilters += "arm64-v8a" }
            buildConfigField("String", "CLICK_PROFILE", "\"phone-arm64-v8a\"")
            buildConfigField("boolean", "PROFILE_TV", "false")
            buildConfigField("boolean", "PROFILE_LITE", "false")
        }
        create("phoneArmv7") {
            dimension = "perfil"
            ndk { abiFilters += "armeabi-v7a" }
            buildConfigField("String", "CLICK_PROFILE", "\"phone-armeabi-v7a\"")
            buildConfigField("boolean", "PROFILE_TV", "false")
            buildConfigField("boolean", "PROFILE_LITE", "true")
        }
    }

    signingConfigs {
        if (hasClickVigiaReleaseSigning) {
            create("clickVigiaRelease") {
                storeFile = file(clickVigiaKeystorePath!!)
                storePassword = clickVigiaStorePassword
                keyAlias = clickVigiaKeyAlias
                keyPassword = clickVigiaKeyPassword
            }
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = false
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
            // CLICK VIGIA Release: nunca usar firma debug.
            // GitHub Actions proporciona la firma permanente mediante Secrets.
            if (hasClickVigiaReleaseSigning) {
                signingConfig = signingConfigs.getByName("clickVigiaRelease")
            }
        }
        debug {
            isMinifyEnabled = false
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    packaging {
        resources {
            excludes += "/META-INF/{AL2.0,LGPL2.1}"
        }
    }

    testOptions {
        unitTests {
            isIncludeAndroidResources = true
            isReturnDefaultValues = true
        }
    }
}

dependencies {
    implementation(platform("androidx.compose:compose-bom:2026.06.00"))
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.ui:ui-graphics")
    implementation("androidx.compose.ui:ui-tooling-preview")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.material:material-icons-core")
    implementation("androidx.compose.material:material-icons-extended")
    implementation("androidx.activity:activity-compose:1.13.0")
    implementation("androidx.lifecycle:lifecycle-runtime-ktx:2.9.0")
    implementation("androidx.lifecycle:lifecycle-runtime-compose:2.9.0")
    implementation("androidx.lifecycle:lifecycle-viewmodel-compose:2.9.0")
    implementation("androidx.lifecycle:lifecycle-process:2.9.0")
    implementation("androidx.core:core-ktx:1.16.0")
    implementation("androidx.datastore:datastore-preferences:1.1.2")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.9.0")
    implementation("org.jetbrains.kotlinx:kotlinx-serialization-json:1.7.3")

    // Live video: this camera's DVRIP media channel (OPMonitor/msg 1412) claims
    // successfully but doesn't deliver media bytes (see PROTOCOL_STATUS.md). It
    // also exposes a standard RTSP/RTP stream (H.265 + PCMA) confirmed live
    // 2026-07-01 -- media3's RTSP extension handles that natively.
    implementation("androidx.media3:media3-exoplayer:1.10.0")
    implementation("androidx.media3:media3-exoplayer-rtsp:1.10.0")
    implementation("androidx.media3:media3-ui:1.10.0")

    debugImplementation("androidx.compose.ui:ui-tooling")
    debugImplementation("androidx.compose.ui:ui-test-manifest")

    testImplementation("junit:junit:4.13.2")
    testImplementation("org.jetbrains.kotlinx:kotlinx-coroutines-test:1.9.0")
    testImplementation("app.cash.turbine:turbine:1.2.0")

    androidTestImplementation("androidx.test.ext:junit:1.2.1")
    androidTestImplementation("androidx.test.espresso:espresso-core:3.6.1")
    androidTestImplementation(platform("androidx.compose:compose-bom:2026.06.00"))
    androidTestImplementation("androidx.compose.ui:ui-test-junit4")
}

// Pruebas unitarias: registrar cada test (para detectar cuál se cuelga en CI) y
// cortar la tarea si supera 10 minutos en lugar de agotar el tiempo del job.
tasks.withType<Test>().configureEach {
    timeout.set(Duration.ofMinutes(10))
    testLogging {
        events("started", "passed", "skipped", "failed")
        exceptionFormat = org.gradle.api.tasks.testing.logging.TestExceptionFormat.FULL
    }
}
