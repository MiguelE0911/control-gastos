package com.miguel.gastos.android.viewmodel

import com.miguel.gastos.android.Datos
import com.miguel.gastos.model.Categoria
import com.miguel.gastos.model.Cuenta
import com.miguel.gastos.model.Movimiento
import com.miguel.gastos.service.FiltroMovimientos
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.update

data class EstadoBuscar(
    val resultados: List<Movimiento> = emptyList(),
    val cuentas: Map<Long, Cuenta> = emptyMap(),
    val categorias: Map<Long, Categoria> = emptyMap(),
    val etiquetas: List<String> = emptyList(),
)

class BuscarViewModel(datos: Datos) : PantallaViewModel(datos) {
    private val _filtro = MutableStateFlow(FiltroMovimientos())
    val filtro = _filtro.asStateFlow()

    private val _estado = MutableStateFlow(EstadoBuscar())
    val estado = _estado.asStateFlow()

    init {
        intentar {
            combine(_filtro, datos.cambios) { f, _ -> f }.collectLatest { f ->
                // Espera a que el usuario deje de escribir.
                if (f.texto.isNotBlank()) delay(200)
                _estado.value = datos.leer {
                    EstadoBuscar(
                        resultados = if (f.vacio) emptyList() else buscador.buscar(f),
                        cuentas = cuentas.listarTodas().associateBy { it.id },
                        categorias = categorias.listarTodas().associateBy { it.id },
                        etiquetas = movimientos.etiquetas(),
                    )
                }
            }
        }
    }

    fun filtrar(cambio: (FiltroMovimientos) -> FiltroMovimientos) = _filtro.update(cambio)
}
