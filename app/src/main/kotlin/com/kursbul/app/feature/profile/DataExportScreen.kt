package com.kursbul.app.feature.profile

import android.net.Uri
import android.provider.DocumentsContract
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.kursbul.app.R
import com.kursbul.app.feature.auth.appViewModel
import com.kursbul.app.ui.components.MessageBox
import com.kursbul.app.ui.components.MessageKind
import com.kursbul.app.ui.components.PageFrame
import com.kursbul.app.ui.components.PrimaryButton
import com.kursbul.app.ui.components.SectionCard
import com.kursbul.app.ui.components.text
import com.kursbul.app.ui.theme.KursbulTheme
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.IOException

/**
 * Verilerim (opened from Profil): "Verilerimi indir" with the web's words. The button opens the system save dialog with the API's file name;
 * the JSON is read only after a place is chosen, and written straight there (no copy in the app, no share sheet). Hesabı sil stays on Profil.
 */
@Composable
fun DataExportScreen(accountId: String, onBack: () -> Unit) {
    val vm = appViewModel(key = "data-$accountId") { c, _ -> DataExportViewModel(accountId, c.profileBackend) }
    val state by vm.state.collectAsStateWithLifecycle()
    val resolver = LocalContext.current.contentResolver
    val save = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri: Uri? ->
        if (uri == null) return@rememberLauncherForActivityResult
        vm.download(
            write = { json ->
                withContext(Dispatchers.IO) {
                    val out = resolver.openOutputStream(uri, "wt") ?: throw IOException("no output stream")
                    out.use { it.write(json.toByteArray(Charsets.UTF_8)) }
                }
            },
            discard = { withContext(Dispatchers.IO) { DocumentsContract.deleteDocument(resolver, uri) } },
        )
    }
    PageFrame(header = { BackTitleRow(stringResource(R.string.profile_row_data), onBack) }) {
        if (state.done) MessageBox(MessageKind.SUCCESS, stringResource(R.string.data_downloaded))
        state.failed?.let { MessageBox(MessageKind.ERROR, it.text()) }
        SectionCard(title = stringResource(R.string.data_download_title)) {
            Text(text = stringResource(R.string.data_download_text), style = MaterialTheme.typography.bodyLarge, color = KursbulTheme.colors.muted)
            PrimaryButton(
                text = stringResource(if (state.busy) R.string.data_downloading else R.string.data_download),
                onClick = {
                    vm.starting()
                    save.launch(vm.fileName())
                },
                busy = state.busy,
                icon = R.drawable.ic_download,
            )
        }
    }
}
