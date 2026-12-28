package com.miguel.gastos.data

import android.content.Context
import androidx.sqlite.db.SupportSQLiteDatabase
import app.cash.sqldelight.db.SqlDriver
import app.cash.sqldelight.driver.android.AndroidSqliteDriver
import com.miguel.gastos.config.Config
import com.miguel.gastos.db.GastosDatabase

/** Driver de Android: crea o migra el esquema la primera vez que se usa. */
object AndroidDriverFactory {

    fun createDriver(context: Context): SqlDriver = AndroidSqliteDriver(
        schema = GastosDatabase.Schema,
        context = context.applicationContext,
        name = Config.DB_NAME,
        callback = object : AndroidSqliteDriver.Callback(GastosDatabase.Schema) {
            override fun onOpen(db: SupportSQLiteDatabase) {
                db.setForeignKeyConstraintsEnabled(true)
            }

            override fun onDowngrade(db: SupportSQLiteDatabase, oldVersion: Int, newVersion: Int) {
                throw VersionBaseDatosException(oldVersion.toLong())
            }
        },
    )
}
