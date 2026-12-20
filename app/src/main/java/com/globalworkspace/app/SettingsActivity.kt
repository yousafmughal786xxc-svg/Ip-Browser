package com.globalworkspace.app

import android.os.Bundle
import android.view.View
import android.webkit.CookieManager
import android.widget.AdapterView
import android.widget.ArrayAdapter
import android.widget.Spinner
import androidx.appcompat.app.AppCompatActivity
import com.google.android.material.materialswitch.MaterialSwitch

class SettingsActivity : AppCompatActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val store = Store(this)
        val col = page("Settings")

        val c1 = card()
        c1.addView(label("STARTUP", 12f, C.SUB, true))
        c1.addView(MaterialSwitch(this).apply {
            text = "Auto-connect VPN when the workspace opens"
            setTextColor(C.TEXT); isChecked = store.autoConnect
            setOnCheckedChangeListener { _, v -> store.autoConnect = v }
        })
        col.addView(c1)

        val c2 = card()
        c2.addView(label("SEARCH ENGINE", 12f, C.SUB, true))
        val keys = listOf("google", "ddg", "bing")
        val names = listOf("Google", "DuckDuckGo", "Bing")
        val sp = Spinner(this)
        sp.adapter = ArrayAdapter(this, android.R.layout.simple_spinner_dropdown_item, names)
        sp.setSelection(keys.indexOf(store.search).coerceAtLeast(0))
        sp.onItemSelectedListener = object : AdapterView.OnItemSelectedListener {
            override fun onItemSelected(p: AdapterView<*>?, v: View?, pos: Int, id: Long) { store.search = keys[pos] }
            override fun onNothingSelected(p: AdapterView<*>?) {}
        }
        c2.addView(sp)
        col.addView(c2)

        val c3 = card()
        c3.addView(label("BROWSER DATA", 12f, C.SUB, true))
        c3.addView(button("Clear history", false) { store.history = emptyList(); toast("History cleared") }.lp(top = 6))
        c3.addView(button("Clear bookmarks", false) { store.bookmarks = emptyList(); toast("Bookmarks cleared") }.lp(top = 6))
        c3.addView(button("Clear cookies and sessions", false) {
            CookieManager.getInstance().removeAllCookies(null); toast("Cookies cleared - you'll be signed out of sites")
        }.lp(top = 6))
        col.addView(c3)

        val c4 = card()
        c4.addView(label("ABOUT", 12f, C.SUB, true))
        c4.addView(label(
            "Global Virtual Workspace 1.0\n\n" +
            "• Location changes only through WireGuard servers YOU add. The app never claims a location unless an independent IP lookup confirms it.\n" +
            "• Geo-IP data can be inaccurate.\n" +
            "• Google may refuse sign-in inside embedded browsers. If that happens use the browser menu: 'Open in external browser'.\n" +
            "• Private tabs do not save history or cache. Android WebView shares cookies between tabs.",
            13f, C.SUB).apply { setPadding(0, dp(6), 0, 0) })
        col.addView(c4)
    }
}
