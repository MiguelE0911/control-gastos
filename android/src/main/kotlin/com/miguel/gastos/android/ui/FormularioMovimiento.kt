package com.miguel.gastos.android.ui

import android.app.DatePickerDialog
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.miguel.gastos.android.Datos
import com.miguel.gastos.android.R
import com.miguel.gastos.android.viewmodel.FormularioMovimientoViewModel
import com.miguel.gastos.model.Movimiento
import com.miguel.gastos.model.TipoCategoria
import com.miguel.gastos.model.TipoMovimiento
import com.miguel.gastos.util.Dinero
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalTime
import kotlinx.datetime.number

/** Alta ([id] 0) y edición de gastos, ingresos y transferencias. */
@Composable
fun FormularioMovimiento(
    id: Long,
    fechaInicial: String?,
    datos: Datos,
    viewModel: FormularioMovimientoViewModel,
    onNuevaCuenta: () -> Unit,
    onVolver: () -> Unit,
) {
    val estado by viewModel.estado.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val foco = LocalFocusManager.current

    var cargado by rememberSaveable { mutableStateOf(id == 0L) }
    var tipo by rememberSaveable { mutableStateOf(TipoMovimiento.GASTO) }
    var fechaTexto by rememberSaveable { mutableStateOf(fechaInicial ?: Fechas.hoy().toString()) }
    var horaTexto by rememberSaveable { mutableStateOf<String?>(Fechas.ahora().toString()) }
    var monto by rememberSaveable { mutableStateOf("") }
    var cuentaId by rememberSaveable { mutableStateOf<Long?>(null) }
    var destinoId by rememberSaveable { mutableStateOf<Long?>(null) }
    var categoriaId by rememberSaveable { mutableStateOf<Long?>(null) }
    var nota by rememberSaveable { mutableStateOf("") }
    var descripcion by rememberSaveable { mutableStateOf("") }
    var etiqueta by rememberSaveable { mutableStateOf("") }
    var error by rememberSaveable { mutableStateOf<String?>(null) }
    var creandoCategoria by rememberSaveable { mutableStateOf(false) }
    var calculando by rememberSaveable { mutableStateOf(false) }
    var confirmarBorrado by rememberSaveable { mutableStateOf(false) }

    LaunchedEffect(id) {
        if (cargado) return@LaunchedEffect
        datos.leer { movimientos.buscarPorId(id) }?.let { m ->
            tipo = m.tipo
            fechaTexto = m.fecha.toString()
            horaTexto = m.hora?.toString()
            monto = Dinero.aTexto(m.montoCentavos)
            cuentaId = m.cuentaId
            destinoId = m.cuentaDestinoId
            categoriaId = m.categoriaId
            nota = m.nota.orEmpty()
            descripcion = m.descripcion.orEmpty()
            etiqueta = m.etiqueta.orEmpty()
        }
        cargado = true
    }

    val fecha = LocalDate.parse(fechaTexto)
    val tipoCategoria = if (tipo == TipoMovimiento.INGRESO) TipoCategoria.INGRESO else TipoCategoria.GASTO
    val porId = estado.categorias.associateBy { it.id }
    // Las archivadas solo aparecen si son las que ya tiene el movimiento.
    val cuentas = estado.cuentas.filter { !it.archivada || it.id == cuentaId || it.id == destinoId }
    val categorias = estado.categorias
        .filter { it.tipo == tipoCategoria && (!it.archivada || it.id == categoriaId) }
        .sortedBy { nombreCompleto(it, porId).lowercase() }

    fun guardar() {
        val centavos = Dinero.parsear(monto)
        val cuenta = cuentaId
        error = when {
            centavos == null -> "Escribe un monto válido, por ejemplo 12.50."
            cuenta == null -> "Elige una cuenta."
            else -> null
        }
        if (centavos == null || cuenta == null) return
        val esTransferencia = tipo == TipoMovimiento.TRANSFERENCIA
        viewModel.guardar(
            Movimiento(
                tipo = tipo,
                fecha = fecha,
                montoCentavos = centavos,
                cuentaId = cuenta,
                hora = horaTexto?.let(LocalTime::parse),
                cuentaDestinoId = destinoId.takeIf { esTransferencia },
                categoriaId = categoriaId.takeIf { !esTransferencia },
                nota = nota,
                descripcion = descripcion,
                etiqueta = etiqueta,
                id = id,
            ),
            onVolver,
        )
    }

    Pantalla(
        titulo = if (id == 0L) "Nuevo movimiento" else "Editar movimiento",
        viewModel = viewModel,
        onVolver = onVolver,
        acciones = {
            if (id != 0L) {
                IconButton(onClick = { confirmarBorrado = true }) {
                    Icon(Icons.Filled.Delete, contentDescription = "Eliminar movimiento")
                }
            }
        },
    ) { margen ->
        if (!cargado || !estado.cargado) return@Pantalla
        Column(
            Modifier.fillMaxSize().padding(margen).imePadding().verticalScroll(rememberScrollState()).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf(
                    TipoMovimiento.GASTO to "Gasto",
                    TipoMovimiento.INGRESO to "Ingreso",
                    TipoMovimiento.TRANSFERENCIA to "Transferencia",
                ).forEach { (valor, texto) ->
                    FilterChip(
                        selected = tipo == valor,
                        onClick = {
                            if (tipo != valor) categoriaId = null
                            tipo = valor
                        },
                        label = { Text(texto) },
                    )
                }
            }
            OutlinedTextField(
                value = monto,
                onValueChange = { monto = it; error = null },
                label = { Text("Monto") },
                isError = error != null,
                supportingText = error?.let { texto -> { Text(texto) } },
                trailingIcon = {
                    IconButton(onClick = { foco.clearFocus(); calculando = true }) {
                        Icon(painterResource(R.drawable.ic_calculadora), contentDescription = "Abrir calculadora")
                    }
                },
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                modifier = Modifier.fillMaxWidth(),
            )
            Selector(
                etiqueta = if (tipo == TipoMovimiento.TRANSFERENCIA) "Desde" else "Cuenta",
                seleccion = cuentas.find { it.id == cuentaId },
                opciones = cuentas,
                texto = { it.nombre },
                onElegir = { cuentaId = it.id; error = null },
                accion = "+ Crear cuenta" to onNuevaCuenta,
            )
            if (tipo == TipoMovimiento.TRANSFERENCIA) {
                Selector(
                    etiqueta = "Hacia",
                    seleccion = cuentas.find { it.id == destinoId },
                    opciones = cuentas.filter { it.id != cuentaId },
                    texto = { it.nombre },
                    onElegir = { destinoId = it.id },
                    accion = "+ Crear cuenta" to onNuevaCuenta,
                )
            } else {
                Selector(
                    etiqueta = "Categoría",
                    seleccion = categorias.find { it.id == categoriaId },
                    opciones = categorias,
                    texto = { nombreCompleto(it, porId) },
                    onElegir = { categoriaId = it.id },
                    accion = "+ Crear categoría" to { creandoCategoria = true },
                )
            }
            OutlinedButton(
                onClick = {
                    DatePickerDialog(
                        context,
                        { _, anio, mes, dia -> fechaTexto = LocalDate(anio, mes + 1, dia).toString() },
                        fecha.year, fecha.month.number - 1, fecha.day,
                    ).show()
                },
                modifier = Modifier.fillMaxWidth(),
            ) { Text("Fecha: ${Fechas.formatear(fecha)}") }
            OutlinedTextField(nota, { nota = it }, Modifier.fillMaxWidth(), label = { Text("Nota") }, singleLine = true)
            OutlinedTextField(
                etiqueta, { etiqueta = it }, Modifier.fillMaxWidth(), label = { Text("Etiqueta") }, singleLine = true,
            )
            val sugerencias = estado.etiquetas
                .filter { it.contains(etiqueta.trim(), ignoreCase = true) && it != etiqueta }.take(3)
            if (sugerencias.isNotEmpty()) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    sugerencias.forEach { FilterChip(selected = false, onClick = { etiqueta = it }, label = { Text(it, maxLines = 1) }) }
                }
            }
            OutlinedTextField(descripcion, { descripcion = it }, Modifier.fillMaxWidth(), label = { Text("Descripción") })
            Button(onClick = ::guardar, modifier = Modifier.fillMaxWidth()) { Text("Guardar") }
        }
    }

    if (calculando) {
        PantallaCalculadora(
            inicial = monto,
            onResultado = { monto = Dinero.aTexto(it); error = null; calculando = false },
            onCerrar = { calculando = false },
        )
    }
    if (creandoCategoria) {
        DialogoCategoria(
            categoria = null,
            tipo = tipoCategoria,
            principales = estado.categorias.filter { it.tipo == tipoCategoria && it.padreId == null && !it.archivada },
            onGuardar = { nueva ->
                viewModel.escribir({ nuevoId: Long -> categoriaId = nuevoId; creandoCategoria = false }) {
                    this.categorias.insertar(nueva)
                }
            },
            onCerrar = { creandoCategoria = false },
        )
    }
    if (confirmarBorrado) {
        DialogoConfirmar(
            "Eliminar movimiento", "Esta acción no se puede deshacer.", "Eliminar",
            onConfirmar = { viewModel.eliminar(id, onVolver) },
            onCerrar = { confirmarBorrado = false },
        )
    }
}
