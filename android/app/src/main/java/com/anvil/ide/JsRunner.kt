package com.anvil.ide

import android.annotation.SuppressLint
import android.content.Context
import android.os.Handler
import android.os.Looper
import android.webkit.JavascriptInterface
import android.webkit.WebView
import android.webkit.WebViewClient

/** Runs a JavaScript file inside a hidden WebView and sends console output to the terminal. */
class JsRunner(private val ctx: Context, private val print: (String) -> Unit) {
    private var web: WebView? = null
    private val main = Handler(Looper.getMainLooper())

    private inner class Bridge {
        @JavascriptInterface fun log(level: String, msg: String) { main.post { print(if (level == "log") msg else "[$level] $msg") } }
        @JavascriptInterface fun done() { main.postDelayed({ finish() }, 300) }
    }

    @SuppressLint("SetJavaScriptEnabled", "JavascriptInterface")
    fun run(code: String) {
        finish()
        val w = WebView(ctx)
        web = w
        w.settings.javaScriptEnabled = true
        w.settings.allowFileAccess = false
        w.addJavascriptInterface(Bridge(), "AnvilBridge")
        w.webViewClient = WebViewClient()
        val safe = code.replace("</script", "<\\/script")
        val html = """<!doctype html><html><body><script>
            (function(){
              function fmt(a){ return Array.prototype.map.call(a,function(x){ try { return typeof x==='string'?x:(x instanceof Error? x.stack||String(x) : JSON.stringify(x)); } catch(e){ return String(x); } }).join(' '); }
              ['log','info','warn','error','debug'].forEach(function(k){ var o=console[k]; console[k]=function(){ AnvilBridge.log(k==='info'||k==='debug'?'log':k, fmt(arguments)); }; });
              window.onerror=function(m,s,l){ AnvilBridge.log('error', m+' (line '+l+')'); };
              window.addEventListener('unhandledrejection',function(e){ AnvilBridge.log('error','Unhandled promise rejection: '+fmt([e.reason])); });
            })();
            </script><script>
            $safe
            </script><script>setTimeout(function(){ AnvilBridge.done(); }, 1500);</script></body></html>"""
        w.loadDataWithBaseURL("https://anvil.local/", html, "text/html", "utf-8", null)
        main.postDelayed({ if (web === w) { print("[stopped after 30 s]"); finish() } }, 30_000)
    }

    fun finish() {
        web?.let { try { it.destroy() } catch (e: Exception) { } }
        web = null
    }
}
