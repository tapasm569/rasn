package com.school.asn.core.utils

import android.content.Intent
import androidx.core.content.ContextCompat
import androidx.compose.runtime.setValue
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.getValue
import android.widget.Toast
import android.content.pm.PackageManager
import android.Manifest
import androidx.core.content.FileProvider
import java.io.File
import java.io.FileOutputStream

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.util.Base64
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import java.io.ByteArrayOutputStream
import kotlin.math.min

@Composable
actual fun rememberPhotoPickerLauncher(onPhotoSelected: (String) -> Unit): () -> Unit {
    val context = LocalContext.current
    val currentOnPhotoSelected = rememberUpdatedState(onPhotoSelected)

    val launcher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.GetContent()
    ) { uri: Uri? ->
        if (uri != null) {
            try {
                val inputStream = context.contentResolver.openInputStream(uri)
                val original = BitmapFactory.decodeStream(inputStream)
                inputStream?.close()
                if (original != null) {
                    val minEdge = min(original.width, original.height)
                    val startX = (original.width - minEdge) / 2
                    val startY = (original.height - minEdge) / 2
                    val square = Bitmap.createBitmap(original, startX, startY, minEdge, minEdge)
                    val scaled = Bitmap.createScaledBitmap(square, 240, 240, true)

                    val output = ByteArrayOutputStream()
                    scaled.compress(Bitmap.CompressFormat.JPEG, 72, output)
                    val encoded = Base64.encodeToString(output.toByteArray(), Base64.NO_WRAP)
                    currentOnPhotoSelected.value(encoded)
                }
            } catch (e: Exception) {
                e.printStackTrace()
            }
        }
    }

    return { launcher.launch("image/*") }
}

actual fun decodeBase64ToImageBitmap(base64Str: String): ImageBitmap? {
    if (base64Str.isBlank()) return null
    return try {
        val clean = base64Str.substringAfter(",")
        val bytes = Base64.decode(clean, Base64.DEFAULT)
        val bitmap = BitmapFactory.decodeByteArray(bytes, 0, bytes.size)
        bitmap?.asImageBitmap()
    } catch (e: Exception) {
        null
    }
}

@Composable
actual fun rememberCsvFilePickerLauncher(onFileContentLoaded: (String) -> Unit): () -> Unit {
    val context = LocalContext.current
    val currentCallback = rememberUpdatedState(onFileContentLoaded)

    val launcher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.GetContent()
    ) { uri: Uri? ->
        if (uri != null) {
            try {
                val inputStream = context.contentResolver.openInputStream(uri)
                val bytes = inputStream?.readBytes()
                inputStream?.close()

                if (bytes != null && bytes.isNotEmpty()) {
                    val isXlsx = bytes.size > 2 && bytes[0] == 0x50.toByte() && bytes[1] == 0x4B.toByte()
                    if (isXlsx) {
                        val parsedCsv = com.school.asn.core.utils.parseXlsxBytesStandalone(bytes)
                        if (parsedCsv.isNotBlank()) {
                            currentCallback.value(parsedCsv)
                        }
                    } else {
                        val content = bytes.decodeToString()
                        if (content.isNotBlank()) {
                            currentCallback.value(content)
                        }
                    }
                }
            } catch (e: Exception) {
                e.printStackTrace()
            }
        }
    }

    return { launcher.launch("*/*") }
}




