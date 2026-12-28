package com.miguel.gastos.android.viewmodel

import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.miguel.gastos.android.Datos
import com.miguel.gastos.data.BaseDatos
import com.miguel.gastos.importacion.ImportacionException
import com.miguel.gastos.model.ReglaException
import com.miguel.gastos.respaldo.FormatoRespaldoException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

/** Base de los ViewModels: mensajes para el usuario y escrituras con manejo de errores. */
abstract class PantallaViewModel(protected val datos: Datos) : ViewModel() {

    private val _mensaje = MutableStateFlow<String?>(null)
    val mensaje = _mensaje.asStateFlow()

    fun consumirMensaje() {
        _mensaje.value = null
    }

    protected fun avisar(texto: String) {
        _mensaje.value = texto
    }

    /** Lanza [bloque] y muestra un mensaje si falla. */
    protected fun intentar(bloque: suspend () -> Unit) {
        viewModelScope.launch {
            try {
                bloque()
            } catch (e: CancellationException) {
                throw e
            } catch (e: ReglaException) {
                avisar(e.message.orEmpty())
            } catch (e: ImportacionException) {
                avisar(e.message.orEmpty())
            } catch (e: FormatoRespaldoException) {
                avisar(e.message.orEmpty())
            } catch (e: Exception) {
                Log.e("Finanzas", "Operación fallida", e)
                avisar("No se pudo completar la operación: ${e.message}")
            }
        }
    }

    /** Escribe en la BD y, solo si va bien, llama a [alTerminar] con el resultado. */
    fun <T> escribir(alTerminar: (T) -> Unit = {}, bloque: BaseDatos.() -> T) =
        intentar { alTerminar(datos.escribir(bloque)) }
}
