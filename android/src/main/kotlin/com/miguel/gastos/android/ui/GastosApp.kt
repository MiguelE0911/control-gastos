package com.miguel.gastos.android.ui

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.List
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.miguel.gastos.android.viewmodel.GastosViewModel
import com.miguel.gastos.model.Gasto
import com.miguel.gastos.respaldo.FormatoRespaldo

/** Destino del formulario dentro de la app. */
sealed interface FormTarget {
    data object Cerrado : FormTarget
    data object Nuevo : FormTarget
    data class Editar(val gasto: Gasto) : FormTarget
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun GastosApp(viewModel: GastosViewModel) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    var tab by remember { mutableStateOf(0) }
    var form by remember { mutableStateOf<FormTarget>(FormTarget.Cerrado) }
    var aEliminar by remember { mutableStateOf<Gasto?>(null) }
    var menuAbierto by remember { mutableStateOf(false) }
    val snackbar = remember { SnackbarHostState() }
    val contentResolver = LocalContext.current.contentResolver

    // Respaldo vía Storage Access Framework (sin permisos de almacenamiento).
    val exportarJson = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument(FormatoRespaldo.JSON.mimeType)
    ) { uri -> uri?.let { viewModel.exportar(FormatoRespaldo.JSON) { contentResolver.openOutputStream(it, "wt") } } }
    val exportarCsv = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument(FormatoRespaldo.CSV.mimeType)
    ) { uri -> uri?.let { viewModel.exportar(FormatoRespaldo.CSV) { contentResolver.openOutputStream(it, "wt") } } }
    val importar = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri -> uri?.let { viewModel.importar { contentResolver.openInputStream(it) } } }

    LaunchedEffect(state.mensaje) {
        state.mensaje?.let {
            snackbar.showSnackbar(it)
            viewModel.consumirMensaje()
        }
    }

    val mostrandoForm = form != FormTarget.Cerrado
    val titulo = when {
        form is FormTarget.Editar -> "Editar gasto"
        form is FormTarget.Nuevo -> "Nuevo gasto"
        tab == 0 -> "Gastos"
        else -> "Resumen"
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(titulo) },
                navigationIcon = {
                    if (mostrandoForm) {
                        IconButton(onClick = { form = FormTarget.Cerrado }) {
                            Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Volver")
                        }
                    }
                },
                actions = {
                    if (!mostrandoForm) {
                        IconButton(onClick = { menuAbierto = true }) {
                            Icon(Icons.Filled.MoreVert, contentDescription = "Respaldo")
                        }
                        DropdownMenu(expanded = menuAbierto, onDismissRequest = { menuAbierto = false }) {
                            DropdownMenuItem(
                                text = { Text("Exportar JSON") },
                                onClick = {
                                    menuAbierto = false
                                    exportarJson.launch(nombreRespaldo(FormatoRespaldo.JSON))
                                },
                            )
                            DropdownMenuItem(
                                text = { Text("Exportar CSV") },
                                onClick = {
                                    menuAbierto = false
                                    exportarCsv.launch(nombreRespaldo(FormatoRespaldo.CSV))
                                },
                            )
                            DropdownMenuItem(
                                text = { Text("Importar JSON/CSV") },
                                onClick = {
                                    menuAbierto = false
                                    importar.launch(TIPOS_IMPORTABLES)
                                },
                            )
                        }
                    }
                },
            )
        },
        bottomBar = {
            if (!mostrandoForm) {
                NavigationBar {
                    NavigationBarItem(
                        selected = tab == 0,
                        onClick = { tab = 0 },
                        icon = { Icon(Icons.AutoMirrored.Filled.List, contentDescription = null) },
                        label = { Text("Gastos") },
                    )
                    NavigationBarItem(
                        selected = tab == 1,
                        onClick = { tab = 1 },
                        icon = { Icon(Icons.Filled.Star, contentDescription = null) },
                        label = { Text("Resumen") },
                    )
                }
            }
        },
        snackbarHost = { SnackbarHost(snackbar) },
        floatingActionButton = {
            if (!mostrandoForm && tab == 0) {
                FloatingActionButton(onClick = { form = FormTarget.Nuevo }) {
                    Icon(Icons.Filled.Add, contentDescription = "Agregar gasto")
                }
            }
        },
    ) { padding ->
        Box(modifier = Modifier.fillMaxSize().padding(padding)) {
            when {
                mostrandoForm -> FormularioGastoContent(
                    gasto = (form as? FormTarget.Editar)?.gasto,
                    onGuardar = { gasto, esNuevo ->
                        viewModel.guardar(gasto, esNuevo)
                        form = FormTarget.Cerrado
                    },
                    onCancelar = { form = FormTarget.Cerrado },
                )

                tab == 0 -> ListaGastosContent(
                    state = state,
                    onEditar = { form = FormTarget.Editar(it) },
                    onEliminar = { aEliminar = it },
                    onTipo = viewModel::setTipo,
                    onPeriodo = viewModel::setPeriodo,
                    onBusqueda = viewModel::setBusqueda,
                    onLimpiarFiltros = viewModel::limpiarFiltros,
                )

                else -> ResumenContent(state = state)
            }
        }
    }

    aEliminar?.let { gasto ->
        AlertDialog(
            onDismissRequest = { aEliminar = null },
            title = { Text("Eliminar gasto") },
            text = { Text("¿Eliminar \"${gasto.descripcion}\"? Esta acción no se puede deshacer.") },
            confirmButton = {
                TextButton(onClick = {
                    viewModel.eliminar(gasto.id)
                    aEliminar = null
                }) { Text("Eliminar") }
            },
            dismissButton = {
                TextButton(onClick = { aEliminar = null }) { Text("Cancelar") }
            },
        )
    }
}

/** Tipos MIME aceptados al importar (algunos gestores de archivos etiquetan CSV como texto plano). */
private val TIPOS_IMPORTABLES = arrayOf(
    "application/json",
    "text/csv",
    "text/comma-separated-values",
    "text/plain",
    "application/octet-stream",
)

/** Nombre sugerido para el archivo de respaldo, p. ej. `gastos_2026-11-29.json`. */
private fun nombreRespaldo(formato: FormatoRespaldo): String =
    "gastos_${Fechas.hoy()}.${formato.extension}"
