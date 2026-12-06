package com.chronodisrup.chronotor

import android.graphics.Bitmap
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import android.webkit.WebView
import android.webkit.WebViewClient

/**
 * WebView's own network stack is routed through AndroidX WebKit ProxyController.
 * This client observes navigation and requests only; it never reimplements HTTP
 * or returns intercepted responses. That preserves POST bodies, redirects,
 * scripts, stylesheets and other normal browser traffic while the process-wide
 * SOCKS proxy remains installed with no direct fallback rule.
 */
class TorWebViewClient(
    private val onStatus: (String) -> Unit,
    private val onRequest: (String) -> Unit = {}
) : WebViewClient() {

    override fun shouldOverrideUrlLoading(view: WebView?, request: WebResourceRequest?): Boolean {
        val uri = request?.url ?: return true
        return uri.scheme !in listOf("http", "https", "about", "data", "file")
    }

    override fun shouldInterceptRequest(view: WebView?, request: WebResourceRequest?) = run {
        request?.let {
            if (it.url.scheme == "http" || it.url.scheme == "https") {
                onRequest("${it.method} ${it.url}")
            }
        }
        null
    }

    override fun onPageStarted(view: WebView?, url: String?, favicon: Bitmap?) {
        onStatus("Loading page…")
    }

    override fun onPageFinished(view: WebView?, url: String?) {
        onStatus("Page loaded")
    }

    override fun onReceivedError(
        view: WebView?,
        request: WebResourceRequest?,
        error: WebResourceError?
    ) {
        // Subresource failures are common on the web and must not mark the
        // entire browser disconnected. Only report a failed top-level page.
        if (request?.isForMainFrame == true) {
            val description = error?.description?.toString() ?: "Unknown network error"
            onStatus("Page couldn't load: $description")
        }
    }
}
