package com.miguel.gastos.data

import com.miguel.gastos.model.Categoria
import com.miguel.gastos.model.Comportamiento
import com.miguel.gastos.model.Cuenta
import com.miguel.gastos.model.GrupoCuenta
import com.miguel.gastos.model.ReglaException
import com.miguel.gastos.model.Tema
import com.miguel.gastos.model.TipoCategoria
import com.miguel.gastos.service.Periodo
import com.miguel.gastos.service.Totales
import kotlinx.datetime.DateTimeUnit
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalTime
import kotlinx.datetime.minus
import kotlinx.datetime.plus
import java.sql.SQLException
import java.io.File
import java.sql.DriverManager
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class RepositoriosTest {

    private val d = DatosPrueba()
    private val bd = d.bd

    @Test
    fun laBaseNuevaEstaVacia() {
        val nueva = BaseDatos(DriverFactory.enMemoria())
        assertTrue(nueva.grupos.listarTodos().isEmpty())
        assertTrue(nueva.cuentas.listarTodas().isEmpty())
        assertTrue(nueva.categorias.listarTodas().isEmpty())
        assertEquals("USD", nueva.configuracion.monedaPorDefecto)
    }

    @Test
    fun guardaYRecuperaUnMovimientoCompleto() {
        val m = d.gasto(1234, d.cafe).copy(hora = LocalTime(9, 5), nota = " Desayuno ", etiqueta = "UTP", descripcion = " ")
        val id = bd.movimientos.insertar(m)
        assertEquals(m.copy(id = id, nota = "Desayuno", descripcion = null), bd.movimientos.buscarPorId(id))
        assertEquals(listOf("UTP"), bd.movimientos.etiquetas())

        bd.movimientos.actualizar(d.transferencia(50).copy(id = id))
        assertEquals(d.transferencia(50).copy(id = id), bd.movimientos.buscarPorId(id))
        bd.movimientos.eliminar(id)
        assertNull(bd.movimientos.buscarPorId(id))
    }

    @Test
    fun saldosConLosCuatroTipos() {
        listOf(d.gasto(1_000), d.ingreso(5_000), d.transferencia(2_000), d.ajuste(-300)).forEach(bd.movimientos::insertar)
        assertEquals(mapOf(d.banco to 12_000L, d.efectivo to 1_700L), bd.saldos.saldos(d.dia))
        assertEquals(mapOf("USD" to 13_700L), bd.saldos.patrimonio(d.dia))
        val antes = d.dia.minus(1, DateTimeUnit.DAY)
        assertEquals(mapOf(d.banco to 10_000L, d.efectivo to 0L), bd.saldos.saldos(antes))
    }

    @Test
    fun ajustarSaldoCreaLaDiferencia() {
        bd.movimientos.insertar(d.gasto(1_000))
        assertTrue(bd.movimientos.ajustarSaldo(d.banco, 8_500, d.dia, LocalTime(10, 0)))
        assertEquals(8_500, bd.saldos.saldos(d.dia)[d.banco])
        assertEquals(-500, bd.movimientos.listarPorCuenta(d.banco, Periodo.mesDe(d.dia)).first().montoCentavos)
        assertFalse(bd.movimientos.ajustarSaldo(d.banco, 8_500, d.dia, LocalTime(10, 0)))
        assertEquals(2, bd.movimientos.listarTodos().size)
    }

    @Test
    fun listaPorCuentaIncluyeTransferenciasRecibidas() {
        bd.movimientos.insertar(d.gasto(1))
        val id = bd.movimientos.insertar(d.transferencia(2))
        assertEquals(listOf(id), bd.movimientos.listarPorCuenta(d.efectivo, Periodo.mesDe(d.dia)).map { it.id })
    }

    @Test
    fun recuerdaElTema() {
        assertEquals(Tema.SISTEMA, bd.configuracion.tema)
        assertEquals(ConfiguracionRepository.ACENTO_POR_DEFECTO, bd.configuracion.acento)
        bd.configuracion.tema = Tema.OSCURO
        bd.configuracion.acento = 210
        assertEquals(Tema.OSCURO to 210, bd.configuracion.tema to bd.configuracion.acento)
        bd.configuracion.acento = null
        assertNull(bd.configuracion.acento)
        bd.configuracion.guardar("color_acento", "999")
        assertEquals(ConfiguracionRepository.ACENTO_POR_DEFECTO, bd.configuracion.acento)
    }

    @Test
    fun patrimonioIgnoraExcluidasYArchivadas() {
        bd.cuentas.insertar(Cuenta(d.grupo, "Fuera", "USD", saldoInicialCentavos = 7, incluirEnTotal = false))
        bd.cuentas.insertar(Cuenta(d.grupo, "Euros", "EUR", saldoInicialCentavos = 5))
        val vieja = bd.cuentas.insertar(Cuenta(d.grupo, "Vieja", "USD", saldoInicialCentavos = 9))
        bd.cuentas.archivar(vieja)
        assertEquals(mapOf("USD" to 10_000L, "EUR" to 5L), bd.saldos.patrimonio(d.dia))
    }

    @Test
    fun resumenExcluyeTransferenciasYAjustes() {
        val manana = d.dia.plus(1, DateTimeUnit.DAY)
        listOf(
            d.gasto(1_000), d.gasto(250, d.cafe, manana), d.ingreso(5_000), d.transferencia(2_000), d.ajuste(99),
            d.gasto(777, fecha = LocalDate(2026, 11, 30)), d.gasto(888, fecha = LocalDate(2027, 1, 1)),
        ).forEach(bd.movimientos::insertar)
        val mes = Periodo.mesDe(d.dia)
        assertEquals(Totales(ingresos = 5_000, gastos = 1_250), bd.resumen.totales(mes, "USD"))
        assertEquals(Totales(), bd.resumen.totales(mes, "EUR"))
        assertEquals(
            mapOf(d.dia to Totales(5_000, 1_000), manana to Totales(0, 250)),
            bd.resumen.porDia(mes, "USD"),
        )
        assertEquals(mapOf(d.comida to 1_250L), bd.resumen.porCategoria(mes, TipoCategoria.GASTO, "USD"))
        assertEquals(5, bd.movimientos.listarEntre(mes).size)
        assertEquals(manana, bd.movimientos.listarEntre(mes).first().fecha)
    }

    @Test
    fun conMovimientosSoloSeArchiva() {
        val id = bd.movimientos.insertar(d.gasto(100))
        assertFailsWith<ReglaException> { bd.cuentas.eliminar(d.banco) }
        assertFailsWith<ReglaException> { bd.categorias.eliminar(d.comida) }
        assertFailsWith<ReglaException> { bd.grupos.eliminar(d.grupo) }
        assertFailsWith<ReglaException> { bd.grupos.archivar(d.grupo) }

        bd.cuentas.archivar(d.banco)
        bd.categorias.archivar(d.comida)
        assertTrue(bd.categorias.buscarPorId(d.cafe)!!.archivada)
        assertFailsWith<ReglaException> { bd.movimientos.insertar(d.gasto(100)) }
        bd.movimientos.actualizar(d.gasto(200).copy(id = id))
        assertEquals(200, bd.movimientos.buscarPorId(id)!!.montoCentavos)
        assertFailsWith<ReglaException> { bd.categorias.desarchivar(d.cafe) }

        bd.cuentas.eliminar(d.efectivo)
        assertNull(bd.cuentas.buscarPorId(d.efectivo))
    }

    @Test
    fun nombresUnicosEntreNoArchivados() {
        assertFailsWith<ReglaException> { bd.grupos.insertar(GrupoCuenta("bancos ")) }
        assertFailsWith<ReglaException> { bd.cuentas.insertar(Cuenta(d.grupo, "BANCO", "USD")) }
        assertFailsWith<ReglaException> { bd.categorias.insertar(Categoria(TipoCategoria.GASTO, "comida")) }
        assertFailsWith<ReglaException> { bd.categorias.insertar(Categoria(TipoCategoria.GASTO, " ")) }
        bd.categorias.insertar(Categoria(TipoCategoria.INGRESO, "Comida"))

        bd.cuentas.archivar(d.banco)
        bd.cuentas.insertar(Cuenta(d.grupo, "Banco", "USD"))
        assertFailsWith<ReglaException> { bd.cuentas.desarchivar(d.banco) }
    }

    @Test
    fun soloDosNivelesDeCategorias() {
        assertFailsWith<ReglaException> { bd.categorias.insertar(Categoria(TipoCategoria.GASTO, "X", padreId = d.cafe)) }
        assertFailsWith<ReglaException> { bd.categorias.insertar(Categoria(TipoCategoria.INGRESO, "X", padreId = d.comida)) }
        val ocio = bd.categorias.insertar(Categoria(TipoCategoria.GASTO, "Ocio"))
        val comida = bd.categorias.buscarPorId(d.comida)!!
        assertFailsWith<ReglaException> { bd.categorias.actualizar(comida.copy(padreId = ocio)) }
        val ocioGuardado = bd.categorias.buscarPorId(ocio)!!
        assertFailsWith<ReglaException> { bd.categorias.actualizar(ocioGuardado.copy(padreId = ocio)) }
        bd.categorias.actualizar(ocioGuardado.copy(padreId = d.comida))
        assertEquals(d.comida, bd.categorias.buscarPorId(ocio)!!.padreId)
    }

    @Test
    fun fusionaCategorias() {
        val ocio = bd.categorias.insertar(Categoria(TipoCategoria.GASTO, "Ocio"))
        val id = bd.movimientos.insertar(d.gasto(100, d.cafe))
        assertFailsWith<ReglaException> { bd.categorias.fusionar(d.comida, ocio) }
        assertFailsWith<ReglaException> { bd.categorias.fusionar(ocio, d.sueldo) }
        assertFailsWith<ReglaException> { bd.categorias.fusionar(ocio, ocio) }

        bd.categorias.fusionar(d.cafe, ocio)
        assertEquals(ocio, bd.movimientos.buscarPorId(id)!!.categoriaId)
        assertTrue(bd.categorias.buscarPorId(d.cafe)!!.archivada)
        bd.categorias.fusionar(d.comida, ocio)
        assertTrue(bd.categorias.buscarPorId(d.comida)!!.archivada)
    }

    @Test
    fun editaCuentasYReordena() {
        val cuenta = bd.cuentas.buscarPorId(d.efectivo)!!
        bd.cuentas.actualizar(cuenta.copy(comportamiento = Comportamiento.TARJETA_CREDITO, diaCorte = 15))
        assertEquals(15, bd.cuentas.buscarPorId(d.efectivo)!!.diaCorte)
        assertFailsWith<ReglaException> {
            bd.cuentas.actualizar(cuenta.copy(comportamiento = Comportamiento.TARJETA_CREDITO, diaCorte = 32))
        }
        bd.cuentas.actualizar(cuenta.copy(diaCorte = 15))
        assertNull(bd.cuentas.buscarPorId(d.efectivo)!!.diaCorte)

        bd.cuentas.reordenar(listOf(d.efectivo, d.banco))
        assertEquals(listOf(d.efectivo, d.banco), bd.cuentas.listarTodas().map { it.id })
        bd.movimientos.insertar(d.gasto(1))
        val banco = bd.cuentas.buscarPorId(d.banco)!!
        assertFailsWith<ReglaException> { bd.cuentas.actualizar(banco.copy(moneda = "EUR")) }
    }

    @Test
    fun lasClavesForaneasEstanActivas() {
        assertFailsWith<SQLException> { bd.db.movimientoQueries.insertar(99, "AJUSTE", "2026-12-01", null, 1, 999, null, null, null, null, null, null) }
    }

    @Test
    fun migraUnaBaseDelEsquema1SinPerderDatos() {
        val archivo = File.createTempFile("finanzas", ".db")
        try {
            val anterior = DriverFactory.enArchivo(archivo)
            val bdAnterior = BaseDatos(anterior)
            val grupo = bdAnterior.grupos.insertar(GrupoCuenta("Bancos"))
            val cuenta = bdAnterior.cuentas.insertar(Cuenta(grupo, "Banco", "USD"))
            bdAnterior.movimientos.ajustarSaldo(cuenta, 500, d.dia, LocalTime(8, 0))
            anterior.close()
            DriverManager.getConnection("jdbc:sqlite:$archivo").use { c ->
                c.createStatement().use { s ->
                    listOf(
                        "ALTER TABLE movimientos DROP COLUMN recurrente_id", "DROP TABLE recurrentes", "DROP TABLE plantillas",
                        "DROP TABLE presupuestos", "PRAGMA user_version = 1",
                    ).forEach(s::executeUpdate)
                }
            }
            val driver = DriverFactory.enArchivo(archivo)
            val migrada = BaseDatos(driver)
            assertEquals("Bancos", migrada.grupos.buscarPorId(grupo)?.nombre)
            migrada.presupuestos.definir(null, 100, "2026-12")
            assertEquals(1, migrada.presupuestos.vigentes("2026-12").size)
            assertEquals(500, migrada.movimientos.listarTodos().single().montoCentavos)
            assertTrue(migrada.recurrentes.listarTodos().isEmpty())
            assertEquals(migrada.respaldo.exportarJson(), migrada.respaldo.run { restaurar(leer(exportarJson())); exportarJson() })
            driver.close()
        } finally {
            archivo.delete()
        }
    }

    @Test
    fun noAbreUnaVersionMasNueva() {
        val archivo = File.createTempFile("finanzas", ".db")
        try {
            DriverFactory.enArchivo(archivo).close()
            DriverManager.getConnection("jdbc:sqlite:$archivo").use { it.createStatement().use { s -> s.execute("PRAGMA user_version = 99") } }
            val driver = DriverFactory.enArchivo(archivo)
            assertFailsWith<VersionBaseDatosException> { BaseDatos(driver) }
            driver.close()
        } finally {
            archivo.delete()
        }
    }
}
