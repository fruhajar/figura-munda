package dev.figura.munda

import android.Manifest
import android.app.Activity
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.view.View
import android.view.ViewGroup
import android.widget.Button
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast

/**
 * The one screen: which folders, and when.
 *
 * NOT COMPILED OR RUN. See README.md in this folder.
 *
 * The layout is built in code and deliberately plain. What the settings screen
 * should eventually look like is a product question to answer on a device, and
 * what this file pins down is the flow, because the flow has consequences the
 * layout does not:
 *
 * The folder grant has to be taken persistably at the moment it is given, or it
 * does not survive a reboot and the runner silently stops working. That is
 * [Grants.remember], called from the picker result and nowhere else.
 *
 * Nothing is scheduled until a folder exists. A periodic worker that wakes every
 * six hours to discover it has no folders is a battery cost with no benefit.
 *
 * And a sweep with no profile on disk does nothing at all, so the standard
 * profile is written on first run and is the user's from then on.
 */
class MainActivity : Activity() {
    private val pickFolder = 1
    private val askNotifications = 2

    private lateinit var status: TextView

    override fun onCreate(state: Bundle?) {
        super.onCreate(state)
        Profiles.seed(this)
        setContentView(screen())
        requestNotificationsIfNeeded()
    }

    override fun onResume() {
        super.onResume()
        refresh()
    }

    private fun screen(): View {
        val pad = (16 * resources.displayMetrics.density).toInt()
        val column = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(pad, pad, pad, pad)
        }
        column.addView(heading(getString(R.string.app_name), 24f))
        column.addView(body(getString(R.string.tagline)))
        status = body("")
        column.addView(status)
        column.addView(button(R.string.choose_folder) { chooseFolder() })
        column.addView(button(R.string.sweep_now) {
            Schedule.now(this)
            Toast.makeText(this, R.string.sweep_started, Toast.LENGTH_SHORT).show()
        })
        column.addView(button(R.string.forget) {
            forgetEverything()
            refresh()
        })
        column.addView(body(getString(R.string.footnote)))
        return ScrollView(this).apply {
            addView(
                column,
                ViewGroup.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT,
                ),
            )
        }
    }

    private fun wide() = LinearLayout.LayoutParams(
        LinearLayout.LayoutParams.MATCH_PARENT,
        LinearLayout.LayoutParams.WRAP_CONTENT,
    )

    private fun heading(text: String, size: Float) = TextView(this).apply {
        this.text = text
        textSize = size
        setPadding(0, 0, 0, 8)
        layoutParams = wide()
    }

    private fun body(text: String) = TextView(this).apply {
        this.text = text
        textSize = 15f
        setPadding(0, 8, 0, 8)
        layoutParams = wide()
    }

    private fun button(label: Int, onClick: () -> Unit) = Button(this).apply {
        setText(label)
        setOnClickListener { onClick() }
        layoutParams = wide()
    }

    /** What the user needs to know in one line: what is granted, and how often. */
    private fun refresh() {
        val folders = Grants.folders(this)
        status.text = if (folders.isEmpty()) {
            getString(R.string.no_folders)
        } else {
            getString(R.string.sweeping, folders.size, Schedule.HOURS, Profiles.name(this))
        }
    }

    /** Ask for a folder. The result is granted for good, or not at all. */
    private fun chooseFolder() {
        val intent = Intent(Intent.ACTION_OPEN_DOCUMENT_TREE).apply {
            addFlags(
                Intent.FLAG_GRANT_READ_URI_PERMISSION or
                    Intent.FLAG_GRANT_WRITE_URI_PERMISSION or
                    Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION
            )
        }
        startActivityForResult(intent, pickFolder)
    }

    override fun onActivityResult(request: Int, result: Int, data: Intent?) {
        super.onActivityResult(request, result, data)
        if (request != pickFolder || result != RESULT_OK) return
        val tree = data?.data ?: return
        Grants.remember(this, tree)
        // Only now is there anything for a sweep to do.
        Schedule.every(this, Schedule.HOURS)
        refresh()
    }

    /** Stop sweeping and give the folders back. */
    private fun forgetEverything() {
        Grants.folders(this).forEach { Grants.forget(this, it) }
        Schedule.stop(this)
    }

    /**
     * A sweep that cannot say what it did is indistinguishable from a sweep that
     * died, so the notification is part of the product rather than a nicety.
     * From Android 13 it has to be asked for.
     */
    private fun requestNotificationsIfNeeded() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return
        if (checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) ==
            PackageManager.PERMISSION_GRANTED
        ) {
            return
        }
        requestPermissions(arrayOf(Manifest.permission.POST_NOTIFICATIONS), askNotifications)
    }
}
