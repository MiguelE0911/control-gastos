package com.miguel.gastos.respaldo

import com.miguel.gastos.data.aModelo
import com.miguel.gastos.data.aTextoCompleto
import com.miguel.gastos.data.insertarFila
import com.miguel.gastos.db.GastosDatabase
import com.miguel.gastos.model.Categoria
import com.miguel.gastos.model.Comportamiento
import com.miguel.gastos.model.Cuenta
import com.miguel.gastos.model.Frecuencia
import com.miguel.gastos.model.GrupoCuenta
import com.miguel.gastos.model.Movimiento
import com.miguel.gastos.model.Plantilla
import com.miguel.gastos.model.Presupuesto
import com.miguel.gastos.model.Recurrente
import com.miguel.gastos.model.TipoCategoria
import com.miguel.gastos.model.TipoMovimiento
import com.miguel.gastos.service.ReglasRecurrente
import com.miguel.gastos.service.ValidadorMovimiento
import com.miguel.gastos.util.Dinero
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalTime
import kotlinx.serialization.DeserializationStrategy
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json

/** Respaldo validado y listo para restaurar. */
class RespaldoLeido internal constructor(
    internal val grupos: List<GrupoCuenta>,
    internal val cuentas: List<Cuenta>,
    internal val categorias: List<Categoria>,
    internal val movimientos: List<Movimiento>,
    internal val configuracion: Map<String, String>,
    internal val presupuestos: List<Presupuesto> = emptyList(),
    internal val recurrentes: List<Recurrente> = emptyList(),
    internal val plantillas: List<Plantilla> = emptyList(),
) {
    val numeroCuentas: Int get() = cuentas.size
    val numeroMovimientos: Int get() = movimientos.size
}

/**
 * Exporta todos los datos a JSON y los restaura. Restaurar reemplaza todo el contenido, y es todo o nada.
 * El CSV es solo de salida, para hojas de cálculo.
 */
class RespaldoService(private val db: GastosDatabase) {

    private val json = Json {
        prettyPrint = true
        explicitNulls = false
        ignoreUnknownKeys = true
    }

    // ---------------------------------------------------------------- Exportar

    fun exportarJson(): String {
        // Una sola transacción para que todas las tablas correspondan al mismo momento.
        val respaldo = db.transactionWithResult {
            Respaldo(
                version = Respaldo.VERSION_ACTUAL,
                grupos = grupos().map { GrupoRespaldo(it.id, it.nombre, it.orden, it.archivado) },
                cuentas = cuentas().map {
                    CuentaRespaldo(
                        it.id, it.grupoId, it.nombre, it.comportamiento.name, it.saldoInicialCentavos, it.moneda,
                        it.incluirEnTotal, it.diaCorte, it.diaPago, it.nota, it.orden, it.archivada,
                    )
                },
                categorias = categorias().map {
                    CategoriaRespaldo(it.id, it.tipo.name, it.nombre, it.emoji, it.padreId, it.orden, it.archivada)
                },
                movimientos = movimientos().map {
                    MovimientoRespaldo(
                        it.id, it.tipo.name, it.fecha.toString(), it.hora?.aTextoCompleto(), it.montoCentavos,
                        it.cuentaId, it.cuentaDestinoId, it.categoriaId, it.nota, it.descripcion, it.etiqueta,
                        it.recurrenteId,
                    )
                },
                configuracion = db.configuracionQueries.listar().executeAsList().associate { it.clave to it.valor },
                presupuestos = db.presupuestoQueries.listar().executeAsList().map {
                    PresupuestoRespaldo(it.id, it.categoria_id, it.monto_centavos, it.desde_mes)
                },
                recurrentes = db.recurrenteQueries.listar().executeAsList().map {
                    RecurrenteRespaldo(
                        it.id, it.tipo, it.monto_centavos, it.cuenta_id, it.cuenta_destino_id, it.categoria_id, it.nota,
                        it.descripcion, it.etiqueta, it.frecuencia, it.intervalo.toInt(), it.fecha_inicio, it.proxima_fecha,
                        it.fecha_fin, it.cuotas_total?.toInt(), it.cuotas_generadas.toInt(), it.activo == 1L,
                    )
                },
                plantillas = db.plantillaQueries.listar().executeAsList().map {
                    PlantillaRespaldo(
                        it.id, it.nombre, it.tipo, it.monto_centavos, it.cuenta_id, it.cuenta_destino_id, it.categoria_id,
                        it.nota, it.descripcion, it.etiqueta, it.orden,
                    )
                },
            )
        }
        return json.encodeToString(Respaldo.serializer(), respaldo)
    }

