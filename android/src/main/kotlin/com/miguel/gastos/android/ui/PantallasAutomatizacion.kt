package com.miguel.gastos.android.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.miguel.gastos.android.viewmodel.EstadoRecurrentes
import com.miguel.gastos.android.viewmodel.PlantillasViewModel
import com.miguel.gastos.android.viewmodel.RecurrentesViewModel
import com.miguel.gastos.model.Plantilla
import com.miguel.gastos.model.Recurrente
import com.miguel.gastos.model.TipoMovimiento
import com.miguel.gastos.util.Dinero

@Composable
fun PantallaRecurrentes(viewModel: RecurrentesViewModel, onNuevo: () -> Unit, onEditar: (Long) -> Unit, onVolver: () -> Unit) {
    val estado by viewModel.estado.collectAsStateWithLifecycle()
    var aEliminar by remember { mutableStateOf<Recurrente?>(null) }

    Pantalla("Recurrentes y cuotas", viewModel, onVolver = onVolver, agregar = "Agregar recurrente" to onNuevo) { margen ->
        if (estado.cargado && estado.reglas.isEmpty()) {
            Text(
                "Registra automáticamente lo que se repite: alquiler, suscripciones, sueldo o compras a cuotas.",
                Modifier.padding(margen).padding(16.dp),
            )
        }
        LazyColumn(Modifier.fillMaxSize().padding(margen), contentPadding = PaddingValues(bottom = 88.dp)) {
            items(estado.reglas, key = { it.id }) { regla ->
                ListItem(
                    modifier = Modifier.animateItem().clickable { onEditar(regla.id) },
                    headlineContent = { Text(tituloDe(regla, estado)) },
                    supportingContent = { Text(detalleDe(regla)) },
                    trailingContent = {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                Dinero.formatear(regla.movimiento.montoCentavos, estado.cuentas[regla.movimiento.cuentaId]?.moneda.orEmpty()),
                                style = MaterialTheme.typography.titleSmall,
                            )
                            MenuAcciones("Opciones de ${tituloDe(regla, estado)}", buildList {
                                if (regla.activo) add("Pausar" to { viewModel.pausar(regla.id) })
                                else if (!regla.terminado) add("Reanudar" to { viewModel.reanudar(regla.id) })
                                add("Eliminar" to { aEliminar = regla })
                            })
                        }
                    },
                )
            }
        }
    }
    aEliminar?.let { regla ->
        DialogoConfirmar(
            "Eliminar repetición", "No se registrará más. Los movimientos que ya creó se conservan.", "Eliminar",
            onConfirmar = { viewModel.eliminar(regla.id) }, onCerrar = { aEliminar = null },
        )
    }
}

private fun tituloDe(r: Recurrente, estado: EstadoRecurrentes): String = r.movimiento.nota
    ?: r.movimiento.categoriaId?.let(estado.categorias::get)?.let { nombreCompleto(it, estado.categorias) }
    ?: "Transferencia"

private fun detalleDe(r: Recurrente): String = listOfNotNull(
    textoFrecuencia(r.frecuencia, r.intervalo),
    r.cuotasTotal?.let { "${r.cuotasGeneradas} de $it cuotas" },
    when {
        r.terminado -> "Terminado"
        !r.activo -> "Pausado"
        else -> "Próximo: ${Fechas.formatear(r.proximaFecha)}"
    },
).joinToString(" · ")

@Composable
fun PantallaPlantillas(viewModel: PlantillasViewModel, onVolver: () -> Unit) {
    val plantillas by viewModel.estado.collectAsStateWithLifecycle()
    var enEdicion by remember { mutableStateOf<Plantilla?>(null) }
    var aEliminar by remember { mutableStateOf<Plantilla?>(null) }

    Pantalla("Plantillas", viewModel, onVolver = onVolver) { margen ->
        val lista = plantillas ?: return@Pantalla
        if (lista.isEmpty()) {
            Text(
                "Para crear una, rellena un movimiento y elige \"Guardar como plantilla\" en su menú de tres puntos. " +
                    "Después aparecerá al añadir un movimiento y rellenará los datos con un toque.",
                Modifier.padding(margen).padding(16.dp),
            )
        }
        LazyColumn(Modifier.fillMaxSize().padding(margen)) {
            items(lista, key = { it.id }) { plantilla ->
                ListItem(
                    modifier = Modifier.animateItem().clickable { enEdicion = plantilla },
                    headlineContent = { Text(plantilla.nombre) },
                    supportingContent = {
                        Text(listOfNotNull(NOMBRES_TIPO[plantilla.tipo], plantilla.montoCentavos?.let(Dinero::aTexto)).joinToString(" · "))
                    },
                    trailingContent = {
                        MenuAcciones(
                            "Opciones de ${plantilla.nombre}",
                            listOf("Renombrar" to { enEdicion = plantilla }) +
                                accionesDeOrden(lista.map { it.id }, plantilla.id) { ids ->
                                    viewModel.escribir { this.plantillas.reordenar(ids) }
                                } + ("Eliminar" to { aEliminar = plantilla }),
                        )
                    },
                )
            }
        }
    }
    enEdicion?.let { plantilla ->
        DialogoNombre("Renombrar plantilla", plantilla.nombre, onGuardar = { nombre ->
            viewModel.escribir({ _: Unit -> enEdicion = null }) { this.plantillas.renombrar(plantilla.id, nombre) }
        }, onCerrar = { enEdicion = null })
    }
    aEliminar?.let { plantilla ->
        DialogoConfirmar(
            "Eliminar plantilla", "¿Eliminar \"${plantilla.nombre}\"? Los movimientos no cambian.", "Eliminar",
            onConfirmar = { viewModel.escribir { this.plantillas.eliminar(plantilla.id) } }, onCerrar = { aEliminar = null },
        )
    }
}

private val NOMBRES_TIPO = mapOf(
    TipoMovimiento.GASTO to "Gasto", TipoMovimiento.INGRESO to "Ingreso", TipoMovimiento.TRANSFERENCIA to "Transferencia",
)
