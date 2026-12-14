package com.example.sibengkel2.ui.auth

import android.net.Uri
import android.webkit.JavascriptInterface
import android.webkit.WebSettings
import android.webkit.WebResourceRequest
import android.webkit.WebView
import android.webkit.WebViewClient
import com.example.sibengkel2.R
import org.json.JSONObject

class TurnstileWidget(
    private val webView: WebView,
    private val onTokenChanged: (String?) -> Unit,
    private val onError: (String) -> Unit
) {
    private var widgetHostname: String? = null

    companion object {
        fun isValidHostname(hostname: String?): Boolean {
            if (hostname.isNullOrBlank()) return false
            return Uri.parse("https://$hostname").host.equals(hostname, ignoreCase = true)
        }
    }

    init {
        webView.setBackgroundColor(webView.context.getColor(R.color.secondary_dark))
        webView.isHorizontalScrollBarEnabled = false
        webView.isVerticalScrollBarEnabled = false
        webView.settings.apply {
            javaScriptEnabled = true
            javaScriptCanOpenWindowsAutomatically = false
            domStorageEnabled = true
            allowFileAccess = false
            allowContentAccess = false
            mixedContentMode = WebSettings.MIXED_CONTENT_NEVER_ALLOW
        }
        webView.webViewClient = object : WebViewClient() {
            override fun shouldOverrideUrlLoading(
                view: WebView?,
                request: WebResourceRequest
            ): Boolean {
                if (!request.isForMainFrame) return false
                return request.url.host !in setOf(
                    widgetHostname,
                    "challenges.cloudflare.com",
                    "challenges.cloudflare-cn.com"
                )
            }
        }
        webView.addJavascriptInterface(Bridge(), "TurnstileBridge")
    }

    fun render(siteKey: String, hostname: String) {
        require(isValidHostname(hostname)) {
            "Hostname Cloudflare Turnstile tidak valid."
        }
        widgetHostname = hostname
        val html = """
            <!doctype html>
            <html>
            <head>
              <meta name="viewport" content="width=device-width, initial-scale=1">
              <style>
                html, body { margin: 0; padding: 0; background: transparent; overflow: hidden; }
                #turnstile { min-height: 65px; }
              </style>
              <script src="https://challenges.cloudflare.com/turnstile/v0/api.js?render=explicit" async defer></script>
            </head>
            <body>
              <div id="turnstile"></div>
              <script>
                let attempts = 0;
                function renderTurnstile() {
                  if (window.turnstile) {
                    window.turnstile.render('#turnstile', {
                      sitekey: ${JSONObject.quote(siteKey)},
                      theme: 'dark',
                      callback: function(token) { window.TurnstileBridge.onToken(token); },
                      'expired-callback': function() { window.TurnstileBridge.onToken(''); },
                      'error-callback': function(code) {
                        window.TurnstileBridge.onError(String(code || 'unknown'));
                        return false;
                      }
                    });
                    return;
                  }
                  if (attempts++ < 40) {
                    window.setTimeout(renderTurnstile, 250);
                  } else {
                    window.TurnstileBridge.onError('script-load-timeout');
                  }
                }
                window.addEventListener('load', renderTurnstile);
              </script>
            </body>
            </html>
        """.trimIndent()
        webView.loadDataWithBaseURL(
            "https://$hostname/",
            html,
            "text/html",
            "UTF-8",
            null
        )
    }

    fun reset() {
        onTokenChanged(null)
        webView.evaluateJavascript(
            "if (window.turnstile) { window.turnstile.reset(); }",
            null
        )
    }

    fun destroy() {
        webView.removeJavascriptInterface("TurnstileBridge")
        webView.stopLoading()
        webView.loadUrl("about:blank")
        webView.destroy()
    }

    private inner class Bridge {
        @JavascriptInterface
        fun onToken(token: String) {
            webView.post { onTokenChanged(token.takeIf(String::isNotBlank)) }
        }

        @JavascriptInterface
        fun onError(code: String) {
            webView.post { this@TurnstileWidget.onError(code) }
        }
    }
}
