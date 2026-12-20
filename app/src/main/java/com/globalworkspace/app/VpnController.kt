package com.globalworkspace.app

import android.content.Context
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import com.wireguard.android.backend.GoBackend
import com.wireguard.android.backend.Tunnel
import com.wireguard.config.Config
import org.json.JSONObject
import java.io.ByteArrayInputStream
import java.net.InetAddress
import java.net.URL
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicBoolean
import javax.net.ssl.HttpsURLConnection

class IpInfo(val ip: String, val cc: String, val country: String, val city: String)

/**
 * Real WireGuard tunnel control (wireguard-android GoBackend, which is an Android VpnService).
 * All servers come from the user's own WireGuard configs. Nothing is invented or faked.
 */
object VpnController {
    private lateinit var app: Context
    lateinit var store: Store
    private var backend: GoBackend? = null
    private val io = Executors.newSingleThreadExecutor()
    private val main = Handler(Looper.getMainLooper())
    private val busy = AtomicBoolean(false)
    val listeners = CopyOnWriteArrayList<Runnable>()
    private var started = false

    @Volatile var state: Tunnel.State = Tunnel.State.DOWN
    @Volatile var status = "Disconnected"
    @Volatile var server: Server? = null
    @Volatile var ip = "—"
    @Volatile var loc = "—"
    @Volatile var verdict = ""
    @Volatile var realIp: String? = null
    @Volatile var wantUp = false
    private var lastRotate = 0L
    private var lastHealth = 0L
    private var healthFails = 0

    private val tunnel = object : Tunnel {
        override fun getName() = "gw0"
        override fun onStateChange(newState: Tunnel.State) {
            state = newState
            fire()
        }
    }

    fun init(ctx: Context) {
        if (started) return
        started = true
        app = ctx.applicationContext
        store = Store(app)
        main.postDelayed(tick, 15000)
    }

    private fun backend(): GoBackend = backend ?: GoBackend(app).also { backend = it }
    private fun fire() { main.post { listeners.forEach { it.run() } } }
    fun isUp() = state == Tunnel.State.UP

    /** True when this app's own traffic (browser) is actually routed through the tunnel. */
    fun browserProtected(): Boolean {
        if (!isUp()) return false
        return store.mode != "perapp" || store.apps.contains(app.packageName)
    }

    // ---------- public actions ----------
    fun connect() { wantUp = true; io.execute { reconnect(false) } }
    fun switchCountry() { if (wantUp) io.execute { reconnect(false) } }
    fun applySettingsChange() { if (wantUp) io.execute { reconnect(false) } }
    fun rotateNow() { if (wantUp) io.execute { reconnect(true) } }
    fun disconnect() {
        wantUp = false
        io.execute {
            busy.set(true)
            try { backend().setState(tunnel, Tunnel.State.DOWN, null) } catch (ignored: Exception) {}
            server = null
            status = "Disconnected"
            fire()
            refreshIp()
            busy.set(false)
        }
    }
    fun refreshIpAsync() { io.execute { refreshIp() } }

    // ---------- internals ----------
    private val tick = object : Runnable {
        override fun run() {
            if (wantUp && !busy.get()) {
                val now = SystemClock.elapsedRealtime()
                if (state != Tunnel.State.UP) {
                    io.execute { reconnect(true) }          // auto-reconnect
                } else if (store.rotate && now - lastRotate >= store.rotateMin * 60_000L) {
                    io.execute { reconnect(true) }          // scheduled rotation
                } else if (now - lastHealth >= 45_000L) {
                    lastHealth = now
                    io.execute { health() }
                }
            }
            main.postDelayed(this, 15000)
        }
    }

    private fun health() {
        if (busy.get() || !wantUp || !isUp()) return
        val r = lookup()
        if (r == null) {
            healthFails++
            if (healthFails >= 2) { healthFails = 0; status = "No traffic - switching server"; fire(); reconnect(true) }
        } else { healthFails = 0; applyInfo(r) }
    }

