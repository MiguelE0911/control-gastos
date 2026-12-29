package com.miguel.gastos.android.viewmodel

import android.net.Uri
import androidx.lifecycle.createSavedStateHandle
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.miguel.gastos.android.Datos
import com.miguel.gastos.android.respaldo.Frecuencia
import com.miguel.gastos.android.respaldo.RespaldoAutomatico
import com.miguel.gastos.android.ui.Fechas
import com.miguel.gastos.data.ConfiguracionRepository
import com.miguel.gastos.data.VersionBaseDatosException
import com.miguel.gastos.model.Categoria
import com.miguel.gastos.model.Cuenta
import com.miguel.gastos.model.GrupoCuenta
import com.miguel.gastos.model.Movimiento
import com.miguel.gastos.model.Plantilla
import com.miguel.gastos.model.Recurrente
import com.miguel.gastos.model.Tema
import com.miguel.gastos.model.TipoCategoria
import com.miguel.gastos.respaldo.RespaldoLeido
import com.miguel.gastos.service.CicloTarjeta
import com.miguel.gastos.service.Periodo
import com.miguel.gastos.service.Totales
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.update
import kotlinx.datetime.LocalDate
import java.io.InputStream
import java.io.OutputStream

fun fabricaViewModels(datos: Datos, respaldo: RespaldoAutomatico) = viewModelFactory {
    initializer { InicioViewModel(datos) }
    initializer { MovimientosViewModel(datos) }
    initializer { CuentasViewModel(datos) }
    initializer { CategoriasViewModel(datos) }
    initializer { FormularioMovimientoViewModel(datos) }
    initializer { RespaldoViewModel(datos, respaldo) }
    initializer { DetalleCuentaViewModel(datos, checkNotNull(createSavedStateHandle()["id"])) }
    initializer { AjustesViewModel(datos, respaldo) }
    initializer { ImportarViewModel(datos) }
    initializer { BuscarViewModel(datos) }
    initializer { EstadisticasViewModel(datos) }
    initializer { RecurrentesViewModel(datos) }
    initializer { PlantillasViewModel(datos) }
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
    val porDia: Map<LocalDate, Totales> = emptyMap(),
    val gastosPorCategoria: Map<Long, Long> = emptyMap(),
    val ingresosPorCategoria: Map<Long, Long> = emptyMap(),
    val cargado: Boolean = false,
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
                        porDia = resumen.porDia(p, moneda),
                        gastosPorCategoria = resumen.porCategoria(p, TipoCategoria.GASTO, moneda),
                        ingresosPorCategoria = resumen.porCategoria(p, TipoCategoria.INGRESO, moneda),
                        cargado = true,
                        cuentas = cuentas.listarTodas().associateBy { it.id },
                        categorias = categorias.listarTodas().associateBy { it.id },
                    )
                }
            }
        }
    }

    fun cambiarMes(meses: Int) = periodo.update { it.desplazarMeses(meses) }
}

data class EstadoDetalleCuenta(
    val cuenta: Cuenta? = null,
    val saldo: Long = 0,
    val periodo: Periodo = Periodo.mesDe(Fechas.hoy()),
    val movimientos: List<Movimiento> = emptyList(),
    val cuentas: Map<Long, Cuenta> = emptyMap(),
    val categorias: Map<Long, Categoria> = emptyMap(),
    val tarjeta: CicloTarjeta? = null,
)

class DetalleCuentaViewModel(datos: Datos, private val cuentaId: Long) : PantallaViewModel(datos) {
    private val periodo = MutableStateFlow(Periodo.mesDe(Fechas.hoy()))
    private val _estado = MutableStateFlow(EstadoDetalleCuenta())
    val estado = _estado.asStateFlow()

    init {
        intentar {
            combine(periodo, datos.cambios) { p, _ -> p }.collectLatest { p ->
                _estado.value = datos.leer {
                    val todas = cuentas.listarTodas().associateBy { it.id }
                    EstadoDetalleCuenta(
                        cuenta = todas[cuentaId],
                        saldo = saldos.saldos(Fechas.hoy())[cuentaId] ?: 0,
                        periodo = p,
                        movimientos = movimientos.listarPorCuenta(cuentaId, p),
                        tarjeta = todas[cuentaId]?.let { tarjetas.ciclo(it, Fechas.hoy()) },
                        cuentas = todas,
                        categorias = categorias.listarTodas().associateBy { it.id },
                    )
                }
            }
        }
    }

    fun cambiarMes(meses: Int) = periodo.update { it.desplazarMeses(meses) }

    fun ajustarSaldo(saldoReal: Long) = escribir({ creado: Boolean ->
        avisar(if (creado) "Saldo ajustado." else "El saldo ya era correcto.")
    }) { movimientos.ajustarSaldo(cuentaId, saldoReal, Fechas.hoy(), Fechas.ahora()) }
}

