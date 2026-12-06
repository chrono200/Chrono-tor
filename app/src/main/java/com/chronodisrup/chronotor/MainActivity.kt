package com.chronodisrup.chronotor

import android.app.Activity
import android.app.AlertDialog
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
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.view.inputmethod.EditorInfo
import android.webkit.ConsoleMessage
import android.webkit.CookieManager
import android.webkit.WebChromeClient
import android.webkit.WebSettings
import android.webkit.WebView
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.PopupMenu
import android.widget.ProgressBar
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import androidx.core.content.ContextCompat
import androidx.webkit.ProxyConfig
import androidx.webkit.ProxyController
import androidx.webkit.WebViewFeature
import org.torproject.jni.TorService
import java.net.URLEncoder

private const val BG = 0xFF08111D.toInt()
private const val SURFACE = 0xFF111E2C.toInt()
private const val SURFACE_2 = 0xFF192A3B.toInt()
private const val ACCENT = 0xFF55DCC8.toInt()
private const val MUTED = 0xFF9BAFC0.toInt()
private const val TEXT = 0xFFF2F6F9.toInt()

private data class BrowserTab(
    val view: WebView,
    val console: MutableList<String> = mutableListOf(),
    val requests: MutableList<String> = mutableListOf(),
    var title: String = "New tab",
    var url: String = ""
)

class MainActivity : Activity() {
    private lateinit var address: EditText
    private lateinit var status: TextView
    private lateinit var progress: ProgressBar
    private lateinit var webHost: FrameLayout
    private lateinit var tabCount: TextView
    private val tabs = mutableListOf<BrowserTab>()
    private val bookmarks = linkedSetOf<String>()
    private val history = mutableListOf<String>()
    private var currentTab = 0
    private var torService: TorService? = null
    private var socksPort = -1
    private var bound = false
    private var torReady = false
    private var desktopMode = false

    private val activeTab: BrowserTab?
        get() = tabs.getOrNull(currentTab)

