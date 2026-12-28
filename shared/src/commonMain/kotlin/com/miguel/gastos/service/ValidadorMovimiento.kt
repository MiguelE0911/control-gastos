package com.miguel.gastos.service

import com.miguel.gastos.model.Categoria
import com.miguel.gastos.model.Cuenta
import com.miguel.gastos.model.Movimiento
import com.miguel.gastos.model.TipoCategoria
import com.miguel.gastos.model.TipoMovimiento

/** Reglas de un movimiento según su tipo. */
object ValidadorMovimiento {

    /**
     * Devuelve el primer error, o `null` si es válido.
     *
     * @param cuenta cuenta, destino y categoría ya buscadas por id; `null` si no existen.
     * @param permitirArchivadas para restaurar respaldos, donde el historial usa cuentas archivadas.
     * @param anterior versión guardada al editar: conserva sus referencias aunque estén archivadas.
     */
    fun validar(
        movimiento: Movimiento,
        cuenta: Cuenta?,
        destino: Cuenta?,
        categoria: Categoria?,
        anterior: Movimiento? = null,
        permitirArchivadas: Boolean = false,
    ): String? {
        val m = movimiento
        val esTransferencia = m.tipo == TipoMovimiento.TRANSFERENCIA
        val tipoCategoria = when (m.tipo) {
            TipoMovimiento.GASTO -> TipoCategoria.GASTO
            TipoMovimiento.INGRESO -> TipoCategoria.INGRESO
            else -> null
        }
        return when {
            m.tipo == TipoMovimiento.AJUSTE && m.montoCentavos == 0L -> "El ajuste no puede ser cero."
            m.tipo != TipoMovimiento.AJUSTE && m.montoCentavos <= 0L -> "El monto debe ser mayor que cero."
            cuenta == null -> "La cuenta no existe."

            esTransferencia && m.cuentaDestinoId == null -> "Elige la cuenta de destino."
            esTransferencia && destino == null -> "La cuenta de destino no existe."
            esTransferencia && m.cuentaDestinoId == m.cuentaId -> "El origen y el destino deben ser cuentas distintas."
            esTransferencia && destino?.moneda != cuenta.moneda -> "Las dos cuentas deben tener la misma moneda."
            !esTransferencia && m.cuentaDestinoId != null -> "Solo las transferencias tienen cuenta de destino."

            tipoCategoria != null && m.categoriaId == null -> "Elige una categoría."
            tipoCategoria != null && categoria == null -> "La categoría no existe."
            tipoCategoria != null && categoria?.tipo != tipoCategoria -> "La categoría no corresponde al tipo de movimiento."
            tipoCategoria == null && m.categoriaId != null -> "Este tipo de movimiento no lleva categoría."

            permitirArchivadas -> null
            cuenta.archivada && !anterior.usaCuenta(cuenta.id) -> "La cuenta está archivada."
            destino?.archivada == true && !anterior.usaCuenta(destino.id) -> "La cuenta de destino está archivada."
            categoria?.archivada == true && anterior?.categoriaId != categoria.id -> "La categoría está archivada."
            else -> null
        }
    }

    private fun Movimiento?.usaCuenta(id: Long) = this != null && (cuentaId == id || cuentaDestinoId == id)
}
