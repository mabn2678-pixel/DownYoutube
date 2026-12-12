package com.mohamed.mediaforge.core.adblock

import android.util.Base64
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebView
import androidx.webkit.ServiceWorkerClientCompat
import androidx.webkit.ServiceWorkerControllerCompat
import androidx.webkit.WebViewCompat
import androidx.webkit.WebViewFeature
import java.io.ByteArrayInputStream
import java.net.URLDecoder
import java.util.Locale

/**
 * Connects [AdblockRustEngine] to Android WebView across the 3 critical blocking points:
 * 1. Network interception (`shouldInterceptRequest` + `ServiceWorkerControllerCompat`)
 * 2. Pre-DOM scriptlet + Page Visibility injection (`WebViewCompat.addDocumentStartJavaScript`)
 * 3. Post-DOM cosmetic CSS + MutationObserver injection (`injectCosmeticSelectors`)
 */
object AdblockWebViewBridge {

    private val YOUTUBE_ORIGINS = setOf(
        "https://m.youtube.com",
        "https://www.youtube.com",
        "https://youtube.com",
        "https://music.youtube.com"
    )

    /**
     * Hook 1A: Register ServiceWorker interception so background YouTube/ad SW fetches
     * are also filtered through adblock-rust.
     */
    fun installServiceWorkerInterceptor(
        engine: AdblockRustEngine,
        currentPageUrlProvider: () -> String,
        onBlocked: () -> Unit
    ) {
        if (!WebViewFeature.isFeatureSupported(WebViewFeature.SERVICE_WORKER_BASIC_USAGE) ||
            !WebViewFeature.isFeatureSupported(WebViewFeature.SERVICE_WORKER_SHOULD_INTERCEPT_REQUEST)
        ) {
            return
        }
        runCatching {
            val controller = ServiceWorkerControllerCompat.getInstance()
            controller.setServiceWorkerClient(object : ServiceWorkerClientCompat() {
                override fun shouldInterceptRequest(request: WebResourceRequest): WebResourceResponse? {
                    return interceptRequest(
                        engine = engine,
                        request = request,
                        sourcePageUrl = currentPageUrlProvider(),
                        onBlocked = onBlocked
                    )
                }
            })
        }
    }

    /**
     * Hook 1B: Evaluate any WebResourceRequest via adblock-rust and return either an empty
     * HTTP 204 response or a decoded `redirectDataUrl` substitute response when matched.
     */
    fun interceptRequest(
        engine: AdblockRustEngine,
        request: WebResourceRequest?,
        sourcePageUrl: String,
        onBlocked: () -> Unit
    ): WebResourceResponse? {
        val url = request?.url?.toString() ?: return null
        if (request.isForMainFrame) return null

        val reqType = inferRequestType(url, request.requestHeaders)
        val decision = engine.checkRequest(
            url = url,
            sourceUrl = sourcePageUrl,
            requestType = reqType
        )
        if (!decision.matched) return null

        onBlocked()
        val redirectUrl = decision.redirectDataUrl
        if (!redirectUrl.isNullOrBlank() && redirectUrl.startsWith("data:", ignoreCase = true)) {
            buildDataUrlResponse(redirectUrl)?.let { return it }
        }
        return empty204Response()
    }

    /**
     * Hook 2: Inject document-start YouTube scriptlets (`json-prune`, `set-constant`) and
     * Page Visibility API override BEFORE YouTube's player scripts execute.
     */
    fun attachDocumentStartScripts(
        webView: WebView,
        engine: AdblockRustEngine,
        backgroundPlaybackEnabled: Boolean
    ) {
        if (!WebViewFeature.isFeatureSupported(WebViewFeature.DOCUMENT_START_SCRIPT)) return
        val ytCosmetics = engine.getCosmeticAndScriptlets("https://m.youtube.com")
        val combinedJs = buildString {
            if (ytCosmetics.injectedScript.isNotBlank()) {
                appendLine(ytCosmetics.injectedScript)
            }
            if (backgroundPlaybackEnabled) {
                appendLine(BACKGROUND_PLAYBACK_VISIBILITY_OVERRIDE_JS)
            }
        }
        if (combinedJs.isNotBlank()) {
            runCatching {
                WebViewCompat.addDocumentStartJavaScript(webView, combinedJs, YOUTUBE_ORIGINS)
            }
        }
    }

