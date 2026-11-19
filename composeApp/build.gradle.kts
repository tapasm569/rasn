import org.jetbrains.compose.desktop.application.dsl.TargetFormat

plugins {
    id("com.google.gms.google-services")
    alias(libs.plugins.kotlinMultiplatform)
    alias(libs.plugins.androidApplication)
    alias(libs.plugins.jetbrainsCompose)
    alias(libs.plugins.compose.compiler)
    alias(libs.plugins.androidxRoom)
    alias(libs.plugins.ksp)
}

kotlin {
    androidTarget {
        compilerOptions {
            jvmTarget.set(
                org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_17
            )
        }
    }

    jvm("desktop") {
        compilerOptions {
            jvmTarget.set(
                org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_17
            )
        }
    }

    sourceSets {
        val desktopMain by getting

        commonMain.dependencies {
            implementation("dev.gitlive:firebase-firestore:2.5.0")
            implementation("dev.gitlive:firebase-database:2.5.0")

            implementation(compose.runtime)
            implementation(compose.foundation)
            implementation(compose.material3)
            implementation(compose.ui)
            implementation(compose.components.resources)

            implementation(libs.androidx.room.runtime)
            implementation(libs.sqlite.bundled)
            implementation(libs.kotlinx.coroutines.core)
        }

        androidMain.dependencies {
            implementation("com.google.firebase:firebase-messaging:24.0.0")
            implementation(libs.androidx.activity.compose)
        }

        desktopMain.dependencies {
            implementation(compose.desktop.currentOs)
            implementation("org.jetbrains.kotlinx:kotlinx-coroutines-swing:1.8.1")
        }
    }
}

android {
    namespace = "com.school.asn"
    compileSdk = 35

    defaultConfig {
        applicationId = "com.school.asn"
        minSdk = 24
        targetSdk = 34
        val ciRunNumber = System.getenv("GITHUB_RUN_NUMBER")?.toIntOrNull() ?: 1
        versionCode = 100 + ciRunNumber
        versionName = "1.0.$ciRunNumber"
    }

    signingConfigs {
        create("permanent") {
            storeFile = file("asn-signing.keystore")
            storePassword = System.getenv("ASN_STORE_PASSWORD")?.takeIf { it.isNotBlank() }
                ?: project.findProperty("ASN_STORE_PASSWORD")?.toString()?.takeIf { it.isNotBlank() }
                ?: "asn_school_key_2026"
            keyAlias = System.getenv("ASN_KEY_ALIAS")?.takeIf { it.isNotBlank() }
                ?: project.findProperty("ASN_KEY_ALIAS")?.toString()?.takeIf { it.isNotBlank() }
                ?: "asn_release_key"
            keyPassword = System.getenv("ASN_KEY_PASSWORD")?.takeIf { it.isNotBlank() }
                ?: project.findProperty("ASN_KEY_PASSWORD")?.toString()?.takeIf { it.isNotBlank() }
                ?: "asn_school_key_2026"
        }
    }

    buildTypes {
        getByName("debug") {
            signingConfig = signingConfigs.getByName("permanent")
        }

        getByName("release") {
            isMinifyEnabled = false
            signingConfig = signingConfigs.getByName("permanent")
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
}

compose.desktop {
    application {
        mainClass = "com.school.asn.MainKt"

        nativeDistributions {
            targetFormats(TargetFormat.Msi, TargetFormat.Exe)
            packageName = "AdarshaSishuNiketan"
            val desktopBuildNumber = System.getenv("GITHUB_RUN_NUMBER")?.toIntOrNull()?.coerceIn(1, 65000) ?: 1
            packageVersion = "1.0.$desktopBuildNumber"
            description = "Adarsha Sishu Niketan School Management System"
            vendor = "Adarsha Sishu Niketan"
            includeAllModules = true

            windows {
                menuGroup = "Adarsha Sishu Niketan"
                shortcut = true
                dirChooser = true
                perUserInstall = true
                upgradeUuid = "8f4c2b10-6a9e-4d3b-9c21-7e5a0f3b8c12"
                iconFile.set(project.file("src/desktopMain/resources/icon.ico"))
            }
        }
    }
}

room {
    schemaDirectory("$projectDir/schemas")
}

dependencies {
    add("kspAndroid", libs.androidx.room.compiler)
    add("kspDesktop", libs.androidx.room.compiler)
}
