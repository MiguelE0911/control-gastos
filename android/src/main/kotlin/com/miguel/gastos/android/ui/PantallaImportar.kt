package com.miguel.gastos.android.ui

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.miguel.gastos.android.viewmodel.EstadoImportar
import com.miguel.gastos.android.viewmodel.ImportarViewModel
import com.miguel.gastos.importacion.CuentaArchivo
import com.miguel.gastos.importacion.DestinoCuenta
import com.miguel.gastos.importacion.VistaPreviaImportacion
import com.miguel.gastos.model.GrupoCuenta
import com.miguel.gastos.model.TipoMovimiento

@Composable
fun PantallaImportar(viewModel: ImportarViewModel, onVolver: () -> Unit) {
    val estado by viewModel.estado.collectAsStateWithLifecycle()
    val archivos = LocalContext.current.contentResolver
    val elegir = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) viewModel.leer { archivos.openInputStream(uri) }
    }

    Pantalla("Importar", viewModel, onVolver = onVolver) { margen ->
        Column(
            Modifier.fillMaxSize().padding(margen).imePadding().verticalScroll(rememberScrollState()).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            val vista = estado.vista
            val resultado = estado.resultado
            if (resultado != null) {
                Text("Importación terminada", style = MaterialTheme.typography.titleLarge)
                Text("Movimientos importados: ${resultado.importados}")
                if (resultado.omitidos > 0) Text("Omitidos porque ya estaban en la app: ${resultado.omitidos}")
                Button(onVolver, Modifier.fillMaxWidth()) { Text("Listo") }
            } else if (vista == null) {
                Text("En Money Manager, exporta tus datos a Excel y elige aquí el archivo .xlsx.")
                Text("Antes de importar verás un resumen. Repetir un archivo no duplica movimientos.")
            }
            OutlinedButton({ elegir.launch(arrayOf("*/*")) }, Modifier.fillMaxWidth(), enabled = !estado.ocupado) {
                Text(if (vista == null) "Elegir archivo" else "Elegir otro archivo")
            }
            if (estado.ocupado) CircularProgressIndicator()
            if (vista != null) VistaPrevia(vista, estado, viewModel)
        }
    }
}

@Composable
private fun VistaPrevia(vista: VistaPreviaImportacion, estado: EstadoImportar, viewModel: ImportarViewModel) {
    val nuevas = vista.cuentas.filter { it.existenteId == null }
    // Un valor por cuenta nueva; el grupo 0 significa que falta elegirlo.
    val destinos = remember(vista) {
        mutableStateMapOf<String, DestinoCuenta>().apply {
            nuevas.forEach { put(it.nombre, DestinoCuenta.Nueva(it.nombre, estado.grupos.singleOrNull()?.id ?: 0)) }
        }
    }
    var grupoPara by remember { mutableStateOf<String?>(null) }

    Text("Resumen del archivo", style = MaterialTheme.typography.titleMedium)
    Text("Del ${Fechas.formatear(vista.desde)} al ${Fechas.formatear(vista.hasta)}")
    listOf(
        TipoMovimiento.GASTO to "Gastos", TipoMovimiento.INGRESO to "Ingresos",
        TipoMovimiento.TRANSFERENCIA to "Transferencias", TipoMovimiento.AJUSTE to "Ajustes de saldo",
    ).forEach { (tipo, texto) -> vista.porTipo[tipo]?.let { Text("$texto: $it") } }
    if (vista.repetidos > 0) Text("Ya están en la app y se omitirán: ${vista.repetidos}")
    if (vista.categoriasNuevas.isNotEmpty()) Text("Categorías nuevas: ${vista.categoriasNuevas.joinToString()}")

    if (nuevas.isNotEmpty()) {
        Text("Cuentas nuevas", Modifier.padding(top = 8.dp), style = MaterialTheme.typography.titleMedium)
        nuevas.forEach { cuenta ->
            CuentaNueva(cuenta, destinos.getValue(cuenta.nombre), estado, { destinos[cuenta.nombre] = it }) {
                grupoPara = cuenta.nombre
            }
        }
    }
    val completo = destinos.values.all { it !is DestinoCuenta.Nueva || it.grupoId != 0L && it.nombre.isNotBlank() }
    if (!completo) Text("Elige un grupo y un nombre para cada cuenta nueva.")
    Button({ viewModel.importar(destinos.toMap()) }, Modifier.fillMaxWidth(), enabled = completo && !estado.ocupado) {
        Text("Importar")
    }

    grupoPara?.let { nombreCuenta ->
        DialogoNombre("Nuevo grupo", onGuardar = { nombre ->
            viewModel.escribir({ id: Long ->
                (destinos[nombreCuenta] as? DestinoCuenta.Nueva)?.let { destinos[nombreCuenta] = it.copy(grupoId = id) }
                grupoPara = null
            }) { grupos.insertar(GrupoCuenta(nombre)) }
        }, onCerrar = { grupoPara = null })
    }
}

@Composable
private fun CuentaNueva(
    cuenta: CuentaArchivo,
    destino: DestinoCuenta,
    estado: EstadoImportar,
    onCambiar: (DestinoCuenta) -> Unit,
    onNuevoGrupo: () -> Unit,
) = Card(Modifier.fillMaxWidth()) {
    Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text("${cuenta.nombre} (${cuenta.moneda})", style = MaterialTheme.typography.titleSmall)
        val compatibles = estado.cuentas.filter { it.moneda == cuenta.moneda }
        if (compatibles.isNotEmpty()) {
            Selector(
                etiqueta = "Guardar en",
                seleccion = (destino as? DestinoCuenta.Existente)?.let { d -> compatibles.find { it.id == d.id }?.nombre }
                    ?: "Cuenta nueva",
                opciones = compatibles.map { it.nombre },
                texto = { it },
                onElegir = { nombre -> onCambiar(DestinoCuenta.Existente(compatibles.first { it.nombre == nombre }.id)) },
                accion = "Cuenta nueva" to {
                    onCambiar(DestinoCuenta.Nueva(cuenta.nombre, estado.grupos.singleOrNull()?.id ?: 0))
                },
            )
        }
        if (destino is DestinoCuenta.Nueva) {
            OutlinedTextField(
                destino.nombre, { onCambiar(destino.copy(nombre = it)) }, Modifier.fillMaxWidth(),
                label = { Text("Nombre") }, singleLine = true,
            )
            Selector(
                "Grupo", estado.grupos.find { it.id == destino.grupoId }, estado.grupos, { it.nombre },
                { onCambiar(destino.copy(grupoId = it.id)) }, accion = "+ Crear grupo" to onNuevoGrupo,
            )
        }
    }
}
