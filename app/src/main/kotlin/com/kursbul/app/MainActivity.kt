package com.kursbul.app

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.kursbul.app.ui.navigation.KursbulAppShell
import com.kursbul.app.ui.theme.KursbulTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        setContent {
            KursbulTheme {
                val shell: ShellViewModel = viewModel()
                val side by shell.side.collectAsStateWithLifecycle()
                KursbulAppShell(side = side, onSideChange = shell::setSide)
            }
        }
    }
}
