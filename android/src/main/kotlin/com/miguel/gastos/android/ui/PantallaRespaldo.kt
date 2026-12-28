package com.miguel.gastos.android.ui

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.miguel.gastos.android.viewmodel.RespaldoViewModel
import java.io.OutputStream

/** Exportar y restaurar con el selector de archivos del sistema, sin permisos de almacenamiento. */
@Composable
fun PantallaRespaldo(viewModel: RespaldoViewModel, barra: @Composable () -> Unit) {
    val pendiente by viewModel.pendiente.collectAsStateWithLifecycle()
    val hayCopiaPrevia by viewModel.hayCopiaPrevia.collectAsStateWithLifecycle()
    val archivos = LocalContext.current.contentResolver

    val exportarJson = exportador("application/json", viewModel::exportarJson)
    val exportarBaseDatos = exportador("application/octet-stream", viewModel::exportarBaseDatos)
    val exportarCsv = exportador("text/csv", viewModel::exportarCsv)
    val elegir = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) viewModel.leer { archivos.openInputStream(uri) }
    }

    Pantalla("Respaldo", viewModel, barraInferior = barra) { margen ->
        Column(
            Modifier.fillMaxSize().padding(margen).verticalScroll(rememberScrollState()).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text("Guardar una copia", style = MaterialTheme.typography.titleMedium)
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
private fun exportador(tipo: String, exportar: (() -> OutputStream?) -> Unit): (String) -> Unit {
    val archivos = LocalContext.current.contentResolver
    val lanzador = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument(tipo)) { uri ->
        if (uri != null) exportar { archivos.openOutputStream(uri, "wt") }
    }
    return { nombre -> lanzador.launch(nombre) }
}