@Composable
actual fun rememberCameraCaptureLauncher(onPhotoCaptured: (String) -> Unit): () -> Unit {
    val context = LocalContext.current
    val currentOnPhotoCaptured = rememberUpdatedState(onPhotoCaptured)
    var pendingUriString by rememberSaveable { mutableStateOf<String?>(null) }

    val cameraLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.TakePicture()
    ) { success: Boolean ->
        val uriStr = pendingUriString
        if (success && !uriStr.isNullOrBlank()) {
            try {
                val uri = Uri.parse(uriStr)
                val inputStream = context.contentResolver.openInputStream(uri)
                val original = BitmapFactory.decodeStream(inputStream)
                inputStream?.close()
                if (original != null) {
                    val maxDimension = 1080
                    val ratio = min(1f, maxDimension.toFloat() / maxOf(original.width, original.height))
                    val newW = maxOf(1, (original.width * ratio).toInt())
                    val newH = maxOf(1, (original.height * ratio).toInt())
                    val scaled = Bitmap.createScaledBitmap(original, newW, newH, true)

                    val output = ByteArrayOutputStream()
                    scaled.compress(Bitmap.CompressFormat.JPEG, 70, output)
                    val encoded = Base64.encodeToString(output.toByteArray(), Base64.NO_WRAP)
                    currentOnPhotoCaptured.value(encoded)
                }
            } catch (e: Exception) {
                e.printStackTrace()
                Toast.makeText(context, "Camera error: ${e.message}", Toast.LENGTH_SHORT).show()
            }
        }
    }

    fun launchCameraNow() {
        try {
            val cacheFile = File(context.cacheDir, "camera_attachment_${System.currentTimeMillis()}.jpg")
            val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", cacheFile)
            pendingUriString = uri.toString()
            cameraLauncher.launch(uri)
        } catch (e: Exception) {
            e.printStackTrace()
            Toast.makeText(context, "Unable to open camera: ${e.message}", Toast.LENGTH_SHORT).show()
        }
    }

    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted: Boolean ->
        if (granted) {
            launchCameraNow()
        } else {
            Toast.makeText(context, "Camera permission is required to capture photos.", Toast.LENGTH_SHORT).show()
        }
    }

    return {
        val hasPerm = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.CAMERA
        ) == PackageManager.PERMISSION_GRANTED
        if (hasPerm) {
            launchCameraNow()
        } else {
            permissionLauncher.launch(Manifest.permission.CAMERA)
        }
    }
}

@Composable
actual fun rememberPdfPickerLauncher(onPdfSelected: (base64: String, fileName: String) -> Unit): () -> Unit {
    val context = LocalContext.current
    val currentCallback = rememberUpdatedState(onPdfSelected)

    val pdfLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.GetContent()
    ) { uri: Uri? ->
        if (uri != null) {
            try {
                var fileName = "attachment.pdf"
                context.contentResolver.query(uri, null, null, null, null)?.use { cursor ->
                    val nameIndex = cursor.getColumnIndex(android.provider.OpenableColumns.DISPLAY_NAME)
                    if (nameIndex != -1 && cursor.moveToFirst()) {
                        fileName = cursor.getString(nameIndex) ?: "attachment.pdf"
                    }
                }
                val inputStream = context.contentResolver.openInputStream(uri)
                val bytes = inputStream?.readBytes()
                inputStream?.close()
                if (bytes != null && bytes.isNotEmpty()) {
                    val encoded = Base64.encodeToString(bytes, Base64.NO_WRAP)
                    currentCallback.value(encoded, fileName)
                }
            } catch (e: Exception) {
                e.printStackTrace()
            }
        }
    }

    return { pdfLauncher.launch("application/pdf") }
}

private var appContextRef: android.content.Context? = null

actual fun openPdfAttachment(base64Pdf: String, fileName: String) {
    val context = AndroidPdfPrintContextHolder.appContext ?: appContextRef ?: return
    try {
        val clean = base64Pdf.substringAfter(",")
        val bytes = Base64.decode(clean, Base64.DEFAULT)
        val baseName = fileName
            .substringAfterLast('/')
            .substringAfterLast('\\')
            .replace(Regex("[^A-Za-z0-9._-]"), "_")
            .ifBlank { "attachment" }
        val safeName = if (baseName.endsWith(".pdf", ignoreCase = true)) baseName else "$baseName.pdf"
        val tempFile = File(context.cacheDir, safeName)
        FileOutputStream(tempFile).use { it.write(bytes) }

        val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", tempFile)
        val intent = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(uri, "application/pdf")
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(Intent.createChooser(intent, "Open PDF with...").apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        })
    } catch (e: Exception) {
        e.printStackTrace()
    }
}