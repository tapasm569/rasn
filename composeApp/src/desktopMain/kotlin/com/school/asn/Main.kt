package com.school.asn

import android.app.Application
import androidx.compose.ui.Alignment
import androidx.compose.ui.graphics.toPainter
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Window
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
import java.awt.RenderingHints
import java.awt.image.BufferedImage
import javax.imageio.ImageIO
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.util.Properties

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

    application {
        val windowState = rememberWindowState(
            size = DpSize(1360.dp, 860.dp),
            position = WindowPosition.Aligned(Alignment.Center)
        )
        Window(
            onCloseRequest = ::exitApplication,
            state = windowState,
            title = "Adarsha Sishu Niketan (ASN001) - Windows Administrator ERP",
            icon = windowIcon.toPainter()
        ) {
            window.minimumSize = Dimension(1024, 680)
            AppNavHost(
                database = database,
                isDesktopAdmin = true
            )
        }
    }
}
