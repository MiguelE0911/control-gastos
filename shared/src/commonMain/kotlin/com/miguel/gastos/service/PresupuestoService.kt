package com.miguel.gastos.service

import com.miguel.gastos.data.PresupuestoRepository
import com.miguel.gastos.model.Presupuesto
import com.miguel.gastos.model.TipoCategoria

enum class NivelPresupuesto { NORMAL, AVISO, EXCEDIDO }

data class AvancePresupuesto(val presupuesto: Presupuesto, val gastado: Long) {
    val restante: Long get() = presupuesto.montoCentavos - gastado
    val porcentaje: Long get() = gastado * 100 / presupuesto.montoCentavos

    /** Aviso desde el 80 %; excedido solo al superar el 100 %. */
    val nivel: NivelPresupuesto
        get() = when {
            restante < 0 -> NivelPresupuesto.EXCEDIDO
            porcentaje >= 80 -> NivelPresupuesto.AVISO
            else -> NivelPresupuesto.NORMAL
        }
}

class PresupuestoService(private val presupuestos: PresupuestoRepository, private val resumen: ResumenService) {

    /** Avance en el mes de [periodo]. Una categoría incluye sus subcategorías. */
    fun avance(periodo: Periodo, moneda: String): List<AvancePresupuesto> {
        val porCategoria = resumen.porCategoria(periodo, TipoCategoria.GASTO, moneda)
        return presupuestos.vigentes(periodo.claveMes).map {
            val gastado = if (it.categoriaId == null) porCategoria.values.sum() else porCategoria[it.categoriaId] ?: 0
            AvancePresupuesto(it, gastado)
        }
    }
}
