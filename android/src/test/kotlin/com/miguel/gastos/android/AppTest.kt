package com.miguel.gastos.android

import androidx.activity.BackEventCompat
import androidx.activity.ComponentActivity
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import com.miguel.gastos.android.respaldo.RespaldoAutomatico
import com.miguel.gastos.android.seguridad.Bloqueo
import com.miguel.gastos.android.ui.AppFinanzas
import com.miguel.gastos.android.ui.Fechas
import com.miguel.gastos.model.Categoria
import com.miguel.gastos.model.Cuenta
import com.miguel.gastos.model.GrupoCuenta
import com.miguel.gastos.model.Movimiento
import com.miguel.gastos.model.Plantilla
import com.miguel.gastos.model.TipoCategoria
import com.miguel.gastos.model.TipoMovimiento
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf

/** Recorridos de la app completa con BD real, en la JVM. */
@OptIn(ExperimentalTestApi::class)
@RunWith(RobolectricTestRunner::class)
class AppTest {

    @get:Rule
    val pantalla = createAndroidComposeRule<ComponentActivity>()

    private var bloqueo = Bloqueo(RuntimeEnvironment.getApplication())

    private fun abrir(vararg cuentas: String) {
        val datos = Datos(RuntimeEnvironment.getApplication())
        runBlocking {
            datos.escribir {
                val grupo = grupos.insertar(GrupoCuenta("Bancos"))
                cuentas.forEach { this.cuentas.insertar(Cuenta(grupo, it, "USD")) }
            }
        }
        pantalla.setContent { AppFinanzas(datos, RespaldoAutomatico(RuntimeEnvironment.getApplication(), datos), bloqueo) }
    }

    private fun tocar(texto: String) {
        pantalla.waitUntilAtLeastOneExists(hasText(texto), 5_000)
        pantalla.onNodeWithText(texto).performClick()
    }

    private fun tocarIcono(descripcion: String) {
        pantalla.waitUntilAtLeastOneExists(hasContentDescription(descripcion), 5_000)
        pantalla.onNodeWithContentDescription(descripcion).performClick()
    }

    private fun conMovimientos(vararg nombres: String): Datos {
        val datos = Datos(RuntimeEnvironment.getApplication())
        runBlocking {
            datos.escribir {
                val grupo = grupos.insertar(GrupoCuenta("Bancos"))
                val comida = categorias.insertar(Categoria(TipoCategoria.GASTO, "Comida"))
                nombres.forEach {
                    val id = cuentas.insertar(Cuenta(grupo, it, "USD"))
                    movimientos.insertar(Movimiento(TipoMovimiento.GASTO, Fechas.hoy(), 500, id, categoriaId = comida))
                }
            }
        }
        pantalla.setContent { AppFinanzas(datos, RespaldoAutomatico(RuntimeEnvironment.getApplication(), datos), bloqueo) }
        return datos
    }

    private fun comprobarQueResponde() {
        tocar("Ajustes")
        pantalla.waitUntilAtLeastOneExists(hasText("Tema y colores"), 5_000)
        tocar("Cuentas")
        tocarIcono("Opciones de cuentas")
        tocar("Ver archivadas")
    }

    @Test
    fun eliminarUnaCuentaConMovimientosAvisaYSigue() {
        conMovimientos("Banco", "Efectivo")
        tocar("Cuentas")
        tocarIcono("Opciones de Banco")
        tocar("Eliminar")
        pantalla.waitUntilAtLeastOneExists(hasText("Cancelar"), 5_000)
        pantalla.onNode(hasText("Eliminar") and hasClickAction()).performClick()
        pantalla.waitUntilAtLeastOneExists(hasText("solo se puede archivar", substring = true), 5_000)
        tocarIcono("Opciones de Banco")
        tocar("Archivar")
        pantalla.waitUntilDoesNotExist(hasText("Banco"), 5_000)
        comprobarQueResponde()
    }

    @Test
    fun archivarDosCuentasSeguidas() {
        conMovimientos("Banco", "Efectivo", "Ahorros")
        tocar("Cuentas")
        for (nombre in listOf("Efectivo", "Banco")) {
            tocarIcono("Opciones de $nombre")
            tocar("Archivar")
            pantalla.waitUntilDoesNotExist(hasText(nombre), 5_000)
        }
        comprobarQueResponde()
        pantalla.waitUntilNodeCount(hasText("Archivada"), 2, 5_000)
        tocarIcono("Opciones de Banco")
        tocar("Desarchivar")
        pantalla.waitUntilNodeCount(hasText("Archivada"), 1, 5_000)
    }

