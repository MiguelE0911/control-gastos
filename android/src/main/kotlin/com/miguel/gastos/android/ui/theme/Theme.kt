package com.miguel.gastos.android.ui.theme

import android.os.Build
import androidx.activity.compose.LocalActivity
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.core.view.WindowCompat
import com.miguel.gastos.data.ConfiguracionRepository
import com.miguel.gastos.model.Tema

/** Los colores del sistema requieren Android 12. */
val hayColorDinamico = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S

/** Tono de la marca. También se usa cuando el teléfono no ofrece colores del sistema. */
const val TONO_POR_DEFECTO = ConfiguracionRepository.ACENTO_POR_DEFECTO

/** Tema Material 3. Con [acento] `null` usa los colores del sistema si existen. */
@Composable
fun GastosTheme(tema: Tema, acento: Int?, content: @Composable () -> Unit) {
    val oscuro = when (tema) {
        Tema.SISTEMA -> isSystemInDarkTheme()
        Tema.CLARO -> false
        Tema.OSCURO -> true
    }
    val context = LocalContext.current
    val colores = when {
        acento == null && hayColorDinamico ->
            if (oscuro) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
        else -> esquema((acento ?: TONO_POR_DEFECTO).toFloat(), oscuro)
    }

    // Los iconos de las barras del sistema siguen el tema de la app, que puede no ser el del teléfono.
    val ventana = LocalActivity.current?.window
    val vista = LocalView.current
    SideEffect {
        if (ventana != null) {
            WindowCompat.getInsetsController(ventana, vista).apply {
                isAppearanceLightStatusBars = !oscuro
                isAppearanceLightNavigationBars = !oscuro
            }
        }
    }
    MaterialTheme(colorScheme = colores, content = content)
}

/** Esquema derivado de un solo [tono]. */
private fun esquema(tono: Float, oscuro: Boolean): ColorScheme {
    fun color(saturacion: Float, luz: Float) = Color.hsl(tono, saturacion, luz)
    return if (oscuro) darkColorScheme(
        primary = color(0.60f, 0.78f),
        onPrimary = color(0.60f, 0.15f),
        primaryContainer = color(0.45f, 0.28f),
        onPrimaryContainer = color(0.60f, 0.90f),
        secondary = color(0.20f, 0.76f),
        onSecondary = color(0.20f, 0.16f),
        secondaryContainer = color(0.22f, 0.28f),
        onSecondaryContainer = color(0.25f, 0.90f),
        background = color(0.12f, 0.08f),
        surface = color(0.12f, 0.08f),
        surfaceContainerLow = color(0.12f, 0.11f),
        surfaceContainer = color(0.12f, 0.13f),
        surfaceContainerHigh = color(0.12f, 0.17f),
        surfaceContainerHighest = color(0.12f, 0.21f),
        surfaceVariant = color(0.12f, 0.27f),
    ) else lightColorScheme(
        primary = color(0.55f, 0.32f),
        onPrimary = Color.White,
        primaryContainer = color(0.65f, 0.88f),
        onPrimaryContainer = color(0.60f, 0.14f),
        secondary = color(0.18f, 0.36f),
        onSecondary = Color.White,
        secondaryContainer = color(0.35f, 0.88f),
        onSecondaryContainer = color(0.30f, 0.14f),
        background = color(0.40f, 0.98f),
        surface = color(0.40f, 0.98f),
        surfaceContainerLow = color(0.30f, 0.96f),
        surfaceContainer = color(0.30f, 0.94f),
        surfaceContainerHigh = color(0.28f, 0.92f),
        surfaceContainerHighest = color(0.26f, 0.90f),
        surfaceVariant = color(0.20f, 0.89f),
    )
}
