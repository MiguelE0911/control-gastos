package com.miguel.gastos.respaldo

import com.miguel.gastos.model.Gasto
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import kotlin.math.abs
import kotlin.math.roundToLong

/**
 * Exportación/importación de gastos en JSON o CSV (respaldo y sincronización manual).
 *
 * - **JSON**: `{"version": 1, "gastos": [ {...}, ... ]}`.
 * - **CSV** (RFC 4180, UTF-8, separador `,`): cabecera
 *   `tipo,descripcion,monto,fecha,dia_pago,subcategoria,es_recurrente`; fecha ISO-8601,
 *   monto con punto decimal y `es_recurrente` como 0/1.
 *
 * La importación es todo-o-nada: si un registro es inválido se lanza
 * [FormatoRespaldoException] indicando la línea (CSV) o el registro (JSON).
 */
class RespaldoService {

    private val json = Json {
        prettyPrint = true
        encodeDefaults = true
        explicitNulls = false
        ignoreUnknownKeys = true
    }

    // ---------------------------------------------------------------- Exportar

    fun exportar(gastos: List<Gasto>, formato: FormatoRespaldo): String = when (formato) {
        FormatoRespaldo.JSON -> exportarJson(gastos)
        FormatoRespaldo.CSV -> exportarCsv(gastos)
    }

    fun exportarJson(gastos: List<Gasto>): String =
        json.encodeToString(Respaldo.serializer(), Respaldo(gastos = gastos.map { it.aRespaldo() }))

    fun exportarCsv(gastos: List<Gasto>): String = buildString {
        append(COLUMNAS.joinToString(SEPARADOR.toString())).append('\n')
        for (g in gastos.map { it.aRespaldo() }) {
            val campos = listOf(
                g.tipo,
                g.descripcion,
                formatearMonto(g.monto),
                g.fecha,
                g.diaPago?.toString().orEmpty(),
                g.subcategoria.orEmpty(),
                g.esRecurrente?.let { if (it) "1" else "0" }.orEmpty(),
            )
            append(campos.joinToString(SEPARADOR.toString()) { escaparCsv(it) }).append('\n')
        }
    }

    // ---------------------------------------------------------------- Importar

    /** Detecta el formato por el contenido: `{` o `[` inicial → JSON; si no, CSV. */
    fun detectarFormato(texto: String): FormatoRespaldo {
        val primero = texto.removePrefix(BOM).firstOrNull { !it.isWhitespace() }
        return if (primero == '{' || primero == '[') FormatoRespaldo.JSON else FormatoRespaldo.CSV
    }

    /** Lee un respaldo (JSON o CSV, autodetectado) y devuelve los gastos sin `id`. */
    @Throws(FormatoRespaldoException::class)
    fun importar(texto: String): List<Gasto> {
        val contenido = texto.removePrefix(BOM)
        if (contenido.isBlank()) throw FormatoRespaldoException("El archivo está vacío.")
        return when (detectarFormato(contenido)) {
            FormatoRespaldo.JSON -> importarJson(contenido)
            FormatoRespaldo.CSV -> importarCsv(contenido)
        }
    }

    @Throws(FormatoRespaldoException::class)
    fun importarJson(texto: String): List<Gasto> {
        val respaldo = try {
            json.decodeFromString(Respaldo.serializer(), texto.removePrefix(BOM))
        } catch (e: SerializationException) {
            throw FormatoRespaldoException("JSON inválido: ${e.message}", e)
        } catch (e: IllegalArgumentException) {
            throw FormatoRespaldoException("JSON inválido: ${e.message}", e)
        }
        if (respaldo.version > Respaldo.VERSION_ACTUAL) {
            throw FormatoRespaldoException(
                "Versión de respaldo no soportada (${respaldo.version}); máximo ${Respaldo.VERSION_ACTUAL}."
            )
        }
        return respaldo.gastos.mapIndexed { i, g -> g.aDominio("Registro ${i + 1}") }
    }

