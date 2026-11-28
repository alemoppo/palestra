package com.example.palestra

import android.annotation.SuppressLint
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.webkit.JavascriptInterface
import android.webkit.ValueCallback
import android.webkit.WebChromeClient
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class WebAppInterface(private val context: Context) {
    companion object {
        var pendingExportJson: String? = null
    }

    @JavascriptInterface
    fun loadData(): String? {
        val file = File(context.filesDir, "dati-palestra.json")
        return if (file.exists()) file.readText() else null
    }

    @JavascriptInterface
    fun saveData(json: String): Boolean {
        return try {
            val file = File(context.filesDir, "dati-palestra.json")
            val tmp = File(context.filesDir, "dati-palestra.json.tmp")
            tmp.writeText(json)
            if (!tmp.renameTo(file)) {
                file.writeText(json)
                if (tmp.exists()) tmp.delete()
            }
            true
        } catch (e: Exception) {
            false
        }
    }

    @JavascriptInterface
    fun saveDataCorruptBackup(json: String): Boolean {
        return try {
            val backup = File(context.filesDir, "dati-palestra.json.corrupt")
            backup.writeText(json)
            true
        } catch (e: Exception) {
            false
        }
    }

    @JavascriptInterface
    fun openUrl(url: String) {
        try {
            val uri = Uri.parse(url)
            val scheme = uri.scheme?.lowercase()
            if (scheme != "http" && scheme != "https") return
            val intent = Intent(Intent.ACTION_VIEW, uri).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
        } catch (_: Exception) { }
    }

    @JavascriptInterface
    fun requestExport(json: String): String {
        pendingExportJson = json
        return "in attesa"
    }

    @JavascriptInterface
    fun loadDraft(): String? {
        val file = File(context.filesDir, "draft-palestra.json")
        return if (file.exists()) file.readText() else null
    }

    @JavascriptInterface
    fun saveDraft(json: String): Boolean {
        return try {
            val file = File(context.filesDir, "draft-palestra.json")
            if (json == "null") {
                if (file.exists()) file.delete()
            } else {
                val tmp = File(context.filesDir, "draft-palestra.json.tmp")
                tmp.writeText(json)
                if (!tmp.renameTo(file)) {
                    file.writeText(json)
                    if (tmp.exists()) tmp.delete()
                }
            }
            true
        } catch (e: Exception) {
            false
        }
    }

    @JavascriptInterface
    fun clearDraft(): Boolean {
        return try {
            val file = File(context.filesDir, "draft-palestra.json")
            if (file.exists()) file.delete()
            true
        } catch (e: Exception) {
            false
        }
    }
}

class MainActivity : AppCompatActivity() {
    private var uploadCallback: ValueCallback<Array<Uri>>? = null
    private var exportLauncherReady = false

    private val openDocLauncher = registerForActivityResult(ActivityResultContracts.OpenDocument()) { uri: Uri? ->
        uploadCallback?.onReceiveValue(if (uri != null) arrayOf(uri) else null)
        uploadCallback = null
    }

    private val createDocLauncher = registerForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri: Uri? ->
        if (uri != null) {
            val json = WebAppInterface.pendingExportJson
            if (json != null) {
                try {
                    contentResolver.openOutputStream(uri)?.use { os ->
                        os.write(json.toByteArray())
                    }
                } catch (_: Exception) { }
            }
            WebAppInterface.pendingExportJson = null
        }
    }

    @SuppressLint("SetJavaScriptEnabled")
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)

        val webView = findViewById<WebView>(R.id.webview)
        webView.settings.javaScriptEnabled = true
        webView.settings.domStorageEnabled = false
        webView.settings.allowFileAccess = false
        webView.settings.allowContentAccess = false
        webView.addJavascriptInterface(object : Any() {
            @JavascriptInterface
            fun startDocumentPicker() {
                runOnUiThread {
                    val now = SimpleDateFormat("yyyyMMdd-HHmmss", Locale.ITALY).format(Date())
                    createDocLauncher.launch("palestra-data-$now.json")
                }
            }
        }, "AndroidExport")
        webView.webChromeClient = object : WebChromeClient() {
            override fun onShowFileChooser(
                webView: WebView,
                filePathCallback: ValueCallback<Array<Uri>>,
                fileChooserParams: FileChooserParams
            ): Boolean {
                uploadCallback?.onReceiveValue(null)
                uploadCallback = filePathCallback
                openDocLauncher.launch(arrayOf("*/*"))
                return true
            }
        }
        webView.webViewClient = WebViewClient()
        webView.addJavascriptInterface(WebAppInterface(applicationContext), "Android")
        webView.loadUrl("file:///android_asset/palestra.html")
    }

    @Deprecated("Deprecated in Java")
    override fun onBackPressed() {
        val webView = findViewById<WebView>(R.id.webview)
        if (webView.canGoBack()) webView.goBack() else super.onBackPressed()
    }
}
