package io.github.l3utterfishlab.gesturezap

import android.app.Activity
import android.app.AlertDialog
import android.content.ActivityNotFoundException
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Intent
import android.content.res.ColorStateList
import android.net.Uri
import android.view.Gravity
import android.widget.Button
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import java.util.Locale

/** Whether the dialog opens by itself until it has been closed once. */
internal const val WELCOME = false

private const val LIGHTNING_ADDRESS = "l3utterfish@coinos.io"

// The app has no internet permission: this page, in docs/, prepares the invoice in the browser.
private const val SUPPORT_PAGE = "https://l3utterfish-lab.github.io/gesturezap/"

/** About dialog of the public version. */
internal fun showAbout(activity: Activity): AlertDialog {
    fun dp(value: Int) = (value * activity.resources.displayMetrics.density + 0.5f).toInt()
    fun text(value: String, size: Float, color: Int, top: Int) = TextView(activity).apply {
        text = value
        textSize = size
        setTextColor(color)
        setPadding(0, dp(top), 0, dp(4))
    }
    fun button(label: String, action: () -> Unit) = Button(activity).apply {
        text = label
        isAllCaps = false
        backgroundTintList = ColorStateList.valueOf(0xff262626.toInt())
        setTextColor(0xfff7931a.toInt())
        setOnClickListener { action() }
    }
    fun open(page: String) = try {
        activity.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(page)))
    } catch (_: ActivityNotFoundException) {
        Toast.makeText(activity, R.string.about_no_browser, Toast.LENGTH_SHORT).show()
    }
    // Formatter always groups the digits; NumberFormat writes 1000 in Spanish.
    fun amount(sats: Int) = button(String.format(Locale.getDefault(), "%,d", sats)) { open("$SUPPORT_PAGE#sats=$sats") }
    fun row(vararg buttons: Button) = LinearLayout(activity).apply {
        gravity = Gravity.CENTER
        for (button in buttons) addView(button, LinearLayout.LayoutParams(0, -2, 1f))
    }

    val version = activity.packageManager.getPackageInfo(activity.packageName, 0).versionName
    val content = LinearLayout(activity).apply {
        orientation = LinearLayout.VERTICAL
        setPadding(dp(24), dp(8), dp(24), 0)
        addView(text(activity.getString(R.string.about_intro), 16f, 0xffffffff.toInt(), 0))
        addView(text(activity.getString(R.string.about_coffee), 18f, 0xfff7931a.toInt(), 16))
        addView(row(
            amount(1000), amount(5000), amount(10000)
        ))
        addView(row(
            button(activity.getString(R.string.about_other_amount)) { open(SUPPORT_PAGE) },
            button(activity.getString(R.string.about_copy_address)) {
                activity.getSystemService(ClipboardManager::class.java)
                    .setPrimaryClip(ClipData.newPlainText("Lightning", LIGHTNING_ADDRESS))
                Toast.makeText(activity, activity.getString(R.string.about_copied, LIGHTNING_ADDRESS), Toast.LENGTH_SHORT).show()
            }
        ))
        addView(text(
            activity.getString(R.string.about_details, version), 12f, 0xffb7b7b7.toInt(), 16
        ))
    }
    return AlertDialog.Builder(activity)
        .setTitle("⚡ GestureZap")
        .setView(ScrollView(activity).apply { addView(content) })
        .setPositiveButton(R.string.about_close, null)
        .show()
}