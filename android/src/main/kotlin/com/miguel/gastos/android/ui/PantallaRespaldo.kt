package com.miguel.gastos.android.ui

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.miguel.gastos.android.respaldo.EstadoRespaldo
import com.miguel.gastos.android.respaldo.Frecuencia
import com.miguel.gastos.android.viewmodel.RespaldoViewModel
import java.io.OutputStream

/** Exportar y restaurar con el selector de archivos del sistema, sin permisos de almacenamiento. */
@Composable
fun PantallaRespaldo(viewModel: RespaldoViewModel, onVolver: () -> Unit) {
    val pendiente by viewModel.pendiente.collectAsStateWithLifecycle()
    val hayCopiaPrevia by viewModel.hayCopiaPrevia.collectAsStateWithLifecycle()
    val estado by viewModel.estado.collectAsStateWithLifecycle()
    val archivos = LocalContext.current.contentResolver

    val exportarJson = exportador("application/json", viewModel::exportarJson)
    val exportarBaseDatos = exportador("application/octet-stream", viewModel::exportarBaseDatos)
    val exportarCsv = exportador("text/csv", viewModel::exportarCsv)
    val elegir = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) viewModel.leer { archivos.openInputStream(uri) }
    }

    Pantalla("Respaldo", viewModel, onVolver = onVolver) { margen ->
        Column(
            Modifier.fillMaxSize().padding(margen).verticalScroll(rememberScrollState()).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(
                estado.ultimo?.let { "Último respaldo: ${Fechas.momento(it)}" } ?: "Aún no has guardado ningún respaldo.",
                color = if (estado.antiguo(System.currentTimeMillis())) MaterialTheme.colorScheme.error
                else MaterialTheme.colorScheme.onSurface,
            )
            RespaldoPeriodico(estado, viewModel)
            Text("Guardar una copia", Modifier.padding(top = 16.dp), style = MaterialTheme.typography.titleMedium)
            Text("El respaldo contiene todos tus datos y se puede restaurar en otro teléfono.")
            Button({ exportarJson("finanzas_${Fechas.hoy()}.json") }, Modifier.fillMaxWidth()) { Text("Guardar respaldo") }
            OutlinedButton({ exportarBaseDatos("finanzas_${Fechas.hoy()}.db") }, Modifier.fillMaxWidth()) {
                Text("Copiar base de datos (.db)")
            }
            OutlinedButton({ exportarCsv("movimientos_${Fechas.hoy()}.csv") }, Modifier.fillMaxWidth()) {
                Text("Exportar movimientos (CSV)")
            }
            Text("Restaurar", Modifier.padding(top = 16.dp), style = MaterialTheme.typography.titleMedium)
            Text("Reemplaza todos los datos actuales por los del respaldo (archivo .json).")
            OutlinedButton({ elegir.launch(arrayOf("*/*")) }, Modifier.fillMaxWidth()) { Text("Elegir respaldo") }
            if (hayCopiaPrevia) {
                OutlinedButton(viewModel::leerCopiaPrevia, Modifier.fillMaxWidth()) {
                    Text("Volver a los datos anteriores")
                }
            }
        }
    }

    pendiente?.let {
        DialogoConfirmar(
            titulo = "Restaurar respaldo",
            texto = "Contiene ${it.numeroCuentas} cuentas y ${it.numeroMovimientos} movimientos. Reemplazará todos los " +
                "datos actuales; antes se guardará una copia en la app.",
            accion = "Restaurar",
            onConfirmar = viewModel::restaurar,
            onCerrar = viewModel::cancelar,
        )
    }
}

@Composable
private fun RespaldoPeriodico(estado: EstadoRespaldo, viewModel: RespaldoViewModel) {
    // Frecuencia que se activará cuando el usuario elija la carpeta.
    var pendiente by rememberSaveable { mutableStateOf<Frecuencia?>(null) }
    val elegirCarpeta = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri ->
        if (uri != null) viewModel.elegirCarpeta(uri, pendiente)
        pendiente = null
    }
    Text("Respaldo automático", Modifier.padding(top = 8.dp), style = MaterialTheme.typography.titleMedium)
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        listOf(Frecuencia.NUNCA to "Desactivado", Frecuencia.DIARIA to "Diario", Frecuencia.SEMANAL to "Semanal")
            .forEach { (frecuencia, texto) ->
                FilterChip(estado.frecuencia == frecuencia, {
                    if (frecuencia != Frecuencia.NUNCA && estado.carpeta == null) {
                        pendiente = frecuencia
                        elegirCarpeta.launch(null)
                    } else {
                        viewModel.elegirFrecuencia(frecuencia)
                    }
                }, { Text(texto) })
            }
    }
    estado.error?.let { Text("El último intento falló: $it", color = MaterialTheme.colorScheme.error) }
    if (estado.carpeta == null) {
        Text("Guarda copias en la carpeta que elijas, aunque la app esté cerrada.")
        return
    }
    Text("Carpeta: ${estado.carpeta}")
    Selector(
        "Copias que se conservan", estado.copias, listOf(5, 10, 20, 30), { it.toString() }, viewModel::elegirCopias,
    )
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        OutlinedButton({ elegirCarpeta.launch(null) }, Modifier.weight(1f)) { Text("Cambiar carpeta") }
        OutlinedButton(viewModel::respaldarAhora, Modifier.weight(1f)) { Text("Respaldar ahora") }
    }
}

@Composable
private fun exportador(tipo: String, exportar: (() -> OutputStream?) -> Unit): (String) -> Unit {
    val archivos = LocalContext.current.contentResolver
    val lanzador = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument(tipo)) { uri ->
        if (uri != null) exportar { archivos.openOutputStream(uri, "wt") }
    }
    return { nombre -> lanzador.launch(nombre) }
}
