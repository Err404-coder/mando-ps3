import java.util.Properties

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
}

// La clave de firma vive fuera del proyecto; local.properties (que no se sube) dice dónde con «firma=ruta».
// Sin ella, la versión «release» se compila sin firmar.
fun properties(file: File) = Properties().apply { if (file.exists()) file.reader().use { load(it) } }
val signingFile = properties(rootProject.file("local.properties")).getProperty("firma")?.let(::File)?.takeIf { it.exists() }

android {
    namespace = "com.ps3remote.app"
    compileSdk = 37

    defaultConfig {
        applicationId = "com.ps3remote.app"
        minSdk = 28 // Android 9: primera versión con BluetoothHidDevice
        targetSdk = 36
        versionCode = 1
        versionName = "1.0.0"
    }

    signingConfigs {
        if (signingFile != null) {
            val signing = properties(signingFile)
            create("release") {
                storeFile = signingFile.resolveSibling(signing.getProperty("archivo"))
                storePassword = signing.getProperty("clave")
                keyAlias = signing.getProperty("alias")
                keyPassword = signing.getProperty("clave")
            }
        }
    }

    buildTypes {
        release {
            signingConfig = signingConfigs.findByName("release")
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    buildFeatures {
        compose = true
    }
}

dependencies {
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.activity.compose)
    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.ui)
    implementation(libs.androidx.material3)

    testImplementation(libs.junit)
}
