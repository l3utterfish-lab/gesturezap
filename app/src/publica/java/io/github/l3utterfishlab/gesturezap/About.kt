package io.github.l3utterfishlab.gesturezap

import android.app.Activity
import android.app.AlertDialog

/** Whether the dialog opens by itself until it has been closed once. */
internal const val WELCOME = false

/** About dialog of the public version. */
internal fun showAbout(activity: Activity): AlertDialog {
    val version = activity.packageManager.getPackageInfo(activity.packageName, 0).versionName
    return Card(activity, "GestureZap").apply {
        text(activity.getString(R.string.about_intro), 17f, Card.INK)
        text(activity.getString(R.string.about_details, version), 13f, Card.MUTED)
    }.show()
}
