package com.miguel.gastos.android.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.miguel.gastos.android.viewmodel.CuentasViewModel
import com.miguel.gastos.android.viewmodel.EstadoCuentas
import com.miguel.gastos.model.Comportamiento
import com.miguel.gastos.model.Cuenta
import com.miguel.gastos.model.GrupoCuenta
import com.miguel.gastos.util.Dinero

@Composable
fun PantallaCuentas(
    viewModel: CuentasViewModel,
    onNueva: () -> Unit,
    onAbrir: (Long) -> Unit,
) {
    val estado by viewModel.estado.collectAsStateWithLifecycle()
    var verArchivadas by rememberSaveable { mutableStateOf(false) }
    var grupoEnEdicion by remember { mutableStateOf<GrupoCuenta?>(null) }
    var creandoGrupo by rememberSaveable { mutableStateOf(false) }
    var confirmacion by remember { mutableStateOf<Pair<String, () -> Unit>?>(null) }

    Pantalla(
        "Cuentas", viewModel,
        agregar = "Agregar cuenta" to onNueva,
        acciones = {
            MenuAcciones(
                "Opciones de cuentas",
                listOf(
                    "Nuevo grupo" to { creandoGrupo = true },
                    (if (verArchivadas) "Ocultar archivadas" else "Ver archivadas") to { verArchivadas = !verArchivadas },
                ),
            )
        },
    ) { margen ->
        LazyColumn(Modifier.fillMaxSize().padding(margen), contentPadding = PaddingValues(bottom = 88.dp)) {
            item {
                Column(Modifier.padding(16.dp)) {
                    Text("Patrimonio", style = MaterialTheme.typography.labelLarge)
                    estado.patrimonio.ifEmpty { mapOf(estado.moneda to 0L) }.forEach { (moneda, total) ->
                        Text(Dinero.formatear(total, moneda), style = MaterialTheme.typography.headlineMedium)
                    }
                }
            }
            val grupos = estado.grupos.filter { verArchivadas || !it.archivado }
            grupos.forEach { grupo ->
                val cuentas = estado.cuentas.filter { it.grupoId == grupo.id && (verArchivadas || !it.archivada) }
                item(key = "grupo-${grupo.id}") {
                    FilaGrupo(
                        grupo, estado, Modifier.animateItem(),
                        acciones = buildList {
                            add("Renombrar" to { grupoEnEdicion = grupo })
                            addAll(
                                accionesDeOrden(grupos.map { it.id }, grupo.id) { ids ->
                                    viewModel.escribir { this.grupos.reordenar(ids) }
                                }
                            )
                            add(
                                if (grupo.archivado) "Desarchivar" to { viewModel.escribir { this.grupos.desarchivar(grupo.id) } }
                                else "Archivar" to { viewModel.escribir { this.grupos.archivar(grupo.id) } }
                            )
                            add("Eliminar" to {
                                confirmacion = "¿Eliminar el grupo \"${grupo.nombre}\"?" to {
                                    viewModel.escribir { this.grupos.eliminar(grupo.id) }
                                }
                            })
                        },
                    )
                }
                items(cuentas, key = { it.id }) { cuenta ->
                    ListItem(
                        modifier = Modifier.animateItem().clickable { onAbrir(cuenta.id) },
                        headlineContent = { Text(cuenta.nombre) },
                        supportingContent = detalleDe(cuenta)?.let { { Text(it) } },
                        trailingContent = {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(
                                    Dinero.formatear(estado.saldos[cuenta.id] ?: 0, cuenta.moneda),
                                    style = MaterialTheme.typography.titleSmall,
                                )
                                MenuAcciones("Opciones de ${cuenta.nombre}", buildList {
                                    addAll(
                                        accionesDeOrden(cuentas.map { it.id }, cuenta.id) { ids ->
                                            viewModel.escribir { this.cuentas.reordenar(ids) }
                                        }
                                    )
                                    add(
                                        if (cuenta.archivada) "Desarchivar" to { viewModel.escribir { this.cuentas.desarchivar(cuenta.id) } }
                                        else "Archivar" to { viewModel.escribir { this.cuentas.archivar(cuenta.id) } }
                                    )
                                    add("Eliminar" to {
                                        confirmacion = "¿Eliminar la cuenta \"${cuenta.nombre}\"?" to {
                                            viewModel.escribir { this.cuentas.eliminar(cuenta.id) }
                                        }
                                    })
                                })
                            }
                        },
                    )
                }
            }
        }
    }

    if (creandoGrupo) {
        DialogoNombre("Nuevo grupo", onGuardar = { nombre ->
            viewModel.escribir({ _: Long -> creandoGrupo = false }) { grupos.insertar(GrupoCuenta(nombre)) }
        }, onCerrar = { creandoGrupo = false })
    }
    grupoEnEdicion?.let { grupo ->
        DialogoNombre("Renombrar grupo", grupo.nombre, onGuardar = { nombre ->
            viewModel.escribir({ _: Unit -> grupoEnEdicion = null }) { grupos.renombrar(grupo.id, nombre) }
        }, onCerrar = { grupoEnEdicion = null })
    }
    confirmacion?.let { (texto, ejecutar) ->
        DialogoConfirmar("Eliminar", texto, "Eliminar", ejecutar) { confirmacion = null }
    }
}

