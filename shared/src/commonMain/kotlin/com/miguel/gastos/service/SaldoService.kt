package com.miguel.gastos.service

import com.miguel.gastos.db.GastosDatabase
import kotlinx.datetime.LocalDate

/** Saldos calculados en SQL; nunca se guardan. */
class SaldoService(private val db: GastosDatabase) {

    /** Saldo en centavos por id de cuenta, contando movimientos hasta [hasta] incluida. */
    fun saldos(hasta: LocalDate): Map<Long, Long> =
        db.cuentaQueries.saldos(hasta.toString()).executeAsList().associate { it.id to it.saldo }

    /** Suma por moneda de las cuentas no archivadas que cuentan para el total. */
    fun patrimonio(hasta: LocalDate): Map<String, Long> {
        val saldos = saldos(hasta)
        return db.cuentaQueries.listar().executeAsList()
            .filter { it.archivada == 0L && it.incluir_en_total == 1L }
            .groupBy { it.moneda }
            .mapValues { (_, cuentas) -> cuentas.sumOf { saldos.getValue(it.id) } }
    }
}
