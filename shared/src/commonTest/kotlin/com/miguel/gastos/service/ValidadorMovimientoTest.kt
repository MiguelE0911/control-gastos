package com.miguel.gastos.service

import com.miguel.gastos.model.Categoria
import com.miguel.gastos.model.Cuenta
import com.miguel.gastos.model.Movimiento
import com.miguel.gastos.model.TipoCategoria
import com.miguel.gastos.model.TipoMovimiento
import kotlinx.datetime.LocalDate
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull

class ValidadorMovimientoTest {

    private val cuenta = Cuenta(1, "A", "USD", id = 1)
    private val otra = Cuenta(1, "B", "USD", id = 2)
    private val comida = Categoria(TipoCategoria.GASTO, "Comida", id = 1)
    private val sueldo = Categoria(TipoCategoria.INGRESO, "Sueldo", id = 2)

    private val gasto = Movimiento(TipoMovimiento.GASTO, LocalDate(2026, 12, 1), 100, 1, categoriaId = 1)
    private val transferencia = gasto.copy(tipo = TipoMovimiento.TRANSFERENCIA, categoriaId = null, cuentaDestinoId = 2)
    private val ajuste = gasto.copy(tipo = TipoMovimiento.AJUSTE, categoriaId = null)

    private fun validar(m: Movimiento, destino: Cuenta? = null, categoria: Categoria? = null) =
        ValidadorMovimiento.validar(m, cuenta, destino, categoria)

    @Test
    fun aceptaLosCuatroTipos() {
        assertNull(validar(gasto, categoria = comida))
        assertNull(validar(gasto.copy(tipo = TipoMovimiento.INGRESO, categoriaId = 2), categoria = sueldo))
        assertNull(validar(transferencia, destino = otra))
        assertNull(validar(ajuste.copy(montoCentavos = -50)))
    }

    @Test
    fun rechazaMontosInvalidos() {
        assertNotNull(validar(gasto.copy(montoCentavos = 0), categoria = comida))
        assertNotNull(validar(gasto.copy(montoCentavos = -1), categoria = comida))
        assertNotNull(validar(ajuste.copy(montoCentavos = 0)))
    }

    @Test
    fun rechazaCategoriasIncorrectas() {
        assertNotNull(validar(gasto.copy(categoriaId = null)))
        assertNotNull(validar(gasto.copy(categoriaId = 2), categoria = sueldo))
        assertNotNull(validar(transferencia.copy(categoriaId = 1), otra, comida))
        assertNotNull(validar(ajuste.copy(categoriaId = 1), categoria = comida))
    }

    @Test
    fun rechazaDestinosIncorrectos() {
        assertNotNull(validar(transferencia.copy(cuentaDestinoId = null)))
        assertNotNull(validar(transferencia.copy(cuentaDestinoId = 1), destino = cuenta))
        assertNotNull(validar(transferencia, destino = otra.copy(moneda = "EUR")))
        assertNotNull(validar(gasto.copy(cuentaDestinoId = 2), otra, comida))
    }

    @Test
    fun lasArchivadasSoloValenAlEditarSuMovimiento() {
        val archivada = cuenta.copy(archivada = true)
        assertEquals("La cuenta está archivada.", ValidadorMovimiento.validar(gasto, archivada, null, comida))
        assertNull(ValidadorMovimiento.validar(gasto, archivada, null, comida, anterior = gasto))
        assertNull(ValidadorMovimiento.validar(gasto, archivada, null, comida, permitirArchivadas = true))
        assertNotNull(
            ValidadorMovimiento.validar(gasto, archivada, null, comida, anterior = gasto.copy(cuentaId = 2))
        )
    }
}
