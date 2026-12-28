package com.miguel.gastos.android.ui

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.miguel.gastos.android.viewmodel.DetalleCuentaViewModel
import com.miguel.gastos.model.TipoMovimiento
import com.miguel.gastos.util.Dinero

@Composable
fun PantallaDetalleCuenta(
    viewModel: DetalleCuentaViewModel,
    onEditar: (Long) -> Unit,
    onAbrir: (Long) -> Unit,
    onVolver: () -> Unit,
) {
    val estado by viewModel.estado.collectAsStateWithLifecycle()
    val cuenta = estado.cuenta
    var ajustando by rememberSaveable { mutableStateOf(false) }
    var ajusteAEliminar by rememberSaveable { mutableStateOf<Long?>(null) }

    Pantalla(
        cuenta?.nombre.orEmpty(), viewModel,
        onVolver = onVolver,
        acciones = {
            if (cuenta != null) {
                IconButton(onClick = { onEditar(cuenta.id) }) {
                    Icon(Icons.Filled.Edit, contentDescription = "Editar cuenta")
                }
            }
        },
    ) { margen ->
        if (cuenta == null) return@Pantalla
        Column(Modifier.fillMaxSize().padding(margen)) {
            Column(Modifier.fillMaxWidth().padding(16.dp)) {
                Text("Saldo", style = MaterialTheme.typography.labelLarge)
                Text(Dinero.formatear(estado.saldo, cuenta.moneda), style = MaterialTheme.typography.headlineMedium)
                cuenta.nota?.let { Text(it, style = MaterialTheme.typography.bodyMedium) }
                estado.tarjeta?.let { t ->
                    fun monto(centavos: Long) = Dinero.formatear(centavos, cuenta.moneda)
                    Text(
                        "Ciclo actual: ${Fechas.formatear(t.ciclo.desde)} al ${Fechas.formatear(t.ciclo.hasta)}",
                        Modifier.padding(top = 8.dp), style = MaterialTheme.typography.labelLarge,
                    )
                    Text("Gastado en el ciclo: ${monto(t.gastoCiclo)}")
                    val limite = t.fechaPago
                    val vencido = t.porPagar > 0 && limite != null && Fechas.hoy() > limite
                    Text(
                        when {
                            t.porPagar == 0L -> "Nada por pagar del último corte"
                            limite == null -> "Por pagar del último corte: ${monto(t.porPagar)}"
                            vencido -> "Pago vencido desde el ${Fechas.formatear(limite)}: ${monto(t.porPagar)}"
                            else -> "Por pagar antes del ${Fechas.formatear(limite)}: ${monto(t.porPagar)}"
                        },
                        color = if (vencido) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface,
                    )
                }
                if (!cuenta.archivada) {
                    OutlinedButton(onClick = { ajustando = true }, Modifier.padding(top = 8.dp)) { Text("Ajustar saldo") }
                }
            }
            HorizontalDivider()
            SelectorMes(estado.periodo.desde, viewModel::cambiarMes)
            ListaPorDia(
                estado.movimientos,
                vacio = "No hay movimientos en este mes.",
            ) { m ->
                FilaMovimiento(m, estado.cuentas, estado.categorias, desdeCuenta = cuenta.id) {
                    if (m.tipo == TipoMovimiento.AJUSTE) ajusteAEliminar = m.id else onAbrir(m.id)
                }
            }
        }
    }

    if (ajustando && cuenta != null) {
        var texto by rememberSaveable { mutableStateOf(Dinero.aTexto(estado.saldo)) }
        val saldoReal = Dinero.parsear(texto)
        AlertDialog(
            onDismissRequest = { ajustando = false },
            title = { Text("Ajustar saldo") },
            text = {
                Column {
                    Text("Escribe el saldo real. Se registrará un ajuste por la diferencia, que no cuenta como gasto ni ingreso.")
                    OutlinedTextField(
                        texto, { texto = it }, Modifier.padding(top = 12.dp),
                        label = { Text("Saldo real") },
                        isError = saldoReal == null,
                        supportingText = saldoReal?.let {
                            { Text("Diferencia: ${Dinero.formatear(it - estado.saldo, cuenta.moneda)}") }
                        },
                        singleLine = true,
                    )
                }
            },
            confirmButton = {
                TextButton(
                    onClick = { saldoReal?.let(viewModel::ajustarSaldo); ajustando = false },
                    enabled = saldoReal != null,
                ) { Text("Ajustar") }
            },
            dismissButton = { TextButton(onClick = { ajustando = false }) { Text("Cancelar") } },
        )
    }
    ajusteAEliminar?.let { id ->
        DialogoConfirmar(
            "Ajuste de saldo", "¿Eliminar este ajuste? El saldo volverá a calcularse sin él.", "Eliminar",
            onConfirmar = { viewModel.escribir { movimientos.eliminar(id) } },
            onCerrar = { ajusteAEliminar = null },
        )
    }
}
