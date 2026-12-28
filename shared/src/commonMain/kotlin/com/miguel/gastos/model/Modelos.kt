package com.miguel.gastos.model

import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalTime

enum class Comportamiento { NORMAL, TARJETA_CREDITO }

enum class TipoCategoria { GASTO, INGRESO }

enum class TipoMovimiento { GASTO, INGRESO, TRANSFERENCIA, AJUSTE }

enum class Tema { SISTEMA, CLARO, OSCURO }

data class GrupoCuenta(
    val nombre: String,
    val orden: Long = 0,
    val archivado: Boolean = false,
    val id: Long = 0,
)

data class Cuenta(
    val grupoId: Long,
    val nombre: String,
    val moneda: String,
    val comportamiento: Comportamiento = Comportamiento.NORMAL,
    val saldoInicialCentavos: Long = 0,
    val incluirEnTotal: Boolean = true,
    val diaCorte: Int? = null,
    val diaPago: Int? = null,
    val nota: String? = null,
    val orden: Long = 0,
    val archivada: Boolean = false,
    val id: Long = 0,
)

/** Con [padreId] es una subcategoría; solo hay dos niveles. */
data class Categoria(
    val tipo: TipoCategoria,
    val nombre: String,
    val emoji: String? = null,
    val padreId: Long? = null,
    val orden: Long = 0,
    val archivada: Boolean = false,
    val id: Long = 0,
)

/** [montoCentavos] es positivo, salvo en `AJUSTE`, donde lleva signo. */
data class Movimiento(
    val tipo: TipoMovimiento,
    val fecha: LocalDate,
    val montoCentavos: Long,
    val cuentaId: Long,
    val hora: LocalTime? = null,
    val cuentaDestinoId: Long? = null,
    val categoriaId: Long? = null,
    val nota: String? = null,
    val descripcion: String? = null,
    val etiqueta: String? = null,
    val id: Long = 0,
)

/** Límite mensual de gasto desde [desdeMes] (`yyyy-MM`). Sin [categoriaId] se aplica a todo el gasto. */
data class Presupuesto(
    val categoriaId: Long?,
    val montoCentavos: Long,
    val desdeMes: String,
    val id: Long = 0,
)