data class Apariencia(val tema: Tema = Tema.SISTEMA, val acento: Int? = ConfiguracionRepository.ACENTO_POR_DEFECTO)

class AjustesViewModel(datos: Datos, automatico: RespaldoAutomatico) : PantallaViewModel(datos) {
    val respaldo = automatico.estado

    fun avisarSinNavegador() = avisar("No hay ninguna app para abrir enlaces.")

    private val _apariencia = MutableStateFlow(Apariencia())
    val apariencia = _apariencia.asStateFlow()

    init {
        intentar {
            datos.cambios.collectLatest {
                _apariencia.value = datos.leer { Apariencia(configuracion.tema, configuracion.acento) }
            }
        }
    }

    fun elegirTema(tema: Tema) = escribir { configuracion.tema = tema }

    fun elegirAcento(tono: Int?) = escribir { configuracion.acento = tono }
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
    val plantillas: List<Plantilla> = emptyList(),
)

class FormularioMovimientoViewModel(datos: Datos) : PantallaViewModel(datos) {
    private val _estado = MutableStateFlow(EstadoFormulario())
    val estado = _estado.asStateFlow()

    init {
        intentar {
            datos.cambios.collectLatest {
                _estado.value = datos.leer {
                    EstadoFormulario(cuentas.listarTodas(), categorias.listarTodas(), movimientos.etiquetas(), true, plantillas.listarTodas())
                }
            }
        }
    }

    fun guardar(movimiento: Movimiento, alTerminar: () -> Unit) = escribir({ _: Unit -> alTerminar() }) {
        if (movimiento.id == 0L) movimientos.insertar(movimiento) else movimientos.actualizar(movimiento)
    }

    /** Guarda la regla y registra enseguida lo que ya corresponda. */
    fun guardarRecurrente(regla: Recurrente, alTerminar: () -> Unit) = intentar {
        datos.escribir { if (regla.id == 0L) recurrentes.insertar(regla) else recurrentes.actualizar(regla) }
        datos.registrarRecurrentes()
        alTerminar()
    }

    fun guardarPlantilla(plantilla: Plantilla, alTerminar: () -> Unit) = escribir({ _: Long ->
        alTerminar()
        avisar("Plantilla guardada.")
    }) { plantillas.insertar(plantilla) }

    fun eliminar(id: Long, alTerminar: () -> Unit) =
        escribir({ _: Unit -> alTerminar() }) { movimientos.eliminar(id) }
}

class RespaldoViewModel(datos: Datos, private val automatico: RespaldoAutomatico) : PantallaViewModel(datos) {
    val estado = automatico.estado

    private val _pendiente = MutableStateFlow<RespaldoLeido?>(null)

    /** Respaldo ya validado que espera la confirmación del usuario. */
    val pendiente = _pendiente.asStateFlow()

    private val _hayCopiaPrevia = MutableStateFlow(false)
    val hayCopiaPrevia = _hayCopiaPrevia.asStateFlow()

    init {
        intentar { _hayCopiaPrevia.value = datos.ultimaCopiaPrevia() != null }
    }

    fun exportarJson(abrir: () -> OutputStream?) = exportar(abrir, esRespaldo = true) { salida ->
        datos.leer { salida.write(respaldo.exportarJson().toByteArray()) }
    }

    fun exportarCsv(abrir: () -> OutputStream?) = exportar(abrir) { salida ->
        // Con BOM, para que las hojas de cálculo reconozcan los acentos.
        datos.leer { salida.write(("\uFEFF" + respaldo.exportarCsv()).toByteArray()) }
    }

    fun exportarBaseDatos(abrir: () -> OutputStream?) =
        exportar(abrir, esRespaldo = true) { datos.copiarBaseDatos(it) }

    fun elegirFrecuencia(frecuencia: Frecuencia) = intentar { automatico.elegirFrecuencia(frecuencia) }

    /** Guarda la carpeta y, si se indica, activa la [frecuencia] que estaba esperando por ella. */
    fun elegirCarpeta(uri: Uri, frecuencia: Frecuencia?) = intentar {
        automatico.elegirCarpeta(uri)
        if (frecuencia != null) automatico.elegirFrecuencia(frecuencia)
    }

    fun elegirCopias(copias: Int) = automatico.elegirCopias(copias)

    fun respaldarAhora() = intentar {
        if (automatico.respaldar()) avisar("Respaldo guardado en la carpeta.")
    }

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

    private fun exportar(
        abrir: () -> OutputStream?,
        esRespaldo: Boolean = false,
        escribir: suspend (OutputStream) -> Unit,
    ) = intentar {
        val salida = datos.leer { checkNotNull(abrir()) { "no se pudo abrir el archivo." } }
        salida.use { escribir(it) }
        if (esRespaldo) automatico.registrarManual()
        avisar("Archivo guardado.")
    }
}
