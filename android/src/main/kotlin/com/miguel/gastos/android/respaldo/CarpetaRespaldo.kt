package com.miguel.gastos.android.respaldo

import android.content.Context
import android.net.Uri
import android.provider.DocumentsContract
import android.provider.DocumentsContract.Document

/** Carpeta donde se guardan los respaldos automáticos. */
interface CarpetaRespaldo {
    fun nombres(): List<String>

    /** Crea el archivo y comprueba que quedó completo; si algo falla, no deja uno a medias. */
    fun guardar(nombre: String, texto: String)

    fun borrar(nombre: String)
}

/** Carpeta elegida por el usuario con el selector del sistema (Storage Access Framework). */
class CarpetaSaf(context: Context, private val arbol: Uri) : CarpetaRespaldo {

    private val archivos = context.contentResolver
    private val idCarpeta = DocumentsContract.getTreeDocumentId(arbol)

    override fun nombres(): List<String> = listar().map { it.first }

    override fun guardar(nombre: String, texto: String) {
        val carpeta = DocumentsContract.buildDocumentUriUsingTree(arbol, idCarpeta)
        val archivo = checkNotNull(DocumentsContract.createDocument(archivos, carpeta, "application/json", nombre)) {
            "la carpeta no permite crear archivos."
        }
        val contenido = texto.toByteArray()
        try {
            checkNotNull(archivos.openOutputStream(archivo, "wt")).use { it.write(contenido) }
            val guardado = checkNotNull(archivos.openInputStream(archivo)).use { it.readBytes() }
            check(guardado.contentEquals(contenido)) { "el archivo no quedó completo." }
        } catch (e: Exception) {
            runCatching { DocumentsContract.deleteDocument(archivos, archivo) }
            throw e
        }
    }

    override fun borrar(nombre: String) {
        listar().filter { it.first == nombre }.forEach { DocumentsContract.deleteDocument(archivos, it.second) }
    }

    private fun listar(): List<Pair<String, Uri>> = buildList {
        val hijos = DocumentsContract.buildChildDocumentsUriUsingTree(arbol, idCarpeta)
        archivos.query(hijos, arrayOf(Document.COLUMN_DISPLAY_NAME, Document.COLUMN_DOCUMENT_ID), null, null, null)?.use {
            while (it.moveToNext()) {
                add(it.getString(0) to DocumentsContract.buildDocumentUriUsingTree(arbol, it.getString(1)))
            }
        }
    }
}