@Composable
private fun FilaGrupo(
    grupo: GrupoCuenta,
    estado: EstadoCuentas,
    modifier: Modifier,
    acciones: List<Pair<String, () -> Unit>>,
) {
    val totales = estado.cuentas
        .filter { it.grupoId == grupo.id && !it.archivada && it.incluirEnTotal }
        .groupBy { it.moneda }
        .map { (moneda, cuentas) -> Dinero.formatear(cuentas.sumOf { estado.saldos[it.id] ?: 0 }, moneda) }
    Row(modifier.fillMaxWidth().padding(start = 16.dp, top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(
            grupo.nombre + if (grupo.archivado) " (archivado)" else "",
            Modifier.weight(1f),
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.primary,
        )
        Text(totales.joinToString(" · "), style = MaterialTheme.typography.labelLarge)
        MenuAcciones("Opciones de ${grupo.nombre}", acciones)
    }
}

private fun detalleDe(cuenta: Cuenta): String? = listOfNotNull(
    "Archivada".takeIf { cuenta.archivada },
    "Tarjeta de crédito".takeIf { cuenta.comportamiento == Comportamiento.TARJETA_CREDITO },
    "Fuera del total".takeIf { !cuenta.incluirEnTotal },
).joinToString(" · ").ifEmpty { null }

/** Alta ([id] 0) y edición de una cuenta. */
@Composable
fun FormularioCuenta(id: Long, viewModel: CuentasViewModel, onVolver: () -> Unit) {
    val estado by viewModel.estado.collectAsStateWithLifecycle()
    var cargado by rememberSaveable { mutableStateOf(id == 0L) }
    var nombre by rememberSaveable { mutableStateOf("") }
    var grupoId by rememberSaveable { mutableStateOf<Long?>(null) }
    var saldo by rememberSaveable { mutableStateOf("") }
    var esTarjeta by rememberSaveable { mutableStateOf(false) }
    var diaCorte by rememberSaveable { mutableStateOf("") }
    var diaPago by rememberSaveable { mutableStateOf("") }
    var incluir by rememberSaveable { mutableStateOf(true) }
    var nota by rememberSaveable { mutableStateOf("") }
    var error by rememberSaveable { mutableStateOf<String?>(null) }
    var creandoGrupo by rememberSaveable { mutableStateOf(false) }

    val anterior = estado.cuentas.find { it.id == id }
    LaunchedEffect(anterior) {
        if (cargado || anterior == null) return@LaunchedEffect
        nombre = anterior.nombre
        grupoId = anterior.grupoId
        saldo = Dinero.aTexto(anterior.saldoInicialCentavos)
        esTarjeta = anterior.comportamiento == Comportamiento.TARJETA_CREDITO
        diaCorte = anterior.diaCorte?.toString().orEmpty()
        diaPago = anterior.diaPago?.toString().orEmpty()
        incluir = anterior.incluirEnTotal
        nota = anterior.nota.orEmpty()
        cargado = true
    }

    fun guardar() {
        val centavos = if (saldo.isBlank()) 0L else Dinero.parsear(saldo)
        val grupo = grupoId
        val dias = listOf(diaCorte, diaPago).filter { esTarjeta && it.isNotBlank() }
        error = when {
            grupo == null -> "Elige un grupo o crea uno."
            centavos == null -> "El saldo inicial no es válido."
            dias.any { it.trim().toIntOrNull() == null } -> "Los días de corte y pago van de 1 a 31."
            else -> null
        }
        if (grupo == null || centavos == null || error != null) return
        val cuenta = Cuenta(
            grupoId = grupo,
            nombre = nombre,
            moneda = anterior?.moneda ?: estado.moneda,
            comportamiento = if (esTarjeta) Comportamiento.TARJETA_CREDITO else Comportamiento.NORMAL,
            saldoInicialCentavos = centavos,
            incluirEnTotal = incluir,
            diaCorte = diaCorte.trim().toIntOrNull(),
            diaPago = diaPago.trim().toIntOrNull(),
            nota = nota,
            id = id,
        )
        viewModel.escribir({ _: Unit -> onVolver() }) {
            if (id == 0L) cuentas.insertar(cuenta) else cuentas.actualizar(cuenta)
        }
    }

    Pantalla(if (id == 0L) "Nueva cuenta" else "Editar cuenta", viewModel, onVolver = onVolver) { margen ->
        if (!cargado || !estado.cargado) return@Pantalla
        Column(
            Modifier.fillMaxSize().padding(margen).imePadding().verticalScroll(rememberScrollState()).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            OutlinedTextField(nombre, { nombre = it }, Modifier.fillMaxWidth(), label = { Text("Nombre") }, singleLine = true)
            val grupos = estado.grupos.filter { !it.archivado || it.id == grupoId }
            if (grupos.isEmpty()) {
                Text("Los grupos ordenan tus cuentas; por ejemplo, bancos o efectivo.")
                TextButton(onClick = { creandoGrupo = true }) { Text("+ Crear grupo") }
            } else {
                Selector(
                    "Grupo", grupos.find { it.id == grupoId }, grupos, { it.nombre }, { grupoId = it.id; error = null },
                    accion = "+ Crear grupo" to { creandoGrupo = true },
                )
            }
            OutlinedTextField(
                saldo, { saldo = it; error = null }, Modifier.fillMaxWidth(),
                label = { Text("Saldo inicial (${anterior?.moneda ?: estado.moneda})") },
                supportingText = { Text("Usa un signo menos si es una deuda.") },
                singleLine = true,
            )
            Opcion("Es una tarjeta de crédito", esTarjeta) { esTarjeta = it }
            AnimatedVisibility(esTarjeta) {
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    val numerico = KeyboardOptions(keyboardType = KeyboardType.Number)
                    OutlinedTextField(
                        diaCorte, { diaCorte = it }, Modifier.weight(1f), label = { Text("Día de corte") },
                        singleLine = true, keyboardOptions = numerico,
                    )
                    OutlinedTextField(
                        diaPago, { diaPago = it }, Modifier.weight(1f), label = { Text("Día de pago") },
                        singleLine = true, keyboardOptions = numerico,
                    )
                }
            }
            Opcion("Incluir en el patrimonio", incluir) { incluir = it }
            OutlinedTextField(nota, { nota = it }, Modifier.fillMaxWidth(), label = { Text("Nota") })
            error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
            Button(onClick = ::guardar, modifier = Modifier.fillMaxWidth()) { Text("Guardar") }
        }
    }

    if (creandoGrupo) {
        DialogoNombre("Nuevo grupo", onGuardar = { texto ->
            viewModel.escribir({ nuevoId: Long -> grupoId = nuevoId; creandoGrupo = false; error = null }) {
                grupos.insertar(GrupoCuenta(texto))
            }
        }, onCerrar = { creandoGrupo = false })
    }
}

@Composable
private fun Opcion(texto: String, activa: Boolean, onCambiar: (Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(texto, Modifier.weight(1f))
        Switch(checked = activa, onCheckedChange = onCambiar)
    }
}
