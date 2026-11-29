package com.miguel.gastos.android.viewmodel

import android.database.SQLException
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.miguel.gastos.android.ui.Fechas
import com.miguel.gastos.data.GastoRepository
import com.miguel.gastos.model.Gasto
import com.miguel.gastos.respaldo.FormatoRespaldo
import com.miguel.gastos.respaldo.FormatoRespaldoException
import com.miguel.gastos.respaldo.RespaldoService
import com.miguel.gastos.service.FiltroGastos
import com.miguel.gastos.service.GastoTipo
import com.miguel.gastos.service.PeriodoFiltro
import com.miguel.gastos.service.ReporteCalculator
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream

data class GastosUiState(
    val cargando: Boolean = true,
    val tipo: GastoTipo? = null,
    val periodo: PeriodoFiltro = PeriodoFiltro.TODO,
    val busqueda: String = "",
    val gastosFiltrados: List<Gasto> = emptyList(),
    val totalFiltrado: Double = 0.0,
    val totalGeneral: Double = 0.0,
    val totalFijo: Double = 0.0,
    val totalVariable: Double = 0.0,
    val totalOcio: Double = 0.0,
    /** Mensaje puntual para mostrar en un Snackbar (resultado de exportar/importar). */
    val mensaje: String? = null,
) {
    val hayFiltros: Boolean
        get() = tipo != null || periodo != PeriodoFiltro.TODO || busqueda.isNotBlank()
}

/**
 * ViewModel de la pantalla de gastos.
 *
 * Envuelve la API **síncrona** del `GastoRepository` compartido con corrutinas:
 * las operaciones de disco se ejecutan en [Dispatchers.IO] y el resultado se
 * expone como un único [StateFlow] inmutable.
 */
class GastosViewModel(private val repository: GastoRepository) : ViewModel() {

    private val reporte = ReporteCalculator()
    private val filtro = FiltroGastos(reporte)
    private val respaldo = RespaldoService()
    private var todos: List<Gasto> = emptyList()

    private val _state = MutableStateFlow(GastosUiState())
    val state: StateFlow<GastosUiState> = _state.asStateFlow()

    init {
        recargar()
    }

    fun recargar() {
        viewModelScope.launch {
            _state.update { it.copy(cargando = true) }
            val lista = withContext(Dispatchers.IO) { repository.listarTodos() }
            todos = lista
            recalcular(cargando = false)
        }
    }

    fun guardar(gasto: Gasto, esNuevo: Boolean) {
        viewModelScope.launch {
            withContext(Dispatchers.IO) {
                if (esNuevo) repository.insertar(gasto) else repository.actualizar(gasto)
            }
            recargar()
        }
    }

    fun eliminar(id: Int) {
        viewModelScope.launch {
            withContext(Dispatchers.IO) { repository.eliminar(id) }
            recargar()
        }
    }

    /** Escribe todos los gastos en el formato indicado (UTF-8) en el destino elegido por el usuario. */
    fun exportar(formato: FormatoRespaldo, abrirSalida: () -> OutputStream?) {
        viewModelScope.launch {
            val mensaje = try {
                val total = withContext(Dispatchers.IO) {
                    val gastos = repository.listarTodos()
                    val salida = abrirSalida() ?: throw IOException("No se pudo abrir el archivo de destino.")
                    salida.bufferedWriter(Charsets.UTF_8).use { it.write(respaldo.exportar(gastos, formato)) }
                    gastos.size
                }
                "Exportados $total gasto(s) a ${formato.name}."
            } catch (e: IOException) {
                "Error al exportar: ${e.message}"
            }
            _state.update { it.copy(mensaje = mensaje) }
        }
    }

    /** Lee un respaldo JSON/CSV (formato autodetectado) e importa los gastos que no existan. */
    fun importar(abrirEntrada: () -> InputStream?) {
        viewModelScope.launch {
            val mensaje = try {
                val resultado = withContext(Dispatchers.IO) {
                    val entrada = abrirEntrada() ?: throw IOException("No se pudo abrir el archivo.")
                    val texto = entrada.bufferedReader(Charsets.UTF_8).use { it.readText() }
                    repository.importar(respaldo.importar(texto))
                }
                "Importados ${resultado.importados} gasto(s); ${resultado.omitidos} duplicado(s) omitido(s)."
            } catch (e: FormatoRespaldoException) {
                "Archivo no válido. ${e.message}"
            } catch (e: IOException) {
                "Error al importar: ${e.message}"
            } catch (e: SQLException) {
                "Error al guardar los gastos importados: ${e.message}"
            }
            _state.update { it.copy(mensaje = mensaje) }
            recargar()
        }
    }

    fun consumirMensaje() {
        _state.update { it.copy(mensaje = null) }
    }

    fun setTipo(tipo: GastoTipo?) {
        _state.update { it.copy(tipo = tipo) }
        recalcular()
    }

    fun setPeriodo(periodo: PeriodoFiltro) {
        _state.update { it.copy(periodo = periodo) }
        recalcular()
    }

    fun setBusqueda(texto: String) {
        _state.update { it.copy(busqueda = texto) }
        recalcular()
    }

    fun limpiarFiltros() {
        _state.update { it.copy(tipo = null, periodo = PeriodoFiltro.TODO, busqueda = "") }
        recalcular()
    }

    private fun recalcular(cargando: Boolean = _state.value.cargando) {
        val filtros = _state.value
        val lista = filtro.filtrar(todos, filtros.tipo, filtros.periodo, filtros.busqueda, Fechas.hoy())

        _state.update {
            it.copy(
                cargando = cargando,
                gastosFiltrados = lista,
                totalFiltrado = lista.sumOf { g -> g.monto },
                totalGeneral = reporte.totalGeneral(todos),
                totalFijo = reporte.totalPorTipo(todos, GastoTipo.FIJO),
                totalVariable = reporte.totalPorTipo(todos, GastoTipo.VARIABLE),
                totalOcio = reporte.totalPorTipo(todos, GastoTipo.OCIO),
            )
        }
    }

    companion object {
        fun factory(repository: GastoRepository): ViewModelProvider.Factory = viewModelFactory {
            initializer { GastosViewModel(repository) }
        }
    }
}
