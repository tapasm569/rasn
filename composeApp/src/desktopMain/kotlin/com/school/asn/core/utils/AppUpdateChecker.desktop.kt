package com.school.asn.core.utils

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.awt.Desktop
import java.net.HttpURLConnection
import java.net.URI
import java.net.URL

@Composable
actual fun AppUpdateChecker() {
    var availableUpdate by remember { mutableStateOf<RemoteAppVersion?>(null) }

    LaunchedEffect(Unit) {
        val remote = withContext(Dispatchers.IO) {
            try {
                val conn = (URL(AppVersionInfo.VERSION_JSON_URL).openConnection() as HttpURLConnection).apply {
                    connectTimeout = 8000
                    readTimeout = 8000
                    instanceFollowRedirects = true
                }
                if (conn.responseCode in 200..299) {
                    val body = conn.inputStream.bufferedReader().use { it.readText() }
                    parseRemoteVersionJson(body)
                } else null
            } catch (_: Exception) {
                null
            }
        }
        if (remote != null && remote.msiUrl.isNotBlank() && remote.versionCode > AppVersionInfo.CURRENT_VERSION_CODE) {
            availableUpdate = remote
        }
    }

    val update = availableUpdate ?: return

    AlertDialog(
        onDismissRequest = { availableUpdate = null },
        shape = RoundedCornerShape(20.dp),
        title = {
            Text(
                text = "Update Available (v${update.versionName})",
                fontWeight = FontWeight.ExtraBold,
                fontSize = 17.sp
            )
        },
        text = {
            Text(
                text = update.releaseNotes.ifBlank {
                    "A newer Windows installer (.msi) for Adarsha Sishu Niketan is available. Click Update Now to download it in your browser."
                },
                fontSize = 13.5.sp
            )
        },
        dismissButton = {
            TextButton(onClick = { availableUpdate = null }) {
                Text("Later")
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    try {
                        if (Desktop.isDesktopSupported()) {
                            Desktop.getDesktop().browse(URI(update.msiUrl))
                        }
                    } catch (_: Exception) {}
                    availableUpdate = null
                }
            ) {
                Text("Update Now")
            }
        }
    )
}
