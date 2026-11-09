package com.school.asn

import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import com.school.asn.core.database.AppDatabase
import com.school.asn.presentation.navigation.AppNavHost

@Composable
fun App(database: AppDatabase) {
    MaterialTheme {
        AppNavHost(database = database)
    }
}