    @Test
    fun editarUnMovimientoDeUnaCuentaArchivada() {
        conMovimientos("Banco", "Efectivo")
        tocar("Cuentas")
        tocarIcono("Opciones de Banco")
        tocar("Archivar")
        pantalla.waitUntilDoesNotExist(hasText("Banco"), 5_000)
        tocar("Movimientos")
        tocar("Banco")
        tocar("Guardar")
        pantalla.waitUntilAtLeastOneExists(hasText("Diario"), 5_000)
        comprobarQueResponde()
    }

    @Test
    fun laCalculadoraDevuelveElResultadoAlCampo() {
        abrir("Banco")
        tocarIcono("Agregar movimiento")
        pantalla.waitUntilAtLeastOneExists(hasText("Monto"), 5_000)
        pantalla.onNodeWithContentDescription("Usar resultado").assertDoesNotExist()

        tocarIcono("Abrir calculadora")
        fun tecla(texto: String) = pantalla.onNode(hasText(texto) and hasClickAction()).performClick()
        listOf("1", "2", ".", "5", "+", "3", "×", "2").forEach(::tecla)
        pantalla.onNodeWithText("= 18.50").assertExists()
        tecla("=")
        pantalla.waitUntilDoesNotExist(hasContentDescription("Usar resultado"), 5_000)
        pantalla.onNode(hasText("Monto") and hasText("18.50")).assertExists()
    }

    // Los diálogos con campos de texto no se pueden recorrer aquí: en Robolectric, un campo con foco dentro de un
    // diálogo nunca queda en reposo, también sin código de la app. Crear la contraseña se prueba en el teléfono.
    @Test
    fun conContrasenaNoSeVeNadaHastaEntrar() {
        runBlocking { bloqueo.definir("1234") }
        // Como al abrir la app de nuevo.
        bloqueo = Bloqueo(RuntimeEnvironment.getApplication())
        abrir("Banco")
        pantalla.waitUntilAtLeastOneExists(hasText("Entrar"), 5_000)
        pantalla.onNodeWithText("Cuentas").assertDoesNotExist()

        fun probar(contrasena: String) {
            pantalla.onNode(hasSetTextAction()).performTextInput(contrasena)
            pantalla.onNodeWithText("Entrar").performClick()
        }
        probar("9999")
        pantalla.waitUntilAtLeastOneExists(hasText("Contraseña incorrecta."), 5_000)
        pantalla.onNodeWithText("Cuentas").assertDoesNotExist()
        probar("1234")
        tocar("Ajustes")
        tocar("Seguridad")
        pantalla.waitUntilAtLeastOneExists(hasText("Quitar contraseña"), 5_000)
    }

    @Test
    fun recorreLasEstadisticas() {
        val datos = conMovimientos("Banco", "Efectivo")
        runBlocking { datos.escribir { presupuestos.definir(null, 1_100, Fechas.hoy().toString().take(7)) } }
        tocar("Estadísticas")
        pantalla.waitUntilAtLeastOneExists(hasText("Cierre estimado"), 5_000)
        pantalla.onAllNodes(hasText("$10.00")).onFirst().assertExists()
        tocar("Categorías")
        tocar("Comida")
        pantalla.waitUntilAtLeastOneExists(hasText("Mes anterior"), 5_000)
        pantalla.onNodeWithText("Evolución").performScrollTo().performClick()
        pantalla.waitUntilAtLeastOneExists(hasText("Mes a mes"), 5_000)
        pantalla.onNodeWithText("Etiquetas").performScrollTo().performClick()
        pantalla.waitUntilAtLeastOneExists(hasText("No hay movimientos con etiqueta en este mes."), 5_000)
        pantalla.onNodeWithText("Presupuestos").performScrollTo().performClick()
        pantalla.waitUntilAtLeastOneExists(hasText("Cerca del límite"), 5_000)
        tocarIcono("Mes anterior")
        pantalla.waitUntilDoesNotExist(hasText("Cerca del límite"), 5_000)
    }

