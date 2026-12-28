package com.miguel.gastos.data

import app.cash.sqldelight.db.SqlDriver
import app.cash.sqldelight.driver.jdbc.sqlite.JdbcSqliteDriver
import com.miguel.gastos.db.GastosDatabase
import java.io.File
import java.util.Properties

/** Driver JDBC: crea o migra el esquema al abrir. */
object DriverFactory {

    fun enMemoria(): SqlDriver = crear(JdbcSqliteDriver.IN_MEMORY)

    fun enArchivo(archivo: File): SqlDriver = crear("jdbc:sqlite:${archivo.absolutePath}")

    private fun crear(url: String): SqlDriver =
        JdbcSqliteDriver(url, Properties().apply { put("foreign_keys", "true") }, GastosDatabase.Schema)
}
