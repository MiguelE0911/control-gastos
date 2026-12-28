import java.util.Properties

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.compose.compiler)
}

// Ruta y contraseñas de la clave definitiva (archivo local, ignorado por git). Sin él, el release queda sin firmar.
val claveFirma = Properties().apply {
    val archivo = rootProject.file("keystore.properties")
    if (archivo.exists()) archivo.inputStream().use(::load)
}

android {
    namespace = "com.miguel.gastos.android"
    compileSdk = libs.versions.androidCompileSdk.get().toInt()

    defaultConfig {
        applicationId = "com.miguel.gastos"
        minSdk = libs.versions.androidMinSdk.get().toInt()
        targetSdk = libs.versions.androidCompileSdk.get().toInt()
        versionCode = 1
        versionName = "1.0"
    }

    if (!claveFirma.isEmpty) {
        signingConfigs.create("definitiva") {
            storeFile = file(claveFirma.getProperty("archivo"))
            storePassword = claveFirma.getProperty("contrasena")
            keyAlias = claveFirma.getProperty("alias")
            keyPassword = claveFirma.getProperty("contrasena")
        }
        buildTypes.getByName("release") { signingConfig = signingConfigs.getByName("definitiva") }
    }

    buildTypes {
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
        }
        // Optimizada como la definitiva pero con la firma de depuración: es la que se instala para probar.
        create("prueba") {
            initWith(getByName("release"))
            signingConfig = signingConfigs.getByName("debug")
            matchingFallbacks += "release"
        }
    }

    buildFeatures {
        compose = true
    }

    // Con el Kotlin integrado de AGP 9, `kotlin.compilerOptions.jvmTarget`
    // toma por defecto el valor de `targetCompatibility`.
    testOptions.unitTests.isIncludeAndroidResources = true

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_11
        targetCompatibility = JavaVersion.VERSION_11
    }
}

dependencies {
    // Lógica compartida (dominio + repositorio SQLDelight)
    implementation(project(":shared"))
    // Tipos que forman parte de la API pública del dominio/repositorio
    implementation(libs.kotlinx.coroutines.core)
    implementation(libs.kotlinx.datetime)
    implementation(libs.sqldelight.runtime)

    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.lifecycle.viewmodel.compose)
    implementation(libs.androidx.navigation.compose)
    implementation(libs.androidx.work.runtime)
    implementation(libs.androidx.biometric)
    implementation(libs.androidx.fragment)

    implementation(platform(libs.compose.bom))
    implementation(libs.compose.ui)
    implementation(libs.compose.ui.graphics)
    implementation(libs.compose.ui.tooling.preview)
    implementation(libs.compose.material3)
    implementation(libs.compose.material.icons.core)

    debugImplementation(libs.compose.ui.tooling)

    // Tests de interfaz con Robolectric, sin emulador.
    testImplementation(platform(libs.compose.bom))
    testImplementation(libs.compose.ui.test.junit4)
    testImplementation(libs.robolectric)
    testImplementation(libs.junit4)
    debugImplementation(libs.compose.ui.test.manifest)

    // Las pruebas de la capa compartida viven en :shared (commonTest/jvmTest).
}
