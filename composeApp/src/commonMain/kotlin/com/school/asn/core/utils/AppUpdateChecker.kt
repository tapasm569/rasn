package com.school.asn.core.utils

import androidx.compose.runtime.Composable

data class RemoteAppVersion(
    val versionCode: Int,
    val versionName: String,
    val apkUrl: String,
    val msiUrl: String,
    val releaseNotes: String = ""
)

fun parseRemoteVersionJson(json: String): RemoteAppVersion? {
    val code = Regex(""""versionCode"\s*:\s*(\d+)""").find(json)?.groupValues?.get(1)?.toIntOrNull() ?: return null
    val name = Regex(""""versionName"\s*:\s*"([^"]*)"""").find(json)?.groupValues?.get(1).orEmpty().ifBlank { "New Version" }
    val apk = Regex(""""apkUrl"\s*:\s*"([^"]*)"""").find(json)?.groupValues?.get(1).orEmpty()
    val msi = Regex(""""msiUrl"\s*:\s*"([^"]*)"""").find(json)?.groupValues?.get(1).orEmpty()
    val notes = Regex(""""releaseNotes"\s*:\s*"([^"]*)"""").find(json)?.groupValues?.get(1).orEmpty()
    return RemoteAppVersion(
        versionCode = code,
        versionName = name,
        apkUrl = apk,
        msiUrl = msi,
        releaseNotes = notes
    )
}

@Composable
expect fun AppUpdateChecker()
