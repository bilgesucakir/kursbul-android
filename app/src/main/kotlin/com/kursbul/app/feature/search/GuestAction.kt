package com.kursbul.app.feature.search

import androidx.annotation.StringRes
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.kursbul.app.R
import com.kursbul.app.ui.theme.KursbulShapes
import com.kursbul.app.ui.theme.KursbulSpacing
import com.kursbul.app.ui.theme.KursbulTheme

/** What a signed-out person tried to do on a public page. Each one asks for a sign-in with its own sentence. */
enum class GuestAction(@StringRes val text: Int) {
    /** The heart on a row and Kaydet on the course page. */
    SAVE(R.string.guest_dialog_save),
    APPLY(R.string.guest_dialog_apply),
    MESSAGE(R.string.guest_dialog_message),
}

/**
 * Who is looking at the public pages. Null means a signed-in person (the save, apply and message buttons are not shown yet, later steps);
 * a [GuestMode] means signed out: those buttons are shown and ask to sign in, Şikayet et is never shown.
 * [onSignIn] closes the guest screens and goes back to the sign-in screen; [onClose] is the Kapat button of the Ara screen.
 */
class GuestMode(val onSignIn: () -> Unit, val onClose: () -> Unit)

/** "Giriş yapın" with the sentence of [action], and the buttons Giriş yap and Vazgeç (web `SignInPrompt`). */
@Composable
fun GuestSignInDialog(action: GuestAction, onSignIn: () -> Unit, onDismiss: () -> Unit) {
    val colors = KursbulTheme.colors
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = colors.raised,
        titleContentColor = colors.ink,
        textContentColor = colors.muted,
        shape = KursbulShapes.card,
        tonalElevation = 0.dp,
        title = { Text(text = stringResource(R.string.guest_dialog_title), style = MaterialTheme.typography.titleLarge) },
        text = { Text(text = stringResource(action.text), style = MaterialTheme.typography.bodyLarge) },
        confirmButton = {
            Button(
                onClick = onSignIn,
                shape = KursbulShapes.control,
                modifier = Modifier.defaultMinSize(minHeight = KursbulSpacing.target),
                colors = ButtonDefaults.buttonColors(containerColor = colors.primary, contentColor = colors.onPrimary),
            ) {
                Text(text = stringResource(R.string.action_sign_in), style = MaterialTheme.typography.labelLarge)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss, shape = KursbulShapes.control, modifier = Modifier.defaultMinSize(minHeight = KursbulSpacing.target)) {
                Text(text = stringResource(R.string.action_cancel), style = MaterialTheme.typography.labelLarge, color = colors.primaryText)
            }
        },
    )
}