    private val receiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            when (intent.action) {
                TorService.ACTION_ERROR -> {
                    val reason = intent.getStringExtra(Intent.EXTRA_TEXT) ?: "Tor service failed to start."
                    setStatus("Tor startup failed · $reason", false)
                }
                TorService.ACTION_STATUS -> when (intent.getStringExtra(TorService.EXTRA_STATUS)) {
                    TorService.STATUS_ON -> activateTorProxy()
                    TorService.STATUS_STARTING -> setStatus("Connecting to the Tor network…", null)
                    TorService.STATUS_OFF, TorService.STATUS_STOPPING -> {
                        torReady = false
                        socksPort = -1
                        activeTab?.view?.stopLoading()
                        setStatus("Tor disconnected · browsing locked", false)
                    }
                }
            }
        }
    }

    private val connection = object : ServiceConnection {
        override fun onServiceConnected(name: ComponentName?, binder: IBinder?) {
            torService = (binder as? TorService.LocalBinder)?.service
            val port = torService?.socksPort ?: -1
            if (port in 1..65535) activateTorProxy()
            else setStatus("Starting Tor · waiting for a circuit…", null)
        }

        override fun onServiceDisconnected(name: ComponentName?) {
            torService = null
            torReady = false
            socksPort = -1
            setStatus("Tor service stopped · browsing locked", false)
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.statusBarColor = BG
        window.navigationBarColor = BG
        window.decorView.systemUiVisibility = 0
        buildInterface()
        val filter = IntentFilter().apply {
            addAction(TorService.ACTION_STATUS)
            addAction(TorService.ACTION_ERROR)
        }
        ContextCompat.registerReceiver(this, receiver, filter, ContextCompat.RECEIVER_NOT_EXPORTED)
        bound = bindService(Intent(this, TorService::class.java), connection, Context.BIND_AUTO_CREATE)
        if (!bound) setStatus("Could not bind Tor service", false)
    }

    private fun buildInterface() {
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(BG)
            setPadding(dp(12), dp(8), dp(12), dp(6))
        }

        val brandRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        val mark = ImageView(this).apply {
            setImageResource(R.drawable.ic_chrono_mark)
            contentDescription = "Chrono Tor"
        }
        brandRow.addView(mark, LinearLayout.LayoutParams(dp(34), dp(34)))
        val brand = column().apply {
            setPadding(dp(9), 0, 0, 0)
            addView(text("CHRONO", 13f, TEXT, true))
            addView(text("TOR BROWSER", 9f, MUTED, true))
        }
        brandRow.addView(brand, LinearLayout.LayoutParams(0, -2, 1f))
        status = text("Starting private network…", 10f, MUTED, false)
        brandRow.addView(status)
        root.addView(brandRow)
        root.addView(space(10))

        val addressRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            background = rounded(SURFACE_2, dp(18), 0xFF2A4054.toInt(), dp(1))
            setPadding(dp(12), 0, dp(5), 0)
        }
        addressRow.addView(text("⌕", 22f, ACCENT, true))
        address = EditText(this).apply {
            hint = "Search or enter address"
            setSingleLine(true)
            textSize = 14f
            setTextColor(TEXT)
            setHintTextColor(MUTED)
            setBackgroundColor(Color.TRANSPARENT)
            imeOptions = EditorInfo.IME_ACTION_GO
            inputType = android.text.InputType.TYPE_CLASS_TEXT or android.text.InputType.TYPE_TEXT_VARIATION_URI
            setPadding(dp(9), 0, dp(5), 0)
            setOnEditorActionListener { _, action, _ ->
                if (action == EditorInfo.IME_ACTION_GO) { navigate(address.text.toString()); true } else false
            }
        }
        addressRow.addView(address, LinearLayout.LayoutParams(0, dp(48), 1f))
        val tabsButton = text("1", 13f, TEXT, true).apply {
            gravity = Gravity.CENTER
            background = rounded(BG, dp(9), 0xFF3B5368.toInt(), dp(1))
            setOnClickListener { showTabs() }
        }
        tabCount = tabsButton
        addressRow.addView(tabsButton, LinearLayout.LayoutParams(dp(34), dp(34)))
        val menuButton = text("⋮", 23f, TEXT, true).apply {
            gravity = Gravity.CENTER
            setPadding(dp(9), 0, dp(3), 0)
            setOnClickListener { showMenu(it) }
        }
        addressRow.addView(menuButton)
        root.addView(addressRow)
        root.addView(space(3))

        progress = ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal).apply {
            max = 100
            progress = 0
            progressTintList = android.content.res.ColorStateList.valueOf(ACCENT)
            progressBackgroundTintList = android.content.res.ColorStateList.valueOf(BG)
        }
        root.addView(progress, LinearLayout.LayoutParams(-1, dp(2)))

        webHost = FrameLayout(this).apply { setBackgroundColor(BG) }
        root.addView(webHost, LinearLayout.LayoutParams(-1, 0, 1f))

        val bottom = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
            background = rounded(SURFACE, dp(18))
            setPadding(dp(4), dp(5), dp(4), dp(5))
        }
        bottom.addView(navButton("‹", "Back") { activeTab?.view?.let { if (it.canGoBack()) it.goBack() } }, weight())
        bottom.addView(navButton("›", "Forward") { activeTab?.view?.let { if (it.canGoForward()) it.goForward() } }, weight())
        bottom.addView(navButton("⌂", "Home") { showHome() }, weight())
        bottom.addView(navButton("＋", "New tab") { addTab(true) }, weight())
        bottom.addView(navButton("▣", "Tabs") { showTabs() }, weight())
        root.addView(space(6))
        root.addView(bottom)
        setContentView(root)
        addTab(true)
    }

    private fun activateTorProxy() {
        val port = torService?.socksPort ?: -1
        if (port !in 1..65535) {
            setStatus("Tor circuit reported, but SOCKS port is unavailable", false)
            return
        }
        if (!WebViewFeature.isFeatureSupported(WebViewFeature.PROXY_OVERRIDE)) {
            setStatus("This Android WebView does not support enforced proxy mode", false)
            return
        }
        socksPort = port
        setStatus("Applying Tor-only browser route…", null)
        val config = ProxyConfig.Builder()
            .addProxyRule("socks://127.0.0.1:$port")
            .build()
        try {
            ProxyController.getInstance().setProxyOverride(
                config,
                ContextCompat.getMainExecutor(this),
                Runnable {
                    torReady = true
                    setStatus("Tor proxy active · direct fallback disabled", true)
                    if (activeTab?.url.isNullOrBlank()) showHome()
                }
            )
        } catch (error: Exception) {
            torReady = false
            setStatus("Could not enforce Tor proxy · ${error.javaClass.simpleName}", false)
        }
    }

    private fun addTab(loadStart: Boolean) {
        val tab = BrowserTab(WebView(this))
        val web = tab.view
        web.setBackgroundColor(Color.WHITE)
        web.settings.apply {
            javaScriptEnabled = true
            domStorageEnabled = true
            allowFileAccess = false
            allowContentAccess = false
            mixedContentMode = WebSettings.MIXED_CONTENT_NEVER_ALLOW
            javaScriptCanOpenWindowsAutomatically = false
            setSupportMultipleWindows(false)
            if (android.os.Build.VERSION.SDK_INT >= 26) safeBrowsingEnabled = true
            loadsImagesAutomatically = true
            builtInZoomControls = true
            displayZoomControls = false
            if (desktopMode) userAgentString = WebSettings.getDefaultUserAgent(this@MainActivity)
        }
        web.webViewClient = TorWebViewClient(
            onStatus = { message ->
                runOnUiThread {
                    if (activeTab === tab && !message.startsWith("Page loaded")) {
                        setStatus(message, if (message.startsWith("Page couldn't")) false else null)
                    } else if (activeTab === tab && message == "Page loaded") {
                        setStatus("Tor route active", true)
                        tab.url = web.url ?: tab.url
                        tab.title = web.title ?: tab.title
                        address.setText(tab.url)
                        if (tab.url.startsWith("http")) history.add(tab.url)
                    }
                }
            },
            onRequest = { request ->
                synchronized(tab.requests) {
                    tab.requests.add(request)
                    if (tab.requests.size > 250) tab.requests.removeAt(0)
                }
            }
        )
        web.webChromeClient = object : WebChromeClient() {
            override fun onConsoleMessage(message: ConsoleMessage): Boolean {
                synchronized(tab.console) {
                    tab.console.add("${message.messageLevel()}: ${message.message()} (${message.sourceId()}:${message.lineNumber()})")
                    if (tab.console.size > 250) tab.console.removeAt(0)
                }
                return true
            }

            override fun onReceivedTitle(view: WebView?, title: String?) {
                if (!title.isNullOrBlank()) tab.title = title
            }

            override fun onProgressChanged(view: WebView?, newProgress: Int) {
                if (activeTab === tab) progress.progress = newProgress
            }
        }
        web.setDownloadListener { _, _, _, _, _ ->
            toast("Downloads are being held until the Tor-routed download manager is ready. No direct download was started.")
        }
        tabs.add(tab)
        currentTab = tabs.lastIndex
        showCurrentTab()
        if (loadStart) showHome()
    }

    private fun showCurrentTab() {
        webHost.removeAllViews()
        val tab = activeTab ?: return
        (tab.view.parent as? ViewGroup)?.removeView(tab.view)
        webHost.addView(tab.view, FrameLayout.LayoutParams(-1, -1))
        address.setText(tab.url)
        tabCount.text = tabs.size.toString()
    }

    private fun showHome() {
        val tab = activeTab ?: return
        tab.url = ""
        address.setText("")
        tab.view.loadDataWithBaseURL(
            "https://chrono.local/",
            homeHtml(),
            "text/html",
            "UTF-8",
            null
        )
        setStatus(if (torReady) "Tor ready · start browsing" else "Waiting for Tor before browsing", if (torReady) true else null)
    }

    private fun homeHtml() = """
        <!doctype html><html><head><meta name="viewport" content="width=device-width,initial-scale=1">
        <style>
        *{box-sizing:border-box}body{margin:0;padding:28px 22px;background:#08111d;color:#f2f6f9;font:16px system-ui}
        .mark{width:70px;height:70px;border-radius:24px;background:#122c39;display:grid;place-items:center;color:#55dcc8;font-size:34px;margin:32px auto 18px}
        h1{text-align:center;font-size:25px;letter-spacing:2px;margin:0}.sub{text-align:center;color:#91a9bb;font-size:12px;margin:8px 0 30px}
        .search{border:1px solid #34495d;background:#192a3b;padding:16px;border-radius:17px;color:#91a9bb;text-align:center;margin-bottom:26px}
        h3{font-size:11px;letter-spacing:1.4px;color:#7f9aac;margin:26px 0 12px}
        .grid{display:grid;grid-template-columns:repeat(2,1fr);gap:12px}
        a{color:#f2f6f9;text-decoration:none;background:#111e2c;border:1px solid #25394c;border-radius:15px;padding:17px;display:block}
        small{display:block;color:#91a9bb;margin-top:6px;font-size:11px}
        .note{margin-top:30px;padding:14px;border-radius:14px;background:#102b31;color:#8fd9ce;font-size:12px;line-height:1.6}
        </style></head><body><div class="mark">◉</div><h1>CHRONO TOR</h1>
        <div class="sub">A different way to explore the web.</div>
        <div class="search">Search or enter a website in the address bar above</div>
        <h3>QUICK ACCESS</h3><div class="grid">
        <a href="https://check.torproject.org/">Tor Check<small>Verify your Tor connection</small></a>
        <a href="https://ahmia.fi/">Ahmia<small>Onion search engine</small></a>
        <a href="https://duckduckgo.com/">DuckDuckGo<small>Private web search</small></a>
        <a href="https://www.torproject.org/">Tor Project<small>Privacy resources</small></a>
        </div><div class="note">Your browser stays locked until its Tor SOCKS proxy is active. If Tor routing fails, Chrono blocks the request rather than silently switching to a direct connection.</div>
        </body></html>
    """.trimIndent()

    private fun navigate(raw: String) {
        val value = raw.trim()
        if (value.isEmpty()) return
        if (!torReady || socksPort !in 1..65535) {
            toast("Tor is not ready. Chrono will not connect directly.")
            return
        }
        val looksLikeUrl = value.contains(".") && !value.contains(" ") || value.endsWith(".onion")
        val target = when {
            value.startsWith("http://", true) || value.startsWith("https://", true) -> value
            looksLikeUrl -> "https://$value"
            else -> "https://duckduckgo.com/?q=" + URLEncoder.encode(value, "UTF-8")
        }
        val uri = android.net.Uri.parse(target)
        if (uri.scheme !in listOf("http", "https") || uri.host.isNullOrBlank()) {
            toast("That address isn't valid.")
            return
        }
        activeTab?.let {
            it.url = target
            address.setText(target)
            it.view.loadUrl(target)
        }
    }

    private fun showMenu(anchor: View) {
        PopupMenu(this, anchor).apply {
            menu.add("New tab").setOnMenuItemClickListener { addTab(true); true }
            menu.add("Bookmarks").setOnMenuItemClickListener { showSavedList("Bookmarks", bookmarks.toList()); true }
            menu.add("Add bookmark").setOnMenuItemClickListener {
                activeTab?.url?.takeIf { it.startsWith("http") }?.let { bookmarks.add(it); toast("Bookmark saved") }
                true
            }
            menu.add("History").setOnMenuItemClickListener { showSavedList("History", history.asReversed()); true }
            menu.add("Find in page").setOnMenuItemClickListener { findInPage(); true }
            menu.add(if (desktopMode) "Mobile site" else "Desktop site").setOnMenuItemClickListener { toggleDesktop(); true }
            menu.add("Page source").setOnMenuItemClickListener { inspectSource(); true }
            menu.add("Developer tools").setOnMenuItemClickListener { showDeveloperTools(); true }
            menu.add("Settings").setOnMenuItemClickListener { showSettings(); true }
            menu.add("Reload").setOnMenuItemClickListener { activeTab?.view?.reload(); true }
            menu.show()
        }
    }

    private fun showTabs() {
        if (tabs.isEmpty()) return
        val labels = tabs.mapIndexed { index, tab -> "${index + 1}. ${tab.title}" }.toTypedArray()
        AlertDialog.Builder(this)
            .setTitle("Open tabs · ${tabs.size}")
            .setItems(labels) { _, which ->
                currentTab = which
                showCurrentTab()
            }
            .setPositiveButton("New tab") { _, _ -> addTab(true) }
            .setNegativeButton("Close current") { _, _ ->
                if (tabs.size > 1) {
                    tabs.removeAt(currentTab).view.destroy()
                    currentTab = (currentTab - 1).coerceAtLeast(0)
                    showCurrentTab()
                } else showHome()
            }
            .show()
    }

    private fun showSavedList(title: String, items: List<String>) {
        if (items.isEmpty()) {
            AlertDialog.Builder(this).setTitle(title).setMessage("Nothing here yet.").setPositiveButton("OK", null).show()
            return
        }
        AlertDialog.Builder(this).setTitle(title).setItems(items.toTypedArray()) { _, which ->
            navigate(items[which])
        }.setNegativeButton("Close", null).show()
    }

    private fun findInPage() {
        val field = EditText(this).apply { hint = "Find text on this page" }
        AlertDialog.Builder(this).setTitle("Find in page").setView(field)
            .setPositiveButton("Find") { _, _ -> activeTab?.view?.findAllAsync(field.text.toString()) }
            .setNegativeButton("Cancel", null).show()
    }

    private fun toggleDesktop() {
        desktopMode = !desktopMode
        activeTab?.view?.settings?.userAgentString =
            if (desktopMode) WebSettings.getDefaultUserAgent(this).replace("Mobile", "").replace("Android", "X11; Linux x86_64")
            else WebSettings.getDefaultUserAgent(this)
        activeTab?.view?.reload()
        toast(if (desktopMode) "Desktop site enabled" else "Mobile site enabled")
    }

    private fun showDeveloperTools() {
        val tab = activeTab ?: return
        val output = TextView(this).apply {
            textSize = 11f
            typeface = Typeface.MONOSPACE
            setTextColor(TEXT)
            setPadding(dp(14), dp(12), dp(14), dp(12))
            text = buildString {
                append("CHRONO DEVELOPER TOOLS\n")
                append("URL: ${tab.view.url ?: "New tab"}\n")
                append("TITLE: ${tab.title}\n\n")
                append("NETWORK REQUESTS (${tab.requests.size})\n")
                append(tab.requests.takeLast(100).joinToString("\n"))
                append("\n\nJAVASCRIPT CONSOLE (${tab.console.size})\n")
                append(tab.console.takeLast(100).joinToString("\n"))
            }
        }
        val scroll = ScrollView(this).apply {
            addView(output)
            setBackgroundColor(SURFACE)
        }
        val dialog = AlertDialog.Builder(this).setTitle("Developer tools")
            .setView(scroll).setPositiveButton("Inspect DOM", null)
            .setNeutralButton("Refresh", null).setNegativeButton("Close", null).create()
        dialog.setOnShowListener {
            dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener {
                tab.view.evaluateJavascript("(function(){return document.documentElement.outerHTML})()") { value ->
                    showTextPanel("DOM inspector", value ?: "No DOM available")
                }
            }
            dialog.getButton(AlertDialog.BUTTON_NEUTRAL).setOnClickListener {
                output.text = buildString {
                    append("NETWORK REQUESTS\n")
                    append(tab.requests.takeLast(150).joinToString("\n"))
                    append("\n\nCONSOLE\n")
                    append(tab.console.takeLast(150).joinToString("\n"))
                }
            }
        }
        dialog.show()
    }

    private fun inspectSource() {
        activeTab?.view?.evaluateJavascript("(function(){return document.documentElement.outerHTML})()") { value ->
            showTextPanel("Page source", value ?: "No source available")
        }
    }

    private fun showTextPanel(title: String, value: String) {
        val view = TextView(this).apply {
            text = value
            textSize = 11f
            typeface = Typeface.MONOSPACE
            setTextColor(TEXT)
            setPadding(dp(14), dp(12), dp(14), dp(12))
        }
        AlertDialog.Builder(this).setTitle(title)
            .setView(ScrollView(this).apply { addView(view); setBackgroundColor(SURFACE) })
            .setPositiveButton("Close", null).show()
    }

    private fun showSettings() {
        val options = arrayOf(
            "JavaScript: ${if (activeTab?.view?.settings?.javaScriptEnabled == true) "On" else "Off"}",
            "Clear page cache",
            "Clear cookies",
            "Browser information"
        )
        AlertDialog.Builder(this).setTitle("Chrono settings").setItems(options) { _, which ->
            when (which) {
                0 -> activeTab?.view?.settings?.let {
                    it.javaScriptEnabled = !it.javaScriptEnabled
                    showSettings()
                }
                1 -> { activeTab?.view?.clearCache(true); toast("Page cache cleared") }
                2 -> { CookieManager.getInstance().removeAllCookies(null); CookieManager.getInstance().flush(); toast("Cookies cleared") }
                3 -> AlertDialog.Builder(this).setTitle("About Chrono Tor")
                    .setMessage("Chrono Tor is an experimental Tor-routed browser. Its proxy mode is designed to fail closed. It is not yet independently audited or suitable for high-risk anonymity.")
                    .setPositiveButton("OK", null).show()
            }
        }.setNegativeButton("Close", null).show()
    }

    private fun setStatus(message: String, connected: Boolean?) {
        status.text = message
        status.setTextColor(when (connected) {
            true -> ACCENT
            false -> 0xFFFF9B91.toInt()
            null -> 0xFFF1C477.toInt()
        })
    }

    private fun navButton(symbol: String, caption: String, action: () -> Unit) =
        LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            setPadding(0, dp(4), 0, dp(3))
            setOnClickListener { action() }
            addView(text(symbol, 21f, ACCENT, true))
            addView(text(caption, 9f, MUTED, false))
        }

    private fun column() = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
    private fun weight() = LinearLayout.LayoutParams(0, dp(48), 1f)
    private fun text(value: String, size: Float, color: Int, medium: Boolean) =
        TextView(this).apply {
            text = value
            textSize = size
            setTextColor(color)
            typeface = Typeface.create(if (medium) "sans-serif-medium" else "sans-serif", Typeface.NORMAL)
        }
    private fun space(height: Int) = View(this).apply { layoutParams = LinearLayout.LayoutParams(1, dp(height)) }
    private fun rounded(color: Int, radius: Int, stroke: Int? = null, strokeWidth: Int = 0) =
        GradientDrawable().apply {
            setColor(color)
            cornerRadius = radius.toFloat()
            if (stroke != null) setStroke(strokeWidth, stroke)
        }
    private fun dp(value: Int) = (value * resources.displayMetrics.density).toInt()
    private fun toast(message: String) = Toast.makeText(this, message, Toast.LENGTH_LONG).show()

    override fun onBackPressed() {
        val web = activeTab?.view
        if (web?.canGoBack() == true) web.goBack() else showHome()
    }

    override fun onDestroy() {
        if (bound) unbindService(connection)
        try { unregisterReceiver(receiver) } catch (_: IllegalArgumentException) { }
        tabs.forEach { it.view.stopLoading(); it.view.destroy() }
        tabs.clear()
        super.onDestroy()
    }
}
