package io.github.l3utterfishlab.gesturezap

import android.app.Activity
import android.app.AlertDialog
import android.content.ActivityNotFoundException
import android.content.Intent
import android.content.res.ColorStateList
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.InsetDrawable
import android.graphics.drawable.RippleDrawable
import android.net.Uri
import android.view.Gravity
import android.widget.Button
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast

/** Dialog with the logo on top, in the style of the support page in docs/. */
internal class Card(private val activity: Activity, title: String) {
    private val content = LinearLayout(activity).apply {
        orientation = LinearLayout.VERTICAL
        setPadding(dp(22), dp(22), dp(22), dp(10))
    }

    init {
        content.addView(ImageView(activity).apply { setImageResource(R.drawable.ic_gesturezap) },
            LinearLayout.LayoutParams(dp(84), dp(84)).apply { gravity = Gravity.CENTER_HORIZONTAL })
        text(title, 26f, ACCENT, bold = true)
    }

    fun text(value: String, size: Float, color: Int, bold: Boolean = false) {
        content.addView(TextView(activity).apply {
            text = value
            textSize = size
            gravity = Gravity.CENTER
            setTextColor(color)
            if (bold) setTypeface(typeface, Typeface.BOLD)
        }, LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(10) })
    }

    fun heading(icon: Int, value: String) {
        content.addView(TextView(activity).apply {
            text = value
            textSize = 17f
            gravity = Gravity.CENTER_VERTICAL
            setTextColor(INK)
            setCompoundDrawablesRelativeWithIntrinsicBounds(icon, 0, 0, 0)
            compoundDrawablePadding = dp(8)
        }, LinearLayout.LayoutParams(-2, -2).apply {
            topMargin = dp(18)
            gravity = Gravity.CENTER_HORIZONTAL
        })
    }

    fun row(vararg buttons: Button) {
        content.addView(LinearLayout(activity).apply {
            for ((index, button) in buttons.withIndex()) {
                addView(button, LinearLayout.LayoutParams(0, -1, 1f).apply { if (index > 0) marginStart = dp(8) })
            }
        }, LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(8) })
    }

    fun button(label: String, main: Boolean = false, action: () -> Unit) =
        styledButton(label, if (main) YELLOW else SURFACE, if (main) PAGE else ACCENT, action)

    private fun styledButton(label: String, fill: Int, ink: Int, action: () -> Unit) = Button(activity).apply {
        text = label
        textSize = 16f
        isAllCaps = false
        stateListAnimator = null
        minHeight = dp(52)
        minWidth = 0
        minimumWidth = 0
        setPadding(dp(8), dp(6), dp(8), dp(6))
        typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
        setTextColor(ink)
        background = RippleDrawable(ColorStateList.valueOf(0x40ffffff), rounded(fill, 12), rounded(PAGE, 12))
        setOnClickListener { action() }
    }

    fun show(): AlertDialog {
        val dialog = AlertDialog.Builder(activity).create()
        content.addView(styledButton(activity.getString(R.string.about_close), PAGE, MUTED) { dialog.dismiss() },
            LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(10) })
        dialog.setView(ScrollView(activity).apply { addView(content) })
        dialog.show()
        val card = rounded(PAGE, 24).apply { setStroke(dp(1), 0xff4a3a24.toInt()) }
        dialog.window?.setBackgroundDrawable(InsetDrawable(card, dp(16)))
        return dialog
    }

    private fun rounded(color: Int, radius: Int) = GradientDrawable().apply {
        setColor(color)
        cornerRadius = dp(radius).toFloat()
    }

    private fun dp(value: Int) = activity.dp(value)

    companion object {
        const val PAGE = 0xff151515.toInt()
        const val SURFACE = 0xff2a2a2a.toInt()
        const val ACCENT = 0xfff7931a.toInt()
        const val YELLOW = 0xffffe320.toInt()
        const val INK = 0xfff2f2f2.toInt()
        const val MUTED = 0xffb7b7b7.toInt()
    }
}

internal fun Activity.open(page: String) = try {
    startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(page)))
} catch (_: ActivityNotFoundException) {
    Toast.makeText(this, R.string.coffee_no_browser, Toast.LENGTH_SHORT).show()
}

internal fun Activity.dp(value: Int) = (value * resources.displayMetrics.density + 0.5f).toInt()
