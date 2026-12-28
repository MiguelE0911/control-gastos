package com.miguel.gastos.android.viewmodel

import com.miguel.gastos.android.Datos
import com.miguel.gastos.importacion.ArchivoMoneyManager
import com.miguel.gastos.importacion.DestinoCuenta
import com.miguel.gastos.importacion.LectorXlsx
import com.miguel.gastos.importacion.ResultadoImportacion
import com.miguel.gastos.importacion.VistaPreviaImportacion
import com.miguel.gastos.model.Cuenta
import com.miguel.gastos.model.GrupoCuenta
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.update
import java.io.InputStream

data class EstadoImportar(
    val vista: VistaPreviaImportacion? = null,
    val resultado: ResultadoImportacion? = null,
    val ocupado: Boolean = false,
    val grupos: List<GrupoCuenta> = emptyList(),
    val cuentas: List<Cuenta> = emptyList(),
)

class ImportarViewModel(datos: Datos) : PantallaViewModel(datos) {
    private var archivo: ArchivoMoneyManager? = null
    private val _estado = MutableStateFlow(EstadoImportar())
    val estado = _estado.asStateFlow()

    init {
        intentar {
            datos.cambios.collectLatest {
                val (grupos, cuentas) = datos.leer {
                    grupos.listarTodos().filter { !it.archivado } to cuentas.listarTodas().filter { !it.archivada }
                }
                _estado.update { it.copy(grupos = grupos, cuentas = cuentas) }
            }
        }
    }

    fun leer(abrir: () -> InputStream?) = ocupado {
        val (leido, vista) = datos.leer {
            val entrada = checkNotNull(abrir()) { "no se pudo abrir el archivo." }
            val leido = ArchivoMoneyManager.leer(entrada.use(LectorXlsx::leer))
            leido to importador.vistaPrevia(leido)
        }
        archivo = leido
        _estado.update { it.copy(vista = vista, resultado = null) }
    }

    fun importar(destinos: Map<String, DestinoCuenta>) = ocupado {
        val leido = checkNotNull(archivo) { "elige de nuevo el archivo." }
        datos.guardarCopiaPrevia()
        val resultado = datos.escribir { importador.importar(leido, destinos) }
        archivo = null
        _estado.update { it.copy(vista = null, resultado = resultado) }
    }

    /** Evita lanzar dos operaciones a la vez con toques repetidos. */
    private fun ocupado(bloque: suspend () -> Unit) {
        if (_estado.value.ocupado) return
        _estado.update { it.copy(ocupado = true) }
        intentar {
            try {
                bloque()
            } finally {
                _estado.update { it.copy(ocupado = false) }
            }
        }
    }
}
