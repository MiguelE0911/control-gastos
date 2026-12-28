package com.miguel.gastos.data

import com.miguel.gastos.model.Categoria
import com.miguel.gastos.model.Cuenta
import com.miguel.gastos.model.GrupoCuenta
import com.miguel.gastos.model.Movimiento
import com.miguel.gastos.model.TipoCategoria
import com.miguel.gastos.model.TipoMovimiento
import kotlinx.datetime.LocalDate

/** BD en memoria con un grupo, dos cuentas y tres categorías (una es subcategoría). */
class DatosPrueba {
    val bd = BaseDatos(DriverFactory.enMemoria())
    val grupo = bd.grupos.insertar(GrupoCuenta("Bancos"))
    val banco = bd.cuentas.insertar(Cuenta(grupo, "Banco", "USD", saldoInicialCentavos = 10_000))
    val efectivo = bd.cuentas.insertar(Cuenta(grupo, "Efectivo", "USD"))
    val comida = bd.categorias.insertar(Categoria(TipoCategoria.GASTO, "Comida", "🍽️"))
    val cafe = bd.categorias.insertar(Categoria(TipoCategoria.GASTO, "Café", padreId = comida))
    val sueldo = bd.categorias.insertar(Categoria(TipoCategoria.INGRESO, "Sueldo"))
    val dia = LocalDate(2026, 12, 10)

    fun gasto(monto: Long, categoria: Long = comida, fecha: LocalDate = dia) =
        Movimiento(TipoMovimiento.GASTO, fecha, monto, banco, categoriaId = categoria)

    fun ingreso(monto: Long) = Movimiento(TipoMovimiento.INGRESO, dia, monto, banco, categoriaId = sueldo)

    fun transferencia(monto: Long) =
        Movimiento(TipoMovimiento.TRANSFERENCIA, dia, monto, banco, cuentaDestinoId = efectivo)

    fun ajuste(monto: Long) = Movimiento(TipoMovimiento.AJUSTE, dia, monto, efectivo)
}
