package com.miguel.gastos.util

/** Calculadora de montos. Opera con fracciones exactas y redondea a centavos solo al final. */
object Calculadora {

    const val BORRAR = '⌫'
    private const val OPERADORES = "+−×÷"

    /** Texto que queda al pulsar [tecla]: un dígito, `.`, un operador o [BORRAR]. */
    fun pulsar(texto: String, tecla: Char): String {
        val ultimo = texto.lastOrNull()
        val numero = texto.takeLastWhile { it !in OPERADORES }
        return when (tecla) {
            BORRAR -> texto.dropLast(1)
            in OPERADORES -> when {
                texto.isEmpty() -> texto
                ultimo!! in OPERADORES -> texto.dropLast(1) + tecla
                else -> texto + tecla
            }
            '.' -> if ('.' in numero) texto else texto + if (numero.isEmpty()) "0." else "."
            in '0'..'9' -> when {
                '.' in numero && numero.substringAfter('.').length >= 2 -> texto
                numero.length >= 10 && '.' !in numero -> texto
                numero == "0" -> texto.dropLast(1) + tecla
                else -> texto + tecla
            }
            else -> texto
        }
    }

    fun esOperacion(texto: String): Boolean = texto.any { it in OPERADORES }

    /**
     * Resultado en centavos, o `null` si no se puede calcular. Multiplica y divide antes de sumar y restar, e
     * ignora un operador suelto al final.
     */
    fun evaluar(texto: String): Long? {
        val limpio = texto.trimEnd { it in OPERADORES }
        if (limpio.isEmpty()) return null
        val numeros = limpio.split(*OPERADORES.toCharArray()).map { Fraccion.de(it) ?: return null }
        val operadores = limpio.filter { it in OPERADORES }

        var suma = Fraccion(0, 1)
        var termino = numeros.first()
        operadores.forEachIndexed { i, operador ->
            val siguiente = numeros[i + 1]
            when (operador) {
                '×' -> termino = termino.por(siguiente) ?: return null
                '÷' -> termino = termino.entre(siguiente) ?: return null
                else -> {
                    suma = suma.mas(termino) ?: return null
                    termino = if (operador == '−') siguiente.copy(numerador = -siguiente.numerador) else siguiente
                }
            }
        }
        return suma.mas(termino)?.redondeada()
    }

    /** Fracción en centavos con denominador positivo. Las operaciones devuelven `null` si se desbordan. */
    private data class Fraccion(val numerador: Long, val denominador: Long) {

        fun mas(otra: Fraccion): Fraccion? {
            val a = multiplicar(numerador, otra.denominador) ?: return null
            val b = multiplicar(otra.numerador, denominador) ?: return null
            val suma = a + b
            if ((a xor suma) and (b xor suma) < 0) return null
            return reducida(suma, multiplicar(denominador, otra.denominador) ?: return null)
        }

        // Ambos factores están en centavos, así que el producto se divide entre 100 y el cociente se multiplica.
        fun por(otra: Fraccion): Fraccion? {
            val n = multiplicar(numerador, otra.numerador) ?: return null
            val d = multiplicar(denominador, otra.denominador) ?: return null
            return reducida(n, multiplicar(d, 100) ?: return null)
        }

        fun entre(otra: Fraccion): Fraccion? {
            if (otra.numerador == 0L) return null
            val n = multiplicar(multiplicar(numerador, otra.denominador) ?: return null, 100) ?: return null
            val d = multiplicar(denominador, otra.numerador) ?: return null
            return if (d < 0) reducida(-n, -d) else reducida(n, d)
        }

        fun redondeada(): Long {
            val cociente = numerador / denominador
            val resto = numerador % denominador
            return when {
                resto >= denominador - resto && resto > 0 -> cociente + 1
                -resto >= denominador + resto && resto < 0 -> cociente - 1
                else -> cociente
            }
        }

        companion object {
            fun de(texto: String): Fraccion? = Dinero.parsear(texto.removeSuffix("."))?.let { Fraccion(it, 1) }

            private fun reducida(n: Long, d: Long): Fraccion {
                var a = if (n < 0) -n else n
                var b = d
                while (b != 0L) a = b.also { b = a % b }
                return Fraccion(n / a, d / a)
            }

            private fun multiplicar(a: Long, b: Long): Long? {
                val producto = a * b
                return producto.takeIf { a == 0L || producto / a == b }
            }
        }
    }
}
