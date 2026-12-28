import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
    alias(libs.plugins.kotlin.multiplatform)
    alias(libs.plugins.kotlin.serialization)
    alias(libs.plugins.sqldelight)
    alias(libs.plugins.android.kmp.library)
}

kotlin {
    jvmToolchain(21)

    // Target JVM: ejecuta los tests rápido (jvmTest); hoy no hay app de escritorio.
    jvm()

    // Target Android: biblioteca KMP consumida por :android.
    // iOS fuera de alcance por decisión del proyecto.
    android {
        namespace = "com.miguel.gastos.shared"
        compileSdk = libs.versions.androidCompileSdk.get().toInt()
        minSdk = libs.versions.androidMinSdk.get().toInt()

        compilerOptions {
            jvmTarget.set(JvmTarget.JVM_11)
        }

        // Ejecuta también los tests de commonTest en la JVM local contra el target Android.
        withHostTest {}
    }

    sourceSets {
        // Código idéntico para JVM y Android que usa clases de Java (lector de .xlsx).
        jvmMain { kotlin.srcDir("src/jvmComun/kotlin") }
        androidMain { kotlin.srcDir("src/jvmComun/kotlin") }

        commonMain.dependencies {
            implementation(libs.kotlinx.coroutines.core)
            implementation(libs.kotlinx.datetime)
            implementation(libs.sqldelight.runtime)
            implementation(libs.kotlinx.serialization.json)
        }
        commonTest.dependencies {
            implementation(libs.kotlin.test)
        }
        jvmMain.dependencies {
            implementation(libs.sqldelight.sqlite.driver)
        }
        androidMain.dependencies {
            implementation(libs.sqldelight.android.driver)
        }
    }
}

sqldelight {
    databases {
        create("GastosDatabase") {
            packageName.set("com.miguel.gastos.db")
        }
    }
}
