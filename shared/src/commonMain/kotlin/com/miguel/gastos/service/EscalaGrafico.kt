package com.miguel.gastos.service

/** Marcas redondas (1, 2 o 5 por una potencia de 10) que cubren los valores de un gráfico, siempre con el cero. */
object EscalaGrafico {

    fun marcas(valores: List<Long>, divisiones: Int = 3): List<Long> {
        val minimo = minOf(0, valores.minOrNull() ?: 0)
        val maximo = maxOf(0, valores.maxOrNull() ?: 0)
        if (minimo == maximo) return listOf(0, 100)
        val necesario = (maximo - minimo + divisiones - 1) / divisiones
        var base = 1L
        while (base * 10 <= necesario) base *= 10
        val paso = listOf(1, 2, 5, 10).map { it * base }.first { it >= necesario }
        val primera = if (minimo < 0) -((-minimo + paso - 1) / paso) else 0
        val ultima = (maximo + paso - 1) / paso
        return (primera..ultima).map { it * paso }
    }

    /** Importe corto para un eje: `950`, `1.5K`, `-20K`, `3M`. */
    fun corto(centavos: Long): String {
        val signo = if (centavos < 0) "-" else ""
        val decimos = (if (centavos < 0) -centavos else centavos) / 10
        fun texto(divisor: Long, sufijo: String): String {
            val d = decimos / divisor
            return signo + d / 10 + (if (d % 10 == 0L) "" else ".${d % 10}") + sufijo
        }
        return when {
            decimos >= 10_000_000 -> texto(1_000_000, "M")
            decimos >= 10_000 -> texto(1_000, "K")
            else -> texto(1, "")
        }
    }
}
