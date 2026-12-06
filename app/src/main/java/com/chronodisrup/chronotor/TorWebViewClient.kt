package com.chronodisrup.chronotor

import android.graphics.Bitmap
import android.util.Log
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebView
import android.webkit.WebViewClient
import java.io.BufferedInputStream
import java.io.ByteArrayInputStream
import java.io.IOException
import java.net.HttpURLConnection
import java.net.InetSocketAddress
import java.net.Proxy
import java.net.URL

/**
 * Intercepts WebView HTTP(S) GET resources and opens them through Tor's loopback
 * SOCKS proxy. Unresolved hostnames are passed to SOCKS for remote DNS.
 * Non-GET requests are blocked because WebView does not expose request bodies
 * through shouldInterceptRequest; they must never be allowed to fall back.
 */
class TorWebViewClient(
    private val socksPort: Int,
    private val onStatus: (String) -> Unit
) : WebViewClient() {
    override fun shouldOverrideUrlLoading(view: WebView?, request: WebResourceRequest?): Boolean {
        val uri = request?.url ?: return true
        return uri.scheme !in listOf("http", "https")
    }

    override fun shouldInterceptRequest(view: WebView?, request: WebResourceRequest?): WebResourceResponse {
        val uri = request?.url
        if (uri == null || uri.scheme !in listOf("http", "https") || socksPort !in 1..65535) {
            return blocked("Blocked: unsupported URL or Tor proxy unavailable.")
        }
        if (!request.method.equals("GET", ignoreCase = true)) {
            return blocked("Blocked: this early browser supports GET requests only.")
        }
        return try {
            val proxy = Proxy(Proxy.Type.SOCKS, InetSocketAddress.createUnresolved("127.0.0.1", socksPort))
            val connection = (URL(uri.toString()).openConnection(proxy) as HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = 25_000
                readTimeout = 35_000
                instanceFollowRedirects = true
                useCaches = false
                request.requestHeaders.forEach { (key, value) ->
                    if (!key.equals("Host", true) && !key.equals("Proxy-Authorization", true)) setRequestProperty(key, value)
                }
            }
            val code = connection.responseCode
            val stream = if (code >= 400) connection.errorStream else connection.inputStream
            val mime = connection.contentType?.substringBefore(";")?.trim()?.takeIf { it.isNotEmpty() } ?: "application/octet-stream"
            val encoding = connection.contentEncoding?.takeIf { it.isNotBlank() } ?: "UTF-8"
            val headers = HashMap<String, String>()
            connection.headerFields.forEach { (key, values) ->
                if (key != null && !values.isNullOrEmpty()) headers[key] = values.joinToString(", ")
            }
            WebResourceResponse(mime, encoding, code, connection.responseMessage ?: "OK", headers, BufferedInputStream(stream ?: ByteArrayInputStream(ByteArray(0))))
        } catch (error: IOException) {
            Log.e("ChronoTor", "Tor-routed request failed for $uri", error)
            val reason = error.message?.takeIf { it.isNotBlank() } ?: "No additional error details"
            onStatus("TOR REQUEST FAILED · REQUEST BLOCKED")
            blocked("Tor route failed: ${error.javaClass.simpleName}: $reason")
        } catch (error: Exception) {
            Log.e("ChronoTor", "Unexpected proxy error for $uri", error)
            val reason = error.message?.takeIf { it.isNotBlank() } ?: "No additional error details"
            onStatus("PROXY ERROR · REQUEST BLOCKED")
            blocked("Request blocked: ${error.javaClass.simpleName}: $reason")
        }
    }

    private fun blocked(message: String) = WebResourceResponse(
        "text/plain", "UTF-8", 502, "Tor route unavailable",
        mapOf("Cache-Control" to "no-store"),
        ByteArrayInputStream(message.toByteArray(Charsets.UTF_8))
    )

    override fun onPageStarted(view: WebView?, url: String?, favicon: Bitmap?) {
        onStatus("LOADING THROUGH TOR")
    }

    override fun onPageFinished(view: WebView?, url: String?) {
        onStatus("PAGE LOADED · CHECK ROUTE BEFORE TRUSTING")
    }
}

class LockedWebViewClient : WebViewClient() {
    override fun shouldInterceptRequest(view: WebView?, request: WebResourceRequest?): WebResourceResponse =
        WebResourceResponse("text/plain", "UTF-8", 503, "Tor not ready", emptyMap(), ByteArrayInputStream("Browsing is locked until Tor is connected.".toByteArray()))
    override fun shouldOverrideUrlLoading(view: WebView?, request: WebResourceRequest?) = true
}
