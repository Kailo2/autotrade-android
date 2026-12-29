package com.autotrade.app

import android.annotation.SuppressLint
import android.content.Intent
import android.graphics.Color
import android.net.Uri
import android.os.Bundle
import android.view.KeyEvent
import android.webkit.JavascriptInterface
import android.webkit.ValueCallback
import android.webkit.WebChromeClient
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import org.json.JSONObject

class MainActivity : AppCompatActivity() {

    private lateinit var webView: WebView
    private var filePathCallback: ValueCallback<Array<Uri>>? = null

    private val fileChooser = registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        val cb = filePathCallback
        filePathCallback = null
        if (cb != null) {
            val data = result.data
            val uris: Array<Uri>? = if (data == null) null else WebChromeClient.FileChooserParams.parseResult(result.resultCode, data)
            cb.onReceiveValue(uris)
        }
    }

    @SuppressLint("SetJavaScriptEnabled")
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setTheme(R.style.Theme_AutoTrade)
        // The native login screen is the entry point; without a session the app UI is not opened.
        if (SessionStore.read(this) == null) {
            startActivity(Intent(this, LoginActivity::class.java))
            finish()
            return
        }
        setContentView(R.layout.activity_main)
        webView = findViewById(R.id.webView)
        setupWebView()
        // Load the bundled app UI directly on the dashboard, never the public website.
        webView.loadUrl("file:///android_asset/www/index.html#/dashboard")
    }

    private fun setupWebView() {
        val settings: WebSettings = webView.settings
        settings.javaScriptEnabled = true
        settings.domStorageEnabled = true
        settings.databaseEnabled = true
        settings.allowFileAccess = true
        settings.allowContentAccess = true
        settings.cacheMode = WebSettings.LOAD_DEFAULT
        settings.mixedContentMode = WebSettings.MIXED_CONTENT_COMPATIBILITY_MODE
        settings.setSupportZoom(false)
        settings.textZoom = 100
        settings.userAgentString = settings.userAgentString + " AutoTradeApp/1.1"

        webView.setBackgroundColor(Color.parseColor("#05070d"))
        webView.overScrollMode = WebView.OVER_SCROLL_NEVER

        webView.addJavascriptInterface(NativeBridge(), "AutoTradeNative")

        webView.webViewClient = object : WebViewClient() {
            override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest): Boolean {
                val url = request.url
                val scheme = url.scheme?.lowercase() ?: ""
                if (scheme == "file") return false
                if (scheme == "http" || scheme == "https") {
                    // External links (maps, WhatsApp, ...) open in the browser; the app UI stays local.
                    try {
                        startActivity(Intent(Intent.ACTION_VIEW, url))
                    } catch (_: Exception) { }
                    return true
                }
                try {
                    startActivity(Intent(Intent.ACTION_VIEW, url))
                } catch (_: Exception) { }
                return true
            }

            override fun onReceivedError(view: WebView, request: WebResourceRequest, error: WebResourceError) {
                super.onReceivedError(view, request, error)
            }
        }

        webView.webChromeClient = object : WebChromeClient() {
            override fun onShowFileChooser(
                webView: WebView,
                filePathCallback: ValueCallback<Array<Uri>>,
                fileChooserParams: WebChromeClient.FileChooserParams
            ): Boolean {
                this@MainActivity.filePathCallback?.onReceiveValue(null)
                this@MainActivity.filePathCallback = filePathCallback
                return try {
                    val intent = Intent(Intent.ACTION_GET_CONTENT).apply {
                        addCategory(Intent.CATEGORY_OPENABLE)
                        type = "image/*"
                    }
                    fileChooser.launch(Intent.createChooser(intent, "انتخاب عکس خودرو"))
                    true
                } catch (e: Exception) {
                    this@MainActivity.filePathCallback = null
                    false
                }
            }
        }
    }

    inner class NativeBridge {
        @JavascriptInterface
        fun request(id: String, method: String, url: String, headersJson: String, body: String) {
            Thread {
                val headers = HashMap<String, String>()
                try {
                    val obj = JSONObject(headersJson)
                    val keys = obj.keys()
                    while (keys.hasNext()) {
                        val k = keys.next()
                        headers[k] = obj.optString(k, "")
                    }
                } catch (_: Exception) { }
                val res = ApiClient.request(method, url, headers, if (body.isEmpty()) null else body)
                val b64 = if (res.status > 0) ApiClient.encodeBase64(res.body) else ""
                val js = "window.__atNativeDone && window.__atNativeDone(${JSONObject.quote(id)}, ${res.status}, ${JSONObject.quote(b64)})"
                runOnUiThread { webView.evaluateJavascript(js, null) }
            }.start()
        }

        /** Session stored by the native login screen (JSON) for the bundled UI. */
        @JavascriptInterface
        fun getSession(): String = SessionStore.read(this@MainActivity) ?: ""

        /** Called by the bundled UI when the dealer logs out: back to the native login screen. */
        @JavascriptInterface
        fun logout() {
            SessionStore.clear(this@MainActivity)
            runOnUiThread {
                startActivity(Intent(this@MainActivity, LoginActivity::class.java))
                finish()
            }
        }

        /** Called when the server rejects the stored token (expired or revoked). */
        @JavascriptInterface
        fun sessionRejected() {
            logout()
        }
    }

    override fun onKeyDown(keyCode: Int, event: KeyEvent?): Boolean {
        if (keyCode == KeyEvent.KEYCODE_BACK && webView.canGoBack()) {
            webView.goBack()
            return true
        }
        return super.onKeyDown(keyCode, event)
    }

    override fun onDestroy() {
        if (::webView.isInitialized) {
            webView.destroy()
        }
        super.onDestroy()
    }
}