    @Throws(FormatoRespaldoException::class)
    fun importarCsv(texto: String): List<Gasto> {
        val registros = parsearCsv(texto.removePrefix(BOM))
        if (registros.isEmpty()) throw FormatoRespaldoException("El archivo está vacío.")

        val (lineaCabecera, cabecera) = registros.first()
        val indices = cabecera.map { it.trim().lowercase() }.withIndex().associate { it.value to it.index }
        for (col in COLUMNAS_OBLIGATORIAS) {
            if (col !in indices) {
                throw FormatoRespaldoException("Línea $lineaCabecera: falta la columna '$col' en la cabecera.")
            }
        }

        return registros.drop(1).map { (linea, campos) ->
            val ubicacion = "Línea $linea"
            if (campos.size != cabecera.size) {
                throw FormatoRespaldoException(
                    "$ubicacion: se esperaban ${cabecera.size} columnas y hay ${campos.size}."
                )
            }
            fun campo(nombre: String): String? = indices[nombre]?.let { campos[it] }
            fun opcional(nombre: String): String? = campo(nombre)?.trim()?.takeIf { it.isNotEmpty() }

            val montoTexto = campo("monto").orEmpty().trim()
            val monto = montoTexto.replace(',', '.').toDoubleOrNull()
                ?: throw FormatoRespaldoException("$ubicacion: monto inválido '$montoTexto'.")
            val diaPago = opcional("dia_pago")?.let {
                it.toIntOrNull() ?: throw FormatoRespaldoException("$ubicacion: día de pago inválido '$it'.")
            }
            val esRecurrente = opcional("es_recurrente")?.let {
                parsearBooleano(it) ?: throw FormatoRespaldoException("$ubicacion: es_recurrente inválido '$it'.")
            }

            GastoRespaldo(
                tipo = campo("tipo").orEmpty(),
                descripcion = campo("descripcion").orEmpty(),
                monto = monto,
                fecha = campo("fecha").orEmpty(),
                diaPago = diaPago,
                subcategoria = campo("subcategoria"),
                esRecurrente = esRecurrente,
            ).aDominio(ubicacion)
        }
    }

    // ---------------------------------------------------------------- CSV

    /**
     * Parser CSV (RFC 4180): campos entre comillas con comas, comillas dobles (`""`) y
     * saltos de línea. Devuelve cada registro junto a la línea física donde empieza.
     * Ignora las líneas vacías.
     */
    private fun parsearCsv(texto: String): List<Pair<Int, List<String>>> {
        val registros = mutableListOf<Pair<Int, List<String>>>()
        var campos = mutableListOf<String>()
        val campo = StringBuilder()
        var enComillas = false
        var linea = 1
        var lineaInicio = 1
        var i = 0

        fun cerrarRegistro() {
            campos.add(campo.toString())
            campo.clear()
            val vacio = campos.size == 1 && campos[0].isBlank()
            if (!vacio) registros.add(lineaInicio to campos)
            campos = mutableListOf()
        }

        while (i < texto.length) {
            val c = texto[i]
            if (enComillas) {
                when {
                    c == '"' && texto.getOrNull(i + 1) == '"' -> { campo.append('"'); i++ }
                    c == '"' -> enComillas = false
                    else -> {
                        if (c == '\n') linea++
                        campo.append(c)
                    }
                }
            } else {
                when (c) {
                    '"' -> enComillas = true
                    SEPARADOR -> { campos.add(campo.toString()); campo.clear() }
                    '\r' -> Unit // CRLF: el '\n' siguiente cierra el registro
                    '\n' -> {
                        cerrarRegistro()
                        linea++
                        lineaInicio = linea
                    }
                    else -> campo.append(c)
                }
            }
            i++
        }
        if (enComillas) {
            throw FormatoRespaldoException("Línea $lineaInicio: comillas sin cerrar.")
        }
        if (campo.isNotEmpty() || campos.isNotEmpty()) cerrarRegistro()
        return registros
    }

    private fun escaparCsv(valor: String): String =
        if (valor.any { it == SEPARADOR || it == '"' || it == '\n' || it == '\r' }) {
            "\"" + valor.replace("\"", "\"\"") + "\""
        } else {
            valor
        }

    private fun parsearBooleano(valor: String): Boolean? = when (valor.lowercase()) {
        "1", "true", "si", "sí" -> true
        "0", "false", "no" -> false
        else -> null
    }

    /**
     * Monto sin notación científica (que `Double.toString()` usa a partir de 10^7),
     * para que el CSV sea legible en hojas de cálculo.
     */
    private fun formatearMonto(monto: Double): String {
        val texto = monto.toString()
        if ('E' !in texto && 'e' !in texto) return texto
        val centavos = (monto * 100).roundToLong()
        val signo = if (centavos < 0) "-" else ""
        val absCent = abs(centavos)
        return "$signo${absCent / 100}.${(absCent % 100).toString().padStart(2, '0')}"
    }

    private companion object {
        const val BOM = "﻿"
        const val SEPARADOR = ','
        val COLUMNAS = listOf(
            "tipo", "descripcion", "monto", "fecha", "dia_pago", "subcategoria", "es_recurrente",
        )
        val COLUMNAS_OBLIGATORIAS = listOf("tipo", "descripcion", "monto", "fecha")
    }
}
