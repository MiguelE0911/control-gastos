package com.miguel.gastos.android.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.List
import androidx.compose.material.icons.filled.AccountBox
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.miguel.gastos.android.Datos
import com.miguel.gastos.android.viewmodel.EstadoInicio
import com.miguel.gastos.android.viewmodel.InicioViewModel
import com.miguel.gastos.android.viewmodel.PantallaViewModel
import com.miguel.gastos.android.viewmodel.fabricaViewModels

private enum class Pestana(val titulo: String, val icono: ImageVector) {
    MOVIMIENTOS("Movimientos", Icons.AutoMirrored.Filled.List),
    CUENTAS("Cuentas", Icons.Filled.AccountBox),
    CATEGORIAS("Categorías", Icons.Filled.Star),
    RESPALDO("Respaldo", Icons.Filled.Settings),
}

private const val MOVIMIENTO = "movimiento"
private const val CUENTA = "cuenta"

/**
 * Raíz de la app. Los formularios se abren sobre las pestañas en una pila de textos `tipo:id:número`, que se
 * conserva al girar la pantalla; el id 0 indica un registro nuevo.
 */
@Composable
fun AppFinanzas(datos: Datos) {
    val fabrica = remember(datos) { fabricaViewModels(datos) }
    val inicio: InicioViewModel = viewModel(factory = fabrica)
    val estado by inicio.estado.collectAsStateWithLifecycle()
    var pestana by rememberSaveable { mutableStateOf(Pestana.MOVIMIENTOS) }
    var pila by rememberSaveable { mutableStateOf(emptyList<String>()) }
    var contador by rememberSaveable { mutableIntStateOf(0) }
    val estados = rememberSaveableStateHolder()

    fun abrir(tipo: String, id: Long) {
        contador++
        pila = pila + "$tipo:$id:$contador"
    }

    fun volver() {
        pila.lastOrNull()?.let(estados::removeState)
        pila = pila.dropLast(1)
    }

    BackHandler(enabled = pila.isNotEmpty()) { volver() }

    when (val e = estado) {
        EstadoInicio.Cargando -> Centrado { CircularProgressIndicator() }
        is EstadoInicio.Error -> Centrado { Text(e.mensaje, textAlign = TextAlign.Center) }
        else -> {
            val actual = pila.lastOrNull()
            // La clave única de cada entrada conserva lo escrito mientras otro formulario está encima.
            estados.SaveableStateProvider(actual ?: pestana.name) {
                val partes = actual?.split(":")
                val id = partes?.get(1)?.toLong() ?: 0
                when {
                    partes?.first() == MOVIMIENTO -> FormularioMovimiento(
                        id = id,
                        datos = datos,
                        viewModel = viewModel(factory = fabrica),
                        onNuevaCuenta = { abrir(CUENTA, 0) },
                        onVolver = ::volver,
                    )

                    partes?.first() == CUENTA -> FormularioCuenta(id, viewModel(factory = fabrica), ::volver)

                    e == EstadoInicio.Vacio && pestana != Pestana.RESPALDO -> Bienvenida(
                        onCrearCuenta = { abrir(CUENTA, 0) },
                        onRestaurar = { pestana = Pestana.RESPALDO },
                    )

                    else -> {
                        val barra = @Composable { BarraPestanas(pestana) { pestana = it } }
                        when (pestana) {
                            Pestana.MOVIMIENTOS ->
                                PantallaMovimientos(viewModel(factory = fabrica), barra) { abrir(MOVIMIENTO, it) }
                            Pestana.CUENTAS ->
                                PantallaCuentas(viewModel(factory = fabrica), barra) { abrir(CUENTA, it) }
                            Pestana.CATEGORIAS -> PantallaCategorias(viewModel(factory = fabrica), barra)
                            Pestana.RESPALDO -> PantallaRespaldo(viewModel(factory = fabrica), barra)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun BarraPestanas(actual: Pestana, onElegir: (Pestana) -> Unit) {
    NavigationBar {
        Pestana.entries.forEach {
            NavigationBarItem(
                selected = it == actual,
                onClick = { onElegir(it) },
                icon = { Icon(it.icono, contentDescription = null) },
                label = { Text(it.titulo, maxLines = 1) },
            )
        }
    }
}

@Composable
private fun Bienvenida(onCrearCuenta: () -> Unit, onRestaurar: () -> Unit) = Centrado {
    Text("Tus finanzas, desde cero", style = MaterialTheme.typography.headlineMedium, textAlign = TextAlign.Center)
    Text(
        "Crea una cuenta, como tu banco o tu efectivo, para empezar a registrar movimientos.",
        textAlign = TextAlign.Center,
    )
    Button(onClick = onCrearCuenta) { Text("Crear mi primera cuenta") }
    TextButton(onClick = onRestaurar) { Text("Restaurar un respaldo") }
}

@Composable
private fun Centrado(contenido: @Composable () -> Unit) {
    Scaffold { margen ->
        Box(Modifier.fillMaxSize().padding(margen).padding(24.dp), contentAlignment = Alignment.Center) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(16.dp),
            ) { contenido() }
        }
    }
}

/** Estructura común de las pantallas: título, mensajes del ViewModel y botón de añadir opcional. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun Pantalla(
    titulo: String,
    viewModel: PantallaViewModel,
    onVolver: (() -> Unit)? = null,
    barraInferior: @Composable () -> Unit = {},
    agregar: Pair<String, () -> Unit>? = null,
    acciones: @Composable () -> Unit = {},
    contenido: @Composable (PaddingValues) -> Unit,
) {
    val mensaje by viewModel.mensaje.collectAsStateWithLifecycle()
    val avisos = remember { SnackbarHostState() }
    LaunchedEffect(mensaje) {
        mensaje?.let {
            avisos.showSnackbar(it)
            viewModel.consumirMensaje()
        }
    }
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(titulo) },
                navigationIcon = {
                    if (onVolver != null) {
                        IconButton(onClick = onVolver) {
                            Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Volver")
                        }
                    }
                },
                actions = { acciones() },
            )
        },
        bottomBar = barraInferior,
        snackbarHost = { SnackbarHost(avisos) },
        floatingActionButton = {
            agregar?.let { (descripcion, ejecutar) ->
                FloatingActionButton(onClick = ejecutar) { Icon(Icons.Filled.Add, contentDescription = descripcion) }
            }
        },
        content = contenido,
    )
}
