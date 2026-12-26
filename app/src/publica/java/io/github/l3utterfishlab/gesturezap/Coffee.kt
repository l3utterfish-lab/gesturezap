package io.github.l3utterfishlab.gesturezap

import android.app.Activity
import android.app.AlertDialog
import android.content.ActivityNotFoundException
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Intent
import android.net.Uri
import android.widget.ImageButton
import android.widget.LinearLayout
import android.widget.Toast
import java.util.Locale

private const val LIGHTNING_ADDRESS = "l3utterfish@coinos.io"
private const val EURO_PAGE = "https://ko-fi.com/l3utterfish"

// The app has no internet permission: this page, in docs/, prepares the invoice in the browser.
private const val SATS_PAGE = "https://l3utterfish-lab.github.io/gesturezap/"

/** Adds the coffee cup to the header. Private builds have no payments and add nothing. */
internal fun addSupportButton(header: LinearLayout) {
    val activity = header.context as Activity
    header.addView(ImageButton(activity).apply {
        setImageResource(R.drawable.ic_coffee)
        contentDescription = activity.getString(R.string.coffee_title)
        val ripple = android.util.TypedValue()
        activity.theme.resolveAttribute(android.R.attr.selectableItemBackgroundBorderless, ripple, true)
        setBackgroundResource(ripple.resourceId)
        setOnClickListener { showCoffee(activity) }
    }, LinearLayout.LayoutParams(activity.dp(48), activity.dp(48)))
}

internal fun showCoffee(activity: Activity): AlertDialog {
    fun open(page: String) = try {
        activity.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(page)))
    } catch (_: ActivityNotFoundException) {
        Toast.makeText(activity, R.string.coffee_no_browser, Toast.LENGTH_SHORT).show()
    }
    return Card(activity, activity.getString(R.string.coffee_title)).apply {
        // Formatter always groups the digits; NumberFormat writes 1000 in Spanish.
        fun amount(sats: Int) = button(String.format(Locale.getDefault(), "%,d", sats)) { open("$SATS_PAGE#sats=$sats") }

        text(activity.getString(R.string.coffee_intro), 16f, Card.INK)
        text(activity.getString(R.string.coffee_euros), 15f, Card.MUTED, top = 18)
        row(button("Ko-fi · PayPal", main = true) { open(EURO_PAGE) })
        text(activity.getString(R.string.coffee_sats), 15f, Card.MUTED, top = 18)
        row(amount(1000), amount(5000), amount(10000))
        row(
            button(activity.getString(R.string.coffee_other_amount)) { open(SATS_PAGE) },
            button(activity.getString(R.string.coffee_copy_address)) {
                activity.getSystemService(ClipboardManager::class.java)
                    .setPrimaryClip(ClipData.newPlainText("Lightning", LIGHTNING_ADDRESS))
                Toast.makeText(activity, activity.getString(R.string.coffee_copied, LIGHTNING_ADDRESS), Toast.LENGTH_SHORT).show()
            }
        )
    }.show()
}
