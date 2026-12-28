package com.miguel.gastos.android.ui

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
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavBackStackEntry
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.miguel.gastos.android.Datos
import com.miguel.gastos.android.respaldo.RespaldoAutomatico
import com.miguel.gastos.android.seguridad.Bloqueo
import com.miguel.gastos.android.ui.theme.GastosTheme
import com.miguel.gastos.android.viewmodel.AjustesViewModel
import com.miguel.gastos.android.viewmodel.EstadoInicio
import com.miguel.gastos.android.viewmodel.InicioViewModel
import com.miguel.gastos.android.viewmodel.PantallaViewModel
import com.miguel.gastos.android.viewmodel.fabricaViewModels
import com.miguel.gastos.model.Movimiento
import com.miguel.gastos.model.TipoMovimiento

private enum class Pestana(val ruta: String, val titulo: String, val icono: ImageVector) {
    MOVIMIENTOS("movimientos", "Movimientos", Icons.AutoMirrored.Filled.List),
    CUENTAS("cuentas", "Cuentas", Icons.Filled.AccountBox),
    AJUSTES("ajustes", "Ajustes", Icons.Filled.Settings),
}

private const val MOVIMIENTO = "movimiento"
private const val EDITAR_CUENTA = "editar-cuenta"
private const val DETALLE_CUENTA = "cuenta"
private const val CATEGORIAS = "categorias"
private const val RESPALDO = "respaldo"
private const val IMPORTAR = "importar"
private const val BUSCAR = "buscar"
private const val SEGURIDAD = "seguridad"
private const val APARIENCIA = "apariencia"

/** Raíz de la app. En las rutas con id, el 0 indica un registro nuevo. */
@Composable
fun AppFinanzas(datos: Datos, respaldo: RespaldoAutomatico, bloqueo: Bloqueo) {
    val fabrica = remember(datos, respaldo) { fabricaViewModels(datos, respaldo) }
    val inicio: InicioViewModel = viewModel(factory = fabrica)
    val ajustes: AjustesViewModel = viewModel(factory = fabrica)
    val estado by inicio.estado.collectAsStateWithLifecycle()
    val apariencia by ajustes.apariencia.collectAsStateWithLifecycle()

    GastosTheme(apariencia.tema, apariencia.acento) {
        ConBloqueo(bloqueo) {
            when (val e = estado) {
                EstadoInicio.Cargando -> Centrado { CircularProgressIndicator() }
                is EstadoInicio.Error -> Centrado { Text(e.mensaje, textAlign = TextAlign.Center) }
                else -> Navegacion(datos, fabrica, ajustes, bloqueo, sinCuentas = e == EstadoInicio.Vacio)
            }
        }
    }
}

