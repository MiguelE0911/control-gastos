package com.miguel.gastos.android.viewmodel

import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.miguel.gastos.android.Datos
import com.miguel.gastos.android.ui.Fechas
import com.miguel.gastos.data.VersionBaseDatosException
import com.miguel.gastos.model.Categoria
import com.miguel.gastos.model.Cuenta
import com.miguel.gastos.model.GrupoCuenta
import com.miguel.gastos.model.Movimiento
import com.miguel.gastos.respaldo.RespaldoLeido
import com.miguel.gastos.service.Periodo
import com.miguel.gastos.service.Totales
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.update
import java.io.InputStream
import java.io.OutputStream

fun fabricaViewModels(datos: Datos) = viewModelFactory {
    initializer { InicioViewModel(datos) }
    initializer { MovimientosViewModel(datos) }
    initializer { CuentasViewModel(datos) }
    initializer { CategoriasViewModel(datos) }
    initializer { FormularioMovimientoViewModel(datos) }
    initializer { RespaldoViewModel(datos) }
}

sealed interface EstadoInicio {
    data object Cargando : EstadoInicio
    data class Error(val mensaje: String) : EstadoInicio

    /** Aún no hay cuentas. */
    data object Vacio : EstadoInicio
    data object Listo : EstadoInicio
}

/** Abre la BD y decide si se muestra la bienvenida. */
class InicioViewModel(datos: Datos) : PantallaViewModel(datos) {
    private val _estado = MutableStateFlow<EstadoInicio>(EstadoInicio.Cargando)
    val estado = _estado.asStateFlow()

    init {
        intentar {
            datos.cambios.collect {
                _estado.value = try {
                    if (datos.leer { cuentas.listarTodas().isEmpty() }) EstadoInicio.Vacio else EstadoInicio.Listo
                } catch (e: CancellationException) {
                    throw e
                } catch (e: VersionBaseDatosException) {
                    EstadoInicio.Error(e.message.orEmpty())
                } catch (e: Exception) {
                    EstadoInicio.Error("No se pudieron abrir los datos: ${e.message}")
                }
            }
        }
    }
}

data class EstadoMovimientos(
    val periodo: Periodo = Periodo.mesDe(Fechas.hoy()),
    val moneda: String = "",
    val movimientos: List<Movimiento> = emptyList(),
    val totales: Totales = Totales(),
    val cuentas: Map<Long, Cuenta> = emptyMap(),
    val categorias: Map<Long, Categoria> = emptyMap(),
)

class MovimientosViewModel(datos: Datos) : PantallaViewModel(datos) {
    private val periodo = MutableStateFlow(Periodo.mesDe(Fechas.hoy()))
    private val _estado = MutableStateFlow(EstadoMovimientos())
    val estado = _estado.asStateFlow()

    init {
        intentar {
            combine(periodo, datos.cambios) { p, _ -> p }.collectLatest { p ->
                _estado.value = datos.leer {
                    val moneda = configuracion.monedaPorDefecto
                    EstadoMovimientos(
                        periodo = p,
                        moneda = moneda,
                        movimientos = movimientos.listarEntre(p),
                        totales = resumen.totales(p, moneda),
                        cuentas = cuentas.listarTodas().associateBy { it.id },
                        categorias = categorias.listarTodas().associateBy { it.id },
                    )
                }
            }
        }
    }

    fun cambiarMes(meses: Int) = periodo.update { it.desplazarMeses(meses) }
}

data class EstadoCuentas(
    val grupos: List<GrupoCuenta> = emptyList(),
    val cuentas: List<Cuenta> = emptyList(),
    val saldos: Map<Long, Long> = emptyMap(),
    val patrimonio: Map<String, Long> = emptyMap(),
    val moneda: String = "",
    val cargado: Boolean = false,
)

class CuentasViewModel(datos: Datos) : PantallaViewModel(datos) {
    private val _estado = MutableStateFlow(EstadoCuentas())
    val estado = _estado.asStateFlow()