    /** Movimientos en CSV (RFC 4180, UTF-8, separador `,` y punto decimal). */
    fun exportarCsv(): String = db.transactionWithResult {
        val cuentas = cuentas().associateBy { it.id }
        val categorias = categorias().associateBy { it.id }
        buildString {
            append(COLUMNAS_CSV).append('\n')
            for (m in movimientos()) {
                val cuenta = cuentas.getValue(m.cuentaId)
                val categoria = m.categoriaId?.let(categorias::getValue)
                val padre = categoria?.padreId?.let(categorias::getValue)
                listOf(
                    m.fecha.toString(),
                    m.hora?.aTextoCompleto(),
                    m.tipo.name,
                    cuenta.nombre,
                    m.cuentaDestinoId?.let { cuentas.getValue(it).nombre },
                    (padre ?: categoria)?.nombre,
                    categoria?.nombre?.takeIf { padre != null },
                    Dinero.aTexto(m.montoCentavos),
                    cuenta.moneda,
                    m.nota,
                    m.descripcion,
                    m.etiqueta,
                ).joinTo(this, ",") { escaparCsv(it.orEmpty()) }
                append('\n')
            }
        }
    }

    // ---------------------------------------------------------------- Restaurar

    /** Lee y valida un respaldo sin modificar nada. */
    @Throws(FormatoRespaldoException::class)
    fun leer(texto: String): RespaldoLeido {
        val contenido = texto.removePrefix(BOM)
        val version = decodificar(CabeceraRespaldo.serializer(), contenido).version
        if (version != Respaldo.VERSION_ACTUAL) {
            throw FormatoRespaldoException(
                if (version == null) "El archivo no es un respaldo de la app."
                else "Versión de respaldo no admitida ($version); se esperaba la ${Respaldo.VERSION_ACTUAL}."
            )
        }
        return validar(decodificar(Respaldo.serializer(), contenido))
    }

    /** Reemplaza todos los datos por los del respaldo, en una sola transacción. */
    fun restaurar(respaldo: RespaldoLeido) = db.transaction {
        db.movimientoQueries.eliminarTodos()
        db.recurrenteQueries.eliminarTodos()
        db.plantillaQueries.eliminarTodas()
        db.presupuestoQueries.eliminarTodos()
        db.categoriaQueries.eliminarSubcategorias()
        db.categoriaQueries.eliminarTodas()
        db.cuentaQueries.eliminarTodas()
        db.grupoCuentaQueries.eliminarTodos()
        db.configuracionQueries.eliminarTodas()

        respaldo.grupos.forEach { db.insertarFila(it, it.id) }
        respaldo.cuentas.forEach { db.insertarFila(it, it.id) }
        respaldo.categorias.sortedBy { it.padreId != null }.forEach { db.insertarFila(it, it.id) }
        respaldo.recurrentes.forEach { db.insertarFila(it, it.id) }
        respaldo.plantillas.forEach { db.insertarFila(it, it.id) }
        respaldo.movimientos.forEach { db.insertarFila(it, it.id) }
        respaldo.presupuestos.forEach { db.presupuestoQueries.insertar(it.id, it.categoriaId, it.montoCentavos, it.desdeMes) }
        respaldo.configuracion.forEach { (clave, valor) -> db.configuracionQueries.guardar(clave, valor) }
    }

    private fun <T> decodificar(tipo: DeserializationStrategy<T>, texto: String): T = try {
        json.decodeFromString(tipo, texto)
    } catch (e: SerializationException) {
        throw FormatoRespaldoException("El archivo no es un respaldo válido: ${e.message}", e)
    }

