package com.globalworkspace.app

import android.content.Context
import android.content.res.ColorStateList
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.text.InputType
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import com.google.android.material.button.MaterialButton

object C {
    const val NAVY = 0xFF0A1128.toInt()
    const val CARD = 0xFF131C3A.toInt()
    const val BLUE = 0xFF3D8BFF.toInt()
    const val TEXT = 0xFFFFFFFF.toInt()
    const val SUB = 0xFF9AA8C7.toInt()
    const val GREEN = 0xFF2ECC71.toInt()
    const val RED = 0xFFFF5252.toInt()
    const val AMBER = 0xFFFFB300.toInt()
}

fun Context.dp(n: Int): Int = (n * resources.displayMetrics.density).toInt()
fun Context.toast(s: String) = Toast.makeText(this, s, Toast.LENGTH_LONG).show()

fun Context.roundBg(color: Int, radiusDp: Int = 18): GradientDrawable =
    GradientDrawable().apply { setColor(color); cornerRadius = dp(radiusDp).toFloat() }

fun Context.label(text: String, size: Float = 15f, color: Int = C.TEXT, bold: Boolean = false): TextView =
    TextView(this).apply {
        this.text = text; setTextSize(TypedValue.COMPLEX_UNIT_SP, size); setTextColor(color)
        if (bold) setTypeface(typeface, android.graphics.Typeface.BOLD)
    }

fun Context.card(): LinearLayout = LinearLayout(this).apply {
    orientation = LinearLayout.VERTICAL
    background = roundBg(C.CARD)
    setPadding(dp(16), dp(14), dp(16), dp(14))
    layoutParams = LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = dp(12) }
}

fun Context.button(text: String, filled: Boolean = true, onClick: () -> Unit): MaterialButton =
    MaterialButton(this).apply {
        this.text = text
        isAllCaps = false
        cornerRadius = dp(14)
        backgroundTintList = ColorStateList.valueOf(if (filled) C.BLUE else 0xFF1E2A52.toInt())
        setTextColor(C.TEXT)
        setOnClickListener { onClick() }
    }

fun Context.input(hint: String, value: String = "", multiline: Boolean = false): EditText =
    EditText(this).apply {
        this.hint = hint; setText(value)
        setTextColor(C.TEXT); setHintTextColor(C.SUB)
        background = roundBg(0xFF1E2A52.toInt(), 12)
        setPadding(dp(12), dp(10), dp(12), dp(10))
        if (multiline) {
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_MULTI_LINE or InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS
            minLines = 6; gravity = Gravity.TOP
        } else inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS
        layoutParams = LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(8) }
    }

/** Vertical scrolling page with a title. Returns the inner column to add views to. */
fun androidx.appcompat.app.AppCompatActivity.page(title: String): LinearLayout {
    val col = LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL
        setPadding(dp(16), dp(16), dp(16), dp(24))
    }
    col.addView(label(title, 24f, C.TEXT, true).apply { setPadding(0, dp(8), 0, dp(14)) })
    setContentView(ScrollView(this).apply {
        setBackgroundColor(C.NAVY); isFillViewport = true
        fitsSystemWindows = true
        addView(col, ViewGroup.LayoutParams(-1, -2))
    })
    return col
}

fun View.lp(w: Int = -1, h: Int = -2, top: Int = 0, weight: Float = 0f): View {
    layoutParams = LinearLayout.LayoutParams(w, h, weight).apply { topMargin = context.dp(top) }
    return this
}

fun Context.row(): LinearLayout = LinearLayout(this).apply {
    orientation = LinearLayout.HORIZONTAL
    gravity = Gravity.CENTER_VERTICAL
}
