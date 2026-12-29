# Vuelto

App personal de finanzas para **Android**: gastos, ingresos, transferencias y ajustes en cuentas propias, con
categorías y subcategorías. La lógica vive en un módulo **Kotlin Multiplatform** y los datos en un único archivo
**SQLite** dentro del dispositivo, sin anuncios ni servidores.

La app arranca vacía: cuentas, grupos y categorías los crea el usuario.

## Descarga

**[Descargar el APK](https://github.com/MiguelE0911/vuelto/releases/latest/download/vuelto.apk)** (Android 7.0 o
posterior). Al instalarlo, Android puede pedir permiso para instalar apps de origen desconocido.

Todas las versiones están en [Releases](https://github.com/MiguelE0911/vuelto/releases).

## Tecnologías

- **Kotlin Multiplatform** (`:shared`, targets JVM y Android)
- **Jetpack Compose / Material 3** (`:android`)
- **SQLDelight**: persistencia SQLite
- **kotlinx-serialization**: respaldo JSON
- **Gradle Kotlin DSL** con catálogo de versiones

## Estructura

```
vuelto/
├── shared/           # Dominio, base de datos, reglas, cálculos y respaldo
│   └── src/
│       ├── commonMain/   # Código común y esquema SQLDelight
│       ├── commonTest/   # Tests comunes (JVM y host Android)
│       ├── jvmMain/      # Driver JDBC (tests)
│       ├── jvmTest/      # Tests con SQLite
│       └── androidMain/  # Driver de Android
├── android/          # App Android (Compose, MVVM)
└── desktop-javafx/   # Congelado, fuera del build
```

La última versión con escritorio JavaFX está en la etiqueta `v1-javafx`.

## Cómo compilar

Requiere JDK 21 y el SDK de Android (`platforms/android-37.0`, `build-tools/37.0.0`).

```bash
./gradlew :shared:allTests          # tests de la lógica compartida
./gradlew :android:assembleDebug    # APK en android/build/outputs/apk/debug/
./gradlew build                     # todo, incluidos lint y release
```

## Licencia

[MIT](LICENSE). Hecho por [Miguel Aparicio](https://portfolio-miguel-aparicio.vercel.app/).
