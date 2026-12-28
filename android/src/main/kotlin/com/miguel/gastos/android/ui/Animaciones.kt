package com.miguel.gastos.android.ui

import androidx.activity.BackEventCompat
import androidx.compose.animation.ContentTransform
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.LinearOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.ui.unit.IntOffset

/**
 * Animaciones de toda la app: breves y con un movimiento mínimo, para que la respuesta al toque se sienta inmediata.
 * Solo se mueve una pantalla a la vez; la otra permanece quieta debajo.
 */
object Animaciones {

    private const val ENTRAR_MS = 160
    private const val SALIR_MS = 200
    private const val VISTA_MS = 90

    /** Fracción del ancho desde la que entra una pantalla. */
    private const val RECORRIDO = 12

    val entrar: EnterTransition = fadeIn(tween(ENTRAR_MS / 2)) +
        slideInHorizontally(tween<IntOffset>(ENTRAR_MS, easing = LinearOutSlowInEasing)) { it / RECORRIDO }

    // Con `ExitTransition.None` desaparecería de golpe y se vería un hueco; así sigue a la vista mientras la cubren.
    val quedarDebajo: ExitTransition = fadeOut(tween(ENTRAR_MS), targetAlpha = 0.99f)
    val reaparecer: EnterTransition = EnterTransition.None

    // Sin transparencia: con el gesto de atrás la pantalla sigue al dedo y se verían dos mezcladas.
    val salir: ExitTransition = slideOutHorizontally(tween<IntOffset>(SALIR_MS, easing = FastOutSlowInEasing)) { it }

    /**
     * Salida con el gesto de atrás: la pantalla sigue al dedo, hacia el lado al que se desliza, y termina de salir al
     * soltar. Es lineal para no adelantarse al dedo. Sin esto, `NavHost` la encoge al 70 % y la quita de golpe.
     */
    fun salirConGesto(borde: Int): ExitTransition =
        slideOutHorizontally(tween<IntOffset>(SALIR_MS, easing = LinearEasing)) {
            if (borde == BackEventCompat.EDGE_RIGHT) -it else it
        }

    /** Entre pestañas o vistas del mismo nivel: solo un fundido casi instantáneo. */
    val cambiarVista: ContentTransform
        get() = fadeIn(tween(VISTA_MS)) togetherWith fadeOut(tween(VISTA_MS))
}
