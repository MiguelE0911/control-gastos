package com.miguel.gastos.data

import com.miguel.gastos.db.Categorias
import com.miguel.gastos.db.Cuentas
import com.miguel.gastos.db.GastosDatabase
import com.miguel.gastos.db.Grupos_cuenta
import com.miguel.gastos.db.Movimientos
import com.miguel.gastos.db.Plantillas
import com.miguel.gastos.db.Recurrentes
import com.miguel.gastos.model.Categoria
import com.miguel.gastos.model.Comportamiento
import com.miguel.gastos.model.Cuenta
import com.miguel.gastos.model.Frecuencia
import com.miguel.gastos.model.GrupoCuenta
import com.miguel.gastos.model.Movimiento
import com.miguel.gastos.model.Plantilla
import com.miguel.gastos.model.Recurrente
import com.miguel.gastos.model.TipoCategoria
import com.miguel.gastos.model.TipoMovimiento
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalTime

internal fun Boolean.aLong(): Long = if (this) 1 else 0

/** Texto recortado, o `null` si queda vacío. */
internal fun String?.limpio(): String? = this?.trim()?.ifEmpty { null }

/** Hora como `HH:mm:ss`: `LocalTime.toString()` omite los segundos cuando son cero. */
internal fun LocalTime.aTextoCompleto(): String =
    listOf(hour, minute, second).joinToString(":") { it.toString().padStart(2, '0') }

internal fun Grupos_cuenta.aModelo() = GrupoCuenta(nombre, orden, archivado == 1L, id)

internal fun Cuentas.aModelo() = Cuenta(
    grupoId = grupo_id,
    nombre = nombre,
    moneda = moneda,
    comportamiento = Comportamiento.valueOf(comportamiento),
    saldoInicialCentavos = saldo_inicial_centavos,
    incluirEnTotal = incluir_en_total == 1L,
    diaCorte = dia_corte?.toInt(),
    diaPago = dia_pago?.toInt(),
    nota = nota,
    orden = orden,
    archivada = archivada == 1L,
    id = id,
)

internal fun Categorias.aModelo() =
    Categoria(TipoCategoria.valueOf(tipo), nombre, emoji, padre_id, orden, archivada == 1L, id)

internal fun Movimientos.aModelo() = Movimiento(
    tipo = TipoMovimiento.valueOf(tipo),
    fecha = LocalDate.parse(fecha),
    montoCentavos = monto_centavos,
    cuentaId = cuenta_id,
    hora = hora?.let(LocalTime::parse),
    cuentaDestinoId = cuenta_destino_id,
    categoriaId = categoria_id,
    nota = nota,
    descripcion = descripcion,
    etiqueta = etiqueta,
    id = id,
    recurrenteId = recurrente_id,
)

// Inserciones con id explícito, compartidas por los repositorios y la restauración de respaldos.

internal fun GastosDatabase.insertarFila(g: GrupoCuenta, id: Long) =
    grupoCuentaQueries.insertar(id, g.nombre, g.orden, g.archivado.aLong())

internal fun GastosDatabase.insertarFila(c: Cuenta, id: Long) = cuentaQueries.insertar(
    id, c.grupoId, c.nombre, c.comportamiento.name, c.saldoInicialCentavos, c.moneda, c.incluirEnTotal.aLong(),
    c.diaCorte?.toLong(), c.diaPago?.toLong(), c.nota, c.orden, c.archivada.aLong(),
)

internal fun GastosDatabase.insertarFila(c: Categoria, id: Long) =
    categoriaQueries.insertar(id, c.tipo.name, c.nombre, c.emoji, c.padreId, c.orden, c.archivada.aLong())

internal fun GastosDatabase.insertarFila(m: Movimiento, id: Long) = movimientoQueries.insertar(
    id, m.tipo.name, m.fecha.toString(), m.hora?.aTextoCompleto(), m.montoCentavos, m.cuentaId, m.cuentaDestinoId,
    m.categoriaId, m.nota, m.descripcion, m.etiqueta, m.recurrenteId,
)

internal fun Recurrentes.aModelo() = Recurrente(
    movimiento = Movimiento(
        tipo = TipoMovimiento.valueOf(tipo),
        fecha = LocalDate.parse(fecha_inicio),
        montoCentavos = monto_centavos,
        cuentaId = cuenta_id,
        cuentaDestinoId = cuenta_destino_id,
        categoriaId = categoria_id,
        nota = nota,
        descripcion = descripcion,
        etiqueta = etiqueta,
    ),
    frecuencia = Frecuencia.valueOf(frecuencia),
    intervalo = intervalo.toInt(),
    proximaFecha = LocalDate.parse(proxima_fecha),
    fechaFin = fecha_fin?.let(LocalDate::parse),
    cuotasTotal = cuotas_total?.toInt(),
    cuotasGeneradas = cuotas_generadas.toInt(),
    activo = activo == 1L,
    id = id,
)

internal fun GastosDatabase.insertarFila(r: Recurrente, id: Long) = with(r.movimiento) {
    recurrenteQueries.insertar(
        id, tipo.name, montoCentavos, cuentaId, cuentaDestinoId, categoriaId, nota, descripcion, etiqueta,
        r.frecuencia.name, r.intervalo.toLong(), fecha.toString(), r.proximaFecha.toString(), r.fechaFin?.toString(),
        r.cuotasTotal?.toLong(), r.cuotasGeneradas.toLong(), r.activo.aLong(),
    )
}

internal fun Plantillas.aModelo() = Plantilla(
    nombre, TipoMovimiento.valueOf(tipo), monto_centavos, cuenta_id, cuenta_destino_id, categoria_id, nota, descripcion,
    etiqueta, orden, id,
)

internal fun GastosDatabase.insertarFila(p: Plantilla, id: Long) = plantillaQueries.insertar(
    id, p.nombre, p.tipo.name, p.montoCentavos, p.cuentaId, p.cuentaDestinoId, p.categoriaId, p.nota, p.descripcion,
    p.etiqueta, p.orden,
)