    /**
     * Hook 3: Inject cosmetic hide_selectors as a `<style>` element plus a MutationObserver
     * on `onPageFinished` to hide dynamic ad slots, promoted cards, and overlays.
     */
    fun injectCosmeticCssAndObserver(
        webView: WebView,
        pageUrl: String,
        engine: AdblockRustEngine,
        backgroundPlaybackEnabled: Boolean
    ) {
        val cosmetics = engine.getCosmeticAndScriptlets(pageUrl)
        val selectors = cosmetics.hideSelectors
        val cssRule = if (selectors.isNotEmpty()) {
            selectors.joinToString(", ") + " { display: none !important; visibility: hidden !important; height: 0 !important; }"
        } else {
            ""
        }

        val escapedCss = cssRule
            .replace("\\", "\\\\")
            .replace("`", "\\`")
            .replace("$", "\\$")

        val js = buildString {
            if (backgroundPlaybackEnabled) {
                appendLine(BACKGROUND_PLAYBACK_VISIBILITY_OVERRIDE_JS)
            }
            if (cosmetics.injectedScript.isNotBlank() &&
                !WebViewFeature.isFeatureSupported(WebViewFeature.DOCUMENT_START_SCRIPT)
            ) {
                appendLine(cosmetics.injectedScript)
            }
            if (escapedCss.isNotBlank()) {
                appendLine(
                    """
                    (function() {
                      const css = `$escapedCss`;
                      function applyCosmetics() {
                        let style = document.getElementById('mf-adblock-cosmetic');
                        if (!style) {
                          style = document.createElement('style');
                          style.id = 'mf-adblock-cosmetic';
                          (document.head || document.documentElement).appendChild(style);
                        }
                        if (style.textContent !== css) {
                          style.textContent = css;
                        }
                        const skipBtn = document.querySelector('.ytp-ad-skip-button, .ytp-ad-skip-button-modern, .ytp-skip-ad-button');
                        if (skipBtn) { try { skipBtn.click(); } catch (_) {} }
                      }
                      applyCosmetics();
                      if (!window.__mfCosmeticObserver) {
                        window.__mfCosmeticObserver = new MutationObserver(function() { applyCosmetics(); });
                        window.__mfCosmeticObserver.observe(document.documentElement, { childList: true, subtree: true });
                      }
                    })();
                    """.trimIndent()
                )
            }
        }

        if (js.isNotBlank()) {
            webView.evaluateJavascript(js, null)
        }
    }

    private fun empty204Response(): WebResourceResponse = WebResourceResponse(
        "text/plain",
        "utf-8",
        204,
        "No Content",
        mapOf("Access-Control-Allow-Origin" to "*"),
        ByteArrayInputStream(ByteArray(0))
    )

    private fun buildDataUrlResponse(dataUrl: String): WebResourceResponse? = runCatching {
        val commaIdx = dataUrl.indexOf(',')
        if (commaIdx <= 5) return null
        val meta = dataUrl.substring(5, commaIdx)
        val payload = dataUrl.substring(commaIdx + 1)
        val isBase64 = meta.endsWith(";base64", ignoreCase = true)
        val mime = meta.substringBefore(';').ifBlank { "text/plain" }
        val bytes = if (isBase64) {
            Base64.decode(payload, Base64.DEFAULT)
        } else {
            URLDecoder.decode(payload, "UTF-8").toByteArray(Charsets.UTF_8)
        }
        WebResourceResponse(
            mime,
            "utf-8",
            200,
            "OK",
            mapOf("Access-Control-Allow-Origin" to "*"),
            ByteArrayInputStream(bytes)
        )
    }.getOrNull()

    private fun inferRequestType(url: String, headers: Map<String, String>?): String {
        val lower = url.lowercase(Locale.US).substringBefore('?')
        val accept = headers?.entries?.firstOrNull { it.key.equals("Accept", true) }?.value.orEmpty().lowercase(Locale.US)
        return when {
            lower.endsWith(".js") || lower.endsWith(".mjs") || accept.contains("javascript") -> "script"
            lower.endsWith(".css") || accept.contains("text/css") -> "stylesheet"
            lower.endsWith(".png") || lower.endsWith(".jpg") || lower.endsWith(".jpeg") ||
                lower.endsWith(".webp") || lower.endsWith(".gif") || lower.endsWith(".svg") ||
                accept.contains("image/") -> "image"
            lower.endsWith(".woff") || lower.endsWith(".woff2") || lower.endsWith(".ttf") -> "font"
            lower.contains("/youtubei/") || lower.contains("/api/") || accept.contains("application/json") -> "xmlhttprequest"
            lower.contains("videoplayback") || lower.endsWith(".mp4") || lower.endsWith(".webm") -> "media"
            else -> "other"
        }
    }

    /**
     * Prevents YouTube mobile web from pausing playback when the screen turns off or the app
     * moves to the background by keeping Page Visibility API permanently visible.
     */
    private val BACKGROUND_PLAYBACK_VISIBILITY_OVERRIDE_JS = """
        (function() {
          if (window.__mfBgPlaybackActive) return;
          window.__mfBgPlaybackActive = true;
          try {
            Object.defineProperty(document, 'hidden', { configurable: true, get: () => false });
            Object.defineProperty(document, 'webkitHidden', { configurable: true, get: () => false });
            Object.defineProperty(document, 'visibilityState', { configurable: true, get: () => 'visible' });
            Object.defineProperty(document, 'webkitVisibilityState', { configurable: true, get: () => 'visible' });
            const stopVis = function(e) { e.stopImmediatePropagation(); };
            document.addEventListener('visibilitychange', stopVis, true);
            window.addEventListener('visibilitychange', stopVis, true);
            window.addEventListener('pagehide', stopVis, true);
          } catch (_) {}
        })();
    """.trimIndent()
}