@Composable
private fun Navegacion(
    datos: Datos,
    fabrica: ViewModelProvider.Factory,
    ajustes: AjustesViewModel,
    bloqueo: Bloqueo,
    sinCuentas: Boolean,
) {
    val nav = rememberNavController()

    /** Vuelve atrás solo si [entrada] sigue visible, para que un doble toque no cierre dos pantallas. */
    fun volver(entrada: NavBackStackEntry) {
        if (nav.currentBackStackEntry == entrada) nav.popBackStack()
    }

    /** Un ajuste no tiene formulario; se gestiona desde su cuenta. */
    fun abrir(m: Movimiento) =
        nav.navigate(if (m.tipo == TipoMovimiento.AJUSTE) "$DETALLE_CUENTA/${m.cuentaId}" else "$MOVIMIENTO/${m.id}")

    @Composable
    fun Barra(actual: Pestana) = BarraPestanas(actual) { destino ->
        nav.navigate(destino.ruta) {
            popUpTo(nav.graph.findStartDestination().id) { saveState = true }
            launchSingleTop = true
            restoreState = true
        }
    }

    val conId = listOf(navArgument("id") { type = NavType.LongType })

    NavHost(nav, startDestination = Pestana.MOVIMIENTOS.ruta) {
        composable(Pestana.MOVIMIENTOS.ruta) {
            if (sinCuentas) {
                Bienvenida(
                    onCrearCuenta = { nav.navigate("$EDITAR_CUENTA/0") },
                    onRestaurar = { nav.navigate(RESPALDO) },
                    onImportar = { nav.navigate(IMPORTAR) },
                )
            } else {
                PantallaMovimientos(
                    viewModel(factory = fabrica),
                    barra = { Barra(Pestana.MOVIMIENTOS) },
                    onNuevo = { fecha -> nav.navigate("$MOVIMIENTO/0" + fecha?.let { "?fecha=$it" }.orEmpty()) },
                    onBuscar = { nav.navigate(BUSCAR) },
                    onAbrir = ::abrir,
                )
            }
        }
        composable(Pestana.CUENTAS.ruta) {
            PantallaCuentas(
                viewModel(factory = fabrica),
                barra = { Barra(Pestana.CUENTAS) },
                onNueva = { nav.navigate("$EDITAR_CUENTA/0") },
                onAbrir = { id -> nav.navigate("$DETALLE_CUENTA/$id") },
            )
        }
        composable(Pestana.AJUSTES.ruta) {
            PantallaAjustes(
                ajustes,
                barra = { Barra(Pestana.AJUSTES) },
                onCategorias = { nav.navigate(CATEGORIAS) },
                onRespaldo = { nav.navigate(RESPALDO) },
                onImportar = { nav.navigate(IMPORTAR) },
                onApariencia = { nav.navigate(APARIENCIA) },
                onSeguridad = { nav.navigate(SEGURIDAD) },
            )
        }
        composable(
            "$MOVIMIENTO/{id}?fecha={fecha}",
            conId + navArgument("fecha") { type = NavType.StringType; nullable = true },
        ) { entrada ->
            FormularioMovimiento(
                id = entrada.arguments?.getLong("id") ?: 0,
                fechaInicial = entrada.arguments?.getString("fecha"),
                datos = datos,
                viewModel = viewModel(factory = fabrica),
                onNuevaCuenta = { nav.navigate("$EDITAR_CUENTA/0") },
                onVolver = { volver(entrada) },
            )
        }
        composable("$EDITAR_CUENTA/{id}", conId) { entrada ->
            FormularioCuenta(entrada.arguments?.getLong("id") ?: 0, viewModel(factory = fabrica)) { volver(entrada) }
        }
        composable("$DETALLE_CUENTA/{id}", conId) { entrada ->
            PantallaDetalleCuenta(
                viewModel(factory = fabrica),
                onEditar = { id -> nav.navigate("$EDITAR_CUENTA/$id") },
                onAbrir = { id -> nav.navigate("$MOVIMIENTO/$id") },
                onVolver = { volver(entrada) },
            )
        }
        composable(CATEGORIAS) { entrada -> PantallaCategorias(viewModel(factory = fabrica)) { volver(entrada) } }
        composable(RESPALDO) { entrada -> PantallaRespaldo(viewModel(factory = fabrica)) { volver(entrada) } }
        composable(IMPORTAR) { entrada -> PantallaImportar(viewModel(factory = fabrica)) { volver(entrada) } }
        composable(BUSCAR) { entrada -> PantallaBuscar(viewModel(factory = fabrica), ::abrir) { volver(entrada) } }
        composable(SEGURIDAD) { entrada -> PantallaSeguridad(ajustes, bloqueo) { volver(entrada) } }
        composable(APARIENCIA) { entrada -> PantallaApariencia(ajustes) { volver(entrada) } }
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
private fun Bienvenida(onCrearCuenta: () -> Unit, onRestaurar: () -> Unit, onImportar: () -> Unit) = Centrado {
    Text("Tus finanzas, desde cero", style = MaterialTheme.typography.headlineMedium, textAlign = TextAlign.Center)
    Text(
        "Crea una cuenta, como tu banco o tu efectivo, para empezar a registrar movimientos.",
        textAlign = TextAlign.Center,
    )
    Button(onClick = onCrearCuenta) { Text("Crear mi primera cuenta") }
    TextButton(onClick = onImportar) { Text("Importar desde Money Manager") }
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
