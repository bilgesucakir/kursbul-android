package com.kursbul.app.ui.navigation

import androidx.annotation.StringRes
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import com.kursbul.app.R
import com.kursbul.app.ui.theme.KursbulShapes
import com.kursbul.app.ui.theme.KursbulTheme

/** What a signed-in person tapped that is not built yet (Başvur and Mesaj gönder: the Başvurularım and Mesajlar step). */
enum class ComingSoon(@StringRes val text: Int) {
    APPLY(R.string.coming_apply),
    MESSAGE(R.string.coming_message),
}

@Composable
fun ComingSoonDialog(what: ComingSoon, onDismiss: () -> Unit) {
    val colors = KursbulTheme.colors
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = colors.raised,
        titleContentColor = colors.ink,
        textContentColor = colors.muted,
        shape = KursbulShapes.card,
        title = { Text(text = stringResource(R.string.coming_title), style = MaterialTheme.typography.titleLarge) },
        text = { Text(text = stringResource(what.text), style = MaterialTheme.typography.bodyLarge) },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text(text = stringResource(R.string.action_close), style = MaterialTheme.typography.labelLarge, color = colors.primaryText)
            }
        },
    )
}
