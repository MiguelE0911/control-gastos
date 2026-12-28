package com.miguel.gastos.android

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import com.miguel.gastos.android.ui.AppFinanzas

class MainActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val datos = (application as GastosApplication).datos
        setContent {
            AppFinanzas(datos)
        }
    }
}
