package com.miguel.gastos.data

import app.cash.sqldelight.driver.jdbc.sqlite.JdbcSqliteDriver
import com.miguel.gastos.db.GastosDatabase
import com.miguel.gastos.model.GastoFijo
import com.miguel.gastos.model.GastoOcio
import com.miguel.gastos.model.GastoVariable
import com.miguel.gastos.respaldo.RespaldoService
import kotlinx.datetime.LocalDate
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/**
 * Pruebas de CRUD e importación contra la capa de datos compartida, usando un
 * driver SQLite en memoria (JVM, sin dispositivo).
 */
class GastoRepositoryTest {

    private lateinit var repo: GastoRepository
    private val fecha = LocalDate(2026, 10, 14)

    @BeforeTest
    fun setUp() {
        val driver = JdbcSqliteDriver(JdbcSqliteDriver.IN_MEMORY)
        GastosDatabase.Schema.create(driver)
        repo = GastoRepository(driver)
    }

    @Test
    fun insertarAsignaIdYListaLosGastos() {
        repo.insertar(GastoVariable("Supermercado", 120.5, fecha, "Alimentos"))
        repo.insertar(GastoFijo("Alquiler", 800.0, fecha, 5))

        val lista = repo.listarTodos()
        assertEquals(2, lista.size)
        assertTrue(lista.all { it.id > 0 })
    }

    @Test
    fun buscarPorIdDevuelveElGastoCorrecto() {
        repo.insertar(GastoFijo("Internet", 50.0, fecha, 10))
        val id = repo.listarTodos().first().id

        val encontrado = repo.buscarPorId(id)
        assertNotNull(encontrado)
        assertEquals("Internet", encontrado.descripcion)
        assertEquals("FIJO", encontrado.tipoGasto)
    }

    @Test
    fun actualizarModificaLosCampos() {
        repo.insertar(GastoOcio("Cine", 15.0, fecha, false))
        val original = repo.listarTodos().first()

        repo.actualizar(GastoOcio("Cine + cena", 45.0, fecha, true, original.id))

        val actual = repo.buscarPorId(original.id) as GastoOcio
        assertEquals("Cine + cena", actual.descripcion)
        assertEquals(45.0, actual.monto, 0.001)
        assertTrue(actual.esRecurrente)
    }

    @Test
    fun eliminarQuitaElGasto() {
        repo.insertar(GastoVariable("Taxi", 8.0, fecha, "Transporte"))
        val id = repo.listarTodos().first().id

        repo.eliminar(id)

        assertNull(repo.buscarPorId(id))
        assertTrue(repo.listarTodos().isEmpty())
    }

    @Test
    fun importarInsertaYOmiteDuplicados() {
        repo.insertar(GastoFijo("Alquiler", 800.0, fecha, 5))

        val resultado = repo.importar(
            listOf(
                GastoFijo("Alquiler", 800.0, fecha, 5),         // ya existe
                GastoFijo("Alquiler", 800.0, fecha, 6),         // distinto día de pago
                GastoVariable("Café", 2.5, fecha, "Bar"),
                GastoVariable("Café", 2.5, fecha, "Bar"),       // repetido legítimo en el lote
            )
        )

        assertEquals(ResultadoImportacion(importados = 3, omitidos = 1), resultado)
        assertEquals(4, repo.listarTodos().size)
        assertEquals(2, repo.listarTodos().count { it.descripcion == "Café" })
    }

    @Test
    fun reimportarElMismoRespaldoEsIdempotente() {
        repo.insertar(GastoVariable("Café", 2.5, fecha, "Bar"))
        repo.insertar(GastoVariable("Café", 2.5, fecha, "Bar"))
        repo.insertar(GastoOcio("Cine", 15.0, fecha, true))

        val servicio = RespaldoService()
        val respaldo = servicio.exportarCsv(repo.listarTodos())

        val resultado = repo.importar(servicio.importar(respaldo))

        assertEquals(ResultadoImportacion(importados = 0, omitidos = 3), resultado)
        assertEquals(3, repo.listarTodos().size)
    }

    @Test
    fun importarEnBdVaciaRestauraTodo() {
        val origen = listOf(
            GastoVariable("Café", 2.5, fecha, "Bar"),
            GastoVariable("Café", 2.5, fecha, "Bar"),
            GastoFijo("Luz", 40.0, fecha, 3),
        )
        val resultado = repo.importar(origen)

        assertEquals(ResultadoImportacion(importados = 3, omitidos = 0), resultado)
        assertTrue(repo.listarTodos().all { it.id > 0 })
    }
}
