package com.mr.apkbuilder.parser

object ProjectScaffolder {

    fun ensureBuildableProject(appName: String, inputFiles: Map<String, ByteArray>): Map<String, ByteArray> {
        val files = LinkedHashMap(inputFiles)
        val hasGradleRoot = files.keys.any { it == "settings.gradle.kts" || it == "settings.gradle" }
        val hasAppGradle = files.keys.any { it == "app/build.gradle.kts" || it == "app/build.gradle" }

        if (hasGradleRoot && hasAppGradle) {
            return files
        }

        // Detect package name from any .kt file
        val detectedPackage = files.entries
            .firstOrNull { it.key.endsWith(".kt") }
            ?.value?.toString(Charsets.UTF_8)
            ?.lines()
            ?.firstOrNull { it.trim().startsWith("package ") }
            ?.trim()
            ?.removePrefix("package ")
            ?.trim()
            ?: "com.mr.generatedapp"

        // If user put MainActivity.kt in root instead of app/src/main/java/... move it cleanly
        val bareKtFiles = files.keys.filter { it.endsWith(".kt") && !it.contains("/") }
        val pkgPath = detectedPackage.replace('.', '/')
        for (kt in bareKtFiles) {
            val content = files.remove(kt)!!
            files["app/src/main/java/$pkgPath/$kt"] = content
        }

        val safeLabel = appName.replace("\"", "").ifBlank { "MR Generated App" }

        if (!files.containsKey("settings.gradle.kts") && !files.containsKey("settings.gradle")) {
            files["settings.gradle.kts"] = """
                pluginManagement {
                    repositories { google(); mavenCentral(); gradlePluginPortal() }
                }
                dependencyResolutionManagement {
                    repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS)
                    repositories { google(); mavenCentral() }
                }
                rootProject.name = "$safeLabel"
                include(":app")
            """.trimIndent().toByteArray()
        }

        if (!files.containsKey("build.gradle.kts") && !files.containsKey("build.gradle")) {
            files["build.gradle.kts"] = """
                plugins {
                    id("com.android.application") version "8.13.2" apply false
                    id("org.jetbrains.kotlin.android") version "2.2.21" apply false
                    id("org.jetbrains.kotlin.plugin.compose") version "2.2.21" apply false
                }
            """.trimIndent().toByteArray()
        }

        if (!files.containsKey("gradle.properties")) {
            files["gradle.properties"] = """
                org.gradle.jvmargs=-Xmx2048m -Dfile.encoding=UTF-8
                android.useAndroidX=true
                kotlin.code.style=official
            """.trimIndent().toByteArray()
        }

        if (!files.containsKey("app/build.gradle.kts") && !files.containsKey("app/build.gradle")) {
            files["app/build.gradle.kts"] = """
                plugins {
                    id("com.android.application")
                    id("org.jetbrains.kotlin.android")
                    id("org.jetbrains.kotlin.plugin.compose")
                }
                android {
                    namespace = "$detectedPackage"
                    compileSdk = 36
                    defaultConfig {
                        applicationId = "$detectedPackage"
                        minSdk = 24
                        targetSdk = 36
                        versionCode = 1
                        versionName = "1.0"
                    }
                    compileOptions {
                        sourceCompatibility = JavaVersion.VERSION_17
                        targetCompatibility = JavaVersion.VERSION_17
                    }
                    kotlinOptions { jvmTarget = "17" }
                    buildFeatures { compose = true }
                }
                dependencies {
                    implementation(platform("androidx.compose:compose-bom:2026.06.00"))
                    implementation("androidx.compose.ui:ui")
                    implementation("androidx.compose.material3:material3")
                    implementation("androidx.compose.material:material-icons-extended")
                    implementation("androidx.activity:activity-compose:1.10.1")
                }
            """.trimIndent().toByteArray()
        }

        if (!files.containsKey("app/src/main/AndroidManifest.xml")) {
            files["app/src/main/AndroidManifest.xml"] = """
                <?xml version="1.0" encoding="utf-8"?>
                <manifest xmlns:android="http://schemas.android.com/apk/res/android">
                    <uses-permission android:name="android.permission.INTERNET" />
                    <application
                        android:label="$safeLabel"
                        android:theme="@android:style/Theme.Material.Light.NoActionBar">
                        <activity android:name=".MainActivity" android:exported="true">
                            <intent-filter>
                                <action android:name="android.intent.action.MAIN" />
                                <category android:name="android.intent.category.LAUNCHER" />
                            </intent-filter>
                        </activity>
                    </application>
                </manifest>
            """.trimIndent().toByteArray()
        }

        return files
    }
}
