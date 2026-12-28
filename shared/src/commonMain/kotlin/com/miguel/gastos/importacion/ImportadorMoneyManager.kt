package com.miguel.gastos.importacion

import com.miguel.gastos.data.CategoriaRepository
import com.miguel.gastos.data.ConfiguracionRepository
import com.miguel.gastos.data.CuentaRepository
import com.miguel.gastos.data.MovimientoRepository
import com.miguel.gastos.data.insertarFila
import com.miguel.gastos.db.GastosDatabase
import com.miguel.gastos.model.Categoria
import com.miguel.gastos.model.Cuenta
import com.miguel.gastos.model.Movimiento
import com.miguel.gastos.model.TipoCategoria
import com.miguel.gastos.model.TipoMovimiento
import com.miguel.gastos.service.ValidadorMovimiento
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalTime

/** Cuenta del archivo. [existenteId] es la cuenta de la app que le corresponde, o `null` si es nueva. */
data class CuentaArchivo(val nombre: String, val moneda: String, val existenteId: Long?)

data class VistaPreviaImportacion(
    val porTipo: Map<TipoMovimiento, Int>,
    val desde: LocalDate,
    val hasta: LocalDate,
    val cuentas: List<CuentaArchivo>,
    val categoriasNuevas: List<String>,
    /** Movimientos que ya están en la app y se omitirán. */
    val repetidos: Int,
)

/** Qué hacer con una cuenta del archivo que no está en la app. */
sealed interface DestinoCuenta {
    data class Existente(val id: Long) : DestinoCuenta
    data class Nueva(val nombre: String, val grupoId: Long) : DestinoCuenta
}

data class ResultadoImportacion(val importados: Int, val omitidos: Int)

/** Importa una exportación de Money Manager, todo o nada. Reimportar el mismo archivo no duplica. */
class ImportadorMoneyManager(private val db: GastosDatabase) {

    private val cuentas = CuentaRepository(db)
    private val categorias = CategoriaRepository(db)
    private val movimientos = MovimientoRepository(db)
    private val configuracion = ConfiguracionRepository(db)

    fun vistaPrevia(archivo: ArchivoMoneyManager): VistaPreviaImportacion = db.transactionWithResult {
        val existentes = existentes(archivo)
        val nuevos = sinRepetidos(archivo, existentes)
        val activas = categorias.listarTodas().filter { !it.archivada }
        val categoriasNuevas = nuevos.mapNotNull { m ->
            val categoria = m.categoria ?: return@mapNotNull null
            val raiz = activas.buscar(m.tipoCategoria, null, categoria.nombre)
            val sub = m.subcategoria
            when {
                raiz == null -> listOfNotNull(categoria.nombre, sub?.nombre).joinToString(" / ")
                sub != null && activas.buscar(m.tipoCategoria, raiz.id, sub.nombre) == null ->
                    "${categoria.nombre} / ${sub.nombre}"
                else -> null
            }
        }.distinctBy { it.lowercase() }

        VistaPreviaImportacion(
            porTipo = archivo.movimientos.groupingBy { it.tipo }.eachCount(),
            desde = archivo.movimientos.minOf { it.fecha },
            hasta = archivo.movimientos.maxOf { it.fecha },
            cuentas = archivo.cuentas.map { (nombre, moneda) -> CuentaArchivo(nombre, moneda, existentes[nombre]) },
            categoriasNuevas = categoriasNuevas,
            repetidos = archivo.movimientos.size - nuevos.size,
        )
    }

