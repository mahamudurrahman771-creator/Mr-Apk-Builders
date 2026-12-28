package com.mr.apkbuilder.parser

import com.mr.apkbuilder.model.ProjectMode

object ProjectScaffolder {

    fun ensureBuildableProject(
        appName: String,
        inputFiles: Map<String, ByteArray>,
        mode: ProjectMode = ProjectMode.KOTLIN
    ): Map<String, ByteArray> {
        if (mode == ProjectMode.HTML) {
            return scaffoldHtmlProject(appName, inputFiles)
        }
        return scaffoldKotlinProject(appName, inputFiles)
    }

    private fun scaffoldHtmlProject(appName: String, inputFiles: Map<String, ByteArray>): Map<String, ByteArray> {
        val files = LinkedHashMap<String, ByteArray>()

        val iconKey = "app/src/main/res/mipmap-xxxhdpi/ic_launcher.png"
        inputFiles[iconKey]?.let { files[iconKey] = it }

        val assetPaths = mutableListOf<String>()
        for ((path, bytes) in inputFiles) {
            if (path == iconKey) continue
            val clean = path.removePrefix("assets/").removePrefix("app/src/main/assets/").removePrefix("/")
            files["app/src/main/assets/$clean"] = bytes
            assetPaths.add(clean)
        }

        val entryHtml = assetPaths.firstOrNull { it.equals("index.html", ignoreCase = true) }
            ?: assetPaths.firstOrNull { it.endsWith(".html", ignoreCase = true) || it.endsWith(".htm", ignoreCase = true) }
            ?: "index.html"

        val safeLabel = appName.replace("\"", "").ifBlank { "MR Web App" }
        val pkg = "com.mr.htmlapp_${System.currentTimeMillis().toString().takeLast(6)}"
        val pkgPath = pkg.replace('.', '/')

        val iconAttrs = if (files.containsKey(iconKey)) {
            """
                android:icon="@mipmap/ic_launcher"
                android:roundIcon="@mipmap/ic_launcher"
            """.trimIndent()
        } else ""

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

        files["build.gradle.kts"] = """
            plugins {
                id("com.android.application") version "8.13.2" apply false
                id("org.jetbrains.kotlin.android") version "2.2.21" apply false
            }
        """.trimIndent().toByteArray()

        files["gradle.properties"] = """
            org.gradle.jvmargs=-Xmx2048m -Dfile.encoding=UTF-8
            android.useAndroidX=true
            kotlin.code.style=official
            org.gradle.parallel=true
            org.gradle.caching=true
        """.trimIndent().toByteArray()

        files["app/build.gradle.kts"] = """
            plugins {
                id("com.android.application")
                id("org.jetbrains.kotlin.android")
            }
            android {
                namespace = "$pkg"
                compileSdk = 36
                defaultConfig {
                    applicationId = "$pkg"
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
            }
            dependencies {
                implementation("androidx.core:core-ktx:1.15.0")
                implementation("androidx.activity:activity-ktx:1.10.1")
            }
        """.trimIndent().toByteArray()

        files["app/src/main/AndroidManifest.xml"] = """
            <?xml version="1.0" encoding="utf-8"?>
            <manifest xmlns:android="http://schemas.android.com/apk/res/android">
                <uses-permission android:name="android.permission.INTERNET" />
                <application
                    android:label="$safeLabel"
                    android:usesCleartextTraffic="true"
                    $iconAttrs
                    android:theme="@android:style/Theme.Material.Light.NoActionBar">
                    <activity
                        android:name=".MainActivity"
                        android:exported="true"
                        android:configChanges="orientation|screenSize|keyboardHidden">
                        <intent-filter>
                            <action android:name="android.intent.action.MAIN" />
                            <category android:name="android.intent.category.LAUNCHER" />
                        </intent-filter>
                    </activity>
                </application>
            </manifest>
        """.trimIndent().toByteArray()

        files["app/src/main/java/$pkgPath/MainActivity.kt"] = """
            package $pkg

            import android.annotation.SuppressLint
            import android.os.Bundle
            import android.webkit.WebChromeClient
            import android.webkit.WebSettings
            import android.webkit.WebView
            import android.webkit.WebViewClient
            import androidx.activity.ComponentActivity
            import androidx.activity.OnBackPressedCallback
            import androidx.core.view.ViewCompat
            import androidx.core.view.WindowInsetsCompat

            class MainActivity : ComponentActivity() {
                private lateinit var webView: WebView

                @SuppressLint("SetJavaScriptEnabled")
                override fun onCreate(savedInstanceState: Bundle?) {
                    super.onCreate(savedInstanceState)
                    webView = WebView(this).apply {
                        settings.javaScriptEnabled = true
                        settings.domStorageEnabled = true
                        settings.allowFileAccess = true
                        settings.allowContentAccess = true
                        settings.mixedContentMode = WebSettings.MIXED_CONTENT_COMPATIBILITY_MODE
                        @Suppress("DEPRECATION")
                        settings.allowFileAccessFromFileURLs = true
                        @Suppress("DEPRECATION")
                        settings.allowUniversalAccessFromFileURLs = true
                        webViewClient = WebViewClient()
                        webChromeClient = WebChromeClient()
                        loadUrl("file:///android_asset/$entryHtml")
                    }

                    ViewCompat.setOnApplyWindowInsetsListener(webView) { v, insets ->
                        val bars = insets.getInsets(WindowInsetsCompat.Type.systemBars())
                        v.setPadding(bars.left, bars.top, bars.right, bars.bottom)
                        insets
                    }

                    setContentView(webView)

                    onBackPressedDispatcher.addCallback(this, object : OnBackPressedCallback(true) {
                        override fun handleOnBackPressed() {
                            if (webView.canGoBack()) webView.goBack() else finish()
                        }
                    })
                }
            }
        """.trimIndent().toByteArray()

        return files
    }

