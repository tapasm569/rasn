package com.school.asn.core.utils

import androidx.compose.runtime.Composable
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.toComposeImageBitmap
import org.jetbrains.skia.Image
import java.awt.Desktop
import java.awt.FileDialog
import java.awt.Frame
import java.awt.Graphics2D
import java.awt.RenderingHints
import java.awt.image.BufferedImage
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileOutputStream
import java.util.Base64
import javax.imageio.IIOImage
import javax.imageio.ImageIO
import javax.imageio.ImageWriteParam
import javax.swing.SwingUtilities
import kotlin.math.min

private fun pickDesktopFile(title: String, allowedExts: List<String>): File? {
    var selectedFile: File? = null
    val task = Runnable {
        val dialog = FileDialog(null as Frame?, title, FileDialog.LOAD)
        if (allowedExts.isNotEmpty()) {
            dialog.file = allowedExts.joinToString(";") { "*.$it" }
        }
        dialog.isVisible = true
        val dir = dialog.directory
        val file = dialog.file
        if (dir != null && file != null) {
            selectedFile = File(dir, file)
        }
    }
    if (SwingUtilities.isEventDispatchThread()) {
        task.run()
    } else {
        SwingUtilities.invokeAndWait(task)
    }
    return selectedFile
}

private fun compressBufferedImageToJpegBase64(img: BufferedImage, quality: Float): String {
    val rgbImage = BufferedImage(img.width, img.height, BufferedImage.TYPE_INT_RGB)
    val g: Graphics2D = rgbImage.createGraphics()
    g.drawImage(img, 0, 0, java.awt.Color.WHITE, null)
    g.dispose()

    val out = ByteArrayOutputStream()
    val writers = ImageIO.getImageWritersByFormatName("jpg")
    if (writers.hasNext()) {
        val writer = writers.next()
        val param = writer.defaultWriteParam
        if (param.canWriteCompressed()) {
            param.compressionMode = ImageWriteParam.MODE_EXPLICIT
            param.compressionQuality = quality
        }
        ImageIO.createImageOutputStream(out).use { ios ->
            writer.output = ios
            writer.write(null, IIOImage(rgbImage, null, null), param)
            writer.dispose()
        }
    } else {
        ImageIO.write(rgbImage, "jpg", out)
    }
    return Base64.getEncoder().encodeToString(out.toByteArray())
}

@Composable
actual fun rememberPhotoPickerLauncher(onPhotoSelected: (String) -> Unit): () -> Unit {
    val currentCallback = rememberUpdatedState(onPhotoSelected)
    return {
        Thread {
            try {
                val file = pickDesktopFile("Select Photo", listOf("jpg", "jpeg", "png", "bmp", "webp"))
                if (file != null && file.exists()) {
                    val original = ImageIO.read(file)
                    if (original != null) {
                        val minEdge = min(original.width, original.height)
                        val startX = (original.width - minEdge) / 2
                        val startY = (original.height - minEdge) / 2
                        val cropped = original.getSubimage(startX, startY, minEdge, minEdge)

                        val scaled = BufferedImage(240, 240, BufferedImage.TYPE_INT_RGB)
                        val g2d = scaled.createGraphics()
                        g2d.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR)
                        g2d.drawImage(cropped, 0, 0, 240, 240, null)
                        g2d.dispose()

                        val encoded = compressBufferedImageToJpegBase64(scaled, 0.75f)
                        SwingUtilities.invokeLater {
                            currentCallback.value(encoded)
                        }
                    }
                }
            } catch (e: Exception) {
                e.printStackTrace()
            }
        }.start()
    }
}

