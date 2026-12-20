package com.globalworkspace.app

import android.content.Intent
import android.os.Bundle
import android.view.Gravity
import android.widget.LinearLayout
import android.widget.TextView
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity

class SitesActivity : AppCompatActivity() {
    private lateinit var store: Store
    private lateinit var box: LinearLayout

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        store = Store(this)
        val col = page("My Websites")
        col.addView(button("+ Add website") { editDialog(null) })
        box = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        col.addView(box.lp(top = 12))
        render()
    }

    private fun render() {
        box.removeAllViews()
        val list = store.sites
        list.forEachIndexed { i, s ->
            val r = row().apply {
                background = roundBg(C.CARD)
                setPadding(dp(12), dp(12), dp(12), dp(12))
                setOnClickListener {
                    startActivity(Intent(this@SitesActivity, BrowserActivity::class.java).putExtra("url", s.url))
                }
                setOnLongClickListener { actions(i); true }
            }
            val icon = TextView(this).apply {
                text = s.icon.ifBlank { s.name.take(1).uppercase() }
                textSize = 22f; gravity = Gravity.CENTER; setTextColor(C.TEXT)
                background = roundBg(C.BLUE, 24)
            }
            r.addView(icon.lp(dp(48), dp(48)))
            val tx = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(dp(12), 0, 0, 0) }
            tx.addView(label(s.name, 16f, C.TEXT, true))
            tx.addView(label(s.url, 12f, C.SUB))
            r.addView(tx.lp(0, -2, 0, 1f))
            box.addView(r.lp(top = 8))
        }
        box.addView(label("Tap to open. Long-press to edit, move or delete.", 12f, C.SUB).apply { setPadding(0, dp(10), 0, 0) })
    }

    private fun actions(i: Int) {
        AlertDialog.Builder(this).setItems(arrayOf("Edit", "Move up", "Move down", "Delete")) { _, w ->
            val l = store.sites.toMutableList()
            when (w) {
                0 -> { editDialog(i); return@setItems }
                1 -> if (i > 0) { val t = l[i]; l[i] = l[i - 1]; l[i - 1] = t }
                2 -> if (i < l.size - 1) { val t = l[i]; l[i] = l[i + 1]; l[i + 1] = t }
                3 -> l.removeAt(i)
            }
            store.sites = l; render()
        }.show()
    }

    private fun editDialog(i: Int?) {
        val old = i?.let { store.sites[it] }
        val box = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(dp(20), dp(8), dp(20), 0) }
        val n = input("Name", old?.name ?: "")
        val u = input("URL (https://...)", old?.url ?: "")
        val ic = input("Icon (an emoji or 1-2 letters)", old?.icon ?: "")
        box.addView(n); box.addView(u); box.addView(ic)
        AlertDialog.Builder(this).setTitle(if (old == null) "Add website" else "Edit website").setView(box)
            .setPositiveButton("Save") { _, _ ->
                var url = u.text.toString().trim()
                if (n.text.isBlank() || url.isBlank()) { toast("Name and URL are required"); return@setPositiveButton }
                if (!url.startsWith("http")) url = "https://$url"
                val s = Site(n.text.toString().trim(), url, ic.text.toString().trim())
                val l = store.sites.toMutableList()
                if (i == null) l.add(s) else l[i] = s
                store.sites = l; render()
            }.setNegativeButton("Cancel", null).show()
    }
}
