package com.mr.apkbuilder.parser

import android.content.Context
import android.net.Uri
import java.io.BufferedReader
import java.io.InputStreamReader
import java.util.zip.ZipInputStream

object ProjectParsers {

    fun parseTxtContent(rawText: String): Map<String, ByteArray> {
        val result = LinkedHashMap<String, ByteArray>()
        var currentFile: String? = null
        val buffer = StringBuilder()

        for (line in rawText.lines()) {
            val trimmed = line.trim()
            if (trimmed.startsWith("=") && trimmed.endsWith("=") && trimmed.length >= 3) {
                val inner = trimmed.substring(1, trimmed.length - 1).trim()
                if (currentFile == null) {
                    if (inner.isNotEmpty() && !inner.lowercase().endsWith(" end")) {
                        currentFile = inner.replace("\\", "/").removePrefix("/").trim()
                        buffer.clear()
                        continue
                    }
                } else {
                    val isEndTag = inner.equals("$currentFile end", ignoreCase = true) ||
                        inner.lowercase().endsWith(" end") ||
                        inner.equals("end", ignoreCase = true)
                    if (isEndTag) {
                        result[currentFile] = buffer.toString().trimEnd('\r', '\n').toByteArray(Charsets.UTF_8)
                        currentFile = null
                        buffer.clear()
                        continue
                    }
                }
            }
            if (currentFile != null) {
                if (buffer.isNotEmpty()) buffer.append("\n")
                buffer.append(line)
            }
        }
        return result
    }

    fun readTxtFromUri(context: Context, uri: Uri): Map<String, ByteArray> {
        val input = context.contentResolver.openInputStream(uri)
            ?: throw IllegalStateException("Cannot open .txt file")
        val text = input.use { BufferedReader(InputStreamReader(it, Charsets.UTF_8)).readText() }
        return parseTxtContent(text)
    }

    fun readHtmlFromUri(context: Context, uri: Uri): Map<String, ByteArray> {
        val input = context.contentResolver.openInputStream(uri)
            ?: throw IllegalStateException("Cannot open .html file")
        val bytes = input.use { it.readBytes() }
        return mapOf("index.html" to bytes)
    }

    fun readZipFromUri(context: Context, uri: Uri): Map<String, ByteArray> {
        val rawEntries = LinkedHashMap<String, ByteArray>()
        val input = context.contentResolver.openInputStream(uri)
            ?: throw IllegalStateException("Cannot open .zip file")

        ZipInputStream(input).use { zis ->
            var entry = zis.nextEntry
            while (entry != null) {
                if (!entry.isDirectory) {
                    val cleanName = entry.name.replace("\\", "/").removePrefix("/")
                    if (!cleanName.contains("..") && !cleanName.startsWith("__MACOSX") && !cleanName.startsWith(".git/")) {
                        rawEntries[cleanName] = zis.readBytes()
                    }
                }
                zis.closeEntry()
                entry = zis.nextEntry
            }
        }

        if (rawEntries.isNotEmpty()) {
            val firstSegments = rawEntries.keys.mapNotNull {
                val idx = it.indexOf('/')
                if (idx > 0) it.substring(0, idx) else null
            }.distinct()
            val allHaveSlash = rawEntries.keys.all { it.contains('/') }
            if (allHaveSlash && firstSegments.size == 1) {
                val prefix = "${firstSegments.first()}/"
                return rawEntries.entries.associate { (k, v) -> k.removePrefix(prefix) to v }
            }
        }
        return rawEntries
    }

    fun sampleTxtTemplate(): String = """
        =app/src/main/java/com/example/hello/MainActivity.kt=
        package com.example.hello

        import android.os.Bundle
        import androidx.activity.ComponentActivity
        import androidx.activity.compose.setContent
        import androidx.compose.foundation.background
        import androidx.compose.foundation.layout.*
        import androidx.compose.foundation.shape.RoundedCornerShape
        import androidx.compose.material3.*
        import androidx.compose.runtime.*
        import androidx.compose.ui.Alignment
        import androidx.compose.ui.Modifier
        import androidx.compose.ui.graphics.Brush
        import androidx.compose.ui.graphics.Color
        import androidx.compose.ui.text.font.FontWeight
        import androidx.compose.ui.unit.dp
        import androidx.compose.ui.unit.sp

        class MainActivity : ComponentActivity() {
            override fun onCreate(savedInstanceState: Bundle?) {
                super.onCreate(savedInstanceState)
                setContent {
                    var count by remember { mutableIntStateOf(0) }
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(Brush.verticalGradient(listOf(Color(0xFFEEF2FF), Color.White))),
                        contentAlignment = Alignment.Center
                    ) {
                        Card(shape = RoundedCornerShape(24.dp)) {
                            Column(
                                modifier = Modifier.padding(28.dp),
                                horizontalAlignment = Alignment.CenterHorizontally
                            ) {
                                Text("Built with MR Apk Builder", fontWeight = FontWeight.Bold, fontSize = 20.sp)
                                Spacer(Modifier.height(12.dp))
                                Text("Tap Count: ${'$'}count", fontSize = 28.sp, color = Color(0xFF4F46E5))
                                Spacer(Modifier.height(16.dp))
                                Button(onClick = { count++ }) {
                                    Text("Tap Me!")
                                }
                            }
                        }
                    }
                }
            }
        }
        = app/src/main/java/com/example/hello/MainActivity.kt end=
    """.trimIndent()

    fun sampleHtmlTemplate(): String = """
        <!DOCTYPE html>
        <html lang="en">
        <head>
          <meta charset="UTF-8" />
          <meta name="viewport" content="width=device-width, initial-scale=1.0" />
          <title>MR Web App</title>
          <style>
            body {
              margin: 0; font-family: system-ui, sans-serif;
              background: linear-gradient(135deg, #EEF2FF, #ECFEFF);
              display: flex; justify-content: center; align-items: center; height: 100vh;
            }
            .card {
              background: #fff; padding: 28px; border-radius: 22px;
              box-shadow: 0 12px 30px rgba(79,70,229,0.12); text-align: center; width: 82%;
            }
            h2 { color: #0F172A; margin-bottom: 8px; }
            p { color: #64748B; font-size: 14px; }
            button {
              margin-top: 14px; background: linear-gradient(90deg, #4F46E5, #06B6D4);
              color: #fff; border: none; padding: 12px 24px; border-radius: 12px;
              font-size: 16px; font-weight: bold; cursor: pointer;
            }
          </style>
        </head>
        <body>
          <div class="card">
            <h2>HTML to APK</h2>
            <p id="msg">Built with MR Apk Builder</p>
            <button onclick="countTap()">Tap Counter: <span id="num">0</span></button>
          </div>
          <script>
            let c = 0;
            function countTap() {
              c++;
              document.getElementById('num').innerText = c;
            }
          </script>
        </body>
        </html>
    """.trimIndent()
}