    @Test
    fun elGestoDeAtrasDesplazaLaPantallaSinEncogerla() {
        abrir("Banco")
        tocar("Ajustes")
        tocar("Tema y colores")
        pantalla.waitUntilAtLeastOneExists(hasText("Color de acento"), 5_000)
        fun titulo() = pantalla.onNodeWithText("Color de acento").fetchSemanticsNode().boundsInWindow
        val antes = titulo()
        val atras = pantalla.activity.onBackPressedDispatcher
        fun gesto(avance: Float) = BackEventCompat(0f, 0f, avance, BackEventCompat.EDGE_LEFT)

        pantalla.runOnUiThread { atras.dispatchOnBackStarted(gesto(0f)) }
        pantalla.runOnUiThread { atras.dispatchOnBackProgressed(gesto(0.25f)) }
        pantalla.waitForIdle()
        assertTrue("No se movió: ${titulo()}", titulo().left > antes.left + 100)
        assertEquals(antes.height, titulo().height, 1f)

        pantalla.runOnUiThread { atras.onBackPressed() }
        pantalla.waitUntilDoesNotExist(hasText("Color de acento"), 5_000)
        pantalla.onNodeWithText("Tema y colores").assertExists()
    }

    @Test
    fun usarUnaPlantillaYRepetirElMovimiento() {
        val datos = conMovimientos("Banco")
        runBlocking {
            datos.escribir {
                val cuenta = cuentas.listarTodas().single().id
                val comida = categorias.listarTodas().single().id
                plantillas.insertar(Plantilla("Almuerzo", TipoMovimiento.GASTO, 350, cuenta, categoriaId = comida, nota = "Menú"))
            }
        }
        tocarIcono("Agregar movimiento")
        tocar("Almuerzo")
        pantalla.waitUntilAtLeastOneExists(hasText("3.50"), 5_000)
        pantalla.onNodeWithText("No se repite").performScrollTo().performClick()
        tocar("Cada mes")
        pantalla.waitUntilAtLeastOneExists(hasText("Cuotas"), 5_000)
        pantalla.onNodeWithText("Cuotas").performScrollTo().performClick()
        pantalla.waitUntilAtLeastOneExists(hasText("Número de cuotas"), 5_000)
        pantalla.onNodeWithText("Número de cuotas").performScrollTo().performTextInput("3")
        pantalla.onNodeWithText("Guardar").performScrollTo().performClick()

        // La primera cuota se registra al guardar.
        pantalla.waitUntilAtLeastOneExists(hasText("Menú (1/3)", substring = true), 5_000)
        tocar("Ajustes")
        tocar("Recurrentes y cuotas")
        pantalla.waitUntilAtLeastOneExists(hasText("1 de 3 cuotas", substring = true), 5_000)
        tocar("Menú")
        pantalla.waitUntilAtLeastOneExists(hasText("Editar repetición"), 5_000)
        pantalla.waitUntilAtLeastOneExists(hasText("Próxima fecha", substring = true), 5_000)
    }

    @Test
    fun sobreLaAppAbreSusEnlaces() {
        abrir("Banco")
        tocar("Ajustes")
        pantalla.waitUntilAtLeastOneExists(hasText("Sobre la app"), 5_000)
        pantalla.onNodeWithText("Sobre la app").performScrollTo().performClick()
        pantalla.waitUntilAtLeastOneExists(hasText("Hecho por Miguel Aparicio"), 5_000)
        pantalla.onNodeWithText("Versión 1.0").assertExists()
        for ((titulo, enlace) in listOf(
            "Portafolio" to "https://portfolio-miguel-aparicio.vercel.app/",
            "Código fuente" to "https://github.com/MiguelE0911/vuelto",
            "Licencia MIT" to "https://github.com/MiguelE0911/vuelto/blob/main/LICENSE",
        )) {
            pantalla.onNodeWithText(titulo).performScrollTo().performClick()
            pantalla.waitForIdle()
            assertEquals(enlace, shadowOf(pantalla.activity).nextStartedActivity.dataString)
        }
    }

    private fun archivarYSeguir(vararg cuentas: String) {
        abrir(*cuentas)
        tocar("Cuentas")
        tocarIcono("Opciones de ${cuentas.first()}")
        tocar("Archivar")
        pantalla.waitUntilDoesNotExist(hasText(cuentas.first()), 5_000)

        tocar("Ajustes")
        pantalla.waitUntilAtLeastOneExists(hasText("Tema y colores"), 5_000)
        tocar("Cuentas")
        tocarIcono("Opciones de cuentas")
        tocar("Ver archivadas")
        pantalla.waitUntilAtLeastOneExists(hasText("Archivada"), 5_000)
    }

    @Test
    fun archivarUnaCuentaNoBloqueaLaApp() = archivarYSeguir("Banco", "Efectivo")

    @Test
    fun archivarLaUnicaCuentaNoBloqueaLaApp() = archivarYSeguir("Banco")
}