    /** [destinos] indica, por nombre, qué hacer con las cuentas que no existen en la app. */
    fun importar(archivo: ArchivoMoneyManager, destinos: Map<String, DestinoCuenta>): ResultadoImportacion =
        db.transactionWithResult {
            val existentes = existentes(archivo)
            val ids = archivo.cuentas.mapValues { (nombre, moneda) ->
                val id = existentes[nombre] ?: when (val destino = destinos[nombre]) {
                    is DestinoCuenta.Existente -> destino.id
                    is DestinoCuenta.Nueva -> cuentas.insertar(Cuenta(destino.grupoId, destino.nombre, moneda))
                    null -> throw ImportacionException("Falta indicar qué hacer con la cuenta \"$nombre\".")
                }
                // Se recuerda aunque la cuenta cambie de nombre, para reconocerla en la próxima importación.
                configuracion.guardar(CLAVE_CUENTA + nombre, id.toString())
                id
            }
            val cuentaPorId = cuentas.listarTodas().associateBy { it.id }
            val nuevos = sinRepetidos(archivo, ids)
            var siguienteId = db.movimientoQueries.siguienteId().executeAsOne()
            val activas = categorias.listarTodas().filter { !it.archivada }.toMutableList()

            for (m in nuevos.sortedWith(compareBy({ it.fecha }, { it.hora }))) {
                val categoria = m.categoria?.let { nombre ->
                    val raiz = activas.buscarOCrear(m.tipoCategoria, null, nombre)
                    m.subcategoria?.let { activas.buscarOCrear(m.tipoCategoria, raiz.id, it) } ?: raiz
                }
                val movimiento = Movimiento(
                    tipo = m.tipo,
                    fecha = m.fecha,
                    montoCentavos = m.montoCentavos,
                    cuentaId = ids.getValue(m.cuenta),
                    hora = m.hora,
                    cuentaDestinoId = m.cuentaDestino?.let(ids::getValue),
                    categoriaId = categoria?.id,
                    nota = m.nota,
                    descripcion = m.descripcion,
                    etiqueta = m.etiqueta,
                )
                val cuenta = cuentaPorId[movimiento.cuentaId]
                val error = ValidadorMovimiento.validar(
                    movimiento, cuenta, movimiento.cuentaDestinoId?.let(cuentaPorId::get), categoria,
                    // El historial puede pertenecer a cuentas que el usuario ya archivó.
                    permitirArchivadas = true,
                ) ?: "la cuenta \"${cuenta?.nombre}\" no usa ${m.moneda}.".takeIf { cuenta?.moneda != m.moneda }
                if (error != null) throw ImportacionException("Fila ${m.fila}: $error")
                db.insertarFila(movimiento, siguienteId++)
            }
            ResultadoImportacion(nuevos.size, archivo.movimientos.size - nuevos.size)
        }

    /** Id de las cuentas ya conocidas: primero por una importación anterior y después por nombre. */
    private fun existentes(archivo: ArchivoMoneyManager): Map<String, Long> {
        val todas = cuentas.listarTodas().sortedBy { it.archivada }
        return buildMap {
            for (nombre in archivo.cuentas.keys) {
                val recordada = configuracion.obtener(CLAVE_CUENTA + nombre)?.toLongOrNull()
                val cuenta = todas.find { it.id == recordada } ?: todas.find { it.nombre.equals(nombre, ignoreCase = true) }
                if (cuenta != null) put(nombre, cuenta.id)
            }
        }
    }

    /**
     * Quita los movimientos que ya están en la app, contando repeticiones. La clave no incluye nota ni categoría,
     * porque el usuario puede cambiarlas (o fusionar categorías) después de importar.
     */
    private fun sinRepetidos(archivo: ArchivoMoneyManager, ids: Map<String, Long>): List<MovimientoArchivo> {
        val guardados = movimientos.listarTodos()
            .groupingBy { Clave(it.fecha, it.hora, it.cuentaId, it.tipo, it.montoCentavos) }
            .eachCount().toMutableMap()
        return archivo.movimientos.filter { m ->
            val cuentaId = ids[m.cuenta] ?: return@filter true
            val clave = Clave(m.fecha, m.hora, cuentaId, m.tipo, m.montoCentavos)
            val quedan = guardados[clave] ?: 0
            if (quedan > 0) guardados[clave] = quedan - 1
            quedan == 0
        }
    }

    private fun List<Categoria>.buscar(tipo: TipoCategoria, padreId: Long?, nombre: String) =
        find { it.tipo == tipo && it.padreId == padreId && it.nombre.equals(nombre, ignoreCase = true) }

    private fun MutableList<Categoria>.buscarOCrear(tipo: TipoCategoria, padreId: Long?, nombre: NombreCategoria) =
        buscar(tipo, padreId, nombre.nombre) ?: run {
            val nueva = Categoria(tipo, nombre.nombre, nombre.emoji, padreId)
            nueva.copy(id = categorias.insertar(nueva)).also(::add)
        }

    private val MovimientoArchivo.tipoCategoria
        get() = if (tipo == TipoMovimiento.INGRESO) TipoCategoria.INGRESO else TipoCategoria.GASTO

    private data class Clave(
        val fecha: LocalDate, val hora: LocalTime?, val cuentaId: Long, val tipo: TipoMovimiento, val monto: Long,
    )

    private companion object {
        const val CLAVE_CUENTA = "importacion_cuenta:"
    }
}
