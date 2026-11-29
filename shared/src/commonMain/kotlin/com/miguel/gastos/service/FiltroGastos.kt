package com.miguel.gastos.service

import com.miguel.gastos.model.Gasto
import kotlinx.datetime.DateTimeUnit
import kotlinx.datetime.LocalDate
import kotlinx.datetime.minus
import kotlinx.datetime.number
import kotlinx.datetime.plus

/** Filtros de período predefinidos. */
enum class PeriodoFiltro(val etiqueta: String) {
    TODO("Todo"),
    ESTE_MES("Este mes"),
    MES_ANTERIOR("Mes anterior"),
    ESTE_ANIO("Este año"),
}

/**
 * Reglas de filtrado de gastos (tipo, período y búsqueda), agnósticas de plataforma.
 *
 * "Hoy" se recibe como parámetro para no depender del reloj del sistema y poder
 * probar la lógica de forma determinista.
 */
class FiltroGastos(private val calculator: ReporteCalculator = ReporteCalculator()) {

    /** Rango inclusivo del [periodo] respecto a [hoy]; `null` si es [PeriodoFiltro.TODO]. */
    fun rangoDe(periodo: PeriodoFiltro, hoy: LocalDate): ClosedRange<LocalDate>? {
        val inicioMes = LocalDate(hoy.year, hoy.month.number, 1)
        return when (periodo) {
            PeriodoFiltro.TODO -> null
            PeriodoFiltro.ESTE_MES -> inicioMes..finDeMes(inicioMes)
            PeriodoFiltro.MES_ANTERIOR -> {
                val inicioAnterior = inicioMes.minus(1, DateTimeUnit.MONTH)
                inicioAnterior..finDeMes(inicioAnterior)
            }
            PeriodoFiltro.ESTE_ANIO -> LocalDate(hoy.year, 1, 1)..LocalDate(hoy.year, 12, 31)
        }
    }

    /** Aplica los filtros combinados; `tipo == null` y búsqueda en blanco no filtran. */
    fun filtrar(
        gastos: List<Gasto>,
        tipo: GastoTipo?,
        periodo: PeriodoFiltro,
        busqueda: String,
        hoy: LocalDate,
    ): List<Gasto> {
        var lista = gastos
        rangoDe(periodo, hoy)?.let { rango ->
            lista = calculator.filtrarPorPeriodo(lista, rango.start, rango.endInclusive)
        }
        if (tipo != null) lista = lista.filter { it.tipoGasto == tipo.name }
        val texto = busqueda.trim()
        if (texto.isNotEmpty()) lista = lista.filter { it.descripcion.contains(texto, ignoreCase = true) }
        return lista
    }

    private fun finDeMes(inicioMes: LocalDate): LocalDate =
        inicioMes.plus(1, DateTimeUnit.MONTH).minus(1, DateTimeUnit.DAY)
}
