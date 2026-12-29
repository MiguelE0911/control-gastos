package com.miguel.gastos.android.ui

import androidx.activity.compose.BackHandler
import androidx.annotation.DrawableRes
import androidx.compose.animation.AnimatedContent
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.List
import androidx.compose.material.icons.filled.AccountBox
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarDefaults
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavBackStackEntry
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.miguel.gastos.android.Datos
import com.miguel.gastos.android.R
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

/** El icono es propio ([recurso]) cuando el paquete básico de Material no lo incluye. */
private enum class Pestana(val titulo: String, val icono: ImageVector? = null, @param:DrawableRes val recurso: Int = 0) {
    MOVIMIENTOS("Movimientos", Icons.AutoMirrored.Filled.List),
    ESTADISTICAS("Estadísticas", recurso = R.drawable.ic_estadisticas),
    CUENTAS("Cuentas", Icons.Filled.AccountBox),
    AJUSTES("Ajustes", Icons.Filled.Settings),
}

private const val INICIO = "inicio"
private const val MOVIMIENTO = "movimiento"
private const val EDITAR_CUENTA = "editar-cuenta"
private const val DETALLE_CUENTA = "cuenta"
private const val CATEGORIAS = "categorias"
private const val RECURRENTES = "recurrentes"
private const val PLANTILLAS = "plantillas"
private const val RESPALDO = "respaldo"
private const val IMPORTAR = "importar"
private const val BUSCAR = "buscar"
private const val SEGURIDAD = "seguridad"
private const val APARIENCIA = "apariencia"
private const val SOBRE = "sobre"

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
                // Dura un instante: un indicador solo parpadearía.
                EstadoInicio.Cargando -> Surface(Modifier.fillMaxSize()) {}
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

    val conId = listOf(navArgument("id") { type = NavType.LongType })

    NavHost(
        nav,
        startDestination = INICIO,
        enterTransition = { Animaciones.entrar },
        exitTransition = { Animaciones.quedarDebajo },
        popEnterTransition = { Animaciones.reaparecer },
        popExitTransition = { Animaciones.salir },
        predictivePopEnterTransition = { Animaciones.reaparecer },
        predictivePopExitTransition = { borde -> Animaciones.salirConGesto(borde) },
    ) {
        composable(INICIO) {
            if (sinCuentas) {
                Bienvenida(
                    onCrearCuenta = { nav.navigate("$EDITAR_CUENTA/0") },
                    onRestaurar = { nav.navigate(RESPALDO) },
                    onImportar = { nav.navigate(IMPORTAR) },
                )
                return@composable
            }
            // Las pestañas comparten una sola pantalla, así la barra inferior no se mueve al cambiar entre ellas.
            Pestanas { pestana ->
                when (pestana) {
                    Pestana.MOVIMIENTOS -> PantallaMovimientos(
                        viewModel(factory = fabrica),
                        onNuevo = { fecha -> nav.navigate("$MOVIMIENTO/0" + fecha?.let { "?fecha=$it" }.orEmpty()) },
                        onBuscar = { nav.navigate(BUSCAR) },
                        onAbrir = ::abrir,
                    )
                    Pestana.ESTADISTICAS -> PantallaEstadisticas(viewModel(factory = fabrica))
                    Pestana.CUENTAS -> PantallaCuentas(
                        viewModel(factory = fabrica),
                        onNueva = { nav.navigate("$EDITAR_CUENTA/0") },
                        onAbrir = { id -> nav.navigate("$DETALLE_CUENTA/$id") },
                    )
                    Pestana.AJUSTES -> PantallaAjustes(
                        ajustes,
                        onCategorias = { nav.navigate(CATEGORIAS) },
                        onRecurrentes = { nav.navigate(RECURRENTES) },
                        onPlantillas = { nav.navigate(PLANTILLAS) },
                        onRespaldo = { nav.navigate(RESPALDO) },
                        onImportar = { nav.navigate(IMPORTAR) },
                        onApariencia = { nav.navigate(APARIENCIA) },
                        onSeguridad = { nav.navigate(SEGURIDAD) },
                        onSobre = { nav.navigate(SOBRE) },
                    )
                }
            }
        }
        composable(
            "$MOVIMIENTO/{id}?fecha={fecha}&recurrente={recurrente}",
            conId + listOf("fecha", "recurrente").map { navArgument(it) { type = NavType.StringType; nullable = true } },
        ) { entrada ->
            FormularioMovimiento(
                id = entrada.arguments?.getLong("id") ?: 0,
                fechaInicial = entrada.arguments?.getString("fecha"),
                recurrenteId = entrada.arguments?.getString("recurrente")?.toLong(),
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
        composable(RECURRENTES) { entrada ->
            PantallaRecurrentes(
                viewModel(factory = fabrica),
                onNuevo = { nav.navigate("$MOVIMIENTO/0?recurrente=0") },
                onEditar = { id -> nav.navigate("$MOVIMIENTO/0?recurrente=$id") },
                onVolver = { volver(entrada) },
            )
        }
        composable(PLANTILLAS) { entrada -> PantallaPlantillas(viewModel(factory = fabrica)) { volver(entrada) } }
        composable(RESPALDO) { entrada -> PantallaRespaldo(viewModel(factory = fabrica)) { volver(entrada) } }
        composable(IMPORTAR) { entrada -> PantallaImportar(viewModel(factory = fabrica)) { volver(entrada) } }
        composable(BUSCAR) { entrada -> PantallaBuscar(viewModel(factory = fabrica), ::abrir) { volver(entrada) } }
        composable(SEGURIDAD) { entrada -> PantallaSeguridad(ajustes, bloqueo) { volver(entrada) } }
        composable(APARIENCIA) { entrada -> PantallaApariencia(ajustes) { volver(entrada) } }
        composable(SOBRE) { entrada -> PantallaSobre(ajustes) { volver(entrada) } }
    }
}

/** Barra inferior fija y, encima, la pestaña elegida. Atrás vuelve a la primera antes de salir de la app. */
@Composable
private fun Pestanas(contenido: @Composable (Pestana) -> Unit) {
    var actual by rememberSaveable { mutableStateOf(Pestana.MOVIMIENTOS) }
    val estados = rememberSaveableStateHolder()
    BackHandler(enabled = actual != Pestana.MOVIMIENTOS) { actual = Pestana.MOVIMIENTOS }

    Column(Modifier.fillMaxSize()) {
        AnimatedContent(
            actual,
            // La barra ya ocupa el espacio de la navegación del sistema.
            Modifier.weight(1f).consumeWindowInsets(NavigationBarDefaults.windowInsets.only(WindowInsetsSides.Bottom)),
            transitionSpec = { Animaciones.cambiarVista },
            label = "pestaña",
        ) { pestana -> estados.SaveableStateProvider(pestana.name) { contenido(pestana) } }
        NavigationBar {
            Pestana.entries.forEach {
                NavigationBarItem(
                    selected = it == actual,
                    onClick = { actual = it },
                    icon = {
                        if (it.icono != null) Icon(it.icono, contentDescription = null)
                        else Icon(painterResource(it.recurso), contentDescription = null)
                    },
                    label = { Text(it.titulo, maxLines = 1) },
                )
            }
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
    TextButton(onClick = onImportar) { Text("Importar desde otra app") }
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
        // La sombra solo se ve al salir, y separa esta pantalla de la que queda debajo.
        modifier = if (onVolver != null) Modifier.shadow(12.dp) else Modifier,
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
        snackbarHost = { SnackbarHost(avisos) },
        floatingActionButton = {
            agregar?.let { (descripcion, ejecutar) ->
                FloatingActionButton(onClick = ejecutar) { Icon(Icons.Filled.Add, contentDescription = descripcion) }
            }
        },
        content = contenido,
    )
}
