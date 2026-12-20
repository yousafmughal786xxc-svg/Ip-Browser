package com.globalworkspace.app

import android.app.Activity
import android.app.DownloadManager
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.net.Uri
import android.os.Bundle
import android.os.Environment
import android.view.Gravity
import android.view.KeyEvent
import android.view.inputmethod.EditorInfo
import android.webkit.*
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.HorizontalScrollView
import android.widget.LinearLayout
import android.widget.PopupMenu
import android.widget.ProgressBar
import android.widget.TextView
import androidx.activity.OnBackPressedCallback
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import java.io.ByteArrayInputStream

class BrowserActivity : AppCompatActivity() {
    private class Tab(val web: WebView, val private: Boolean) {
        var title = "New tab"
        var desktop = false
    }

    private val DESKTOP_UA = "Mozilla/5.0 (X11; Linux x86_64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/124.0.0.0 Safari/537.36"
    private lateinit var store: Store
    private val tabs = mutableListOf<Tab>()
    private var cur = 0
    private lateinit var content: FrameLayout
    private lateinit var tabStrip: LinearLayout
    private lateinit var urlBar: EditText
    private lateinit var progress: ProgressBar
    private var fileCb: ValueCallback<Array<Uri>>? = null

    private val fileLauncher = registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { r ->
        val data = if (r.resultCode == Activity.RESULT_OK) WebChromeClient.FileChooserParams.parseResult(r.resultCode, r.data) else null
        fileCb?.onReceiveValue(data); fileCb = null
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        VpnController.init(applicationContext)
        store = Store(this)
        CookieManager.getInstance().setAcceptCookie(true)

        val root = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setBackgroundColor(C.NAVY); fitsSystemWindows = true }
        val bar = row().apply { setPadding(dp(4), dp(4), dp(4), dp(4)) }
        bar.addView(tbtn("◀") { tabs.getOrNull(cur)?.web?.let { if (it.canGoBack()) it.goBack() } })
        bar.addView(tbtn("▶") { tabs.getOrNull(cur)?.web?.let { if (it.canGoForward()) it.goForward() } })
        urlBar = EditText(this).apply {
            setSingleLine(); setTextColor(C.TEXT); setHintTextColor(C.SUB); hint = "Search or enter address"
            background = roundBg(0xFF1E2A52.toInt(), 20)
            setPadding(dp(14), dp(8), dp(14), dp(8)); textSize = 14f
            imeOptions = EditorInfo.IME_ACTION_GO
            inputType = android.text.InputType.TYPE_TEXT_VARIATION_URI or android.text.InputType.TYPE_CLASS_TEXT
            setOnEditorActionListener { _, a, e ->
                if (a == EditorInfo.IME_ACTION_GO || (e != null && e.keyCode == KeyEvent.KEYCODE_ENTER)) { load(text.toString()); true } else false
            }
        }
        bar.addView(urlBar.lp(0, -2, 0, 1f))
        bar.addView(tbtn("⟳") { tabs.getOrNull(cur)?.web?.reload() })
        bar.addView(tbtn("⋮") { showMenu(it) })
        root.addView(bar)

