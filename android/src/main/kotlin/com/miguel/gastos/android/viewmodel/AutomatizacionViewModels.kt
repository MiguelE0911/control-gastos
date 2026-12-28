package com.miguel.gastos.android.viewmodel

import com.miguel.gastos.android.Datos
import com.miguel.gastos.android.ui.Fechas
import com.miguel.gastos.model.Categoria
import com.miguel.gastos.model.Cuenta
import com.miguel.gastos.model.Plantilla
import com.miguel.gastos.model.Recurrente
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest

data class EstadoRecurrentes(
    val reglas: List<Recurrente> = emptyList(),
    val cuentas: Map<Long, Cuenta> = emptyMap(),
    val categorias: Map<Long, Categoria> = emptyMap(),
    val cargado: Boolean = false,
)

class RecurrentesViewModel(datos: Datos) : PantallaViewModel(datos) {
    private val _estado = MutableStateFlow(EstadoRecurrentes())
    val estado = _estado.asStateFlow()

    init {
        intentar {
            datos.cambios.collectLatest {
                _estado.value = datos.leer {
                    EstadoRecurrentes(
                        recurrentes.listarTodos(),
                        cuentas.listarTodas().associateBy { it.id },
                        categorias.listarTodas().associateBy { it.id },
                        cargado = true,
                    )
                }
            }
        }
    }

    fun pausar(id: Long) = escribir { recurrentes.pausar(id) }

    fun reanudar(id: Long) = intentar {
        datos.escribir { recurrentes.reanudar(id, Fechas.hoy()) }
        datos.registrarRecurrentes()
    }

    fun eliminar(id: Long) = escribir { recurrentes.eliminar(id) }
}

class PlantillasViewModel(datos: Datos) : PantallaViewModel(datos) {
    private val _estado = MutableStateFlow<List<Plantilla>?>(null)

    /** `null` hasta la primera lectura. */
    val estado = _estado.asStateFlow()

    init {
        intentar { datos.cambios.collectLatest { _estado.value = datos.leer { plantillas.listarTodas() } } }
    }
}
