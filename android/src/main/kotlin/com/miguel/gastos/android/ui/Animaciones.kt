package com.miguel.gastos.android.ui

import androidx.compose.animation.ContentTransform
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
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
    private const val SALIR_MS = 120
    private const val VISTA_MS = 90

    /** Fracción del ancho que se desplaza una pantalla. */
    private const val RECORRIDO = 12

    val entrar: EnterTransition = fadeIn(tween(ENTRAR_MS / 2)) +
        slideInHorizontally(tween<IntOffset>(ENTRAR_MS, easing = LinearOutSlowInEasing)) { it / RECORRIDO }

    // Con `ExitTransition.None` desaparecería de golpe y se vería un hueco; así sigue a la vista mientras la cubren.
    val quedarDebajo: ExitTransition = fadeOut(tween(ENTRAR_MS), targetAlpha = 0.99f)
    val reaparecer: EnterTransition = EnterTransition.None
    val salir: ExitTransition = fadeOut(tween(SALIR_MS)) +
        slideOutHorizontally(tween<IntOffset>(SALIR_MS)) { it / RECORRIDO }

    /** Entre pestañas o vistas del mismo nivel: solo un fundido casi instantáneo. */
    val cambiarVista: ContentTransform
        get() = fadeIn(tween(VISTA_MS)) togetherWith fadeOut(tween(VISTA_MS))
}
