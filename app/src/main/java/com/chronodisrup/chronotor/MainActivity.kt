package com.chronodisrup.chronotor

import android.app.Activity
import android.content.BroadcastReceiver
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.ServiceConnection
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Bundle
import android.os.IBinder
import android.util.Log
import android.view.Gravity
import android.view.inputmethod.EditorInfo
import android.webkit.WebChromeClient
import android.webkit.WebView
import android.widget.Button
import android.widget.EditText
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import androidx.core.content.ContextCompat
import org.torproject.jni.TorService

class MainActivity : Activity() {
    private lateinit var status: TextView
    private lateinit var detail: TextView
    private lateinit var address: EditText
    private lateinit var browser: WebView
    private lateinit var connectCard: LinearLayout
    private var torService: TorService? = null
    private var socksPort = -1
    private var bound = false
    private var torReady = false

    private val receiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            when (intent.action) {
                TorService.ACTION_ERROR -> {
                    val reason = intent.getStringExtra(Intent.EXTRA_TEXT) ?: "Tor service reported an unspecified error."
                    Log.e("ChronoTor", "Tor service error: $reason")
                    showFailure("TOR COULD NOT START", reason)
                }
                TorService.ACTION_STATUS -> when (intent.getStringExtra(TorService.EXTRA_STATUS)) {
                    TorService.STATUS_ON -> {
                        val port = torService?.socksPort ?: -1
                        if (port in 1..65535) {
                            socksPort = port
                            torReady = true
                            setStatus("CONNECTED", "A Tor circuit is ready. Requests stay blocked if the proxy fails.", true)
                            browser.webViewClient = TorWebViewClient(port) { message ->
                                runOnUiThread { setStatus("CONNECTION ISSUE", message, false) }
                            }
                            if (browser.url.isNullOrBlank()) loadAddress("https://check.torproject.org/")
                        } else showFailure("TOR PORT UNAVAILABLE", "Tor reported a circuit, but did not expose a valid SOCKS port.")
                    }
                    TorService.STATUS_STARTING -> setStatus("CONNECTING TO TOR", "Building a circuit. Browsing is locked until it is ready.", null)
                    TorService.STATUS_OFF, TorService.STATUS_STOPPING -> {
                        torReady = false
                        socksPort = -1
                        browser.stopLoading()
                        browser.webViewClient = LockedWebViewClient()
                        setStatus("DISCONNECTED", "Browsing is locked until a Tor circuit is available.", false)
                    }
                }
            }
        }
    }

    private val connection = object : ServiceConnection {
        override fun onServiceConnected(name: ComponentName?, binder: IBinder?) {
            torService = (binder as? TorService.LocalBinder)?.service
            setStatus("STARTING TOR", "Waiting for the first circuit…", null)
        }
        override fun onServiceDisconnected(name: ComponentName?) {
            torService = null
            torReady = false
            socksPort = -1
            browser.stopLoading()
            browser.webViewClient = LockedWebViewClient()
            setStatus("SERVICE LOST", "The Tor service disconnected. Browsing is locked.", false)
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.statusBarColor = Color.rgb(8, 12, 20)
        window.navigationBarColor = Color.rgb(8, 12, 20)
        window.decorView.systemUiVisibility = 0

        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(20), dp(14), dp(20), dp(12))
            setBackgroundColor(Color.rgb(8, 12, 20))
        }

        val top = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        val logo = ImageView(this).apply {
            setImageResource(R.drawable.ic_chrono_mark)
            contentDescription = "Chrono Tor"
        }
        top.addView(logo, LinearLayout.LayoutParams(dp(46), dp(46)))
        val titleStack = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(12), 0, 0, 0)
        }
        titleStack.addView(label("CHRONO TOR", 21f, Color.WHITE, true))
        titleStack.addView(label("PRIVATE BROWSING", 10f, Color.rgb(115, 190, 195), true))
        top.addView(titleStack, LinearLayout.LayoutParams(0, -2, 1f))
        top.addView(label("v0.1", 11f, Color.rgb(133, 148, 165), true))
        root.addView(top)
        root.addView(space(18))

        connectCard = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(16), dp(15), dp(16), dp(15))
            background = rounded(Color.rgb(17, 29, 42), dp(18), Color.rgb(39, 65, 78), dp(1))
        }
        val statusRow = LinearLayout(this).apply { gravity = Gravity.CENTER_VERTICAL }
        val dot = TextView(this).apply {
            text = "●"
            textSize = 13f
            setTextColor(Color.rgb(245, 184, 82))
        }
        statusRow.addView(dot)
        status = TextView(this).apply {
            text = "CONNECTING TO TOR"
            textSize = 13f
            typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
            letterSpacing = .06f
            setTextColor(Color.rgb(245, 184, 82))
            setPadding(dp(9), 0, 0, 0)
        }
        statusRow.addView(status)
        connectCard.addView(statusRow)
        detail = label("Building a circuit. Browsing is locked until it is ready.", 12f, Color.rgb(165, 180, 194), false)
        detail.setPadding(0, dp(8), 0, 0)
        connectCard.addView(detail)
        root.addView(connectCard)
        root.addView(space(18))

        root.addView(label("YOUR DESTINATION", 10f, Color.rgb(130, 153, 170), true))
        root.addView(space(8))
        val addressRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            background = rounded(Color.rgb(18, 26, 38), dp(14), Color.rgb(43, 60, 76), dp(1))
            setPadding(dp(12), dp(3), dp(5), dp(3))
        }
        address = EditText(this).apply {
            hint = "Enter a website or .onion address"
            setSingleLine(true)
            textSize = 14f
            setTextColor(Color.WHITE)
            setHintTextColor(Color.rgb(112, 130, 148))
            setBackgroundColor(Color.TRANSPARENT)
            imeOptions = EditorInfo.IME_ACTION_GO
            inputType = android.text.InputType.TYPE_CLASS_TEXT or android.text.InputType.TYPE_TEXT_VARIATION_URI
            setPadding(dp(4), 0, dp(4), 0)
        }
        val go = Button(this).apply {
            text = "GO"
            textSize = 12f
            typeface = Typeface.create("sans-serif-medium", Typeface.BOLD)
            setTextColor(Color.rgb(6, 18, 25))
            background = rounded(Color.rgb(91, 220, 202), dp(11))
            isAllCaps = false
            setPadding(dp(18), 0, dp(18), 0)
            setOnClickListener { navigate() }
        }
        addressRow.addView(address, LinearLayout.LayoutParams(0, dp(48), 1f))
        addressRow.addView(go, LinearLayout.LayoutParams(-2, dp(42)))
        root.addView(addressRow)
        address.setOnEditorActionListener { _, action, _ ->
            if (action == EditorInfo.IME_ACTION_GO) { navigate(); true } else false
        }
        root.addView(space(14))

        val actions = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        val reload = actionButton("↻", "Reload") { if (torReady) browser.reload() else toast("Tor is not connected yet.") }
        val home = actionButton("⌂", "Tor check") { if (torReady) loadAddress("https://check.torproject.org/") else toast("Waiting for Tor.") }
        val stop = actionButton("×", "Stop") { browser.stopLoading(); setStatus(if (torReady) "CONNECTED" else "DISCONNECTED", "Loading stopped.", torReady) }
        actions.addView(reload, LinearLayout.LayoutParams(0, dp(56), 1f))
        actions.addView(home, LinearLayout.LayoutParams(0, dp(56), 1f))
        actions.addView(stop, LinearLayout.LayoutParams(0, dp(56), 1f))
        root.addView(actions)
        root.addView(space(10))

        browser = WebView(this).apply {
            setBackgroundColor(Color.rgb(10, 16, 25))
            settings.javaScriptEnabled = true
            settings.domStorageEnabled = true
            settings.allowFileAccess = false
            settings.allowContentAccess = false
            settings.setSupportMultipleWindows(false)
            settings.javaScriptCanOpenWindowsAutomatically = false
            settings.mixedContentMode = android.webkit.WebSettings.MIXED_CONTENT_NEVER_ALLOW
            webChromeClient = WebChromeClient()
            webViewClient = LockedWebViewClient()
        }
        root.addView(browser, LinearLayout.LayoutParams(-1, 0, 1f))
        setContentView(root)

        val filter = IntentFilter().apply {
            addAction(TorService.ACTION_STATUS)
            addAction(TorService.ACTION_ERROR)
        }
        ContextCompat.registerReceiver(this, receiver, filter, ContextCompat.RECEIVER_NOT_EXPORTED)
        bound = bindService(Intent(this, TorService::class.java), connection, Context.BIND_AUTO_CREATE)
        if (!bound) showFailure("SERVICE UNAVAILABLE", "Android could not bind the embedded Tor service.")
    }

    private fun actionButton(symbol: String, caption: String, click: () -> Unit): LinearLayout =
        LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            setOnClickListener { click() }
            addView(label(symbol, 22f, Color.rgb(104, 224, 207), true))
            addView(label(caption, 10f, Color.rgb(155, 171, 187), false))
        }

    private fun navigate() {
        if (!torReady || socksPort !in 1..65535) {
            toast("Tor is not ready. Browsing remains locked.")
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
            toast("Enter a valid HTTP, HTTPS or .onion address.")
            return
        }
        address.setText(normalized)
        setStatus("ROUTING THROUGH TOR", "Opening destination through the local Tor SOCKS proxy…", true)
        browser.loadUrl(normalized)
    }

    private fun setStatus(title: String, message: String, connected: Boolean?) {
        status.text = title
        val color = when (connected) {
            true -> Color.rgb(91, 220, 202)
            false -> Color.rgb(255, 135, 125)
            null -> Color.rgb(245, 184, 82)
        }
        status.setTextColor(color)
        detail.text = message
        connectCard.background = rounded(Color.rgb(17, 29, 42), dp(18), Color.rgb(39, 65, 78), dp(1))
    }

    private fun showFailure(title: String, message: String) {
        torReady = false
        socksPort = -1
        setStatus(title, message, false)
        toast(message)
    }

    private fun label(value: String, size: Float, color: Int, medium: Boolean): TextView =
        TextView(this).apply {
            text = value
            textSize = size
            setTextColor(color)
            typeface = Typeface.create("sans-serif" + if (medium) "-medium" else "", Typeface.NORMAL)
        }

    private fun space(height: Int) = TextView(this).apply { this.height = dp(height) }

    private fun rounded(color: Int, radius: Int, strokeColor: Int? = null, strokeWidth: Int = 0) =
        GradientDrawable().apply {
            setColor(color)
            cornerRadius = radius.toFloat()
            if (strokeColor != null) setStroke(strokeWidth, strokeColor)
        }

    private fun dp(value: Int) = (value * resources.displayMetrics.density).toInt()
    private fun toast(message: String) = Toast.makeText(this, message, Toast.LENGTH_LONG).show()

    override fun onDestroy() {
        if (bound) unbindService(connection)
        try { unregisterReceiver(receiver) } catch (_: IllegalArgumentException) { }
        browser.stopLoading()
        browser.destroy()
        super.onDestroy()
    }
}
