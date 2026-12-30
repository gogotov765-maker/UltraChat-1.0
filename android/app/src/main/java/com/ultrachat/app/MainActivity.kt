package com.ultrachat.app

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.collectAsState
import com.ultrachat.app.navigation.UltraChatNav
import com.ultrachat.app.ui.theme.ThemeMode
import com.ultrachat.app.ui.theme.UltraChatTheme

class MainActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val container = (application as UltraChatApp).container

        setContent {
            val themeMode = container.session.themeModeFlow
                .collectAsState(ThemeMode.SYSTEM.id)
                .value
            val dynamicColor = container.session.dynamicColorFlow
                .collectAsState(false)
                .value

            UltraChatTheme(
                themeMode = ThemeMode.byId(themeMode),
                dynamicColor = dynamicColor,
            ) {
                UltraChatNav(container)
            }
        }
    }
}
