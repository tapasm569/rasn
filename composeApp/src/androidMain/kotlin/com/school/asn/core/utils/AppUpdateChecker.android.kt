package com.school.asn.core.utils

import android.content.Intent
import android.os.Build
import android.widget.Toast
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.FileProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.net.HttpURLConnection
import java.net.URL

@Composable
actual fun AppUpdateChecker() {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var availableUpdate by remember { mutableStateOf<RemoteAppVersion?>(null) }
    var isDownloading by remember { mutableStateOf(false) }
    var downloadProgress by remember { mutableStateOf(0f) }
    var downloadError by remember { mutableStateOf<String?>(null) }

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
        if (remote != null && remote.apkUrl.isNotBlank()) {
            val installedCode = try {
                val pInfo = context.packageManager.getPackageInfo(context.packageName, 0)
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) pInfo.longVersionCode.toInt()
                else @Suppress("DEPRECATION") pInfo.versionCode
            } catch (_: Exception) {
                AppVersionInfo.CURRENT_VERSION_CODE
            }
            if (remote.versionCode > installedCode) {
                availableUpdate = remote
            }
        }
    }

    val update = availableUpdate ?: return

    AlertDialog(
        onDismissRequest = { if (!isDownloading) availableUpdate = null },
        shape = RoundedCornerShape(20.dp),
        title = {
            Text(
                text = "Update Available (v${update.versionName})",
                fontWeight = FontWeight.ExtraBold,
                fontSize = 17.sp
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = update.releaseNotes.ifBlank {
                        "A newer version of Adarsha Sishu Niketan is available with the latest fixes and improvements."
                    },
                    fontSize = 13.5.sp
                )
                if (isDownloading) {
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        LinearProgressIndicator(
                            progress = { downloadProgress.coerceIn(0f, 1f) },
                            modifier = Modifier.fillMaxWidth()
                        )
                        Text(
                            text = "Downloading update... ${(downloadProgress * 100).toInt()}%",
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }
                if (!downloadError.isNullOrBlank()) {
                    Text(
                        text = downloadError!!,
                        fontSize = 12.sp,
                        color = Color(0xFFDC2626)
                    )
                }
            }
        },
        dismissButton = {
            if (!isDownloading) {
                TextButton(onClick = { availableUpdate = null }) {
                    Text("Later")
                }
            }
        },
        confirmButton = {
            Button(
                enabled = !isDownloading,
                onClick = {
                    isDownloading = true
                    downloadError = null
                    downloadProgress = 0f
                    scope.launch {
                        val apkFile = withContext(Dispatchers.IO) {
                            try {
                                val conn = (URL(update.apkUrl).openConnection() as HttpURLConnection).apply {
                                    connectTimeout = 15000
                                    readTimeout = 30000
                                    instanceFollowRedirects = true
                                }
                                if (conn.responseCode !in 200..299) {
                                    throw Exception("Server returned HTTP ${conn.responseCode}")
                                }
                                val totalBytes = conn.contentLengthLong.coerceAtLeast(1L)
                                val outFile = File(context.cacheDir, "asn_update_${update.versionCode}.apk")
                                conn.inputStream.use { input ->
                                    FileOutputStream(outFile).use { output ->
                                        val buf = ByteArray(8192)
                                        var downloaded = 0L
                                        while (true) {
                                            val read = input.read(buf)
                                            if (read == -1) break
                                            output.write(buf, 0, read)
                                            downloaded += read
                                            val pct = (downloaded.toFloat() / totalBytes.toFloat()).coerceIn(0f, 1f)
                                            withContext(Dispatchers.Main) { downloadProgress = pct }
                                        }
                                    }
                                }
                                outFile
                            } catch (e: Exception) {
                                withContext(Dispatchers.Main) {
                                    downloadError = "Download failed: ${e.message}"
                                }
                                null
                            }
                        }
                        isDownloading = false
                        if (apkFile != null && apkFile.exists()) {
                            try {
                                val uri = FileProvider.getUriForFile(
                                    context,
                                    "${context.packageName}.fileprovider",
                                    apkFile
                                )
                                val intent = Intent(Intent.ACTION_VIEW).apply {
                                    setDataAndType(uri, "application/vnd.android.package-archive")
                                    addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                                }
                                context.startActivity(intent)
                                availableUpdate = null
                            } catch (e: Exception) {
                                Toast.makeText(context, "Install error: ${e.message}", Toast.LENGTH_LONG).show()
                            }
                        }
                    }
                }
            ) {
                Text(if (isDownloading) "Downloading..." else "Update Now")
            }
        }
    )
}
