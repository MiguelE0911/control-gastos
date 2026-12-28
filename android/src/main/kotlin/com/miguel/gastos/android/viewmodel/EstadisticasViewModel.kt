package com.miguel.gastos.android.viewmodel

import com.miguel.gastos.android.Datos
import com.miguel.gastos.android.ui.Fechas
import com.miguel.gastos.model.Categoria
import com.miguel.gastos.model.TipoCategoria
import com.miguel.gastos.service.AvancePresupuesto
import com.miguel.gastos.service.Estadisticas
import com.miguel.gastos.service.Periodo
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.update

data class EstadoEstadisticas(
    val periodo: Periodo,
    val etiqueta: String?,
    val moneda: String,
    val datos: Estadisticas,
    val presupuestos: List<AvancePresupuesto>,
    val categorias: Map<Long, Categoria>,
    val etiquetas: List<String>,
) {
    /** Categorías de gasto principales y activas, que son las que admiten presupuesto. */
    val presupuestables: List<Categoria>
        get() = categorias.values.filter { it.tipo == TipoCategoria.GASTO && it.padreId == null && !it.archivada }
}

class EstadisticasViewModel(datos: Datos) : PantallaViewModel(datos) {
    private val periodo = MutableStateFlow(Periodo.mesDe(Fechas.hoy()))
    private val etiqueta = MutableStateFlow<String?>(null)
    private val _estado = MutableStateFlow<EstadoEstadisticas?>(null)

    /** `null` hasta la primera lectura. */
    val estado = _estado.asStateFlow()

    init {
        intentar {
            combine(periodo, etiqueta, datos.cambios) { p, e, _ -> p to e }.collectLatest { (p, e) ->
                _estado.value = datos.leer {
                    val moneda = configuracion.monedaPorDefecto
                    EstadoEstadisticas(
                        periodo = p,
                        etiqueta = e,
                        moneda = moneda,
                        datos = estadisticas.analizar(p, Fechas.hoy(), moneda, e),
                        presupuestos = avancePresupuestos.avance(p, moneda),
                        categorias = categorias.listarTodas().associateBy { it.id },
                        etiquetas = movimientos.etiquetas(),
                    )
                }
            }
        }
    }

    fun cambiarMes(meses: Int) = periodo.update { it.desplazarMeses(meses) }

    fun filtrarEtiqueta(valor: String?) {
        etiqueta.value = valor
    }

    fun definirPresupuesto(categoriaId: Long?, centavos: Long) {
        val mes = periodo.value.claveMes
        escribir { presupuestos.definir(categoriaId, centavos, mes) }
    }

    fun quitarPresupuesto(categoriaId: Long?) {
        val mes = periodo.value.claveMes
        escribir { presupuestos.quitar(categoriaId, mes) }
    }
}