@Composable
actual fun rememberCameraCaptureLauncher(onPhotoCaptured: (String) -> Unit): () -> Unit {
    val currentCallback = rememberUpdatedState(onPhotoCaptured)
    return {
        Thread {
            try {
                val file = pickDesktopFile("Select Image Attachment", listOf("jpg", "jpeg", "png", "bmp"))
                if (file != null && file.exists()) {
                    val original = ImageIO.read(file)
                    if (original != null) {
                        val maxDim = 1080
                        val ratio = min(1f, maxDim.toFloat() / maxOf(original.width, original.height))
                        val newW = maxOf(1, (original.width * ratio).toInt())
                        val newH = maxOf(1, (original.height * ratio).toInt())

                        val scaled = BufferedImage(newW, newH, BufferedImage.TYPE_INT_RGB)
                        val g2d = scaled.createGraphics()
                        g2d.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR)
                        g2d.drawImage(original, 0, 0, newW, newH, null)
                        g2d.dispose()

                        val encoded = compressBufferedImageToJpegBase64(scaled, 0.72f)
                        SwingUtilities.invokeLater {
                            currentCallback.value(encoded)
                        }
                    }
                }
            } catch (e: Exception) {
                e.printStackTrace()
            }
        }.start()
    }
}

@Composable
actual fun rememberCsvFilePickerLauncher(onFileContentLoaded: (String) -> Unit): () -> Unit {
    val currentCallback = rememberUpdatedState(onFileContentLoaded)
    return {
        Thread {
            try {
                val file = pickDesktopFile("Select Excel (.xlsx) or CSV File", listOf("xlsx", "csv", "txt"))
                if (file != null && file.exists()) {
                    val bytes = file.readBytes()
                    if (bytes.isNotEmpty()) {
                        val isXlsx = bytes.size > 2 && bytes[0] == 0x50.toByte() && bytes[1] == 0x4B.toByte()
                        val content = if (isXlsx) {
                            parseXlsxBytesStandalone(bytes)
                        } else {
                            bytes.decodeToString()
                        }
                        if (content.isNotBlank()) {
                            SwingUtilities.invokeLater {
                                currentCallback.value(content)
                            }
                        }
                    }
                }
            } catch (e: Exception) {
                e.printStackTrace()
            }
        }.start()
    }
}

@Composable
actual fun rememberPdfPickerLauncher(onPdfSelected: (base64: String, fileName: String) -> Unit): () -> Unit {
    val currentCallback = rememberUpdatedState(onPdfSelected)
    return {
        Thread {
            try {
                val file = pickDesktopFile("Select PDF Document", listOf("pdf"))
                if (file != null && file.exists()) {
                    val bytes = file.readBytes()
                    if (bytes.isNotEmpty()) {
                        val encoded = Base64.getEncoder().encodeToString(bytes)
                        val name = file.name
                        SwingUtilities.invokeLater {
                            currentCallback.value(encoded, name)
                        }
                    }
                }
            } catch (e: Exception) {
                e.printStackTrace()
            }
        }.start()
    }
}

actual fun openPdfAttachment(base64Pdf: String, fileName: String) {
    Thread {
        try {
            val clean = base64Pdf.substringAfter(",")
            val bytes = Base64.getMimeDecoder().decode(clean)
            val safeName = if (fileName.endsWith(".pdf", ignoreCase = true)) fileName else "$fileName.pdf"
            val tempDir = File(System.getProperty("user.home"), ".adarsha_sishu_niketan/temp").apply { mkdirs() }
            val tempFile = File(tempDir, safeName)
            FileOutputStream(tempFile).use { it.write(bytes) }
            if (Desktop.isDesktopSupported()) {
                Desktop.getDesktop().open(tempFile)
            }
        } catch (e: Exception) {
            e.printStackTrace()
        }
    }.start()
}

actual fun decodeBase64ToImageBitmap(base64Str: String): ImageBitmap? {
    if (base64Str.isBlank()) return null
    return try {
        val clean = base64Str.substringAfter(",")
        val bytes = Base64.getMimeDecoder().decode(clean)
        Image.makeFromEncoded(bytes).toComposeImageBitmap()
    } catch (e: Exception) {
        null
    }
}
