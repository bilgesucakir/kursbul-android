package com.kursbul.app.push

import android.Manifest
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect

/**
 * Asks for the notification permission (Android 13+) when [PushRegistration.offerPermission] says so: once per account, after the
 * first application or message, when the person just did something whose answer they will want to hear about.
 */
@Composable
fun PushPermissionGate(push: PushRegistration) {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { }
    LaunchedEffect(push) {
        push.askPermission.collect { launcher.launch(Manifest.permission.POST_NOTIFICATIONS) }
    }
}
