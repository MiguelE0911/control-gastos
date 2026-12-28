package com.miguel.gastos.android.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilterChip
import androidx.compose.material3.ListItem
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.miguel.gastos.android.viewmodel.CategoriasViewModel
import com.miguel.gastos.model.Categoria
import com.miguel.gastos.model.TipoCategoria

@Composable
fun PantallaCategorias(viewModel: CategoriasViewModel, onVolver: () -> Unit) {
    val todas by viewModel.estado.collectAsStateWithLifecycle()
    var tipo by rememberSaveable { mutableStateOf(TipoCategoria.GASTO) }
    var verArchivadas by rememberSaveable { mutableStateOf(false) }
    var creando by rememberSaveable { mutableStateOf(false) }
    var enEdicion by remember { mutableStateOf<Categoria?>(null) }
    var aFusionar by remember { mutableStateOf<Categoria?>(null) }
    var aEliminar by remember { mutableStateOf<Categoria?>(null) }

    val porId = todas.associateBy { it.id }
    val visibles = todas.filter { it.tipo == tipo && (verArchivadas || !it.archivada) }
    val principales = visibles.filter { it.padreId == null }
    // Cada principal seguida de sus subcategorías.
    val filas = principales.flatMap { p -> listOf(p) + visibles.filter { it.padreId == p.id } }

    fun acciones(c: Categoria) = buildList {
        val hermanas = visibles.filter { it.padreId == c.padreId }.map { it.id }
        addAll(accionesDeOrden(hermanas, c.id) { ids -> viewModel.escribir { categorias.reordenar(ids) } })
        if (!c.archivada) add("Fusionar con otra" to { aFusionar = c })
        add(
            if (c.archivada) "Desarchivar" to { viewModel.escribir { categorias.desarchivar(c.id) } }
            else "Archivar" to { viewModel.escribir { categorias.archivar(c.id) } }
        )
        add("Eliminar" to { aEliminar = c })
    }

    Pantalla(
        "Categorías", viewModel,
        onVolver = onVolver,
        agregar = "Agregar categoría" to { creando = true },
        acciones = {
            MenuAcciones(
                "Opciones de categorías",
                listOf((if (verArchivadas) "Ocultar archivadas" else "Ver archivadas") to { verArchivadas = !verArchivadas }),
            )
        },
    ) { margen ->
        Column(Modifier.fillMaxSize().padding(margen)) {
            Row(Modifier.padding(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(tipo == TipoCategoria.GASTO, { tipo = TipoCategoria.GASTO }, { Text("Gastos") })
                FilterChip(tipo == TipoCategoria.INGRESO, { tipo = TipoCategoria.INGRESO }, { Text("Ingresos") })
            }
            if (filas.isEmpty()) Text("Aún no hay categorías de este tipo.", Modifier.padding(16.dp))
            LazyColumn(contentPadding = PaddingValues(bottom = 88.dp)) {
                items(filas, key = { it.id }) { c ->
                    ListItem(
                        modifier = Modifier
                            .animateItem()
                            .clickable { enEdicion = c }
                            .padding(start = if (c.padreId == null) 0.dp else 24.dp),
                        headlineContent = { Text(listOfNotNull(c.emoji, c.nombre).joinToString(" ")) },
                        supportingContent = if (c.archivada) ({ Text("Archivada") }) else null,
                        trailingContent = { MenuAcciones("Opciones de ${c.nombre}", acciones(c)) },
                    )
                }
            }
        }
    }

    val activasPrincipales = todas.filter { it.tipo == tipo && it.padreId == null && !it.archivada }
    if (creando) {
        DialogoCategoria(null, tipo, activasPrincipales, onGuardar = { nueva ->
            viewModel.escribir({ _: Long -> creando = false }) { categorias.insertar(nueva) }
        }, onCerrar = { creando = false })
    }
    enEdicion?.let { c ->
        DialogoCategoria(c, tipo, activasPrincipales.filter { it.id != c.id }, onGuardar = { editada ->
            viewModel.escribir({ _: Unit -> enEdicion = null }) { categorias.actualizar(editada) }
        }, onCerrar = { enEdicion = null })
    }
    aFusionar?.let { origen ->
        DialogoFusionar(
            origen,
            destinos = todas.filter { it.tipo == origen.tipo && !it.archivada && it.id != origen.id && it.padreId != origen.id },
            porId = porId,
            onFusionar = { destino -> viewModel.escribir { categorias.fusionar(origen.id, destino.id) } },
            onCerrar = { aFusionar = null },
        )
    }
    aEliminar?.let { c ->
        DialogoConfirmar(
            "Eliminar", "¿Eliminar la categoría \"${c.nombre}\"?", "Eliminar",
            onConfirmar = { viewModel.escribir { categorias.eliminar(c.id) } },
            onCerrar = { aEliminar = null },
        )
    }
}

/** Crea una categoría, o edita [categoria] si no es `null`. */
@Composable
fun DialogoCategoria(
    categoria: Categoria?,
    tipo: TipoCategoria,
    principales: List<Categoria>,
    onGuardar: (Categoria) -> Unit,
    onCerrar: () -> Unit,
) {
    var emoji by rememberSaveable { mutableStateOf(categoria?.emoji.orEmpty()) }
    var padreId by rememberSaveable { mutableStateOf(categoria?.padreId) }
    DialogoNombre(
        titulo = if (categoria == null) "Nueva categoría" else "Editar categoría",
        inicial = categoria?.nombre.orEmpty(),
        onGuardar = { nombre ->
            val base = categoria ?: Categoria(tipo, nombre)
            onGuardar(base.copy(nombre = nombre, emoji = emoji, padreId = padreId))
        },
        onCerrar = onCerrar,
    ) {
        OutlinedTextField(emoji, { emoji = it }, label = { Text("Emoji (opcional)") }, singleLine = true)
        if (principales.isNotEmpty()) {
            Selector(
                etiqueta = "Dentro de",
                seleccion = principales.find { it.id == padreId },
                opciones = principales,
                texto = { listOfNotNull(it.emoji, it.nombre).joinToString(" ") },
                onElegir = { padreId = it.id },
                accion = "Ninguna (categoría principal)" to { padreId = null },
            )
        }
    }
}

@Composable
private fun DialogoFusionar(
    origen: Categoria,
    destinos: List<Categoria>,
    porId: Map<Long, Categoria>,
    onFusionar: (Categoria) -> Unit,
    onCerrar: () -> Unit,
) {
    var destino by remember { mutableStateOf<Categoria?>(null) }
    AlertDialog(
        onDismissRequest = onCerrar,
        title = { Text("Fusionar categorías") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text("Los movimientos de \"${origen.nombre}\" pasarán a la categoría elegida. No se puede deshacer.")
                Selector("Categoría de destino", destino, destinos, { nombreCompleto(it, porId) }, { destino = it })
            }
        },
        confirmButton = {
            TextButton(onClick = { destino?.let(onFusionar); onCerrar() }, enabled = destino != null) { Text("Fusionar") }
        },
        dismissButton = { TextButton(onClick = onCerrar) { Text("Cancelar") } },
    )
}
