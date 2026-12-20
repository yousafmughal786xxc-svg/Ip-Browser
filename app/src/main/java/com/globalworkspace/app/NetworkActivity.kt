package com.globalworkspace.app

import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.provider.Settings
import android.os.Bundle
import android.widget.LinearLayout
import android.widget.RadioButton
import android.widget.RadioGroup
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import com.google.android.material.materialswitch.MaterialSwitch
import com.wireguard.config.Config
import java.io.ByteArrayInputStream

class NetworkActivity : AppCompatActivity() {
    private lateinit var store: Store
    private lateinit var serverBox: LinearLayout

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        VpnController.init(applicationContext)
        store = Store(this)
        val col = page("Network Control")

        // --- VPN mode ---
        val c1 = card()
        c1.addView(label("VPN MODE", 12f, C.SUB, true))
        val rg = RadioGroup(this)
        val modes = listOf("full" to "Full-device VPN (all apps)", "workspace" to "Workspace-only (this app's browser only)", "perapp" to "Per-app routing (packages listed below)")
        modes.forEach { (k, t) ->
            rg.addView(RadioButton(this).apply { text = t; setTextColor(C.TEXT); tag = k; id = android.view.View.generateViewId(); isChecked = store.mode == k })
        }
        rg.setOnCheckedChangeListener { g, id ->
            val k = g.findViewById<RadioButton>(id)?.tag as? String ?: return@setOnCheckedChangeListener
            store.mode = k
            VpnController.applySettingsChange()
        }
        c1.addView(rg)
        val apps = input("Package names, comma separated (e.g. com.android.chrome)", store.apps.joinToString(", "))
        c1.addView(apps)
        c1.addView(button("Save per-app list", false) {
            store.apps = apps.text.toString().split(",").map { it.trim() }.filter { it.isNotEmpty() }
            toast("Saved"); VpnController.applySettingsChange()
        }.lp(top = 8))
        c1.addView(label("Package names: Android doesn't let me list other apps here without a special permission, so type the package name (Play Store link shows it after id=).", 12f, C.SUB).apply { setPadding(0, dp(6), 0, 0) })
        col.addView(c1)

        // --- Kill switch ---
        val c2 = card()
        c2.addView(label("KILL SWITCH", 12f, C.SUB, true))
        val sw = MaterialSwitch(this).apply {
            text = "Lockdown: browser blocks all loading when VPN is down"
            setTextColor(C.TEXT); isChecked = store.lockdown
            setOnCheckedChangeListener { _, v -> store.lockdown = v }
        }
        c2.addView(sw)
        c2.addView(label("This protects the in-app browser only. For whole-phone protection, turn on Android's own kill switch:\n1. Tap the button below, open the gear next to this app\n2. Enable 'Always-on VPN'\n3. Enable 'Block connections without VPN'", 13f, C.SUB).apply { setPadding(0, dp(8), 0, 0) })
        c2.addView(button("Open Android VPN settings") {
            try { startActivity(Intent(Settings.ACTION_VPN_SETTINGS)) } catch (e: Exception) { toast("Open Settings > Network > VPN manually") }
        }.lp(top = 8))
        col.addView(c2)

        // --- Diagnostics ---
        val c3 = card()
        c3.addView(label("CONNECTION DIAGNOSTICS", 12f, C.SUB, true))
        c3.addView(button("Run diagnostics") {
            toast("Running…")
            Thread {
                val t = VpnController.diagnostics()
                runOnUiThread { AlertDialog.Builder(this).setTitle("Diagnostics").setMessage(t).setPositiveButton("OK", null).show() }
            }.start()
        }.lp(top = 6))
        col.addView(c3)

        // --- Servers ---
        val c4 = card()
        c4.addView(label("MY VPN SERVERS (WireGuard)", 12f, C.SUB, true))
        serverBox = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        c4.addView(serverBox)
        c4.addView(button("+ Add server") { addServerDialog() }.lp(top = 8))
        c4.addView(label("Use configs from your own WireGuard server or a VPN provider that offers WireGuard files. Keys are stored encrypted on this phone.", 12f, C.SUB).apply { setPadding(0, dp(6), 0, 0) })
        col.addView(c4)
        renderServers()
    }

    private fun renderServers() {
        serverBox.removeAllViews()
        val list = store.servers
        if (list.isEmpty()) serverBox.addView(label("No servers yet.", 14f, C.SUB).apply { setPadding(0, dp(6), 0, dp(6)) })
        list.forEach { s ->
            val t = label("${s.name}  •  ${countryLabel(normCountry(s.country))}" + (if (s.city.isNotBlank()) ", ${s.city}" else ""), 15f, C.TEXT).apply {
                setPadding(dp(12), dp(12), dp(12), dp(12))
                background = roundBg(0xFF1E2A52.toInt(), 12)
                setOnClickListener {
                    AlertDialog.Builder(this@NetworkActivity).setTitle("Delete ${s.name}?")
                        .setPositiveButton("Delete") { _, _ -> store.servers = store.servers.filter { it.id != s.id }; renderServers() }
                        .setNegativeButton("Cancel", null).show()
                }
            }
            serverBox.addView(t.lp(top = 6))
        }
    }

    private fun addServerDialog() {
        val box = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(dp(20), dp(8), dp(20), 0) }
        val name = input("Name (e.g. London 1)")
        val country = input("Country code (US, GB, DE...)")
        val city = input("City (optional)")
        val cfg = input("Paste full WireGuard config here", "", true)
        box.addView(name); box.addView(country); box.addView(city); box.addView(cfg)
        box.addView(button("Paste from clipboard", false) {
            val cm = getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
            cfg.setText(cm.primaryClip?.getItemAt(0)?.text ?: "")
        }.lp(top = 8))
        val sv = android.widget.ScrollView(this).apply { addView(box) }
        AlertDialog.Builder(this).setTitle("Add WireGuard server").setView(sv)
            .setPositiveButton("Save") { _, _ ->
                val code = normCountry(country.text.toString())
                val text = cfg.text.toString().trim()
                if (name.text.isBlank() || code.isBlank()) { toast("Name and country are required"); return@setPositiveButton }
                try {
                    Config.parse(ByteArrayInputStream(text.toByteArray()))
                } catch (e: Exception) { toast("Invalid WireGuard config: ${e.message}"); return@setPositiveButton }
                store.servers = store.servers + Server(store.newId(), name.text.toString().trim(), code, city.text.toString().trim(), text)
                renderServers()
            }
            .setNegativeButton("Cancel", null).show()
    }
}
