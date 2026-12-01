plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
    id("com.google.devtools.ksp")
}

val runNumber = (System.getenv("GITHUB_RUN_NUMBER") ?: "1").toInt()

android {
    namespace = "com.veysel.kilotakip"
    compileSdk = 35

    defaultConfig {
        applicationId = "com.veysel.kilotakip"
        minSdk = 28
        targetSdk = 35
        versionCode = runNumber
        versionName = "0.1.$runNumber"
    }

    // Sabit imza: anahtar ilk GitHub Actions derlemesinde üretilir ve şifreli olarak repoya eklenir.
    // Şifresi yalnızca GitHub secret'ında (KEYSTORE_PASSWORD). Her APK aynı anahtarla imzalanır,
    // eskisinin üstüne kurulur, veriler silinmez.
    val ksPass = System.getenv("KEYSTORE_PASSWORD")
    val ksFile = file("kilotakip.keystore")
    val canSign = !ksPass.isNullOrEmpty() && ksFile.exists()
    signingConfigs {
        if (canSign) {
            create("sabit") {
                storeFile = ksFile
                storePassword = ksPass
                keyAlias = "kilotakip"
                keyPassword = ksPass
            }
        }
    }

    buildTypes {
        getByName("release") {
            isMinifyEnabled = false
            if (canSign) signingConfig = signingConfigs.getByName("sabit")
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions {
        jvmTarget = "17"
    }
    buildFeatures {
        compose = true
    }
    lint {
        checkReleaseBuilds = false
        abortOnError = false
    }
}

dependencies {
    val composeBom = platform("androidx.compose:compose-bom:2024.12.01")
    implementation(composeBom)
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.foundation:foundation")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.material:material-icons-core")

    implementation("androidx.core:core-ktx:1.15.0")
    implementation("androidx.activity:activity-compose:1.9.3")
    implementation("androidx.lifecycle:lifecycle-runtime-compose:2.8.7")
    implementation("androidx.lifecycle:lifecycle-runtime-ktx:2.8.7")

    implementation("androidx.room:room-runtime:2.6.1")
    implementation("androidx.room:room-ktx:2.6.1")
    ksp("androidx.room:room-compiler:2.6.1")

    implementation("androidx.datastore:datastore-preferences:1.1.1")
    implementation("androidx.work:work-runtime-ktx:2.10.0")
    implementation("androidx.glance:glance-appwidget:1.1.1")
    implementation("androidx.health.connect:connect-client:1.1.0-alpha11")

    testImplementation("junit:junit:4.13.2")
}
