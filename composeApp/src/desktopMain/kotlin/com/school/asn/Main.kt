package com.school.asn

import android.app.Application
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Window
import androidx.compose.ui.window.WindowPosition
import androidx.compose.ui.window.application
import androidx.compose.ui.window.rememberWindowState
import androidx.compose.ui.Alignment
import androidx.room.Room
import androidx.sqlite.driver.bundled.BundledSQLiteDriver
import com.google.firebase.FirebasePlatform
import com.school.asn.core.database.AppDatabase
import com.school.asn.presentation.navigation.AppNavHost
import dev.gitlive.firebase.Firebase
import dev.gitlive.firebase.FirebaseOptions
import dev.gitlive.firebase.initialize
import kotlinx.coroutines.Dispatchers
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.util.Properties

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

    application {
        val windowState = rememberWindowState(
            size = DpSize(1200.dp, 820.dp),
            position = WindowPosition.Aligned(Alignment.Center)
        )
        Window(
            onCloseRequest = ::exitApplication,
            state = windowState,
            title = "Adarsha Sishu Niketan - School Management System"
        ) {
            AppNavHost(database = database)
        }
    }
}
