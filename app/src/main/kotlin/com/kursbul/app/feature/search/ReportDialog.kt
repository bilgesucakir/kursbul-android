package com.kursbul.app.feature.search

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import com.kursbul.app.R
import com.kursbul.app.feature.auth.LocalAppContainer
import com.kursbul.app.ui.ErrorText
import com.kursbul.app.ui.components.DialogButtons
import com.kursbul.app.ui.components.KursbulTextField
import com.kursbul.app.ui.components.MessageBox
import com.kursbul.app.ui.components.MessageKind
import com.kursbul.app.ui.components.PrimaryButton
import com.kursbul.app.ui.components.QuietButton
import com.kursbul.app.ui.components.text
import com.kursbul.app.ui.theme.KursbulShapes
import com.kursbul.app.ui.theme.KursbulSpacing
import com.kursbul.app.ui.theme.KursbulTheme
import com.kursbul.app.ui.toErrorText
import com.kursbul.core.api.ApiError
import com.kursbul.core.api.ApiException
import com.kursbul.core.api.ReportTarget
import com.kursbul.core.api.UserActionsApi
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

/** The report answer in words: `ALREADY_REPORTED` (409) has its own sentence, the rest are the usual error texts. */
fun Throwable.toReportErrorText(): ErrorText =
    if (this is ApiError && code == "ALREADY_REPORTED") ErrorText.Plain(R.string.report_already) else toErrorText()

/**
 * "Şikayet et" for a signed-in person (the web `ReportDialog`): a reason of 1 to 500 characters, sent to `POST /accounts/{id}/reports`. The kurum
 * never sees who reported. Guests never get this button.
 */
@Composable
fun ReportDialog(accountId: String, target: ReportTarget, targetId: String, onClose: () -> Unit) {
    val container = LocalAppContainer.current
    val scope = rememberCoroutineScope()
    val colors = KursbulTheme.colors
    var reason by rememberSaveable { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    var sent by rememberSaveable { mutableStateOf(false) }
    var error by remember { mutableStateOf<ErrorText?>(null) }
    var missing by remember { mutableStateOf(false) }
    AlertDialog(
        onDismissRequest = { if (!busy) onClose() },
        containerColor = colors.raised,
        titleContentColor = colors.ink,
        textContentColor = colors.muted,
        shape = KursbulShapes.card,
        title = {
            Text(
                text = stringResource(
                    when (target) {
                        ReportTarget.COURSE -> R.string.report_title_course
                        ReportTarget.PROVIDER -> R.string.report_title_provider
                        ReportTarget.MESSAGE -> R.string.report_title_message
                    },
                ),
                style = MaterialTheme.typography.titleLarge,
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(KursbulSpacing.s3)) {
                if (sent) {
                    MessageBox(MessageKind.SUCCESS, stringResource(R.string.report_sent))
                } else {
                    Text(text = stringResource(R.string.report_intro), style = MaterialTheme.typography.bodyMedium)
                    KursbulTextField(
                        label = stringResource(R.string.report_reason),
                        value = reason,
                        onValueChange = {
                            reason = it.take(UserActionsApi.MAX_REASON)
                            missing = false
                        },
                        error = if (missing) stringResource(R.string.report_reason_required) else null,
                        hint = pluralStringResource(R.plurals.report_left, UserActionsApi.MAX_REASON - reason.length, UserActionsApi.MAX_REASON - reason.length),
                        imeAction = ImeAction.Default,
                        singleLine = false,
                        enabled = !busy,
                    )
                    error?.let { MessageBox(MessageKind.ERROR, it.text(), Modifier) }
                }
            }
        },
        confirmButton = {
            if (sent) {
                QuietButton(text = stringResource(R.string.action_close), onClick = onClose)
            } else DialogButtons(stringResource(R.string.action_cancel), onClose, cancelEnabled = !busy) { full ->
                PrimaryButton(
                    text = stringResource(R.string.report_send),
                    busy = busy,
                    modifier = full,
                    onClick = {
                        if (reason.isBlank()) {
                            missing = true
                            return@PrimaryButton
                        }
                        busy = true
                        error = null
                        scope.launch {
                            try {
                                container.userActions.report(accountId, target, targetId, reason)
                                sent = true
                            } catch (e: CancellationException) {
                                throw e
                            } catch (e: ApiException) {
                                error = e.toReportErrorText()
                            } finally {
                                busy = false
                            }
                        }
                    },
                )
            }
        },
    )
}
