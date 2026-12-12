package com.kursbul.app

import androidx.compose.runtime.Composable
import com.kursbul.app.ui.navigation.Side

/** Release builds have no side switch: they start on the user side, and sign-in decides later. */
@Composable
@Suppress("UNUSED_PARAMETER")
fun DebugSideSwitch(side: Side, onSideChange: (Side) -> Unit) = Unit
