package com.miguel.gastos.android

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import com.miguel.gastos.android.ui.AppFinanzas
import com.miguel.gastos.android.ui.theme.GastosTheme

class MainActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val datos = (application as GastosApplication).datos
        setContent {
            GastosTheme { AppFinanzas(datos) }
        }
    }
}