    private fun reconnect(next: Boolean) {
        if (!busy.compareAndSet(false, true)) return
        try {
            val list = store.servers.filter { normCountry(it.country) == store.country }
            if (list.isEmpty()) {
                try { backend().setState(tunnel, Tunnel.State.DOWN, null) } catch (ignored: Exception) {}
                server = null
                wantUp = false
                status = "No server configured for ${countryLabel(store.country)}. Add one in Network Control."
                fire(); return
            }
            try { backend().setState(tunnel, Tunnel.State.DOWN, null) } catch (ignored: Exception) {}
            status = "Connecting…"; fire()
            lookup()?.let { realIp = it.ip }   // real IP while VPN is down, used for leak checks

            val cur = server
            val idx = list.indexOfFirst { it.id == cur?.id }
            val start = when {
                idx < 0 -> 0
                next -> (idx + 1) % list.size
                else -> idx
            }
            var lastErr = ""
            for (i in list.indices) {
                val s = list[(start + i) % list.size]
                try {
                    status = "Connecting to ${s.name}…"; fire()
                    val cfg = Config.parse(ByteArrayInputStream(buildConfig(s).toByteArray()))
                    backend().setState(tunnel, Tunnel.State.UP, cfg)
                    server = s
                    status = "Connected"
                    lastRotate = SystemClock.elapsedRealtime()
                    lastHealth = lastRotate
                    healthFails = 0
                    fire()
                    Thread.sleep(2500)
                    refreshIp()
                    return
                } catch (e: Exception) {
                    lastErr = e.message ?: e.javaClass.simpleName
                    try { backend().setState(tunnel, Tunnel.State.DOWN, null) } catch (ignored: Exception) {}
                }
            }
            server = null
            status = "Failed: $lastErr (retrying automatically)"
            fire()
        } finally { busy.set(false) }
    }

    private fun buildConfig(s: Server): String {
        val inc = when (store.mode) {
            "workspace" -> listOf(app.packageName)
            "perapp" -> store.apps
            else -> emptyList()
        }
        if (store.mode == "perapp" && inc.isEmpty()) throw IllegalStateException("Per-app mode needs at least one package name")
        if (inc.isEmpty()) return s.config
        val re = Regex("(?im)^\\[Interface\\]\\s*$")
        return s.config.replaceFirst(re, "[Interface]\nIncludedApplications = ${inc.joinToString(", ")}")
    }

    private fun applyInfo(r: IpInfo) {
        ip = r.ip
        loc = listOf(r.city, r.country).filter { it.isNotBlank() }.joinToString(", ").ifBlank { "unknown" }
        val sel = store.country
        verdict = when {
            !isUp() -> "VPN off - this is your real IP"
            normCountry(r.cc) == sel -> "✔ Verified: IP detected in ${countryLabel(sel)}"
            realIp != null && r.ip == realIp -> "✘ NOT verified: IP unchanged - this app's traffic is not using the VPN"
            else -> "✘ NOT verified: detected ${r.cc.ifBlank { "?" }}, expected ${countryLabel(sel)}"
        }
        fire()
    }

    private fun refreshIp() {
        val r = lookup()
        if (r == null) { ip = "unavailable"; loc = "—"; verdict = "IP check failed (no connectivity?)"; fire() }
        else applyInfo(r)
    }

    fun lookup(): IpInfo? = try {
        val c = URL("https://ipwho.is/").openConnection() as HttpsURLConnection
        c.connectTimeout = 6000; c.readTimeout = 6000
        c.setRequestProperty("User-Agent", "GlobalVirtualWorkspace/1.0")
        val txt = c.inputStream.bufferedReader().use { it.readText() }
        val j = JSONObject(txt)
        if (!j.optBoolean("success", false)) null
        else IpInfo(j.getString("ip"), j.optString("country_code"), j.optString("country"), j.optString("city"))
    } catch (e: Exception) { null }

    /** Blocking - call from a background thread. */
    fun diagnostics(): String {
        val sb = StringBuilder()
        sb.appendLine("Tunnel state: $state")
        sb.appendLine("Mode: ${store.mode}")
        sb.appendLine("Selected country: ${countryLabel(store.country)}")
        sb.appendLine("Servers for this country: ${store.servers.count { normCountry(it.country) == store.country }}")
        sb.appendLine("Active server: ${server?.name ?: "none"}")
        sb.appendLine("Lockdown (browser blocks loads without VPN): ${store.lockdown}")
        val t0 = SystemClock.elapsedRealtime()
        val r = lookup()
        val ms = SystemClock.elapsedRealtime() - t0
        if (r == null) sb.appendLine("IP check: FAILED (no internet or blocked)")
        else {
            sb.appendLine("Public IP: ${r.ip}  (${ms} ms)")
            sb.appendLine("Detected: ${r.city}, ${r.country} (${r.cc})")
        }
        try { sb.appendLine("DNS: OK (${InetAddress.getByName("example.com").hostAddress})") }
        catch (e: Exception) { sb.appendLine("DNS: FAILED") }
        val real = realIp
        if (real != null) sb.appendLine("Real IP before VPN: $real")
        if (isUp() && r != null && real != null) {
            sb.appendLine(if (r.ip == real) "LEAK WARNING: public IP equals your real IP. This app's traffic is NOT inside the tunnel."
            else "Leak check: public IP differs from your real IP.")
        }
        sb.appendLine("Note: Geo-IP databases can be wrong. 'Verified' only means the lookup service agrees.")
        sb.appendLine("Android 'Always-on VPN' / 'Block connections without VPN' cannot be read by apps - check Settings > VPN.")
        return sb.toString()
    }
}
