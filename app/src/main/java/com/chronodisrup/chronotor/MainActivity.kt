package com.chronodisrup.chronotor

import android.app.Activity
import android.content.BroadcastReceiver
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.ServiceConnection
import android.graphics.Color
import android.os.Bundle
import android.os.IBinder
import android.view.inputmethod.EditorInfo
import android.webkit.WebChromeClient
import android.webkit.WebView
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import androidx.core.content.ContextCompat
import org.torproject.jni.TorService

class MainActivity : Activity() {
    private lateinit var status: TextView
    private lateinit var address: EditText
    private lateinit var browser: WebView
    private var torService: TorService? = null
    private var socksPort = -1
    private var bound = false
    private var torReady = false

    private val receiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            if (intent.action != TorService.ACTION_STATUS) return
            when (intent.getStringExtra(TorService.EXTRA_STATUS)) {
                TorService.STATUS_ON -> {
                    val port = torService?.socksPort ?: -1
                    if (port in 1..65535) {
                        socksPort = port
                        torReady = true
                        status.text = "TOR CONNECTED · SOCKS 127.0.0.1:$port"
                        status.setTextColor(Color.rgb(115, 220, 170))
                        browser.webViewClient = TorWebViewClient(port) { message ->
                            runOnUiThread { status.text = message }
                        }
                        loadAddress("https://check.torproject.org/")
                    } else showFailure("Tor reported ON, but no valid SOCKS port was exposed.")
                }
                TorService.STATUS_STARTING -> {
                    status.text = "CONNECTING TO TOR · WAITING FOR FIRST CIRCUIT"
                    status.setTextColor(Color.rgb(255, 190, 90))
                }
                TorService.STATUS_OFF, TorService.STATUS_STOPPING -> {
                    torReady = false
                    socksPort = -1
                    status.text = "TOR DISCONNECTED · BROWSING LOCKED"
                    status.setTextColor(Color.rgb(255, 110, 110))
                    browser.stopLoading()
                    browser.webViewClient = LockedWebViewClient()
                }
            }
        }
    }

    private val connection = object : ServiceConnection {
        override fun onServiceConnected(name: ComponentName?, binder: IBinder?) {
            torService = (binder as? TorService.LocalBinder)?.service
            status.text = "TOR SERVICE STARTED · WAITING FOR CIRCUIT"
        }
        override fun onServiceDisconnected(name: ComponentName?) {
            torService = null
            torReady = false
            socksPort = -1
            browser.stopLoading()
            browser.webViewClient = LockedWebViewClient()
            status.text = "TOR SERVICE LOST · BROWSING LOCKED"
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.statusBarColor = Color.rgb(8, 7, 13)
        window.navigationBarColor = Color.rgb(8, 7, 13)

        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(Color.rgb(8, 7, 13))
            setPadding(16, 14, 16, 8)
        }
        val brand = TextView(this).apply {
            text = "CHRONO TOR"
            textSize = 23f
            setTextColor(Color.WHITE)
            setPadding(2, 4, 2, 10)
        }
        status = TextView(this).apply {
            text = "TOR STARTING · BROWSING LOCKED"
            textSize = 11f
            setTextColor(Color.rgb(255, 190, 90))
            setPadding(2, 4, 2, 12)
        }
        val bar = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        address = EditText(this).apply {
            hint = "https:// or .onion address"
            setSingleLine(true)
            textSize = 14f
            setTextColor(Color.WHITE)
            setHintTextColor(Color.LTGRAY)
            setBackgroundColor(Color.rgb(28, 24, 38))
            imeOptions = EditorInfo.IME_ACTION_GO
            setPadding(12, 4, 12, 4)
        }
        val go = Button(this).apply {
            text = "GO"
            setOnClickListener { navigate() }
        }
        bar.addView(address, LinearLayout.LayoutParams(0, 52, 1f))
        bar.addView(go, LinearLayout.LayoutParams(-2, 52))
        browser = WebView(this).apply {
            setBackgroundColor(Color.rgb(8, 7, 13))
            settings.javaScriptEnabled = false
            settings.domStorageEnabled = false
            settings.allowFileAccess = false
            settings.allowContentAccess = false
            settings.setSupportMultipleWindows(false)
            webChromeClient = WebChromeClient()
            webViewClient = LockedWebViewClient()
        }
        address.setOnEditorActionListener { _, action, _ ->
            if (action == EditorInfo.IME_ACTION_GO) { navigate(); true } else false
        }
        root.addView(brand)
        root.addView(status)
        root.addView(bar)
        root.addView(browser, LinearLayout.LayoutParams(-1, 0, 1f))
        setContentView(root)

        ContextCompat.registerReceiver(this, receiver, IntentFilter(TorService.ACTION_STATUS), ContextCompat.RECEIVER_NOT_EXPORTED)
        bound = bindService(Intent(this, TorService::class.java), connection, Context.BIND_AUTO_CREATE)
        if (!bound) showFailure("Could not bind the embedded Tor service.")
    }

    private fun navigate() {
        if (!torReady || socksPort !in 1..65535) {
            Toast.makeText(this, "Tor is not ready. Browsing remains locked.", Toast.LENGTH_SHORT).show()
            return
        }
        loadAddress(address.text.toString())
    }

    private fun loadAddress(raw: String) {
        val value = raw.trim()
        if (value.isEmpty()) return
        val normalized = if (value.startsWith("http://", true) || value.startsWith("https://", true)) value else "https://$value"
        val uri = android.net.Uri.parse(normalized)
        if (uri.scheme !in listOf("http", "https") || uri.host.isNullOrBlank()) {
            Toast.makeText(this, "Only HTTP and HTTPS URLs are supported.", Toast.LENGTH_SHORT).show()
            return
        }
        address.setText(normalized)
        browser.loadUrl(normalized)
    }

    private fun showFailure(message: String) {
        torReady = false
        socksPort = -1
        status.text = message
        status.setTextColor(Color.rgb(255, 110, 110))
        Toast.makeText(this, message, Toast.LENGTH_LONG).show()
    }

    override fun onDestroy() {
        if (bound) unbindService(connection)
        try { unregisterReceiver(receiver) } catch (_: IllegalArgumentException) { }
        browser.stopLoading()
        browser.destroy()
        super.onDestroy()
    }
}
