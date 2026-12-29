package com.miguel.gastos.android.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.FilterChip
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.miguel.gastos.android.ui.theme.TONO_POR_DEFECTO
import com.miguel.gastos.android.ui.theme.hayColorDinamico
import com.miguel.gastos.android.viewmodel.AjustesViewModel
import com.miguel.gastos.model.Tema

@Composable
fun PantallaAjustes(
    viewModel: AjustesViewModel,
    onCategorias: () -> Unit,
    onRecurrentes: () -> Unit,
    onPlantillas: () -> Unit,
    onRespaldo: () -> Unit,
    onImportar: () -> Unit,
    onApariencia: () -> Unit,
    onSeguridad: () -> Unit,
    onSobre: () -> Unit,
) = Pantalla("Ajustes", viewModel) { margen ->
    val respaldo by viewModel.respaldo.collectAsStateWithLifecycle()
    val avisoRespaldo = when {
        respaldo.error != null -> "El respaldo automático falló"
        respaldo.antiguo(System.currentTimeMillis()) -> "No tienes un respaldo reciente"
        else -> "Guardar y restaurar tus datos"
    }
    Column(Modifier.fillMaxSize().padding(margen).verticalScroll(rememberScrollState())) {
        Entrada("Categorías", "Crear, ordenar, archivar y fusionar", onCategorias)
        Entrada("Recurrentes y cuotas", "Lo que se registra solo cada cierto tiempo", onRecurrentes)
        Entrada("Plantillas", "Movimientos frecuentes para rellenar con un toque", onPlantillas)
        Entrada("Respaldo", avisoRespaldo, onRespaldo)
        Entrada("Importar desde otra app", "Traer tu historial desde un archivo .xlsx", onImportar)
        Entrada("Tema y colores", "Claro, oscuro y color de acento", onApariencia)
        Entrada("Seguridad", "Contraseña, huella o rostro para abrir la app", onSeguridad)
        Entrada("Sobre la app", "Versión, autor y código fuente", onSobre)
    }
}

@Composable
private fun Entrada(titulo: String, detalle: String, onAbrir: () -> Unit) = ListItem(
    modifier = Modifier.clickable(onClick = onAbrir),
    headlineContent = { Text(titulo) },
    supportingContent = { Text(detalle) },
)

private val ACENTOS = listOf(
    TONO_POR_DEFECTO to "Turquesa", 210 to "Azul", 250 to "Índigo", 285 to "Violeta", 330 to "Rosa", 0 to "Rojo",
    25 to "Naranja", 140 to "Verde",
)

@Composable
fun PantallaApariencia(viewModel: AjustesViewModel, onVolver: () -> Unit) {
    val apariencia by viewModel.apariencia.collectAsStateWithLifecycle()
    Pantalla("Tema y colores", viewModel, onVolver = onVolver) { margen ->
        Column(
            Modifier.fillMaxSize().padding(margen).verticalScroll(rememberScrollState()).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text("Tema", style = MaterialTheme.typography.titleMedium)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf(Tema.SISTEMA to "Del sistema", Tema.CLARO to "Claro", Tema.OSCURO to "Oscuro").forEach { (tema, texto) ->
                    FilterChip(apariencia.tema == tema, { viewModel.elegirTema(tema) }, { Text(texto) })
                }
            }
            Text("Color de acento", Modifier.padding(top = 12.dp), style = MaterialTheme.typography.titleMedium)
            if (hayColorDinamico) {
                FilterChip(apariencia.acento == null, { viewModel.elegirAcento(null) }, { Text("Colores del sistema") })
            }
            val elegido = apariencia.acento ?: TONO_POR_DEFECTO.takeIf { !hayColorDinamico }
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                ACENTOS.forEach { (tono, nombre) ->
                    val borde = if (elegido == tono) MaterialTheme.colorScheme.onSurface else Color.Transparent
                    Box(
                        Modifier
                            .size(48.dp)
                            .border(3.dp, borde, CircleShape)
                            .padding(6.dp)
                            .clip(CircleShape)
                            .background(Color.hsl(tono.toFloat(), 0.55f, 0.45f))
                            .selectable(elegido == tono, role = Role.RadioButton) { viewModel.elegirAcento(tono) }
                            .semantics { contentDescription = nombre },
                    )
                }
            }
        }
    }
}
