package com.miguel.gastos.util

/** Conversión entre centavos y texto, sin pasar por `Double`. */
object Dinero {

    private val SIMPLE = Regex("""(-?)(\d{0,13})(?:[.,](\d{1,2}))?""")
    private val CON_MILES = Regex("""(-?)(\d{1,3}(?:,\d{3})+)(?:\.(\d{1,2}))?""")

    /** Acepta `1234.5`, `1234,50` y `1,234.50`. Devuelve `null` si el texto no es un monto. */
    fun parsear(texto: String): Long? {
        val limpio = texto.trim()
        val partes = (SIMPLE.matchEntire(limpio) ?: CON_MILES.matchEntire(limpio))?.groupValues ?: return null
        val enteros = partes[2].replace(",", "")
        val decimales = partes[3]
        if (enteros.isEmpty() && decimales.isEmpty() || enteros.length > 13) return null
        val centavos = (enteros.ifEmpty { "0" }).toLong() * 100 + decimales.padEnd(2, '0').toLong()
        return if (partes[1] == "-") -centavos else centavos
    }

    /** Texto con punto decimal y sin símbolo ni miles: `-1234.05`. */
    fun aTexto(centavos: Long): String {
        val digitos = centavos.toString().removePrefix("-").padStart(3, '0')
        val signo = if (centavos < 0) "-" else ""
        return "$signo${digitos.dropLast(2)}.${digitos.takeLast(2)}"
    }

    /** Texto para mostrar: `-$1,234.05`, o `EUR 1,234.05` en otras monedas. */
    fun formatear(centavos: Long, moneda: String): String {
        val texto = aTexto(centavos).removePrefix("-")
        val miles = texto.dropLast(3).reversed().chunked(3).joinToString(",").reversed()
        val simbolo = if (moneda == "USD") "$" else "$moneda "
        return (if (centavos < 0) "-" else "") + simbolo + miles + texto.takeLast(3)
    }
}
