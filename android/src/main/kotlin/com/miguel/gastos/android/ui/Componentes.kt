package com.miguel.gastos.android.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuAnchorType
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier

/** Lista desplegable de solo lectura. [accion] añade al final una opción, como "Crear cuenta". */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun <T> Selector(
    etiqueta: String,
    seleccion: T?,
    opciones: List<T>,
    texto: (T) -> String,
    onElegir: (T) -> Unit,
    accion: Pair<String, () -> Unit>? = null,
) {
    var abierto by remember { mutableStateOf(false) }
    ExposedDropdownMenuBox(expanded = abierto, onExpandedChange = { abierto = it }) {
        OutlinedTextField(
            value = seleccion?.let(texto).orEmpty(),
            onValueChange = {},
            readOnly = true,
            singleLine = true,
            label = { Text(etiqueta) },
            trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = abierto) },
            modifier = Modifier.fillMaxWidth().menuAnchor(ExposedDropdownMenuAnchorType.PrimaryNotEditable),
        )
        ExposedDropdownMenu(expanded = abierto, onDismissRequest = { abierto = false }) {
            opciones.forEach { opcion ->
                DropdownMenuItem(text = { Text(texto(opcion)) }, onClick = { abierto = false; onElegir(opcion) })
            }
            accion?.let { (titulo, ejecutar) ->
                DropdownMenuItem(text = { Text(titulo) }, onClick = { abierto = false; ejecutar() })
            }
        }
    }
}

/**
 * Botón de tres puntos con acciones. La acción elegida se ejecuta cuando el menú ya se cerró del todo: algunas quitan
 * la fila que lo contiene o abren un diálogo, y no deben coincidir con la ventana del menú.
 */
@Composable
fun MenuAcciones(descripcion: String, acciones: List<Pair<String, () -> Unit>>) {
    var abierto by remember { mutableStateOf(false) }
    var elegida by remember { mutableStateOf<(() -> Unit)?>(null) }
    Box {
        IconButton(onClick = { abierto = true }) { Icon(Icons.Filled.MoreVert, contentDescription = descripcion) }
        DropdownMenu(expanded = abierto, onDismissRequest = { abierto = false }) {
            DisposableEffect(Unit) {
                onDispose {
                    elegida?.invoke()
                    elegida = null
                }
            }
            acciones.forEach { (titulo, ejecutar) ->
                DropdownMenuItem(
                    text = { Text(titulo) },
                    // Solo cuenta el primer toque; el menú sigue visible un instante mientras se cierra.
                    onClick = { if (abierto) { abierto = false; elegida = ejecutar } },
                )
            }
        }
    }
}

@Composable
fun DialogoConfirmar(titulo: String, texto: String, accion: String, onConfirmar: () -> Unit, onCerrar: () -> Unit) {
    AlertDialog(
        onDismissRequest = onCerrar,
        title = { Text(titulo) },
        text = { Text(texto) },
        confirmButton = { TextButton(onClick = { onConfirmar(); onCerrar() }) { Text(accion) } },
        dismissButton = { TextButton(onClick = onCerrar) { Text("Cancelar") } },
    )
}

/** Pide un nombre. [contenido] añade más campos debajo. */
@Composable
fun DialogoNombre(
    titulo: String,
    inicial: String = "",
    onGuardar: (String) -> Unit,
    onCerrar: () -> Unit,
    contenido: @Composable () -> Unit = {},
) {
    var nombre by rememberSaveable { mutableStateOf(inicial) }
    AlertDialog(
        onDismissRequest = onCerrar,
        title = { Text(titulo) },
        text = {
            Column {
                OutlinedTextField(nombre, { nombre = it }, label = { Text("Nombre") }, singleLine = true)
                contenido()
            }
        },
        confirmButton = {
            TextButton(onClick = { onGuardar(nombre) }, enabled = nombre.isNotBlank()) { Text("Guardar") }
        },
        dismissButton = { TextButton(onClick = onCerrar) { Text("Cancelar") } },
    )
}

/** Acciones para mover [actual] dentro de [ids]; vacío en los extremos que no aplican. */
fun accionesDeOrden(ids: List<Long>, actual: Long, onReordenar: (List<Long>) -> Unit): List<Pair<String, () -> Unit>> {
    val posicion = ids.indexOf(actual)
    fun mover(destino: Int) = ids.toMutableList().apply { add(destino, removeAt(posicion)) }
    return buildList {
        if (posicion > 0) add("Subir" to { onReordenar(mover(posicion - 1)) })
        if (posicion in 0 until ids.lastIndex) add("Bajar" to { onReordenar(mover(posicion + 1)) })
    }
}
