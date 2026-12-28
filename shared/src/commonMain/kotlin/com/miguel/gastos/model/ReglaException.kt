package com.miguel.gastos.model

/** Una operación incumple una regla de negocio. El mensaje se puede mostrar al usuario. */
class ReglaException(message: String) : IllegalArgumentException(message)

internal fun exigir(condicion: Boolean, mensaje: () -> String) {
    if (!condicion) throw ReglaException(mensaje())
}
