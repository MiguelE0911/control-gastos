package com.miguel.gastos.importacion

import org.xml.sax.Attributes
import org.xml.sax.InputSource
import org.xml.sax.SAXException
import org.xml.sax.helpers.DefaultHandler
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.io.InputStream
import java.io.StringReader
import java.util.zip.ZipInputStream
import javax.xml.parsers.SAXParserFactory

/**
 * Lee la primera hoja de un `.xlsx`, que es un ZIP con XML. Compartido por JVM y Android, que ofrecen las mismas
 * clases de ZIP y SAX.
 */
object LectorXlsx {

    private const val TEXTOS = "xl/sharedStrings.xml"
    private const val HOJA = "xl/worksheets/sheet1.xml"

    /** Límite de XML descomprimido, muy por encima de una exportación de muchos años. */
    private const val MAXIMO_BYTES = 100 * 1024 * 1024

    fun leer(entrada: InputStream): List<FilaHoja> = try {
        val partes = descomprimir(entrada)
        val hoja = partes[HOJA] ?: throw ImportacionException("El archivo no es una hoja de cálculo .xlsx.")
        val textos = partes[TEXTOS]?.let { LectorTextos().apply { analizar(it, this) }.textos }.orEmpty()
        LectorHoja(textos).apply { analizar(hoja, this) }.filas
    } catch (e: SAXException) {
        throw ImportacionException("El archivo .xlsx está dañado.", e)
    } catch (e: IOException) {
        throw ImportacionException("No se pudo leer el archivo .xlsx.", e)
    }

    private fun descomprimir(entrada: InputStream): Map<String, ByteArray> = buildMap {
        ZipInputStream(entrada).use { zip ->
            generateSequence { zip.nextEntry }.filter { it.name == TEXTOS || it.name == HOJA }.forEach { parte ->
                val salida = ByteArrayOutputStream()
                val bloque = ByteArray(64 * 1024)
                while (true) {
                    val leidos = zip.read(bloque)
                    if (leidos < 0) break
                    salida.write(bloque, 0, leidos)
                    if (salida.size() > MAXIMO_BYTES) throw ImportacionException("El archivo es demasiado grande.")
                }
                put(parte.name, salida.toByteArray())
            }
        }
    }

    private fun analizar(xml: ByteArray, lector: DefaultHandler) =
        SAXParserFactory.newInstance().apply { isNamespaceAware = true }.newSAXParser()
            .parse(ByteArrayInputStream(xml), lector)

    private abstract class LectorBase : DefaultHandler() {
        /** Nunca se cargan recursos externos indicados en el XML. */
        override fun resolveEntity(publicId: String?, systemId: String?) = InputSource(StringReader(""))
    }

    /** Un texto (`si`) puede venir partido en varios fragmentos (`t`) con formato distinto. */
    private class LectorTextos : LectorBase() {
        val textos = mutableListOf<String>()
        private val actual = StringBuilder()
        private var enTexto = false
        private var enFonetica = false

        override fun startElement(uri: String?, nombre: String, qName: String?, atributos: Attributes) {
            when (nombre) {
                "si" -> actual.clear()
                "rPh" -> enFonetica = true
                "t" -> enTexto = !enFonetica
            }
        }

        override fun characters(ch: CharArray, inicio: Int, largo: Int) {
            if (enTexto) actual.appendRange(ch, inicio, inicio + largo)
        }

        override fun endElement(uri: String?, nombre: String, qName: String?) {
            when (nombre) {
                "si" -> textos.add(actual.toString())
                "rPh" -> enFonetica = false
                "t" -> enTexto = false
            }
        }
    }

    private class LectorHoja(private val textos: List<String>) : LectorBase() {
        val filas = mutableListOf<FilaHoja>()
        private var numeroFila = 0
        private val celdas = mutableListOf<String?>()
        private var columna = -1
        private var tipo: String? = null
        private val valor = StringBuilder()
        private var enValor = false

        override fun startElement(uri: String?, nombre: String, qName: String?, atributos: Attributes) {
            when (nombre) {
                "row" -> {
                    numeroFila = atributos.getValue("r")?.toIntOrNull() ?: (numeroFila + 1)
                    celdas.clear()
                    columna = -1
                }
                "c" -> {
                    // Las celdas vacías pueden faltar, así que la posición sale de la referencia ("C7").
                    columna = atributos.getValue("r")?.let(::columnaDe) ?: (columna + 1)
                    tipo = atributos.getValue("t")
                    valor.clear()
                }
                "v", "t" -> enValor = true
            }
        }

        override fun characters(ch: CharArray, inicio: Int, largo: Int) {
            if (enValor) valor.appendRange(ch, inicio, inicio + largo)
        }

        override fun endElement(uri: String?, nombre: String, qName: String?) {
            when (nombre) {
                "v", "t" -> enValor = false
                "c" -> {
                    if (columna !in 0..16_383) throw SAXException("Referencia de celda no válida.")
                    while (celdas.size <= columna) celdas.add(null)
                    val texto = valor.toString()
                    celdas[columna] = if (tipo == "s") texto.trim().toIntOrNull()?.let(textos::getOrNull) else texto
                }
                "row" -> filas.add(FilaHoja(numeroFila, celdas.toList()))
            }
        }

        private fun columnaDe(referencia: String): Int =
            referencia.takeWhile { it in 'A'..'Z' }.fold(0) { total, letra -> total * 26 + (letra - 'A' + 1) } - 1
    }
}