    private fun scaffoldKotlinProject(appName: String, inputFiles: Map<String, ByteArray>): Map<String, ByteArray> {
        val files = LinkedHashMap(inputFiles)
        val hasGradleRoot = files.keys.any { it == "settings.gradle.kts" || it == "settings.gradle" }
        val hasAppGradle = files.keys.any { it == "app/build.gradle.kts" || it == "app/build.gradle" }

        if (hasGradleRoot && hasAppGradle) {
            return files
        }

        val detectedPackage = files.entries
            .firstOrNull { it.key.endsWith(".kt") }
            ?.value?.toString(Charsets.UTF_8)
            ?.lines()
            ?.firstOrNull { it.trim().startsWith("package ") }
            ?.trim()
            ?.removePrefix("package ")
            ?.trim()
            ?: "com.mr.generatedapp"

        val bareKtFiles = files.keys.filter { it.endsWith(".kt") && !it.contains("/") }
        val pkgPath = detectedPackage.replace('.', '/')
        for (kt in bareKtFiles) {
            val content = files.remove(kt)!!
            files["app/src/main/java/$pkgPath/$kt"] = content
        }

        val safeLabel = appName.replace("\"", "").ifBlank { "MR Generated App" }

        val usesExtendedIcons = files.entries
            .filter { it.key.endsWith(".kt") }
            .any { it.value.toString(Charsets.UTF_8).contains("androidx.compose.material.icons") }

        val extraIconsDep = if (usesExtendedIcons) {
            """    implementation("androidx.compose.material:material-icons-extended")"""
        } else {
            ""
        }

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
                org.gradle.parallel=true
                org.gradle.caching=true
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
                    implementation("androidx.activity:activity-compose:1.10.1")
                $extraIconsDep
                }
            """.trimIndent().toByteArray()
        }

        val hasIcon = files.keys.any { it.contains("ic_launcher") }
        val iconAttrs = if (hasIcon) {
            """
                android:icon="@mipmap/ic_launcher"
                android:roundIcon="@mipmap/ic_launcher"
            """.trimIndent()
        } else ""

        if (!files.containsKey("app/src/main/AndroidManifest.xml")) {
            files["app/src/main/AndroidManifest.xml"] = """
                <?xml version="1.0" encoding="utf-8"?>
                <manifest xmlns:android="http://schemas.android.com/apk/res/android">
                    <uses-permission android:name="android.permission.INTERNET" />
                    <application
                        android:label="$safeLabel"
                        $iconAttrs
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