    private fun validar(r: Respaldo): RespaldoLeido {
        val grupos = r.grupos.mapIndexed { i, g ->
            exigir(g.nombre.isNotBlank(), "Grupo", i, "falta el nombre.")
            GrupoCuenta(g.nombre, g.orden, g.archivado, g.id)
        }
        sinRepetidos("Grupo", grupos) { it.id }
        sinRepetidos("Grupo", grupos) { if (it.archivado) null else it.nombre }

        val idsGrupo = grupos.map { it.id }.toSet()
        val cuentas = r.cuentas.mapIndexed { i, c ->
            exigir(c.nombre.isNotBlank(), "Cuenta", i, "falta el nombre.")
            exigir(c.moneda.isNotBlank(), "Cuenta", i, "falta la moneda.")
            exigir(c.grupoId in idsGrupo, "Cuenta", i, "el grupo ${c.grupoId} no existe.")
            exigir(listOfNotNull(c.diaCorte, c.diaPago).all { it in 1..31 }, "Cuenta", i, "día de corte o pago inválido.")
            Cuenta(
                c.grupoId, c.nombre, c.moneda, enumerado<Comportamiento>(c.comportamiento, "Cuenta", i),
                c.saldoInicialCentavos, c.incluirEnTotal, c.diaCorte, c.diaPago, c.nota, c.orden, c.archivada, c.id,
            )
        }
        sinRepetidos("Cuenta", cuentas) { it.id }
        sinRepetidos("Cuenta", cuentas) { if (it.archivada) null else it.nombre }

        val categorias = r.categorias.mapIndexed { i, c ->
            exigir(c.nombre.isNotBlank(), "Categoría", i, "falta el nombre.")
            Categoria(
                enumerado<TipoCategoria>(c.tipo, "Categoría", i), c.nombre, c.emoji, c.padreId, c.orden, c.archivada, c.id,
            )
        }
        sinRepetidos("Categoría", categorias) { it.id }
        sinRepetidos("Categoría", categorias) { if (it.archivada) null else Triple(it.tipo, it.padreId, it.nombre) }
        val categoriaPorId = categorias.associateBy { it.id }
        categorias.forEachIndexed { i, c ->
            if (c.padreId != null) {
                val padre = categoriaPorId[c.padreId]
                exigir(
                    padre != null && padre.padreId == null && padre.tipo == c.tipo, "Categoría", i,
                    "la categoría principal ${c.padreId} no es válida.",
                )
            }
        }

        val cuentaPorId = cuentas.associateBy { it.id }
        val recurrentes = r.recurrentes.mapIndexed { i, c ->
            fun fecha(texto: String) = analizar("Recurrente", i, "fecha inválida '$texto'.") { LocalDate.parse(texto) }
            val regla = Recurrente(
                movimiento = Movimiento(
                    enumerado(c.tipo, "Recurrente", i), fecha(c.fechaInicio), c.montoCentavos, c.cuentaId, null,
                    c.cuentaDestinoId, c.categoriaId, c.nota, c.descripcion, c.etiqueta,
                ),
                frecuencia = enumerado<Frecuencia>(c.frecuencia, "Recurrente", i),
                intervalo = c.intervalo,
                proximaFecha = fecha(c.proximaFecha),
                fechaFin = c.fechaFin?.let(::fecha),
                cuotasTotal = c.cuotasTotal,
                cuotasGeneradas = c.cuotasGeneradas,
                activo = c.activo,
                id = c.id,
            )
            val error = ReglasRecurrente.validar(regla) ?: ValidadorMovimiento.validar(
                regla.movimiento, cuentaPorId[c.cuentaId], c.cuentaDestinoId?.let(cuentaPorId::get),
                c.categoriaId?.let(categoriaPorId::get), permitirArchivadas = true,
            )
            if (error != null) fallar("Recurrente", i, error)
            regla
        }
        sinRepetidos("Recurrente", recurrentes) { it.id }
        val idsRecurrente = recurrentes.map { it.id }.toSet()

        val plantillas = r.plantillas.mapIndexed { i, p ->
            exigir(p.nombre.isNotBlank(), "Plantilla", i, "falta el nombre.")
            exigir(
                listOfNotNull(p.cuentaId, p.cuentaDestinoId).all { it in cuentaPorId } &&
                    (p.categoriaId == null || p.categoriaId in categoriaPorId),
                "Plantilla", i, "usa una cuenta o categoría que no existe.",
            )
            Plantilla(
                p.nombre, enumerado(p.tipo, "Plantilla", i), p.montoCentavos, p.cuentaId, p.cuentaDestinoId, p.categoriaId,
                p.nota, p.descripcion, p.etiqueta, p.orden, p.id,
            )
        }
        sinRepetidos("Plantilla", plantillas) { it.id }

        val movimientos = r.movimientos.mapIndexed { i, m ->
            exigir(m.recurrenteId == null || m.recurrenteId in idsRecurrente, "Movimiento", i, "su regla recurrente no existe.")
            val movimiento = Movimiento(
                tipo = enumerado(m.tipo, "Movimiento", i),
                fecha = analizar("Movimiento", i, "fecha inválida '${m.fecha}'.") { LocalDate.parse(m.fecha) },
                montoCentavos = m.montoCentavos,
                cuentaId = m.cuentaId,
                hora = m.hora?.let { analizar("Movimiento", i, "hora inválida '$it'.") { LocalTime.parse(it) } },
                cuentaDestinoId = m.cuentaDestinoId,
                categoriaId = m.categoriaId,
                nota = m.nota,
                descripcion = m.descripcion,
                etiqueta = m.etiqueta,
                id = m.id,
                recurrenteId = m.recurrenteId,
            )
            val error = ValidadorMovimiento.validar(
                movimiento = movimiento,
                cuenta = cuentaPorId[m.cuentaId],
                destino = m.cuentaDestinoId?.let(cuentaPorId::get),
                categoria = m.categoriaId?.let(categoriaPorId::get),
                permitirArchivadas = true,
            )
            if (error != null) fallar("Movimiento", i, error)
            movimiento
        }
        sinRepetidos("Movimiento", movimientos) { it.id }

        val presupuestos = r.presupuestos.mapIndexed { i, p ->
            val categoria = p.categoriaId?.let(categoriaPorId::get)
            exigir(
                p.categoriaId == null || categoria?.tipo == TipoCategoria.GASTO && categoria.padreId == null,
                "Presupuesto", i, "la categoría ${p.categoriaId} no es válida.",
            )
            exigir(p.montoCentavos >= 0, "Presupuesto", i, "el monto no es válido.")
            analizar("Presupuesto", i, "mes inválido '${p.desdeMes}'.") { LocalDate.parse("${p.desdeMes}-01") }
            Presupuesto(p.categoriaId, p.montoCentavos, p.desdeMes, p.id)
        }
        sinRepetidos("Presupuesto", presupuestos) { it.id }
        sinRepetidos("Presupuesto", presupuestos) { it.categoriaId to it.desdeMes }

        return RespaldoLeido(grupos, cuentas, categorias, movimientos, r.configuracion, presupuestos, recurrentes, plantillas)
    }

