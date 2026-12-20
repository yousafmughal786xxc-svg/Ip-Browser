package com.globalworkspace.app

import android.content.Intent
import android.net.VpnService
import android.os.Bundle
import android.view.View
import android.widget.AdapterView
import android.widget.ArrayAdapter
import android.widget.LinearLayout
import android.widget.Spinner
import android.widget.TextView
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import com.google.android.material.button.MaterialButton
import com.google.android.material.materialswitch.MaterialSwitch

class MainActivity : AppCompatActivity() {
    private lateinit var store: Store
    private lateinit var tvStatus: TextView
    private lateinit var tvVerdict: TextView
    private lateinit var tvIp: TextView
    private lateinit var tvLoc: TextView
    private lateinit var tvServer: TextView
    private lateinit var btnConnect: MaterialButton
    private lateinit var spCountry: Spinner
    private var codes: List<String> = emptyList()
    private val refresh = Runnable { update() }

    private val permLauncher = registerForActivityResult(ActivityResultContracts.StartActivityForResult()) {
        if (VpnService.prepare(this) == null) VpnController.connect()
        else toast("VPN permission was not granted")
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        VpnController.init(applicationContext)
        store = Store(this)
        buildUi()
        if (store.autoConnect && !VpnController.wantUp && store.servers.isNotEmpty()) startConnect()
    }

    override fun onStart() {
        super.onStart()
        VpnController.listeners.add(refresh)
        refreshCountries()
        update()
        VpnController.refreshIpAsync()
    }

    override fun onStop() {
        super.onStop()
        VpnController.listeners.remove(refresh)
    }

    private fun startConnect() {
        val i: Intent? = VpnService.prepare(this)
        if (i != null) permLauncher.launch(i) else VpnController.connect()
    }

