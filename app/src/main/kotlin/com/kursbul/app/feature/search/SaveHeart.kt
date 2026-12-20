package com.kursbul.app.feature.search

import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.kursbul.app.R
import com.kursbul.app.feature.auth.LocalAppContainer
import com.kursbul.app.ui.resolve
import com.kursbul.app.ui.theme.KursbulShapes
import com.kursbul.app.ui.theme.KursbulTheme
import com.kursbul.app.ui.toErrorText
import com.kursbul.core.api.ApiException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

/** What the hearts of a screen need: which courses are saved and a toggle that tells the API. */
@Stable
class Saves(
    private val ids: Set<String>,
    private val onToggle: (String) -> Unit,
    private val failed: String?,
    private val onDismiss: () -> Unit,
) {
    fun isSaved(courseId: String): Boolean = courseId in ids

    fun toggle(courseId: String) = onToggle(courseId)

    /** The words of a refused save, as a dialog. Call it once on the screen. */
    @Composable
    fun ErrorDialog() {
        val message = failed ?: return
        val colors = KursbulTheme.colors
        AlertDialog(
            onDismissRequest = onDismiss,
            containerColor = colors.raised,
            titleContentColor = colors.ink,
            textContentColor = colors.muted,
            shape = KursbulShapes.card,
            text = { Text(text = message, style = MaterialTheme.typography.bodyLarge) },
            confirmButton = {
                TextButton(onClick = onDismiss) {
                    Text(text = stringResource(R.string.action_close), style = MaterialTheme.typography.labelLarge, color = colors.primaryText)
                }
            },
        )
    }
}

/**
 * The saved courses of the signed-in USER [userId] (null: nobody who can save, the hearts are not wired). The ids are read once per account;
 * a tap saves or removes the course and the heart follows only when the API said yes.
 */
@Composable
fun rememberSaves(userId: String?): Saves {
    val container = LocalAppContainer.current
    val ids by container.saved.ids.collectAsStateWithLifecycle()
    val scope = rememberCoroutineScope()
    var failed by remember { mutableStateOf<String?>(null) }
    val resources = androidx.compose.ui.platform.LocalResources.current
    LaunchedEffect(userId) { if (userId != null) container.saved.ensureLoaded(userId) }
    return Saves(
        ids = if (userId != null) ids else emptySet(),
        onToggle = { courseId ->
            if (userId != null) {
                scope.launch {
                    try {
                        container.saved.set(userId, courseId, courseId !in ids)
                    } catch (e: CancellationException) {
                        throw e
                    } catch (e: ApiException) {
                        failed = e.toErrorText().resolve(resources)
                    }
                }
            }
        },
        failed = failed,
        onDismiss = { failed = null },
    )
}
