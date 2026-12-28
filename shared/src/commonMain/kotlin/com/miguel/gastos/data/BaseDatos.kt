package com.miguel.gastos.data

import app.cash.sqldelight.db.QueryResult
import app.cash.sqldelight.db.SqlDriver
import com.miguel.gastos.db.GastosDatabase
import com.miguel.gastos.importacion.ImportadorMoneyManager
import com.miguel.gastos.respaldo.RespaldoService
import com.miguel.gastos.service.BuscadorMovimientos
import com.miguel.gastos.service.EstadisticaService
import com.miguel.gastos.service.PresupuestoService
import com.miguel.gastos.service.ResumenService
import com.miguel.gastos.service.SaldoService
import com.miguel.gastos.service.TarjetaService

/** La BD fue creada por una versión más nueva de la app. */
class VersionBaseDatosException(version: Long) : IllegalStateException(
    "Los datos son de una versión más nueva de la app (esquema $version). Actualiza la app para abrirlos."
)

/** Punto de acceso a los datos. El [driver] llega con el esquema ya creado o migrado. */
class BaseDatos(private val driver: SqlDriver) {

    init {
        val version = version()
        if (version > GastosDatabase.Schema.version) throw VersionBaseDatosException(version)
    }

    internal val db = GastosDatabase(driver)

    val grupos = GrupoCuentaRepository(db)
    val cuentas = CuentaRepository(db)
    val categorias = CategoriaRepository(db)
    val movimientos = MovimientoRepository(db)
    val configuracion = ConfiguracionRepository(db)
    val saldos = SaldoService(db)
    val resumen = ResumenService(db)
    val presupuestos = PresupuestoRepository(db)
    val estadisticas = EstadisticaService(db)
    val avancePresupuestos = PresupuestoService(presupuestos, resumen)
    val recurrentes = RecurrenteRepository(db)
    val plantillas = PlantillaRepository(db)
    val tarjetas = TarjetaService(db)
    val respaldo = RespaldoService(db)
    val buscador = BuscadorMovimientos(db)
    val importador = ImportadorMoneyManager(db)

    /**
     * Ejecuta [copiar] con el archivo de la BD completo y sin escrituras en curso: antes vuelca el WAL y
     * mantiene una transacción abierta mientras dura la copia.
     */
    fun copiarArchivo(copiar: () -> Unit) {
        // La primera columna vale 1 si otra conexión impidió volcar el WAL.
        check(leerLong("PRAGMA wal_checkpoint(TRUNCATE)") == 0L) { "La base de datos está ocupada; inténtalo de nuevo." }
        db.transaction { copiar() }
    }

    private fun version(): Long = leerLong("PRAGMA user_version")

    private fun leerLong(sql: String): Long = driver.executeQuery(
        identifier = null,
        sql = sql,
        mapper = { cursor ->
            cursor.next()
            QueryResult.Value(cursor.getLong(0) ?: 0L)
        },
        parameters = 0,
    ).value
}
