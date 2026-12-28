package com.miguel.gastos.service

import com.miguel.gastos.db.GastosDatabase
import com.miguel.gastos.model.Comportamiento
import com.miguel.gastos.model.Cuenta
import com.miguel.gastos.model.TipoMovimiento
import kotlinx.datetime.DateTimeUnit
import kotlinx.datetime.LocalDate
import kotlinx.datetime.plus

/** Estado de una tarjeta de crédito en su ciclo actual. */
data class CicloTarjeta(
    /** Del día siguiente al corte anterior hasta el próximo corte, incluido. */
    val ciclo: Periodo,
    val gastoCiclo: Long,
    /** Lo que falta por pagar de la deuda al último corte. */
    val porPagar: Long,
    /** Fecha límite de ese pago; `null` si la cuenta no tiene día de pago. */
    val fechaPago: LocalDate?,
)

class TarjetaService(private val db: GastosDatabase) {

    private val saldos = SaldoService(db)

    /** `null` si la cuenta no es una tarjeta o no tiene día de corte. */
    fun ciclo(cuenta: Cuenta, hoy: LocalDate): CicloTarjeta? {
        val diaCorte = cuenta.diaCorte
        if (cuenta.comportamiento != Comportamiento.TARJETA_CREDITO || diaCorte == null) return null
        val esteMes = conDia(hoy, 0, diaCorte)
        val proximo = if (esteMes >= hoy) esteMes else conDia(hoy, 1, diaCorte)
        val anterior = if (esteMes >= hoy) conDia(hoy, -1, diaCorte) else esteMes
        val ciclo = Periodo(anterior.plus(1, DateTimeUnit.DAY), proximo)

        val movimientos = db.movimientoQueries.listarPorCuenta(cuenta.id, ciclo.desde.toString(), hoy.toString()).executeAsList()
        // Una transferencia recibida es un pago; un ingreso, una devolución.
        val abonos = movimientos.filter {
            it.cuenta_destino_id == cuenta.id || it.tipo == TipoMovimiento.INGRESO.name ||
                it.tipo == TipoMovimiento.AJUSTE.name && it.monto_centavos > 0
        }.sumOf { it.monto_centavos }
        val deudaAlCorte = -(saldos.saldos(anterior)[cuenta.id] ?: 0)
        return CicloTarjeta(
            ciclo = ciclo,
            gastoCiclo = movimientos.filter { it.tipo == TipoMovimiento.GASTO.name }.sumOf { it.monto_centavos },
            porPagar = maxOf(0, deudaAlCorte - abonos),
            fechaPago = cuenta.diaPago?.let { dia ->
                conDia(anterior, 0, dia).takeIf { it > anterior } ?: conDia(anterior, 1, dia)
            },
        )
    }

    /** Fecha con ese [dia] en el mes de [base] desplazado [meses]; en meses cortos, el último día. */
    private fun conDia(base: LocalDate, meses: Int, dia: Int): LocalDate {
        val mes = Periodo.mesDe(base).desplazarMeses(meses)
        return minOf(mes.desde.plus(dia - 1, DateTimeUnit.DAY), mes.hasta)
    }
}
