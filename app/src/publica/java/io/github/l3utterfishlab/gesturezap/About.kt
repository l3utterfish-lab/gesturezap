package io.github.l3utterfishlab.gesturezap

import android.app.Activity
import android.app.AlertDialog

private const val PRIVACY_PAGE = "https://l3utterfish-lab.github.io/gesturezap/privacidad.html"

/** Whether the dialog opens by itself until it has been closed once. */
internal const val WELCOME = false

private const val AUTHOR = "l3utterfish"
private const val NOSTR_PAGE = "https://njump.me/npub1hzx74znq4g9t28w8tn0tp9spg0am3dls2gyec8n5dlcqv4lyl7rsjtyna7"

/** About dialog of the public version. */
internal fun showAbout(activity: Activity): AlertDialog {
    val version = activity.packageManager.getPackageInfo(activity.packageName, 0).versionName
    return Card(activity, "GestureZap").apply {
        text(activity.getString(R.string.about_intro), 17f, Card.INK)
        text(activity.getString(R.string.about_author, AUTHOR), 17f, Card.ACCENT, bold = true)
        row(button(activity.getString(R.string.about_nostr)) { activity.open(NOSTR_PAGE) })
        row(button(activity.getString(R.string.about_privacy)) { activity.open(PRIVACY_PAGE) })
        text(activity.getString(R.string.about_details, version), 13f, Card.MUTED)
    }.show()
}