    private fun buildUi() {
        val col = page("Global Virtual Workspace")

        // 1. Global VPN status
        val c1 = card()
        c1.addView(label("GLOBAL VPN STATUS", 12f, C.SUB, true))
        tvStatus = label("Disconnected", 22f, C.TEXT, true).apply { setPadding(0, dp(4), 0, 0) }
        c1.addView(tvStatus)
        tvVerdict = label("", 13f, C.SUB).apply { setPadding(0, dp(4), 0, 0) }
        c1.addView(tvVerdict)
        tvServer = label("", 13f, C.SUB)
        c1.addView(tvServer)
        btnConnect = button("Connect") {
            if (VpnController.wantUp) VpnController.disconnect() else {
                if (store.servers.none { normCountry(it.country) == store.country }) {
                    toast("Add a WireGuard server for ${countryLabel(store.country)} first (Network Control).")
                } else startConnect()
            }
        }
        c1.addView(btnConnect.lp(top = 12))
        col.addView(c1)

        // 2. Current IP
        val c2 = card()
        c2.addView(label("CURRENT IP", 12f, C.SUB, true))
        tvIp = label("—", 22f, C.TEXT, true).apply { setPadding(0, dp(4), 0, 0) }
        c2.addView(tvIp)
        tvLoc = label("—", 14f, C.SUB)
        c2.addView(tvLoc)
        c2.addView(button("Refresh IP", false) { VpnController.refreshIpAsync() }.lp(top = 8))
        col.addView(c2)

        // 3. Selected country
        val c3 = card()
        c3.addView(label("SELECTED COUNTRY", 12f, C.SUB, true))
        spCountry = Spinner(this)
        c3.addView(spCountry.lp(top = 6))
        c3.addView(label("Countries come from the servers you configured. USA and UK are always listed.", 12f, C.SUB).apply { setPadding(0, dp(6), 0, 0) })
        col.addView(c3)

        // 4. IP rotation
        val c4 = card()
        c4.addView(label("IP ROTATION", 12f, C.SUB, true))
        val sw = MaterialSwitch(this).apply {
            text = "Auto-rotate between servers in this country"
            setTextColor(C.TEXT)
            isChecked = store.rotate
            setOnCheckedChangeListener { _, v -> store.rotate = v }
        }
        c4.addView(sw.lp(top = 4))
        val intervals = listOf(1, 5, 10, 15, 30, 60)
        val spInt = Spinner(this)
        spInt.adapter = ArrayAdapter(this, android.R.layout.simple_spinner_dropdown_item, intervals.map { "Every $it min" })
        spInt.setSelection(intervals.indexOf(store.rotateMin).coerceAtLeast(0))
        spInt.onItemSelectedListener = object : AdapterView.OnItemSelectedListener {
            override fun onItemSelected(p: AdapterView<*>?, v: View?, pos: Int, id: Long) { store.rotateMin = intervals[pos] }
            override fun onNothingSelected(p: AdapterView<*>?) {}
        }
        c4.addView(spInt.lp(top = 4))
        c4.addView(button("Rotate now", false) {
            if (!VpnController.wantUp) toast("Connect first") else VpnController.rotateNow()
        }.lp(top = 8))
        c4.addView(label("Rotation needs 2+ servers in the selected country. With one server it reconnects to the same one.", 12f, C.SUB).apply { setPadding(0, dp(6), 0, 0) })
        col.addView(c4)

        // 5-8 tiles
        val r1 = row(); val r2 = row()
        fun tile(t: String, go: () -> Unit) = button(t, false) { go() }.apply { minHeight = dp(64) }
        r1.addView(tile("🌐  Virtual Browser") { startActivity(Intent(this, BrowserActivity::class.java)) }.lp(0, -2, 0, 1f))
        r1.addView(View(this).lp(dp(8), 1))
        r1.addView(tile("⭐  My Websites") { startActivity(Intent(this, SitesActivity::class.java)) }.lp(0, -2, 0, 1f))
        r2.addView(tile("🛡  Network Control") { startActivity(Intent(this, NetworkActivity::class.java)) }.lp(0, -2, 0, 1f))
        r2.addView(View(this).lp(dp(8), 1))
        r2.addView(tile("⚙  Settings") { startActivity(Intent(this, SettingsActivity::class.java)) }.lp(0, -2, 0, 1f))
        col.addView(r1)
        col.addView(r2.lp(top = 8))
    }

    private fun refreshCountries() {
        val set = linkedSetOf("US", "GB")
        store.servers.forEach { set.add(normCountry(it.country)) }
        codes = set.toList()
        spCountry.onItemSelectedListener = null
        spCountry.adapter = ArrayAdapter(this, android.R.layout.simple_spinner_dropdown_item, codes.map { countryLabel(it) })
        spCountry.setSelection(codes.indexOf(store.country).coerceAtLeast(0))
        spCountry.onItemSelectedListener = object : AdapterView.OnItemSelectedListener {
            override fun onItemSelected(p: AdapterView<*>?, v: View?, pos: Int, id: Long) {
                val code = codes[pos]
                if (code != store.country) {
                    store.country = code
                    VpnController.switchCountry()
                    update()
                }
            }
            override fun onNothingSelected(p: AdapterView<*>?) {}
        }
    }

    private fun update() {
        val st = VpnController.status
        tvStatus.text = st
        tvStatus.setTextColor(when {
            VpnController.isUp() -> C.GREEN
            st.startsWith("Failed") || st.startsWith("No server") -> C.RED
            VpnController.wantUp -> C.AMBER
            else -> C.TEXT
        })
        tvVerdict.text = VpnController.verdict
        tvServer.text = VpnController.server?.let { "Server: ${it.name}" + (if (it.city.isNotBlank()) " (${it.city})" else "") } ?: ""
        tvIp.text = VpnController.ip
        tvLoc.text = VpnController.loc
        btnConnect.text = if (VpnController.wantUp) "Disconnect" else "Connect"
    }
}