    // ---------------------------------------------------------------- Auxiliares

    private fun grupos() = db.grupoCuentaQueries.listar().executeAsList().map { it.aModelo() }
    private fun cuentas() = db.cuentaQueries.listar().executeAsList().map { it.aModelo() }
    private fun categorias() = db.categoriaQueries.listar().executeAsList().map { it.aModelo() }
    private fun movimientos() = db.movimientoQueries.listar().executeAsList().map { it.aModelo() }

    private fun fallar(registro: String, indice: Int, mensaje: String): Nothing =
        throw FormatoRespaldoException("$registro ${indice + 1}: $mensaje")

    private fun exigir(condicion: Boolean, registro: String, indice: Int, mensaje: String) {
        if (!condicion) fallar(registro, indice, mensaje)
    }

    private inline fun <T> analizar(registro: String, indice: Int, mensaje: String, bloque: () -> T): T = try {
        bloque()
    } catch (_: IllegalArgumentException) {
        fallar(registro, indice, mensaje)
    }

    private inline fun <reified E : Enum<E>> enumerado(valor: String, registro: String, indice: Int): E =
        enumValues<E>().firstOrNull { it.name == valor } ?: fallar(registro, indice, "valor desconocido '$valor'.")

    /** Las claves `null` no se comparan. */
    private fun <T> sinRepetidos(registro: String, lista: List<T>, clave: (T) -> Any?) {
        val vistas = mutableSetOf<Any>()
        lista.forEachIndexed { i, elemento ->
            val valor = clave(elemento)
            if (valor != null && !vistas.add(valor)) fallar(registro, i, "está repetido.")
        }
    }

    private fun escaparCsv(valor: String): String =
        if (valor.any { it in ",\"\n\r" }) "\"" + valor.replace("\"", "\"\"") + "\"" else valor

    private companion object {
        const val BOM = "\uFEFF"
        const val COLUMNAS_CSV =
            "fecha,hora,tipo,cuenta,cuenta_destino,categoria,subcategoria,monto,moneda,nota,descripcion,etiqueta"
    }
}
