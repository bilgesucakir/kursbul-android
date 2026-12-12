package com.kursbul.app.feature.search

import androidx.compose.runtime.Composable
import com.kursbul.app.ui.components.KursbulWordmark
import com.kursbul.app.ui.components.PlaceholderPage

/** Empty placeholder, built in a later step. The wordmark is the header for now (it is the logo). */
@Composable
fun SearchScreen() {
    PlaceholderPage(header = { KursbulWordmark() })
}
