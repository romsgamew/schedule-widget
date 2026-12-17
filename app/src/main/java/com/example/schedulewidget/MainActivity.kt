package com.example.schedulewidget

import android.annotation.SuppressLint
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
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
                return if (type == "preset")
                    ScheduleStorage.getBgValue(applicationContext).toIntOrNull() ?: 0
                else -1
            }

            @JavascriptInterface
            fun pickCustomBg() {
                runOnUiThread {
                    val intent = Intent(Intent.ACTION_GET_CONTENT)
                    intent.addCategory(Intent.CATEGORY_OPENABLE)
                    intent.type = "image/*"
                    intent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                    startActivityForResult(
                        Intent.createChooser(intent, "Выберите картинку"),
                        REQ_PICK_BG
                    )
                }
            }

            @JavascriptInterface
            fun isCustomBg(): Boolean =
                ScheduleStorage.getBgType(applicationContext) == "custom"
        }, "Android")

        webView.loadUrl("file:///android_asset/index.html")
        WidgetUpdateReceiver.scheduleNext(applicationContext)
    }

    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (requestCode == REQ_PICK_BG && resultCode == RESULT_OK && data != null) {
            val uri: Uri = data.data ?: return
            try {
                // Узнаём размеры без загрузки в память
                val opts = BitmapFactory.Options()
                opts.inJustDecodeBounds = true
                contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, opts) }

                // Уменьшаем до ~800px
                val maxSize = 800
                var scale = 1
                while (opts.outWidth / scale > maxSize || opts.outHeight / scale > maxSize) scale *= 2

                val opts2 = BitmapFactory.Options()
                opts2.inSampleSize = scale
                val bmp: Bitmap? = contentResolver.openInputStream(uri)?.use {
                    BitmapFactory.decodeStream(it, null, opts2)
                }
                if (bmp != null) {
                    val file = File(filesDir, "widget_bg.png")
                    file.outputStream().use { out ->
                        bmp.compress(Bitmap.CompressFormat.PNG, 100, out)
                    }
                    bmp.recycle()

                    ScheduleStorage.setBgCustom(applicationContext, file.absolutePath)
                    ScheduleWidgetProvider.updateAll(applicationContext)

                    webView.post { webView.loadUrl("file:///android_asset/index.html") }
                }
            } catch (e: Exception) {
                e.printStackTrace()
            }
        }
    }

    companion object {
        private const val REQ_PICK_BG = 1001
    }
}
