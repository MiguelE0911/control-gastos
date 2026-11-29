# Control de Gastos Personales

Aplicación de control de gastos personales para **escritorio (JavaFX)** y **Android (Jetpack Compose)**,
con la lógica de negocio compartida en un módulo **Kotlin Multiplatform**.

## Tecnologías

- **Kotlin Multiplatform** (`:shared`, targets JVM + Android) + **Java 21** (escritorio)
- **JavaFX 21** — interfaz de escritorio
- **Jetpack Compose / Material 3** — interfaz Android
- **SQLDelight** — persistencia SQLite (un único archivo `.db`, sincronizable)
- **kotlinx-serialization** — respaldo JSON
- **Gradle Kotlin DSL** — build
- **JasperReports / OpenPDF** — reportes PDF (solo escritorio)

## Estructura del proyecto

```
control-gastos/
├── settings.gradle.kts
├── build.gradle.kts
├── gradle/libs.versions.toml
├── shared/                 # Módulo KMP: dominio + datos + lógica compartida
│   └── src/
│       ├── commonMain/kotlin/com/miguel/gastos/
│       │   ├── model/      # Gasto (sealed) y subtipos
│       │   ├── data/       # GastoRepository (SQLDelight)
│       │   ├── service/    # ReporteCalculator, FiltroGastos
│       │   ├── respaldo/   # RespaldoService (exportar/importar JSON y CSV)
│       │   └── config/     # Constantes comunes
│       ├── commonTest/     # Tests de lógica compartida (JVM + host Android)
│       ├── jvmMain/        # DriverFactory, ConfiguracionApp, ConversorFechas
│       ├── jvmTest/        # Tests de repositorio y configuración
│       └── androidMain/    # AndroidDriverFactory
├── desktop-javafx/         # UI de escritorio (FXML + controladores + reportes PDF)
└── android/                # App Android (Compose, MVVM)
```

## Cómo ejecutar

```bash
./gradlew :desktop-javafx:run          # escritorio
./gradlew :android:assembleDebug       # APK en android/build/outputs/apk/debug/
./gradlew :shared:allTests             # tests de la lógica compartida
```

## Base de datos y configuración (escritorio)

Por defecto la BD se guarda en `~/.control-gastos/control_gastos.db`. Para usar otra ubicación
(p. ej. una carpeta sincronizada con Syncthing o Dropbox) crea `~/.control-gastos/config.properties`:

```properties
# Archivo .db o carpeta (se usará <carpeta>/control_gastos.db). Se admite ~ al inicio.
db.ruta=~/Sync/gastos
```

También puede indicarse al arrancar, con prioridad sobre el archivo:

```bash
./gradlew :desktop-javafx:run -Dgastos.db.ruta=/ruta/a/gastos.db
```

La ruta activa se muestra bajo el título de la ventana principal.

En Android la BD vive en el almacenamiento interno de la app.

## Respaldo (exportar / importar)

- **Escritorio**: menú **💾 Respaldo** → *Exportar JSON*, *Exportar CSV* o *Importar JSON/CSV*.
- **Android**: menú **⋮** de la barra superior (usa el selector de archivos del sistema, sin permisos).

Formatos (UTF-8):

- **JSON**: `{"version": 1, "gastos": [{"tipo": "FIJO", "descripcion": "...", "monto": 800.0, "fecha": "2026-11-01", "diaPago": 1}, ...]}`
- **CSV** (RFC 4180, separador `,`):
  `tipo,descripcion,monto,fecha,dia_pago,subcategoria,es_recurrente` — `tipo` es `FIJO`, `VARIABLE` u `OCIO`,
  `fecha` en formato `AAAA-MM-DD`, `monto` con punto decimal y `es_recurrente` como `0`/`1`.

Al importar, el formato se detecta automáticamente y los gastos que ya existen (mismo tipo, descripción,
monto, fecha y detalle) se omiten, por lo que reimportar el mismo archivo no duplica datos. Si algún
registro es inválido no se importa nada y se indica la línea o el registro con el error.
