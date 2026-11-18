package com.school.asn

import android.app.Application
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.hoverable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.window.WindowDraggableArea
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toPainter
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Window
import androidx.compose.ui.window.WindowPlacement
import androidx.compose.ui.window.WindowPosition
import androidx.compose.ui.window.application
import androidx.compose.ui.window.rememberWindowState
import androidx.room.Room
import androidx.sqlite.driver.bundled.BundledSQLiteDriver
import com.google.firebase.FirebasePlatform
import com.school.asn.core.database.AppDatabase
import com.school.asn.presentation.navigation.AppNavHost
import dev.gitlive.firebase.Firebase
import dev.gitlive.firebase.FirebaseOptions
import dev.gitlive.firebase.initialize
import kotlinx.coroutines.Dispatchers
import java.awt.Dimension
import java.awt.Font
import java.awt.GradientPaint
import java.awt.GraphicsEnvironment
import java.awt.RenderingHints
import java.awt.image.BufferedImage
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.util.Properties
import javax.imageio.ImageIO

private fun createSchoolWindowIcon(): BufferedImage {
    try {
        val stream = Thread.currentThread().contextClassLoader.getResourceAsStream("app_icon.png")
        if (stream != null) {
            val loaded = ImageIO.read(stream)
            if (loaded != null) return loaded
        }
    } catch (_: Exception) {}
    val img = BufferedImage(64, 64, BufferedImage.TYPE_INT_ARGB)
    val g = img.createGraphics()
    g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON)
    g.paint = GradientPaint(0f, 0f, java.awt.Color(30, 58, 138), 64f, 64f, java.awt.Color(37, 99, 235))
    g.fillRoundRect(4, 4, 56, 56, 16, 16)
    g.color = java.awt.Color(245, 158, 11)
    g.fillOval(44, 12, 8, 8)
    g.color = java.awt.Color.WHITE
    g.font = Font("SansSerif", Font.BOLD, 22)
    g.drawString("ASN", 9, 41)
    g.dispose()
    return img
}

private fun initDesktopFirebase(appDataDir: File) {
    try {
        val prefsFile = File(appDataDir, "firebase_prefs.properties")
        val props = Properties()
        if (prefsFile.exists()) {
            runCatching { FileInputStream(prefsFile).use { props.load(it) } }
        }

        FirebasePlatform.initializeFirebasePlatform(object : FirebasePlatform() {
            override fun store(key: String, value: String) {
                props.setProperty(key, value)
                runCatching { FileOutputStream(prefsFile).use { props.store(it, null) } }
            }
            override fun retrieve(key: String): String? = props.getProperty(key)
            override fun clear(key: String) {
                props.remove(key)
                runCatching { FileOutputStream(prefsFile).use { props.store(it, null) } }
            }
            override fun log(msg: String) = println(msg)
        })

        val options = FirebaseOptions(
            projectId = "asnapp-704d3",
            applicationId = "1:902124816409:android:3987a28ca77c57488b4288",
            apiKey = "AIzaSyAMf-xdr3R07i4fWau47CeHh6NdPl7M5sk",
            databaseUrl = "https://asnapp-704d3-default-rtdb.asia-southeast1.firebasedatabase.app",
            storageBucket = "asnapp-704d3.firebasestorage.app"
        )
        Firebase.initialize(Application(), options)
    } catch (e: Exception) {
        e.printStackTrace()
    }
}

@Composable
private fun WindowsCaptionButton(
    symbol: String,
    isCloseButton: Boolean = false,
    onClick: () -> Unit
) {
    val interactionSource = remember { MutableInteractionSource() }
    val isHovered by interactionSource.collectIsHoveredAsState()
    val bgColor = when {
        isHovered && isCloseButton -> Color(0xFFE81123)
        isHovered -> Color.White.copy(alpha = 0.14f)
        else -> Color.Transparent
    }

    Box(
        modifier = Modifier
            .width(46.dp)
            .fillMaxHeight()
            .background(bgColor)
            .hoverable(interactionSource)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = symbol,
            color = Color.White,
            fontSize = if (isCloseButton) 14.sp else 13.sp,
            fontWeight = FontWeight.Medium
        )
    }
}

fun main() {
    val appDataDir = File(System.getProperty("user.home"), ".adarsha_sishu_niketan").apply {
        mkdirs()
    }

    initDesktopFirebase(appDataDir)

    val dbFile = File(appDataDir, "school_management.db")
    val database = Room.databaseBuilder<AppDatabase>(
        name = dbFile.absolutePath
    )
        .setDriver(BundledSQLiteDriver())
        .setQueryCoroutineContext(Dispatchers.IO)
        .fallbackToDestructiveMigration(true)
        .build()

    val windowIcon = createSchoolWindowIcon()
    val maxBounds = GraphicsEnvironment.getLocalGraphicsEnvironment().maximumWindowBounds
    val initialWidth = minOf(1280, (maxBounds.width * 0.92).toInt()).coerceAtLeast(960)
    val initialHeight = minOf(800, (maxBounds.height * 0.90).toInt()).coerceAtLeast(620)

    application {
        val windowState = rememberWindowState(
            size = DpSize(initialWidth.dp, initialHeight.dp),
            position = WindowPosition.Aligned(Alignment.Center)
        )
        Window(
            onCloseRequest = ::exitApplication,
            state = windowState,
            title = "Adarsha Sishu Niketan (ASN001) - Windows Administrator ERP",
            icon = windowIcon.toPainter(),
            undecorated = true,
            resizable = true
        ) {
            LaunchedEffect(Unit) {
                window.minimumSize = Dimension(960, 620)
                window.maximizedBounds = GraphicsEnvironment.getLocalGraphicsEnvironment().maximumWindowBounds
            }

            Column(modifier = Modifier.fillMaxSize()) {
                // Standard Windows Title Bar with Draggable Area & Window Controls
                Surface(
                    color = Color(0xFF0B1120),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(38.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxSize(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        WindowDraggableArea(
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxHeight()
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .padding(horizontal = 12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(22.dp)
                                        .clip(RoundedCornerShape(6.dp))
                                        .background(Color(0xFF2563EB)),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(
                                        text = "ASN",
                                        color = Color.White,
                                        fontSize = 8.sp,
                                        fontWeight = FontWeight.ExtraBold
                                    )
                                }
                                Text(
                                    text = "Adarsha Sishu Niketan (ASN001) - Windows Administrator ERP",
                                    color = Color(0xFFE2E8F0),
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }

                        // Minimize, Maximize/Restore, and Close Buttons
                        Row(modifier = Modifier.fillMaxHeight()) {
                            WindowsCaptionButton(
                                symbol = "—",
                                onClick = { windowState.isMinimized = true }
                            )
                            WindowsCaptionButton(
                                symbol = if (windowState.placement == WindowPlacement.Maximized) "❐" else "□",
                                onClick = {
                                    windowState.placement =
                                        if (windowState.placement == WindowPlacement.Maximized) {
                                            WindowPlacement.Floating
                                        } else {
                                            WindowPlacement.Maximized
                                        }
                                }
                            )
                            WindowsCaptionButton(
                                symbol = "✕",
                                isCloseButton = true,
                                onClick = ::exitApplication
                            )
                        }
                    }
                }

                // Main Desktop ERP Content
                Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
                    AppNavHost(
                        database = database,
                        isDesktopAdmin = true
                    )
                }
            }
        }
    }
}