    init {
        intentar {
            datos.cambios.collectLatest {
                val hoy = Fechas.hoy()
                _estado.value = datos.leer {
                    EstadoCuentas(
                        grupos = grupos.listarTodos(),
                        cuentas = cuentas.listarTodas(),
                        saldos = saldos.saldos(hoy),
                        patrimonio = saldos.patrimonio(hoy),
                        moneda = configuracion.monedaPorDefecto,
                        cargado = true,
                    )
                }
            }
        }
    }
}

class CategoriasViewModel(datos: Datos) : PantallaViewModel(datos) {
    private val _estado = MutableStateFlow<List<Categoria>>(emptyList())
    val estado = _estado.asStateFlow()

    init {
        intentar {
            datos.cambios.collectLatest { _estado.value = datos.leer { categorias.listarTodas() } }
        }
    }
}

data class EstadoFormulario(
    val cuentas: List<Cuenta> = emptyList(),
    val categorias: List<Categoria> = emptyList(),
    val etiquetas: List<String> = emptyList(),
    val cargado: Boolean = false,
)

class FormularioMovimientoViewModel(datos: Datos) : PantallaViewModel(datos) {
    private val _estado = MutableStateFlow(EstadoFormulario())
    val estado = _estado.asStateFlow()

    init {
        intentar {
            datos.cambios.collectLatest {
                _estado.value = datos.leer {
                    EstadoFormulario(cuentas.listarTodas(), categorias.listarTodas(), movimientos.etiquetas(), true)
                }
            }
        }
    }

    fun guardar(movimiento: Movimiento, alTerminar: () -> Unit) = escribir({ _: Unit -> alTerminar() }) {
        if (movimiento.id == 0L) movimientos.insertar(movimiento) else movimientos.actualizar(movimiento)
    }

    fun eliminar(id: Long, alTerminar: () -> Unit) =
        escribir({ _: Unit -> alTerminar() }) { movimientos.eliminar(id) }
}

class RespaldoViewModel(datos: Datos) : PantallaViewModel(datos) {
    private val _pendiente = MutableStateFlow<RespaldoLeido?>(null)

    /** Respaldo ya validado que espera la confirmación del usuario. */
    val pendiente = _pendiente.asStateFlow()

    private val _hayCopiaPrevia = MutableStateFlow(false)
    val hayCopiaPrevia = _hayCopiaPrevia.asStateFlow()

    init {
        intentar { _hayCopiaPrevia.value = datos.ultimaCopiaPrevia() != null }
    }

    fun exportarJson(abrir: () -> OutputStream?) = exportar(abrir) { salida ->
        datos.leer { salida.write(respaldo.exportarJson().toByteArray()) }
    }

    fun exportarCsv(abrir: () -> OutputStream?) = exportar(abrir) { salida ->
        // Con BOM, para que las hojas de cálculo reconozcan los acentos.
        datos.leer { salida.write(("\uFEFF" + respaldo.exportarCsv()).toByteArray()) }
    }

    fun exportarBaseDatos(abrir: () -> OutputStream?) = exportar(abrir) { datos.copiarBaseDatos(it) }

    fun leer(abrir: () -> InputStream?) = intentar {
        _pendiente.value = datos.leer {
            val entrada = checkNotNull(abrir()) { "no se pudo abrir el archivo." }
            respaldo.leer(entrada.use { it.readBytes().decodeToString() })
        }
    }

    fun leerCopiaPrevia() = intentar {
        val archivo = checkNotNull(datos.ultimaCopiaPrevia()) { "no hay ninguna copia previa." }
        _pendiente.value = datos.leer { respaldo.leer(archivo.readText()) }
    }

    fun cancelar() {
        _pendiente.value = null
    }

    fun restaurar() {
        val leido = _pendiente.value ?: return
        _pendiente.value = null
        intentar {
            datos.guardarCopiaPrevia()
            _hayCopiaPrevia.value = true
            datos.escribir { respaldo.restaurar(leido) }
            avisar("Respaldo restaurado: ${leido.numeroMovimientos} movimientos.")
        }
    }

    private fun exportar(abrir: () -> OutputStream?, escribir: suspend (OutputStream) -> Unit) = intentar {
        val salida = datos.leer { checkNotNull(abrir()) { "no se pudo abrir el archivo." } }
        salida.use { escribir(it) }
        avisar("Archivo guardado.")
    }
}
