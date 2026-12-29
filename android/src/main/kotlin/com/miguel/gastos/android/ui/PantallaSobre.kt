package com.miguel.gastos.android.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.miguel.gastos.android.R
import com.miguel.gastos.android.viewmodel.AjustesViewModel

private const val AUTOR = "Miguel Aparicio"
private const val PORTAFOLIO = "https://portfolio-miguel-aparicio.vercel.app/"
private const val PERFIL = "https://github.com/MiguelE0911"
private const val REPOSITORIO = "$PERFIL/vuelto"
private const val LICENCIA = "$REPOSITORIO/blob/main/LICENSE"

/** Versión, autoría, licencia y enlaces del proyecto. */
@Composable
fun PantallaSobre(viewModel: AjustesViewModel, onVolver: () -> Unit) =
    Pantalla("Sobre la app", viewModel, onVolver = onVolver) { margen ->
        val contexto = LocalContext.current
        val version = remember(contexto) {
            contexto.packageManager.getPackageInfo(contexto.packageName, 0).versionName.orEmpty()
        }
        Column(
            Modifier.fillMaxSize().padding(margen).verticalScroll(rememberScrollState()),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Icon(
                painterResource(R.drawable.ic_logo),
                contentDescription = null,
                Modifier.size(128.dp),
                tint = MaterialTheme.colorScheme.primary,
            )
            Text(stringResource(R.string.app_name), style = MaterialTheme.typography.headlineMedium)
            Text(
                "Versión $version",
                Modifier.padding(top = 4.dp, bottom = 24.dp),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                style = MaterialTheme.typography.bodyMedium,
            )
            HorizontalDivider(Modifier.fillMaxWidth())
            Enlace("Hecho por $AUTOR", "@MiguelE0911 en GitHub", PERFIL, viewModel::avisarSinNavegador)
            Enlace("Portafolio", "Otros proyectos y contacto", PORTAFOLIO, viewModel::avisarSinNavegador)
            Enlace("Código fuente", REPOSITORIO.removePrefix("https://"), REPOSITORIO, viewModel::avisarSinNavegador)
            Enlace("Licencia MIT", "Se puede usar, modificar y compartir", LICENCIA, viewModel::avisarSinNavegador)
            Enlace("Informar de un problema", "Abrir una incidencia en GitHub", "$REPOSITORIO/issues", viewModel::avisarSinNavegador)
        }
    }

@Composable
private fun Enlace(titulo: String, detalle: String, url: String, onSinNavegador: () -> Unit) {
    val navegador = LocalUriHandler.current
    ListItem(
        modifier = Modifier.clickable(onClickLabel = "Abrir en el navegador") {
            // Lanza esta excepción si no hay ninguna app que abra enlaces.
            try {
                navegador.openUri(url)
            } catch (_: IllegalArgumentException) {
                onSinNavegador()
            }
        },
        headlineContent = { Text(titulo) },
        supportingContent = { Text(detalle) },
    )
}
