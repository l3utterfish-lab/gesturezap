package io.github.l3utterfishlab.gesturezap

import android.app.Activity
import android.app.AlertDialog
import android.view.View
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView

/** Whether the dialog opens by itself until it has been closed once. */
internal const val WELCOME = false

/** About dialog of the public version. */
internal fun showAbout(activity: Activity): AlertDialog {
    val version = activity.packageManager.getPackageInfo(activity.packageName, 0).versionName
    return showDialog(activity, "⚡ GestureZap",
        dialogText(activity, activity.getString(R.string.about_intro), 16f, 0xffffffff.toInt(), 0),
        dialogText(activity, activity.getString(R.string.about_details, version), 12f, 0xffb7b7b7.toInt(), 16))
}

internal fun showDialog(activity: Activity, title: String, vararg rows: View): AlertDialog {
    val content = LinearLayout(activity).apply {
        orientation = LinearLayout.VERTICAL
        setPadding(activity.dp(24), activity.dp(8), activity.dp(24), 0)
        for (row in rows) addView(row)
    }
    return AlertDialog.Builder(activity)
        .setTitle(title)
        .setView(ScrollView(activity).apply { addView(content) })
        .setPositiveButton(R.string.about_close, null)
        .show()
}

internal fun dialogText(activity: Activity, value: String, size: Float, color: Int, top: Int) = TextView(activity).apply {
    text = value
    textSize = size
    setTextColor(color)
    setPadding(0, activity.dp(top), 0, activity.dp(4))
}

internal fun Activity.dp(value: Int) = (value * resources.displayMetrics.density + 0.5f).toInt()