        tabStrip = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        root.addView(HorizontalScrollView(this).apply { isHorizontalScrollBarEnabled = false; addView(tabStrip) })
        progress = ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal).apply { max = 100; visibility = android.view.View.GONE }
        root.addView(progress.lp(-1, dp(3)))
        content = FrameLayout(this)
        root.addView(content.lp(-1, 0, 0, 1f))
        setContentView(root)

        onBackPressedDispatcher.addCallback(this, object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() {
                val t = tabs.getOrNull(cur)
                if (t != null && t.web.canGoBack()) t.web.goBack()
                else if (tabs.size > 1) closeTab(cur)
                else finish()
            }
        })

        newTab(false)
        val start = intent.getStringExtra("url")
        if (start != null) load(start) else load("about:blank")
    }

    private fun tbtn(t: String, f: (android.view.View) -> Unit) = TextView(this).apply {
        text = t; textSize = 18f; setTextColor(C.TEXT); gravity = Gravity.CENTER
        setPadding(dp(10), dp(6), dp(10), dp(6)); setOnClickListener { f(it) }
    }

    // ---------- tabs ----------
    private fun newTab(private: Boolean): Tab {
        val w = WebView(this)
        val t = Tab(w, private)
        w.settings.apply {
            javaScriptEnabled = true; domStorageEnabled = true
            javaScriptCanOpenWindowsAutomatically = true
            mediaPlaybackRequiresUserGesture = false
            builtInZoomControls = true; displayZoomControls = false
            mixedContentMode = WebSettings.MIXED_CONTENT_NEVER_ALLOW
            allowFileAccess = false; allowContentAccess = false
            if (private) cacheMode = WebSettings.LOAD_NO_CACHE
        }
        CookieManager.getInstance().setAcceptThirdPartyCookies(w, true)
        w.webViewClient = object : WebViewClient() {
            override fun shouldOverrideUrlLoading(v: WebView, r: WebResourceRequest): Boolean {
                val u = r.url.toString()
                if (u.startsWith("http://") || u.startsWith("https://")) return false
                if (u.startsWith("mailto:") || u.startsWith("tel:")) {
                    try { startActivity(Intent(Intent.ACTION_VIEW, r.url)) } catch (e: Exception) {}
                }
                return true
            }
            override fun shouldInterceptRequest(v: WebView, r: WebResourceRequest): WebResourceResponse? {
                // Lockdown: nothing loads unless this app's traffic is really inside the VPN tunnel.
                if (store.lockdown && !VpnController.browserProtected() && r.url.scheme?.startsWith("http") == true) {
                    return WebResourceResponse("text/plain", "utf-8", 403, "Blocked", emptyMap(), ByteArrayInputStream(ByteArray(0)))
                }
                return null
            }
            override fun onPageStarted(v: WebView, url: String?, f: Bitmap?) {
                if (tabs.getOrNull(cur)?.web === v) urlBar.setText(url ?: "")
            }
            override fun onPageFinished(v: WebView, url: String?) {
                if (!t.private && url != null && url.startsWith("http")) store.addHistory(v.title ?: "", url)
                if (store.lockdown && !VpnController.browserProtected() && url?.startsWith("http") == true)
                    toast("Lockdown is ON and the VPN is not protecting this browser - page blocked.")
            }
        }
        w.webChromeClient = object : WebChromeClient() {
            override fun onProgressChanged(v: WebView, p: Int) {
                if (tabs.getOrNull(cur)?.web === v) {
                    progress.progress = p
                    progress.visibility = if (p in 1..99) android.view.View.VISIBLE else android.view.View.GONE
                }
            }
            override fun onReceivedTitle(v: WebView, title: String?) { t.title = title ?: "Tab"; renderTabs() }
            override fun onShowFileChooser(v: WebView, cb: ValueCallback<Array<Uri>>, p: FileChooserParams): Boolean {
                fileCb?.onReceiveValue(null); fileCb = cb
                return try { fileLauncher.launch(p.createIntent()); true } catch (e: Exception) { fileCb = null; false }
            }
        }
        w.setDownloadListener { url, ua, cd, mime, _ ->
            if (store.lockdown && !VpnController.browserProtected()) { toast("Download blocked by lockdown"); return@setDownloadListener }
            try {
                val name = URLUtil.guessFileName(url, cd, mime)
                val req = DownloadManager.Request(Uri.parse(url))
                    .addRequestHeader("User-Agent", ua)
                    .setNotificationVisibility(DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED)
                    .setDestinationInExternalPublicDir(Environment.DIRECTORY_DOWNLOADS, name)
                CookieManager.getInstance().getCookie(url)?.let { req.addRequestHeader("Cookie", it) }
                (getSystemService(Context.DOWNLOAD_SERVICE) as DownloadManager).enqueue(req)
                toast("Downloading $name")
            } catch (e: Exception) { toast("Download failed: ${e.message}") }
        }
        tabs.add(t)
        select(tabs.size - 1)
        return t
    }

    private fun select(i: Int) {
        cur = i
        content.removeAllViews()
        val t = tabs[i]
        content.addView(t.web, FrameLayout.LayoutParams(-1, -1))
        urlBar.setText(t.web.url ?: "")
        renderTabs()
    }

    private fun closeTab(i: Int) {
        if (tabs.size == 1) { finish(); return }
        val t = tabs.removeAt(i)
        content.removeView(t.web); t.web.destroy()
        select(minOf(i, tabs.size - 1).coerceAtLeast(0))
    }

    private fun renderTabs() {
        tabStrip.removeAllViews()
        tabs.forEachIndexed { i, t ->
            val label = (if (t.private) "🕶 " else "") + t.title.take(14)
            tabStrip.addView(TextView(this).apply {
                text = label; setTextColor(C.TEXT); textSize = 13f
                setPadding(dp(12), dp(6), dp(12), dp(6))
                background = roundBg(if (i == cur) C.BLUE else 0xFF1E2A52.toInt(), 14)
                setOnClickListener { select(i) }
                setOnLongClickListener { closeTab(i); true }
            }.lp(-2, -2).also { (it.layoutParams as LinearLayout.LayoutParams).setMargins(dp(4), dp(2), dp(4), dp(4)) })
        }
        tabStrip.addView(TextView(this).apply {
            text = "＋"; setTextColor(C.TEXT); textSize = 16f; setPadding(dp(14), dp(4), dp(14), dp(4))
            setOnClickListener { newTab(false); load("about:blank") }
        })
    }

    // ---------- navigation ----------
    private fun resolve(input: String): String {
        val s = input.trim()
        if (s == "about:blank" || s.isEmpty()) return "about:blank"
        if (s.startsWith("http://") || s.startsWith("https://")) return s
        if (!s.contains(" ") && s.contains(".")) return "https://$s"
        val q = Uri.encode(s)
        return when (store.search) {
            "ddg" -> "https://duckduckgo.com/?q=$q"
            "bing" -> "https://www.bing.com/search?q=$q"
            else -> "https://www.google.com/search?q=$q"
        }
    }

    private fun load(input: String) {
        val url = resolve(input)
        if (url != "about:blank" && store.lockdown && !VpnController.browserProtected()) {
            toast("Lockdown is ON: connect the VPN first (or turn lockdown off in Network Control).")
            return
        }
        tabs[cur].web.loadUrl(url)
    }

    // ---------- menu ----------
    private fun showMenu(anchor: android.view.View) {
        val t = tabs[cur]
        val m = PopupMenu(this, anchor)
        m.menu.add("New tab"); m.menu.add("New private tab")
        m.menu.add("Bookmark this page"); m.menu.add("Bookmarks"); m.menu.add("History"); m.menu.add("Downloads")
        m.menu.add(if (t.desktop) "Desktop mode: ON (tap to turn off)" else "Desktop mode: off")
        m.menu.add("Open in external browser"); m.menu.add("Close tab")
        m.setOnMenuItemClickListener { i ->
            when {
                i.title == "New tab" -> { newTab(false); load("about:blank") }
                i.title == "New private tab" -> { newTab(true); load("about:blank") }
                i.title == "Bookmark this page" -> toggleBookmark()
                i.title == "Bookmarks" -> showList("Bookmarks", store.bookmarks) { store.bookmarks = emptyList() }
                i.title == "History" -> showList("History", store.history) { store.history = emptyList() }
                i.title == "Downloads" -> startActivity(Intent(DownloadManager.ACTION_VIEW_DOWNLOADS))
                i.title.toString().startsWith("Desktop") -> {
                    t.desktop = !t.desktop
                    t.web.settings.userAgentString = if (t.desktop) DESKTOP_UA else null
                    t.web.settings.useWideViewPort = t.desktop
                    t.web.settings.loadWithOverviewMode = t.desktop
                    t.web.reload()
                }
                i.title == "Open in external browser" -> t.web.url?.let {
                    try { startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(it))) } catch (e: Exception) { toast("No browser found") }
                }
                i.title == "Close tab" -> closeTab(cur)
            }
            true
        }
        m.show()
    }

    private fun toggleBookmark() {
        val w = tabs[cur].web
        val u = w.url ?: return
        val l = store.bookmarks.toMutableList()
        if (l.any { it.url == u }) { l.removeAll { it.url == u }; toast("Bookmark removed") }
        else { l.add(0, Entry(w.title ?: u, u)); toast("Bookmarked") }
        store.bookmarks = l
    }

    private fun showList(title: String, items: List<Entry>, clear: () -> Unit) {
        if (items.isEmpty()) { toast("$title is empty"); return }
        AlertDialog.Builder(this).setTitle(title)
            .setItems(items.map { it.title.take(60) + "\n" + it.url.take(60) }.toTypedArray()) { _, i -> load(items[i].url) }
            .setNeutralButton("Clear all") { _, _ -> clear() }
            .setNegativeButton("Close", null).show()
    }

    override fun onPause() { super.onPause(); tabs.forEach { it.web.onPause() } }
    override fun onResume() { super.onResume(); tabs.forEach { it.web.onResume() } }
    override fun onDestroy() { tabs.forEach { it.web.destroy() }; super.onDestroy() }
}
