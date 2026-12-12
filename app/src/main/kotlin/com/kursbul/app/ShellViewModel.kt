package com.kursbul.app

import androidx.lifecycle.ViewModel
import com.kursbul.app.ui.navigation.Side
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Which side of the app is shown. Release builds start on the user side; until sign-in exists (step Android 2)
 * a debug build can switch sides from the Profil screen. Later the account type decides.
 */
class ShellViewModel : ViewModel() {
    private val _side = MutableStateFlow(Side.USER)
    val side: StateFlow<Side> = _side.asStateFlow()

    fun setSide(side: Side) {
        _side.value = side
    }
}
