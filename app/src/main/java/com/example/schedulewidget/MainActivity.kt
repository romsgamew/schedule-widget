package com.example.schedulewidget

import android.annotation.SuppressLint
import android.content.Intent
import android.os.Bundle
import android.webkit.JavascriptInterface
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.appcompat.app.AppCompatActivity
import java.io.File

class MainActivity : AppCompatActivity() {

    private lateinit var webView: WebView

    @SuppressLint("SetJavaScriptEnabled")
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)

        webView = findViewById(R.id.webView)
        webView.settings.javaScriptEnabled = true
        webView.settings.domStorageEnabled = true
        webView.webViewClient = WebViewClient()

        webView.addJavascriptInterface(object {
            @JavascriptInterface
            fun saveData(json: String) {
                ScheduleStorage.saveRaw(applicationContext, json)
                ScheduleWidgetProvider.updateAll(applicationContext)
            }

            @JavascriptInterface
            fun loadData(): String = ScheduleStorage.loadRaw(applicationContext)

            @JavascriptInterface
            fun setBgPreset(index: Int) {
                ScheduleStorage.setBgPreset(applicationContext, index)
                ScheduleWidgetProvider.updateAll(applicationContext)
            }

            @JavascriptInterface
            fun getBgPreset(): Int {
                val type = ScheduleStorage.getBgType(applicationContext)
                return if (type == "preset") ScheduleStorage.getBgValue(applicationContext).toIntOrNull() ?: 0 else -1
            }

            @JavascriptInterface
            fun pickCustomBg() {
                runOnUiThread {
                    val intent = Intent(Intent.ACTION_OPEN_DOCUMENT)
                    intent.addCategory(Intent.CATEGORY_OPENABLE)
                    intent.type = "image/*"
                    startActivityForResult(intent, REQ_PICK_BG)
                }
            }

            @JavascriptInterface
            fun isCustomBg(): Boolean = ScheduleStorage.getBgType(applicationContext) == "custom"
        }, "Android")

        webView.loadUrl("file:///android_asset/index.html")
        WidgetUpdateReceiver.scheduleNext(applicationContext)
    }

    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (requestCode == REQ_PICK_BG && resultCode == RESULT_OK && data != null) {
            val uri = data.data ?: return
            try {
                contentResolver.openInputStream(uri)?.use { input ->
                    val file = File(filesDir, "widget_bg.png")
                    file.outputStream().use { out -> input.copyTo(out) }
                    ScheduleStorage.setBgCustom(applicationContext, file.absolutePath)
                    ScheduleWidgetProvider.updateAll(applicationContext)
                }
            } catch (_: Exception) {}
        }
    }

    companion object {
        private const val REQ_PICK_BG = 1001
    }
}
