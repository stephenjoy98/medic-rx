package io.github.stephenjoy98.medicrx.sharing

import android.content.ContentProvider
import android.content.ContentValues
import android.database.Cursor
import android.database.MatrixCursor
import android.net.Uri
import android.os.Bundle

/**
 * Lets the owner's other apps read what was chosen here for the shared settings. Any app can ask: the apps are signed with different keys,
 * which are public, so checking who asks would prove nothing. So it's read-only, and only for harmless choices like a date format: never
 * put anything personal in a [SharedSetting].
 *
 * In the manifest it needs an authority of the app's own and [ACTION] in an intent filter, by which the other apps find it.
 */
class SharedSettingsProvider : ContentProvider() {
    override fun onCreate() = true

    override fun query(uri: Uri, projection: Array<String>?, selection: String?, args: Array<String>?, order: String?): Cursor {
        val (on, choices) = SharedSettings.offered()
        return MatrixCursor(COLUMNS.toTypedArray()).apply {
            for ((key, c) in choices) addRow(arrayOf<Any>(key, c.value, c.at))
            extras = Bundle().apply { putBoolean(ON, on) }
        }
    }

    override fun getType(uri: Uri): String? = null
    override fun insert(uri: Uri, values: ContentValues?): Uri? = null
    override fun update(uri: Uri, values: ContentValues?, selection: String?, args: Array<String>?) = 0
    override fun delete(uri: Uri, selection: String?, args: Array<String>?) = 0

    companion object {
        const val ACTION = "io.github.stephenjoy98.SHARED_SETTINGS"
        internal val COLUMNS = listOf("key", "value", "at")
        internal const val ON = "on"
    }
}
